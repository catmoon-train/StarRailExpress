package org.agmas.noellesroles.game.modes.breach.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.game.modes.breach.SmokeFields;

/** 两端半圆、中间直段的封闭烟幕。长度为零时自然退化为圆烟，双面写深度。 */
final class SmokeRenderer {
    private static final RenderType MATERIAL = RenderType.entityCutoutNoCull(ResourceLocation.fromNamespaceAndPath(
            "starrailexpress", "textures/entity/disguise/disguise_skin_white.png"));
    private static final int SEGMENTS = 24;
    private static final float[] COS = new float[SEGMENTS], SIN = new float[SEGMENTS];
    private static final float[] WIDTH = new float[13], HEIGHT = new float[13];
    static {
        for (int i = 0; i < SEGMENTS; i++) {
            double angle = Math.PI * (i + .5) * 2 / SEGMENTS;
            COS[i] = (float)Math.cos(angle);
            SIN[i] = (float)Math.sin(angle);
        }
        for (int i = 0; i <= 12; i++) {
            double pitch = (i-6)*Math.PI/12;
            WIDTH[i] = i == 0 || i == 12 ? 0 : (float)Math.cos(pitch);
            HEIGHT[i] = (float)Math.sin(pitch);
        }
    }

    static void render(WorldRenderContext ctx) {
        SkillEffects.render(ctx, MATERIAL);
        if (!BreachClient.active() || !BreachClient.state.contains("smoke")) return;
        var pose = ctx.matrixStack();
        var out = ctx.consumers();
        if (pose == null || out == null) return;
        var eye = ctx.camera().getPosition();
        int[] data = BreachClient.state.getIntArray("smoke");
        VertexConsumer buffer = out.getBuffer(MATERIAL);
        for (int i = 0; i + SmokeFields.STRIDE <= data.length; i += SmokeFields.STRIDE) {
            double dx = (data[i+3]-data[i])/16.0, dz = (data[i+4]-data[i+2])/16.0;
            float half = (float)Math.hypot(dx, dz) * .5f;
            float radius = data[i+5]/16f;
            int remaining = data[i+6];
            pose.pushPose();
            pose.translate(data[i]/16.0 + dx*.5 - eye.x, data[i+1]/16.0 - eye.y, data[i+2]/16.0 + dz*.5 - eye.z);
            pose.mulPose(Axis.YP.rotation((float)-Math.atan2(dz, dx)));
            // 条带沿高度渐亮，计时来自比赛时钟，暂停不会提前消失。
            for (int band = -6; band < 6; band++) {
                for (int k = 0; k < SEGMENTS; k++) {
                    int next = (k+1) % SEGMENTS;
                    vertex(buffer, pose.last(), half, radius, band, k, remaining);
                    vertex(buffer, pose.last(), half, radius, band+1, k, remaining);
                    vertex(buffer, pose.last(), half, radius, band+1, next, remaining);
                    vertex(buffer, pose.last(), half, radius, band, next, remaining);
                }
            }
            pose.popPose();
        }
    }

    private static void vertex(VertexConsumer out, PoseStack.Pose pose, float half, float radius, int band, int k, int time) {
        boolean dome = half == 0;
        float r = WIDTH[band+6]*radius;
        float y = HEIGHT[band+6]*(dome ? SmokeFields.DOME_HEIGHT : SmokeFields.CURTAIN_HEIGHT);
        float x = Math.copySign(half, COS[k]) + COS[k]*r;
        // 暮穹为旋转的紫色经线，潮幕为青色横向波带；末两秒亮起琥珀色倒计时条，不提前减小体积。
        float phase = dome ? k*1.0472f + band*.6f + time*.075f : k*.26f + band*1.7f - time*.14f;
        int value = 75 + band*4 + (int)(18*net.minecraft.util.Mth.sin(phase));
        boolean stripe = time <= 40 && Math.abs(band) == (time-1)/8;
        int red = stripe ? 236 : dome ? value+17 : value-14;
        int green = stripe ? 151 : dome ? value-8 : value+38;
        int blue = stripe ? 88 : value+66;
        out.addVertex(pose, x,y,SIN[k]*r).setColor(red, green, blue, 255)
                .setUv(.5f,.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose,0,1,0);
    }

    static void radar(GuiGraphics g, int left, int top, double scale) {
        int[] data = BreachClient.state.getIntArray("smoke");
        for (int i = 0; i + SmokeFields.STRIDE <= data.length; i += SmokeFields.STRIDE) {
            double dx = (data[i+3]-data[i])/16.0, dz = (data[i+4]-data[i+2])/16.0;
            int steps = (int)Math.ceil(Math.hypot(dx,dz)*scale);
            int radius = Math.max(1, (int)Math.round(data[i+5]/16.0*scale));
            int tint = data[i+6]<=40 ? 0xffefae79 : steps == 0 ? 0xffac92df : 0xff87bed9;
            for (int j = 0; j <= steps; j++) {
                double t = steps == 0 ? 0 : (double)j / steps;
                int x = 6+(int)((data[i]/16.0-left+dx*t)*scale);
                int z = 6+(int)((data[i+2]/16.0-top+dz*t)*scale);
                for (int y=-radius; y<=radius; y++) {
                    int w = (int)Math.sqrt(radius*radius-y*y);
                    g.fill(x-w,z+y,x+w+1,z+y+1,tint);
                }
            }
        }
    }
}
