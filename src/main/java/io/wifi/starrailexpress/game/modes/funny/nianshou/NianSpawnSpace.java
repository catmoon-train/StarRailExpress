package io.wifi.starrailexpress.game.modes.funny.nianshou;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 候选、落地和救援共用的站立与通路判定。坐标始终是脚点，不能用普通玩家的窄碰撞箱代替。 */
final class NianSpawnSpace {
    private static final double EPS = 1.0E-7, STEP = .6;
    private static final int[][] DIRECTIONS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final int EXIT = 4;

    interface Floor {
        /** 方块本地坐标的碰撞面；未加载、危险或禁站列返回空集合。 */
        List<AABB> shapes(int x, int y, int z);
        /** 包括世界边界、扫过的危险格及方块实际碰撞。 */
        boolean clear(AABB body);
    }

    private final Floor floor;
    private final AABB play;
    private final double radius, height;
    private final List<AABB> occupied;

    NianSpawnSpace(Floor floor, AABB play, double width, double height, List<AABB> occupied) {
        this(floor, play, occupied, Math.max(.625, width / 2), Math.max(1.8, height));
    }

    private NianSpawnSpace(Floor floor, AABB play, List<AABB> occupied, double radius, double height) {
        this.floor = floor;
        this.play = play;
        this.radius = radius;
        this.height = height;
        this.occupied = occupied;
    }

    /** 烟花沿讨伐者可步行的路线投放，复用同一套地板、禁区、半砖和扫掠判定。 */
    static Vec3 supplySite(Floor floor, AABB play, Vec3 start, int dx, int dz) {
        var path = new NianSpawnSpace(floor, play, List.of(), .30, 1.8);
        Vec3 last = start;
        int steps = Math.max(Math.abs(dx), Math.abs(dz));
        for (int i = 1; i <= steps; i++) {
            double x = Math.floor(start.x + dx * (double) i / steps) + .5;
            double z = Math.floor(start.z + dz * (double) i / steps) + .5;
            Vec3 next = path.standing(new Vec3(x, last.y, z), true);
            if (next == null || !path.sweep(last, next)) break;
            last = next;
        }
        return start.distanceToSqr(last) < 6.25 ? null : last;
    }

    AABB body(Vec3 p) {
        return new AABB(p.x - radius, p.y, p.z - radius, p.x + radius, p.y + height, p.z + radius);
    }

    private boolean clear(AABB box) {
        if (play == null || !(box.minX >= play.minX && box.minY >= play.minY && box.minZ >= play.minZ
                && box.maxX <= play.maxX && box.maxY <= play.maxY && box.maxZ <= play.maxZ)) return false;
        for (AABB other : occupied) if (box.intersects(other)) return false;
        return floor.clear(box);
    }

    /** 初次寻点只沿锚点所在层找真实碰撞面。复核则不纠偏，脚下被拆就废弃原点。 */
    Vec3 find(Vec3 hint) {
        Vec3 feet = standing(hint, true);
        return feet != null && exit(feet) ? feet : null;
    }

    boolean valid(Vec3 feet) {
        if (feet == null) return false;
        AABB box = body(feet);
        return clear(box) && supported(box, true) && exit(feet);
    }

    private Vec3 standing(Vec3 hint, boolean landing) {
        int x = (int) Math.floor(hint.x), z = (int) Math.floor(hint.z);
        Vec3 closest = null;
        double best = STEP + EPS;
        for (int by = (int) Math.floor(hint.y + STEP); by >= Math.floor(hint.y - STEP) - 1; by--) {
            for (AABB shape : floor.shapes(x, by, z)) {
                double y = by + shape.maxY, delta = Math.abs(hint.y - y);
                if (shape.maxY > 1 || delta >= best || hint.x - x < shape.minX || hint.x - x > shape.maxX
                        || hint.z - z < shape.minZ || hint.z - z > shape.maxZ) continue;
                Vec3 pos = new Vec3(hint.x, y, hint.z);
                AABB box = body(pos);
                if (clear(box) && supported(box, landing)) {
                    if (delta < EPS) return pos;
                    best = delta;
                    closest = pos;
                }
            }
        }
        return closest;
    }

    /** 落点要求整个脚印由同高的实际顶面托住。行走允许踩半砖台阶，但周边不能悬空。 */
    private boolean supported(AABB box, boolean landing) {
        int top = (int) Math.floor(box.minY - EPS);
        for (int x = (int) Math.floor(box.minX + EPS); x < box.maxX - EPS; x++) {
            for (int z = (int) Math.floor(box.minZ + EPS); z < box.maxZ - EPS; z++) {
                boolean ok = false;
                for (int y = top; !ok && y >= top - (landing ? 0 : 1); y--) {
                    for (AABB s : floor.shapes(x, y, z)) {
                        double gap = box.minY - (s.maxY + y);
                        if (s.maxY <= 1 && gap >= -EPS && gap <= (landing ? EPS : STEP + EPS)
                                && s.minX <= Math.max(0, box.minX - x) + EPS && s.maxX >= Math.min(1, box.maxX - x) - EPS
                                && s.minZ <= Math.max(0, box.minZ - z) + EPS && s.maxZ >= Math.min(1, box.maxZ - z) - EPS) {
                            ok = true;
                            break;
                        }
                    }
                }
                if (!ok) return false;
            }
        }
        return true;
    }

    /** 先升后移或先移后降；只查两个端点会漏掉台阶前沿的低顶。 */
    private boolean sweep(Vec3 from, Vec3 to) {
        Vec3 low = from.y <= to.y ? from : to, high = low == from ? to : from;
        double rise = high.y - low.y;
        return (rise < EPS || clear(body(low).expandTowards(0, rise, 0)))
                && clear(body(high).expandTowards(low.x - high.x, 0, low.z - high.z));
    }

    /** 仅出战时查房。按玩家可走的同层格找房界，忽略人员占位，开着的门也不跨越。 */
    static Set<BlockPos> roomFloor(Floor floor, AABB play, Vec3 feet, int radius) {
        var path = new NianSpawnSpace(floor, play, List.of(), .30, 1.8);
        var origin = BlockPos.containing(feet);
        var start = path.standing(new Vec3(origin.getX() + .5, feet.y, origin.getZ() + .5), false);
        if (start == null) return Set.of();
        var todo = new ArrayDeque<Vec3>();
        var reached = new HashSet<BlockPos>();
        todo.add(start);
        reached.add(BlockPos.containing(start));
        while (!todo.isEmpty()) {
            var here = todo.removeFirst();
            for (int[] d : DIRECTIONS) {
                var hint = here.add(d[0], 0, d[1]);
                if (Math.abs(hint.x - start.x) > radius || Math.abs(hint.z - start.z) > radius
                        || reached.contains(BlockPos.containing(hint))) continue;
                var next = path.standing(hint, false);
                if (next != null && Math.abs(next.y - feet.y) <= 1.1 && path.sweep(here, next)
                        && reached.add(BlockPos.containing(next))) todo.addLast(next);
            }
        }
        return reached;
    }

    /** 四方向可转弯，必须真正走出四格而非在小房间中绕四步。最多扩展 7×7 个内部格。 */
    private boolean exit(Vec3 start) {
        var todo = new ArrayDeque<Vec3>();
        var visited = new HashSet<Integer>();
        todo.add(start);
        visited.add(0);
        while (!todo.isEmpty()) {
            Vec3 here = todo.removeFirst();
            for (int[] d : DIRECTIONS) {
                Vec3 hint = here.add(d[0], 0, d[1]);
                int dx = (int) (hint.x - start.x), dz = (int) (hint.z - start.z);
                int key = dx * (2 * EXIT + 1) + dz;
                if (visited.contains(key)) continue;
                Vec3 next = standing(hint, false);
                if (next == null || Math.abs(next.y - start.y) > 1.1 || !sweep(here, next)) continue;
                if (Math.max(Math.abs(dx), Math.abs(dz)) >= EXIT) return true;
                if (visited.add(key)) todo.addFirst(next);
            }
        }
        return false;
    }
}
