package org.agmas.noellesroles.game.modes.breach;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** 局内烟幕与角色的持续技能分别计时。网络端点使用方块坐标，避免大坐标下浮点精度损失。 */
public final class SmokeFields {
    public static final int STRIDE = 7;
    private final List<Cloud> clouds = new ArrayList<>();
    private static final class Cloud {
        final Vec3 a, b;
        final double radius;
        int ticks;
        Cloud(Vec3 a, Vec3 b, double radius, int ticks) {
            this.a = a;
            this.b = b;
            this.radius = radius;
            this.ticks = ticks;
        }
    }

    private static Vec3 clip(ServerPlayer player, Vec3 from, Vec3 to) {
        return player.serverLevel().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player)).getLocation();
    }

    boolean place(ServerPlayer p, boolean curtain) {
        Vec3 eye = p.getEyePosition();
        Vec3 hit = clip(p, eye, eye.add(p.getLookAngle().scale(32)));
        Vec3 back = hit.lerp(eye, Math.min(1, .35 / Math.max(.01, hit.distanceTo(eye))));
        Vec3 floor = clip(p, back, back.add(0, -8, 0));
        if (back.y - floor.y >= 7.999) return false;
        Vec3 center = floor.add(0, 1.1, 0);
        if (!curtain) {
            clouds.add(new Cloud(center, center, 4, 240));
        } else {
            double yaw = Math.toRadians(p.getYRot());
            Vec3 right = new Vec3(Math.cos(yaw), 0, Math.sin(yaw)).scale(7);
            Vec3 a = clip(p, center, center.subtract(right));
            Vec3 b = clip(p, center, center.add(right));
            if (a.distanceToSqr(b) < 4) return false;
            clouds.add(new Cloud(a, b, 1.25, 180));
        }
        return true;
    }

    void tick() { clouds.removeIf(c -> --c.ticks <= 0); }
    void clear() { clouds.clear(); }

    // X/Z 取整格基准 + 1/16 格小数。世界边界 × 16 仍在 int 范围内。
    private static int pack(double n) { return (int)Math.round(n * 16); }
    int[] encode() {
        int[] data = new int[clouds.size() * STRIDE];
        int i = 0;
        for (Cloud c : clouds) {
            data[i++] = pack(c.a.x); data[i++] = pack(c.a.y); data[i++] = pack(c.a.z);
            data[i++] = pack(c.b.x); data[i++] = pack(c.b.z);
            data[i++] = pack(c.radius); data[i++] = c.ticks;
        }
        return data;
    }
}
