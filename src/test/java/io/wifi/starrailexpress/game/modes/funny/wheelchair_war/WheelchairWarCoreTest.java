package io.wifi.starrailexpress.game.modes.funny.wheelchair_war;

import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class WheelchairWarCoreTest {

    @Test
    void dimensionsForWeightFloorsOddWeightsToEvenAndBuildsRectangles() {
        assertArrayEquals(new int[]{1, 1}, StashGrid.dimensionsForWeight(1));
        assertArrayEquals(new int[]{2, 1}, StashGrid.dimensionsForWeight(2));
        assertArrayEquals(new int[]{2, 1}, StashGrid.dimensionsForWeight(3));
        assertArrayEquals(new int[]{2, 2}, StashGrid.dimensionsForWeight(4));
        assertArrayEquals(new int[]{2, 2}, StashGrid.dimensionsForWeight(5));
        assertArrayEquals(new int[]{3, 2}, StashGrid.dimensionsForWeight(6));
        assertArrayEquals(new int[]{3, 2}, StashGrid.dimensionsForWeight(7));
        assertArrayEquals(new int[]{4, 2}, StashGrid.dimensionsForWeight(8));
        assertArrayEquals(new int[]{4, 2}, StashGrid.dimensionsForWeight(9));
    }

    @Test
    void stashGridCollisionTransferAndFullRollback() {
        StashGrid warehouse = new StashGrid(4, 4);
        StashGrid backpack = new StashGrid(2, 2);

        StashGridItem a = warehouse.placeAuto("noellesroles:modular_wheelchair", 1, "", 4); // 2x2
        StashGridItem b = warehouse.placeAuto("noellesroles:chair_cannon", 1, "", 3); // 2x1
        assertNotNull(a);
        assertNotNull(b);
        assertEquals(2, warehouse.items().size());

        // 2x2 放入 2x2 背包成功
        assertTrue(warehouse.moveItemTo(a.entryId(), backpack));
        assertEquals(1, warehouse.items().size());
        assertEquals(1, backpack.items().size());

        // 背包已满，迁移第二个物品失败且原子回滚保留在仓库中
        assertFalse(warehouse.moveItemTo(b.entryId(), backpack));
        assertEquals(1, warehouse.items().size());
        assertEquals(1, backpack.items().size());
        assertNotNull(warehouse.find(b.entryId()));

        // JSON 往返序列化保持位置与尺寸
        StashGrid restored = StashGrid.fromJson(warehouse.toJson(), 4, 4);
        assertEquals(1, restored.items().size());
        assertEquals(b.width(), restored.items().getFirst().width());
        assertEquals(b.height(), restored.items().getFirst().height());
    }

    @Test
    void teamAssignmentFollowsPlayerCountBracketsWithoutPadding() {
        assertEquals(1, WheelchairWarTeamManager.teamSizeForPlayerCount(1));
        assertEquals(1, WheelchairWarTeamManager.teamSizeForPlayerCount(8));
        assertEquals(2, WheelchairWarTeamManager.teamSizeForPlayerCount(9));
        assertEquals(2, WheelchairWarTeamManager.teamSizeForPlayerCount(16));
        assertEquals(3, WheelchairWarTeamManager.teamSizeForPlayerCount(17));

        List<UUID> eight = makePlayers(8);
        List<List<UUID>> soloTeams = WheelchairWarTeamManager.assignTeams(eight, new Random(42));
        assertEquals(8, soloTeams.size());
        assertTrue(soloTeams.stream().allMatch(t -> t.size() == 1));

        List<UUID> fifteen = makePlayers(15);
        List<List<UUID>> duoTeams = WheelchairWarTeamManager.assignTeams(fifteen, new Random(42));
        assertEquals(8, duoTeams.size()); // 7 对 + 1 单人不补齐
        assertEquals(1, duoTeams.getLast().size());

        List<UUID> twenty = makePlayers(20);
        List<List<UUID>> trioTeams = WheelchairWarTeamManager.assignTeams(twenty, new Random(42));
        assertEquals(7, trioTeams.size()); // 6*3 + 2 不补齐
        assertEquals(2, trioTeams.getLast().size());
    }

    @Test
    void proceduralMazeEnforcesOuterBarrierAndGeneratesAllRegionsAndRuins() {
        ProceduralMazeGenerator.GeneratedMaze maze = ProceduralMazeGenerator.generate(new Random(123456L));

        // 1. 最外层 6 个面必须全为 BARRIER
        for (int x = 0; x < maze.sizeX; x++) {
            for (int y = 0; y < maze.sizeY; y++) {
                for (int z = 0; z < maze.sizeZ; z++) {
                    boolean onBoundary = x == 0 || x == maze.sizeX - 1
                            || y == 0 || y == maze.sizeY - 1
                            || z == 0 || z == maze.sizeZ - 1;
                    if (onBoundary) {
                        assertEquals(ProceduralMazeGenerator.CellType.BARRIER, maze.get(x, y, z),
                                "Boundary cell must be BARRIER at " + x + "," + y + "," + z);
                    }
                }
            }
        }

        // 2. 遗迹普通箱子、保险箱、出生点与撤离点均严格位于屏障内部且数量有效
        assertFalse(maze.normalChests.isEmpty(), "Should generate ruin normal chests");
        assertFalse(maze.vaults.isEmpty(), "Should generate ruin vaults");
        assertFalse(maze.spawnPoints.isEmpty(), "Should generate spawn points");
        assertFalse(maze.extractionPoints.isEmpty(), "Should generate extraction points");
        for (var chest : maze.normalChests) {
            assertEquals(ProceduralMazeGenerator.CellType.CHEST, maze.get(chest.x(), chest.y(), chest.z()));
        }
        for (var vault : maze.vaults) {
            assertEquals(ProceduralMazeGenerator.CellType.VAULT, maze.get(vault.x(), vault.y(), vault.z()));
        }

        // 3. 确认生成了可走动的空气通道以及子区域记录
        assertFalse(maze.regions.isEmpty());
        int airCount = 0;
        for (int x = 1; x < maze.sizeX - 1; x++) {
            for (int y = 1; y < maze.sizeY - 1; y++) {
                for (int z = 1; z < maze.sizeZ - 1; z++) {
                    if (maze.get(x, y, z) == ProceduralMazeGenerator.CellType.AIR) {
                        airCount++;
                    }
                }
            }
        }
        assertTrue(airCount > 5000, "Maze should carve substantial playable space");
    }

    @Test
    void spawnAndExtractionNodesAreConnectedToTheMazeNetwork() {
        // 旧实现把出生点做成山体里的封闭盒子，四面都是墙，出生即死路；这里逐个种子验证已经打通
        for (long seed : new long[]{1L, 7L, 42L, 123456L, 987654321L}) {
            ProceduralMazeGenerator.GeneratedMaze maze = ProceduralMazeGenerator.generate(new Random(seed));
            boolean[] network = floodFillFromMainCorridor(maze);

            for (var spawn : maze.spawnPoints) {
                assertTrue(walkable(maze, spawn.x(), spawn.y(), spawn.z()),
                        "seed=" + seed + " 出生点必须可站立：" + spawn);
                assertTrue(network[maze.index(spawn.x(), spawn.y(), spawn.z())],
                        "seed=" + seed + " 出生点必须与主迷宫连通，不能是四面墙死路：" + spawn);
                int open = 0;
                for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    if (walkable(maze, spawn.x() + d[0], spawn.y(), spawn.z() + d[1])) open++;
                }
                assertTrue(open >= 2, "seed=" + seed + " 出生点四周至少两个方向可通行：" + spawn + " open=" + open);
            }
            for (var extraction : maze.extractionPoints) {
                boolean reachable = walkable(maze, extraction.x(), extraction.y(), extraction.z())
                        && network[maze.index(extraction.x(), extraction.y(), extraction.z())];
                for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    int x = extraction.x() + d[0];
                    int z = extraction.z() + d[1];
                    if (walkable(maze, x, extraction.y(), z) && network[maze.index(x, extraction.y(), z)]) {
                        reachable = true;
                    }
                }
                assertTrue(reachable, "seed=" + seed + " 撤离点必须可达：" + extraction);
            }
        }
    }

    /** 与生成器一致的「可站立」判定：脚部与头部两格空气 + 脚下为实心地板。 */
    private static boolean walkable(ProceduralMazeGenerator.GeneratedMaze maze, int x, int y, int z) {
        if (x <= 0 || x >= maze.sizeX - 1 || z <= 0 || z >= maze.sizeZ - 1) return false;
        if (y <= 1 || y + 1 >= maze.sizeY) return false;
        if (maze.get(x, y, z) != ProceduralMazeGenerator.CellType.AIR
                || maze.get(x, y + 1, z) != ProceduralMazeGenerator.CellType.AIR) return false;
        var floor = maze.get(x, y - 1, z);
        return floor == ProceduralMazeGenerator.CellType.FLOOR
                || floor == ProceduralMazeGenerator.CellType.RUIN_FLOOR
                || floor == ProceduralMazeGenerator.CellType.EXTRACTION_BASE;
    }

    /** 从十字干道上的任意可站立格做 6 邻域洪水填充，得到「主迷宫网络」。 */
    private static boolean[] floodFillFromMainCorridor(ProceduralMazeGenerator.GeneratedMaze maze) {
        boolean[] visited = new boolean[maze.sizeX * maze.sizeY * maze.sizeZ];
        int seed = -1;
        for (int x = 3; x <= maze.sizeX - 4 && seed < 0; x++) {
            if (walkable(maze, x, 2, maze.sizeZ / 2)) seed = maze.index(x, 2, maze.sizeZ / 2);
        }
        assertTrue(seed >= 0, "十字干道必须存在可站立格");
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        visited[seed] = true;
        queue.add(seed);
        int[][] dirs = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        while (!queue.isEmpty()) {
            int idx = queue.poll();
            int x = idx % maze.sizeX;
            int rest = idx / maze.sizeX;
            int z = rest % maze.sizeZ;
            int y = rest / maze.sizeZ;
            for (int[] d : dirs) {
                int nx = x + d[0];
                int ny = y + d[1];
                int nz = z + d[2];
                if (!walkable(maze, nx, ny, nz)) continue;
                int nidx = maze.index(nx, ny, nz);
                if (visited[nidx]) continue;
                visited[nidx] = true;
                queue.add(nidx);
            }
        }
        return visited;
    }

    private static List<UUID> makePlayers(int count) {
        List<UUID> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            list.add(new UUID(0, i + 1));
        }
        return list;
    }
}
