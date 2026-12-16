package org.agmas.noellesroles.game.modes.breach.map;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.List;

import static org.agmas.noellesroles.game.modes.breach.map.MapZone.*;

/** 只识别与完整蓝图一致的分区（允许平移）。闭幕拓扑在加载时计算一次。 */
final class TerminalDeployment {
    private final BlockPos origin;
    private final boolean legacy;
    private final int[] cells = new int[105 * 113];

    static TerminalDeployment from(List<MapZone> zones) {
        BlockPos origin = zones.getFirst().min();
        if (LegacyTerminal.Version.FIVE_LANES.matchesLayout(zones)) return new TerminalDeployment(origin, zones, true);
        try {
            if (!zones.equals(AuroraTerminal.zones(origin))) return null;
        } catch (IOException unavailable) {
            return null;
        }
        return new TerminalDeployment(origin, zones, false);
    }

    private TerminalDeployment(BlockPos origin, List<MapZone> zones, boolean legacy) {
        this.legacy = legacy;
        this.origin = origin;
        for (MapZone zone : zones) {
            if (zone.type() != WALL && zone.type() != CURTAIN) continue;
            for (int z = zone.min().getZ(); z <= zone.max().getZ(); z++) {
                for (int x = zone.min().getX(); x <= zone.max().getX(); x++) cells[index(x, z)] = -1;
            }
        }
        for (MapZone zone : zones) {
            if (zone.type() != ATTACK && zone.type() != DEFENSE) continue;
            int start = index(zone.min().getX(), zone.min().getZ());
            if (cells[start] != 0) throw new IllegalArgumentException("部署区未隔离");
            var queue = new ArrayDeque<Integer>();
            queue.add(start);
            cells[start] = zone.type();
            int[] steps = {1, -1, 105, -105};
            // 蓝图的四条边均为实墙，不会跨行或越界。
            while (!queue.isEmpty()) {
                int i = queue.remove();
                for (int step : steps) {
                    if (cells[i+step] != 0) continue;
                    cells[i+step] = zone.type();
                    queue.add(i+step);
                }
            }
        }
    }

    private int index(int x, int z) {
        return (z-origin.getZ())*105+x-origin.getX();
    }

    boolean contains(boolean attack, Vec3 p) {
        double x = p.x-origin.getX(), z = p.z-origin.getZ(), y = p.y-origin.getY();
        return x >= 0 && x < 105 && z >= 0 && z < 113 && y >= 1 && y < 5
                && cells[(int) z*105+(int) x] == (attack ? ATTACK : DEFENSE);
    }

    List<int[]> callouts() {
        int x = origin.getX()+52, z = origin.getZ()+56;
        // 新版两端已封，小路报点包含通向中路和大路的横向门洞，不能延伸到包点或出生厅。
        int near = legacy ? 15 : 10, far = legacy ? 27 : 33;
        int north = z - (legacy ? 9 : 1), south = z + (legacy ? 40 : 22);
        return List.of(new int[]{0, x-51, z-6, x-34, z+40},
                new int[]{1, x-far, north, x-near, south},
                new int[]{2, x-9, z-34, x+9, z+40},
                new int[]{3, x+near, north, x+far, south},
                new int[]{4, x+34, z-6, x+51, z+40});
    }
}
