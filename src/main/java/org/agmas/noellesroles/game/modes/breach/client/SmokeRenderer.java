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
    static {
        for (int i = 0; i < SEGMENTS; i++) {
            double angle = Math.PI * (i + .5) * 2 / SEGMENTS;
            COS[i] = (float)Math.cos(angle);
            SIN[i] = (float)Math.sin(angle);
        }
    }

    static void render(WorldRenderContext ctx) {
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
        float pitch = band * (float)Math.PI / 12;
        float r = Math.max(0, (float)Math.cos(pitch)) * radius;
        float y = (float)Math.sin(pitch) * (half == 0 ? 3.8f : 3.3f);
        float x = Math.copySign(half, COS[k]) + COS[k]*r;
        int value = 80 + band*5 + (int)(13*Math.sin(.1*time + band*1.4 + k*Math.PI/3));
        int warning = time <= 40 ? 36 : 0;
        out.addVertex(pose, x,y,SIN[k]*r).setColor(value+warning, value+(half == 0 ? -9 : 20), value+49, 255)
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
