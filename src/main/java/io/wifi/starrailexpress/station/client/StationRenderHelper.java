package io.wifi.starrailexpress.station.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;

/**
 * 空间站 3D 全息渲染公共辅助类（支持自定义 Shader 与 Iris 安全模式双路径）。
 */
public final class StationRenderHelper {

    public static final RenderType SAFE_HOLO_TRANSLUCENT = RenderType.create(
            "sre_station_safe_holo",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,
            65536,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_LIGHTNING_SHADER)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setOutputState(RenderStateShard.MAIN_TARGET)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setCullState(RenderStateShard.NO_CULL)
                    .createCompositeState(false));

    public static final RenderType SAFE_HOLO_ADDITIVE = RenderType.create(
            "sre_station_safe_holo_add",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,
            65536,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_LIGHTNING_SHADER)
                    .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setOutputState(RenderStateShard.MAIN_TARGET)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setCullState(RenderStateShard.NO_CULL)
                    .createCompositeState(false));

    private StationRenderHelper() {
    }

    /**
     * 在当前 PoseStack 的 XY 平面绘制中心对齐的全息矩形面板。
     */
    public static void drawVerticalQuad(PoseStack poseStack, MultiBufferSource bufferSource,
                                        float halfW, float halfH, float effectMode, float time,
                                        float[] primary, float[] secondary, float channel,
                                        float alpha, boolean additive) {
        ShaderInstance shader = StationShaders.getHologramShader();
        Matrix4f mat = poseStack.last().pose();
        if (shader != null) {
            RenderSystem.enableBlend();
            if (additive) {
                RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            } else {
                RenderSystem.defaultBlendFunc();
            }
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.enableDepthTest();
            try {
                shader.safeGetUniform("Time").set(time);
                shader.safeGetUniform("EffectMode").set(effectMode);
                shader.safeGetUniform("PrimaryColor").set(primary[0], primary[1], primary[2]);
                shader.safeGetUniform("SecondaryColor").set(secondary[0], secondary[1], secondary[2]);
                shader.safeGetUniform("Channel").set(channel);
                RenderSystem.setShader(() -> shader);

                BufferBuilder buf = Tesselator.getInstance().begin(
                        VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                buf.addVertex(mat, -halfW, -halfH, 0.0f).setUv(0.0f, 0.0f).setColor(1.0f, 1.0f, 1.0f, alpha);
                buf.addVertex(mat, halfW, -halfH, 0.0f).setUv(1.0f, 0.0f).setColor(1.0f, 1.0f, 1.0f, alpha);
                buf.addVertex(mat, halfW, halfH, 0.0f).setUv(1.0f, 1.0f).setColor(1.0f, 1.0f, 1.0f, alpha);
                buf.addVertex(mat, -halfW, halfH, 0.0f).setUv(0.0f, 1.0f).setColor(1.0f, 1.0f, 1.0f, alpha);
                BufferUploader.drawWithShader(buf.buildOrThrow());
            } finally {
                RenderSystem.depthMask(true);
                RenderSystem.enableCull();
                RenderSystem.defaultBlendFunc();
            }
        } else {
            VertexConsumer vc = bufferSource.getBuffer(additive ? SAFE_HOLO_ADDITIVE : SAFE_HOLO_TRANSLUCENT);
            float bgR = primary[0] * 0.22f;
            float bgG = primary[1] * 0.25f;
            float bgB = primary[2] * 0.34f;
            emitQuad(vc, mat, -halfW, -halfH, halfW, halfH, 0.0f, bgR, bgG, bgB, alpha * 0.72f);

            float border = Math.min(0.09f, Math.min(halfW, halfH) * 0.14f);
            float frR = secondary[0];
            float frG = secondary[1];
            float frB = secondary[2];
            emitQuad(vc, mat, -halfW, halfH - border, halfW, halfH, 0.002f, frR, frG, frB, alpha * 0.9f);
            emitQuad(vc, mat, -halfW, -halfH, halfW, -halfH + border, 0.002f, frR, frG, frB, alpha * 0.9f);
            emitQuad(vc, mat, -halfW, -halfH, -halfW + border, halfH, 0.002f, frR, frG, frB, alpha * 0.9f);
            emitQuad(vc, mat, halfW - border, -halfH, halfW, halfH, 0.002f, frR, frG, frB, alpha * 0.9f);
        }
    }

    /**
     * 在当前 PoseStack 的 XZ 水平面绘制圆盘法阵（如量子传送阵）。
     */
    public static void drawHorizontalDisc(PoseStack poseStack, MultiBufferSource bufferSource,
                                          float radius, float effectMode, float time,
                                          float[] primary, float[] secondary, float alpha) {
        ShaderInstance shader = StationShaders.getHologramShader();
        Matrix4f mat = poseStack.last().pose();
        if (shader != null) {
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.enableDepthTest();
            try {
                shader.safeGetUniform("Time").set(time);
                shader.safeGetUniform("EffectMode").set(effectMode);
                shader.safeGetUniform("PrimaryColor").set(primary[0], primary[1], primary[2]);
                shader.safeGetUniform("SecondaryColor").set(secondary[0], secondary[1], secondary[2]);
                shader.safeGetUniform("Channel").set(0.0f);
                RenderSystem.setShader(() -> shader);

                BufferBuilder buf = Tesselator.getInstance().begin(
                        VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                buf.addVertex(mat, -radius, 0.0f, -radius).setUv(0.0f, 0.0f).setColor(1.0f, 1.0f, 1.0f, alpha);
                buf.addVertex(mat, radius, 0.0f, -radius).setUv(1.0f, 0.0f).setColor(1.0f, 1.0f, 1.0f, alpha);
                buf.addVertex(mat, radius, 0.0f, radius).setUv(1.0f, 1.0f).setColor(1.0f, 1.0f, 1.0f, alpha);
                buf.addVertex(mat, -radius, 0.0f, radius).setUv(0.0f, 1.0f).setColor(1.0f, 1.0f, 1.0f, alpha);
                BufferUploader.drawWithShader(buf.buildOrThrow());
            } finally {
                RenderSystem.depthMask(true);
                RenderSystem.enableCull();
                RenderSystem.defaultBlendFunc();
            }
        } else {
            drawRingXZ(poseStack, bufferSource, radius * 0.96f, radius * 0.08f, 36,
                    primary[0], primary[1], primary[2], alpha * 0.85f);
            drawRingXZ(poseStack, bufferSource, radius * 0.62f, radius * 0.06f, 32,
                    secondary[0], secondary[1], secondary[2], alpha * 0.75f);
        }
    }

    /**
     * 在 XZ 平面绘制发光圆环（既作 3D 浑天仪星环，也作 Iris 降级方案）。
     */
    public static void drawRingXZ(PoseStack poseStack, MultiBufferSource bufferSource,
                                  float radius, float halfWidth, int segments,
                                  float r, float g, float b, float a) {
        VertexConsumer vc = bufferSource.getBuffer(SAFE_HOLO_ADDITIVE);
        Matrix4f mat = poseStack.last().pose();
        float rIn = Math.max(0.02f, radius - halfWidth);
        float rOut = radius + halfWidth;
        for (int i = 0; i < segments; i++) {
            double a0 = (Math.PI * 2.0 * i) / segments;
            double a1 = (Math.PI * 2.0 * (i + 1)) / segments;
            float c0 = (float) Math.cos(a0);
            float s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1);
            float s1 = (float) Math.sin(a1);

            vc.addVertex(mat, c0 * rIn, 0.0f, s0 * rIn).setColor(r, g, b, a);
            vc.addVertex(mat, c0 * rOut, 0.0f, s0 * rOut).setColor(r, g, b, a);
            vc.addVertex(mat, c1 * rOut, 0.0f, s1 * rOut).setColor(r, g, b, a);
            vc.addVertex(mat, c1 * rIn, 0.0f, s1 * rIn).setColor(r, g, b, a);
        }
    }

    /**
     * 绘制发光正八面体晶核（用于浑天仪核心、终端悬浮棱晶与小卫星节点）。
     */
    public static void drawOctahedron(PoseStack poseStack, MultiBufferSource bufferSource,
                                      float radius, float r, float g, float b, float a) {
        VertexConsumer vc = bufferSource.getBuffer(SAFE_HOLO_ADDITIVE);
        Matrix4f mat = poseStack.last().pose();
        float h = radius * 1.25f;

        // 8 个三角面用退化四边形表示以匹配 QUADS 模式
        emitTriQuad(vc, mat, 0, h, 0, radius, 0, 0, 0, 0, radius, r, g, b, a);
        emitTriQuad(vc, mat, 0, h, 0, 0, 0, radius, -radius, 0, 0, r, g, b, a);
        emitTriQuad(vc, mat, 0, h, 0, -radius, 0, 0, 0, 0, -radius, r, g, b, a);
        emitTriQuad(vc, mat, 0, h, 0, 0, 0, -radius, radius, 0, 0, r, g, b, a);

        emitTriQuad(vc, mat, 0, -h, 0, 0, 0, radius, radius, 0, 0, r * 0.85f, g * 0.85f, b, a);
        emitTriQuad(vc, mat, 0, -h, 0, -radius, 0, 0, 0, 0, radius, r * 0.85f, g * 0.85f, b, a);
        emitTriQuad(vc, mat, 0, -h, 0, 0, 0, -radius, -radius, 0, 0, r * 0.85f, g * 0.85f, b, a);
        emitTriQuad(vc, mat, 0, -h, 0, radius, 0, 0, 0, 0, -radius, r * 0.85f, g * 0.85f, b, a);
    }

    /**
     * 绘制细长八面体巨型悬浮水晶（带上下双锥体与中间棱柱腰身）。
     */
    public static void drawCrystalPrism(PoseStack poseStack, MultiBufferSource bufferSource,
                                        float radius, float halfHeight,
                                        float r, float g, float b, float a) {
        VertexConsumer vc = bufferSource.getBuffer(SAFE_HOLO_ADDITIVE);
        Matrix4f mat = poseStack.last().pose();
        int sides = 6;
        float waistY = halfHeight * 0.34f;
        for (int i = 0; i < sides; i++) {
            double ang0 = (Math.PI * 2.0 * i) / sides;
            double ang1 = (Math.PI * 2.0 * (i + 1)) / sides;
            float x0 = (float) Math.cos(ang0) * radius;
            float z0 = (float) Math.sin(ang0) * radius;
            float x1 = (float) Math.cos(ang1) * radius;
            float z1 = (float) Math.sin(ang1) * radius;
            float shade = 0.85f + 0.15f * (float) Math.cos(ang0);

            // 上锥尖
            emitTriQuad(vc, mat, 0, halfHeight, 0, x0, waistY, z0, x1, waistY, z1,
                    r * shade, g * shade, b, a);
            // 中腰棱柱
            vc.addVertex(mat, x0, waistY, z0).setColor(r * shade, g * shade, b, a);
            vc.addVertex(mat, x0, -waistY, z0).setColor(r * shade * 0.9f, g * shade * 0.9f, b, a);
            vc.addVertex(mat, x1, -waistY, z1).setColor(r * shade * 0.9f, g * shade * 0.9f, b, a);
            vc.addVertex(mat, x1, waistY, z1).setColor(r * shade, g * shade, b, a);
            // 下锥尖
            emitTriQuad(vc, mat, 0, -halfHeight, 0, x1, -waistY, z1, x0, -waistY, z0,
                    r * shade * 0.8f, g * shade * 0.8f, b, a);
        }
    }

    /**
     * 绘制纤细竖直光束柱体（连接底座与悬浮核心）。
     */
    public static void drawBeamColumn(PoseStack poseStack, MultiBufferSource bufferSource,
                                      float radius, float yBottom, float yTop,
                                      float r, float g, float b, float aTop, float aBottom) {
        VertexConsumer vc = bufferSource.getBuffer(SAFE_HOLO_ADDITIVE);
        Matrix4f mat = poseStack.last().pose();
        int sides = 6;
        for (int i = 0; i < sides; i++) {
            double ang0 = (Math.PI * 2.0 * i) / sides;
            double ang1 = (Math.PI * 2.0 * (i + 1)) / sides;
            float x0 = (float) Math.cos(ang0) * radius;
            float z0 = (float) Math.sin(ang0) * radius;
            float x1 = (float) Math.cos(ang1) * radius;
            float z1 = (float) Math.sin(ang1) * radius;
            vc.addVertex(mat, x0, yBottom, z0).setColor(r, g, b, aBottom);
            vc.addVertex(mat, x1, yBottom, z1).setColor(r, g, b, aBottom);
            vc.addVertex(mat, x1, yTop, z1).setColor(r, g, b, aTop);
            vc.addVertex(mat, x0, yTop, z0).setColor(r, g, b, aTop);
        }
    }

    /**
     * 居中渲染全亮 3D 文字（自动翻转 Y 轴以匹配 Font 坐标系）。
     */
    public static void drawCenteredText(PoseStack poseStack, MultiBufferSource bufferSource,
                                        String text, float yOffset, float scale, int argb) {
        if (text == null || text.isEmpty()) {
            return;
        }
        Font font = Minecraft.getInstance().font;
        poseStack.pushPose();
        poseStack.translate(0.0f, yOffset, 0.02f);
        poseStack.scale(scale, -scale, scale);
        float x = -font.width(text) / 2.0f;
        font.drawInBatch(text, x, -4.0f, argb, false, poseStack.last().pose(), bufferSource,
                Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        poseStack.popPose();
    }

    private static void emitQuad(VertexConsumer vc, Matrix4f mat,
                                 float x0, float y0, float x1, float y1, float z,
                                 float r, float g, float b, float a) {
        vc.addVertex(mat, x0, y0, z).setColor(r, g, b, a);
        vc.addVertex(mat, x1, y0, z).setColor(r, g, b, a);
        vc.addVertex(mat, x1, y1, z).setColor(r, g, b, a);
        vc.addVertex(mat, x0, y1, z).setColor(r, g, b, a);
    }

    private static void emitTriQuad(VertexConsumer vc, Matrix4f mat,
                                    float x0, float y0, float z0,
                                    float x1, float y1, float z1,
                                    float x2, float y2, float z2,
                                    float r, float g, float b, float a) {
        vc.addVertex(mat, x0, y0, z0).setColor(r, g, b, a);
        vc.addVertex(mat, x1, y1, z1).setColor(r, g, b, a);
        vc.addVertex(mat, x2, y2, z2).setColor(r, g, b, a);
        vc.addVertex(mat, x2, y2, z2).setColor(r, g, b, a);
    }
}
