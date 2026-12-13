package io.wifi.starrailexpress.jiangnan.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import io.wifi.starrailexpress.client.PostProcessor;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.compat.IrisHelper;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.EffectInstance;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.material.FogType;
import org.agmas.noellesroles.init.ModEffects;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.*;

import java.nio.ByteBuffer;

/** 江南淡彩青绿水墨特殊世界 Shader 控制器（支持原版双阶段后处理与 Iris 光影后合成）。 */
public final class JiangnanWorldShaderController {
    public static final JiangnanWorldShaderController INSTANCE = new JiangnanWorldShaderController();

    private final Matrix4f projMatrix = new Matrix4f();
    private final Matrix4f projInverse = new Matrix4f();
    private PostProcessor vanillaPost;
    private float fade = 0.0f;
    private float blackoutSmooth = 0.0f;
    private float totalTime = 0.0f;
    private float handPass = 0.0f;

    @Nullable
    private static ShaderInstance irisInkShader;
    private int irisReadFbo = 0;
    private int irisDrawFbo = 0;
    private int irisColorCopyTex = 0;
    private int irisTexW = 0;
    private int irisTexH = 0;

    private JiangnanWorldShaderController() {
    }

    public static void registerCoreShaders() {
        CoreShaderRegistrationCallback.EVENT.register(ctx -> ctx.register(
                SRE.id("iris_jiangnan_ink"),
                DefaultVertexFormat.POSITION,
                loaded -> irisInkShader = loaded));
    }

    private void ensureVanillaPost() {
        if (vanillaPost != null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        vanillaPost = new PostProcessor();
        vanillaPost.addLazySinglePassEntry(
                "jiangnan_ink_shanshui",
                () -> !IrisHelper.isIrisShaderPackInUse() && (isWorldShaderWanted(mc) || fade > 0.01f),
                pass -> pass.addAuxAsset("DepthSampler", () -> {
                    int id = mc.getMainRenderTarget().getDepthTextureId();
                    GlStateManager._bindTexture(id);
                    GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
                    GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
                    GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_COMPARE_MODE, GL11.GL_NONE);
                    return id;
                }, mc.getMainRenderTarget().width, mc.getMainRenderTarget().height),
                pass -> {
                    if (IrisHelper.isIrisShaderPackInUse() || mc.player == null || mc.level == null) {
                        return false;
                    }
                    if (handPass < 0.5f) {
                        stepFadeAndUniformState(mc);
                    }
                    if (fade <= 0.01f) {
                        return false;
                    }
                    EffectInstance effect = pass.getEffect();
                    if (effect == null) {
                        return false;
                    }
                    float strength = resolveTargetStrength(mc) * fade;
                    setUniform(effect, "Strength", strength);
                    setUniform(effect, "Time", totalTime);
                    setUniform(effect, "HandPass", handPass);
                    setUniform(effect, "BlackoutFactor", blackoutSmooth);
                    setUniform(effect, "ProjectionInv", projInverse);
                    return true;
                });
    }

    public boolean renderWorldPass(float partialTick) {
        if (IrisHelper.isIrisShaderPackInUse()) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return false;
        }
        ensureVanillaPost();
        handPass = 0.0f;
        totalTime += 0.016f;
        projMatrix.set(mc.gameRenderer.getProjectionMatrix(mc.options.fov().get()));
        projMatrix.invert(projInverse);
        return vanillaPost.renderAndReportAlways(partialTick);
    }

    public boolean renderHandPass(float partialTick) {
        if (IrisHelper.isIrisShaderPackInUse()) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || fade <= 0.01f) {
            return false;
        }
        ensureVanillaPost();
        handPass = 1.0f;
        projMatrix.set(mc.gameRenderer.getProjectionMatrix(mc.options.fov().get()));
        projMatrix.invert(projInverse);
        return vanillaPost.renderAndReportAlways(partialTick);
    }

    public void renderIrisComposite(Matrix4fc gbufferProjection, int depthTexId) {
        Minecraft mc = Minecraft.getInstance();
        if (irisInkShader == null || mc.level == null || mc.player == null || depthTexId <= 0) {
            return;
        }
        totalTime += 0.016f;
        stepFadeAndUniformState(mc);
        if (fade <= 0.01f) {
            return;
        }

        RenderTarget main = mc.getMainRenderTarget();
        if (main == null || main.width <= 0 || main.height <= 0) {
            return;
        }
        ensureIrisCopyTargets(main.width, main.height);
        float strength = resolveTargetStrength(mc) * fade;

        try (GlStateBackup ignored = new GlStateBackup()) {
            // 先把主颜色缓冲区拷贝到独立纹理，避免采样与写入同纹理产生 feedback loop
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, irisReadFbo);
            GL30.glBlitFramebuffer(0, 0, main.width, main.height, 0, 0, main.width, main.height,
                    GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);

            if (irisDrawFbo == 0) {
                irisDrawFbo = GlStateManager.glGenFramebuffers();
            }
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, irisDrawFbo);
            GlStateManager._glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
                    GL11.GL_TEXTURE_2D, main.getColorTextureId(), 0);
            RenderSystem.viewport(0, 0, main.viewWidth, main.viewHeight);
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.disableScissor();
            RenderSystem.disableBlend();
            RenderSystem.colorMask(true, true, true, false);

            RenderSystem.activeTexture(GL13.GL_TEXTURE0);
            GL33.glBindSampler(0, 0);
            irisInkShader.setSampler("DiffuseSampler", irisColorCopyTex);

            RenderSystem.activeTexture(GL13.GL_TEXTURE1);
            GL33.glBindSampler(1, 0);
            irisInkShader.setSampler("DepthSampler", depthTexId);

            irisInkShader.safeGetUniform("InverseProjection").set(new Matrix4f(gbufferProjection).invert());
            irisInkShader.safeGetUniform("OutSize").set((float) main.width, (float) main.height);
            irisInkShader.safeGetUniform("Strength").set(strength);
            irisInkShader.safeGetUniform("Time").set(totalTime);
            irisInkShader.safeGetUniform("BlackoutFactor").set(blackoutSmooth);

            RenderSystem.setShader(() -> irisInkShader);
            BufferBuilder quad = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
            quad.addVertex(-1, -1, 0);
            quad.addVertex(1, -1, 0);
            quad.addVertex(1, 1, 0);
            quad.addVertex(-1, 1, 0);
            BufferUploader.drawWithShader(quad.buildOrThrow());
        }
    }

    public void resize(int w, int h) {
        if (vanillaPost != null) {
            vanillaPost.resize(w, h);
        }
    }

    public void clearPostProcessor() {
        if (vanillaPost != null) {
            vanillaPost.close();
        }
        releaseIrisTargets();
    }

    public void releaseIrisTargets() {
        if (irisReadFbo != 0) {
            GlStateManager._glDeleteFramebuffers(irisReadFbo);
            irisReadFbo = 0;
        }
        if (irisDrawFbo != 0) {
            GlStateManager._glDeleteFramebuffers(irisDrawFbo);
            irisDrawFbo = 0;
        }
        if (irisColorCopyTex != 0) {
            GlStateManager._deleteTexture(irisColorCopyTex);
            irisColorCopyTex = 0;
        }
        irisTexW = 0;
        irisTexH = 0;
    }

    private void ensureIrisCopyTargets(int width, int height) {
        if (irisReadFbo == 0) {
            irisReadFbo = GlStateManager.glGenFramebuffers();
        }
        if (irisColorCopyTex == 0 || irisTexW != width || irisTexH != height) {
            if (irisColorCopyTex != 0) {
                GlStateManager._deleteTexture(irisColorCopyTex);
            }
            irisColorCopyTex = GlStateManager._genTexture();
            GlStateManager._bindTexture(irisColorCopyTex);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, width, height, 0,
                    GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, irisReadFbo);
            GlStateManager._glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
                    GL11.GL_TEXTURE_2D, irisColorCopyTex, 0);
            irisTexW = width;
            irisTexH = height;
        }
    }

    private void stepFadeAndUniformState(Minecraft mc) {
        boolean wanted = isWorldShaderWanted(mc) && !hasCompetingEffect(mc, mc.player);
        fade = Mth.approach(fade, wanted ? 1.0f : 0.0f, 0.06f);
        boolean blackoutActive = false;
        if (mc.level != null) {
            SREWorldBlackoutComponent blk = SREWorldBlackoutComponent.KEY.get(mc.level);
            blackoutActive = blk != null && (blk.blackOutRemainingTicks > 0 || blk.isNightEventActive());
        }
        blackoutSmooth = Mth.approach(blackoutSmooth, blackoutActive ? 1.0f : 0.0f, 0.05f);
    }

    private static boolean isWorldShaderWanted(Minecraft mc) {
        AreasWorldComponent areas = SREClient.areaComponent;
        if (areas == null || areas.areasSettings == null || mc.level == null) {
            return false;
        }
        return areas.areasSettings.worldShaderPreset == AreasSettings.WorldShaderPreset.JIANGNAN_INK_SHANSHUI;
    }

    private static float resolveTargetStrength(Minecraft mc) {
        AreasWorldComponent areas = SREClient.areaComponent;
        if (areas == null || areas.areasSettings == null) {
            return 0.92f;
        }
        return Mth.clamp(areas.areasSettings.worldShaderStrength, 0.0f, 1.0f);
    }

    private static boolean hasCompetingEffect(Minecraft mc, @Nullable LocalPlayer player) {
        if (player == null) {
            return true;
        }
        if (player.hasEffect(MobEffects.BLINDNESS) || player.hasEffect(MobEffects.DARKNESS)) {
            return true;
        }
        if (mc.gameRenderer.getMainCamera().getFluidInCamera() != FogType.NONE) {
            return true;
        }
        return player.hasEffect(ModEffects.CARTOON_FILTER)
                || player.hasEffect(ModEffects.GUOFENG_FILTER)
                || player.hasEffect(ModEffects.INK_WASH_FILTER)
                || player.hasEffect(ModEffects.AFTERLIFE_FILTER)
                || player.hasEffect(ModEffects.DREAMCORE_FILTER)
                || player.hasEffect(ModEffects.BACKROOMS_FILTER);
    }

    private static void setUniform(EffectInstance effect, String name, float val) {
        var u = effect.safeGetUniform(name);
        if (u != null) {
            u.set(val);
        }
    }

    private static void setUniform(EffectInstance effect, String name, Matrix4f mat) {
        var u = effect.safeGetUniform(name);
        if (u != null) {
            u.set(mat);
        }
    }

    private static final class GlStateBackup implements AutoCloseable {
        private final int readFbo = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        private final int drawFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        private final int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        private final int activeTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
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

        private GlStateBackup() {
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
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFbo);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawFbo);
            RenderSystem.viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
            if (depth) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
            RenderSystem.depthMask(depthMask);
            if (blend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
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
