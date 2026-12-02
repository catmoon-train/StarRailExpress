/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package net.exmo.sre.loading;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.logging.LogUtils;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.settlement.client.SettlementRenderState;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.slf4j.Logger;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.Optional;

/**
 * 1st Anniversary Voxel/Pixel-Art 3D Title Scene Renderer.
 * <p>
 * Compatible with {@code sre-pack-compat} / RRLS deferred resource loading:
 * if official {@link CoreShaderRegistrationCallback} shaders are not ready yet on startup,
 * compiles classpath shaders immediately on Frame 1 (and falls back cleanly to {@code PositionColor}
 * 3D rendering if needed) so the 3D scene and effects appear without waiting for resource packs.
 */
@Environment(EnvType.CLIENT)
public final class AnniversaryTitleSceneRenderer {

    private static final Logger LOGGER = LogUtils.getLogger();

    private static final int MAX_TARGET_W = 1920;
    private static final int MAX_TARGET_H = 1080;

    private static final float MAT_MATTE = 0.0F;
    private static final float MAT_WATER = 0.5F;
    private static final float MAT_METAL = 1.0F;

    private static ShaderInstance skyShader;
    private static ShaderInstance worldShader;
    private static ShaderInstance compositeShader;

    private static ShaderInstance earlySkyShader;
    private static ShaderInstance earlyWorldShader;
    private static ShaderInstance earlyCompositeShader;
    private static boolean earlyLoadAttempted;

    private static TextureTarget target;

    private AnniversaryTitleSceneRenderer() {
    }

    public static void register() {
        CoreShaderRegistrationCallback.EVENT.register(context -> {
            context.register(SRE.id("anniversary_sky"), DefaultVertexFormat.POSITION_TEX_COLOR,
                    loaded -> {
                        skyShader = loaded;
                        checkCloseEarlyIfOfficialReady();
                    });
            context.register(SRE.id("anniversary_world"), DefaultVertexFormat.POSITION_TEX_COLOR,
                    loaded -> {
                        worldShader = loaded;
                        checkCloseEarlyIfOfficialReady();
                    });
            context.register(SRE.id("anniversary_composite"), DefaultVertexFormat.POSITION_TEX_COLOR,
                    loaded -> {
                        compositeShader = loaded;
                        checkCloseEarlyIfOfficialReady();
                    });
        });
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(
                new SimpleSynchronousResourceReloadListener() {
                    @Override
                    public ResourceLocation getFabricId() {
                        return SRE.id("anniversary_title_scene");
                    }

                    @Override
                    public void onResourceManagerReload(ResourceManager manager) {
                        if (RenderSystem.isOnRenderThread()) {
                            close();
                        } else {
                            RenderSystem.recordRenderCall(AnniversaryTitleSceneRenderer::close);
                        }
                    }
                });
    }

    public static void close() {
        if (target != null) {
            target.destroyBuffers();
            target = null;
        }
    }

    private static void checkCloseEarlyIfOfficialReady() {
        if (skyShader != null && worldShader != null && compositeShader != null) {
            closeEarlyShaders();
        }
    }

    private static void closeEarlyShaders() {
        if (earlySkyShader != null) {
            earlySkyShader.close();
            earlySkyShader = null;
        }
        if (earlyWorldShader != null) {
            earlyWorldShader.close();
            earlyWorldShader = null;
        }
        if (earlyCompositeShader != null) {
            earlyCompositeShader.close();
            earlyCompositeShader = null;
        }
    }

    private static void ensureEarlyShaders() {
        if ((skyShader != null && worldShader != null && compositeShader != null) || earlyLoadAttempted) {
            return;
        }
        earlyLoadAttempted = true;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }
        ResourceProvider provider = id -> {
            String path = id.getPath();
            int colon = path.indexOf(':');
            if (colon >= 0) {
                path = path.substring(colon + 1);
            }
            if (path.startsWith("shaders/core/anniversary_")) {
                String cp = "/assets/starrailexpress/" + path;
                try (InputStream is = AnniversaryTitleSceneRenderer.class.getResourceAsStream(cp)) {
                    if (is != null) {
                        byte[] bytes = is.readAllBytes();
                        return Optional.of(new Resource(mc.getVanillaPackResources(),
                                () -> new ByteArrayInputStream(bytes)));
                    }
                } catch (Exception e) {
                    LOGGER.warn("[SRE] Failed reading classpath shader {}: {}", cp, e.toString());
                }
            }
            return mc.getResourceManager().getResource(id);
        };

        try {
            if (skyShader == null) {
                earlySkyShader = new ShaderInstance(provider, "anniversary_sky", DefaultVertexFormat.POSITION_TEX_COLOR);
            }
            if (worldShader == null) {
                earlyWorldShader = new ShaderInstance(provider, "anniversary_world", DefaultVertexFormat.POSITION_TEX_COLOR);
            }
            if (compositeShader == null) {
                earlyCompositeShader = new ShaderInstance(provider, "anniversary_composite", DefaultVertexFormat.POSITION_TEX_COLOR);
            }
        } catch (Throwable t) {
            LOGGER.warn("[SRE] Early anniversary shader load fell back to direct 3D rendering: {}", t.toString());
            closeEarlyShaders();
        }
    }

    private static ShaderInstance activeSkyShader() {
        return skyShader != null ? skyShader : earlySkyShader;
    }

    private static ShaderInstance activeWorldShader() {
        return worldShader != null ? worldShader : earlyWorldShader;
    }

    private static ShaderInstance activeCompositeShader() {
        return compositeShader != null ? compositeShader : earlyCompositeShader;
    }

    public static boolean isReady() {
        return activeSkyShader() != null && activeWorldShader() != null && activeCompositeShader() != null;
    }

    /**
     * Renders the 3D 1st-Anniversary voxel diorama and composites it into {@code g}.
     * Always returns {@code true} (uses early classpath shaders under RRLS, or PositionColor 3D fallback).
     */
    public static boolean render(GuiGraphics g, int guiW, int guiH, float timeSec, float introProgress,
            float flash, float warp, float parallaxX, float parallaxY, boolean waitingForContinue,
            float celebrationTime) {
        if (guiW <= 0 || guiH <= 0) {
            return false;
        }

        ensureEarlyShaders();

        ShaderInstance sky = activeSkyShader();
        ShaderInstance world = activeWorldShader();
        ShaderInstance composite = activeCompositeShader();

        if (sky == null || world == null || composite == null) {
            return renderDirectPositionColorFallback(g, guiW, guiH, timeSec, introProgress,
                    flash, parallaxX, parallaxY, waitingForContinue, celebrationTime);
        }

        Minecraft mc = Minecraft.getInstance();
        int fbW = Math.max(64, mc.getMainRenderTarget().width);
        int fbH = Math.max(64, mc.getMainRenderTarget().height);
        float scaleDown = Math.min(1.0F, Math.min(MAX_TARGET_W / (float) fbW, MAX_TARGET_H / (float) fbH));
        int rtW = Math.max(64, (int) (fbW * scaleDown));
        int rtH = Math.max(64, (int) (fbH * scaleDown));

        g.flush();
        Matrix4f oldProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        RenderSystem.getModelViewStack().pushMatrix();

        float rawIntro = Mth.clamp(introProgress, 0.0F, 1.0F);
        float t = easeInOutCubic(rawIntro);
        float camYawOffset = parallaxX * 0.072F;
        float camPitchOffset = parallaxY * 0.045F;

        try (SettlementRenderState ignored = new SettlementRenderState()) {
            if (target == null) {
                target = new TextureTarget(rtW, rtH, true, Minecraft.ON_OSX);
                target.setClearColor(0.03F, 0.035F, 0.08F, 1.0F);
                target.setFilterMode(GL11.GL_LINEAR);
            } else if (target.width != rtW || target.height != rtH) {
                target.resize(rtW, rtH, Minecraft.ON_OSX);
                target.setFilterMode(GL11.GL_LINEAR);
            }

            RenderSystem.disableScissor();
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.depthMask(true);
            target.clear(Minecraft.ON_OSX);
            target.bindWrite(true);

            // ── Pass 1: Crisp Pixel-Art Sky Dome ─────────────────────────
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.disableBlend();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

            RenderSystem.setProjectionMatrix(new Matrix4f().identity(), VertexSorting.ORTHOGRAPHIC_Z);
            RenderSystem.getModelViewStack().identity();
            RenderSystem.applyModelViewMatrix();

            sky.safeGetUniform("Time").set(timeSec);
            sky.safeGetUniform("Resolution").set((float) rtW, (float) rtH);
            sky.safeGetUniform("CameraAngles").set(camYawOffset, camPitchOffset);
            sky.safeGetUniform("IntroProgress").set(waitingForContinue ? 0.0F : t);
            RenderSystem.setShader(() -> sky);

            BufferBuilder skyBuf = Tesselator.getInstance().begin(
                    VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            skyBuf.addVertex(-1.0F, -1.0F, 0.0F).setUv(0.0F, 0.0F).setColor(-1);
            skyBuf.addVertex(1.0F, -1.0F, 0.0F).setUv(1.0F, 0.0F).setColor(-1);
            skyBuf.addVertex(1.0F, 1.0F, 0.0F).setUv(1.0F, 1.0F).setColor(-1);
            skyBuf.addVertex(-1.0F, 1.0F, 0.0F).setUv(0.0F, 1.0F).setColor(-1);
            BufferUploader.drawWithShader(skyBuf.buildOrThrow());

            // ── Pass 2: Serene Curved Camera & Lit Voxel 3D World ────────
            float idleOrbit = Mth.sin(timeSec * 0.20F) * (waitingForContinue ? 0.90F : 0.25F);
            float idleBob = Mth.cos(timeSec * 0.28F) * 0.10F;

            float eyeX = bezier(t, -14.2F, -11.8F, -9.5F) + parallaxX * 0.72F + idleOrbit;
            float eyeY = bezier(t, 10.2F, 4.4F, 3.85F) - parallaxY * 0.38F + idleBob;
            float eyeZ = bezier(t, 17.5F, 2.5F, 12.0F);

            float tgtX = bezier(t, -0.5F, -2.5F, -4.2F) + parallaxX * 1.35F;
            float tgtY = bezier(t, 2.3F, 2.2F, 2.55F) - parallaxY * 0.95F;
            float tgtZ = bezier(t, -13.5F, -14.5F, -10.0F);

            float diveEnvelope = waitingForContinue ? 0.0F : Mth.sin(rawIntro * (float) Math.PI);
            float fovDeg = (waitingForContinue ? 48.0F : Mth.lerp(t, 48.0F, 50.0F)) + diveEnvelope * 2.5F;
            float rollRad = (float) Math.toRadians(diveEnvelope * -1.2F + parallaxX * -0.45F);

            float aspect = rtW / (float) Math.max(1, rtH);
            RenderSystem.setProjectionMatrix(
                    new Matrix4f().setPerspective((float) Math.toRadians(fovDeg), aspect, 0.15F, 260.0F),
                    VertexSorting.DISTANCE_TO_ORIGIN);

            Matrix4f view = new Matrix4f()
                    .rotateZ(rollRad)
                    .lookAt(eyeX, eyeY, eyeZ, tgtX, tgtY, tgtZ, 0.0F, 1.0F, 0.0F);
            RenderSystem.getModelViewStack().identity().mul(view);
            RenderSystem.applyModelViewMatrix();

            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();

            float locoBob = Mth.sin(timeSec * 2.4F) * 0.020F;
            world.safeGetUniform("Time").set(timeSec);
            world.safeGetUniform("CameraPos").set(eyeX, eyeY, eyeZ);
            world.safeGetUniform("HeadlampPos").set(0.0F, 1.55F + locoBob, -15.8F);
            RenderSystem.setShader(() -> world);

            BufferBuilder worldBuf = Tesselator.getInstance().begin(
                    VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            buildLitWorld(worldBuf, timeSec);
            BufferUploader.drawWithShader(worldBuf.buildOrThrow());

            // ── Pass 2b: Alpha-Blended Voxel Smoke Cubes ─────────────────
            RenderSystem.depthMask(false);
            RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(GameRenderer::getPositionColorShader);

            BufferBuilder smokeBuf = Tesselator.getInstance().begin(
                    VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            buildVoxelSmokePlume(smokeBuf, timeSec, locoBob);
            BufferUploader.drawWithShader(smokeBuf.buildOrThrow());

            // ── Pass 2c: Restrained Effects & 3D Celebration Fireworks ───
            RenderSystem.disableCull();
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);

            Vector3f forward = new Vector3f(tgtX - eyeX, tgtY - eyeY, tgtZ - eyeZ).normalize();
            Vector3f camRight = new Vector3f(forward).cross(0.0F, 1.0F, 0.0F).normalize();
            Vector3f camUp = new Vector3f(camRight).cross(forward).normalize();

            BufferBuilder fxBuf = Tesselator.getInstance().begin(
                    VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            buildRestrainedEffects(fxBuf, timeSec, camRight, camUp, eyeZ, locoBob, waitingForContinue, celebrationTime);
            BufferUploader.drawWithShader(fxBuf.buildOrThrow());
        } finally {
            RenderSystem.getModelViewStack().popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(oldProjection, VertexSorting.ORTHOGRAPHIC_Z);
        }

        // ── Pass 3: Clean Tight Bloom & Vignette Composite ───────────────
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        RenderSystem.setShaderTexture(0, target.getColorTextureId());
        composite.safeGetUniform("TexelSize").set(1.0F / target.width, 1.0F / target.height);
        composite.safeGetUniform("Time").set(timeSec);
        composite.safeGetUniform("Flash").set(Mth.clamp(flash, 0.0F, 1.0F));
        composite.safeGetUniform("Warp").set(Mth.clamp(warp, 0.0F, 1.0F));
        composite.safeGetUniform("VignetteStrength").set(waitingForContinue ? 0.80F : 1.0F);
        composite.safeGetUniform("SunPos").set(0.76F + camYawOffset * 0.10F, 0.73F + camPitchOffset * 0.08F);
        RenderSystem.setShader(() -> composite);

        Matrix4f m = g.pose().last().pose();
        BufferBuilder compBuf = Tesselator.getInstance().begin(
                VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        compBuf.addVertex(m, 0.0F, (float) guiH, 0.0F).setUv(0.0F, 0.0F).setColor(-1);
        compBuf.addVertex(m, (float) guiW, (float) guiH, 0.0F).setUv(1.0F, 0.0F).setColor(-1);
        compBuf.addVertex(m, (float) guiW, 0.0F, 0.0F).setUv(1.0F, 1.0F).setColor(-1);
        compBuf.addVertex(m, 0.0F, 0.0F, 0.0F).setUv(0.0F, 1.0F).setColor(-1);
        BufferUploader.drawWithShader(compBuf.buildOrThrow());

        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableCull();
        return true;
    }

    /**
     * Zero-dependency Tier-3 fallback using Minecraft's preloaded {@code PositionColor} shader.
     * Ensures the 3D scene and pixel celebration fireworks render immediately even if custom shaders fail early.
     */
    private static boolean renderDirectPositionColorFallback(GuiGraphics g, int guiW, int guiH,
            float timeSec, float introProgress, float flash, float parallaxX, float parallaxY,
            boolean waitingForContinue, float celebrationTime) {
        if (GameRenderer.getPositionColorShader() == null) {
            return false;
        }
        g.fillGradient(0, 0, guiW, guiH, 0xFF070A16, 0xFF1F1612);
        g.flush();

        float rawIntro = Mth.clamp(introProgress, 0.0F, 1.0F);
        float t = easeInOutCubic(rawIntro);
        Matrix4f oldProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        RenderSystem.getModelViewStack().pushMatrix();
        try (SettlementRenderState ignored = new SettlementRenderState()) {
            float idleOrbit = Mth.sin(timeSec * 0.20F) * (waitingForContinue ? 0.90F : 0.25F);
            float eyeX = bezier(t, -14.2F, -11.8F, -9.5F) + parallaxX * 0.72F + idleOrbit;
            float eyeY = bezier(t, 10.2F, 4.4F, 3.85F) - parallaxY * 0.38F;
            float eyeZ = bezier(t, 17.5F, 2.5F, 12.0F);
            float tgtX = bezier(t, -0.5F, -2.5F, -4.2F) + parallaxX * 1.35F;
            float tgtY = bezier(t, 2.3F, 2.2F, 2.55F) - parallaxY * 0.95F;
            float tgtZ = bezier(t, -13.5F, -14.5F, -10.0F);

            float aspect = guiW / (float) Math.max(1, guiH);
            RenderSystem.setProjectionMatrix(
                    new Matrix4f().setPerspective((float) Math.toRadians(49.0), aspect, 0.15F, 220.0F),
                    VertexSorting.DISTANCE_TO_ORIGIN);
            RenderSystem.getModelViewStack().identity()
                    .lookAt(eyeX, eyeY, eyeZ, tgtX, tgtY, tgtZ, 0.0F, 1.0F, 0.0F);
            RenderSystem.applyModelViewMatrix();

            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(GameRenderer::getPositionColorShader);

            float locoBob = Mth.sin(timeSec * 2.4F) * 0.020F;
            BufferBuilder buf = Tesselator.getInstance().begin(
                    VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            // Simple shaded viaduct + train silhouette + smoke + fireworks
            addTranslucentCube(buf, -140.0F, -8.5F, -140.0F, 140.0F, -8.4F, 50.0F, 0.04F, 0.055F, 0.11F, 1.0F);
            final float bayLen = 10.0F;
            float scrollZ = (timeSec * 5.2F) % bayLen;
            for (int i = -8; i <= 4; i++) {
                float zc = i * bayLen + scrollZ;
                addTranslucentCube(buf, -2.8F, -0.55F, zc - 5.0F, 2.8F, 0.0F, zc + 5.0F, 0.18F, 0.17F, 0.21F, 1.0F);
                addTranslucentCube(buf, -1.4F, -8.5F, zc - 0.8F, 1.4F, -0.55F, zc + 0.8F, 0.15F, 0.14F, 0.18F, 1.0F);
            }
            addTranslucentCube(buf, -1.4F, 0.85F + locoBob, -15.6F, 1.4F, 2.8F + locoBob, -3.5F, 0.16F, 0.17F, 0.25F, 1.0F);
            addTranslucentCube(buf, -1.38F, 0.85F + locoBob, -2.5F, 1.38F, 2.76F + locoBob, 31.5F, 0.16F, 0.16F, 0.24F, 1.0F);
            addTranslucentCube(buf, -1.41F, 1.38F + locoBob, -15.6F, 1.41F, 1.54F + locoBob, 31.5F, 0.78F, 0.60F, 0.25F, 1.0F);
            for (int i = 0; i < 12; i++) {
                float wz = -1.5F + i * 2.6F;
                addTranslucentCube(buf, -1.43F, 1.72F + locoBob, wz, 1.43F, 2.30F + locoBob, wz + 1.2F, 1.0F, 0.86F, 0.50F, 1.0F);
            }
            BufferUploader.drawWithShader(buf.buildOrThrow());

            RenderSystem.depthMask(false);
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            Vector3f forward = new Vector3f(tgtX - eyeX, tgtY - eyeY, tgtZ - eyeZ).normalize();
            Vector3f camRight = new Vector3f(forward).cross(0.0F, 1.0F, 0.0F).normalize();
            Vector3f camUp = new Vector3f(camRight).cross(forward).normalize();
            BufferBuilder fx = Tesselator.getInstance().begin(
                    VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            buildRestrainedEffects(fx, timeSec, camRight, camUp, eyeZ, locoBob, waitingForContinue, celebrationTime);
            BufferUploader.drawWithShader(fx.buildOrThrow());
        } finally {
            RenderSystem.getModelViewStack().popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(oldProjection, VertexSorting.ORTHOGRAPHIC_Z);
        }

        if (flash > 0.01F) {
            int a = Mth.clamp((int) (flash * 40.0F), 0, 80);
            g.fill(0, 0, guiW, guiH, (a << 24) | 0xF5D27A);
        }
        return true;
    }

    // ═════════════════════════════════════════════════════════════════════
    // Lit Voxel 3D World Builders
    // ═════════════════════════════════════════════════════════════════════

    private static void buildLitWorld(BufferBuilder b, float time) {
        addQuadLit(b,
                -170.0F, -8.5F, -180.0F,
                170.0F, -8.5F, -180.0F,
                170.0F, -8.5F, 70.0F,
                -170.0F, -8.5F, 70.0F,
                0.040F, 0.054F, 0.110F, 0.0F, MAT_WATER);

        buildSteppedVoxelHills(b, time);

        final float bayLen = 10.0F;
        float scrollZ = (time * 5.2F) % bayLen;
        for (int i = -10; i <= 5; i++) {
            float zCenter = i * bayLen + scrollZ;
            buildVoxelViaductBay(b, zCenter, bayLen, (i & 1) == 0);
        }
        addBoxLit(b, -1.08F, 5.20F, -105.0F, -1.04F, 5.24F, 55.0F, 0.42F, 0.34F, 0.22F, 0.0F, MAT_METAL);
        addBoxLit(b, 1.04F, 5.20F, -105.0F, 1.08F, 5.24F, 55.0F, 0.42F, 0.34F, 0.22F, 0.0F, MAT_METAL);

        buildVoxelLocomotive(b, -15.8F, time);
        buildVoxelCarriage(b, -2.5F, 1, false, time);
        buildVoxelCarriage(b, 9.5F, 2, false, time);
        buildVoxelCarriage(b, 21.5F, 3, true, time);
    }

    private static void buildSteppedVoxelHills(BufferBuilder b, float time) {
        float[][] hills = {
                { -60.0F, -94.0F, 22.0F, 18.0F },
                { -44.0F, -56.0F, 16.0F, 14.0F },
                { -66.0F, -24.0F, 18.0F, 15.0F },
                { 58.0F, -104.0F, 24.0F, 22.0F },
                { 46.0F, -66.0F, 18.0F, 16.0F },
                { 55.0F, -30.0F, 17.0F, 15.0F },
                { 74.0F, 10.0F, 20.0F, 17.0F }
        };
        for (int i = 0; i < hills.length; i++) {
            float hx = hills[i][0], hz = hills[i][1], w = hills[i][2], h = hills[i][3];
            float y0 = -8.6F;
            float r = 0.080F + (i % 2) * 0.012F;
            float g = 0.090F + (i % 2) * 0.012F;
            float bl = 0.152F + (i % 2) * 0.016F;

            addBoxLit(b, hx - w, y0, hz - w, hx + w, y0 + h * 0.40F, hz + w, r, g, bl, 0.0F, MAT_MATTE);
            addBoxLit(b, hx - w * 0.66F, y0 + h * 0.40F, hz - w * 0.66F,
                    hx + w * 0.66F, y0 + h * 0.74F, hz + w * 0.66F,
                    r * 1.06F, g * 1.06F, bl * 1.06F, 0.0F, MAT_MATTE);
            addBoxLit(b, hx - w * 0.34F, y0 + h * 0.74F, hz - w * 0.34F,
                    hx + w * 0.34F, y0 + h, hz + w * 0.34F,
                    r * 1.12F, g * 1.12F, bl * 1.12F, 0.0F, MAT_MATTE);
        }

        float[][] shoreLights = {
                { -29.0F, -7.8F, -52.0F },
                { -31.5F, -7.2F, -48.0F },
                { 31.0F, -7.8F, -62.0F },
                { 33.5F, -7.2F, -58.0F },
                { 29.0F, -7.6F, -28.0F }
        };
        for (int i = 0; i < shoreLights.length; i++) {
            float twinkle = 0.75F + 0.25F * Mth.sin(time * 2.2F + i * 1.9F);
            float lx = shoreLights[i][0], ly = shoreLights[i][1], lz = shoreLights[i][2];
            addBoxLit(b, lx - 0.22F, ly, lz - 0.22F, lx + 0.22F, ly + 0.44F, lz + 0.22F,
                    1.00F * twinkle, 0.82F * twinkle, 0.42F * twinkle, 1.0F, MAT_METAL);
        }
    }

    private static void buildVoxelViaductBay(BufferBuilder b, float zCenter, float bayLen, boolean hasCatenaryPortal) {
        float z0 = zCenter - bayLen * 0.5F;
        float z1 = zCenter + bayLen * 0.5F;

        addBoxLit(b, -2.85F, -0.58F, z0, 2.85F, 0.0F, z1, 0.21F, 0.20F, 0.24F, 0.0F, MAT_MATTE);
        addBoxLit(b, -1.70F, 0.0F, z0, 1.70F, 0.13F, z1, 0.12F, 0.11F, 0.14F, 0.0F, MAT_MATTE);

        addBoxLit(b, -2.92F, -0.18F, z0, -2.68F, 0.10F, z1, 0.68F, 0.50F, 0.24F, 0.0F, MAT_METAL);
        addBoxLit(b, 2.68F, -0.18F, z0, 2.92F, 0.10F, z1, 0.68F, 0.50F, 0.24F, 0.0F, MAT_METAL);
        addBoxLit(b, -2.74F, 0.50F, z0, -2.66F, 0.58F, z1, 0.56F, 0.42F, 0.20F, 0.0F, MAT_METAL);
        addBoxLit(b, 2.66F, 0.50F, z0, 2.74F, 0.58F, z1, 0.56F, 0.42F, 0.20F, 0.0F, MAT_METAL);

        addBoxLit(b, -0.92F, 0.14F, z0, -0.78F, 0.26F, z1, 0.72F, 0.64F, 0.52F, 0.0F, MAT_METAL);
        addBoxLit(b, 0.78F, 0.14F, z0, 0.92F, 0.26F, z1, 0.72F, 0.64F, 0.52F, 0.0F, MAT_METAL);
        float step = bayLen / 8.0F;
        for (int s = 0; s < 8; s++) {
            float sz = z0 + s * step + step * 0.28F;
            addBoxLit(b, -1.28F, 0.10F, sz, 1.28F, 0.19F, sz + 0.36F, 0.24F, 0.17F, 0.11F, 0.0F, MAT_MATTE);
        }

        addBoxLit(b, -1.65F, -8.6F, zCenter - 0.92F, 1.65F, -4.6F, zCenter + 0.92F, 0.17F, 0.16F, 0.20F, 0.0F, MAT_MATTE);
        addBoxLit(b, -1.45F, -4.6F, zCenter - 0.78F, 1.45F, -1.15F, zCenter + 0.78F, 0.20F, 0.19F, 0.23F, 0.0F, MAT_MATTE);
        addBoxLit(b, -1.58F, -1.35F, zCenter - 0.86F, 1.58F, -1.15F, zCenter + 0.86F, 0.64F, 0.48F, 0.22F, 0.0F, MAT_METAL);
        addBoxLit(b, -2.35F, -1.15F, zCenter - 1.15F, 2.35F, -0.58F, zCenter + 1.15F, 0.25F, 0.23F, 0.27F, 0.0F, MAT_MATTE);

        float[][] steps = {
                { 0.78F, 1.85F, -3.55F },
                { 1.85F, 3.15F, -2.05F },
                { 3.15F, 6.85F, -1.25F },
                { 6.85F, 8.15F, -2.05F },
                { 8.15F, 9.22F, -3.55F }
        };
        for (float[] st : steps) {
            float az0 = zCenter + st[0];
            float az1 = zCenter + st[1];
            float yBot = st[2];
            addBoxLit(b, -2.35F, yBot, az0, -1.75F, -0.58F, az1, 0.19F, 0.18F, 0.22F, 0.0F, MAT_MATTE);
            addBoxLit(b, 1.75F, yBot, az0, 2.35F, -0.58F, az1, 0.19F, 0.18F, 0.22F, 0.0F, MAT_MATTE);
        }

        if (hasCatenaryPortal) {
            float pz0 = zCenter - 0.08F;
            float pz1 = zCenter + 0.08F;
            addBoxLit(b, -2.80F, 0.0F, pz0, -2.64F, 5.42F, pz1, 0.36F, 0.28F, 0.16F, 0.0F, MAT_METAL);
            addBoxLit(b, 2.64F, 0.0F, pz0, 2.80F, 5.42F, pz1, 0.36F, 0.28F, 0.16F, 0.0F, MAT_METAL);
            addBoxLit(b, -2.80F, 5.30F, pz0, 2.80F, 5.48F, pz1, 0.44F, 0.34F, 0.18F, 0.0F, MAT_METAL);
        }

        buildVoxelLanternPost(b, -2.58F, zCenter, 1.0F);
        buildVoxelLanternPost(b, 2.58F, zCenter, -1.0F);
    }

    private static void buildVoxelLanternPost(BufferBuilder b, float x, float z, float inwardSign) {
        addBoxLit(b, x - 0.14F, 0.0F, z - 0.14F, x + 0.14F, 0.52F, z + 0.14F, 0.28F, 0.22F, 0.14F, 0.0F, MAT_METAL);
        addBoxLit(b, x - 0.05F, 0.52F, z - 0.05F, x + 0.05F, 3.34F, z + 0.05F, 0.44F, 0.34F, 0.18F, 0.0F, MAT_METAL);
        float armEnd = x + inwardSign * 0.42F;
        addBoxLit(b, Math.min(x, armEnd), 3.22F, z - 0.05F, Math.max(x, armEnd), 3.32F, z + 0.05F, 0.55F, 0.42F, 0.21F, 0.0F, MAT_METAL);
        float lx = x + inwardSign * 0.36F;
        addBoxLit(b, lx - 0.14F, 2.88F, z - 0.14F, lx + 0.14F, 3.16F, z + 0.14F, 1.00F, 0.88F, 0.54F, 0.95F, MAT_METAL);
        addBoxLit(b, lx - 0.19F, 3.16F, z - 0.19F, lx + 0.19F, 3.24F, z + 0.19F, 0.36F, 0.28F, 0.16F, 0.0F, MAT_METAL);
    }

    private static void buildVoxelLocomotive(BufferBuilder b, float zStart, float time) {
        float bob = Mth.sin(time * 2.4F) * 0.020F;
        float z0 = zStart;
        float z1 = zStart + 12.3F;
        float wheelAngle = time * 8.5F;

        addBoxLit(b, -1.28F, 0.36F + bob, z0 + 1.5F, 1.28F, 0.84F + bob, z1 - 0.2F, 0.10F, 0.10F, 0.13F, 0.0F, MAT_MATTE);
        for (int w = 0; w < 4; w++) {
            float wz = z0 + 2.6F + w * 2.55F;
            buildWheelPair(b, wz, 0.48F + bob, 0.36F, wheelAngle);
        }
        float rodOffY = Mth.sin(wheelAngle) * 0.11F;
        float rodOffZ = Mth.cos(wheelAngle) * 0.11F;
        addBoxLit(b, -1.42F, 0.44F + bob + rodOffY, z0 + 2.5F + rodOffZ, -1.34F, 0.52F + bob + rodOffY, z0 + 10.3F + rodOffZ, 0.72F, 0.54F, 0.24F, 0.0F, MAT_METAL);
        addBoxLit(b, 1.34F, 0.44F + bob + rodOffY, z0 + 2.5F + rodOffZ, 1.42F, 0.52F + bob + rodOffY, z0 + 10.3F + rodOffZ, 0.72F, 0.54F, 0.24F, 0.0F, MAT_METAL);

        addBoxLit(b, -1.40F, 0.84F + bob, z0 + 2.2F, 1.40F, 2.78F + bob, z1, 0.15F, 0.16F, 0.25F, 0.0F, MAT_MATTE);

        addSlopedNose(b, -1.24F, 1.24F, 0.84F + bob, 2.16F + bob, z0 + 0.15F, z0 + 2.20F, 0.17F, 0.18F, 0.27F);
        addSlopedNose(b, -1.30F, 1.30F, 0.32F + bob, 0.84F + bob, z0 - 0.50F, z0 + 1.40F, 0.62F, 0.46F, 0.22F);
        addBoxLit(b, -0.12F, 0.86F + bob, z0 + 0.10F, 0.12F, 2.08F + bob, z0 + 1.75F, 0.78F, 0.60F, 0.26F, 0.0F, MAT_METAL);

        addBoxLit(b, -1.04F, 2.14F + bob, z0 + 2.08F, -0.12F, 2.56F + bob, z0 + 2.22F, 1.00F, 0.88F, 0.56F, 0.95F, MAT_METAL);
        addBoxLit(b, 0.12F, 2.14F + bob, z0 + 2.08F, 1.04F, 2.56F + bob, z0 + 2.22F, 1.00F, 0.88F, 0.56F, 0.95F, MAT_METAL);

        addBoxLit(b, -0.42F, 1.20F + bob, z0 + 0.12F, 0.42F, 1.80F + bob, z0 + 0.30F, 0.76F, 0.58F, 0.24F, 0.0F, MAT_METAL);
        addBoxLit(b, -0.28F, 1.30F + bob, z0 + 0.06F, 0.28F, 1.70F + bob, z0 + 0.22F, 1.00F, 0.94F, 0.74F, 1.0F, MAT_METAL);

        addBoxLit(b, -1.43F, 1.44F + bob, z0 + 2.15F, 1.43F, 1.58F + bob, z1 + 0.02F, 0.78F, 0.58F, 0.25F, 0.0F, MAT_METAL);
        addBoxLit(b, -1.42F, 2.56F + bob, z0 + 2.15F, 1.42F, 2.68F + bob, z1 + 0.02F, 0.74F, 0.56F, 0.24F, 0.0F, MAT_METAL);

        for (int i = 0; i < 4; i++) {
            float wz = z0 + 3.2F + i * 2.15F;
            addBoxLit(b, -1.43F, 1.78F + bob, wz - 0.08F, 1.43F, 2.38F + bob, wz + 1.24F, 0.68F, 0.50F, 0.22F, 0.0F, MAT_METAL);
            addBoxLit(b, -1.45F, 1.86F + bob, wz, 1.45F, 2.30F + bob, wz + 1.16F, 1.00F, 0.86F, 0.50F, 0.95F, MAT_METAL);
        }

        addBoxLit(b, -1.20F, 2.78F + bob, z0 + 2.5F, 1.20F, 3.16F + bob, z1 - 0.2F, 0.20F, 0.19F, 0.26F, 0.0F, MAT_MATTE);
        addBoxLit(b, -0.32F, 3.16F + bob, z0 + 3.2F, 0.32F, 3.28F + bob, z1 - 0.5F, 0.72F, 0.54F, 0.24F, 0.0F, MAT_METAL);
        addBoxLit(b, -0.26F, 3.16F + bob, z0 + 4.0F, 0.26F, 3.72F + bob, z0 + 4.52F, 0.20F, 0.19F, 0.23F, 0.0F, MAT_METAL);
        addBoxLit(b, -0.34F, 3.68F + bob, z0 + 3.92F, 0.34F, 3.82F + bob, z0 + 4.60F, 0.76F, 0.58F, 0.25F, 0.0F, MAT_METAL);

        float pz = z1 - 2.2F;
        addSlopedBeam(b, -0.52F, -0.44F, pz, pz - 0.80F, 3.25F + bob, 4.22F + bob, 4.30F + bob, 0.56F, 0.42F, 0.20F);
        addSlopedBeam(b, 0.44F, 0.52F, pz, pz - 0.80F, 3.25F + bob, 4.22F + bob, 4.30F + bob, 0.56F, 0.42F, 0.20F);
        addSlopedBeam(b, -0.52F, -0.44F, pz - 0.80F, pz, 4.22F + bob, 5.14F + bob, 5.20F + bob, 0.56F, 0.42F, 0.20F);
        addSlopedBeam(b, 0.44F, 0.52F, pz - 0.80F, pz, 4.22F + bob, 5.14F + bob, 5.20F + bob, 0.56F, 0.42F, 0.20F);
        addBoxLit(b, -1.14F, 5.14F + bob, pz - 0.06F, 1.14F, 5.22F + bob, pz + 0.06F, 0.68F, 0.52F, 0.24F, 0.0F, MAT_METAL);

        addBoxLit(b, -0.94F, 0.88F + bob, z1, 0.94F, 2.68F + bob, z1 + 1.05F, 0.09F, 0.09F, 0.12F, 0.0F, MAT_MATTE);
    }

    private static void buildVoxelCarriage(BufferBuilder b, float zStart, int carIdx, boolean tailCar, float time) {
        float bob = Mth.sin(time * 2.4F + carIdx * 0.75F) * 0.020F;
        float len = tailCar ? 10.4F : 11.0F;
        float z0 = zStart;
        float z1 = zStart + len;
        float wheelAngle = time * 8.5F;

        addBoxLit(b, -1.26F, 0.36F + bob, z0 + 0.35F, 1.26F, 0.84F + bob, z1 - 0.35F, 0.10F, 0.10F, 0.13F, 0.0F, MAT_MATTE);
        for (int w = 0; w < 4; w++) {
            buildWheelPair(b, z0 + 1.4F + w * 2.5F, 0.46F + bob, 0.34F, wheelAngle);
        }

        addBoxLit(b, -1.38F, 0.84F + bob, z0, 1.38F, 2.76F + bob, z1, 0.16F, 0.16F, 0.24F, 0.0F, MAT_MATTE);
        addBoxLit(b, -1.41F, 1.38F + bob, z0 - 0.02F, 1.41F, 1.52F + bob, z1 + 0.02F, 0.76F, 0.58F, 0.24F, 0.0F, MAT_METAL);
        addBoxLit(b, -1.40F, 2.54F + bob, z0 - 0.02F, 1.40F, 2.66F + bob, z1 + 0.02F, 0.72F, 0.54F, 0.23F, 0.0F, MAT_METAL);

        addBoxLit(b, -1.18F, 2.76F + bob, z0 + 0.15F, 1.18F, 3.10F + bob, z1 - 0.15F, 0.20F, 0.19F, 0.25F, 0.0F, MAT_MATTE);
        addBoxLit(b, -0.62F, 3.10F + bob, z0 + 0.6F, 0.62F, 3.24F + bob, z1 - 0.6F, 0.23F, 0.21F, 0.27F, 0.0F, MAT_MATTE);
        addBoxLit(b, -0.18F, 3.24F + bob, z0 + 0.8F, 0.18F, 3.32F + bob, z1 - 0.8F, 0.72F, 0.54F, 0.23F, 0.0F, MAT_METAL);

        int winCount = tailCar ? 4 : 5;
        for (int i = 0; i < winCount; i++) {
            float wz = z0 + 0.90F + i * 2.02F;
            addBoxLit(b, -1.40F, 1.64F + bob, wz - 0.08F, 1.40F, 2.40F + bob, wz + 1.32F, 0.64F, 0.48F, 0.22F, 0.0F, MAT_METAL);
            addBoxLit(b, -1.42F, 1.72F + bob, wz, 1.42F, 2.32F + bob, wz + 1.24F, 1.00F, 0.86F, 0.52F, 0.95F, MAT_METAL);
            addBoxLit(b, -1.44F, 1.72F + bob, wz + 0.58F, 1.44F, 2.32F + bob, wz + 0.66F, 0.64F, 0.48F, 0.22F, 0.0F, MAT_METAL);
        }

        if (!tailCar) {
            addBoxLit(b, -0.94F, 0.88F + bob, z1, 0.94F, 2.68F + bob, z1 + 1.05F, 0.09F, 0.09F, 0.12F, 0.0F, MAT_MATTE);
        } else {
            addBoxLit(b, -1.16F, 0.84F + bob, z1, 1.16F, 1.42F + bob, z1 + 1.10F, 0.68F, 0.50F, 0.23F, 0.0F, MAT_METAL);
            addBoxLit(b, -1.04F, 1.56F + bob, z1 - 0.04F, -0.70F, 1.88F + bob, z1 + 0.08F, 0.95F, 0.30F, 0.20F, 0.95F, MAT_METAL);
            addBoxLit(b, 0.70F, 1.56F + bob, z1 - 0.04F, 1.04F, 1.88F + bob, z1 + 0.08F, 0.95F, 0.30F, 0.20F, 0.95F, MAT_METAL);
        }
    }

    private static void buildWheelPair(BufferBuilder b, float z, float cy, float rad, float angle) {
        for (int side = -1; side <= 1; side += 2) {
            float x0 = side > 0 ? 1.18F : -1.36F;
            float x1 = side > 0 ? 1.36F : -1.18F;
            addBoxLit(b, x0, cy - rad, z - rad, x1, cy + rad, z + rad, 0.26F, 0.22F, 0.18F, 0.0F, MAT_METAL);
            float sx = side > 0 ? x1 + 0.01F : x0 - 0.01F;
            float dx = Mth.cos(angle) * rad * 0.62F;
            float dy = Mth.sin(angle) * rad * 0.62F;
            addBoxLit(b, Math.min(x0, sx), cy - 0.07F + dy, z - 0.07F + dx,
                    Math.max(x1, sx), cy + 0.07F + dy, z + 0.07F + dx,
                    0.72F, 0.54F, 0.24F, 0.0F, MAT_METAL);
        }
    }

    private static void addSlopedNose(BufferBuilder b, float x0, float x1, float yBot, float yTop,
            float zFront, float zBack, float r, float g, float bl) {
        addQuadLit(b, x0, yBot, zFront, x1, yBot, zFront, x1, yTop, zBack, x0, yTop, zBack, r, g, bl, 0.0F, MAT_MATTE);
        addQuadLit(b, x0, yBot, zBack, x1, yBot, zBack, x1, yBot, zFront, x0, yBot, zFront, r, g, bl, 0.0F, MAT_MATTE);
        addQuadLit(b, x0, yBot, zFront, x0, yTop, zBack, x0, yBot, zBack, x0, yBot, zBack, r, g, bl, 0.0F, MAT_MATTE);
        addQuadLit(b, x1, yBot, zFront, x1, yBot, zBack, x1, yTop, zBack, x1, yTop, zBack, r, g, bl, 0.0F, MAT_MATTE);
    }

    private static void addSlopedBeam(BufferBuilder b, float x0, float x1, float z0, float z1,
            float yBot0, float yBot1, float yTop, float r, float g, float bl) {
        addQuadLit(b, x0, yBot0, z0, x1, yBot0, z0, x1, yBot1, z1, x0, yBot1, z1, r, g, bl, 0.0F, MAT_MATTE);
        addQuadLit(b, x0, yBot0, z0, x0, yBot1, z1, x0, yTop, z1, x0, yTop, z0, r, g, bl, 0.0F, MAT_MATTE);
        addQuadLit(b, x1, yBot0, z0, x1, yTop, z0, x1, yTop, z1, x1, yBot1, z1, r, g, bl, 0.0F, MAT_MATTE);
    }

    // ═════════════════════════════════════════════════════════════════════
    // Voxel Smoke Cubes, Peaceful Fireflies & Pixel Celebration Fireworks
    // ═════════════════════════════════════════════════════════════════════

    private static void buildVoxelSmokePlume(BufferBuilder b, float time, float locoBob) {
        float chimneyY = 3.88F + locoBob;
        float chimneyZ = -11.55F;
        for (int i = 0; i < 18; i++) {
            float age = frac(time * 0.36F + i / 18.0F);
            float sx = Mth.sin(time * 1.2F + i * 1.1F) * 0.32F * age;
            float sy = chimneyY + age * 4.2F;
            float sz = chimneyZ + age * 22.0F;
            float half = 0.24F * (1.0F - age * 0.55F) + 0.10F * (float) Math.sin(age * Math.PI);
            float alpha = (float) Math.sin(age * Math.PI) * 0.28F;
            addTranslucentCube(b, sx - half, sy - half, sz - half, sx + half, sy + half, sz + half,
                    0.82F, 0.80F, 0.78F, alpha);
        }
    }

    private static void buildRestrainedEffects(BufferBuilder b, float time, Vector3f right, Vector3f up,
            float eyeZ, float locoBob, boolean waitingForContinue, float celebrationTime) {
        // 1. Subtle soft headlamp cone
        float hz0 = -15.7F;
        float hy = 1.50F + locoBob;
        float hz1 = hz0 - 15.0F;
        addAdditiveQuad(b, -0.24F, hy, hz0, 0.10F, 0.24F, hy, hz0, 0.10F,
                2.6F, hy - 0.40F, hz1, 0.0F, -2.6F, hy - 0.40F, hz1, 0.0F, 1.00F, 0.88F, 0.56F);

        // 2. Calm gentle sea-mist ribbons
        for (int i = 0; i < 10; i++) {
            float s1 = frac((float) Math.sin(i * 41.3F) * 19384.2F);
            float s2 = frac((float) Math.sin(i * 93.7F) * 38192.4F);
            float cx = (s1 - 0.5F) * 85.0F;
            if (Math.abs(cx) < 6.0F) cx += cx >= 0 ? 7.0F : -7.0F;
            float cy = -7.1F + s2 * 1.4F;
            float cz = -85.0F + ((s2 * 115.0F + time * 1.8F) % 115.0F);
            float halfW = 7.0F + s1 * 5.0F;
            addAdditiveQuad(b,
                    cx - halfW, cy, cz - 3.0F, 0.025F,
                    cx + halfW, cy, cz - 3.0F, 0.025F,
                    cx + halfW, cy, cz + 3.0F, 0.025F,
                    cx - halfW, cy, cz + 3.0F, 0.025F,
                    0.46F, 0.56F, 0.80F);
        }

        // 3. Soft restrained lantern halos
        final float bayLen = 10.0F;
        float scrollZ = (time * 5.2F) % bayLen;
        for (int i = -9; i <= 4; i++) {
            float lz = i * bayLen + scrollZ;
            float distFade = Mth.clamp(1.0F - (Math.abs(lz - eyeZ) / 90.0F), 0.15F, 1.0F);
            addSquarePixel(b, -2.22F, 3.02F, lz, 0.42F, right, up, 1.00F, 0.86F, 0.48F, 0.22F * distFade);
            addSquarePixel(b, 2.22F, 3.02F, lz, 0.42F, right, up, 1.00F, 0.86F, 0.48F, 0.22F * distFade);
        }

        // 4. 45 Calm crisp square pixel fireflies
        for (int i = 0; i < 45; i++) {
            float s1 = frac((float) Math.sin(i * 12.9898F) * 43758.5453F);
            float s2 = frac((float) Math.sin(i * 78.233F) * 29183.2143F);
            float s3 = frac((float) Math.sin(i * 45.164F) * 19283.7192F);

            float speed = 0.55F + s1 * 0.95F;
            float px = (s1 - 0.5F) * 28.0F + Mth.sin(time * 0.45F + i) * 0.65F;
            float py = -3.8F + ((s2 * 14.0F + time * 0.28F * speed) % 14.0F);
            float pz = -46.0F + ((s3 * 62.0F + time * 1.4F * speed) % 62.0F);

            float twinkle = 0.40F + 0.60F * Mth.sin(time * (1.6F + s2 * 1.8F) + i * 1.9F);
            float size = 0.055F + s3 * 0.065F;
            addSquarePixel(b, px, py, pz, size, right, up, 1.00F, 0.85F, 0.48F, 0.48F * twinkle);
        }

        // 5. 1st Anniversary Celebration 3D Pixel Fireworks (triggered on entering menu)
        if (!waitingForContinue && celebrationTime >= 0.0F) {
            emitPixelFirework(b, celebrationTime, 0.35F, 6.5F, -32.0F, 9.2F, 1, right, up, 1.00F, 0.89F, 0.56F);
            emitPixelFirework(b, celebrationTime, 0.95F, 14.0F, -42.0F, 11.0F, 2, right, up, 1.00F, 0.68F, 0.82F);
            emitPixelFirework(b, celebrationTime, 1.55F, 2.0F, -38.0F, 10.2F, 3, right, up, 0.61F, 0.88F, 1.00F);

            // Subtle sparse ambient firework every 9.5s while resting in main menu
            if (celebrationTime > 4.5F) {
                float cycle = (celebrationTime - 4.5F) % 9.5F;
                int cycleIdx = (int) ((celebrationTime - 4.5F) / 9.5F);
                float fx = 4.0F + ((cycleIdx * 7) % 12);
                float fz = -36.0F - ((cycleIdx * 5) % 14);
                emitPixelFirework(b, cycle, 0.5F, fx, fz, 10.0F, 10 + cycleIdx, right, up,
                        cycleIdx % 2 == 0 ? 1.00F : 0.65F, 0.88F, cycleIdx % 2 == 0 ? 0.55F : 1.00F);
            }
        }
    }

    private static void emitPixelFirework(BufferBuilder b, float clock, float launchAt,
            float x, float z, float peakY, int seed, Vector3f right, Vector3f up,
            float cr, float cg, float cb) {
        float burstAt = launchAt + 0.55F;
        if (clock < launchAt || clock > burstAt + 1.50F) {
            return;
        }
        float startY = -5.5F;
        if (clock < burstAt) {
            float p = (clock - launchAt) / 0.55F;
            float eased = 1.0F - (1.0F - p) * (1.0F - p);
            float y = Mth.lerp(eased, startY, peakY);
            addSquarePixel(b, x, y, z, 0.14F, right, up, 1.00F, 0.92F, 0.65F, 0.90F);
            for (int t = 1; t <= 4; t++) {
                float ty = Mth.lerp(Math.max(0.0F, eased - t * 0.045F), startY, peakY);
                addSquarePixel(b, x, ty, z, 0.09F, right, up, cr, cg, cb, 0.65F * (1.0F - t * 0.20F));
            }
            return;
        }

        // Burst into 24 crisp square pixel sparks with gentle gravity arc
        float age = clock - burstAt;
        float life = 1.0F - (age / 1.50F);
        float alpha = Mth.clamp(life * 0.92F, 0.0F, 0.92F);
        float speedScale = (float) Math.sqrt(age) * 4.2F;
        float drop = age * age * 1.45F;

        for (int i = 0; i < 24; i++) {
            float s1 = frac((float) Math.sin((i + seed * 31) * 12.9898F) * 43758.5453F);
            float s2 = frac((float) Math.sin((i + seed * 17) * 78.233F) * 29183.2143F);
            float theta = s1 * (float) (Math.PI * 2.0);
            float phi = (s2 - 0.5F) * (float) Math.PI;
            float cosPhi = Mth.cos(phi);
            float rScale = 0.72F + 0.38F * frac(s1 + s2);

            float sx = x + Mth.cos(theta) * cosPhi * speedScale * rScale;
            float sy = peakY + Mth.sin(phi) * speedScale * rScale - drop;
            float sz = z + Mth.sin(theta) * cosPhi * speedScale * rScale;
            float twinkle = 0.65F + 0.35F * Mth.sin(age * 16.0F + i * 2.3F);
            float size = (i % 3 == 0 ? 0.14F : 0.10F) * (0.45F + 0.55F * life);
            addSquarePixel(b, sx, sy, sz, size, right, up, cr, cg, cb, alpha * twinkle);
        }
    }

    // ═════════════════════════════════════════════════════════════════════
    // Vertex Helpers
    // ═════════════════════════════════════════════════════════════════════

    private static void addBoxLit(BufferBuilder b, float x0, float y0, float z0, float x1, float y1, float z1,
            float r, float g, float bl, float emissive, float matType) {
        addQuadLit(b, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, r, g, bl, emissive, matType);
        addQuadLit(b, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r, g, bl, emissive, matType);
        addQuadLit(b, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, r, g, bl, emissive, matType);
        addQuadLit(b, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, bl, emissive, matType);
        addQuadLit(b, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r, g, bl, emissive, matType);
        addQuadLit(b, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, r, g, bl, emissive, matType);
    }

    private static void addQuadLit(BufferBuilder b,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float r, float g, float bl, float emissive, float matType) {
        float cr = Mth.clamp(r, 0.0F, 1.0F);
        float cg = Mth.clamp(g, 0.0F, 1.0F);
        float cb = Mth.clamp(bl, 0.0F, 1.0F);
        b.addVertex(x0, y0, z0).setUv(emissive, matType).setColor(cr, cg, cb, 1.0F);
        b.addVertex(x1, y1, z1).setUv(emissive, matType).setColor(cr, cg, cb, 1.0F);
        b.addVertex(x2, y2, z2).setUv(emissive, matType).setColor(cr, cg, cb, 1.0F);
        b.addVertex(x3, y3, z3).setUv(emissive, matType).setColor(cr, cg, cb, 1.0F);
    }

    private static void addTranslucentCube(BufferBuilder b, float x0, float y0, float z0,
            float x1, float y1, float z1, float r, float g, float bl, float a) {
        addColorQuad(b, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, r, g, bl, a);
        addColorQuad(b, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r * 0.80F, g * 0.80F, bl * 0.80F, a);
        addColorQuad(b, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, r * 0.90F, g * 0.90F, bl * 0.90F, a);
        addColorQuad(b, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r * 0.92F, g * 0.92F, bl * 0.92F, a);
        addColorQuad(b, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r * 0.85F, g * 0.85F, bl * 0.85F, a);
        addColorQuad(b, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, r * 0.95F, g * 0.95F, bl * 0.95F, a);
    }

    private static void addColorQuad(BufferBuilder b,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float r, float g, float bl, float a) {
        b.addVertex(x0, y0, z0).setColor(r, g, bl, a);
        b.addVertex(x1, y1, z1).setColor(r, g, bl, a);
        b.addVertex(x2, y2, z2).setColor(r, g, bl, a);
        b.addVertex(x3, y3, z3).setColor(r, g, bl, a);
    }

    private static void addAdditiveQuad(BufferBuilder b,
            float x0, float y0, float z0, float a0,
            float x1, float y1, float z1, float a1,
            float x2, float y2, float z2, float a2,
            float x3, float y3, float z3, float a3,
            float r, float g, float bl) {
        b.addVertex(x0, y0, z0).setColor(r, g, bl, a0);
        b.addVertex(x1, y1, z1).setColor(r, g, bl, a1);
        b.addVertex(x2, y2, z2).setColor(r, g, bl, a2);
        b.addVertex(x3, y3, z3).setColor(r, g, bl, a3);
    }

    private static void addSquarePixel(BufferBuilder b, float cx, float cy, float cz, float halfSize,
            Vector3f right, Vector3f up, float r, float g, float bl, float alpha) {
        float rx = right.x * halfSize, ry = right.y * halfSize, rz = right.z * halfSize;
        float ux = up.x * halfSize, uy = up.y * halfSize, uz = up.z * halfSize;
        b.addVertex(cx - rx - ux, cy - ry - uy, cz - rz - uz).setColor(r, g, bl, alpha);
        b.addVertex(cx + rx - ux, cy + ry - uy, cz + rz - uz).setColor(r, g, bl, alpha);
        b.addVertex(cx + rx + ux, cy + ry + uy, cz + rz + uz).setColor(r, g, bl, alpha);
        b.addVertex(cx - rx + ux, cy - ry + uy, cz - rz + uz).setColor(r, g, bl, alpha);
    }

    private static float bezier(float t, float p0, float p1, float p2) {
        float u = 1.0F - t;
        return u * u * p0 + 2.0F * u * t * p1 + t * t * p2;
    }

    private static float frac(float v) {
        return v - (float) Math.floor(v);
    }

    private static float easeInOutCubic(float t) {
        t = Mth.clamp(t, 0.0F, 1.0F);
        return t < 0.5F ? 4.0F * t * t * t : 1.0F - (float) Math.pow(-2.0F * t + 2.0F, 3.0F) / 2.0F;
    }
}
