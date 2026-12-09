package io.wifi.starrailexpress.skybox;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.station.client.StationAtmosphereClient;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.*;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;

/**
 * Iris 光影包合成后的全屏深空/天空盒兼容渲染管线。
 *
 * <p>同时兼容地图天空盒（{@link SkyboxType} 的全部模式与未来扩展类型）与空间站深空星海
 * （{@link StationAtmosphereClient}）。通过采样 Iris 的不透明深度 {@code depthtex1}（若可用）
 * 与主深度 {@code DepthSampler}，在保留所有前景实体、方块与手持物品的同时，让纯天空与
 * 透明玻璃穹顶后的星空/星云清晰透出。
 */
public final class ShaderPackSkybox {

    @Nullable
    private static ShaderInstance shader;
    private static int framebuffer;

    // 反射缓存：读取 IrisRenderingPipeline.renderTargets.getDepthTextureNoTranslucents()
    private static boolean reflectionChecked;
    @Nullable
    private static Field renderTargetsField;
    @Nullable
    private static Method getOpaqueDepthMethod;
    /** Iris 1.8+ 的 getDepthTextureNoTranslucents() 返回 DepthTexture 对象，而非纹理 id。 */
    @Nullable
    private static Method depthTextureIdMethod;

    private ShaderPackSkybox() {
    }

    public static void register() {
        CoreShaderRegistrationCallback.EVENT.register(context -> context.register(
                SRE.id("iris_skybox"),
                DefaultVertexFormat.POSITION,
                loaded -> shader = loaded));
    }

    public static void destroy() {
        if (framebuffer != 0) {
            GlStateManager._glDeleteFramebuffers(framebuffer);
            framebuffer = 0;
        }
    }

    public static void render(@Nullable Object irisPipeline, Matrix4fc projection, Matrix4fc modelView) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (shader == null || level == null) {
            return;
        }

        SkyboxType mapSkybox = SkyboxRenderer.currentActiveTypeIgnoringIris();
        boolean stationActive = StationAtmosphereClient.isWithinStationRange();
        if (mapSkybox == null && !stationActive) {
            return;
        }

        RenderTarget target = mc.getMainRenderTarget();
        int frontDepthTex = target.getDepthTextureId();
        if (frontDepthTex < 0) {
            return;
        }
        int opaqueDepthTex = resolveOpaqueDepthTexture(irisPipeline);
        boolean hasOpaqueDepth = opaqueDepthTex > 0;

        float partialTick = mc.getTimer().getGameTimeDeltaPartialTick(false);
        float time = (level.getGameTime() + partialTick) * 0.05F;

        try (State ignored = new State()) {
            if (framebuffer == 0) {
                framebuffer = GlStateManager.glGenFramebuffers();
            }
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, framebuffer);
            GlStateManager._glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
                    GL11.GL_TEXTURE_2D, target.getColorTextureId(), 0);
            RenderSystem.viewport(0, 0, target.viewWidth, target.viewHeight);
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.disableScissor();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            GL20.glBlendEquationSeparate(GL14.GL_FUNC_ADD, GL14.GL_FUNC_ADD);
            RenderSystem.colorMask(true, true, true, false);

            RenderSystem.activeTexture(GL13.GL_TEXTURE0);
            GL33.glBindSampler(0, 0);
            shader.setSampler("DepthSampler", frontDepthTex);

            RenderSystem.activeTexture(GL13.GL_TEXTURE1);
            GL33.glBindSampler(1, 0);
            shader.setSampler("OpaqueDepthSampler", hasOpaqueDepth ? opaqueDepthTex : frontDepthTex);

            shader.safeGetUniform("InverseProjection").set(new Matrix4f(projection).invert());
            shader.safeGetUniform("InverseModelView").set(new Matrix4f(modelView).invert());
            shader.safeGetUniform("HasOpaqueDepth").set(hasOpaqueDepth ? 1 : 0);

            if (mapSkybox != null && mapSkybox.getStyle() != null) {
                SkyboxRenderer.applyStyleUniforms(shader, mapSkybox.getStyle(), time, 1.0F);
            } else {
                SkyboxType.Style stationStyle = SkyboxType.STATION_STARFIELD.getStyle();
                if (stationStyle != null) {
                    SkyboxRenderer.applyStyleUniforms(shader, stationStyle, time,
                            StationAtmosphereClient.getIntensity());
                }
            }

            // 与无光影球面路径一致，避免沿用光影合成 pass 残留的 ColorModulator 让天空整体偏暗。
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.setShader(() -> shader);
            BufferBuilder quad = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
            quad.addVertex(-1, -1, 0);
            quad.addVertex(1, -1, 0);
            quad.addVertex(1, 1, 0);
            quad.addVertex(-1, 1, 0);
            BufferUploader.drawWithShader(quad.buildOrThrow());
        }
    }

    private static int resolveOpaqueDepthTexture(@Nullable Object irisPipeline) {
        if (irisPipeline == null) {
            return -1;
        }
        if (!reflectionChecked) {
            reflectionChecked = true;
            try {
                Class<?> cls = irisPipeline.getClass();
                while (cls != null) {
                    try {
                        renderTargetsField = cls.getDeclaredField("renderTargets");
                        renderTargetsField.setAccessible(true);
                        break;
                    } catch (NoSuchFieldException ignored) {
                        cls = cls.getSuperclass();
                    }
                }
                if (renderTargetsField != null) {
                    getOpaqueDepthMethod = renderTargetsField.getType()
                            .getMethod("getDepthTextureNoTranslucents");
                    getOpaqueDepthMethod.setAccessible(true);
                }
            } catch (Throwable ignored) {
                renderTargetsField = null;
                getOpaqueDepthMethod = null;
            }
        }
        if (renderTargetsField == null || getOpaqueDepthMethod == null) {
            return -1;
        }
        try {
            Object targets = renderTargetsField.get(irisPipeline);
            if (targets == null) {
                return -1;
            }
            Object result = getOpaqueDepthMethod.invoke(targets);
            // 旧版 Iris 直接返回纹理 id，新版返回 DepthTexture 对象。
            if (result instanceof Integer id) {
                return id;
            }
            if (result != null) {
                if (depthTextureIdMethod == null) {
                    depthTextureIdMethod = result.getClass().getMethod("getTextureId");
                    depthTextureIdMethod.setAccessible(true);
                }
                Object id = depthTextureIdMethod.invoke(result);
                if (id instanceof Integer textureId) {
                    return textureId;
                }
            }
        } catch (Throwable ignored) {
        }
        return -1;
    }

    /** 保存并恢复 GL 渲染状态、绑定的 FBO 及贴图单元 0/1，防止污染后续光影或 HUD。 */
    private static final class State implements AutoCloseable {
        private final int drawFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        private final int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        private final int activeTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        private final int srcRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
        private final int dstRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        private final int srcAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
        private final int dstAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        private final int equationRgb = GL11.glGetInteger(GL20.GL_BLEND_EQUATION_RGB);
        private final int equationAlpha = GL11.glGetInteger(GL20.GL_BLEND_EQUATION_ALPHA);
        private final boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        private final boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        private final boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        private final boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        private final boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        private final int[] viewport = new int[4];
        private final int[] scissorBox = new int[4];
        private final ByteBuffer colorMask = BufferUtils.createByteBuffer(4);
        private final ShaderInstance previousShader = RenderSystem.getShader();
        private final int tex0, samp0, tex1, samp1;

        private State() {
            GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
            GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, scissorBox);
            GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, colorMask);
            RenderSystem.activeTexture(GL13.GL_TEXTURE0);
            tex0 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            samp0 = GL11.glGetInteger(GL33.GL_SAMPLER_BINDING);
            RenderSystem.activeTexture(GL13.GL_TEXTURE1);
            tex1 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            samp1 = GL11.glGetInteger(GL33.GL_SAMPLER_BINDING);
        }

        @Override
        public void close() {
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawFbo);
            RenderSystem.viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
            if (depth) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
            RenderSystem.depthMask(depthMask);
            if (blend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
            RenderSystem.blendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
            GL20.glBlendEquationSeparate(equationRgb, equationAlpha);
            if (cull) RenderSystem.enableCull(); else RenderSystem.disableCull();
            if (scissor) RenderSystem.enableScissor(scissorBox[0], scissorBox[1], scissorBox[2], scissorBox[3]);
            else RenderSystem.disableScissor();
            RenderSystem.colorMask(colorMask.get(0) != 0, colorMask.get(1) != 0,
                    colorMask.get(2) != 0, colorMask.get(3) != 0);
            RenderSystem.activeTexture(GL13.GL_TEXTURE0);
            RenderSystem.bindTexture(tex0);
            GL33.glBindSampler(0, samp0);
            RenderSystem.activeTexture(GL13.GL_TEXTURE1);
            RenderSystem.bindTexture(tex1);
            GL33.glBindSampler(1, samp1);
            RenderSystem.activeTexture(activeTexture);
            RenderSystem.setShader(() -> previousShader);
            GlStateManager._glUseProgram(program);
        }
    }
}
