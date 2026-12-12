/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package org.agmas.noellesroles.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.wifi.starrailexpress.compat.IrisHelper;
import io.wifi.starrailexpress.settlement.client.SettlementRenderState;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;

/** 用场景深度投射光斑，不在世界里放任何发光几何体。 */
public final class FlashlightBeamRenderer {
    private static int framebuffer;

    private FlashlightBeamRenderer() {}

    public static void register() {
        FlashlightShaders.register();
        WorldRenderEvents.LAST.register(context -> {
            var client = Minecraft.getInstance();
            if (!FlashlightLight.active(client) || IrisHelper.isIrisShaderPackInUse()) return;
            render(context.camera(), context.projectionMatrix(), context.positionMatrix(),
                    client.getMainRenderTarget().getDepthTextureId());
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            if (framebuffer == 0) return;
            GlStateManager._glDeleteFramebuffers(framebuffer);
            framebuffer = 0;
        });
    }

    /** Iris 在自己的合成结束后调用；这里不使用可被光影包接管的世界 RenderType。 */
    public static void render(Camera camera, Matrix4fc projection, Matrix4fc view, int sceneDepth) {
        var client = Minecraft.getInstance();
        var shader = FlashlightShaders.beam();
        if (shader == null || sceneDepth <= 0 || !FlashlightLight.active(client)
                || camera.getEntity() != client.player) return;

        var target = client.getMainRenderTarget();
        int frontDepth = target.getDepthTextureId();
        if (frontDepth <= 0 || target.viewWidth <= 0 || target.viewHeight <= 0) return;
        // 采样深度时只挂主目标的颜色附件，避免读写同一深度纹理。
        try (SettlementRenderState ignored = new SettlementRenderState()) {
            if (framebuffer == 0) framebuffer = GlStateManager.glGenFramebuffers();
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, framebuffer);
            GlStateManager._glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
                    GL11.GL_TEXTURE_2D, target.getColorTextureId(), 0);
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            RenderSystem.viewport(0, 0, target.viewWidth, target.viewHeight);
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.disableScissor();
            GL20.glBlendEquationSeparate(GL14.GL_FUNC_ADD, GL14.GL_FUNC_ADD);
            RenderSystem.colorMask(true, true, true, false);
            RenderSystem.activeTexture(GL13.GL_TEXTURE0);
            int sampler0 = GL11.glGetInteger(GL33.GL_SAMPLER_BINDING);
            RenderSystem.activeTexture(GL13.GL_TEXTURE1);
            int sampler1 = GL11.glGetInteger(GL33.GL_SAMPLER_BINDING);
            GL33.glBindSampler(0, 0);
            GL33.glBindSampler(1, 0);
            try {
                shader.setSampler("DepthSampler", sceneDepth);
                shader.setSampler("FrontDepthSampler", frontDepth);
                shader.safeGetUniform("InverseViewProjection").set(new Matrix4f(projection).mul(view).invert());
                shader.safeGetUniform("BeamDirection").set(camera.getLookVector());
                shader.safeGetUniform("BeamShape").set((float) FlashlightLight.TAN_ANGLE, FlashlightLight.DEPTH);
                shader.safeGetUniform("DepthScale").set(target.viewWidth / (float) target.width,
                        target.viewHeight / (float) target.height);
                RenderSystem.setShader(() -> shader);
                var quad = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
                quad.addVertex(-1, -1, 0);
                quad.addVertex(1, -1, 0);
                quad.addVertex(1, 1, 0);
                quad.addVertex(-1, 1, 0);
                BufferUploader.drawWithShader(quad.buildOrThrow());
            } finally {
                GL33.glBindSampler(0, sampler0);
                GL33.glBindSampler(1, sampler1);
            }
        }
    }
}
