package io.wifi.starrailexpress.client.particle;

import com.mojang.blaze3d.vertex.VertexConsumer;
import io.wifi.starrailexpress.client.particle.NianEffects.Kind;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** 只画短暂的主轮廓。沿用原版深度测试，不穿墙，不影响判定，也不逐帧发包。 */
public final class NianTrails {
    private static final int CREAM = 0xfff4b4, GOLD = 0xffbd36, RED = 0xff4018;
    private final VertexConsumer vertices;
    private final Matrix4f matrix;

    private NianTrails(VertexConsumer vertices, Matrix4f matrix) {
        this.vertices = vertices;
        this.matrix = matrix;
    }

    public static void draw(WorldRenderContext context, Kind kind, Vec3 origin, Vec3 heading, int reach, float frame) {
        if (kind != Kind.CLAW && kind != Kind.CLAW_LEFT && kind != Kind.ROAR && kind != Kind.CHARGE) return;
        Minecraft client = Minecraft.getInstance();
        Vec3 camera = context.camera().getPosition();
        var stack = context.matrixStack();
        if (stack == null || frame < 0 || frame >= kind.ticks || camera.distanceToSqr(origin) > 32 * 32
                || client.options.particles().get() == ParticleStatus.MINIMAL) return;
        var source = client.renderBuffers().bufferSource();
        var type = RenderType.debugQuads();
        stack.pushPose();
        try {
            stack.translate(origin.x - camera.x, origin.y - camera.y, origin.z - camera.z);
            Matrix4f local = stack.last().pose().rotateY((float) Math.atan2(heading.x, heading.z));
            NianTrails trails = new NianTrails(source.getBuffer(type), local);
            switch (kind) {
                case CLAW, CLAW_LEFT -> trails.slash(frame, kind == Kind.CLAW ? 1 : -1);
                case CHARGE -> trails.lane(frame, Mth.clamp(reach, 0, 8));
                case ROAR -> trails.wave(frame / kind.ticks);
                default -> { }
            }
            source.endBatch(type);
        } finally {
            stack.popPose();
        }
    }

    private void vertex(float x, float y, float z, int rgb, float alpha) {
        vertices.addVertex(matrix, x, y, z).setColor(rgb | (Mth.clamp((int) (alpha * 255), 0, 255) << 24));
    }

    // 外缘细、中心亮；以爪尖扫过的弧度为参数，而非把三条线画在玩家屏幕上。
    private void slash(float frame, int side) {
        float tip = Math.min(1, (frame + .35f) / 3.65f);
        float base = Math.max(0, (frame - 2.4f) / 2.6f);
        float fade = Math.min(1, (5 - frame) * .85f);
        for (int lane = -1; lane <= 1; lane++) {
            for (int i = 0; i < 28; i++) {
                float a = i / 28f, b = (i + 1) / 28f;
                float u = Mth.lerp(a, base, tip), v = Mth.lerp(b, base, tip);
                float wa = .08f * Mth.sin(a * Mth.PI), wb = .08f * Mth.sin(b * Mth.PI);
                blade(u, lane, side, -wa, RED, fade * .15f);
                blade(u, lane, side, wa * .4f, GOLD, fade * .92f);
                blade(v, lane, side, wb * .4f, GOLD, fade * .92f);
                blade(v, lane, side, -wb, RED, fade * .15f);
                blade(u, lane, side, wa * .4f, CREAM, fade);
                blade(u, lane, side, wa, GOLD, fade * .52f);
                blade(v, lane, side, wb, GOLD, fade * .52f);
                blade(v, lane, side, wb * .4f, CREAM, fade);
            }
        }
    }

    private void blade(float t, int lane, int side, float offset, int color, float alpha) {
        float arc = Mth.sin(t * Mth.PI);
        float angle = (.88f - 1.42f * t + lane * .04f) * side;
        float radius = 2.2f + .46f * arc + offset * .5f;
        vertex(-radius * Mth.sin(angle), 1.48f - 1.02f * t + .1f * arc + .26f * lane + offset,
                radius * Mth.cos(angle), color, alpha);
    }

    private void wave(float progress) {
        float radius = 6 * progress, fade = Math.min(1, (1 - progress) * 4);
        for (int i = 0; i < 72; i++) {
            float a = i * Mth.TWO_PI / 72, b = (i + 1) * Mth.TWO_PI / 72;
            // 冲击前沿、衰减的内环与十二枚向外的火舌。
            float inner = Math.max(0, radius - .42f);
            rim(a, inner, .05f, RED, 0);
            rim(a, radius, .18f, RED, .77f * fade);
            rim(b, radius, .18f, RED, .77f * fade);
            rim(b, inner, .05f, RED, 0);
            rim(a, radius, .18f, CREAM, fade);
            rim(a, radius, .27f + (i % 6 == 0 ? .25f : 0), GOLD, .22f * fade);
            rim(b, radius, .27f + ((i + 1) % 6 == 0 ? .25f : 0), GOLD, .22f * fade);
            rim(b, radius, .18f, CREAM, fade);
            if (i % 6 < 4) {
                rim(a, radius * .78f, .06f, GOLD, .85f * fade);
                rim(a, radius * .78f, .12f, GOLD, .45f * fade);
                rim(b, radius * .78f, .12f, GOLD, .45f * fade);
                rim(b, radius * .78f, .06f, GOLD, .85f * fade);
            }
        }
    }

    private void rim(float angle, float radius, float height, int color, float alpha) {
        vertex(Mth.cos(angle) * radius, height, Mth.sin(angle) * radius, color, alpha);
    }

    private void lane(float frame, int length) {
        if (length == 0) return;
        float pulse = frame / 20;
        for (int side : new int[]{-1, 1}) {
            float outside = side * .48f;
            vertex(outside, .046f, .35f, RED, .4f + .45f * pulse);
            vertex(outside, .046f, length, GOLD, .8f);
            vertex(outside * .66f, .046f, length, RED, 0);
            vertex(outside * .66f, .046f, .35f, RED, 0);
            for (int i = 1; i <= length; i++) {
                float light = Math.max(.25f, 1 - Math.abs(i - 1 - (frame % 10) / 10 * length) * .45f);
                vertex(0, .06f, i, CREAM, light);
                vertex(side * .32f, .06f, i - .3f, GOLD, light);
                vertex(side * .32f, .06f, i - .44f, RED, light * .3f);
                vertex(0, .06f, i - .14f, GOLD, light);
            }
        }
    }
}
