package org.agmas.noellesroles.game.modes.breach;

import net.minecraft.world.entity.player.Player;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** 局内烟幕与角色的持续技能分别计时。网络端点使用方块坐标，避免大坐标下浮点精度损失。 */
public final class SmokeFields {
    public static final int STRIDE = 7;
    public static final int RANGE = 80, AIM_TICKS = 20 * 20;
    public record Shape(Vec3 a, Vec3 b, double radius) {}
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

    private static Vec3 clip(Player player, Vec3 from, Vec3 to) {
        return player.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player)).getLocation();
    }

    /** 相机所在位置即烟幕中心；两端按同一套规则裁剪，供客户端预览与服务端确认。 */
    public static Shape shape(Player p, Vec3 center, float yaw, boolean curtain) {
        if (!Float.isFinite(yaw) || !(p.getEyePosition().distanceToSqr(center) <= RANGE * RANGE)) return null;
        BlockPos pos = BlockPos.containing(center);
        if (!p.level().hasChunkAt(pos) || !p.level().getBlockState(pos).getCollisionShape(p.level(), pos).isEmpty()) return null;
        if (!curtain) return new Shape(center, center, 4);
        double angle = Math.toRadians(yaw);
        Vec3 right = new Vec3(Math.cos(angle), 0, Math.sin(angle)).scale(7);
        Vec3 a = clip(p, center, center.subtract(right));
        Vec3 b = clip(p, center, center.add(right));
        return a.distanceToSqr(b) < 4 ? null : new Shape(a, b, 1.25);
    }

    boolean place(Player player, Vec3 center, float yaw, boolean curtain) {
        Shape shape = shape(player, center, yaw, curtain);
        if (shape == null) return false;
        clouds.add(new Cloud(shape.a, shape.b, shape.radius, curtain ? 180 : 240));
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
