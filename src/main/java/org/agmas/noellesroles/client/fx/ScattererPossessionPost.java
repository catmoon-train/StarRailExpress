package org.agmas.noellesroles.client.fx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.wifi.starrailexpress.compat.IrisHelper;
import io.wifi.starrailexpress.settlement.client.SettlementRenderState;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.Noellesroles;
import org.joml.Matrix4f;

/** 与结算舞台采用同一独立 PostChain 路径，不替换原版正在使用的后处理或光影。 */
public final class ScattererPossessionPost {
    private static final ResourceLocation EFFECT = Noellesroles.id("shaders/post/scatterer_possession.json");
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger(ScattererPossessionPost.class);
    private static PostChain chain;
    private static boolean failed;
    private static int width, height;

    private ScattererPossessionPost() { }

    static void register() {
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override public ResourceLocation getFabricId() { return Noellesroles.id("scatterer_possession"); }
            @Override public void onResourceManagerReload(ResourceManager manager) {
                Runnable reload = () -> { close(); failed = false; };
                if (RenderSystem.isOnRenderThread()) reload.run(); else RenderSystem.recordRenderCall(reload::run);
            }
        });
    }

    public static void render(float partial) {
        float progress = ScattererVoxelClientFx.possessionProgress(partial);
        int stage = progress >= 0 ? 3 : ScattererVoxelClientFx.screenStage();
        if (stage == 0) return;
        float intensity = stage == 3 ? 1 : ScattererVoxelClientFx.screenIntensity(partial);
        if (intensity <= .001F) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.getOverlay() != null) return;
        float darkness = ScattererVoxelClientFx.smooth(progress / .11F)
                * (1 - ScattererVoxelClientFx.smooth((progress - .88F) / .12F));
        float approach = ScattererVoxelClientFx.smooth(progress / .81F);
        float blink = 1 - .95F * (1 - ScattererVoxelClientFx.smooth(Math.abs(progress - .58F) / .055F));
        try (SettlementRenderState ignored = new SettlementRenderState()) {
            var main = mc.getMainRenderTarget();
            RenderSystem.disableScissor();
            RenderSystem.colorMask(true, true, true, true);
            if (!failed && !IrisHelper.isIrisShaderPackInUse()) {
                try {
                    if (chain == null) {
                        // 1.21.1 的 EffectInstance 固定从 minecraft 查 program；用私有资源映射保留命名空间。
                        ResourceProvider resources = id -> mc.getResourceManager().getResource(
                                id.getNamespace().equals("minecraft") && id.getPath().startsWith("shaders/program/scatterer_possession.")
                                        ? Noellesroles.id(id.getPath()) : id);
                        chain = new PostChain(mc.getTextureManager(), resources, main, EFFECT);
                    }
                    if (width != main.width || height != main.height) {
                        chain.resize(main.width, main.height);
                        width = main.width;
                        height = main.height;
                    }
                    chain.setUniform("Darkness", darkness);
                    chain.setUniform("Approach", approach);
                    chain.setUniform("Blink", blink);
                    chain.setUniform("Stage", stage);
                    chain.setUniform("Intensity", intensity);
                    RenderSystem.disableDepthTest();
                    RenderSystem.disableBlend();
                    chain.process(partial);
                    return;
                } catch (Exception e) {
                    LOGGER.warn("散相客后处理不可用，改用遮罩", e);
                    close();
                    failed = true;
                }
            }
            main.bindWrite(true);
            fallback(stage, intensity, darkness, approach, blink, (float) main.width / Math.max(1, main.height));
        }
    }

    private static void close() {
        if (chain != null) { chain.close(); chain = null; }
        width = height = 0;
    }

    private static void fallback(int stage, float intensity, float darkness, float approach, float blink, float aspect) {
        if (stage != 3) darkness = intensity * (stage == 2 ? .18F : .065F);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f(), com.mojang.blaze3d.vertex.VertexSorting.ORTHOGRAPHIC_Z);
        RenderSystem.getModelViewStack().pushMatrix().identity();
        RenderSystem.applyModelViewMatrix();
        try {
            BufferBuilder out = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
            quad(out, -1, -1, 1, 1, 0, 0, 0, darkness);
            if (stage != 3) {
                // Iris 光影回退路径：四角体素阶梯暗角括号
                float er = stage == 2 ? .55F : .14F, eg = stage == 2 ? .08F : .68F, eb = stage == 2 ? .14F : .64F;
                float ea = intensity * .22F;
                for (int sx : new int[]{-1, 1}) {
                    for (int sy : new int[]{-1, 1}) {
                        quad(out, sx * .96F, sy * .96F, sx * .76F, sy * .90F, er, eg, eb, ea);
                        quad(out, sx * .96F, sy * .96F, sx * .92F, sy * .68F, er, eg, eb, ea);
                    }
                }
            } else {
                float sx = Mth.lerp(approach, .08F, .33F) / aspect, sy = Mth.lerp(approach, .035F, .17F) * blink;
                for (int side : new int[]{-1, 1}) {
                    float cx = side * Mth.lerp(approach, .15F, .52F) / aspect;
                    voxelEye(out, cx, sx, sy, darkness);
                }
            }
            BufferUploader.drawWithShader(out.buildOrThrow());
        } finally {
            RenderSystem.getModelViewStack().popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
        }
    }

    private static void voxelEye(BufferBuilder out, float cx, float sx, float sy, float a) {
        int steps = 7;
        for (int i = -steps; i <= steps; i++) {
            float u = i / (float) steps;
            float x0 = cx + (i - 0.5F) * (sx / steps);
            float x1 = cx + (i + 0.5F) * (sx / steps);
            float h = sy * (1F - Math.abs(u) * 0.72F);
            quad(out, x0, .08F - h * 1.35F, x1, .08F + h * 1.35F, .42F, .035F, .075F, a * .32F);
            quad(out, x0, .08F - h, x1, .08F + h, .93F, .26F, .21F, a);
        }
        quad(out, cx + sx * .04F - sx * .22F, .08F - sy * .85F, cx + sx * .04F + sx * .22F, .08F + sy * .85F, .52F, .04F, .09F, a);
        quad(out, cx + sx * .06F - sx * .10F, .08F - sy * .70F, cx + sx * .06F + sx * .10F, .08F + sy * .70F, .04F, .004F, .012F, a);
    }

    private static void quad(BufferBuilder out, float x0, float y0, float x1, float y1, float r, float g, float b, float a) {
        float lx = Math.min(x0, x1), rx = Math.max(x0, x1);
        float by = Math.min(y0, y1), ty = Math.max(y0, y1);
        v(out, lx, by, r, g, b, a); v(out, rx, by, r, g, b, a); v(out, rx, ty, r, g, b, a);
        v(out, lx, by, r, g, b, a); v(out, rx, ty, r, g, b, a); v(out, lx, ty, r, g, b, a);
    }

    private static void v(BufferBuilder out, float x, float y, float r, float g, float b, float a) {
        out.addVertex(x, y, 0).setColor(r, g, b, a);
    }
}
