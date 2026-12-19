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
    public static final int DOME_TICKS = 450, CURTAIN_TICKS = 360;
    public static final int OPEN_TICKS = 10, FADE_TICKS = 20;

    /** 场景、雷达和视线检测统一按剩余比赛时间缩放，避免动画与遮挡范围脱节。 */
    public static float size(boolean curtain, float remaining) {
        float age = (curtain ? CURTAIN_TICKS : DOME_TICKS) - remaining;
        float t = Math.clamp(Math.min(age/OPEN_TICKS, remaining/FADE_TICKS),0f,1f);
        return t*t*(3-2*t);
    }

    static Shape scaled(Shape shape, float size) {
        if (size >= 1) return shape;
        double inset = (1.0-size)*.5;
        return new Shape(shape.a.lerp(shape.b,inset),shape.b.lerp(shape.a,inset),shape.radius*size);
    }
    public record Shape(Vec3 a, Vec3 b, double radius) {}
    public static final float DOME_HEIGHT = 3.8f, CURTAIN_HEIGHT = 3.3f;
    static final double DOME_RADIUS = 4, CURTAIN_RADIUS = 1.25;
    private final List<Cloud> clouds = new ArrayList<>();
    private static final class Cloud {
        final Shape shape;
        Shape visible;
        int ticks;
        Cloud(Shape shape, int ticks) {
            // 判定使用与客户端一致的 1/16 格坐标，避免远处边缘两端不一致。
            this.shape = new Shape(snap(shape.a), snap(shape.b), shape.radius);
            this.ticks = ticks;
            visible = scaled(this.shape, 0);
        }
        boolean advance() {
            if (--ticks <= 0) return true;
            visible = scaled(shape, size(!shape.a.equals(shape.b),ticks));
            return false;
        }
    }

    private static Vec3 snap(Vec3 v) {
        return new Vec3(pack(v.x)/16.0, pack(v.y)/16.0, pack(v.z)/16.0);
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
        if (!curtain) return new Shape(center, center, DOME_RADIUS);
        double angle = Math.toRadians(yaw);
        Vec3 right = new Vec3(Math.cos(angle), 0, Math.sin(angle)).scale(7);
        if (!p.level().hasChunkAt(BlockPos.containing(center.subtract(right)))
                || !p.level().hasChunkAt(BlockPos.containing(center.add(right)))) return null;
        Vec3 a = clip(p, center, center.subtract(right));
        Vec3 b = clip(p, center, center.add(right));
        return a.distanceToSqr(b) < 4 ? null : new Shape(a, b, CURTAIN_RADIUS);
    }

    boolean place(Player player, Vec3 center, float yaw, boolean curtain) {
        Shape shape = shape(player, center, yaw, curtain);
        if (shape == null) return false;
        clouds.add(new Cloud(shape, curtain ? CURTAIN_TICKS : DOME_TICKS));
        return true;
    }

    /** 地图点选：在选定坐标处寻找最高可站立平台，不受施法者视距限制。 */
    boolean placeMapped(Player player, Vec3 requested, float yaw, boolean curtain, int maxY, int minY) {
        if (!Double.isFinite(requested.x) || !Double.isFinite(requested.z) || !Float.isFinite(yaw)) return false;
        int x = (int)Math.floor(requested.x), z = (int)Math.floor(requested.z);
        ensureColumn(player, x, z, minY);
        int ceiling = Math.min(maxY, minY + 24);
        for (int y = Math.min(ceiling, maxY - 2); y >= minY; y--) {
            BlockPos floorPos = new BlockPos(x, y, z), headPos = floorPos.above(), abovePos = headPos.above();
            if (!player.level().hasChunkAt(floorPos)) continue;
            if (player.level().getBlockState(floorPos).getCollisionShape(player.level(), floorPos).isEmpty()
                    || !player.level().getBlockState(headPos).getCollisionShape(player.level(), headPos).isEmpty()
                    || !player.level().getBlockState(abovePos).getCollisionShape(player.level(), abovePos).isEmpty()) continue;
            Vec3 center = new Vec3(x + .5, y + 2.0, z + .5);
            Shape shape = mappedShape(player, center, yaw, curtain);
            if (shape == null) continue;
            clouds.add(new Cloud(shape, curtain ? CURTAIN_TICKS : DOME_TICKS));
            return true;
        }
        return false;
    }

    /** 地图点选不受视距限制，落点所在区块可能尚未加载，按需同步取该列后再扫描。 */
    private static void ensureColumn(Player player, int x, int z, int y) {
        BlockPos column = new BlockPos(x, y, z);
        if (!player.level().hasChunkAt(column)) player.level().getChunk(x >> 4, z >> 4);
    }

    private static Shape mappedShape(Player p, Vec3 center, float yaw, boolean curtain) {
        BlockPos pos = BlockPos.containing(center);
        if (!p.level().hasChunkAt(pos) || !p.level().getBlockState(pos).getCollisionShape(p.level(), pos).isEmpty()) return null;
        if (!curtain) return new Shape(center, center, DOME_RADIUS);
        double angle = Math.toRadians(yaw);
        Vec3 right = new Vec3(Math.cos(angle), 0, Math.sin(angle)).scale(7);
        ensureColumn(p, pos.getX() - 7, pos.getZ() - 7, pos.getY());
        ensureColumn(p, pos.getX() + 7, pos.getZ() + 7, pos.getY());
        if (!p.level().hasChunkAt(BlockPos.containing(center.subtract(right)))
                || !p.level().hasChunkAt(BlockPos.containing(center.add(right)))) return null;
        Vec3 a = clip(p, center, center.subtract(right));
        Vec3 b = clip(p, center, center.add(right));
        return a.distanceToSqr(b) < 4 ? null : new Shape(a, b, CURTAIN_RADIUS);
    }

    void tick() { clouds.removeIf(Cloud::advance); }
    void clear() { clouds.clear(); }

    /** 烟内起点、终点及相切均遮挡。仅用于视野判定，不改变实体碰撞。 */
    boolean blocksView(Vec3 from, Vec3 to) {
        for (Cloud cloud : clouds) if (intersects(cloud.visible, from, to)) return true;
        return false;
    }

    /** 竖轴缩放为圆截面，求视线段与烟幕水平中轴段之间的最短距离。 */
    static boolean intersects(Shape shape, Vec3 from, Vec3 to) {
        double u = shape.b.x - shape.a.x, v = shape.b.z - shape.a.z;
        double length2 = u*u + v*v;
        double r = shape.radius;
        if (r <= 0) return false;
        double height = length2 == 0 ? DOME_HEIGHT * r / DOME_RADIUS : CURTAIN_HEIGHT * r / CURTAIN_RADIUS;
        if (Math.min(from.y, to.y) > shape.a.y + height || Math.max(from.y, to.y) < shape.a.y - height
                || Math.min(from.x, to.x) > Math.max(shape.a.x, shape.b.x) + r
                || Math.max(from.x, to.x) < Math.min(shape.a.x, shape.b.x) - r
                || Math.min(from.z, to.z) > Math.max(shape.a.z, shape.b.z) + r
                || Math.max(from.z, to.z) < Math.min(shape.a.z, shape.b.z) - r) return false;
        double x = from.x - shape.a.x, y = (from.y - shape.a.y) * r / height, z = from.z - shape.a.z;
        double dx = to.x - from.x, dy = (to.y - from.y) * r / height, dz = to.z - from.z;
        double ray2 = dx*dx + dy*dy + dz*dz;
        double dot = dx*u + dz*v, start = x*u + z*v, along = x*dx + y*dy + z*dz;
        // 先解无限直线，再把最近点裁回线段；平行或零长度时从起点投影即可。
        double det = ray2*length2 - dot*dot;
        double t = det > 1e-12 ? Math.clamp((dot*start - length2*along)/det, 0, 1) : 0;
        double s = length2 == 0 ? 0 : Math.clamp((start + t*dot)/length2, 0, 1);
        if (ray2 > 0 && (s == 0 || s == 1)) t = Math.clamp((s*dot - along)/ray2, 0, 1);
        x += t*dx - s*u;
        y += t*dy;
        z += t*dz - s*v;
        return x*x + y*y + z*z <= r*r + 1e-9;
    }

    // X/Z 取整格基准 + 1/16 格小数。世界边界 × 16 仍在 int 范围内。
    private static int pack(double n) { return (int)Math.round(n * 16); }
    int[] encode() {
        int[] data = new int[clouds.size() * STRIDE];
        int i = 0;
        for (Cloud c : clouds) {
            data[i++] = pack(c.shape.a.x); data[i++] = pack(c.shape.a.y); data[i++] = pack(c.shape.a.z);
            data[i++] = pack(c.shape.b.x); data[i++] = pack(c.shape.b.z);
            data[i++] = pack(c.shape.radius); data[i++] = c.ticks;
        }
        return data;
    }
}
