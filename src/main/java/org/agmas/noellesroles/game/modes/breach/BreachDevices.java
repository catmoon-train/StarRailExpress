package org.agmas.noellesroles.game.modes.breach;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/** 局内可布设装置：哨位绊索/传感、拦截屏障和持续疗愈场。两端共用记录编码，判定只在服务端。 */
public final class BreachDevices {
    public enum Kind { TETHER, SENSOR, BARRIER, WARD, HEAL }

    public static final int TETHER_LIFE = 700, SENSOR_LIFE = 500, SENSOR_RADIUS = 8, SENSOR_REFRESH = 45;
    public static final int BARRIER_LIFE = 360, WARD_LIFE = 300, HEAL_LIFE = 160;
    static final int MAX_ACTIVE = 32;
    public static final double BARRIER_HEIGHT = 3.1, WARD_HEIGHT = 3, WARD_RANGE = 5.5;

    public static final class Device {
        public final int id, team;
        public final Kind kind;
        public final UUID owner;
        public final Vec3 a, b;
        public int life, cooldown;
        Runnable cleanup = () -> {};

        Device(int id, Kind kind, int team, UUID owner, Vec3 a, Vec3 b, int life) {
            this.id = id; this.kind = kind; this.team = team; this.owner = owner;
            this.a = a; this.b = b; this.life = life;
        }
        public double height() {
            return kind == Kind.WARD ? WARD_HEIGHT : kind == Kind.BARRIER ? BARRIER_HEIGHT : 0;
        }
        public double radius() {
            return kind == Kind.SENSOR ? SENSOR_RADIUS : kind == Kind.HEAL ? 5 : kind == Kind.WARD ? WARD_RANGE : 0;
        }
        public Vec3 center() { return a.add(b).scale(.5); }
        public Vec3 midpoint() { return center(); }
    }

    private final List<Device> active = new ArrayList<>();
    private int nextId;

    public void clear() { removeIf(d -> true); nextId = 0; }
    private void removeIf(java.util.function.Predicate<Device> match) {
        active.removeIf(d -> {
            if (!match.test(d)) return false;
            d.cleanup.run();
            return true;
        });
    }
    public List<Device> active() { return active; }
    public boolean isEmpty() { return active.isEmpty(); }

    public Device add(Kind kind, int team, UUID owner, Vec3 a, Vec3 b, int life) {
        Device device = new Device(++nextId, kind, team, owner, a, b, life);
        if (active.size() < MAX_ACTIVE) active.add(device);
        return device;
    }

    public void removeOwner(UUID owner) {
        removeIf(d -> d.owner.equals(owner));
    }

    public void removeEnemyInRange(int team, Vec3 center, double radius) {
        double r2 = radius * radius;
        removeIf(d -> d.team != team && (d.a.distanceToSqr(center) <= r2 || d.b.distanceToSqr(center) <= r2));
    }

    public void expireDead() { removeIf(d -> d.life <= 0); }

    /** 每刻递减寿命与冷却；到期屏障和疗愈场在回合内自然消失，不复用世界任务。 */
    public void tick() {
        for (Iterator<Device> it = active.iterator(); it.hasNext(); ) {
            Device d = it.next();
            if (d.cooldown > 0) d.cooldown--;
            if (--d.life <= 0) {
                d.cleanup.run();
                it.remove();
            }
        }
    }

    /** 水平到线段距离（格）。 */
    public static double distanceToSegmentXZ(Vec3 p, Vec3 a, Vec3 b) {
        double dx = b.x-a.x, dz = b.z-a.z, length2 = dx*dx + dz*dz;
        double t = length2 < 1e-9 ? 0 : Math.clamp(((p.x-a.x)*dx + (p.z-a.z)*dz) / length2, 0, 1);
        double x = p.x - (a.x + dx*t), z = p.z - (a.z + dz*t);
        return Math.sqrt(x*x + z*z);
    }

    /** 敌人弹丸撞到屏障表面时返回最早距离，否则返回 +∞。友方不受阻。 */
    public double hitBarrier(Vec3 origin, Vec3 dir, double max, int shooterTeam) {
        double best = Double.POSITIVE_INFINITY;
        for (Device d : active) {
            // 圣障由真实方块截断射线，只有钢索屏障需要额外求交。
            if (d.kind != Kind.BARRIER || d.team == shooterTeam) continue;
            double ux = d.b.x-d.a.x, uz = d.b.z-d.a.z;
            double denom = dir.x*uz - dir.z*ux;
            if (Math.abs(denom) < 1e-7) continue;
            double ox = origin.x-d.a.x, oz = origin.z-d.a.z;
            double t = (oz*ux - ox*uz) / denom;
            double s = (oz*dir.x - ox*dir.z) / denom;
            if (t <= 1e-5 || t >= max || t >= best || s < 0 || s > 1) continue;
            double y = origin.y + dir.y*t;
            if (y < Math.min(d.a.y, d.b.y) - .1 || y > d.a.y + d.height()) continue;
            best = t;
        }
        return best;
    }

    public ListTag write() {
        ListTag list = new ListTag();
        for (Device d : active) {
            CompoundTag tag = new CompoundTag();
            tag.putInt("k", d.kind.ordinal());
            tag.putInt("t", d.team);
            tag.putDouble("ax", d.a.x); tag.putDouble("ay", d.a.y); tag.putDouble("az", d.a.z);
            tag.putDouble("bx", d.b.x); tag.putDouble("by", d.b.y); tag.putDouble("bz", d.b.z);
            tag.putInt("l", d.life);
            queryCooldown(tag, d.cooldown);
            list.add(tag);
        }
        return list;
    }

    /** 客户端只读视图；服务端写入冷却时间但不含身份与追踪数据。 */
    public record View(Kind kind, int team, Vec3 a, Vec3 b, int life, int cooldown) {
        public double height() {
            return kind == Kind.WARD ? WARD_HEIGHT : kind == Kind.BARRIER ? BARRIER_HEIGHT : 0;
        }
        public double radius() {
            return kind == Kind.SENSOR ? SENSOR_RADIUS : kind == Kind.HEAL ? 5 : kind == Kind.WARD ? WARD_RANGE : 0;
        }
    }
    private static void queryCooldown(CompoundTag tag, int cooldown) { tag.putInt("c", cooldown); }

    public static List<View> read(CompoundTag state) {
        ListTag list = state.getList("devices", Tag.TAG_COMPOUND);
        if (list.isEmpty()) return List.of();
        List<View> views = new ArrayList<>(list.size());
        Kind[] kinds = Kind.values();
        for (int i=0; i<list.size(); i++) {
            CompoundTag tag = list.getCompound(i);
            int k = tag.getInt("k");
            if (k < 0 || k >= kinds.length) continue;
            Vec3 a = new Vec3(tag.getDouble("ax"), tag.getDouble("ay"), tag.getDouble("az"));
            Vec3 b = new Vec3(tag.getDouble("bx"), tag.getDouble("by"), tag.getDouble("bz"));
            if (!Double.isFinite(a.lengthSqr()) || !Double.isFinite(b.lengthSqr())) continue;
            views.add(new View(kinds[k], tag.getInt("t"), a, b, tag.getInt("l"), tag.getInt("c")));
        }
        return views;
    }
}
