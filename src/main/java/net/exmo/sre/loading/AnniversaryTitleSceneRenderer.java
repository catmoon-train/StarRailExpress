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

/**
 * 1st Anniversary Voxel/Pixel-Art 3D Title Scene Renderer.
 * <p>
 * Opening state shows the peaceful night viaduct &amp; train; upon pressing any key, surrounding
 * blocks gradually fracture and spiral into zero-gravity debris, luminous starlight rails ignite
 * beneath the train as it transforms into an Interstellar Express, and a colossal 3D cosmic
 * wormhole opens directly ahead of the locomotive.
 */
@Environment(EnvType.CLIENT)
public final class AnniversaryTitleSceneRenderer {

    private static final Logger LOGGER = LogUtils.getLogger();

    private static final int MAX_TARGET_W = 1280;
    private static final int MAX_TARGET_H = 720;

    private static final float MAT_MATTE = 0.0F;
    private static final float MAT_WATER = 0.5F;
    private static final float MAT_METAL = 1.0F;

    private static final float WORMHOLE_X = 0.0F;
    private static final float WORMHOLE_Y = 3.4F;
    private static final float WORMHOLE_Z = -44.0F;

    // Reusable per-frame scratch objects (render-thread only)
    private static final Matrix4f SCRATCH_OLD_PROJ = new Matrix4f();
    private static final Matrix4f SCRATCH_ID = new Matrix4f();
    private static final Matrix4f SCRATCH_PROJ = new Matrix4f();
    private static final Matrix4f SCRATCH_VIEW = new Matrix4f();
    private static final Matrix4f SCRATCH_VP = new Matrix4f();
    private static final Matrix4f SCRATCH_ROT = new Matrix4f();
    private static final Vector3f SCRATCH_FWD = new Vector3f();
    private static final Vector3f SCRATCH_RIGHT = new Vector3f();
    private static final Vector3f SCRATCH_UP = new Vector3f();
    private static final Vector3f SCRATCH_V0 = new Vector3f();
    private static final Vector3f SCRATCH_V1 = new Vector3f();
    private static final Vector3f SCRATCH_V2 = new Vector3f();
    private static final Vector3f SCRATCH_V3 = new Vector3f();
    private static final Vector4f SCRATCH_WH_POS = new Vector4f();

    // Precomputed deterministic seed tables (avoids per-frame Math.sin hashes)
    private static final int DEBRIS_COUNT = 112;
    private static final float[] DEBRIS_S1 = new float[DEBRIS_COUNT];
    private static final float[] DEBRIS_S2 = new float[DEBRIS_COUNT];
    private static final float[] DEBRIS_S3 = new float[DEBRIS_COUNT];

    private static final int SPARK_COUNT = 48;
    private static final float[] SPARK_S1 = new float[SPARK_COUNT];
    private static final float[] SPARK_S2 = new float[SPARK_COUNT];
    private static final float[] SPARK_S3 = new float[SPARK_COUNT];

    private static final int ORBIT_SHARD_COUNT = 28;
    private static final float[] ORBIT_S1 = new float[ORBIT_SHARD_COUNT];
    private static final float[] ORBIT_S2 = new float[ORBIT_SHARD_COUNT];
    private static final float[] ORBIT_S3 = new float[ORBIT_SHARD_COUNT];

    private static final int BAY_MIN = -7;
    private static final int BAY_MAX = 4;
    private static final float[] BAY_THRESHOLDS = new float[BAY_MAX - BAY_MIN + 1];

    private static final int MIST_COUNT = 8;
    private static final float[] MIST_S1 = new float[MIST_COUNT];
    private static final float[] MIST_S2 = new float[MIST_COUNT];

    private static final int WARP_STREAK_COUNT = 36;
    private static final float[] STREAK_S1 = new float[WARP_STREAK_COUNT];
    private static final float[] STREAK_S2 = new float[WARP_STREAK_COUNT];

    private static final int FIREFLY_COUNT = 40;
    private static final float[] FLY_S1 = new float[FIREFLY_COUNT];
    private static final float[] FLY_S2 = new float[FIREFLY_COUNT];
    private static final float[] FLY_S3 = new float[FIREFLY_COUNT];

    static {
        for (int i = 0; i < DEBRIS_COUNT; i++) {
            DEBRIS_S1[i] = frac((float) Math.sin(i * 19.31F) * 43758.5453F);
            DEBRIS_S2[i] = frac((float) Math.sin(i * 73.17F) * 29183.2143F);
            DEBRIS_S3[i] = frac((float) Math.sin(i * 41.89F) * 19283.7192F);
        }
        for (int i = 0; i < SPARK_COUNT; i++) {
            SPARK_S1[i] = frac((float) Math.sin((i + 5) * 37.91F) * 28491.317F);
            SPARK_S2[i] = frac((float) Math.sin((i + 5) * 83.47F) * 19473.829F);
            SPARK_S3[i] = frac((float) Math.sin((i + 5) * 53.19F) * 41928.513F);
        }
        for (int i = 0; i < ORBIT_SHARD_COUNT; i++) {
            ORBIT_S1[i] = frac((float) Math.sin((i + 11) * 27.13F) * 31928.4317F);
            ORBIT_S2[i] = frac((float) Math.sin((i + 11) * 61.79F) * 18473.9281F);
            ORBIT_S3[i] = frac((float) Math.sin((i + 11) * 97.43F) * 49281.1927F);
        }
        for (int i = BAY_MIN; i <= BAY_MAX; i++) {
            BAY_THRESHOLDS[i - BAY_MIN] = 0.06F + frac((float) Math.sin((i + 15) * 41.7F) * 19384.2F) * 0.46F;
        }
        for (int i = 0; i < MIST_COUNT; i++) {
            MIST_S1[i] = frac((float) Math.sin(i * 41.3F) * 19384.2F);
            MIST_S2[i] = frac((float) Math.sin(i * 93.7F) * 38192.4F);
        }
        for (int i = 0; i < WARP_STREAK_COUNT; i++) {
            STREAK_S1[i] = frac((float) Math.sin(i * 33.71F) * 18392.1F);
            STREAK_S2[i] = frac((float) Math.sin(i * 91.13F) * 29481.7F);
        }
        for (int i = 0; i < FIREFLY_COUNT; i++) {
            FLY_S1[i] = frac((float) Math.sin(i * 12.9898F) * 43758.5453F);
            FLY_S2[i] = frac((float) Math.sin(i * 78.233F) * 29183.2143F);
            FLY_S3[i] = frac((float) Math.sin(i * 45.164F) * 19283.7192F);
        }
    }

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
     * Renders the 3D 1st-Anniversary scene (Shatter -> Interstellar Express -> Wormhole) into {@code g}.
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
        float scaleDown = Math.min(1.0F, Math.min(MAX_TARGET_W / (float) fbW, MAX_TARGET_H / (float) fbH));
        int rtW = Math.max(64, (int) (fbW * scaleDown));
        int rtH = Math.max(64, (int) (fbH * scaleDown));

        g.flush();
        SCRATCH_OLD_PROJ.set(RenderSystem.getProjectionMatrix());
        RenderSystem.getModelViewStack().pushMatrix();

        float t = easeInOutCubic(rawIntro);
        float camYawOffset = parallaxX * 0.072F;
        float camPitchOffset = parallaxY * 0.045F;

        // Compute camera & project exact 3D rift position into screen UV before Pass 1
        float idleOrbit = Mth.sin(timeSec * 0.20F) * (waitingForContinue ? 0.90F : 0.28F);
        float idleBob = Mth.cos(timeSec * 0.28F) * 0.10F;

        float tremorEnv = waitingForContinue ? 0.0F
                : (rawIntro > 0.10F && rawIntro < 0.56F
                        ? Mth.sin(((rawIntro - 0.10F) / 0.46F) * (float) Math.PI) * 0.075F
                        : 0.0F);
        float tremorX = tremorEnv * Mth.sin(timeSec * 43.0F);
        float tremorY = tremorEnv * Mth.cos(timeSec * 39.0F);

        float eyeX = bezier(t, -14.6F, -11.4F, -9.8F) + parallaxX * 0.78F + idleOrbit + tremorX;
        float eyeY = bezier(t, 10.4F, 2.35F, 3.5F) - parallaxY * 0.42F + idleBob + tremorY;
        float eyeZ = bezier(t, 18.0F, 3.2F, 12.6F);

        float tgtX = bezier(t, -0.5F, -1.6F, -2.6F) + parallaxX * 1.45F;
        float tgtY = bezier(t, 2.3F, 2.5F, 2.9F) - parallaxY * 0.95F;
        float tgtZ = bezier(t, -13.5F, -20.0F, -22.0F);

        float pullBack = waitingForContinue ? 0.0F : Mth.sin(smoothstep(0.0F, 0.28F, rawIntro) * (float) Math.PI);
        float divePhase = smoothstep(0.14F, 0.94F, rawIntro);
        float diveEnvelope = waitingForContinue ? 0.0F : Mth.sin(divePhase * (float) Math.PI);
        float fovDeg = (waitingForContinue ? 48.0F : Mth.lerp(t, 48.0F, 51.0F)) - pullBack * 2.2F + diveEnvelope * 11.0F;
        float rollRad = (float) Math.toRadians(diveEnvelope * -4.2F + parallaxX * -0.55F);

        float aspect = rtW / (float) Math.max(1, rtH);
        SCRATCH_PROJ.setPerspective((float) Math.toRadians(fovDeg), aspect, 0.15F, 280.0F);
        SCRATCH_VIEW.identity()
                .rotateZ(rollRad)
                .lookAt(eyeX, eyeY, eyeZ, tgtX, tgtY, tgtZ, 0.0F, 1.0F, 0.0F);

        SCRATCH_VP.set(SCRATCH_PROJ).mul(SCRATCH_VIEW);
        SCRATCH_WH_POS.set(WORMHOLE_X, WORMHOLE_Y, WORMHOLE_Z, 1.0F).mul(SCRATCH_VP);
        float whScreenX = 0.56F;
        float whScreenY = 0.52F;
        if (SCRATCH_WH_POS.w > 0.001F) {
            whScreenX = Mth.clamp((SCRATCH_WH_POS.x / SCRATCH_WH_POS.w) * 0.5F + 0.5F, -0.2F, 1.2F);
            whScreenY = Mth.clamp((SCRATCH_WH_POS.y / SCRATCH_WH_POS.w) * 0.5F + 0.5F, -0.2F, 1.2F);
        }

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

            // ── Pass 1: Pixel-Art Night Sky -> 360 Deep Space ────────────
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
            sky.safeGetUniform("IntroProgress").set(t);
            sky.safeGetUniform("CosmicProgress").set(cosmic);
            sky.safeGetUniform("WormholeScreenPos").set(whScreenX, whScreenY);
            sky.safeGetUniform("WarpTension").set(Mth.clamp(warp, 0.0F, 1.0F));
            sky.safeGetUniform("RiftState").set(riftCrack, easeOutCubic(wormhole));
            RenderSystem.setShader(() -> sky);

            BufferBuilder skyBuf = Tesselator.getInstance().begin(
                    VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            skyBuf.addVertex(-1.0F, -1.0F, 0.0F).setUv(0.0F, 0.0F).setColor(-1);
            skyBuf.addVertex(1.0F, -1.0F, 0.0F).setUv(1.0F, 0.0F).setColor(-1);
            skyBuf.addVertex(1.0F, 1.0F, 0.0F).setUv(1.0F, 1.0F).setColor(-1);
            skyBuf.addVertex(-1.0F, 1.0F, 0.0F).setUv(0.0F, 1.0F).setColor(-1);
            BufferUploader.drawWithShader(skyBuf.buildOrThrow());

            // ── Pass 2: Dramatic Curved Camera & Shattering/Interstellar 3D
            RenderSystem.setProjectionMatrix(SCRATCH_PROJ, VertexSorting.DISTANCE_TO_ORIGIN);
            RenderSystem.getModelViewStack().identity().mul(SCRATCH_VIEW);
            RenderSystem.applyModelViewMatrix();

            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();

            float locoBob = Mth.sin(timeSec * 2.4F) * 0.020F;
            world.safeGetUniform("Time").set(timeSec);
            world.safeGetUniform("CameraPos").set(eyeX, eyeY, eyeZ);
            world.safeGetUniform("HeadlampPos").set(0.0F, 1.68F + locoBob, -15.75F);
            world.safeGetUniform("CosmicProgress").set(cosmic);
            world.safeGetUniform("WormholePos").set(WORMHOLE_X, WORMHOLE_Y, WORMHOLE_Z);
            RenderSystem.setShader(() -> world);

            BufferBuilder worldBuf = Tesselator.getInstance().begin(
                    VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            buildLitWorld(worldBuf, timeSec, shatter, cosmic, railGrow, trainTransform);
            BufferUploader.drawWithShader(worldBuf.buildOrThrow());

            // ── Pass 2b: Alpha-Blended Voxel Smoke Cubes ─────────────────
            RenderSystem.depthMask(false);
            RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(GameRenderer::getPositionColorShader);

            BufferBuilder smokeBuf = Tesselator.getInstance().begin(
                    VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            buildVoxelSmokePlume(smokeBuf, timeSec, locoBob, cosmic);
            BufferUploader.drawWithShader(smokeBuf.buildOrThrow());

            // ── Pass 2c: Starlight Vortex, Beams, Fireflies & Fireworks ──
            RenderSystem.disableCull();
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);

            SCRATCH_FWD.set(tgtX - eyeX, tgtY - eyeY, tgtZ - eyeZ).normalize();
            SCRATCH_RIGHT.set(SCRATCH_FWD).cross(0.0F, 1.0F, 0.0F).normalize();
            SCRATCH_UP.set(SCRATCH_RIGHT).cross(SCRATCH_FWD).normalize();

            BufferBuilder fxBuf = Tesselator.getInstance().begin(
                    VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            buildRestrainedEffects(fxBuf, timeSec, SCRATCH_RIGHT, SCRATCH_UP, eyeZ, locoBob,
                    waitingForContinue, celebrationTime, riftCrack, shatter, cosmic, trainTransform, wormhole);
            BufferUploader.drawWithShader(fxBuf.buildOrThrow());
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

        // ── Pass 3: Clean Tight Bloom, Gravitational Warp & Vignette Composite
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
        composite.safeGetUniform("SunPos").set(0.56F + camYawOffset * 0.14F, 0.52F + camPitchOffset * 0.11F);
        composite.safeGetUniform("WormholeScreenPos").set(whScreenX, whScreenY);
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
     */
    private static boolean renderDirectPositionColorFallback(GuiGraphics g, int guiW, int guiH,
            float timeSec, float rawIntro, float riftCrack, float shatter, float cosmic,
            float railGrow, float trainTransform, float wormhole,
            float flash, float parallaxX, float parallaxY, boolean waitingForContinue,
            float celebrationTime) {
        if (GameRenderer.getPositionColorShader() == null) {
            return false;
        }
        int topCol = cosmic > 0.5F ? 0xFF050610 : 0xFF070A16;
        int botCol = cosmic > 0.5F ? 0xFF0D0A1C : 0xFF1F1612;
        g.fillGradient(0, 0, guiW, guiH, topCol, botCol);
        g.flush();

        float t = easeInOutCubic(rawIntro);
        SCRATCH_OLD_PROJ.set(RenderSystem.getProjectionMatrix());
        RenderSystem.getModelViewStack().pushMatrix();
        try {
            float idleOrbit = Mth.sin(timeSec * 0.20F) * (waitingForContinue ? 0.90F : 0.28F);
            float eyeX = bezier(t, -14.6F, -11.4F, -9.8F) + parallaxX * 0.78F + idleOrbit;
            float eyeY = bezier(t, 10.4F, 2.35F, 3.5F) - parallaxY * 0.42F;
            float eyeZ = bezier(t, 18.0F, 3.2F, 12.6F);
            float tgtX = bezier(t, -0.5F, -1.6F, -2.6F) + parallaxX * 1.45F;
            float tgtY = bezier(t, 2.3F, 2.5F, 2.9F) - parallaxY * 0.95F;
            float tgtZ = bezier(t, -13.5F, -20.0F, -22.0F);

            float aspect = guiW / (float) Math.max(1, guiH);
            SCRATCH_PROJ.setPerspective((float) Math.toRadians(51.0), aspect, 0.15F, 240.0F);
            RenderSystem.setProjectionMatrix(SCRATCH_PROJ, VertexSorting.DISTANCE_TO_ORIGIN);
            SCRATCH_VIEW.identity().lookAt(eyeX, eyeY, eyeZ, tgtX, tgtY, tgtZ, 0.0F, 1.0F, 0.0F);
            RenderSystem.getModelViewStack().identity().mul(SCRATCH_VIEW);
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
            if (shatter < 0.78F) {
                float seaY = -8.5F - shatter * 18.0F;
                addTranslucentCube(buf, -140.0F, seaY, -140.0F, 140.0F, seaY + 0.1F, 50.0F, 0.04F, 0.055F, 0.11F, 1.0F);
            }
            if (railGrow > 0.05F) {
                float zFront = Mth.lerp(easeOutCubic(railGrow), 16.0F, WORMHOLE_Z + 1.5F);
                addTranslucentCube(buf, -0.94F, 0.16F, zFront, -0.78F, 0.28F, 45.0F, 0.78F, 0.84F, 1.0F, cosmic);
                addTranslucentCube(buf, 0.78F, 0.16F, zFront, 0.94F, 0.28F, 45.0F, 0.78F, 0.84F, 1.0F, cosmic);
            }
            addTranslucentCube(buf, -1.36F, 0.84F + locoBob, -15.65F, 1.36F, 2.52F + locoBob, -3.2F, 0.14F, 0.15F, 0.24F, 1.0F);
            addTranslucentCube(buf, -1.38F, 0.84F + locoBob, -2.5F, 1.38F, 2.76F + locoBob, 31.5F, 0.14F, 0.15F, 0.23F, 1.0F);
            addTranslucentCube(buf, -1.41F, 1.36F + locoBob, -15.0F, 1.41F, 1.50F + locoBob, 31.5F, 0.76F, 0.58F, 0.25F, 1.0F);
            if (riftCrack > 0.02F || wormhole > 0.02F) {
                float wHalf = Mth.lerp(easeOutCubic(wormhole), 0.14F, 1.55F);
                float hHalf = 5.8F * Math.max(riftCrack * 0.75F, wormhole);
                addTranslucentCube(buf, WORMHOLE_X - wHalf * 1.25F, WORMHOLE_Y - hHalf * 1.06F, WORMHOLE_Z - 0.35F,
                        WORMHOLE_X + wHalf * 1.25F, WORMHOLE_Y + hHalf * 1.06F, WORMHOLE_Z + 0.35F,
                        0.66F, 0.32F, 0.98F, 0.88F);
                addTranslucentCube(buf, WORMHOLE_X - wHalf, WORMHOLE_Y - hHalf, WORMHOLE_Z - 0.15F,
                        WORMHOLE_X + wHalf, WORMHOLE_Y + hHalf, WORMHOLE_Z + 0.45F,
                        0.05F, 0.015F, 0.12F, 1.0F);
            }
            BufferUploader.drawWithShader(buf.buildOrThrow());

            RenderSystem.depthMask(false);
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            SCRATCH_FWD.set(tgtX - eyeX, tgtY - eyeY, tgtZ - eyeZ).normalize();
            SCRATCH_RIGHT.set(SCRATCH_FWD).cross(0.0F, 1.0F, 0.0F).normalize();
            SCRATCH_UP.set(SCRATCH_RIGHT).cross(SCRATCH_FWD).normalize();
            BufferBuilder fx = Tesselator.getInstance().begin(
                    VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            buildRestrainedEffects(fx, timeSec, SCRATCH_RIGHT, SCRATCH_UP, eyeZ, locoBob,
                    waitingForContinue, celebrationTime, riftCrack, shatter, cosmic, trainTransform, wormhole);
            BufferUploader.drawWithShader(fx.buildOrThrow());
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

    // ═════════════════════════════════════════════════════════════════════
    // Lit Voxel 3D World Builders (Shattering Hills/Viaduct + Star-Train + Wormhole)
    // ═════════════════════════════════════════════════════════════════════

    private static void buildLitWorld(BufferBuilder b, float time, float shatter,
            float cosmic, float railGrow, float trainTransform) {
        // 1. Starlit sea ripples, breaks into staggered tiles, sinks gently & fades smoothly into the void
        if (shatter < 0.90F) {
            buildDissolvingSea(b, time, shatter);
        }

        // 2. Stepped voxel mountain hills (tremble, lift in zero-G, then shatter wave-by-wave)
        if (shatter < 0.62F) {
            buildSteppedVoxelHills(b, time, shatter);
        }

        // 3. Stone-brick viaduct bays (tremble + zero-G lift right before detaching)
        if (shatter < 0.56F) {
            final float bayLen = 10.0F;
            float scrollZ = (time * 5.2F) % bayLen;
            for (int i = BAY_MIN; i <= BAY_MAX; i++) {
                float zCenter = i * bayLen + scrollZ;
                float bayThresh = BAY_THRESHOLDS[i - BAY_MIN];
                if (shatter < bayThresh) {
                    float preJitter = 0.0F;
                    float preY = 0.0F;
                    if (shatter > bayThresh - 0.14F) {
                        float lift = (shatter - (bayThresh - 0.14F)) / 0.14F;
                        preY = lift * lift * 0.35F;
                        preJitter = Mth.sin(time * 55.0F + i * 3.1F) * 0.08F * lift;
                    }
                    buildVoxelViaductBay(b, zCenter + preJitter, preY, bayLen, (i & 1) == 0);
                }
            }

            // Unlit dark-bronze catenary fades away as viaduct shatters
            addBoxLit(b, -1.08F, 5.20F, -105.0F, -1.04F, 5.24F, 55.0F, 0.42F, 0.34F, 0.22F, 0.0F, MAT_METAL);
            addBoxLit(b, 1.04F, 5.20F, -105.0F, 1.08F, 5.24F, 55.0F, 0.42F, 0.34F, 0.22F, 0.0F, MAT_METAL);
        }

        // 4. Shattered 3D Voxel Debris spiraling & pulling toward the rift mouth (despawns at shatter=1)
        if (shatter > 0.03F && shatter < 0.99F) {
            buildShatteredDebris(b, time, shatter);
        }

        // 4b. Persistent slow-orbiting stone & brass space remnants in deep cosmic mode
        if (cosmic > 0.25F) {
            buildOrbitingSpaceShards(b, time, smoothstep(0.25F, 0.70F, cosmic));
        }

        // 5. Luminous Astral Starlight Rails shooting forward into the Deep-Purple Void Rift
        if (railGrow > 0.01F) {
            buildAstralStarRails(b, time, cosmic, railGrow);
        }

        // 6. StarRail Express -> Interstellar Express (clean flush Art-Deco streamliner)
        buildVoxelLocomotive(b, -15.8F, time, trainTransform);
        buildVoxelCarriage(b, -2.2F, 1, false, time, trainTransform);
        buildVoxelCarriage(b, 9.8F, 2, false, time, trainTransform);
        buildVoxelCarriage(b, 21.8F, 3, true, time, trainTransform);
    }

    private static void buildDissolvingSea(BufferBuilder b, float time, float shatter) {
        final int cols = 6;
        final int rows = 8;
        final float tileW = 56.0F;
        final float tileL = 30.0F;
        final float startX = -168.0F;
        final float startZ = -170.0F;

        for (int ix = 0; ix < cols; ix++) {
            float x0 = startX + ix * tileW;
            float x1 = x0 + tileW;
            float normX = Math.abs((ix - 2.5F) / 2.5F);
            for (int iz = 0; iz < rows; iz++) {
                float z0 = startZ + iz * tileL;
                float z1 = z0 + tileL;
                float normZ = iz / (float) (rows - 1);
                // Outer & distant tiles dissolve first; inner corridor tiles fade last
                float tileThresh = 0.36F + (1.0F - normX) * 0.24F + normZ * 0.28F;
                if (shatter >= tileThresh) {
                    continue;
                }
                float fadeStart = Math.max(0.0F, tileThresh - 0.32F);
                float alpha = 1.0F - smoothstep(fadeStart, tileThresh, shatter);
                if (alpha <= 0.015F) {
                    continue;
                }
                float sinkStart = Math.max(0.0F, tileThresh - 0.26F);
                float sinkP = smoothstep(sinkStart, tileThresh, shatter);
                float yBase = -8.5F - sinkP * sinkP * 6.5F + Mth.sin(time * 1.4F + ix * 0.9F + iz * 1.1F) * 0.06F;
                float tilt = sinkP * 0.65F * ((ix & 1) == 0 ? 1.0F : -1.0F);
                addQuadLitAlpha(b,
                        x0, yBase - tilt, z0,
                        x1, yBase + tilt, z0,
                        x1, yBase + tilt, z1,
                        x0, yBase - tilt, z1,
                        0.040F, 0.054F, 0.110F, 0.0F, MAT_WATER, alpha);
            }
        }
    }

    private static void buildSteppedVoxelHills(BufferBuilder b, float time, float shatter) {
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

            float tBase = 0.08F + (i * 0.06F);
            float tMid = 0.14F + (i * 0.06F);
            float tTop = 0.20F + (i * 0.06F);

            if (shatter < tBase) {
                float lift = shatter > tBase - 0.14F ? (shatter - (tBase - 0.14F)) / 0.14F : 0.0F;
                float px = hx + Mth.sin(time * 48.0F + i * 2.3F) * 0.08F * lift;
                float py = y0 + lift * lift * 0.35F;
                addBoxLit(b, px - w, py, hz - w, px + w, py + h * 0.40F, hz + w, r, g, bl, 0.0F, MAT_MATTE);
            }
            if (shatter < tMid) {
                float lift = shatter > tMid - 0.14F ? (shatter - (tMid - 0.14F)) / 0.14F : 0.0F;
                float px = hx + Mth.sin(time * 52.0F + i * 3.1F) * 0.08F * lift;
                float py = y0 + h * 0.40F + lift * lift * 0.35F;
                addBoxLit(b, px - w * 0.66F, py, hz - w * 0.66F,
                        px + w * 0.66F, py + h * 0.34F, hz + w * 0.66F,
                        r * 1.06F, g * 1.06F, bl * 1.06F, 0.0F, MAT_MATTE);
            }
            if (shatter < tTop) {
                float lift = shatter > tTop - 0.14F ? (shatter - (tTop - 0.14F)) / 0.14F : 0.0F;
                float px = hx + Mth.sin(time * 56.0F + i * 4.1F) * 0.08F * lift;
                float py = y0 + h * 0.74F + lift * lift * 0.35F;
                addBoxLit(b, px - w * 0.34F, py, hz - w * 0.34F,
                        px + w * 0.34F, py + h * 0.26F, hz + w * 0.34F,
                        r * 1.12F, g * 1.12F, bl * 1.12F, 0.0F, MAT_MATTE);
            }
        }

        if (shatter < 0.45F) {
            float[][] shoreLights = {
                    { -29.0F, -7.8F, -52.0F },
                    { -31.5F, -7.2F, -48.0F },
                    { 31.0F, -7.8F, -62.0F },
                    { 33.5F, -7.2F, -58.0F },
                    { 29.0F, -7.6F, -28.0F }
            };
            for (int i = 0; i < shoreLights.length; i++) {
                float twinkle = (0.75F + 0.25F * Mth.sin(time * 2.2F + i * 1.9F)) * (1.0F - shatter / 0.45F);
                float lx = shoreLights[i][0], ly = shoreLights[i][1], lz = shoreLights[i][2];
                addBoxLit(b, lx - 0.22F, ly, lz - 0.22F, lx + 0.22F, ly + 0.44F, lz + 0.22F,
                        1.00F * twinkle, 0.82F * twinkle, 0.42F * twinkle, 1.0F, MAT_METAL);
            }
        }
    }

    private static void buildShatteredDebris(BufferBuilder b, float time, float shatter) {
        final float lifeSpan = 0.46F;
        for (int i = 0; i < DEBRIS_COUNT; i++) {
            float s1 = DEBRIS_S1[i];
            float s2 = DEBRIS_S2[i];
            float s3 = DEBRIS_S3[i];

            float spawnAt = s1 * 0.52F;
            float age = (shatter - spawnAt) / lifeSpan;
            if (age <= 0.0F || age >= 1.0F) {
                continue;
            }

            // Origin near viaduct or flanking hills
            boolean fromViaduct = (i % 3) != 0;
            float ox = fromViaduct
                    ? (s2 - 0.5F) * 5.8F
                    : ((i % 2 == 0 ? 1.0F : -1.0F) * (24.0F + s2 * 38.0F));
            float oy = fromViaduct ? (-3.5F + s3 * 4.2F) : (-6.0F + s3 * 13.0F);
            float oz = -65.0F + s1 * 92.0F;

            // Burst outward briefly, then accelerate along spiral pull toward the wormhole mouth
            float burst = Mth.sin(Math.min(1.0F, age * 1.45F) * (float) Math.PI);
            float pull = age * age;
            float spiralAng = age * 4.2F + i * 0.9F;
            float swirlR = (1.0F - pull) * (1.8F + s2 * 3.4F) * burst;

            float cx = Mth.lerp(pull, ox, WORMHOLE_X) + Mth.cos(spiralAng) * swirlR;
            float cy = Mth.lerp(pull, oy, WORMHOLE_Y) + burst * (1.6F + s3 * 3.5F) + Mth.sin(spiralAng) * swirlR * 0.6F;
            float cz = Mth.lerp(pull, oz, WORMHOLE_Z);

            float half = (0.26F + s3 * 0.40F) * (1.0F - pull * 0.78F);
            if (half <= 0.03F) {
                continue;
            }

            boolean isBrass = (i % 7 == 0);
            float r = isBrass ? 0.78F : (0.17F + s2 * 0.08F);
            float g = isBrass ? 0.58F : (0.17F + s2 * 0.07F);
            float bl = isBrass ? 0.28F : (0.24F + s2 * 0.08F);
            float mat = isBrass ? MAT_METAL : MAT_MATTE;

            float spin = (time * 1.5F + age * 6.5F) * (0.6F + s1);
            SCRATCH_ROT.identity()
                    .translate(cx, cy, cz)
                    .rotateY(spin * (i % 2 == 0 ? 1.0F : -1.0F) + s1 * 6.28F)
                    .rotateX(spin * 0.75F + s2 * 6.28F);
            addRotatedCubeLit(b, SCRATCH_ROT, half, r, g, bl, mat,
                    SCRATCH_V0, SCRATCH_V1, SCRATCH_V2, SCRATCH_V3);
        }
    }

    private static void buildOrbitingSpaceShards(BufferBuilder b, float time, float visibility) {
        final int shardLimit = Math.min(18, ORBIT_SHARD_COUNT);
        for (int i = 0; i < shardLimit; i++) {
            float s1 = ORBIT_S1[i];
            float s2 = ORBIT_S2[i];
            float s3 = ORBIT_S3[i];

            float ang = s1 * 6.2831853F + time * (0.08F + s2 * 0.11F) * ((i & 1) == 0 ? 1.0F : -0.75F);
            float orbitR = 13.0F + s2 * 14.0F;
            float cx = WORMHOLE_X + Mth.cos(ang) * orbitR;
            float cy = WORMHOLE_Y + Mth.sin(ang) * (orbitR * 0.62F) + (s3 - 0.5F) * 6.0F;
            float cz = WORMHOLE_Z + 8.0F + s3 * 36.0F;

            // Keep clear of the train corridor directly above the tracks
            if (Math.abs(cx) < 5.0F && cy > -1.0F && cy < 7.5F && cz > -20.0F) {
                cx += (cx >= 0.0F ? 6.0F : -6.0F);
            }

            float half = (0.10F + s3 * 0.12F) * visibility;
            if (half <= 0.02F) {
                continue;
            }

            boolean isViolet = (i % 4 == 0);
            float r = isViolet ? 0.28F : (0.12F + s2 * 0.06F);
            float g = isViolet ? 0.14F : (0.11F + s2 * 0.05F);
            float bl = isViolet ? 0.44F : (0.22F + s2 * 0.08F);
            float mat = isViolet ? MAT_METAL : MAT_MATTE;

            float spin = time * (0.35F + s1 * 0.45F);
            SCRATCH_ROT.identity()
                    .translate(cx, cy, cz)
                    .rotateY(spin * ((i & 1) == 0 ? 1.0F : -1.0F) + s2 * 6.28F)
                    .rotateX(spin * 0.55F + s3 * 6.28F);
            addRotatedCubeLit(b, SCRATCH_ROT, half, r, g, bl, mat,
                    SCRATCH_V0, SCRATCH_V1, SCRATCH_V2, SCRATCH_V3);
        }
    }

    private static void buildAstralStarRails(BufferBuilder b, float time, float cosmic, float railGrow) {
        float glow = Mth.clamp(Math.max(cosmic, railGrow * 0.90F), 0.0F, 1.0F);
        float zFront = Mth.lerp(easeOutCubic(railGrow), 16.0F, WORMHOLE_Z + 1.5F);
        float zBack = 46.0F;

        // Twin luminous lavender-cyan starlight rails leading seamlessly into the Void Rift mouth
        addBoxLit(b, -0.94F, 0.14F, zFront, -0.78F, 0.26F, zBack,
                0.78F * glow, 0.84F * glow, 1.00F * glow, glow, MAT_METAL);
        addBoxLit(b, 0.78F, 0.14F, zFront, 0.94F, 0.26F, zBack,
                0.78F * glow, 0.84F * glow, 1.00F * glow, glow, MAT_METAL);
        // Inner warm champagne-gold guide rail
        addBoxLit(b, -0.08F, 0.12F, zFront, 0.08F, 0.18F, zBack,
                1.00F * glow, 0.86F * glow, 0.54F * glow, glow * 0.95F, MAT_METAL);

        // Bright leading starlight pulse at the rail tip while extending forward
        if (railGrow > 0.02F && railGrow < 0.98F) {
            addBoxLit(b, -1.55F, 0.12F, zFront, 1.55F, 0.32F, zFront + 0.55F,
                    0.86F, 0.82F, 1.00F, 1.0F, MAT_METAL);
        }

        // Scrolling glowing astral sleepers (warm gold chevron sleepers beneath the Express)
        float step = 2.6F;
        float scrollZ = (time * 9.5F) % step;
        for (int i = -18; i <= 18; i++) {
            float sz = i * step + scrollZ;
            if (sz < zFront || sz > zBack) {
                continue;
            }
            float pulse = 0.78F + 0.22F * Mth.sin(time * 4.2F - sz * 0.35F);
            float rg = 0.96F * glow * pulse;
            float gg = 0.82F * glow * pulse;
            float bg = 0.48F * glow * pulse;
            addQuadLit(b, -1.42F, 0.12F, sz + 0.38F, -0.06F, 0.12F, sz,
                    -0.06F, 0.12F, sz + 0.18F, -1.42F, 0.12F, sz + 0.56F,
                    rg, gg, bg, glow * 0.88F, MAT_METAL);
            addQuadLit(b, 0.06F, 0.12F, sz, 1.42F, 0.12F, sz + 0.38F,
                    1.42F, 0.12F, sz + 0.56F, 0.06F, 0.12F, sz + 0.18F,
                    rg, gg, bg, glow * 0.88F, MAT_METAL);
        }
    }

    private static void buildVoxelViaductBay(BufferBuilder b, float zCenter, float yOffset, float bayLen,
            boolean hasCatenaryPortal) {
        float z0 = zCenter - bayLen * 0.5F;
        float z1 = zCenter + bayLen * 0.5F;

        addBoxLit(b, -2.85F, -0.58F + yOffset, z0, 2.85F, yOffset, z1, 0.21F, 0.20F, 0.24F, 0.0F, MAT_MATTE);
        addBoxLit(b, -1.70F, yOffset, z0, 1.70F, 0.13F + yOffset, z1, 0.12F, 0.11F, 0.14F, 0.0F, MAT_MATTE);

        addBoxLit(b, -2.92F, -0.18F + yOffset, z0, -2.68F, 0.10F + yOffset, z1, 0.68F, 0.50F, 0.24F, 0.0F, MAT_METAL);
        addBoxLit(b, 2.68F, -0.18F + yOffset, z0, 2.92F, 0.10F + yOffset, z1, 0.68F, 0.50F, 0.24F, 0.0F, MAT_METAL);
        addBoxLit(b, -2.74F, 0.50F + yOffset, z0, -2.66F, 0.58F + yOffset, z1, 0.56F, 0.42F, 0.20F, 0.0F, MAT_METAL);
        addBoxLit(b, 2.66F, 0.50F + yOffset, z0, 2.74F, 0.58F + yOffset, z1, 0.56F, 0.42F, 0.20F, 0.0F, MAT_METAL);

        addBoxLit(b, -0.92F, 0.14F + yOffset, z0, -0.78F, 0.26F + yOffset, z1, 0.72F, 0.64F, 0.52F, 0.0F, MAT_METAL);
        addBoxLit(b, 0.78F, 0.14F + yOffset, z0, 0.92F, 0.26F + yOffset, z1, 0.72F, 0.64F, 0.52F, 0.0F, MAT_METAL);
        float step = bayLen / 8.0F;
        for (int s = 0; s < 8; s++) {
            float sz = z0 + s * step + step * 0.28F;
            addBoxLit(b, -1.28F, 0.10F + yOffset, sz, 1.28F, 0.19F + yOffset, sz + 0.36F, 0.24F, 0.17F, 0.11F, 0.0F, MAT_MATTE);
        }

        addBoxLit(b, -1.65F, -8.6F + yOffset, zCenter - 0.92F, 1.65F, -4.6F + yOffset, zCenter + 0.92F, 0.17F, 0.16F, 0.20F, 0.0F, MAT_MATTE);
        addBoxLit(b, -1.45F, -4.6F + yOffset, zCenter - 0.78F, 1.45F, -1.15F + yOffset, zCenter + 0.78F, 0.20F, 0.19F, 0.23F, 0.0F, MAT_MATTE);
        addBoxLit(b, -1.58F, -1.35F + yOffset, zCenter - 0.86F, 1.58F, -1.15F + yOffset, zCenter + 0.86F, 0.64F, 0.48F, 0.22F, 0.0F, MAT_METAL);
        addBoxLit(b, -2.35F, -1.15F + yOffset, zCenter - 1.15F, 2.35F, -0.58F + yOffset, zCenter + 1.15F, 0.25F, 0.23F, 0.27F, 0.0F, MAT_MATTE);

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
            float yBot = st[2] + yOffset;
            addBoxLit(b, -2.35F, yBot, az0, -1.75F, -0.58F + yOffset, az1, 0.19F, 0.18F, 0.22F, 0.0F, MAT_MATTE);
            addBoxLit(b, 1.75F, yBot, az0, 2.35F, -0.58F + yOffset, az1, 0.19F, 0.18F, 0.22F, 0.0F, MAT_MATTE);
        }

        if (hasCatenaryPortal) {
            float pz0 = zCenter - 0.08F;
            float pz1 = zCenter + 0.08F;
            addBoxLit(b, -2.80F, yOffset, pz0, -2.64F, 5.42F + yOffset, pz1, 0.36F, 0.28F, 0.16F, 0.0F, MAT_METAL);
            addBoxLit(b, 2.64F, yOffset, pz0, 2.80F, 5.42F + yOffset, pz1, 0.36F, 0.28F, 0.16F, 0.0F, MAT_METAL);
            addBoxLit(b, -2.80F, 5.30F + yOffset, pz0, 2.80F, 5.48F + yOffset, pz1, 0.44F, 0.34F, 0.18F, 0.0F, MAT_METAL);
        }

        buildVoxelLanternPost(b, -2.58F, yOffset, zCenter, 1.0F);
        buildVoxelLanternPost(b, 2.58F, yOffset, zCenter, -1.0F);
    }

    private static void buildVoxelLanternPost(BufferBuilder b, float x, float yOffset, float z, float inwardSign) {
        addBoxLit(b, x - 0.14F, yOffset, z - 0.14F, x + 0.14F, 0.52F + yOffset, z + 0.14F, 0.28F, 0.22F, 0.14F, 0.0F, MAT_METAL);
        addBoxLit(b, x - 0.05F, 0.52F + yOffset, z - 0.05F, x + 0.05F, 3.34F + yOffset, z + 0.05F, 0.44F, 0.34F, 0.18F, 0.0F, MAT_METAL);
        float armEnd = x + inwardSign * 0.42F;
        addBoxLit(b, Math.min(x, armEnd), 3.22F + yOffset, z - 0.05F, Math.max(x, armEnd), 3.32F + yOffset, z + 0.05F, 0.55F, 0.42F, 0.21F, 0.0F, MAT_METAL);
        float lx = x + inwardSign * 0.36F;
        addBoxLit(b, lx - 0.14F, 2.88F + yOffset, z - 0.14F, lx + 0.14F, 3.16F + yOffset, z + 0.14F, 1.00F, 0.88F, 0.54F, 0.95F, MAT_METAL);
        addBoxLit(b, lx - 0.19F, 3.16F + yOffset, z - 0.19F, lx + 0.19F, 3.24F + yOffset, z + 0.19F, 0.36F, 0.28F, 0.16F, 0.0F, MAT_METAL);
    }

    private static float trainConduitWave(float zPos, float trainTransform) {
        if (trainTransform <= 0.01F) {
            return 0.0F;
        }
        float normZ = Mth.clamp((zPos + 15.8F) / 48.0F, 0.0F, 1.0F);
        return Mth.clamp((trainTransform * 1.40F - normZ) * 3.0F, 0.0F, 1.0F);
    }

    private static void buildVoxelLocomotive(BufferBuilder b, float zStart, float time, float trainTransform) {
        float bob = Mth.sin(time * 2.4F) * 0.020F;
        float z0 = zStart;
        float z1 = zStart + 12.6F;
        float wheelAngle = time * (8.5F + trainTransform * 7.5F);

        // 1. Dark-iron underframe & 4 wheel pairs + side rods
        addBoxLit(b, -1.26F, 0.32F + bob, z0 + 0.6F, 1.26F, 0.84F + bob, z1 - 0.1F, 0.10F, 0.10F, 0.13F, 0.0F, MAT_MATTE);
        for (int w = 0; w < 4; w++) {
            float wz = z0 + 2.2F + w * 2.45F;
            buildWheelPair(b, wz, 0.48F + bob, 0.36F, wheelAngle);
        }
        float rodOffY = Mth.sin(wheelAngle) * 0.10F;
        float rodOffZ = Mth.cos(wheelAngle) * 0.10F;
        addBoxLit(b, -1.40F, 0.44F + bob + rodOffY, z0 + 2.1F + rodOffZ, -1.32F, 0.52F + bob + rodOffY, z0 + 9.7F + rodOffZ, 0.72F, 0.54F, 0.24F, 0.0F, MAT_METAL);
        addBoxLit(b, 1.32F, 0.44F + bob + rodOffY, z0 + 2.1F + rodOffZ, 1.40F, 0.52F + bob + rodOffY, z0 + 9.7F + rodOffZ, 0.72F, 0.54F, 0.24F, 0.0F, MAT_METAL);

        // 2. Clean 3-tier stepped voxel cowcatcher + brass bumper + twin front buffers
        addBoxLit(b, -1.26F, 0.26F + bob, z0 - 0.45F, 1.26F, 0.46F + bob, z0 + 0.70F, 0.24F, 0.20F, 0.18F, 0.0F, MAT_MATTE);
        addBoxLit(b, -1.14F, 0.46F + bob, z0 - 0.25F, 1.14F, 0.66F + bob, z0 + 0.70F, 0.64F, 0.48F, 0.22F, 0.0F, MAT_METAL);
        addBoxLit(b, -1.22F, 0.66F + bob, z0 - 0.12F, 1.22F, 0.86F + bob, z0 + 0.70F, 0.74F, 0.56F, 0.25F, 0.0F, MAT_METAL);
        addBoxLit(b, -0.98F, 0.68F + bob, z0 - 0.22F, -0.78F, 0.82F + bob, z0 - 0.10F, 0.42F, 0.34F, 0.20F, 0.0F, MAT_METAL);
        addBoxLit(b, 0.78F, 0.68F + bob, z0 - 0.22F, 0.98F, 0.82F + bob, z0 - 0.10F, 0.42F, 0.34F, 0.20F, 0.0F, MAT_METAL);

        // 3. Streamlined stepped Art-Deco boiler / engine hood (z0+0.15 .. z0+6.40)
        addBoxLit(b, -1.18F, 0.84F + bob, z0 + 0.15F, 1.18F, 2.08F + bob, z0 + 0.95F, 0.15F, 0.16F, 0.25F, 0.0F, MAT_MATTE);
        addBoxLit(b, -1.36F, 0.84F + bob, z0 + 0.75F, 1.36F, 2.52F + bob, z0 + 6.40F, 0.14F, 0.15F, 0.24F, 0.0F, MAT_MATTE);
        addBoxLit(b, -1.04F, 2.52F + bob, z0 + 1.15F, 1.04F, 2.84F + bob, z0 + 6.40F, 0.18F, 0.19F, 0.27F, 0.0F, MAT_MATTE);
        addBoxLit(b, -0.20F, 2.84F + bob, z0 + 1.35F, 0.20F, 2.94F + bob, z0 + 6.20F, 0.76F, 0.58F, 0.26F, 0.0F, MAT_METAL);

        // 4. Flush front headlamp, brass V-crest, and twin amber marker lights
        addBoxLit(b, -0.34F, 1.44F + bob, z0 + 0.07F, 0.34F, 1.92F + bob, z0 + 0.18F, 0.76F, 0.58F, 0.24F, 0.0F, MAT_METAL);
        addBoxLit(b, -0.22F, 1.54F + bob, z0 + 0.04F, 0.22F, 1.82F + bob, z0 + 0.10F, 1.00F, 0.95F, 0.78F, 1.0F, MAT_METAL);
        addBoxLit(b, -0.18F, 0.96F + bob, z0 + 0.09F, 0.18F, 1.24F + bob, z0 + 0.17F, 0.78F, 0.60F, 0.26F, 0.0F, MAT_METAL);
        addBoxLit(b, -0.62F, 1.22F + bob, z0 + 0.10F, 0.62F, 1.32F + bob, z0 + 0.17F, 0.78F, 0.60F, 0.26F, 0.0F, MAT_METAL);
        addBoxLit(b, -0.98F, 1.00F + bob, z0 + 0.10F, -0.74F, 1.18F + bob, z0 + 0.17F, 1.00F, 0.78F, 0.34F, 0.90F, MAT_METAL);
        addBoxLit(b, 0.74F, 1.00F + bob, z0 + 0.10F, 0.98F, 1.18F + bob, z0 + 0.17F, 1.00F, 0.78F, 0.34F, 0.90F, MAT_METAL);

        // 5. Brushed-brass speed stripes + 3 recessed engine hood louvers (no passenger windows on hood!)
        addBoxLit(b, -1.39F, 1.36F + bob, z0 + 0.80F, 1.39F, 1.50F + bob, z1 + 0.02F, 0.76F, 0.58F, 0.25F, 0.0F, MAT_METAL);
        addBoxLit(b, -1.39F, 2.38F + bob, z0 + 0.85F, 1.39F, 2.48F + bob, z0 + 6.42F, 0.72F, 0.54F, 0.23F, 0.0F, MAT_METAL);
        for (int i = 0; i < 3; i++) {
            float gz = z0 + 1.85F + i * 1.35F;
            float gw = trainConduitWave(gz, trainTransform);
            addBoxLit(b, -1.38F, 1.62F + bob, gz, 1.38F, 2.18F + bob, gz + 0.92F, 0.34F, 0.26F, 0.16F, 0.0F, MAT_METAL);
            addBoxLit(b, -1.40F, 1.72F + bob, gz + 0.10F, 1.40F, 2.08F + bob, gz + 0.82F,
                    Mth.lerp(gw, 0.95F, 0.48F), Mth.lerp(gw, 0.68F, 0.90F), Mth.lerp(gw, 0.28F, 1.00F),
                    0.65F + gw * 0.35F, MAT_METAL);
        }

        // 6. Compact sculpted smokestack funnel with brass crown
        addBoxLit(b, -0.28F, 2.84F + bob, z0 + 2.65F, 0.28F, 3.38F + bob, z0 + 3.25F, 0.18F, 0.18F, 0.22F, 0.0F, MAT_METAL);
        addBoxLit(b, -0.36F, 3.34F + bob, z0 + 2.57F, 0.36F, 3.46F + bob, z0 + 3.33F, 0.76F, 0.58F, 0.25F, 0.0F, MAT_METAL);

        // 7. Elevated panoramic driver's cab (z0+6.40 .. z1) with low-profile astral roof condenser
        addBoxLit(b, -1.42F, 0.84F + bob, z0 + 6.40F, 1.42F, 2.92F + bob, z1, 0.14F, 0.15F, 0.24F, 0.0F, MAT_MATTE);
        addBoxLit(b, -1.44F, 0.92F + bob, z0 + 6.42F, 1.44F, 1.34F + bob, z1 + 0.02F, 0.34F, 0.11F, 0.15F, 0.0F, MAT_MATTE);
        // Twin flush panoramic front windshields above the boiler top
        addBoxLit(b, -1.10F, 2.18F + bob, z0 + 6.33F, -0.14F, 2.68F + bob, z0 + 6.44F, 1.00F, 0.88F, 0.56F, 0.95F, MAT_METAL);
        addBoxLit(b, 0.14F, 2.18F + bob, z0 + 6.33F, 1.10F, 2.68F + bob, z0 + 6.44F, 1.00F, 0.88F, 0.56F, 0.95F, MAT_METAL);
        // Twin warm mullioned side cab windows
        for (int i = 0; i < 2; i++) {
            float wz = z0 + 7.20F + i * 2.10F;
            addBoxLit(b, -1.44F, 1.66F + bob, wz - 0.06F, 1.44F, 2.40F + bob, wz + 1.38F, 0.68F, 0.50F, 0.22F, 0.0F, MAT_METAL);
            addBoxLit(b, -1.46F, 1.74F + bob, wz, 1.46F, 2.32F + bob, wz + 1.32F, 1.00F, 0.88F, 0.54F, 0.95F, MAT_METAL);
        }
        // Clerestory roof + sleek astral roof condenser (no floating pantograph!)
        addBoxLit(b, -1.18F, 2.92F + bob, z0 + 6.50F, 1.18F, 3.22F + bob, z1 - 0.20F, 0.20F, 0.19F, 0.26F, 0.0F, MAT_MATTE);
        float cabWave = trainConduitWave(z0 + 9.2F, trainTransform);
        addBoxLit(b, -0.48F, 3.22F + bob, z0 + 7.60F, 0.48F, 3.38F + bob, z0 + 10.80F,
                Mth.lerp(cabWave, 0.52F, 0.66F), Mth.lerp(cabWave, 0.40F, 0.92F), Mth.lerp(cabWave, 0.20F, 1.00F),
                cabWave * 0.85F, MAT_METAL);

        // 8. Interstellar Express Transformation: 3-tier swept brass & starlight aero-vanes + z-wave conduits
        if (trainTransform > 0.04F) {
            float[][] finTiers = {
                    { z0 + 3.6F, z0 + 5.8F, 0.28F },
                    { z0 + 5.9F, z0 + 8.6F, 0.54F },
                    { z0 + 8.7F, z1 - 0.6F, 0.82F }
            };
            for (float[] fin : finTiers) {
                float w = trainConduitWave(fin[0], trainTransform);
                if (w <= 0.02F) {
                    continue;
                }
                float span = fin[2] * w;
                addBoxLit(b, -1.40F - span, 1.10F + bob, fin[0], -1.36F, 1.22F + bob, fin[1],
                        0.48F, 0.90F, 1.00F, w * 0.90F, MAT_METAL);
                addBoxLit(b, 1.36F, 1.10F + bob, fin[0], 1.40F + span, 1.22F + bob, fin[1],
                        0.48F, 0.90F, 1.00F, w * 0.90F, MAT_METAL);
                addBoxLit(b, -1.40F - span * 0.65F, 1.22F + bob, fin[0] + 0.15F, -1.36F, 1.30F + bob, fin[1] - 0.15F,
                        0.82F, 0.68F, 0.34F, w * 0.45F, MAT_METAL);
                addBoxLit(b, 1.36F, 1.22F + bob, fin[0] + 0.15F, 1.40F + span * 0.65F, 1.30F + bob, fin[1] - 0.15F,
                        0.82F, 0.68F, 0.34F, w * 0.45F, MAT_METAL);
            }
            float noseWave = trainConduitWave(z0 + 1.0F, trainTransform);
            if (noseWave > 0.02F) {
                float endZ = Mth.lerp(trainConduitWave(z0 + 0.8F, trainTransform), z0 + 0.8F, z1 - 0.1F);
                addBoxLit(b, -1.43F, 0.90F + bob, z0 + 0.80F, 1.43F, 0.98F + bob, endZ,
                        0.46F * noseWave, 0.88F * noseWave, 1.00F * noseWave, noseWave * 0.92F, MAT_METAL);
            }
        }

        // Diaphragm corridor connector to first carriage
        addBoxLit(b, -0.94F, 0.88F + bob, z1, 0.94F, 2.68F + bob, z1 + 1.05F, 0.09F, 0.09F, 0.12F, 0.0F, MAT_MATTE);
    }

    private static void buildVoxelCarriage(BufferBuilder b, float zStart, int carIdx, boolean tailCar,
            float time, float trainTransform) {
        float bob = Mth.sin(time * 2.4F + carIdx * 0.75F) * 0.020F;
        float len = tailCar ? 10.4F : 11.0F;
        float z0 = zStart;
        float z1 = zStart + len;
        float wheelAngle = time * (8.5F + trainTransform * 7.5F);

        addBoxLit(b, -1.26F, 0.36F + bob, z0 + 0.35F, 1.26F, 0.84F + bob, z1 - 0.35F, 0.10F, 0.10F, 0.13F, 0.0F, MAT_MATTE);
        for (int w = 0; w < 4; w++) {
            buildWheelPair(b, z0 + 1.4F + w * 2.5F, 0.46F + bob, 0.34F, wheelAngle);
        }

        // Obsidian-navy body + deep burgundy-mahogany luxury waist band + brushed brass cornices
        addBoxLit(b, -1.38F, 0.84F + bob, z0, 1.38F, 2.76F + bob, z1, 0.14F, 0.15F, 0.23F, 0.0F, MAT_MATTE);
        addBoxLit(b, -1.40F, 0.94F + bob, z0 + 0.02F, 1.40F, 1.36F + bob, z1 - 0.02F, 0.34F, 0.11F, 0.15F, 0.0F, MAT_MATTE);
        addBoxLit(b, -1.41F, 1.38F + bob, z0 - 0.02F, 1.41F, 1.52F + bob, z1 + 0.02F, 0.76F, 0.58F, 0.24F, 0.0F, MAT_METAL);
        addBoxLit(b, -1.40F, 2.54F + bob, z0 - 0.02F, 1.40F, 2.66F + bob, z1 + 0.02F, 0.72F, 0.54F, 0.23F, 0.0F, MAT_METAL);

        float carWave = trainConduitWave(z0 + len * 0.5F, trainTransform);
        if (carWave > 0.04F) {
            addBoxLit(b, -1.43F, 0.88F + bob, z0 + 0.1F, 1.43F, 0.96F + bob, z1 - 0.1F,
                    0.46F * carWave, 0.88F * carWave, 1.00F * carWave, carWave * 0.92F, MAT_METAL);
        }

        addBoxLit(b, -1.18F, 2.76F + bob, z0 + 0.15F, 1.18F, 3.10F + bob, z1 - 0.15F, 0.20F, 0.19F, 0.25F, 0.0F, MAT_MATTE);
        addBoxLit(b, -0.62F, 3.10F + bob, z0 + 0.6F, 0.62F, 3.24F + bob, z1 - 0.6F, 0.23F, 0.21F, 0.27F, 0.0F, MAT_MATTE);
        addBoxLit(b, -0.18F, 3.24F + bob, z0 + 0.8F, 0.18F, 3.32F + bob, z1 - 0.8F,
                Mth.lerp(carWave, 0.72F, 0.95F), Mth.lerp(carWave, 0.54F, 0.88F), Mth.lerp(carWave, 0.23F, 0.96F),
                carWave * 0.85F, MAT_METAL);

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

    private static void addRotatedCubeLit(BufferBuilder b, Matrix4f m, float h,
            float r, float g, float bl, float matType,
            Vector3f p0, Vector3f p1, Vector3f p2, Vector3f p3) {
        addRotatedBoxLit(b, m, h, h, h, r, g, bl, 0.0F, matType, p0, p1, p2, p3);
    }

    private static void addRotatedBoxLit(BufferBuilder b, Matrix4f m, float hx, float hy, float hz,
            float r, float g, float bl, float emissive, float matType,
            Vector3f p0, Vector3f p1, Vector3f p2, Vector3f p3) {
        // +Y
        m.transformPosition(-hx, hy, hz, p0); m.transformPosition(hx, hy, hz, p1);
        m.transformPosition(hx, hy, -hz, p2); m.transformPosition(-hx, hy, -hz, p3);
        addQuadLit(b, p0.x, p0.y, p0.z, p1.x, p1.y, p1.z, p2.x, p2.y, p2.z, p3.x, p3.y, p3.z, r, g, bl, emissive, matType);
        // -Y
        m.transformPosition(-hx, -hy, -hz, p0); m.transformPosition(hx, -hy, -hz, p1);
        m.transformPosition(hx, -hy, hz, p2); m.transformPosition(-hx, -hy, hz, p3);
        addQuadLit(b, p0.x, p0.y, p0.z, p1.x, p1.y, p1.z, p2.x, p2.y, p2.z, p3.x, p3.y, p3.z, r, g, bl, emissive, matType);
        // -Z
        m.transformPosition(hx, -hy, -hz, p0); m.transformPosition(-hx, -hy, -hz, p1);
        m.transformPosition(-hx, hy, -hz, p2); m.transformPosition(hx, hy, -hz, p3);
        addQuadLit(b, p0.x, p0.y, p0.z, p1.x, p1.y, p1.z, p2.x, p2.y, p2.z, p3.x, p3.y, p3.z, r, g, bl, emissive, matType);
        // +Z
        m.transformPosition(-hx, -hy, hz, p0); m.transformPosition(hx, -hy, hz, p1);
        m.transformPosition(hx, hy, hz, p2); m.transformPosition(-hx, hy, hz, p3);
        addQuadLit(b, p0.x, p0.y, p0.z, p1.x, p1.y, p1.z, p2.x, p2.y, p2.z, p3.x, p3.y, p3.z, r, g, bl, emissive, matType);
        // -X
        m.transformPosition(-hx, -hy, -hz, p0); m.transformPosition(-hx, -hy, hz, p1);
        m.transformPosition(-hx, hy, hz, p2); m.transformPosition(-hx, hy, -hz, p3);
        addQuadLit(b, p0.x, p0.y, p0.z, p1.x, p1.y, p1.z, p2.x, p2.y, p2.z, p3.x, p3.y, p3.z, r, g, bl, emissive, matType);
        // +X
        m.transformPosition(hx, -hy, hz, p0); m.transformPosition(hx, -hy, -hz, p1);
        m.transformPosition(hx, hy, -hz, p2); m.transformPosition(hx, hy, hz, p3);
        addQuadLit(b, p0.x, p0.y, p0.z, p1.x, p1.y, p1.z, p2.x, p2.y, p2.z, p3.x, p3.y, p3.z, r, g, bl, emissive, matType);
    }

    // ═════════════════════════════════════════════════════════════════════
    // Voxel Smoke, Wormhole Helical Streams, Rift Arcs, Sparks & Fireworks
    // ═════════════════════════════════════════════════════════════════════

    private static void buildVoxelSmokePlume(BufferBuilder b, float time, float locoBob, float cosmic) {
        float chimneyY = 3.48F + locoBob;
        float chimneyZ = -12.85F;
        for (int i = 0; i < 18; i++) {
            float age = frac(time * 0.36F + i / 18.0F);
            float sx = Mth.sin(time * 1.2F + i * 1.1F) * 0.30F * age;
            float sy = chimneyY + age * (4.0F - cosmic * 2.1F);
            float sz = chimneyZ + age * (22.0F + cosmic * 14.0F);
            float half = 0.22F * (1.0F - age * 0.55F) + 0.08F * (float) Math.sin(age * Math.PI);
            float alpha = (float) Math.sin(age * Math.PI) * Mth.lerp(cosmic, 0.26F, 0.20F);
            float r = Mth.lerp(cosmic, 0.82F, 0.68F);
            float g = Mth.lerp(cosmic, 0.80F, 0.88F);
            float bl = Mth.lerp(cosmic, 0.78F, 1.00F);
            addTranslucentCube(b, sx - half, sy - half, sz - half, sx + half, sy + half, sz + half, r, g, bl, alpha);
        }
    }

    private static void buildRestrainedEffects(BufferBuilder b, float time, Vector3f right, Vector3f up,
            float eyeZ, float locoBob, boolean waitingForContinue, float celebrationTime,
            float riftCrack, float shatter, float cosmic, float trainTransform, float wormhole) {
        // 1. Headlamp beam stretching toward the rift (shifts from warm tungsten to luminous starlight)
        float hz0 = -15.75F;
        float hy = 1.66F + locoBob;
        float hz1 = hz0 - (15.0F + cosmic * 14.0F);
        float beamR = 1.00F;
        float beamG = Mth.lerp(cosmic, 0.88F, 0.95F);
        float beamB = Mth.lerp(cosmic, 0.56F, 0.84F);
        addAdditiveQuad(b, -0.24F, hy, hz0, 0.12F + cosmic * 0.08F, 0.24F, hy, hz0, 0.12F + cosmic * 0.08F,
                2.8F, hy - 0.36F, hz1, 0.0F, -2.8F, hy - 0.36F, hz1, 0.0F, beamR, beamG, beamB);

        // 1b. Interstellar Express aero-vane & tail slipstream ribbons
        if (trainTransform > 0.06F) {
            float slip = trainTransform * 0.38F;
            float wx = 1.40F + 0.78F * trainTransform;
            float wy = 1.18F + locoBob;
            addAdditiveQuad(b,
                    -wx - 0.05F, wy - 0.04F, -7.2F, slip,
                    -wx + 0.05F, wy + 0.04F, -7.2F, slip,
                    -wx + 0.05F, wy + 0.04F, 33.5F, 0.0F,
                    -wx - 0.05F, wy - 0.04F, 33.5F, 0.0F,
                    0.52F, 0.88F, 1.00F);
            addAdditiveQuad(b,
                    wx - 0.05F, wy - 0.04F, -7.2F, slip,
                    wx + 0.05F, wy + 0.04F, -7.2F, slip,
                    wx + 0.05F, wy + 0.04F, 33.5F, 0.0F,
                    wx - 0.05F, wy - 0.04F, 33.5F, 0.0F,
                    0.52F, 0.88F, 1.00F);
            addAdditiveQuad(b,
                    -0.36F, 1.10F + locoBob, 32.0F, slip * 0.75F,
                    0.36F, 1.10F + locoBob, 32.0F, slip * 0.75F,
                    0.62F, 1.24F + locoBob, 45.5F, 0.0F,
                    -0.62F, 1.24F + locoBob, 45.5F, 0.0F,
                    1.00F, 0.84F, 0.46F);
        }

        // 2. Sea mist ribbons fade smoothly as sea dissolves
        if (shatter < 0.85F) {
            float mistFade = 1.0F - smoothstep(0.15F, 0.85F, shatter);
            for (int i = 0; i < MIST_COUNT; i++) {
                float s1 = MIST_S1[i];
                float s2 = MIST_S2[i];
                float cx = (s1 - 0.5F) * 85.0F;
                if (Math.abs(cx) < 6.0F) cx += cx >= 0 ? 7.0F : -7.0F;
                float cy = -7.1F + s2 * 1.4F;
                float cz = -85.0F + ((s2 * 115.0F + time * 1.8F) % 115.0F);
                float halfW = 7.0F + s1 * 5.0F;
                addAdditiveQuad(b,
                        cx - halfW, cy, cz - 3.0F, 0.025F * mistFade,
                        cx + halfW, cy, cz - 3.0F, 0.025F * mistFade,
                        cx + halfW, cy, cz + 3.0F, 0.025F * mistFade,
                        cx - halfW, cy, cz + 3.0F, 0.025F * mistFade,
                        0.46F, 0.56F, 0.80F);
            }
        }

        // 3. Viaduct lantern halos (fade with shatter)
        if (shatter < 0.55F) {
            final float bayLen = 10.0F;
            float scrollZ = (time * 5.2F) % bayLen;
            float lFade = 1.0F - shatter / 0.55F;
            for (int i = BAY_MIN; i <= BAY_MAX; i++) {
                float lz = i * bayLen + scrollZ;
                float distFade = Mth.clamp(1.0F - (Math.abs(lz - eyeZ) / 90.0F), 0.15F, 1.0F) * lFade;
                addSquarePixel(b, -2.22F, 3.02F, lz, 0.42F, right, up, 1.00F, 0.86F, 0.48F, 0.22F * distFade);
                addSquarePixel(b, 2.22F, 3.02F, lz, 0.42F, right, up, 1.00F, 0.86F, 0.48F, 0.22F * distFade);
            }
        }

        // 3b. Golden-cyan fracture sparks bursting around shattering viaduct & hill blocks
        if (shatter > 0.04F && shatter < 0.85F) {
            float sEnv = Mth.sin(((shatter - 0.04F) / 0.81F) * (float) Math.PI);
            for (int i = 0; i < SPARK_COUNT; i++) {
                float s1 = SPARK_S1[i];
                float s2 = SPARK_S2[i];
                float s3 = SPARK_S3[i];
                float age = frac(time * 0.95F + s1);
                float ox = ((i % 3) != 0) ? (s2 - 0.5F) * 6.5F : ((i % 2 == 0 ? 1.0F : -1.0F) * (16.0F + s2 * 24.0F));
                float oy = -3.0F + s3 * 6.5F + age * 4.5F;
                float oz = -60.0F + s1 * 84.0F;
                float a = (float) Math.sin(age * Math.PI) * sEnv * 0.78F;
                boolean cyan = (i % 3) == 0;
                addSquarePixel(b, ox, oy, oz, 0.08F + s3 * 0.06F, right, up,
                        cyan ? 0.52F : 1.00F, cyan ? 0.92F : 0.86F, cyan ? 1.00F : 0.48F, a);
            }
        }

        // 4. Deep-Purple Void Rift wisps gently drawn inward + lilac interstellar warp motes
        if (wormhole > 0.02F) {
            float whAlpha = easeOutCubic(wormhole);
            // 42 delicate deep-purple, pale-lilac & occasional gold void wisps drifting into the rift mouth
            for (int i = 0; i < 42; i++) {
                float phase = frac(time * 0.34F + i / 42.0F);
                float driftR = Mth.lerp(phase, 9.5F, 0.8F) * whAlpha;
                float ang = i * 1.37F + phase * 3.8F + time * 0.65F;
                float sx = WORMHOLE_X + Mth.cos(ang) * (driftR * 0.68F);
                float sy = WORMHOLE_Y + Mth.sin(ang) * (driftR * 1.12F);
                float sz = WORMHOLE_Z + Mth.lerp(phase, 14.0F, 0.5F);
                float alpha = (float) Math.sin(phase * Math.PI) * 0.55F * whAlpha;
                int cType = i % 5;
                float cr, cg, cb;
                if (cType == 0) {
                    cr = 1.00F; cg = 0.86F; cb = 0.54F;
                } else if ((cType & 1) == 1) {
                    cr = 0.54F; cg = 0.22F; cb = 0.96F;
                } else {
                    cr = 0.84F; cg = 0.62F; cb = 1.00F;
                }
                addSquarePixel(b, sx, sy, sz, cType == 0 ? 0.11F : 0.095F, right, up, cr, cg, cb, alpha);
            }

            // Starlight warp wake & passing interstellar motes rushing toward the void rift
            for (int i = 0; i < WARP_STREAK_COUNT; i++) {
                float s1 = STREAK_S1[i];
                float s2 = STREAK_S2[i];
                float age = frac(time * 0.78F + s1);
                float mx = (s1 - 0.5F) * 24.0F * (1.0F - age * 0.55F);
                float my = -2.0F + s2 * 10.5F;
                float mz = Mth.lerp(age, 36.0F, WORMHOLE_Z + 1.0F);
                float a = (float) Math.sin(age * Math.PI) * 0.50F * cosmic;
                addAdditiveQuad(b,
                        mx - 0.04F, my - 0.04F, mz + 1.8F, 0.0F,
                        mx + 0.04F, my + 0.04F, mz + 1.8F, 0.0F,
                        mx + 0.04F, my + 0.04F, mz, a,
                        mx - 0.04F, my - 0.04F, mz, a,
                        0.76F, 0.68F, 1.00F);
            }
        }

        // 5. Calm square pixel fireflies & starlight motes
        for (int i = 0; i < FIREFLY_COUNT; i++) {
            float s1 = FLY_S1[i];
            float s2 = FLY_S2[i];
            float s3 = FLY_S3[i];

            float speed = 0.55F + s1 * 0.95F;
            float px = (s1 - 0.5F) * 28.0F + Mth.sin(time * 0.45F + i) * 0.65F;
            float py = -3.8F + ((s2 * 14.0F + time * 0.28F * speed) % 14.0F);
            float pz = -46.0F + ((s3 * 62.0F + time * 1.4F * speed) % 62.0F);

            float twinkle = 0.40F + 0.60F * Mth.sin(time * (1.6F + s2 * 1.8F) + i * 1.9F);
            float size = 0.055F + s3 * 0.065F;
            addSquarePixel(b, px, py, pz, size, right, up, 1.00F, 0.85F, 0.48F, 0.48F * twinkle);
        }

        // 6. 1st Anniversary Celebration 3D Starbursts (blooming right as the rift opens at 2.90s..4.20s)
        if (!waitingForContinue && celebrationTime >= 0.0F) {
            emitPixelFirework(b, celebrationTime, 2.90F, 11.5F, -35.0F, 10.6F, 1, right, up, 1.00F, 0.89F, 0.56F);
            emitPixelFirework(b, celebrationTime, 3.55F, 15.5F, -41.0F, 11.8F, 2, right, up, 0.61F, 0.90F, 1.00F);
            emitPixelFirework(b, celebrationTime, 4.20F, 9.2F, -38.0F, 10.2F, 3, right, up, 1.00F, 0.95F, 0.78F);

            if (celebrationTime > 6.5F) {
                float cycle = (celebrationTime - 6.5F) % 9.5F;
                int cycleIdx = (int) ((celebrationTime - 6.5F) / 9.5F);
                float fx = 9.5F + ((cycleIdx * 5) % 7);
                float fz = -34.0F - ((cycleIdx * 4) % 9);
                emitPixelFirework(b, cycle, 0.5F, fx, fz, 10.8F, 10 + cycleIdx, right, up,
                        cycleIdx % 2 == 0 ? 1.00F : 0.65F, 0.90F, cycleIdx % 2 == 0 ? 0.58F : 1.00F);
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
        addQuadLitAlpha(b, x0, y0, z0, x1, y1, z1, x2, y2, z2, x3, y3, z3, r, g, bl, emissive, matType, 1.0F);
    }

    private static void addQuadLitAlpha(BufferBuilder b,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float r, float g, float bl, float emissive, float matType, float alpha) {
        float cr = Mth.clamp(r, 0.0F, 1.0F);
        float cg = Mth.clamp(g, 0.0F, 1.0F);
        float cb = Mth.clamp(bl, 0.0F, 1.0F);
        float ca = Mth.clamp(alpha, 0.0F, 1.0F);
        b.addVertex(x0, y0, z0).setUv(emissive, matType).setColor(cr, cg, cb, ca);
        b.addVertex(x1, y1, z1).setUv(emissive, matType).setColor(cr, cg, cb, ca);
        b.addVertex(x2, y2, z2).setUv(emissive, matType).setColor(cr, cg, cb, ca);
        b.addVertex(x3, y3, z3).setUv(emissive, matType).setColor(cr, cg, cb, ca);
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

    private static float smoothstep(float edge0, float edge1, float x) {
        float t = Mth.clamp((x - edge0) / Math.max(0.0001F, edge1 - edge0), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    private static float frac(float v) {
        return v - (float) Math.floor(v);
    }

    private static float easeInOutCubic(float t) {
        t = Mth.clamp(t, 0.0F, 1.0F);
        return t < 0.5F ? 4.0F * t * t * t : 1.0F - (float) Math.pow(-2.0F * t + 2.0F, 3.0F) / 2.0F;
    }

    private static float easeOutCubic(float t) {
        float f = 1.0F - Mth.clamp(t, 0.0F, 1.0F);
        return 1.0F - f * f * f;
    }
}
