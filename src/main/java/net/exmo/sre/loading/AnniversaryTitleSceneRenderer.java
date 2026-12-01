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
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

/**
 * 1st Anniversary 3D Title Scene Renderer.
 * <p>
 * Renders a full-3D starlit viaduct, animated StarRail Express train, celestial astrolabe,
 * volumetric headlamp beam, and 3D embers into an offscreen {@link TextureTarget} with custom
 * sky &amp; composite bloom/light-shaft core shaders, then composites cleanly onto the GUI.
 */
@Environment(EnvType.CLIENT)
public final class AnniversaryTitleSceneRenderer {

    private static final int MAX_TARGET_W = 1920;
    private static final int MAX_TARGET_H = 1080;

    private static final float FOG_R = 0.094F; // #181A2C
    private static final float FOG_G = 0.102F;
    private static final float FOG_B = 0.173F;

    private static ShaderInstance skyShader;
    private static ShaderInstance compositeShader;
    private static TextureTarget target;

    private static final Vector3f LIGHT_DIR = new Vector3f(0.55F, 0.72F, 0.42F).normalize();

    private AnniversaryTitleSceneRenderer() {
    }

    public static void register() {
        CoreShaderRegistrationCallback.EVENT.register(context -> {
            context.register(SRE.id("anniversary_sky"), DefaultVertexFormat.POSITION_TEX_COLOR,
                    loaded -> skyShader = loaded);
            context.register(SRE.id("anniversary_composite"), DefaultVertexFormat.POSITION_TEX_COLOR,
                    loaded -> compositeShader = loaded);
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

    public static boolean isReady() {
        return skyShader != null && compositeShader != null;
    }

    /**
     * Renders the 3D 1st-Anniversary world scene and composites it into {@code g}.
     *
     * @return {@code true} if rendered with shaders, {@code false} to allow fallback rendering.
     */
    public static boolean render(GuiGraphics g, int guiW, int guiH, float timeSec, float introProgress,
            float flash, float parallaxX, float parallaxY, boolean waitingForContinue) {
        if (!isReady() || guiW <= 0 || guiH <= 0) {
            return false;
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

        float easedIntro = easeOutCubic(Mth.clamp(introProgress, 0.0F, 1.0F));
        float camYawOffset = parallaxX * 0.088F;   // ~ +/- 5 deg
        float camPitchOffset = parallaxY * 0.052F; // ~ +/- 3 deg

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

            // ── Pass 1: Procedural Anniversary Sky Dome ──────────────────
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.disableBlend();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

            RenderSystem.setProjectionMatrix(new Matrix4f().identity(), VertexSorting.ORTHOGRAPHIC_Z);
            RenderSystem.getModelViewStack().identity();
            RenderSystem.applyModelViewMatrix();

            skyShader.safeGetUniform("Time").set(timeSec);
            skyShader.safeGetUniform("Resolution").set((float) rtW, (float) rtH);
            skyShader.safeGetUniform("CameraAngles").set(camYawOffset, camPitchOffset);
            skyShader.safeGetUniform("IntroProgress").set(waitingForContinue ? 0.0F : easedIntro);
            RenderSystem.setShader(() -> skyShader);

            BufferBuilder skyBuf = Tesselator.getInstance().begin(
                    VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            skyBuf.addVertex(-1.0F, -1.0F, 0.0F).setUv(0.0F, 0.0F).setColor(-1);
            skyBuf.addVertex(1.0F, -1.0F, 0.0F).setUv(1.0F, 0.0F).setColor(-1);
            skyBuf.addVertex(1.0F, 1.0F, 0.0F).setUv(1.0F, 1.0F).setColor(-1);
            skyBuf.addVertex(-1.0F, 1.0F, 0.0F).setUv(0.0F, 1.0F).setColor(-1);
            BufferUploader.drawWithShader(skyBuf.buildOrThrow());

            // ── Pass 2: 3D World Geometry ────────────────────────────────
            float aspect = rtW / (float) Math.max(1, rtH);
            RenderSystem.setProjectionMatrix(
                    new Matrix4f().setPerspective((float) Math.toRadians(52.0), aspect, 0.15F, 240.0F),
                    VertexSorting.DISTANCE_TO_ORIGIN);

            // Interpolate from high establishing orbit to hero trackside framing
            float idleOrbit = Mth.sin(timeSec * 0.22F) * 0.35F;
            float idleBob = Mth.cos(timeSec * 0.31F) * 0.14F;

            float eyeX = Mth.lerp(easedIntro, -14.5F, -9.5F) + parallaxX * 0.85F + idleOrbit;
            float eyeY = Mth.lerp(easedIntro, 10.2F, 3.85F) - parallaxY * 0.45F + idleBob;
            float eyeZ = Mth.lerp(easedIntro, 17.5F, 12.0F);

            float tgtX = Mth.lerp(easedIntro, 0.0F, -4.2F) + parallaxX * 1.65F;
            float tgtY = Mth.lerp(easedIntro, 2.4F, 2.55F) - parallaxY * 1.15F;
            float tgtZ = Mth.lerp(easedIntro, -14.0F, -10.0F);

            Matrix4f view = new Matrix4f().lookAt(eyeX, eyeY, eyeZ, tgtX, tgtY, tgtZ, 0.0F, 1.0F, 0.0F);
            RenderSystem.getModelViewStack().identity().mul(view);
            RenderSystem.applyModelViewMatrix();

            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(GameRenderer::getPositionColorShader);

            BufferBuilder worldBuf = Tesselator.getInstance().begin(
                    VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            buildOpaqueWorld(worldBuf, timeSec, eyeX, eyeY, eyeZ);
            BufferUploader.drawWithShader(worldBuf.buildOrThrow());

            // ── Pass 2b: Translucent & Additive Volumetric Effects ───────
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);

            Vector3f forward = new Vector3f(tgtX - eyeX, tgtY - eyeY, tgtZ - eyeZ).normalize();
            Vector3f camRight = new Vector3f(forward).cross(0.0F, 1.0F, 0.0F).normalize();
            Vector3f camUp = new Vector3f(camRight).cross(forward).normalize();

            BufferBuilder fxBuf = Tesselator.getInstance().begin(
                    VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            buildAdditiveEffects(fxBuf, timeSec, camRight, camUp, eyeX, eyeY, eyeZ);
            BufferUploader.drawWithShader(fxBuf.buildOrThrow());
        } finally {
            RenderSystem.getModelViewStack().popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(oldProjection, VertexSorting.ORTHOGRAPHIC_Z);
        }

        // ── Pass 3: Post-Processing Composite onto Main GUI ──────────────
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        // setDefaultUniforms overwrites Sampler0 from RenderSystem's texture slot 0
        RenderSystem.setShaderTexture(0, target.getColorTextureId());
        compositeShader.safeGetUniform("TexelSize").set(1.0F / target.width, 1.0F / target.height);
        compositeShader.safeGetUniform("Time").set(timeSec);
        compositeShader.safeGetUniform("Flash").set(Mth.clamp(flash, 0.0F, 1.0F));
        compositeShader.safeGetUniform("VignetteStrength").set(waitingForContinue ? 0.85F : 1.0F);
        compositeShader.safeGetUniform("SunPos").set(0.76F + camYawOffset * 0.12F, 0.72F + camPitchOffset * 0.10F);
        RenderSystem.setShader(() -> compositeShader);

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

    // ═════════════════════════════════════════════════════════════════════
    // 3D Scene Geometry Builders
    // ═════════════════════════════════════════════════════════════════════

    private static void buildOpaqueWorld(BufferBuilder b, float time, float eyeX, float eyeY, float eyeZ) {
        // 1. Starlit reflective sea / cloud basin
        buildSeaPlane(b, time, eyeX, eyeY, eyeZ);

        // 2. Scrolling Stone & Brass Viaduct
        final float bayLen = 10.0F;
        float scrollZ = (time * 5.2F) % bayLen;
        for (int i = -9; i <= 5; i++) {
            float zCenter = i * bayLen + scrollZ;
            buildViaductBay(b, zCenter, bayLen, eyeX, eyeY, eyeZ);
        }

        // 3. Hero StarRail Express Train (facing -Z)
        buildLocomotive(b, -15.5F, time, eyeX, eyeY, eyeZ);
        buildPassengerCar(b, -2.5F, 1, false, time, eyeX, eyeY, eyeZ);
        buildPassengerCar(b, 9.5F, 2, false, time, eyeX, eyeY, eyeZ);
        buildPassengerCar(b, 21.5F, 3, true, time, eyeX, eyeY, eyeZ);

        // 4. Floating 1st Anniversary Celestial Astrolabe above distant horizon
        buildAstrolabe(b, 8.5F, 11.2F, -52.0F, time, eyeX, eyeY, eyeZ);
    }

    private static void buildSeaPlane(BufferBuilder b, float time, float eyeX, float eyeY, float eyeZ) {
        float y = -8.2F;
        // Wide dark midnight ocean plane
        addFoggedQuad(b, -140.0F, y, -160.0F, 140.0F, y, -160.0F,
                140.0F, y, 60.0F, -140.0F, y, 60.0F,
                0.028F, 0.036F, 0.075F, 1.0F, 0.0F, 1.0F, 0.0F, eyeX, eyeY, eyeZ, false);

        // Subtle shimmering golden starlight & train reflection ribbons on the water
        for (int i = 0; i < 14; i++) {
            float z0 = -75.0F + i * 8.5F + ((time * 2.1F) % 8.5F);
            float w = 1.8F + 1.1F * Mth.sin(time * 1.4F + i * 1.3F);
            float xOff = Mth.sin(time * 0.7F + i * 0.9F) * 0.9F;
            float glow = 0.09F + 0.05F * Mth.sin(time * 2.0F + i * 1.7F);
            addFoggedQuad(b, xOff - w, y + 0.03F, z0, xOff + w, y + 0.03F, z0,
                    xOff + w, y + 0.03F, z0 + 2.4F, xOff - w, y + 0.03F, z0 + 2.4F,
                    0.55F * glow + 0.04F, 0.42F * glow + 0.04F, 0.18F * glow + 0.07F, 1.0F,
                    0.0F, 1.0F, 0.0F, eyeX, eyeY, eyeZ, true);
        }
    }

    private static void buildViaductBay(BufferBuilder b, float zCenter, float bayLen,
            float eyeX, float eyeY, float eyeZ) {
        float z0 = zCenter - bayLen * 0.5F;
        float z1 = zCenter + bayLen * 0.5F;

        // Stone deck slab
        addBox(b, -2.75F, -0.55F, z0, 2.75F, 0.0F, z1, 0.16F, 0.15F, 0.17F, false, eyeX, eyeY, eyeZ);
        // Dark ballast bed
        addBox(b, -1.65F, 0.0F, z0, 1.65F, 0.12F, z1, 0.10F, 0.095F, 0.11F, false, eyeX, eyeY, eyeZ);

        // Brass viaduct edge trim rails
        addBox(b, -2.80F, -0.10F, z0, -2.62F, 0.08F, z1, 0.62F, 0.46F, 0.22F, false, eyeX, eyeY, eyeZ);
        addBox(b, 2.62F, -0.10F, z0, 2.80F, 0.08F, z1, 0.62F, 0.46F, 0.22F, false, eyeX, eyeY, eyeZ);
        // Side safety railings
        addBox(b, -2.68F, 0.45F, z0, -2.60F, 0.53F, z1, 0.42F, 0.32F, 0.18F, false, eyeX, eyeY, eyeZ);
        addBox(b, 2.60F, 0.45F, z0, 2.68F, 0.53F, z1, 0.42F, 0.32F, 0.18F, false, eyeX, eyeY, eyeZ);

        // Twin gleaming rails
        addBox(b, -0.92F, 0.14F, z0, -0.78F, 0.25F, z1, 0.72F, 0.60F, 0.42F, false, eyeX, eyeY, eyeZ);
        addBox(b, 0.78F, 0.14F, z0, 0.92F, 0.25F, z1, 0.72F, 0.60F, 0.42F, false, eyeX, eyeY, eyeZ);

        // Wooden/obsidian sleepers (8 per bay)
        float step = bayLen / 8.0F;
        for (int s = 0; s < 8; s++) {
            float sz = z0 + s * step + step * 0.3F;
            addBox(b, -1.25F, 0.10F, sz, 1.25F, 0.18F, sz + 0.34F, 0.18F, 0.13F, 0.10F, false, eyeX, eyeY, eyeZ);
        }

        // Stone pier + capital + brass collar at bay center
        addBox(b, -1.55F, -8.3F, zCenter - 0.85F, 1.55F, -1.1F, zCenter + 0.85F,
                0.13F, 0.12F, 0.15F, false, eyeX, eyeY, eyeZ);
        addBox(b, -2.25F, -1.1F, zCenter - 1.15F, 2.25F, -0.55F, zCenter + 1.15F,
                0.20F, 0.17F, 0.16F, false, eyeX, eyeY, eyeZ);
        addBox(b, -1.65F, -1.35F, zCenter - 0.92F, 1.65F, -1.15F, zCenter + 0.92F,
                0.55F, 0.41F, 0.20F, false, eyeX, eyeY, eyeZ);

        // Side parapet stone spandrels
        addBox(b, -2.40F, -1.25F, z0, -1.85F, -0.55F, z1, 0.14F, 0.13F, 0.16F, false, eyeX, eyeY, eyeZ);
        addBox(b, 1.85F, -1.25F, z0, 2.40F, -0.55F, z1, 0.14F, 0.13F, 0.16F, false, eyeX, eyeY, eyeZ);

        // Vintage trackside brass lampposts (both sides at bay center)
        buildLamppost(b, -2.55F, zCenter, 1.0F, eyeX, eyeY, eyeZ);
        buildLamppost(b, 2.55F, zCenter, -1.0F, eyeX, eyeY, eyeZ);
    }

    private static void buildLamppost(BufferBuilder b, float x, float z, float inwardSign,
            float eyeX, float eyeY, float eyeZ) {
        // Pedestal + slender pole
        addBox(b, x - 0.14F, 0.0F, z - 0.14F, x + 0.14F, 0.55F, z + 0.14F,
                0.28F, 0.22F, 0.14F, false, eyeX, eyeY, eyeZ);
        addBox(b, x - 0.06F, 0.55F, z - 0.06F, x + 0.06F, 3.35F, z + 0.06F,
                0.42F, 0.32F, 0.18F, false, eyeX, eyeY, eyeZ);
        // Bracket arm toward track
        float armEnd = x + inwardSign * 0.42F;
        float ax0 = Math.min(x, armEnd);
        float ax1 = Math.max(x, armEnd);
        addBox(b, ax0, 3.22F, z - 0.05F, ax1, 3.34F, z + 0.05F,
                0.55F, 0.42F, 0.22F, false, eyeX, eyeY, eyeZ);
        // Lantern glowing housing + brass cap
        float lx = x + inwardSign * 0.36F;
        addBox(b, lx - 0.16F, 2.86F, z - 0.16F, lx + 0.16F, 3.20F, z + 0.16F,
                1.00F, 0.88F, 0.55F, true, eyeX, eyeY, eyeZ);
        addBox(b, lx - 0.22F, 3.20F, z - 0.22F, lx + 0.22F, 3.30F, z + 0.22F,
                0.45F, 0.34F, 0.18F, false, eyeX, eyeY, eyeZ);
    }

    private static void buildLocomotive(BufferBuilder b, float zStart, float time,
            float eyeX, float eyeY, float eyeZ) {
        float bob = Mth.sin(time * 2.5F) * 0.025F;
        float z0 = zStart;        // -15.5 (nose)
        float z1 = zStart + 12.0F; // -3.5 (rear)

        // Undercarriage & bogies
        addBox(b, -1.30F, 0.28F + bob, z0 + 1.2F, 1.30F, 0.82F + bob, z1 - 0.3F,
                0.08F, 0.08F, 0.10F, false, eyeX, eyeY, eyeZ);
        // Bogie wheels
        for (int w = 0; w < 4; w++) {
            float wz = z0 + 2.2F + w * 2.6F;
            addBox(b, -1.36F, 0.24F + bob, wz - 0.32F, 1.36F, 0.68F + bob, wz + 0.32F,
                    0.22F, 0.18F, 0.14F, false, eyeX, eyeY, eyeZ);
        }

        // Glowing subtle gold/cyan under-chassis accent rail
        addBox(b, -1.33F, 0.72F + bob, z0 + 1.4F, 1.33F, 0.80F + bob, z1 - 0.4F,
                0.78F, 0.62F, 0.30F, true, eyeX, eyeY, eyeZ);

        // Main streamlined body (obsidian-navy + mahogany)
        addBox(b, -1.38F, 0.82F + bob, z0 + 1.6F, 1.38F, 2.75F + bob, z1,
                0.12F, 0.13F, 0.20F, false, eyeX, eyeY, eyeZ);

        // Aerodynamic stepped nose & brass cowcatcher
        addBox(b, -1.25F, 0.80F + bob, z0 + 0.3F, 1.25F, 2.15F + bob, z0 + 1.6F,
                0.15F, 0.15F, 0.22F, false, eyeX, eyeY, eyeZ);
        addBox(b, -1.30F, 0.34F + bob, z0 - 0.35F, 1.30F, 0.82F + bob, z0 + 1.2F,
                0.65F, 0.49F, 0.22F, false, eyeX, eyeY, eyeZ);

        // Gleaming brass beltline stripe along body & nose
        addBox(b, -1.42F, 1.45F + bob, z0 + 1.5F, 1.42F, 1.60F + bob, z1 + 0.02F,
                0.85F, 0.65F, 0.26F, false, eyeX, eyeY, eyeZ);
        addBox(b, -1.41F, 2.52F + bob, z0 + 1.6F, 1.41F, 2.64F + bob, z1 + 0.02F,
                0.78F, 0.60F, 0.24F, false, eyeX, eyeY, eyeZ);

        // Clerestory roof & brass top crest
        addBox(b, -1.16F, 2.75F + bob, z0 + 2.1F, 1.16F, 3.10F + bob, z1 - 0.2F,
                0.17F, 0.16F, 0.21F, false, eyeX, eyeY, eyeZ);
        addBox(b, -0.30F, 3.10F + bob, z0 + 2.8F, 0.30F, 3.24F + bob, z1 - 0.6F,
                0.74F, 0.56F, 0.24F, false, eyeX, eyeY, eyeZ);

        // Warm glowing cab windshields & side engine portholes
        addBox(b, -0.95F, 2.16F + bob, z0 + 1.56F, -0.14F, 2.54F + bob, z0 + 1.64F,
                1.00F, 0.88F, 0.55F, true, eyeX, eyeY, eyeZ);
        addBox(b, 0.14F, 2.16F + bob, z0 + 1.56F, 0.95F, 2.54F + bob, z0 + 1.64F,
                1.00F, 0.88F, 0.55F, true, eyeX, eyeY, eyeZ);

        // Bright warm-gold headlamp on nose
        addBox(b, -0.34F, 1.24F + bob, z0 + 0.22F, 0.34F, 1.76F + bob, z0 + 0.36F,
                1.00F, 0.96F, 0.78F, true, eyeX, eyeY, eyeZ);
        addBox(b, -0.44F, 1.16F + bob, z0 + 0.26F, 0.44F, 1.84F + bob, z0 + 0.38F,
                0.82F, 0.62F, 0.25F, false, eyeX, eyeY, eyeZ);

        // Side glowing windows / observation vents on locomotive
        for (int i = 0; i < 4; i++) {
            float wz = z0 + 3.0F + i * 2.15F;
            addBox(b, -1.41F, 1.78F + bob, wz, -1.36F, 2.34F + bob, wz + 1.15F,
                    1.00F, 0.84F, 0.45F, true, eyeX, eyeY, eyeZ);
            addBox(b, 1.36F, 1.78F + bob, wz, 1.41F, 2.34F + bob, wz + 1.15F,
                    1.00F, 0.84F, 0.45F, true, eyeX, eyeY, eyeZ);
        }

        // Accordion connector gangway at rear
        addBox(b, -0.92F, 0.88F + bob, z1, 0.92F, 2.65F + bob, z1 + 1.05F,
                0.07F, 0.07F, 0.09F, false, eyeX, eyeY, eyeZ);
    }

    private static void buildPassengerCar(BufferBuilder b, float zStart, int carIdx, boolean tailCar,
            float time, float eyeX, float eyeY, float eyeZ) {
        float bob = Mth.sin(time * 2.5F + carIdx * 0.75F) * 0.025F;
        float len = tailCar ? 10.2F : 11.0F;
        float z0 = zStart;
        float z1 = zStart + len;

        // Undercarriage & bogies
        addBox(b, -1.28F, 0.28F + bob, z0 + 0.3F, 1.28F, 0.82F + bob, z1 - 0.3F,
                0.08F, 0.08F, 0.10F, false, eyeX, eyeY, eyeZ);
        for (int w = 0; w < 4; w++) {
            float wz = z0 + 1.4F + w * 2.5F;
            addBox(b, -1.34F, 0.24F + bob, wz - 0.30F, 1.34F, 0.66F + bob, wz + 0.30F,
                    0.22F, 0.18F, 0.14F, false, eyeX, eyeY, eyeZ);
        }

        // Carriage main body
        addBox(b, -1.36F, 0.82F + bob, z0, 1.36F, 2.75F + bob, z1,
                0.13F, 0.13F, 0.19F, false, eyeX, eyeY, eyeZ);

        // Lower & upper brass trim lines
        addBox(b, -1.40F, 1.38F + bob, z0 - 0.02F, 1.40F, 1.52F + bob, z1 + 0.02F,
                0.84F, 0.64F, 0.25F, false, eyeX, eyeY, eyeZ);
        addBox(b, -1.39F, 2.50F + bob, z0 - 0.02F, 1.39F, 2.63F + bob, z1 + 0.02F,
                0.78F, 0.59F, 0.24F, false, eyeX, eyeY, eyeZ);

        // Clerestory roof + gold crest
        addBox(b, -1.16F, 2.75F + bob, z0 + 0.15F, 1.16F, 3.08F + bob, z1 - 0.15F,
                0.17F, 0.16F, 0.21F, false, eyeX, eyeY, eyeZ);
        addBox(b, -0.22F, 3.08F + bob, z0 + 0.4F, 0.22F, 3.18F + bob, z1 - 0.4F,
                0.74F, 0.56F, 0.24F, false, eyeX, eyeY, eyeZ);

        // Row of warm glowing passenger windows on both flanks
        int winCount = tailCar ? 4 : 5;
        for (int i = 0; i < winCount; i++) {
            float wz = z0 + 0.95F + i * 2.02F;
            addBox(b, -1.39F, 1.66F + bob, wz, -1.34F, 2.34F + bob, wz + 1.24F,
                    1.00F, 0.86F, 0.50F, true, eyeX, eyeY, eyeZ);
            addBox(b, 1.34F, 1.66F + bob, wz, 1.39F, 2.34F + bob, wz + 1.24F,
                    1.00F, 0.86F, 0.50F, true, eyeX, eyeY, eyeZ);
        }

        if (!tailCar) {
            // Gangway to next carriage
            addBox(b, -0.92F, 0.88F + bob, z1, 0.92F, 2.65F + bob, z1 + 1.05F,
                    0.07F, 0.07F, 0.09F, false, eyeX, eyeY, eyeZ);
        } else {
            // Tail car glowing red/amber marker lamps
            addBox(b, -1.05F, 1.60F + bob, z1 - 0.04F, -0.75F, 1.90F + bob, z1 + 0.06F,
                    1.00F, 0.45F, 0.25F, true, eyeX, eyeY, eyeZ);
            addBox(b, 0.75F, 1.60F + bob, z1 - 0.04F, 1.05F, 1.90F + bob, z1 + 0.06F,
                    1.00F, 0.45F, 0.25F, true, eyeX, eyeY, eyeZ);
        }
    }

    private static void buildAstrolabe(BufferBuilder b, float cx, float cy, float cz, float time,
            float eyeX, float eyeY, float eyeZ) {
        // Outer slowly rotating tilted brass ring
        buildRing3D(b, cx, cy, cz, 5.4F, 0.22F, 28, time * 0.22F, 0.42F, 0.25F,
                0.92F, 0.72F, 0.34F, true, eyeX, eyeY, eyeZ);
        // Inner counter-rotating ring
        buildRing3D(b, cx, cy, cz, 3.9F, 0.16F, 24, -time * 0.34F, -0.38F, 0.45F,
                1.00F, 0.86F, 0.52F, true, eyeX, eyeY, eyeZ);
        // Luminous anniversary star-core diamond
        float spin = time * 0.65F;
        float pulse = 1.0F + 0.12F * Mth.sin(time * 2.2F);
        float r = 1.15F * pulse;
        float cos = Mth.cos(spin);
        float sin = Mth.sin(spin);
        float px0 = cx + cos * r, pz0 = cz + sin * r;
        float px1 = cx - sin * r, pz1 = cz + cos * r;
        float px2 = cx - cos * r, pz2 = cz - sin * r;
        float px3 = cx + sin * r, pz3 = cz - cos * r;
        float topY = cy + r * 1.45F;
        float botY = cy - r * 1.45F;

        addFoggedQuad(b, cx, topY, cz, cx, topY, cz, px1, cy, pz1, px0, cy, pz0,
                1.00F, 0.92F, 0.66F, 1.0F, 0, 1, 0, eyeX, eyeY, eyeZ, true);
        addFoggedQuad(b, cx, topY, cz, cx, topY, cz, px2, cy, pz2, px1, cy, pz1,
                0.98F, 0.82F, 0.45F, 1.0F, 0, 1, 0, eyeX, eyeY, eyeZ, true);
        addFoggedQuad(b, cx, topY, cz, cx, topY, cz, px3, cy, pz3, px2, cy, pz2,
                1.00F, 0.92F, 0.66F, 1.0F, 0, 1, 0, eyeX, eyeY, eyeZ, true);
        addFoggedQuad(b, cx, topY, cz, cx, topY, cz, px0, cy, pz0, px3, cy, pz3,
                0.98F, 0.82F, 0.45F, 1.0F, 0, 1, 0, eyeX, eyeY, eyeZ, true);

        addFoggedQuad(b, px0, cy, pz0, px1, cy, pz1, cx, botY, cz, cx, botY, cz,
                0.96F, 0.78F, 0.40F, 1.0F, 0, -1, 0, eyeX, eyeY, eyeZ, true);
        addFoggedQuad(b, px1, cy, pz1, px2, cy, pz2, cx, botY, cz, cx, botY, cz,
                1.00F, 0.88F, 0.56F, 1.0F, 0, -1, 0, eyeX, eyeY, eyeZ, true);
        addFoggedQuad(b, px2, cy, pz2, px3, cy, pz3, cx, botY, cz, cx, botY, cz,
                0.96F, 0.78F, 0.40F, 1.0F, 0, -1, 0, eyeX, eyeY, eyeZ, true);
        addFoggedQuad(b, px3, cy, pz3, px0, cy, pz0, cx, botY, cz, cx, botY, cz,
                1.00F, 0.88F, 0.56F, 1.0F, 0, -1, 0, eyeX, eyeY, eyeZ, true);
    }

    private static void buildRing3D(BufferBuilder b, float cx, float cy, float cz, float radius,
            float thickness, int segs, float rotY, float tiltX, float tiltZ,
            float r, float g, float bl, boolean emissive, float eyeX, float eyeY, float eyeZ) {
        Matrix4f m = new Matrix4f().translate(cx, cy, cz).rotateX(tiltX).rotateZ(tiltZ).rotateY(rotY);
        Vector3f p0 = new Vector3f();
        Vector3f p1 = new Vector3f();
        Vector3f p2 = new Vector3f();
        Vector3f p3 = new Vector3f();
        float rIn = radius - thickness;
        float rOut = radius + thickness;

        for (int i = 0; i < segs; i++) {
            float a0 = (float) (i * Math.PI * 2.0 / segs);
            float a1 = (float) ((i + 1) * Math.PI * 2.0 / segs);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);

            m.transformPosition(c0 * rIn, 0.0F, s0 * rIn, p0);
            m.transformPosition(c0 * rOut, 0.0F, s0 * rOut, p1);
            m.transformPosition(c1 * rOut, 0.0F, s1 * rOut, p2);
            m.transformPosition(c1 * rIn, 0.0F, s1 * rIn, p3);
            addFoggedQuad(b, p0.x, p0.y, p0.z, p1.x, p1.y, p1.z, p2.x, p2.y, p2.z, p3.x, p3.y, p3.z,
                    r, g, bl, 1.0F, 0.0F, 1.0F, 0.0F, eyeX, eyeY, eyeZ, emissive);

            // Vertical outer rim thickness
            m.transformPosition(c0 * rOut, -thickness, s0 * rOut, p0);
            m.transformPosition(c0 * rOut, thickness, s0 * rOut, p1);
            m.transformPosition(c1 * rOut, thickness, s1 * rOut, p2);
            m.transformPosition(c1 * rOut, -thickness, s1 * rOut, p3);
            addFoggedQuad(b, p0.x, p0.y, p0.z, p1.x, p1.y, p1.z, p2.x, p2.y, p2.z, p3.x, p3.y, p3.z,
                    r * 0.85F, g * 0.85F, bl * 0.85F, 1.0F, c0, 0.0F, s0, eyeX, eyeY, eyeZ, emissive);
        }
    }

    private static void buildAdditiveEffects(BufferBuilder b, float time, Vector3f right, Vector3f up,
            float eyeX, float eyeY, float eyeZ) {
        float locoBob = Mth.sin(time * 2.5F) * 0.025F;
        // 1. Volumetric Locomotive Headlamp Beam along -Z
        float hz0 = -15.3F;
        float hy = 1.50F + locoBob;
        for (int layer = 0; layer < 2; layer++) {
            float spread = layer == 0 ? 1.0F : 1.75F;
            float len = layer == 0 ? 18.0F : 25.0F;
            float aNear = layer == 0 ? 0.22F : 0.11F;
            float aFar = 0.0F;
            float hz1 = hz0 - len;

            // Horizontal beam sheet
            addAdditiveQuad(b,
                    -0.30F, hy, hz0, aNear,
                    0.30F, hy, hz0, aNear,
                    3.2F * spread, hy - 0.55F, hz1, aFar,
                    -3.2F * spread, hy - 0.55F, hz1, aFar,
                    1.00F, 0.88F, 0.52F);
            // Vertical beam sheet
            addAdditiveQuad(b,
                    0.0F, hy - 0.28F, hz0, aNear,
                    0.0F, hy + 0.28F, hz0, aNear,
                    0.0F, hy + 1.8F * spread, hz1, aFar,
                    0.0F, hy - 1.5F * spread, hz1, aFar,
                    1.00F, 0.88F, 0.52F);
        }

        // 2. Viaduct Lantern Glow Halos
        final float bayLen = 10.0F;
        float scrollZ = (time * 5.2F) % bayLen;
        for (int i = -8; i <= 4; i++) {
            float lz = i * bayLen + scrollZ;
            float distFade = Mth.clamp(1.0F - (Math.abs(lz - eyeZ) / 95.0F), 0.15F, 1.0F);
            addBillboardDiamond(b, -2.19F, 3.03F, lz, 0.95F, right, up,
                    1.00F, 0.84F, 0.45F, 0.38F * distFade);
            addBillboardDiamond(b, 2.19F, 3.03F, lz, 0.95F, right, up,
                    1.00F, 0.84F, 0.45F, 0.38F * distFade);
        }

        // 3. Soft Train Window Halo Ribbons
        float[] carStarts = { -12.5F, -2.5F, 9.5F, 21.5F };
        for (int c = 0; c < carStarts.length; c++) {
            float cz0 = carStarts[c] + 0.6F;
            float cz1 = carStarts[c] + (c == 0 ? 8.8F : 10.2F);
            float cy = 2.02F + Mth.sin(time * 2.5F + c * 0.75F) * 0.025F;
            addAdditiveQuad(b,
                    -1.46F, cy - 0.52F, cz0, 0.14F,
                    -1.46F, cy + 0.52F, cz0, 0.14F,
                    -1.46F, cy + 0.52F, cz1, 0.14F,
                    -1.46F, cy - 0.52F, cz1, 0.14F,
                    1.00F, 0.80F, 0.38F);
        }

        // 4. 96 Deterministic 3D Drifting Golden Embers & Starlight Motes
        for (int i = 0; i < 96; i++) {
            float s1 = frac((float) Math.sin(i * 12.9898F) * 43758.5453F);
            float s2 = frac((float) Math.sin(i * 78.233F) * 29183.2143F);
            float s3 = frac((float) Math.sin(i * 45.164F) * 19283.7192F);

            float speed = 0.65F + s1 * 1.45F;
            float px = (s1 - 0.5F) * 28.0F + Mth.sin(time * 0.55F + i) * 0.9F;
            float py = -4.2F + ((s2 * 16.0F + time * 0.38F * speed) % 16.0F);
            float pz = -46.0F + ((s3 * 64.0F + time * 1.9F * speed) % 64.0F);

            float twinkle = 0.45F + 0.55F * Mth.sin(time * (2.2F + s2 * 2.5F) + i * 1.9F);
            float size = (0.09F + s3 * 0.16F) * (0.75F + 0.35F * twinkle);
            boolean warm = (i % 3) != 0;
            float r = warm ? 1.00F : 0.72F;
            float g = warm ? 0.85F : 0.88F;
            float bl = warm ? 0.46F : 1.00F;
            addBillboardDiamond(b, px, py, pz, size, right, up, r, g, bl, 0.58F * twinkle);
        }
    }

    // ═════════════════════════════════════════════════════════════════════
    // Geometry Primitives with Directional Shading & Distance Fog
    // ═════════════════════════════════════════════════════════════════════

    private static void addBox(BufferBuilder b, float x0, float y0, float z0, float x1, float y1, float z1,
            float r, float g, float bl, boolean emissive, float eyeX, float eyeY, float eyeZ) {
        // Top (+Y)
        addFoggedQuad(b, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, r, g, bl, 1.0F, 0, 1, 0, eyeX, eyeY, eyeZ, emissive);
        // Bottom (-Y)
        addFoggedQuad(b, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r, g, bl, 1.0F, 0, -1, 0, eyeX, eyeY, eyeZ, emissive);
        // Front (-Z)
        addFoggedQuad(b, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, r, g, bl, 1.0F, 0, 0, -1, eyeX, eyeY, eyeZ, emissive);
        // Back (+Z)
        addFoggedQuad(b, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, bl, 1.0F, 0, 0, 1, eyeX, eyeY, eyeZ, emissive);
        // Left (-X)
        addFoggedQuad(b, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r, g, bl, 1.0F, -1, 0, 0, eyeX, eyeY, eyeZ, emissive);
        // Right (+X)
        addFoggedQuad(b, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, r, g, bl, 1.0F, 1, 0, 0, eyeX, eyeY, eyeZ, emissive);
    }

    private static void addFoggedQuad(BufferBuilder b,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float r, float g, float bl, float a,
            float nx, float ny, float nz,
            float eyeX, float eyeY, float eyeZ, boolean emissive) {
        float shade = emissive ? 1.0F : (0.58F + 0.42F * Math.max(0.0F, nx * LIGHT_DIR.x + ny * LIGHT_DIR.y + nz * LIGHT_DIR.z));
        // Subtle warm ambient bounce from below
        if (!emissive && ny < -0.5F) {
            shade *= 0.65F;
        }
        float sr = r * shade;
        float sg = g * shade;
        float sb = bl * shade;

        float fogFactor = emissive ? 0.55F : 1.0F;
        addFoggedVertex(b, x0, y0, z0, sr, sg, sb, a, eyeX, eyeY, eyeZ, fogFactor);
        addFoggedVertex(b, x1, y1, z1, sr, sg, sb, a, eyeX, eyeY, eyeZ, fogFactor);
        addFoggedVertex(b, x2, y2, z2, sr, sg, sb, a, eyeX, eyeY, eyeZ, fogFactor);
        addFoggedVertex(b, x3, y3, z3, sr, sg, sb, a, eyeX, eyeY, eyeZ, fogFactor);
    }

    private static void addFoggedVertex(BufferBuilder b, float x, float y, float z,
            float r, float g, float bl, float a, float eyeX, float eyeY, float eyeZ, float fogScale) {
        float dx = x - eyeX;
        float dy = y - eyeY;
        float dz = z - eyeZ;
        float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        float fog = Mth.clamp((dist - 22.0F) / 76.0F, 0.0F, 0.92F) * fogScale;
        float fr = Mth.lerp(fog, r, FOG_R);
        float fg = Mth.lerp(fog, g, FOG_G);
        float fb = Mth.lerp(fog, bl, FOG_B);
        b.addVertex(x, y, z).setColor(
                Mth.clamp(fr, 0.0F, 1.0F),
                Mth.clamp(fg, 0.0F, 1.0F),
                Mth.clamp(fb, 0.0F, 1.0F),
                Mth.clamp(a, 0.0F, 1.0F));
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

    private static void addBillboardDiamond(BufferBuilder b, float cx, float cy, float cz, float size,
            Vector3f right, Vector3f up, float r, float g, float bl, float alpha) {
        float rx = right.x * size, ry = right.y * size, rz = right.z * size;
        float ux = up.x * size, uy = up.y * size, uz = up.z * size;
        b.addVertex(cx - rx, cy - ry, cz - rz).setColor(r, g, bl, alpha);
        b.addVertex(cx + ux, cy + uy, cz + uz).setColor(r, g, bl, alpha);
        b.addVertex(cx + rx, cy + ry, cz + rz).setColor(r, g, bl, alpha);
        b.addVertex(cx - ux, cy - uy, cz - uz).setColor(r, g, bl, alpha);
    }

    private static float frac(float v) {
        return v - (float) Math.floor(v);
    }

    private static float easeOutCubic(float t) {
        float f = 1.0F - t;
        return 1.0F - f * f * f;
    }
}
