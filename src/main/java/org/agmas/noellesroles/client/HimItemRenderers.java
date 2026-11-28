package org.agmas.noellesroles.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.init.ModItems;
import org.joml.Matrix4f;

import java.util.Random;

/**
 * 新版 Him 专属手持 3D 动态法器渲染：
 * <ul>
 *   <li>「雷霆万钧」({@code him_sword})：手持跃动苍白闪电 + 缠绕分支电弧 + 掌心雷核。</li>
 *   <li>「虚空雷狱」({@code him_domain})：手持漆黑虚空闪电球 + 交叉旋转光环 + 表面疯狂跳动的苍白电弧。</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class HimItemRenderers {
    private HimItemRenderers() {
    }

    public static void register() {
        BuiltinItemRendererRegistry.INSTANCE.register(ModItems.HIM_SWORD, HimItemRenderers::renderHandheldLightning);
        BuiltinItemRendererRegistry.INSTANCE.register(ModItems.HIM_DOMAIN, HimItemRenderers::renderBlackLightningOrb);
    }

    private static boolean isLocalHimVanishedFirstPerson(ItemDisplayContext mode) {
        if (!mode.firstPerson()) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.isInvisible() && mc.level != null
                && io.wifi.starrailexpress.cca.SREGameWorldComponent.KEY.get(mc.level)
                        .isRole(mc.player, org.agmas.noellesroles.role.ModRoles.HIM);
    }

    /** 手持跃动闪电（雷霆万钧）：纯白高亮电芯 + 青蓝辉光外晕 + 渐细雷尖 + 细碎分支电弧。 */
    private static void renderHandheldLightning(ItemStack stack, ItemDisplayContext mode, PoseStack poseStack,
            MultiBufferSource buffer, int light, int overlay) {
        if (isLocalHimVanishedFirstPerson(mode)) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        long timeTick = mc.level != null ? mc.level.getGameTime() : (System.currentTimeMillis() / 50L);
        float t = timeTick + (mc.getTimer() != null ? mc.getTimer().getGameTimeDeltaPartialTick(false) : 0.0F);
        long boltSeed = (timeTick / 2L) * 48271L;

        poseStack.pushPose();
        poseStack.translate(0.5F, 0.5F, 0.5F);
        if (mode == ItemDisplayContext.GUI) {
            poseStack.scale(0.85F, 0.85F, 0.85F);
        }
        Matrix4f mat = poseStack.last().pose();

        Vec3 bottom = new Vec3(-0.06D, -0.36D, 0.0D);
        Vec3 top = new Vec3(0.14D, 0.56D, 0.0D);
        Vec3 grip = new Vec3(-0.02D, -0.10D, 0.0D);

        // 纯加色发光闪电（无黑色深度遮挡块，干净锐利、通透耀眼）
        VertexConsumer glowVc = buffer.getBuffer(RenderType.lightning());

        // 1. 渐细主闪电：外层电蓝辉光 + 内层刺眼纯白电芯
        drawTaperedBolt(glowVc, mat, bottom, top, 0.052F, 0.016F, 8, 0.085D, boltSeed, 95, 195, 255, 155);
        drawTaperedBolt(glowVc, mat, bottom, top, 0.022F, 0.007F, 8, 0.085D, boltSeed, 255, 255, 255, 255);

        // 2. 缠绕主干的副电弧
        drawTaperedBolt(glowVc, mat, bottom.add(0.02, 0.06, 0.02), top.add(-0.04, -0.05, -0.02),
                0.014F, 0.005F, 7, 0.11D, boltSeed + 23L, 175, 235, 255, 210);

        // 3. 三道细碎斜向分支电弧
        Vec3 midLow = new Vec3(-0.01D, 0.02D, 0.0D);
        Vec3 midHigh = new Vec3(0.05D, 0.24D, 0.0D);
        drawTaperedBolt(glowVc, mat, midLow, new Vec3(-0.22D, 0.28D, 0.06D), 0.015F, 0.004F, 5, 0.055D,
                boltSeed + 53L, 210, 245, 255, 225);
        drawTaperedBolt(glowVc, mat, midLow, new Vec3(0.24D, 0.18D, -0.06D), 0.015F, 0.004F, 5, 0.055D,
                boltSeed + 97L, 210, 245, 255, 225);
        drawTaperedBolt(glowVc, mat, midHigh, new Vec3(-0.14D, 0.46D, -0.05D), 0.012F, 0.003F, 4, 0.045D,
                boltSeed + 131L, 235, 250, 255, 220);

        // 4. 掌心纯白青蓝雷核 + 精致旋转双细环
        drawLocalSphere(glowVc, mat, grip, 0.055F + 0.008F * Mth.sin(t * 0.35F), 8, 6, 255, 255, 255, 235);
        drawLocalSphere(glowVc, mat, grip, 0.095F + 0.012F * Mth.sin(t * 0.35F), 8, 6, 115, 205, 255, 115);
        drawLocalTiltedRing(glowVc, mat, grip, 0.14F, 0.014F, 18, t * 0.22F, 0.65F, 225, 248, 255, 200);
        drawLocalTiltedRing(glowVc, mat, grip, 0.17F, 0.011F, 18, -t * 0.18F, -0.75F, 115, 205, 255, 155);

        poseStack.popPose();
    }

    /** 绘制由粗到细渐收的锐利 3D 锯齿闪电。 */
    private static void drawTaperedBolt(VertexConsumer vc, Matrix4f mat, Vec3 start, Vec3 end,
            float startWidth, float endWidth, int segments, double jitter, long seed, int r, int g, int b, int a) {
        Random rand = new Random(seed);
        Vec3 prev = start;
        for (int i = 1; i <= segments; i++) {
            double frac = (double) i / segments;
            Vec3 next = start.lerp(end, frac);
            if (i < segments) {
                double scale = Math.sin(frac * Math.PI);
                next = next.add(
                        (rand.nextDouble() - 0.5D) * 2.0D * jitter * scale,
                        (rand.nextDouble() - 0.5D) * 2.0D * jitter * scale,
                        (rand.nextDouble() - 0.5D) * 2.0D * jitter * scale);
            }
            float w = Mth.lerp((float) frac, startWidth, endWidth);
            drawCrossBeam(vc, mat, prev, next, w, r, g, b, a);
            prev = next;
        }
    }

    /** 手持黑色闪电球（虚空雷狱）。 */
    private static void renderBlackLightningOrb(ItemStack stack, ItemDisplayContext mode, PoseStack poseStack,
            MultiBufferSource buffer, int light, int overlay) {
        if (isLocalHimVanishedFirstPerson(mode)) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        long timeTick = mc.level != null ? mc.level.getGameTime() : (System.currentTimeMillis() / 50L);
        float t = timeTick + (mc.getTimer() != null ? mc.getTimer().getGameTimeDeltaPartialTick(false) : 0.0F);
        long boltSeed = (timeTick / 2L) * 65537L;

        poseStack.pushPose();
        poseStack.translate(0.5F, 0.5F, 0.5F);
        if (mode == ItemDisplayContext.GUI) {
            poseStack.scale(0.95F, 0.95F, 0.95F);
        }
        Matrix4f mat = poseStack.last().pose();
        Vec3 center = Vec3.ZERO;
        float pulse = 1.0F + 0.05F * Mth.sin(t * 0.25F);

        // 1. 底层：实心漆黑核心球 + 半透明深紫虚空雾壳
        VertexConsumer darkVc = buffer.getBuffer(RenderType.debugQuads());
        drawLocalSphere(darkVc, mat, center, 0.21F * pulse, 14, 10, 5, 2, 12, 245);
        drawLocalSphere(darkVc, mat, center, 0.265F * pulse, 12, 8, 28, 10, 52, 135);

        // 2. 表层：交叉高速旋转的苍白/幽紫能量环 + 球面疯狂跳动的 5 道苍白微型闪电
        VertexConsumer glowVc = buffer.getBuffer(RenderType.lightning());
        drawLocalTiltedRing(glowVc, mat, center, 0.32F, 0.026F, 22, t * 0.16F, 0.58F, 210, 240, 255, 220);
        drawLocalTiltedRing(glowVc, mat, center, 0.35F, 0.022F, 22, -t * 0.21F, -0.78F, 145, 95, 255, 190);
        drawLocalTiltedRing(glowVc, mat, center, 0.29F, 0.018F, 18, t * 0.28F, 1.25F, 255, 255, 255, 175);

        Random rand = new Random(boltSeed);
        for (int i = 0; i < 5; i++) {
            Vec3 p0 = randomPointOnSphere(rand, 0.22F);
            Vec3 p1 = randomPointOnSphere(rand, 0.34F);
            drawLocalBolt(glowVc, mat, p0, p1, 0.018F, 5, 0.055D, boltSeed + i * 31L,
                    i % 2 == 0 ? 255 : 175, i % 2 == 0 ? 255 : 228, 255, 235);
        }

        poseStack.popPose();
    }

    private static Vec3 randomPointOnSphere(Random rand, float radius) {
        double theta = rand.nextDouble() * Math.PI * 2.0D;
        double cosPhi = rand.nextDouble() * 2.0D - 1.0D;
        double sinPhi = Math.sqrt(Math.max(0.0D, 1.0D - cosPhi * cosPhi));
        return new Vec3(Math.cos(theta) * sinPhi * radius, cosPhi * radius, Math.sin(theta) * sinPhi * radius);
    }

    private static void drawLocalBolt(VertexConsumer vc, Matrix4f mat, Vec3 start, Vec3 end,
            float width, int segments, double jitter, long seed, int r, int g, int b, int a) {
        Random rand = new Random(seed);
        Vec3 prev = start;
        for (int i = 1; i <= segments; i++) {
            double frac = (double) i / segments;
            Vec3 next = start.lerp(end, frac);
            if (i < segments) {
                next = next.add(
                        (rand.nextDouble() - 0.5D) * 2.0D * jitter,
                        (rand.nextDouble() - 0.5D) * 2.0D * jitter,
                        (rand.nextDouble() - 0.5D) * 2.0D * jitter);
            }
            drawCrossBeam(vc, mat, prev, next, width, r, g, b, a);
            prev = next;
        }
    }

    /** 交叉双平面光束（在局部物品坐标系下从任何角度观看都有饱满体积感）。 */
    private static void drawCrossBeam(VertexConsumer vc, Matrix4f mat, Vec3 a, Vec3 b, float hw,
            int r, int g, int bl, int alpha) {
        Vec3 seg = b.subtract(a);
        if (seg.lengthSqr() < 1.0E-6D) {
            return;
        }
        Vec3 dir = seg.normalize();
        Vec3 ref = Math.abs(dir.y) > 0.9D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 u = dir.cross(ref).normalize().scale(hw);
        Vec3 v = dir.cross(u).normalize().scale(hw);

        emitRibbonQuad(vc, mat, a, b, u, r, g, bl, alpha);
        emitRibbonQuad(vc, mat, a, b, v, r, g, bl, alpha);
    }

    private static void emitRibbonQuad(VertexConsumer vc, Matrix4f mat, Vec3 a, Vec3 b, Vec3 side,
            int r, int g, int bl, int alpha) {
        float ax1 = (float) (a.x - side.x), ay1 = (float) (a.y - side.y), az1 = (float) (a.z - side.z);
        float ax2 = (float) (a.x + side.x), ay2 = (float) (a.y + side.y), az2 = (float) (a.z + side.z);
        float bx1 = (float) (b.x - side.x), by1 = (float) (b.y - side.y), bz1 = (float) (b.z - side.z);
        float bx2 = (float) (b.x + side.x), by2 = (float) (b.y + side.y), bz2 = (float) (b.z + side.z);

        vc.addVertex(mat, ax1, ay1, az1).setColor(r, g, bl, alpha);
        vc.addVertex(mat, ax2, ay2, az2).setColor(r, g, bl, alpha);
        vc.addVertex(mat, bx2, by2, bz2).setColor(r, g, bl, alpha);
        vc.addVertex(mat, bx1, by1, bz1).setColor(r, g, bl, alpha);

        vc.addVertex(mat, bx1, by1, bz1).setColor(r, g, bl, alpha);
        vc.addVertex(mat, bx2, by2, bz2).setColor(r, g, bl, alpha);
        vc.addVertex(mat, ax2, ay2, az2).setColor(r, g, bl, alpha);
        vc.addVertex(mat, ax1, ay1, az1).setColor(r, g, bl, alpha);
    }

    private static void drawLocalSphere(VertexConsumer vc, Matrix4f mat, Vec3 center, float radius,
            int lonSteps, int latSteps, int r, int g, int b, int a) {
        for (int lat = 0; lat < latSteps; lat++) {
            double phi0 = -Math.PI * 0.5D + Math.PI * lat / latSteps;
            double phi1 = -Math.PI * 0.5D + Math.PI * (lat + 1) / latSteps;
            float r0 = (float) (radius * Math.cos(phi0));
            float y0 = (float) (center.y + radius * Math.sin(phi0));
            float r1 = (float) (radius * Math.cos(phi1));
            float y1 = (float) (center.y + radius * Math.sin(phi1));

            for (int lon = 0; lon < lonSteps; lon++) {
                double th0 = Math.PI * 2.0D * lon / lonSteps;
                double th1 = Math.PI * 2.0D * (lon + 1) / lonSteps;
                float c0 = (float) Math.cos(th0), s0 = (float) Math.sin(th0);
                float c1 = (float) Math.cos(th1), s1 = (float) Math.sin(th1);

                float x00 = (float) center.x + c0 * r0, z00 = (float) center.z + s0 * r0;
                float x10 = (float) center.x + c1 * r0, z10 = (float) center.z + s1 * r0;
                float x11 = (float) center.x + c1 * r1, z11 = (float) center.z + s1 * r1;
                float x01 = (float) center.x + c0 * r1, z01 = (float) center.z + s0 * r1;

                vc.addVertex(mat, x00, y0, z00).setColor(r, g, b, a);
                vc.addVertex(mat, x10, y0, z10).setColor(r, g, b, a);
                vc.addVertex(mat, x11, y1, z11).setColor(r, g, b, a);
                vc.addVertex(mat, x01, y1, z01).setColor(r, g, b, a);

                vc.addVertex(mat, x01, y1, z01).setColor(r, g, b, a);
                vc.addVertex(mat, x11, y1, z11).setColor(r, g, b, a);
                vc.addVertex(mat, x10, y0, z10).setColor(r, g, b, a);
                vc.addVertex(mat, x00, y0, z00).setColor(r, g, b, a);
            }
        }
    }

    private static void drawLocalTiltedRing(VertexConsumer vc, Matrix4f mat, Vec3 center, float radius, float width,
            int segments, float yawRot, float tiltRad, int r, int g, int b, int alpha) {
        float inner = Math.max(0.0F, radius - width * 0.5F);
        float outer = radius + width * 0.5F;
        double cosY = Math.cos(yawRot), sinY = Math.sin(yawRot);
        double cosT = Math.cos(tiltRad), sinT = Math.sin(tiltRad);

        for (int i = 0; i < segments; i++) {
            double a0 = Math.PI * 2.0D * i / segments;
            double a1 = Math.PI * 2.0D * (i + 1) / segments;
            Vec3 in0 = tiltedPt(center, a0, inner, cosY, sinY, cosT, sinT);
            Vec3 out0 = tiltedPt(center, a0, outer, cosY, sinY, cosT, sinT);
            Vec3 out1 = tiltedPt(center, a1, outer, cosY, sinY, cosT, sinT);
            Vec3 in1 = tiltedPt(center, a1, inner, cosY, sinY, cosT, sinT);

            vc.addVertex(mat, (float) in0.x, (float) in0.y, (float) in0.z).setColor(r, g, b, alpha);
            vc.addVertex(mat, (float) out0.x, (float) out0.y, (float) out0.z).setColor(r, g, b, alpha);
            vc.addVertex(mat, (float) out1.x, (float) out1.y, (float) out1.z).setColor(r, g, b, alpha);
            vc.addVertex(mat, (float) in1.x, (float) in1.y, (float) in1.z).setColor(r, g, b, alpha);

            vc.addVertex(mat, (float) in1.x, (float) in1.y, (float) in1.z).setColor(r, g, b, alpha);
            vc.addVertex(mat, (float) out1.x, (float) out1.y, (float) out1.z).setColor(r, g, b, alpha);
            vc.addVertex(mat, (float) out0.x, (float) out0.y, (float) out0.z).setColor(r, g, b, alpha);
            vc.addVertex(mat, (float) in0.x, (float) in0.y, (float) in0.z).setColor(r, g, b, alpha);
        }
    }

    private static Vec3 tiltedPt(Vec3 center, double ang, float rad, double cosY, double sinY,
            double cosT, double sinT) {
        double lx = Math.cos(ang) * rad;
        double lz = Math.sin(ang) * rad;
        double ty = lz * sinT;
        double tz = lz * cosT;
        double rx = lx * cosY - tz * sinY;
        double rz = lx * sinY + tz * cosY;
        return center.add(rx, ty, rz);
    }
}
