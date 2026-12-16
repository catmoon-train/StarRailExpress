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

    private static long snapshotNanos;

    // 每份状态快照只触发一次飞絮，避免高帧率下重复生成。服务端仍只发送原烟幕数组。
    static void update(net.minecraft.client.Minecraft mc, int[] data) {
        snapshotNanos = System.nanoTime();
        if (mc.level == null || mc.player == null) return;
        for (int i=0; i+SmokeFields.STRIDE<=data.length; i+=SmokeFields.STRIDE) {
            double dx=(data[i+3]-data[i])/16.0, dz=(data[i+4]-data[i+2])/16.0;
            double x=data[i]/16.0+dx*.5, y=data[i+1]/16.0, z=data[i+2]/16.0+dz*.5;
            if (mc.player.distanceToSqr(x,y,z)>48*48) continue;
            int time=data[i+6];
            boolean wall=dx!=0 || dz!=0;
            float size=SmokeFields.size(wall,time);
            if (size>=1) continue;
            boolean fading=time<=SmokeFields.FADE_TICKS;
            double radius=data[i+5]/16.0*size;
            for (int j=0;j<6;j++) {
                double angle=j*Math.PI/3+time*.4, a=Math.cos(angle), b=Math.sin(angle);
                double along=wall ? (mc.level.random.nextDouble()-.5)*size : 0;
                double lift=(mc.level.random.nextDouble()-.5)*size*3;
                mc.level.addParticle(net.minecraft.core.particles.ParticleTypes.CLOUD,
                        x+dx*along+radius*a,y+lift,z+dz*along+radius*b,
                        a*.045-b*.022,fading?.065:.015,b*.045+a*.022);
            }
        }
    }

    // 状态每两刻同步；只在这个窗口内插值，暂停或断流时不自行跑完整个倒计时。
    private static float elapsed() {
        return Math.clamp((System.nanoTime()-snapshotNanos)/50_000_000f,0f,2f);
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
        float elapsed = elapsed();
        for (int i = 0; i + SmokeFields.STRIDE <= data.length; i += SmokeFields.STRIDE) {
            double dx = (data[i+3]-data[i])/16.0, dz = (data[i+4]-data[i+2])/16.0;
            float half = (float)Math.hypot(dx, dz) * .5f;
            float radius = data[i+5]/16f;
            float remaining = Math.max(0, data[i+6]-elapsed);
            float size = SmokeFields.size(half>0,remaining);
            if (size<=0) continue;
            pose.pushPose();
            pose.translate(data[i]/16.0 + dx*.5 - eye.x, data[i+1]/16.0 - eye.y, data[i+2]/16.0 + dz*.5 - eye.z);
            pose.mulPose(Axis.YP.rotation((float)-Math.atan2(dz, dx)));
            pose.scale(size,size,size);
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

    private static void vertex(VertexConsumer out, PoseStack.Pose pose, float half, float radius, int band, int k, float time) {
        boolean dome = half == 0;
        float r = WIDTH[band+6]*radius;
        float y = HEIGHT[band+6]*(dome ? SmokeFields.DOME_HEIGHT : SmokeFields.CURTAIN_HEIGHT);
        float x = Math.copySign(half, COS[k]) + COS[k]*r;
        // 展开时亮带从赤道向两极扫过；消散时条纹旋转并向中心收束。
        float phase = dome ? k*1.0472f + band*.6f + time*.075f : k*.26f + band*1.7f - time*.14f;
        int value = 75 + band*4 + (int)(18*net.minecraft.util.Mth.sin(phase));
        float age = (dome ? SmokeFields.DOME_TICKS : SmokeFields.CURTAIN_TICKS) - time;
        if (age < SmokeFields.OPEN_TICKS) {
            float front = 6f*age/SmokeFields.OPEN_TICKS;
            value += (int)(85*Math.max(0f,1f-Math.abs(Math.abs(band)-front)));
        }
        boolean stripe = time <= 40 && Math.abs(band) == (int)((time-1)/8);
        int red = stripe ? 236 : dome ? value+17 : value-14;
        int green = stripe ? 151 : dome ? value-8 : value+38;
        int blue = stripe ? 88 : Math.min(255, value+66);
        out.addVertex(pose, x,y,SIN[k]*r).setColor(red, green, blue, 255)
                .setUv(.5f,.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose,0,1,0);
    }

    static void radar(GuiGraphics g, int left, int top, double scale) {
        int[] data = BreachClient.state.getIntArray("smoke");
        float elapsed = elapsed();
        for (int i = 0; i + SmokeFields.STRIDE <= data.length; i += SmokeFields.STRIDE) {
            double dx = (data[i+3]-data[i])/16.0, dz = (data[i+4]-data[i+2])/16.0;
            float size = SmokeFields.size(dx!=0 || dz!=0, Math.max(0,data[i+6]-elapsed));
            if (size<=0) continue;
            int steps = (int)Math.ceil(Math.hypot(dx,dz)*scale*size);
            int radius = Math.max(1, (int)Math.round(data[i+5]/16.0*scale*size));
            int tint = data[i+6]<=40 ? 0xffefae79 : steps == 0 ? 0xffac92df : 0xff87bed9;
            for (int j = 0; j <= steps; j++) {
                double t = steps == 0 ? .5 : .5+((double)j / steps-.5)*size;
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
