package io.wifi.starrailexpress.game.modes.funny.wheelchair_war;

import java.util.*;

/**
 * 轮椅大战程序化 3D 迷宫生成器（参考坦克动荡 2D 迷宫并扩展为平铺为主的多子区域 3D 迷宫）。
 */
public final class ProceduralMazeGenerator {
    public static final int DEFAULT_SIZE_X = 96;
    public static final int DEFAULT_SIZE_Y = 22;
    public static final int DEFAULT_SIZE_Z = 96;

    public enum CellType {
        BARRIER,
        AIR,
        WALL,
        FLOOR,
        WATER,
        LAVA,
        RUIN_WALL,
        RUIN_FLOOR,
        CHEST,
        VAULT,
        EXTRACTION_BASE,
        EXTRACTION_BEACON,
        LIGHT
    }

    public enum SubRegionType {
        HOLLOW,
        NARROW_MAZE,
        WIDE_MAZE,
        LIQUID_MAZE
    }

    public record IntPos(int x, int y, int z) {
    }

    public record SubRegionRecord(SubRegionType type, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
    }

    public static final class GeneratedMaze {
        public final int sizeX;
        public final int sizeY;
        public final int sizeZ;
        private final CellType[] cells;
        public final List<IntPos> normalChests = new ArrayList<>();
        public final List<IntPos> vaults = new ArrayList<>();
        public final List<IntPos> spawnPoints = new ArrayList<>();
        public final List<IntPos> extractionPoints = new ArrayList<>();
        public final List<SubRegionRecord> regions = new ArrayList<>();

        GeneratedMaze(int sizeX, int sizeY, int sizeZ) {
            this.sizeX = sizeX;
            this.sizeY = sizeY;
            this.sizeZ = sizeZ;
            this.cells = new CellType[sizeX * sizeY * sizeZ];
            Arrays.fill(this.cells, CellType.WALL);
        }

        public int index(int x, int y, int z) {
            return (y * sizeZ + z) * sizeX + x;
        }

        public CellType get(int x, int y, int z) {
            if (x < 0 || x >= sizeX || y < 0 || y >= sizeY || z < 0 || z >= sizeZ) {
                return CellType.BARRIER;
            }
            return cells[index(x, y, z)];
        }

        void setInterior(int x, int y, int z, CellType type) {
            if (x <= 0 || x >= sizeX - 1 || y <= 0 || y >= sizeY - 1 || z <= 0 || z >= sizeZ - 1) {
                return;
            }
            cells[index(x, y, z)] = type;
        }

        void setRaw(int x, int y, int z, CellType type) {
            if (x < 0 || x >= sizeX || y < 0 || y >= sizeY || z < 0 || z >= sizeZ) {
                return;
            }
            cells[index(x, y, z)] = type;
        }
    }

    private ProceduralMazeGenerator() {
    }

    public static GeneratedMaze generate(Random random) {
        return generate(DEFAULT_SIZE_X, DEFAULT_SIZE_Y, DEFAULT_SIZE_Z, random);
    }

    public static GeneratedMaze generate(int sizeX, int sizeY, int sizeZ, Random random) {
        GeneratedMaze maze = new GeneratedMaze(sizeX, sizeY, sizeZ);

        // 基础地面（y = 1）先铺设实心底板，上层默认是 WALL，由后续子立方体区域雕刻连通
        for (int x = 1; x < sizeX - 1; x++) {
            for (int z = 1; z < sizeZ - 1; z++) {
                maze.setInterior(x, 1, z, CellType.FLOOR);
            }
        }

        // 1. 生成多个可重叠的子立方体区域（平铺为主，没有固定层数）
        int regionCount = 20 + random.nextInt(7);
        for (int i = 0; i < regionCount; i++) {
            SubRegionType type = pickRegionType(random);
            int baseY = pickBaseY(sizeY, random);
            switch (type) {
                case HOLLOW -> generateHollowRegion(maze, random, baseY);
                case WIDE_MAZE -> generateMazeRegion(maze, random, baseY, 8 + random.nextInt(6), 2, false, SubRegionType.WIDE_MAZE);
                case NARROW_MAZE -> generateMazeRegion(maze, random, baseY, 3 + random.nextInt(6), 1 + random.nextInt(2), false, SubRegionType.NARROW_MAZE);
                case LIQUID_MAZE -> {
                    boolean narrow = random.nextDouble() < 0.25;
                    int corridorW = narrow ? (3 + random.nextInt(6)) : (8 + random.nextInt(6));
                    int wallW = narrow ? (1 + random.nextInt(2)) : 2;
                    generateMazeRegion(maze, random, baseY, corridorW, wallW, true, SubRegionType.LIQUID_MAZE);
                }
            }
        }

        // 打通主环路走廊，确保整张迷宫具备高度连通性（平铺干道）
        carveConnectingCorridors(maze, random);

        // 2. 生成若干遗迹区域并放置普通箱子/保险箱
        generateRuins(maze, random);

        // 3. 布置安全出生点与撤离点
        generateSpawnsAndExtractions(maze, random);

        // 4. 最外层强制覆盖完整屏障立方体（截断任何触及边界的生成物）
        enforceOuterBarrier(maze);
        filterPositionsInsideBarrier(maze);

        return maze;
    }

    private static SubRegionType pickRegionType(Random random) {
        double r = random.nextDouble();
        if (r < 0.28) return SubRegionType.HOLLOW;      // 空心区域
        if (r < 0.68) return SubRegionType.WIDE_MAZE;   // 宽迷宫区域
        if (r < 0.80) return SubRegionType.NARROW_MAZE; // 窄迷宫区域（概率较低）
        return SubRegionType.LIQUID_MAZE;               // 液体迷宫区域
    }

    private static int pickBaseY(int sizeY, Random random) {
        double r = random.nextDouble();
        int maxBase = Math.max(1, sizeY - 8);
        if (r < 0.65) return 1;
        if (r < 0.90) return Math.min(maxBase, 2 + random.nextInt(3));
        return Math.min(maxBase, 5 + random.nextInt(3));
    }

    private static void generateHollowRegion(GeneratedMaze maze, Random random, int baseY) {
        int w = 15 + random.nextInt(21); // 15~35
        int d = 15 + random.nextInt(21); // 15~35
        int h = 6 + random.nextInt(6);
        int minX = 1 + random.nextInt(Math.max(1, maze.sizeX - 10));
        int minZ = 1 + random.nextInt(Math.max(1, maze.sizeZ - 10));
        int maxX = Math.min(maze.sizeX - 2, minX + w - 1);
        int maxZ = Math.min(maze.sizeZ - 2, minZ + d - 1);
        int maxY = Math.min(maze.sizeY - 2, baseY + h);

        carveBoxWithFloor(maze, minX, baseY, minZ, maxX, maxY, maxZ, CellType.FLOOR);
        placeCornerLights(maze, minX, maxY, minZ, maxX, maxZ);
        maze.regions.add(new SubRegionRecord(SubRegionType.HOLLOW, minX, baseY, minZ, maxX, maxY, maxZ));
    }

    private static void generateMazeRegion(GeneratedMaze maze, Random random, int baseY,
                                           int corridorWidth, int wallThickness, boolean liquid, SubRegionType type) {
        int regionW = 24 + random.nextInt(24);
        int regionD = 24 + random.nextInt(24);
        int minX = 1 + random.nextInt(Math.max(1, maze.sizeX - 16));
        int minZ = 1 + random.nextInt(Math.max(1, maze.sizeZ - 16));
        int maxX = Math.min(maze.sizeX - 2, minX + regionW - 1);
        int maxZ = Math.min(maze.sizeZ - 2, minZ + regionD - 1);
        int maxY = Math.min(maze.sizeY - 2, baseY + 5 + random.nextInt(3));

        int pitch = corridorWidth + wallThickness;
        int cellsX = Math.max(2, (maxX - minX + 1) / pitch);
        int cellsZ = Math.max(2, (maxZ - minZ + 1) / pitch);

        // 先在区域内部保留实心墙体并铺设底板
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                maze.setInterior(x, baseY, z, CellType.FLOOR);
                for (int y = baseY + 1; y <= maxY; y++) {
                    maze.setInterior(x, y, z, CellType.WALL);
                }
            }
        }

        // 坦克动荡风格 2D 迷宫（随机回溯 + 22% 额外破墙形成战术环路）
        boolean[][] visited = new boolean[cellsX][cellsZ];
        boolean[][] openRight = new boolean[cellsX][cellsZ];
        boolean[][] openDown = new boolean[cellsX][cellsZ];
        Deque<int[]> stack = new ArrayDeque<>();
        visited[0][0] = true;
        stack.push(new int[]{0, 0});

        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!stack.isEmpty()) {
            int[] cur = stack.peek();
            List<int[]> nexts = new ArrayList<>(4);
            for (int[] dir : dirs) {
                int nx = cur[0] + dir[0];
                int nz = cur[1] + dir[1];
                if (nx >= 0 && nx < cellsX && nz >= 0 && nz < cellsZ && !visited[nx][nz]) {
                    nexts.add(new int[]{nx, nz, dir[0], dir[1]});
                }
            }
            if (nexts.isEmpty()) {
                stack.pop();
            } else {
                int[] pick = nexts.get(random.nextInt(nexts.size()));
                int nx = pick[0], nz = pick[1];
                if (pick[2] == 1) openRight[cur[0]][cur[1]] = true;
                else if (pick[2] == -1) openRight[nx][nz] = true;
                else if (pick[3] == 1) openDown[cur[0]][cur[1]] = true;
                else if (pick[3] == -1) openDown[nx][nz] = true;
                visited[nx][nz] = true;
                stack.push(new int[]{nx, nz});
            }
        }

        // 额外打通部分墙体减少死胡同
        for (int cx = 0; cx < cellsX; cx++) {
            for (int cz = 0; cz < cellsZ; cz++) {
                if (cx + 1 < cellsX && random.nextDouble() < 0.22) openRight[cx][cz] = true;
                if (cz + 1 < cellsZ && random.nextDouble() < 0.22) openDown[cx][cz] = true;
            }
        }

        // 将迷宫格子雕刻到 3D 空间
        boolean useLava = liquid && random.nextDouble() < 0.45;
        CellType liquidCell = useLava ? CellType.LAVA : CellType.WATER;
        for (int cx = 0; cx < cellsX; cx++) {
            for (int cz = 0; cz < cellsZ; cz++) {
                int sx = minX + cx * pitch;
                int sz = minZ + cz * pitch;
                int ex = Math.min(maxX, sx + corridorWidth - 1);
                int ez = Math.min(maxZ, sz + corridorWidth - 1);
                carveBoxWithFloor(maze, sx, baseY, sz, ex, maxY, ez, CellType.FLOOR);
                if (liquid && random.nextDouble() < 0.28 && ex - sx >= 2 && ez - sz >= 2) {
                    int lx0 = sx + 1;
                    int lz0 = sz + 1;
                    int lx1 = Math.max(lx0, ex - 1);
                    int lz1 = Math.max(lz0, ez - 1);
                    for (int lx = lx0; lx <= lx1; lx++) {
                        for (int lz = lz0; lz <= lz1; lz++) {
                            if (baseY > 1) {
                                maze.setInterior(lx, baseY - 1, lz, CellType.FLOOR);
                            }
                            maze.setInterior(lx, baseY, lz, liquidCell);
                        }
                    }
                }
                if (random.nextDouble() < 0.35) {
                    maze.setInterior(sx, maxY, sz, CellType.LIGHT);
                }
                if (openRight[cx][cz] && cx + 1 < cellsX) {
                    int rx0 = ex + 1;
                    int rx1 = Math.min(maxX, sx + pitch - 1);
                    if (rx0 <= rx1) {
                        carveBoxWithFloor(maze, rx0, baseY, sz, rx1, maxY, ez, CellType.FLOOR);
                    }
                }
                if (openDown[cx][cz] && cz + 1 < cellsZ) {
                    int dz0 = ez + 1;
                    int dz1 = Math.min(maxZ, sz + pitch - 1);
                    if (dz0 <= dz1) {
                        carveBoxWithFloor(maze, sx, baseY, dz0, ex, maxY, dz1, CellType.FLOOR);
                    }
                }
            }
        }
        maze.regions.add(new SubRegionRecord(type, minX, baseY, minZ, maxX, maxY, maxZ));
    }

    private static void carveBoxWithFloor(GeneratedMaze maze, int minX, int baseY, int minZ,
                                          int maxX, int maxY, int maxZ, CellType floorType) {
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                // 若底板高于 y=1，向下补实防止悬空
                for (int fy = 1; fy < baseY; fy++) {
                    if (maze.get(x, fy, z) == CellType.AIR) {
                        maze.setInterior(x, fy, z, CellType.WALL);
                    }
                }
                maze.setInterior(x, baseY, z, floorType);
                for (int y = baseY + 1; y <= maxY; y++) {
                    maze.setInterior(x, y, z, CellType.AIR);
                }
            }
        }
    }

    private static void placeCornerLights(GeneratedMaze maze, int minX, int topY, int minZ, int maxX, int maxZ) {
        maze.setInterior((minX + maxX) / 2, topY, (minZ + maxZ) / 2, CellType.LIGHT);
    }

    private static void carveConnectingCorridors(GeneratedMaze maze, Random random) {
        int midX = maze.sizeX / 2;
        int midZ = maze.sizeZ / 2;
        // 两条横纵十字走廊（宽度 6 格），把重叠度较低的局部子区域串联成可连通战场
        carveBoxWithFloor(maze, 3, 1, midZ - 3, maze.sizeX - 4, 6, midZ + 3, CellType.FLOOR);
        carveBoxWithFloor(maze, midX - 3, 1, 3, midX + 3, 6, maze.sizeZ - 4, CellType.FLOOR);
        for (int p = 8; p < maze.sizeX - 8; p += 16) {
            maze.setInterior(p, 6, midZ, CellType.LIGHT);
            maze.setInterior(midX, 6, p, CellType.LIGHT);
        }
    }

    private static void generateRuins(GeneratedMaze maze, Random random) {
        int[][] anchors = {
                {maze.sizeX / 4, maze.sizeZ / 4},
                {maze.sizeX * 3 / 4, maze.sizeZ / 4},
                {maze.sizeX / 4, maze.sizeZ * 3 / 4},
                {maze.sizeX * 3 / 4, maze.sizeZ * 3 / 4},
                {maze.sizeX / 2, maze.sizeZ / 2}
        };
        for (int[] anchor : anchors) {
            int cx = Math.max(8, Math.min(maze.sizeX - 9, anchor[0] + random.nextInt(7) - 3));
            int cz = Math.max(8, Math.min(maze.sizeZ - 9, anchor[1] + random.nextInt(7) - 3));
            int r = 5;
            int minX = cx - r, maxX = cx + r;
            int minZ = cz - r, maxZ = cz + r;
            int topY = Math.min(maze.sizeY - 2, 7);

            carveBoxWithFloor(maze, minX, 1, minZ, maxX, topY, maxZ, CellType.RUIN_FLOOR);
            // 遗迹残墙（四面中部留 3 格宽入口方便轮椅驶入）
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    boolean border = x == minX || x == maxX || z == minZ || z == maxZ;
                    boolean gate = Math.abs(x - cx) <= 1 || Math.abs(z - cz) <= 1;
                    if (border && !gate) {
                        int wallH = 3 + random.nextInt(3);
                        for (int y = 2; y <= Math.min(topY, 1 + wallH); y++) {
                            maze.setInterior(x, y, z, CellType.RUIN_WALL);
                        }
                    }
                }
            }
            maze.setInterior(cx, topY, cz, CellType.LIGHT);

            // 放置保险箱（中心）和 2 个普通箱子
            maze.setInterior(cx, 2, cz, CellType.VAULT);
            maze.vaults.add(new IntPos(cx, 2, cz));

            IntPos chest1 = new IntPos(cx - 2, 2, cz + 2);
            IntPos chest2 = new IntPos(cx + 2, 2, cz - 2);
            maze.setInterior(chest1.x(), chest1.y(), chest1.z(), CellType.CHEST);
            maze.setInterior(chest2.x(), chest2.y(), chest2.z(), CellType.CHEST);
            maze.normalChests.add(chest1);
            maze.normalChests.add(chest2);
        }
    }

    private static void generateSpawnsAndExtractions(GeneratedMaze maze, Random random) {
        int[][] spawnAnchors = {
                {8, 8},
                {maze.sizeX - 9, 8},
                {8, maze.sizeZ - 9},
                {maze.sizeX - 9, maze.sizeZ - 9},
                {maze.sizeX / 2, 8},
                {maze.sizeX / 2, maze.sizeZ - 9},
                {8, maze.sizeZ / 2},
                {maze.sizeX - 9, maze.sizeZ / 2}
        };
        for (int[] anchor : spawnAnchors) {
            int sx = anchor[0];
            int sz = anchor[1];
            carveBoxWithFloor(maze, sx - 2, 1, sz - 2, sx + 2, 6, sz + 2, CellType.FLOOR);
            maze.setInterior(sx, 6, sz, CellType.LIGHT);
            maze.spawnPoints.add(new IntPos(sx, 2, sz));
        }

        // 2 个撤离点（偏离出生角，位于中轴对称位置）
        int[][] extractAnchors = {
                {maze.sizeX / 2 - 14, maze.sizeZ / 2},
                {maze.sizeX / 2 + 14, maze.sizeZ / 2}
        };
        for (int[] anchor : extractAnchors) {
            int ex = anchor[0];
            int ez = anchor[1];
            carveBoxWithFloor(maze, ex - 2, 1, ez - 2, ex + 2, 7, ez + 2, CellType.EXTRACTION_BASE);
            maze.setInterior(ex, 2, ez, CellType.EXTRACTION_BEACON);
            maze.extractionPoints.add(new IntPos(ex, 2, ez));
        }
    }

    private static void enforceOuterBarrier(GeneratedMaze maze) {
        for (int x = 0; x < maze.sizeX; x++) {
            for (int y = 0; y < maze.sizeY; y++) {
                for (int z = 0; z < maze.sizeZ; z++) {
                    if (x == 0 || x == maze.sizeX - 1
                            || y == 0 || y == maze.sizeY - 1
                            || z == 0 || z == maze.sizeZ - 1) {
                        maze.setRaw(x, y, z, CellType.BARRIER);
                    }
                }
            }
        }
    }

    private static void filterPositionsInsideBarrier(GeneratedMaze maze) {
        maze.normalChests.removeIf(p -> !isInterior(maze, p));
        maze.vaults.removeIf(p -> !isInterior(maze, p));
        maze.spawnPoints.removeIf(p -> !isInterior(maze, p));
        maze.extractionPoints.removeIf(p -> !isInterior(maze, p));
    }

    private static boolean isInterior(GeneratedMaze maze, IntPos p) {
        return p.x() > 0 && p.x() < maze.sizeX - 1
                && p.y() > 0 && p.y() < maze.sizeY - 1
                && p.z() > 0 && p.z() < maze.sizeZ - 1;
    }
}
