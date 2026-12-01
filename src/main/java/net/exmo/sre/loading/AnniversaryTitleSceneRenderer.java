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
 * Renders a detailed 3D world with a dedicated per-pixel lighting/water shader ({@code anniversary_world}),
 * procedural starlit sky ({@code anniversary_sky}), volumetric steam/cloud/beam effects, and cinematic
 * bloom + anamorphic flare + warp post-processing ({@code anniversary_composite}).
 */
@Environment(EnvType.CLIENT)
public final class AnniversaryTitleSceneRenderer {

    private static final int MAX_TARGET_W = 1920;
    private static final int MAX_TARGET_H = 1080;

    private static final float MAT_MATTE = 0.0F;
    private static final float MAT_WATER = 0.5F;
    private static final float MAT_METAL = 1.0F;

    private static ShaderInstance skyShader;
    private static ShaderInstance worldShader;
    private static ShaderInstance compositeShader;
    private static TextureTarget target;

    private AnniversaryTitleSceneRenderer() {
    }

    public static void register() {
        CoreShaderRegistrationCallback.EVENT.register(context -> {
            context.register(SRE.id("anniversary_sky"), DefaultVertexFormat.POSITION_TEX_COLOR,
                    loaded -> skyShader = loaded);
            context.register(SRE.id("anniversary_world"), DefaultVertexFormat.POSITION_TEX_COLOR,
                    loaded -> worldShader = loaded);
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
        return skyShader != null && worldShader != null && compositeShader != null;
    }

    /**
     * Renders the 3D 1st-Anniversary world scene and composites it into {@code g}.
     */
    public static boolean render(GuiGraphics g, int guiW, int guiH, float timeSec, float introProgress,
            float flash, float warp, float parallaxX, float parallaxY, boolean waitingForContinue) {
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

        float rawIntro = Mth.clamp(introProgress, 0.0F, 1.0F);
        float t = easeInOutCubic(rawIntro);
        float camYawOffset = parallaxX * 0.088F;
        float camPitchOffset = parallaxY * 0.052F;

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
            skyShader.safeGetUniform("IntroProgress").set(waitingForContinue ? 0.0F : t);
            RenderSystem.setShader(() -> skyShader);

            BufferBuilder skyBuf = Tesselator.getInstance().begin(
                    VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            skyBuf.addVertex(-1.0F, -1.0F, 0.0F).setUv(0.0F, 0.0F).setColor(-1);
            skyBuf.addVertex(1.0F, -1.0F, 0.0F).setUv(1.0F, 0.0F).setColor(-1);
            skyBuf.addVertex(1.0F, 1.0F, 0.0F).setUv(1.0F, 1.0F).setColor(-1);
            skyBuf.addVertex(-1.0F, 1.0F, 0.0F).setUv(0.0F, 1.0F).setColor(-1);
            BufferUploader.drawWithShader(skyBuf.buildOrThrow());

            // ── Pass 2: Curved Camera & Lit 3D World Geometry ────────────
            float idleOrbit = Mth.sin(timeSec * 0.22F) * (waitingForContinue ? 1.35F : 0.35F);
            float idleBob = Mth.cos(timeSec * 0.31F) * 0.14F;

            // Quadratic Bezier curved dive: High orbit -> low trackside sweep -> hero framing
            float eyeX = bezier(t, -14.8F, -12.6F, -9.5F) + parallaxX * 0.85F + idleOrbit;
            float eyeY = bezier(t, 10.6F, 2.35F, 3.85F) - parallaxY * 0.45F + idleBob;
            float eyeZ = bezier(t, 17.8F, -5.2F, 12.0F);

            float tgtX = bezier(t, 0.0F, -1.4F, -4.2F) + parallaxX * 1.65F;
            float tgtY = bezier(t, 2.3F, 1.9F, 2.55F) - parallaxY * 1.15F;
            float tgtZ = bezier(t, -14.0F, -18.5F, -10.0F);

            // Dynamic FOV punch & subtle camera bank roll during intro swoop
            float diveEnvelope = waitingForContinue ? 0.0F : Mth.sin(rawIntro * (float) Math.PI);
            float fovDeg = (waitingForContinue ? 48.0F : Mth.lerp(t, 48.0F, 50.5F)) + diveEnvelope * 11.5F;
            float rollRad = (float) Math.toRadians(diveEnvelope * -4.2F + parallaxX * -0.8F);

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

            float locoBob = Mth.sin(timeSec * 2.5F) * 0.024F;
            worldShader.safeGetUniform("Time").set(timeSec);
            worldShader.safeGetUniform("CameraPos").set(eyeX, eyeY, eyeZ);
            worldShader.safeGetUniform("HeadlampPos").set(0.0F, 1.55F + locoBob, -15.8F);
            RenderSystem.setShader(() -> worldShader);

            BufferBuilder worldBuf = Tesselator.getInstance().begin(
                    VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            buildLitWorld(worldBuf, timeSec);
            BufferUploader.drawWithShader(worldBuf.buildOrThrow());

            // ── Pass 2b: Translucent Cloud Banks, Steam, Beams & Embers ──
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            RenderSystem.setShader(GameRenderer::getPositionColorShader);

            Vector3f forward = new Vector3f(tgtX - eyeX, tgtY - eyeY, tgtZ - eyeZ).normalize();
            Vector3f camRight = new Vector3f(forward).cross(0.0F, 1.0F, 0.0F).normalize();
            Vector3f camUp = new Vector3f(camRight).cross(forward).normalize();

            BufferBuilder fxBuf = Tesselator.getInstance().begin(
                    VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            buildAdditiveEffects(fxBuf, timeSec, camRight, camUp, forward, warp, eyeZ);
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

        RenderSystem.setShaderTexture(0, target.getColorTextureId());
        compositeShader.safeGetUniform("TexelSize").set(1.0F / target.width, 1.0F / target.height);
        compositeShader.safeGetUniform("Time").set(timeSec);
        compositeShader.safeGetUniform("Flash").set(Mth.clamp(flash, 0.0F, 1.0F));
        compositeShader.safeGetUniform("Warp").set(Mth.clamp(warp, 0.0F, 1.0F));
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
    // Lit 3D World Builders (uses anniversary_world shader)
    // ═════════════════════════════════════════════════════════════════════

    private static void buildLitWorld(BufferBuilder b, float time) {
        // 1. Animated reflective starlit sea plane
        addQuadLit(b,
                -170.0F, -8.5F, -180.0F,
                170.0F, -8.5F, -180.0F,
                170.0F, -8.5F, 70.0F,
                -170.0F, -8.5F, 70.0F,
                0.045F, 0.060F, 0.120F, 0.0F, MAT_WATER);

        // 2. Flanking distant starlit mountains & floating crystalline spires
        buildSurroundingPeaksAndSpires(b, time);

        // 3. Ornate Arched Stone & Brass Viaduct + Overhead Catenary Portals
        final float bayLen = 10.0F;
        float scrollZ = (time * 5.8F) % bayLen;
        for (int i = -10; i <= 5; i++) {
            float zCenter = i * bayLen + scrollZ;
            buildArchedViaductBay(b, zCenter, bayLen, (i & 1) == 0);
        }
        // Overhead twin glowing starlight catenary wires
        addBoxLit(b, -1.10F, 5.20F, -105.0F, -1.04F, 5.26F, 55.0F, 0.95F, 0.80F, 0.45F, 0.9F, MAT_METAL);
        addBoxLit(b, 1.04F, 5.20F, -105.0F, 1.10F, 5.26F, 55.0F, 0.95F, 0.80F, 0.45F, 0.9F, MAT_METAL);

        // 4. Sculpted Hero StarRail Express Train
        buildSculptedLocomotive(b, -15.8F, time);
        buildLuxuryCarriage(b, -2.5F, 1, false, time);
        buildLuxuryCarriage(b, 9.5F, 2, false, time);
        buildLuxuryCarriage(b, 21.5F, 3, true, time);

        // 5. Grand 1st Anniversary Celestial Astrolabe Monument
        buildGrandAstrolabe(b, 9.5F, 12.2F, -54.0F, time);
    }

    private static void buildSurroundingPeaksAndSpires(BufferBuilder b, float time) {
        // Mountain peaks flanking the sea on left and right
        float[][] peaks = {
                { -58.0F, -92.0F, 26.0F, 28.0F },
                { -44.0F, -55.0F, 19.0F, 22.0F },
                { -68.0F, -25.0F, 24.0F, 24.0F },
                { 56.0F, -105.0F, 30.0F, 34.0F },
                { 45.0F, -68.0F, 22.0F, 26.0F },
                { 54.0F, -32.0F, 21.0F, 23.0F },
                { 75.0F, 8.0F, 25.0F, 26.0F }
        };
        for (int i = 0; i < peaks.length; i++) {
            float px = peaks[i][0], pz = peaks[i][1], baseW = peaks[i][2], height = peaks[i][3];
            float yBase = -8.6F;
            float tipY = yBase + height;
            float r = 0.085F + (i % 2) * 0.015F;
            float g = 0.095F + (i % 2) * 0.015F;
            float bl = 0.165F + (i % 2) * 0.02F;
            // 4-sided faceted peak
            addQuadLit(b, px - baseW, yBase, pz - baseW, px + baseW, yBase, pz - baseW, px, tipY, pz, px, tipY, pz, r, g, bl, 0.0F, MAT_MATTE);
            addQuadLit(b, px + baseW, yBase, pz - baseW, px + baseW, yBase, pz + baseW, px, tipY, pz, px, tipY, pz, r, g, bl, 0.0F, MAT_MATTE);
            addQuadLit(b, px + baseW, yBase, pz + baseW, px - baseW, yBase, pz + baseW, px, tipY, pz, px, tipY, pz, r, g, bl, 0.0F, MAT_MATTE);
            addQuadLit(b, px - baseW, yBase, pz + baseW, px - baseW, yBase, pz - baseW, px, tipY, pz, px, tipY, pz, r, g, bl, 0.0F, MAT_MATTE);
        }

        // Floating crystalline obelisks with golden energy belts
        float[][] spires = {
                { 26.0F, 3.2F, -42.0F, 1.35F },
                { -26.0F, 5.0F, -64.0F, 1.65F },
                { 33.0F, 6.4F, -78.0F, 1.85F }
        };
        for (int i = 0; i < spires.length; i++) {
            float sx = spires[i][0];
            float sy = spires[i][1] + Mth.sin(time * 0.9F + i * 2.1F) * 0.65F;
            float sz = spires[i][2];
            float sc = spires[i][3];
            buildOctaCrystal(b, sx, sy, sz, 1.4F * sc, 5.2F * sc, 0.14F, 0.22F, 0.38F, 0.0F, MAT_METAL);
            // Glowing golden core band
            buildOctaCrystal(b, sx, sy, sz, 1.65F * sc, 0.65F * sc, 1.00F, 0.84F, 0.44F, 0.95F, MAT_METAL);
        }
    }

    private static void buildOctaCrystal(BufferBuilder b, float cx, float cy, float cz,
            float rad, float halfH, float r, float g, float bl, float emissive, float matType) {
        float topY = cy + halfH;
        float botY = cy - halfH;
        float[] px = { cx + rad, cx, cx - rad, cx };
        float[] pz = { cz, cz + rad, cz, cz - rad };
        for (int i = 0; i < 4; i++) {
            int n = (i + 1) & 3;
            addQuadLit(b, px[i], cy, pz[i], px[n], cy, pz[n], cx, topY, cz, cx, topY, cz, r, g, bl, emissive, matType);
            addQuadLit(b, px[n], cy, pz[n], px[i], cy, pz[i], cx, botY, cz, cx, botY, cz, r, g, bl, emissive, matType);
        }
    }

    private static void buildArchedViaductBay(BufferBuilder b, float zCenter, float bayLen, boolean hasCatenaryPortal) {
        float z0 = zCenter - bayLen * 0.5F;
        float z1 = zCenter + bayLen * 0.5F;

        // Stone deck slab + beveled dark ballast bed
        addBoxLit(b, -2.85F, -0.58F, z0, 2.85F, 0.0F, z1, 0.22F, 0.20F, 0.24F, 0.0F, MAT_MATTE);
        addBoxLit(b, -1.70F, 0.0F, z0, 1.70F, 0.13F, z1, 0.13F, 0.12F, 0.15F, 0.0F, MAT_MATTE);

        // Brass viaduct cornices & side safety balustrades
        addBoxLit(b, -2.94F, -0.18F, z0, -2.68F, 0.10F, z1, 0.78F, 0.58F, 0.26F, 0.0F, MAT_METAL);
        addBoxLit(b, 2.68F, -0.18F, z0, 2.94F, 0.10F, z1, 0.78F, 0.58F, 0.26F, 0.0F, MAT_METAL);
        addBoxLit(b, -2.76F, 0.52F, z0, -2.66F, 0.62F, z1, 0.68F, 0.50F, 0.24F, 0.0F, MAT_METAL);
        addBoxLit(b, 2.66F, 0.52F, z0, 2.76F, 0.62F, z1, 0.68F, 0.50F, 0.24F, 0.0F, MAT_METAL);

        // Specular rails + sleepers
        addBoxLit(b, -0.93F, 0.14F, z0, -0.77F, 0.26F, z1, 0.85F, 0.72F, 0.50F, 0.0F, MAT_METAL);
        addBoxLit(b, 0.77F, 0.14F, z0, 0.93F, 0.26F, z1, 0.85F, 0.72F, 0.50F, 0.0F, MAT_METAL);
        float step = bayLen / 8.0F;
        for (int s = 0; s < 8; s++) {
            float sz = z0 + s * step + step * 0.28F;
            addBoxLit(b, -1.30F, 0.10F, sz, 1.30F, 0.19F, sz + 0.36F, 0.24F, 0.17F, 0.12F, 0.0F, MAT_MATTE);
        }

        // Tapered stepped pier + brass collar at bay center
        addBoxLit(b, -1.65F, -8.6F, zCenter - 0.92F, 1.65F, -4.6F, zCenter + 0.92F, 0.18F, 0.17F, 0.21F, 0.0F, MAT_MATTE);
        addBoxLit(b, -1.45F, -4.6F, zCenter - 0.78F, 1.45F, -1.15F, zCenter + 0.78F, 0.21F, 0.20F, 0.24F, 0.0F, MAT_MATTE);
        addBoxLit(b, -1.60F, -1.35F, zCenter - 0.88F, 1.60F, -1.15F, zCenter + 0.88F, 0.76F, 0.56F, 0.25F, 0.0F, MAT_METAL);
        addBoxLit(b, -2.35F, -1.15F, zCenter - 1.15F, 2.35F, -0.58F, zCenter + 1.15F, 0.26F, 0.24F, 0.28F, 0.0F, MAT_MATTE);

        // True curved multi-segment stone arches spanning zCenter -> zCenter + bayLen
        int archSegs = 6;
        float archSpan = bayLen - 1.56F;
        float archZStart = zCenter + 0.78F;
        for (int a = 0; a < archSegs; a++) {
            float t0 = a / (float) archSegs;
            float t1 = (a + 1) / (float) archSegs;
            float az0 = archZStart + t0 * archSpan;
            float az1 = archZStart + t1 * archSpan;
            float yArch0 = -3.8F + Mth.sin(t0 * (float) Math.PI) * 2.75F;
            float yArch1 = -3.8F + Mth.sin(t1 * (float) Math.PI) * 2.75F;
            // Left & right spandrel arch ribs
            addSlopedBeam(b, -2.35F, -1.75F, az0, az1, yArch0, yArch1, -0.58F, 0.20F, 0.19F, 0.23F);
            addSlopedBeam(b, 1.75F, 2.35F, az0, az1, yArch0, yArch1, -0.58F, 0.20F, 0.19F, 0.23F);
        }

        // Brass catenary portal gantry every 2nd bay
        if (hasCatenaryPortal) {
            float pz0 = zCenter - 0.10F;
            float pz1 = zCenter + 0.10F;
            addBoxLit(b, -2.85F, 0.0F, pz0, -2.63F, 5.45F, pz1, 0.56F, 0.42F, 0.20F, 0.0F, MAT_METAL);
            addBoxLit(b, 2.63F, 0.0F, pz0, 2.85F, 5.45F, pz1, 0.56F, 0.42F, 0.20F, 0.0F, MAT_METAL);
            addBoxLit(b, -2.85F, 5.30F, pz0, 2.85F, 5.56F, pz1, 0.74F, 0.55F, 0.25F, 0.0F, MAT_METAL);
            // Glowing insulator nodes at wire attachment points
            addBoxLit(b, -1.16F, 5.14F, pz0 - 0.04F, -0.98F, 5.32F, pz1 + 0.04F, 1.00F, 0.88F, 0.55F, 1.0F, MAT_METAL);
            addBoxLit(b, 0.98F, 5.14F, pz0 - 0.04F, 1.16F, 5.32F, pz1 + 0.04F, 1.00F, 0.88F, 0.55F, 1.0F, MAT_METAL);
        }

        // Vintage trackside brass lampposts
        buildLamppostLit(b, -2.60F, zCenter, 1.0F);
        buildLamppostLit(b, 2.60F, zCenter, -1.0F);
    }

    private static void addSlopedBeam(BufferBuilder b, float x0, float x1, float z0, float z1,
            float yBot0, float yBot1, float yTop, float r, float g, float bl) {
        addQuadLit(b, x0, yBot0, z0, x1, yBot0, z0, x1, yBot1, z1, x0, yBot1, z1, r, g, bl, 0.0F, MAT_MATTE);
        addQuadLit(b, x0, yBot0, z0, x0, yBot1, z1, x0, yTop, z1, x0, yTop, z0, r, g, bl, 0.0F, MAT_MATTE);
        addQuadLit(b, x1, yBot0, z0, x1, yTop, z0, x1, yTop, z1, x1, yBot1, z1, r, g, bl, 0.0F, MAT_MATTE);
    }

    private static void buildLamppostLit(BufferBuilder b, float x, float z, float inwardSign) {
        addBoxLit(b, x - 0.16F, 0.0F, z - 0.16F, x + 0.16F, 0.55F, z + 0.16F, 0.34F, 0.27F, 0.16F, 0.0F, MAT_METAL);
        addBoxLit(b, x - 0.06F, 0.55F, z - 0.06F, x + 0.06F, 3.38F, z + 0.06F, 0.56F, 0.42F, 0.22F, 0.0F, MAT_METAL);
        float armEnd = x + inwardSign * 0.45F;
        addBoxLit(b, Math.min(x, armEnd), 3.24F, z - 0.05F, Math.max(x, armEnd), 3.36F, z + 0.05F, 0.72F, 0.54F, 0.26F, 0.0F, MAT_METAL);
        float lx = x + inwardSign * 0.38F;
        addBoxLit(b, lx - 0.16F, 2.86F, z - 0.16F, lx + 0.16F, 3.22F, z + 0.16F, 1.00F, 0.90F, 0.58F, 1.0F, MAT_METAL);
        addBoxLit(b, lx - 0.23F, 3.22F, z - 0.23F, lx + 0.23F, 3.32F, z + 0.23F, 0.62F, 0.46F, 0.22F, 0.0F, MAT_METAL);
    }

    private static void buildSculptedLocomotive(BufferBuilder b, float zStart, float time) {
        float bob = Mth.sin(time * 2.5F) * 0.024F;
        float z0 = zStart;         // -15.8 (prow tip)
        float z1 = zStart + 12.3F; // -3.5 (rear)
        float wheelAngle = time * 9.0F;

        // Undercarriage & rotating bogie wheels with brass coupling rods
        addBoxLit(b, -1.28F, 0.36F + bob, z0 + 1.5F, 1.28F, 0.84F + bob, z1 - 0.2F, 0.10F, 0.10F, 0.13F, 0.0F, MAT_MATTE);
        for (int w = 0; w < 4; w++) {
            float wz = z0 + 2.6F + w * 2.55F;
            buildWheelPair(b, wz, 0.48F + bob, 0.36F, wheelAngle);
        }
        float rodOffY = Mth.sin(wheelAngle) * 0.12F;
        float rodOffZ = Mth.cos(wheelAngle) * 0.12F;
        addBoxLit(b, -1.42F, 0.44F + bob + rodOffY, z0 + 2.5F + rodOffZ, -1.34F, 0.52F + bob + rodOffY, z0 + 10.3F + rodOffZ, 0.85F, 0.65F, 0.28F, 0.0F, MAT_METAL);
        addBoxLit(b, 1.34F, 0.44F + bob + rodOffY, z0 + 2.5F + rodOffZ, 1.42F, 0.52F + bob + rodOffY, z0 + 10.3F + rodOffZ, 0.85F, 0.65F, 0.28F, 0.0F, MAT_METAL);

        // Glowing astral under-chassis rail
        addBoxLit(b, -1.34F, 0.74F + bob, z0 + 1.6F, 1.34F, 0.82F + bob, z1 - 0.3F, 0.42F, 0.88F, 0.96F, 0.85F, MAT_METAL);

        // Main hull
        addBoxLit(b, -1.40F, 0.84F + bob, z0 + 2.2F, 1.40F, 2.78F + bob, z1, 0.16F, 0.17F, 0.26F, 0.0F, MAT_MATTE);

        // Sculpted sloped nose + angled prow cowcatcher
        addSlopedNose(b, -1.26F, 1.26F, 0.84F + bob, 2.18F + bob, z0 + 0.15F, z0 + 2.20F, 0.18F, 0.19F, 0.28F);
        addSlopedNose(b, -1.32F, 1.32F, 0.32F + bob, 0.84F + bob, z0 - 0.55F, z0 + 1.40F, 0.78F, 0.58F, 0.25F);
        // Brass prow crest
        addBoxLit(b, -0.14F, 0.86F + bob, z0 + 0.08F, 0.14F, 2.10F + bob, z0 + 1.75F, 0.92F, 0.72F, 0.30F, 0.0F, MAT_METAL);

        // Twin glowing cab windshields with center mullion
        addBoxLit(b, -1.04F, 2.14F + bob, z0 + 2.08F, -0.12F, 2.56F + bob, z0 + 2.22F, 1.00F, 0.90F, 0.58F, 1.0F, MAT_METAL);
        addBoxLit(b, 0.12F, 2.14F + bob, z0 + 2.08F, 1.04F, 2.56F + bob, z0 + 2.22F, 1.00F, 0.90F, 0.58F, 1.0F, MAT_METAL);

        // Recessed brass headlamp bezel + blazing core + twin lower ditch lights
        addBoxLit(b, -0.44F, 1.18F + bob, z0 + 0.10F, 0.44F, 1.82F + bob, z0 + 0.30F, 0.85F, 0.65F, 0.26F, 0.0F, MAT_METAL);
        addBoxLit(b, -0.32F, 1.28F + bob, z0 + 0.04F, 0.32F, 1.72F + bob, z0 + 0.22F, 1.00F, 0.96F, 0.82F, 1.0F, MAT_METAL);
        addBoxLit(b, -1.02F, 0.92F + bob, z0 + 0.24F, -0.74F, 1.16F + bob, z0 + 0.40F, 1.00F, 0.82F, 0.40F, 1.0F, MAT_METAL);
        addBoxLit(b, 0.74F, 0.92F + bob, z0 + 0.24F, 1.02F, 1.16F + bob, z0 + 0.40F, 1.00F, 0.82F, 0.40F, 1.0F, MAT_METAL);

        // Raised brass beltline & eaves trim + vertical rib moldings
        addBoxLit(b, -1.44F, 1.44F + bob, z0 + 2.15F, 1.44F, 1.60F + bob, z1 + 0.02F, 0.90F, 0.68F, 0.28F, 0.0F, MAT_METAL);
        addBoxLit(b, -1.43F, 2.56F + bob, z0 + 2.15F, 1.43F, 2.69F + bob, z1 + 0.02F, 0.86F, 0.64F, 0.26F, 0.0F, MAT_METAL);

        // Side glowing engine vents & glowing cyan astral turbine core grille
        addBoxLit(b, -1.43F, 1.02F + bob, z0 + 4.4F, 1.43F, 1.32F + bob, z0 + 7.2F, 0.38F, 0.88F, 0.98F, 0.95F, MAT_METAL);
        for (int i = 0; i < 4; i++) {
            float wz = z0 + 3.2F + i * 2.15F;
            addBoxLit(b, -1.44F, 1.78F + bob, wz - 0.08F, 1.44F, 2.40F + bob, wz + 1.24F, 0.76F, 0.58F, 0.26F, 0.0F, MAT_METAL);
            addBoxLit(b, -1.46F, 1.86F + bob, wz, 1.46F, 2.32F + bob, wz + 1.16F, 1.00F, 0.88F, 0.52F, 1.0F, MAT_METAL);
        }

        // Clerestory roof, twin brass smokestacks, and articulated diamond pantograph
        addBoxLit(b, -1.20F, 2.78F + bob, z0 + 2.5F, 1.20F, 3.16F + bob, z1 - 0.2F, 0.21F, 0.20F, 0.27F, 0.0F, MAT_MATTE);
        addBoxLit(b, -0.32F, 3.16F + bob, z0 + 3.2F, 0.32F, 3.30F + bob, z1 - 0.5F, 0.82F, 0.62F, 0.26F, 0.0F, MAT_METAL);
        // Primary smokestack chimney
        addBoxLit(b, -0.26F, 3.16F + bob, z0 + 4.0F, 0.26F, 3.72F + bob, z0 + 4.52F, 0.22F, 0.20F, 0.24F, 0.0F, MAT_METAL);
        addBoxLit(b, -0.34F, 3.68F + bob, z0 + 3.92F, 0.34F, 3.82F + bob, z0 + 4.60F, 0.88F, 0.68F, 0.28F, 0.0F, MAT_METAL);

        // Articulated diamond pantograph reaching up toward catenary wire at y = 5.2
        float pz = z1 - 2.2F;
        addSlopedBeam(b, -0.55F, -0.45F, pz, pz - 0.85F, 3.25F + bob, 4.25F + bob, 4.35F + bob, 0.86F, 0.66F, 0.28F);
        addSlopedBeam(b, 0.45F, 0.55F, pz, pz - 0.85F, 3.25F + bob, 4.25F + bob, 4.35F + bob, 0.86F, 0.66F, 0.28F);
        addSlopedBeam(b, -0.55F, -0.45F, pz - 0.85F, pz, 4.25F + bob, 5.15F + bob, 5.22F + bob, 0.86F, 0.66F, 0.28F);
        addSlopedBeam(b, 0.45F, 0.55F, pz - 0.85F, pz, 4.25F + bob, 5.15F + bob, 5.22F + bob, 0.86F, 0.66F, 0.28F);
        addBoxLit(b, -1.18F, 5.14F + bob, pz - 0.08F, 1.18F, 5.24F + bob, pz + 0.08F, 1.00F, 0.86F, 0.48F, 0.9F, MAT_METAL);

        // Rear gangway bellows
        addBoxLit(b, -0.94F, 0.88F + bob, z1, 0.94F, 2.68F + bob, z1 + 1.05F, 0.09F, 0.09F, 0.12F, 0.0F, MAT_MATTE);
    }

    private static void buildLuxuryCarriage(BufferBuilder b, float zStart, int carIdx, boolean tailCar, float time) {
        float bob = Mth.sin(time * 2.5F + carIdx * 0.75F) * 0.024F;
        float len = tailCar ? 10.4F : 11.0F;
        float z0 = zStart;
        float z1 = zStart + len;
        float wheelAngle = time * 9.0F;

        addBoxLit(b, -1.26F, 0.36F + bob, z0 + 0.35F, 1.26F, 0.84F + bob, z1 - 0.35F, 0.10F, 0.10F, 0.13F, 0.0F, MAT_MATTE);
        for (int w = 0; w < 4; w++) {
            buildWheelPair(b, z0 + 1.4F + w * 2.5F, 0.46F + bob, 0.34F, wheelAngle);
        }

        // Main hull
        addBoxLit(b, -1.38F, 0.84F + bob, z0, 1.38F, 2.76F + bob, z1, 0.16F, 0.16F, 0.24F, 0.0F, MAT_MATTE);
        // Brass waist & roof trim
        addBoxLit(b, -1.42F, 1.38F + bob, z0 - 0.02F, 1.42F, 1.54F + bob, z1 + 0.02F, 0.88F, 0.66F, 0.27F, 0.0F, MAT_METAL);
        addBoxLit(b, -1.41F, 2.54F + bob, z0 - 0.02F, 1.41F, 2.67F + bob, z1 + 0.02F, 0.82F, 0.62F, 0.25F, 0.0F, MAT_METAL);

        // Double-tier clerestory roof
        addBoxLit(b, -1.18F, 2.76F + bob, z0 + 0.15F, 1.18F, 3.10F + bob, z1 - 0.15F, 0.21F, 0.20F, 0.26F, 0.0F, MAT_MATTE);
        addBoxLit(b, -0.62F, 3.10F + bob, z0 + 0.6F, 0.62F, 3.24F + bob, z1 - 0.6F, 0.24F, 0.22F, 0.28F, 0.0F, MAT_MATTE);
        addBoxLit(b, -0.18F, 3.24F + bob, z0 + 0.8F, 0.18F, 3.33F + bob, z1 - 0.8F, 0.82F, 0.62F, 0.25F, 0.0F, MAT_METAL);

        // Framed warm-lit passenger windows with brass mullions
        int winCount = tailCar ? 4 : 5;
        for (int i = 0; i < winCount; i++) {
            float wz = z0 + 0.90F + i * 2.02F;
            addBoxLit(b, -1.41F, 1.64F + bob, wz - 0.08F, 1.41F, 2.40F + bob, wz + 1.32F, 0.72F, 0.54F, 0.24F, 0.0F, MAT_METAL);
            addBoxLit(b, -1.43F, 1.72F + bob, wz, 1.43F, 2.32F + bob, wz + 1.24F, 1.00F, 0.88F, 0.54F, 1.0F, MAT_METAL);
            // Center vertical brass mullion
            addBoxLit(b, -1.45F, 1.72F + bob, wz + 0.58F, 1.45F, 2.32F + bob, wz + 0.66F, 0.72F, 0.54F, 0.24F, 0.0F, MAT_METAL);
        }

        if (!tailCar) {
            addBoxLit(b, -0.94F, 0.88F + bob, z1, 0.94F, 2.68F + bob, z1 + 1.05F, 0.09F, 0.09F, 0.12F, 0.0F, MAT_MATTE);
        } else {
            // Tail car panoramic observation stern balcony + ruby tail lamps
            addBoxLit(b, -1.16F, 0.84F + bob, z1, 1.16F, 1.42F + bob, z1 + 1.10F, 0.78F, 0.58F, 0.26F, 0.0F, MAT_METAL);
            addBoxLit(b, -1.04F, 1.56F + bob, z1 - 0.04F, -0.70F, 1.88F + bob, z1 + 0.08F, 1.00F, 0.32F, 0.22F, 1.0F, MAT_METAL);
            addBoxLit(b, 0.70F, 1.56F + bob, z1 - 0.04F, 1.04F, 1.88F + bob, z1 + 0.08F, 1.00F, 0.32F, 0.22F, 1.0F, MAT_METAL);
        }
    }

    private static void buildWheelPair(BufferBuilder b, float z, float cy, float rad, float angle) {
        for (int side = -1; side <= 1; side += 2) {
            float x0 = side > 0 ? 1.18F : -1.36F;
            float x1 = side > 0 ? 1.36F : -1.18F;
            addBoxLit(b, x0, cy - rad, z - rad, x1, cy + rad, z + rad, 0.26F, 0.22F, 0.18F, 0.0F, MAT_METAL);
            // Rotating brass hubcap & spoke accent
            float sx = side > 0 ? x1 + 0.01F : x0 - 0.01F;
            float dx = Mth.cos(angle) * rad * 0.65F;
            float dy = Mth.sin(angle) * rad * 0.65F;
            addBoxLit(b, Math.min(x0, sx), cy - 0.08F + dy, z - 0.08F + dx,
                    Math.max(x1, sx), cy + 0.08F + dy, z + 0.08F + dx,
                    0.85F, 0.65F, 0.26F, 0.0F, MAT_METAL);
        }
    }

    private static void addSlopedNose(BufferBuilder b, float x0, float x1, float yBot, float yTop,
            float zFront, float zBack, float r, float g, float bl) {
        // Sloped top hood
        addQuadLit(b, x0, yBot, zFront, x1, yBot, zFront, x1, yTop, zBack, x0, yTop, zBack, r, g, bl, 0.0F, MAT_MATTE);
        // Bottom
        addQuadLit(b, x0, yBot, zBack, x1, yBot, zBack, x1, yBot, zFront, x0, yBot, zFront, r, g, bl, 0.0F, MAT_MATTE);
        // Left & right tapered sides
        addQuadLit(b, x0, yBot, zFront, x0, yTop, zBack, x0, yBot, zBack, x0, yBot, zBack, r, g, bl, 0.0F, MAT_MATTE);
        addQuadLit(b, x1, yBot, zFront, x1, yBot, zBack, x1, yTop, zBack, x1, yTop, zBack, r, g, bl, 0.0F, MAT_MATTE);
    }

    private static void buildGrandAstrolabe(BufferBuilder b, float cx, float cy, float cz, float time) {
        buildRing3DLit(b, cx, cy, cz, 6.8F, 0.24F, 32, time * 0.20F, 0.44F, 0.22F, 0.94F, 0.74F, 0.34F, 0.72F);
        buildRing3DLit(b, cx, cy, cz, 5.1F, 0.18F, 28, -time * 0.32F, -0.38F, 0.45F, 1.00F, 0.86F, 0.52F, 0.88F);
        buildRing3DLit(b, cx, cy, cz, 3.4F, 0.14F, 24, time * 0.52F, 0.24F, -0.52F, 0.52F, 0.88F, 0.98F, 0.92F);

        // Orbiting miniature golden moon spheres around outer ring
        for (int m = 0; m < 4; m++) {
            float ang = time * 0.45F + m * (float) (Math.PI / 2.0);
            float mx = cx + Mth.cos(ang) * 7.5F;
            float my = cy + Mth.sin(ang * 0.8F) * 2.2F;
            float mz = cz + Mth.sin(ang) * 7.5F;
            buildOctaCrystal(b, mx, my, mz, 0.42F, 0.48F, 1.00F, 0.90F, 0.58F, 1.0F, MAT_METAL);
        }

        // Luminous star-octahedron core
        float pulse = 1.0F + 0.12F * Mth.sin(time * 2.2F);
        buildOctaCrystal(b, cx, cy, cz, 1.35F * pulse, 2.05F * pulse, 1.00F, 0.92F, 0.68F, 1.0F, MAT_METAL);
    }

    private static void buildRing3DLit(BufferBuilder b, float cx, float cy, float cz, float radius,
            float thickness, int segs, float rotY, float tiltX, float tiltZ,
            float r, float g, float bl, float emissive) {
        Matrix4f m = new Matrix4f().translate(cx, cy, cz).rotateX(tiltX).rotateZ(tiltZ).rotateY(rotY);
        Vector3f p0 = new Vector3f(), p1 = new Vector3f(), p2 = new Vector3f(), p3 = new Vector3f();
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
            addQuadLit(b, p0.x, p0.y, p0.z, p1.x, p1.y, p1.z, p2.x, p2.y, p2.z, p3.x, p3.y, p3.z, r, g, bl, emissive, MAT_METAL);

            m.transformPosition(c0 * rOut, -thickness, s0 * rOut, p0);
            m.transformPosition(c0 * rOut, thickness, s0 * rOut, p1);
            m.transformPosition(c1 * rOut, thickness, s1 * rOut, p2);
            m.transformPosition(c1 * rOut, -thickness, s1 * rOut, p3);
            addQuadLit(b, p0.x, p0.y, p0.z, p1.x, p1.y, p1.z, p2.x, p2.y, p2.z, p3.x, p3.y, p3.z, r * 0.88F, g * 0.88F, bl * 0.88F, emissive, MAT_METAL);
        }
    }

    // ═════════════════════════════════════════════════════════════════════
    // Additive & Volumetric 3D Effects (uses PositionColor shader)
    // ═════════════════════════════════════════════════════════════════════

    private static void buildAdditiveEffects(BufferBuilder b, float time, Vector3f right, Vector3f up,
            Vector3f forward, float warp, float eyeZ) {
        float locoBob = Mth.sin(time * 2.5F) * 0.024F;

        // 1. Multi-layer Volumetric Headlamp Cone Beam
        float hz0 = -15.6F;
        float hy = 1.50F + locoBob;
        for (int layer = 0; layer < 2; layer++) {
            float spread = layer == 0 ? 1.0F : 1.85F;
            float len = layer == 0 ? 20.0F : 28.0F;
            float aNear = layer == 0 ? 0.26F : 0.12F;
            float hz1 = hz0 - len;
            addAdditiveQuad(b, -0.30F, hy, hz0, aNear, 0.30F, hy, hz0, aNear,
                    3.6F * spread, hy - 0.60F, hz1, 0.0F, -3.6F * spread, hy - 0.60F, hz1, 0.0F, 1.00F, 0.88F, 0.54F);
            addAdditiveQuad(b, 0.0F, hy - 0.28F, hz0, aNear, 0.0F, hy + 0.28F, hz0, aNear,
                    0.0F, hy + 2.0F * spread, hz1, 0.0F, 0.0F, hy - 1.6F * spread, hz1, 0.0F, 1.00F, 0.88F, 0.54F);
        }

        // 2. Billowing 3D Locomotive Steam / Starlight Plume (28 puffs)
        float chimneyY = 3.85F + locoBob;
        float chimneyZ = -11.55F;
        for (int i = 0; i < 28; i++) {
            float age = frac(time * 0.42F + i / 28.0F);
            float sx = Mth.sin(time * 1.4F + i * 0.9F) * 0.45F * age;
            float sy = chimneyY + age * 4.8F + Mth.sin(age * 4.0F + i) * 0.25F;
            float sz = chimneyZ + age * 26.0F;
            float size = (0.34F + age * 1.65F);
            float alpha = (float) Math.sin(age * Math.PI) * 0.18F;
            addBillboardDiamond(b, sx, sy, sz, size, right, up, 0.98F, 0.86F, 0.64F, alpha);
        }

        // 3. Layered Volumetric Cloud-Sea Banks drifting above the water
        for (int i = 0; i < 18; i++) {
            float s1 = frac((float) Math.sin(i * 41.3F) * 19384.2F);
            float s2 = frac((float) Math.sin(i * 93.7F) * 38192.4F);
            float cx = (s1 - 0.5F) * 95.0F + Mth.sin(time * 0.14F + i) * 3.5F;
            if (Math.abs(cx) < 5.5F) cx += cx >= 0 ? 7.0F : -7.0F;
            float cy = -6.8F + s2 * 2.2F;
            float cz = -95.0F + ((s2 * 130.0F + time * 2.4F) % 130.0F);
            float halfW = 7.5F + s1 * 6.5F;
            addAdditiveQuad(b,
                    cx - halfW, cy, cz - 3.5F, 0.045F,
                    cx + halfW, cy, cz - 3.5F, 0.045F,
                    cx + halfW, cy, cz + 3.5F, 0.045F,
                    cx - halfW, cy, cz + 3.5F, 0.045F,
                    0.45F, 0.56F, 0.82F);
        }

        // 4. Viaduct Lantern Glow Halos
        final float bayLen = 10.0F;
        float scrollZ = (time * 5.8F) % bayLen;
        for (int i = -9; i <= 4; i++) {
            float lz = i * bayLen + scrollZ;
            float distFade = Mth.clamp(1.0F - (Math.abs(lz - eyeZ) / 98.0F), 0.15F, 1.0F);
            addBillboardDiamond(b, -2.22F, 3.04F, lz, 1.05F, right, up, 1.00F, 0.86F, 0.48F, 0.42F * distFade);
            addBillboardDiamond(b, 2.22F, 3.04F, lz, 1.05F, right, up, 1.00F, 0.86F, 0.48F, 0.42F * distFade);
        }

        // 5. 140 Deterministic 3D Drifting Embers, Starlight Motes & Dive Warp Streaks
        float streakScale = warp > 0.02F ? (1.0F + warp * 14.0F) : 1.0F;
        for (int i = 0; i < 140; i++) {
            float s1 = frac((float) Math.sin(i * 12.9898F) * 43758.5453F);
            float s2 = frac((float) Math.sin(i * 78.233F) * 29183.2143F);
            float s3 = frac((float) Math.sin(i * 45.164F) * 19283.7192F);

            float speed = 0.65F + s1 * 1.55F;
            float px = (s1 - 0.5F) * 34.0F + Mth.sin(time * 0.55F + i) * 0.9F;
            float py = -4.5F + ((s2 * 18.0F + time * 0.42F * speed) % 18.0F);
            float pz = -52.0F + ((s3 * 72.0F + time * (2.2F + warp * 18.0F) * speed) % 72.0F);

            float twinkle = 0.45F + 0.55F * Mth.sin(time * (2.2F + s2 * 2.5F) + i * 1.9F);
            float size = (0.08F + s3 * 0.17F) * (0.75F + 0.35F * twinkle);
            boolean warm = (i % 3) != 0;
            float r = warm ? 1.00F : 0.66F;
            float g = warm ? 0.86F : 0.88F;
            float bl = warm ? 0.46F : 1.00F;

            if (streakScale > 1.2F) {
                float sx = forward.x * size * streakScale;
                float sy = forward.y * size * streakScale;
                float sz = forward.z * size * streakScale;
                float rx = right.x * size * 0.65F;
                float ry = right.y * size * 0.65F;
                float rz = right.z * size * 0.65F;
                b.addVertex(px - rx, py - ry, pz - rz).setColor(r, g, bl, 0.62F * twinkle);
                b.addVertex(px + rx, py + ry, pz + rz).setColor(r, g, bl, 0.62F * twinkle);
                b.addVertex(px + sx + rx, py + sy + ry, pz + sz + rz).setColor(r, g, bl, 0.0F);
                b.addVertex(px + sx - rx, py + sy - ry, pz + sz - rz).setColor(r, g, bl, 0.0F);
            } else {
                addBillboardDiamond(b, px, py, pz, size, right, up, r, g, bl, 0.60F * twinkle);
            }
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
