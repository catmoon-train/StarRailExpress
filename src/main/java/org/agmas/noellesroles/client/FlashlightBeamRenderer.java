/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package org.agmas.noellesroles.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.wheelchair.WheelchairModuleEntity;
import org.joml.Matrix4f;
/**
 * 在手电筒前方画巨大光圈。光影包下改走原版闪电着色器写主缓冲，避免自定义 program 被丢掉。
 */
public final class FlashlightBeamRenderer {
    private static final float BEAM_DISTANCE = 7.5F;
    private static final float BEAM_RADIUS = 3.6F;
    private static final float[] WARM = { 1.0F, 0.86F, 0.48F };
    private static final float[] CORE = { 1.0F, 0.97F, 0.88F };

    public static final RenderType SAFE_BEAM = RenderType.create(
            "noellesroles_flashlight_beam",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,
            256,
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

    private FlashlightBeamRenderer() {
    }

    public static void render(WorldRenderContext context) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || context.matrixStack() == null || context.camera() == null) {
            return;
        }
        float tick = context.tickCounter().getGameTimeDeltaPartialTick(false);
        PoseStack pose = context.matrixStack();
        Vec3 camera = context.camera().getPosition();
        for (Player player : client.level.players()) {
            if (!FlashlightLight.isLit(player) || !player.isAlive()) {
                continue;
            }
            draw(pose, context.consumers(), camera, player, handOrigin(player, tick),
                    player.getViewVector(tick), BEAM_RADIUS, tick);
        }
        for (Entity entity : client.level.entitiesForRendering()) {
            if (entity instanceof WheelchairModuleEntity lamp && lamp.lampLit() && !lamp.isRemoved()) {
                draw(pose, context.consumers(), camera, lamp, lamp.getEyePosition(tick),
                        lamp.getViewVector(tick), BEAM_RADIUS * 1.15F, tick);
            }
        }
    }

    private static void draw(PoseStack pose, MultiBufferSource consumers, Vec3 camera, Entity holder,
            Vec3 origin, Vec3 look, float radius, float tick) {
        if (look.lengthSqr() < 1.0E-6) {
            return;
        }
        Vec3 forward = look.normalize();
        Vec3 center = origin.add(forward.scale(BEAM_DISTANCE));
        pose.pushPose();
        pose.translate(center.x - camera.x, center.y - camera.y, center.z - camera.z);
        pose.mulPose(Axis.YP.rotationDegrees(-holder.getViewYRot(tick)));
        pose.mulPose(Axis.XP.rotationDegrees(holder.getViewXRot(tick)));
        ShaderInstance shader = FlashlightShaders.beam();
        if (shader != null) {
            drawShaderDisc(pose, shader, radius, tick);
        } else if (consumers != null) {
            drawSafeDisc(pose, consumers, radius);
        }
        pose.popPose();
    }

    /** 别人的光圈从同步过来的主手位置发出，不从眼睛中心发。 */
    private static Vec3 handOrigin(Player player, float tick) {
        Vec3 eye = player.getEyePosition(tick);
        Vec3 look = player.getViewVector(tick);
        Vec3 side = look.cross(new Vec3(0.0, 1.0, 0.0));
        if (side.lengthSqr() < 1.0E-4) {
            side = new Vec3(1.0, 0.0, 0.0);
        } else {
            side = side.normalize();
        }
        boolean rightHand = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT;
        return eye.add(side.scale(rightHand ? 0.35 : -0.35)).add(0.0, -0.25, 0.0).add(look.scale(0.6));
    }

    private static void drawShaderDisc(PoseStack pose, ShaderInstance shader, float radius, float tick) {
        Matrix4f matrix = pose.last().pose();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        try {
            shader.safeGetUniform("Time").set((Minecraft.getInstance().level.getGameTime() + tick) / 20.0F);
            shader.safeGetUniform("BeamRadius").set(radius);
            shader.safeGetUniform("PrimaryColor").set(WARM[0], WARM[1], WARM[2]);
            shader.safeGetUniform("SecondaryColor").set(CORE[0], CORE[1], CORE[2]);
            RenderSystem.setShader(() -> shader);
            BufferBuilder buffer = Tesselator.getInstance().begin(
                    VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            buffer.addVertex(matrix, -radius, -radius, 0.0F).setUv(0.0F, 0.0F).setColor(1.0F, 1.0F, 1.0F, 0.72F);
            buffer.addVertex(matrix, radius, -radius, 0.0F).setUv(1.0F, 0.0F).setColor(1.0F, 1.0F, 1.0F, 0.72F);
            buffer.addVertex(matrix, radius, radius, 0.0F).setUv(1.0F, 1.0F).setColor(1.0F, 1.0F, 1.0F, 0.72F);
            buffer.addVertex(matrix, -radius, radius, 0.0F).setUv(0.0F, 1.0F).setColor(1.0F, 1.0F, 1.0F, 0.72F);
            BufferUploader.drawWithShader(buffer.buildOrThrow());
        } finally {
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc();
        }
    }

    private static void drawSafeDisc(PoseStack pose, MultiBufferSource consumers, float radius) {
        VertexConsumer consumer = consumers.getBuffer(SAFE_BEAM);
        Matrix4f matrix = pose.last().pose();
        int segments = 28;
        for (int i = 0; i < segments; i++) {
            float a0 = i / (float) segments * Mth.TWO_PI;
            float a1 = (i + 1) / (float) segments * Mth.TWO_PI;
            emit(consumer, matrix, 0.0F, 0.0F, CORE[0], CORE[1], CORE[2], 0.42F);
            emit(consumer, matrix, Mth.cos(a0) * radius, Mth.sin(a0) * radius, WARM[0], WARM[1], WARM[2], 0.08F);
            emit(consumer, matrix, Mth.cos(a1) * radius, Mth.sin(a1) * radius, WARM[0], WARM[1], WARM[2], 0.08F);
            emit(consumer, matrix, Mth.cos(a1) * radius * 0.62F, Mth.sin(a1) * radius * 0.62F,
                    CORE[0], CORE[1], CORE[2], 0.22F);
        }
    }

    private static void emit(VertexConsumer consumer, Matrix4f matrix, float x, float y,
            float red, float green, float blue, float alpha) {
        consumer.addVertex(matrix, x, y, 0.0F).setColor(red, green, blue, alpha);
    }
}
