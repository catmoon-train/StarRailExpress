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
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.logging.LogUtils;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREClientConfig;
import net.exmo.sre.loading.TitleGeometryPrimitives.LitQuadSink;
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
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.slf4j.Logger;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.Optional;

@Environment(EnvType.CLIENT)
public final class AnniversaryTitleSceneRenderer {

    private static final Logger LOGGER = LogUtils.getLogger();

    private static final int PERF_MAX_W = 1280;
    private static final int PERF_MAX_H = 720;
    private static final int HQ_MAX_W = 1920;
    private static final int HQ_MAX_H = 1080;

    private static final Matrix4f SCRATCH_OLD_PROJ = new Matrix4f();
    private static final Matrix4f SCRATCH_ID = new Matrix4f();
    private static final Matrix4f SCRATCH_PROJ = new Matrix4f();
    private static final Matrix4f SCRATCH_VIEW = new Matrix4f();
    private static final Matrix4f SCRATCH_VP = new Matrix4f();
    private static final Vector3f SCRATCH_FWD = new Vector3f();
    private static final Vector3f SCRATCH_RIGHT = new Vector3f();
    private static final Vector3f SCRATCH_UP = new Vector3f();
    private static final Vector4f SCRATCH_GATE_POS = new Vector4f();
    private static final CameraState SCRATCH_CAM = new CameraState();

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

        float rawIntro = waitingForContinue ? 0.0F : Mth.clamp(introProgress, 0.0F, 1.0F);
        float riftCrack = waitingForContinue ? 0.0F : smoothstep(0.08F, 0.44F, rawIntro);
        float shatter = waitingForContinue ? 0.0F : smoothstep(0.10F, 0.66F, rawIntro);
        float cosmic = waitingForContinue ? 0.0F : smoothstep(0.22F, 0.74F, rawIntro);
        float railGrow = waitingForContinue ? 0.0F : smoothstep(0.34F, 0.70F, rawIntro);
        float trainTransform = waitingForContinue ? 0.0F : smoothstep(0.40F, 0.78F, rawIntro);
        float wormhole = waitingForContinue ? 0.0F : smoothstep(0.32F, 0.88F, rawIntro);

        if (sky == null || world == null || composite == null) {
            return renderDirectPositionColorFallback(g, guiW, guiH, timeSec, rawIntro,
                    riftCrack, shatter, cosmic, railGrow, trainTransform, wormhole,
                    flash, parallaxX, parallaxY, waitingForContinue, celebrationTime);
        }

        Minecraft mc = Minecraft.getInstance();
        int fbW = Math.max(64, mc.getMainRenderTarget().width);
        int fbH = Math.max(64, mc.getMainRenderTarget().height);
        boolean perfMode = isUltraPerfMode();
        int maxW = perfMode ? PERF_MAX_W : HQ_MAX_W;
        int maxH = perfMode ? PERF_MAX_H : HQ_MAX_H;
        float scaleDown = Math.min(1.0F, Math.min(maxW / (float) fbW, maxH / (float) fbH));
        int rtW = Math.max(64, (int) (fbW * scaleDown));
        int rtH = Math.max(64, (int) (fbH * scaleDown));

        g.flush();
        SCRATCH_OLD_PROJ.set(RenderSystem.getProjectionMatrix());
        RenderSystem.getModelViewStack().pushMatrix();

        float aspect = rtW / (float) Math.max(1, rtH);
        TitleSceneDirector.evaluate(timeSec, rawIntro, parallaxX, parallaxY, waitingForContinue,
                aspect, SCRATCH_CAM, SCRATCH_PROJ, SCRATCH_VIEW, SCRATCH_VP, SCRATCH_GATE_POS);

        float camYawOffset = parallaxX * 0.072F;
        float camPitchOffset = parallaxY * 0.045F;

        try {
            if (target == null) {
                target = new TextureTarget(rtW, rtH, true, Minecraft.ON_OSX);
                target.setClearColor(0.02F, 0.025F, 0.06F, 1.0F);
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

            // ── Pass 1: 全分辨率风格化星云夜空与金青星渊透镜 ─────────────
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.disableBlend();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

            RenderSystem.setProjectionMatrix(SCRATCH_ID, VertexSorting.ORTHOGRAPHIC_Z);
            RenderSystem.getModelViewStack().identity();
            RenderSystem.applyModelViewMatrix();

            sky.safeGetUniform("Time").set(timeSec);
            sky.safeGetUniform("Resolution").set((float) rtW, (float) rtH);
            sky.safeGetUniform("CameraAngles").set(camYawOffset, camPitchOffset);
            sky.safeGetUniform("IntroProgress").set(SCRATCH_CAM.easedIntro);
            sky.safeGetUniform("CosmicProgress").set(cosmic);
            sky.safeGetUniform("WormholeScreenPos").set(SCRATCH_CAM.whScreenX, SCRATCH_CAM.whScreenY);
            sky.safeGetUniform("WarpTension").set(Mth.clamp(warp, 0.0F, 1.0F));
            sky.safeGetUniform("RiftState").set(riftCrack, easeOutCubic(wormhole));
            RenderSystem.setShader(() -> sky);

            BufferBuilder skyBuf = Tesselator.getInstance().begin(
                    VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            skyBuf.addVertex(-1.0F, -1.0F, 0.0F).setUv(0.0F, 0.0F).setColor(-1);
            skyBuf.addVertex(1.0F, -1.0F, 0.0F).setUv(1.0F, 0.0F).setColor(-1);
            skyBuf.addVertex(1.0F, 1.0F, 0.0F).setUv(1.0F, 1.0F).setColor(-1);
            skyBuf.addVertex(-1.0F, 1.0F, 0.0F).setUv(0.0F, 1.0F).setColor(-1);
            drawIfNotEmpty(skyBuf);

            // ── Pass 2: 雕塑级 3D 列车、跨海圆拱桥与天体仪星门 ────────────
            RenderSystem.setProjectionMatrix(SCRATCH_PROJ, VertexSorting.DISTANCE_TO_ORIGIN);
            RenderSystem.getModelViewStack().identity().mul(SCRATCH_VIEW);
            RenderSystem.applyModelViewMatrix();

            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();

            float locoBob = TitleTrainModelBuilder.railPulseBob(timeSec, 0.0F);
            world.safeGetUniform("Time").set(timeSec);
            world.safeGetUniform("CameraPos").set(SCRATCH_CAM.eyeX, SCRATCH_CAM.eyeY, SCRATCH_CAM.eyeZ);
            world.safeGetUniform("HeadlampPos").set(0.0F, 1.98F + locoBob, -15.95F);
            world.safeGetUniform("CosmicProgress").set(cosmic);
            world.safeGetUniform("WormholePos").set(
                    TitleEnvironmentBuilder.GATE_X,
                    TitleEnvironmentBuilder.GATE_Y,
                    TitleEnvironmentBuilder.GATE_Z);
            RenderSystem.setShader(() -> world);

            BufferBuilder worldBuf = Tesselator.getInstance().begin(
                    VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            LitQuadSink sink = TitleGeometryPrimitives.bufferSink(worldBuf);
            buildWorldGeometry(sink, timeSec, shatter, cosmic, railGrow, trainTransform, wormhole);
            drawIfNotEmpty(worldBuf);

            // ── Pass 2b: 半透明立体蒸汽云团 ──────────────────────────────
            RenderSystem.depthMask(false);
            RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(GameRenderer::getPositionColorShader);

            BufferBuilder smokeBuf = Tesselator.getInstance().begin(
                    VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            TitleTrainModelBuilder.buildSteamPlume(smokeBuf, timeSec, cosmic);
            drawIfNotEmpty(smokeBuf);

            // ── Pass 2c: 体积探照灯光束、灯塔扫光、吸积流光与礼花 ────────
            RenderSystem.disableCull();
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);

            SCRATCH_FWD.set(SCRATCH_CAM.tgtX - SCRATCH_CAM.eyeX,
                    SCRATCH_CAM.tgtY - SCRATCH_CAM.eyeY,
                    SCRATCH_CAM.tgtZ - SCRATCH_CAM.eyeZ).normalize();
            SCRATCH_RIGHT.set(SCRATCH_FWD).cross(0.0F, 1.0F, 0.0F).normalize();
            SCRATCH_UP.set(SCRATCH_RIGHT).cross(SCRATCH_FWD).normalize();

            BufferBuilder fxBuf = Tesselator.getInstance().begin(
                    VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            TitleEnvironmentBuilder.buildEffects(fxBuf, timeSec, SCRATCH_RIGHT, SCRATCH_UP,
                    SCRATCH_CAM.eyeZ, waitingForContinue, celebrationTime,
                    riftCrack, shatter, cosmic, trainTransform, wormhole);
            drawIfNotEmpty(fxBuf);
        } finally {
            mc.getMainRenderTarget().bindWrite(true);
            RenderSystem.getModelViewStack().popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(SCRATCH_OLD_PROJ, VertexSorting.ORTHOGRAPHIC_Z);
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableCull();
            RenderSystem.disableScissor();
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }

        // ── Pass 3: 13-tap 双尺度柔和辉光 + 宽银幕变形炫光合成 ───────────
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
        composite.safeGetUniform("SunPos").set(0.78F + camYawOffset * 0.10F, 0.76F + camPitchOffset * 0.08F);
        composite.safeGetUniform("WormholeScreenPos").set(SCRATCH_CAM.whScreenX, SCRATCH_CAM.whScreenY);
        composite.safeGetUniform("CosmicProgress").set(cosmic);
        RenderSystem.setShader(() -> composite);

        Matrix4f m = g.pose().last().pose();
        BufferBuilder compBuf = Tesselator.getInstance().begin(
                VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        compBuf.addVertex(m, 0.0F, (float) guiH, 0.0F).setUv(0.0F, 0.0F).setColor(-1);
        compBuf.addVertex(m, (float) guiW, (float) guiH, 0.0F).setUv(1.0F, 0.0F).setColor(-1);
        compBuf.addVertex(m, (float) guiW, 0.0F, 0.0F).setUv(1.0F, 1.0F).setColor(-1);
        compBuf.addVertex(m, 0.0F, 0.0F, 0.0F).setUv(0.0F, 1.0F).setColor(-1);
        drawIfNotEmpty(compBuf);

        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableCull();
        return true;
    }

    static void buildWorldGeometry(LitQuadSink sink, float timeSec, float shatter, float cosmic,
            float railGrow, float trainTransform, float wormhole) {
        TitleEnvironmentBuilder.buildEnvironment(sink, timeSec, shatter, cosmic, railGrow, wormhole);
        TitleTrainModelBuilder.buildTrain(sink, timeSec, trainTransform);
    }

    private static void drawIfNotEmpty(BufferBuilder buf) {
        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }

    private static boolean renderDirectPositionColorFallback(GuiGraphics g, int guiW, int guiH,
            float timeSec, float rawIntro, float riftCrack, float shatter, float cosmic,
            float railGrow, float trainTransform, float wormhole,
            float flash, float parallaxX, float parallaxY, boolean waitingForContinue,
            float celebrationTime) {
        if (GameRenderer.getPositionColorShader() == null) {
            return false;
        }
        int topCol = cosmic > 0.5F ? 0xFF060A18 : 0xFF080E20;
        int botCol = cosmic > 0.5F ? 0xFF0C1226 : 0xFF1A1614;
        g.fillGradient(0, 0, guiW, guiH, topCol, botCol);
        g.flush();

        SCRATCH_OLD_PROJ.set(RenderSystem.getProjectionMatrix());
        RenderSystem.getModelViewStack().pushMatrix();
        try {
            float aspect = guiW / (float) Math.max(1, guiH);
            TitleSceneDirector.evaluate(timeSec, rawIntro, parallaxX, parallaxY, waitingForContinue,
                    aspect, SCRATCH_CAM, SCRATCH_PROJ, SCRATCH_VIEW, SCRATCH_VP, SCRATCH_GATE_POS);

            RenderSystem.setProjectionMatrix(SCRATCH_PROJ, VertexSorting.DISTANCE_TO_ORIGIN);
            RenderSystem.getModelViewStack().identity().mul(SCRATCH_VIEW);
            RenderSystem.applyModelViewMatrix();

            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(GameRenderer::getPositionColorShader);

            BufferBuilder worldBuf = Tesselator.getInstance().begin(
                    VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            LitQuadSink fallbackSink = TitleGeometryPrimitives.fallbackColorSink(
                    worldBuf, cosmic,
                    TitleEnvironmentBuilder.GATE_X,
                    TitleEnvironmentBuilder.GATE_Y,
                    TitleEnvironmentBuilder.GATE_Z);
            buildWorldGeometry(fallbackSink, timeSec, shatter, cosmic, railGrow, trainTransform, wormhole);
            drawIfNotEmpty(worldBuf);

            RenderSystem.depthMask(false);
            RenderSystem.defaultBlendFunc();
            BufferBuilder smokeBuf = Tesselator.getInstance().begin(
                    VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            TitleTrainModelBuilder.buildSteamPlume(smokeBuf, timeSec, cosmic);
            drawIfNotEmpty(smokeBuf);

            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            SCRATCH_FWD.set(SCRATCH_CAM.tgtX - SCRATCH_CAM.eyeX,
                    SCRATCH_CAM.tgtY - SCRATCH_CAM.eyeY,
                    SCRATCH_CAM.tgtZ - SCRATCH_CAM.eyeZ).normalize();
            SCRATCH_RIGHT.set(SCRATCH_FWD).cross(0.0F, 1.0F, 0.0F).normalize();
            SCRATCH_UP.set(SCRATCH_RIGHT).cross(SCRATCH_FWD).normalize();

            BufferBuilder fx = Tesselator.getInstance().begin(
                    VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            TitleEnvironmentBuilder.buildEffects(fx, timeSec, SCRATCH_RIGHT, SCRATCH_UP,
                    SCRATCH_CAM.eyeZ, waitingForContinue, celebrationTime,
                    riftCrack, shatter, cosmic, trainTransform, wormhole);
            drawIfNotEmpty(fx);
        } finally {
            RenderSystem.getModelViewStack().popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(SCRATCH_OLD_PROJ, VertexSorting.ORTHOGRAPHIC_Z);
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableCull();
            RenderSystem.disableScissor();
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }

        if (flash > 0.01F) {
            int a = Mth.clamp((int) (flash * 40.0F), 0, 80);
            g.fill(0, 0, guiW, guiH, (a << 24) | 0xF5D27A);
        }
        return true;
    }

    private static boolean isUltraPerfMode() {
        try {
            return SREClientConfig.instance().ultraPerfMode;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static float smoothstep(float edge0, float edge1, float x) {
        float t = Mth.clamp((x - edge0) / Math.max(0.0001F, edge1 - edge0), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    private static float easeInOutCubic(float t) {
        t = Mth.clamp(t, 0.0F, 1.0F);
        return t < 0.5F ? 4.0F * t * t * t : 1.0F - (float) Math.pow(-2.0F * t + 2.0F, 3.0F) / 2.0F;
    }

    private static float easeOutCubic(float t) {
        float f = 1.0F - Mth.clamp(t, 0.0F, 1.0F);
        return 1.0F - f * f * f;
    }

    static final class CameraState {
        float easedIntro;
        float eyeX;
        float eyeY;
        float eyeZ;
        float tgtX;
        float tgtY;
        float tgtZ;
        float fovDeg;
        float rollRad;
        float whScreenX;
        float whScreenY;
    }

    static final class TitleSceneDirector {
        private TitleSceneDirector() {
        }

        static void evaluate(float timeSec, float rawIntro, float parallaxX, float parallaxY,
                boolean waitingForContinue, float aspect,
                CameraState out, Matrix4f projOut, Matrix4f viewOut, Matrix4f vpOut, Vector4f gatePosOut) {
            float t = easeInOutCubic(rawIntro);
            out.easedIntro = t;

            float idleOrbit = Mth.sin(timeSec * 0.22F) * (waitingForContinue ? 0.85F : 0.32F);
            float idleBob = Mth.cos(timeSec * 0.31F) * 0.11F;
            float idleDepth = Mth.sin(timeSec * 0.16F) * (waitingForContinue ? 0.35F : 0.45F);

            float tremorEnv = waitingForContinue ? 0.0F
                    : (rawIntro > 0.10F && rawIntro < 0.56F
                            ? Mth.sin(((rawIntro - 0.10F) / 0.46F) * (float) Math.PI) * 0.065F
                            : 0.0F);
            float tremorX = tremorEnv * Mth.sin(timeSec * 41.0F);
            float tremorY = tremorEnv * Mth.cos(timeSec * 37.0F);

            out.eyeX = bezier(t, -14.8F, -12.0F, -10.4F) + parallaxX * 0.72F + idleOrbit + tremorX;
            out.eyeY = bezier(t, 9.6F, 2.6F, 3.8F) - parallaxY * 0.38F + idleBob + tremorY;
            out.eyeZ = bezier(t, 18.5F, 3.5F, 11.8F) + idleDepth;

            out.tgtX = bezier(t, -3.0F, -4.2F, -5.6F) + parallaxX * 1.15F;
            out.tgtY = bezier(t, 2.2F, 2.5F, 2.8F) - parallaxY * 0.80F;
            out.tgtZ = bezier(t, -16.0F, -21.0F, -22.0F);

            float pullBack = waitingForContinue ? 0.0F : Mth.sin(smoothstep(0.0F, 0.28F, rawIntro) * (float) Math.PI);
            float divePhase = smoothstep(0.14F, 0.94F, rawIntro);
            float diveEnvelope = waitingForContinue ? 0.0F : Mth.sin(divePhase * (float) Math.PI);
            out.fovDeg = (waitingForContinue ? 47.0F : Mth.lerp(t, 47.0F, 51.0F)) - pullBack * 2.0F + diveEnvelope * 9.5F;
            out.rollRad = (float) Math.toRadians(diveEnvelope * -3.6F + parallaxX * -0.50F);

            projOut.setPerspective((float) Math.toRadians(out.fovDeg), Math.max(0.2F, aspect), 0.15F, 280.0F);
            viewOut.identity()
                    .rotateZ(out.rollRad)
                    .lookAt(out.eyeX, out.eyeY, out.eyeZ, out.tgtX, out.tgtY, out.tgtZ, 0.0F, 1.0F, 0.0F);

            vpOut.set(projOut).mul(viewOut);
            gatePosOut.set(
                    TitleEnvironmentBuilder.GATE_X,
                    TitleEnvironmentBuilder.GATE_Y,
                    TitleEnvironmentBuilder.GATE_Z,
                    1.0F).mul(vpOut);

            float sx = 0.54F;
            float sy = 0.53F;
            if (gatePosOut.w > 0.001F) {
                sx = Mth.clamp((gatePosOut.x / gatePosOut.w) * 0.5F + 0.5F, -0.2F, 1.2F);
                sy = Mth.clamp((gatePosOut.y / gatePosOut.w) * 0.5F + 0.5F, -0.2F, 1.2F);
            }
            out.whScreenX = sx;
            out.whScreenY = sy;
        }

        private static float bezier(float t, float p0, float p1, float p2) {
            float u = 1.0F - t;
            return u * u * p0 + 2.0F * u * t * p1 + t * t * p2;
        }
    }
}
