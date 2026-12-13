package io.wifi.starrailexpress.jiangnan.gen;
import io.wifi.utils.SreI18n;

import java.util.*;

/** 江南小镇纯逻辑确定性布局规划器（零 Minecraft 注册表依赖，支持 JUnit 5 直接校验）。 */
public final class JiangnanTownPlanner {

    public enum Cell {
        AIR,
        STONE_GROUND,
        COBBLE_STREET,
        FLAGSTONE_PATH,
        WATER,
        WHITE_WALL,
        DARK_TIMBER,
        DARK_ROOF,
        PLANK_FLOOR,
        BRICK_WALL,
        GLASS_PANE,
        LADDER_N,
        LADDER_S,
        STEP_STAIRS_N,
        STEP_STAIRS_S,
        STEP_STAIRS_E,
        STEP_STAIRS_W,
        CURVED_EAVE_N,
        CURVED_EAVE_S,
        CURVED_EAVE_E,
        CURVED_EAVE_W,
        CURVED_EAVE_CORNER,
        PAVILION_ROOF,
        BRIDGE_TRIM_EW,
        BRIDGE_TRIM_NS,
        BRIDGE_PILLAR,
        LATTICE_DOOR_NS,
        LATTICE_DOOR_EW,
        WILLOW,
        BAMBOO,
        TAIHU_ROCK,
        LOTUS_POND,
        BRONZE_BELL,
        TAISHI_CHAIR,
        DRUM_STOOL,
        CULVERT_HATCH_FLOOR,
        PALACE_LANTERN,
        STONE_LANTERN,
        TEA_STOVE,
        DYE_RACK,
        CALLIGRAPHY_DESK,
        WELL_WINCH,
        OPERA_GONG,
        ROOM_DOOR_LOWER,
        ROOM_DOOR_UPPER,
        BED_HEAD,
        BED_FOOT,
        TOILET,
        SPRINKLER,
        FOOD_PLATTER,
        DRINK_PLATTER,
        BRUSH_PLATTER,
        SHEARS_PLATTER,
        LECTERN,
        NOTE_BLOCK,
        EXERCISE_MAT,
        VENDING_LOWER,
        VENDING_UPPER,
        SUPPLY_CRATE,
        MINIGAME_QUEST,
        STOVE_SCENE,
        DUST_SCENE,
        TRANSPORT_START,
        TRANSPORT_END,
        STATUE_SCENE,
        BUSH_SCENE,
        CROP_SCENE,
        BARRIER_WATER_EDGE
    }

    public record RoomSpec(int roomId, int spawnX, int spawnY, int spawnZ,
                           int doorX, int doorY, int doorZ, String facing) {
    }

    public record DoorData(int x, int y, int z, String facing, int roomId) {
    }

    public record PlatterData(int x, int y, int z, String itemKind) {
    }

    public record MinigameData(int x, int y, int z, String minigameId) {
    }

    public record WaypointSpec(String name, int x, int y, int z, int color) {
    }

    public static final class TownPlan {
        public final long seed;
        public final int width = JiangnanWaterwaySpec.WIDTH;
        public final int height = JiangnanWaterwaySpec.HEIGHT;
        public final int depth = JiangnanWaterwaySpec.DEPTH;
        public final Cell[][][] grid;
        public final List<RoomSpec> rooms = new ArrayList<>();
        public final List<DoorData> doors = new ArrayList<>();
        public final List<PlatterData> platters = new ArrayList<>();
        public final List<MinigameData> minigames = new ArrayList<>();
        public final List<int[]> culvertHatches = new ArrayList<>();
        public final List<WaypointSpec> waypoints = new ArrayList<>();
        public int meetingX = 40;
        public int meetingY = JiangnanWaterwaySpec.GROUND_Y + 1;
        public int meetingZ = 40;

        TownPlan(long seed) {
            this.seed = seed;
            this.grid = new Cell[width][height][depth];
            for (int x = 0; x < width; x++) {
                for (int y = 0; y < height; y++) {
                    Arrays.fill(grid[x][y], Cell.AIR);
                }
            }
        }

        public Cell get(int x, int y, int z) {
            if (x < 0 || y < 0 || z < 0 || x >= width || y >= height || z >= depth) {
                return Cell.AIR;
            }
            return grid[x][y][z];
        }

        public void set(int x, int y, int z, Cell cell) {
            if (x < 0 || y < 0 || z < 0 || x >= width || y >= height || z >= depth) {
                return;
            }
            grid[x][y][z] = cell;
        }
    }

    private JiangnanTownPlanner() {
    }

    public static TownPlan generate(long seed) {
        TownPlan plan = new TownPlan(seed);
        Random rng = new Random(seed ^ 0x9E3779B97F4A7C15L);

        buildBaseTerrainAndCanals(plan);
        buildCulvertNetwork(plan);
        buildArchBridges(plan);
        buildCentralAncestralPlaza(plan);

        // 四大坊区 32 间独立钥匙厢房（每坊 8 间）
        int nextRoom = 1;
        // 西北坊（翰林书院学舍 1..8）
        nextRoom = buildRoomCluster(plan, 7, 8, true, nextRoom, rng);
        nextRoom = buildRoomCluster(plan, 7, 28, true, nextRoom, rng);
        // 东北坊（望江茶街客栈 9..16）
        nextRoom = buildRoomCluster(plan, 92, 8, false, nextRoom, rng);
        nextRoom = buildRoomCluster(plan, 92, 28, false, nextRoom, rng);
        // 西南坊（织造染坊民居 17..24）
        nextRoom = buildRoomCluster(plan, 7, 74, true, nextRoom, rng);
        nextRoom = buildRoomCluster(plan, 7, 94, true, nextRoom, rng);
        // 东南坊（曲水园林雅居 25..32）
        nextRoom = buildRoomCluster(plan, 92, 74, false, nextRoom, rng);
        buildRoomCluster(plan, 92, 94, false, nextRoom, rng);

        // 四大地标风貌区
        buildNorthWestAcademy(plan);
        buildNorthEastTeaTower(plan);
        buildSouthWestDyeWorkshop(plan);
        buildSouthEastGarden(plan, rng);

        placeStreetLanterns(plan);
        buildStreetscape(plan);
        registerWaypoints(plan);
        return plan;
    }

    private static void buildBaseTerrainAndCanals(TownPlan plan) {
        int gy = JiangnanWaterwaySpec.GROUND_Y;
        int wy = JiangnanWaterwaySpec.WATER_Y;
        int by = JiangnanWaterwaySpec.BED_Y;
        for (int x = 0; x < plan.width; x++) {
            for (int z = 0; z < plan.depth; z++) {
                boolean border = x < 4 || x >= plan.width - 4 || z < 4 || z >= plan.depth - 4;
                if (x == 0 || z == 0 || x == plan.width - 1 || z == plan.depth - 1) {
                    // 四面连续封边，河床以上包括水下两层；不修改存档的全局世界边界。
                    for (int y = 0; y < plan.height; y++) {
                        plan.set(x, y, z, y <= by ? Cell.STONE_GROUND : Cell.BARRIER_WATER_EDGE);
                    }
                } else if (border || JiangnanWaterwaySpec.isCanal(x, z)) {
                    for (int y = 0; y <= by; y++) {
                        plan.set(x, y, z, Cell.STONE_GROUND);
                    }
                    plan.set(x, by + 1, z, Cell.WATER);
                    plan.set(x, wy, z, Cell.WATER);
                } else {
                    for (int y = 0; y <= gy - 1; y++) {
                        plan.set(x, y, z, Cell.STONE_GROUND);
                    }
                    boolean alongBank = JiangnanWaterwaySpec.isCanal(x - 1, z)
                            || JiangnanWaterwaySpec.isCanal(x + 1, z)
                            || JiangnanWaterwaySpec.isCanal(x, z - 1)
                            || JiangnanWaterwaySpec.isCanal(x, z + 1)
                            || JiangnanWaterwaySpec.isCanal(x - 2, z)
                            || JiangnanWaterwaySpec.isCanal(x + 2, z)
                            || JiangnanWaterwaySpec.isCanal(x, z - 2)
                            || JiangnanWaterwaySpec.isCanal(x, z + 2);
                    plan.set(x, gy, z, alongBank ? Cell.COBBLE_STREET : Cell.STONE_GROUND);
                }
            }
        }

        // 两岸埠头与乌篷船的停靠点对齐。
        int[] landings = {12, 36, 84, 108};
        for (int lz : landings) {
            int cx = JiangnanWaterwaySpec.northSouthCanalCenterX(lz);
            int hw = JiangnanWaterwaySpec.northSouthCanalHalfWidth(lz);
            carveLanding(plan, cx - hw, lz, -1, 0);
            carveLanding(plan, cx + hw, lz, 1, 0);
        }
        for (int lx : landings) {
            int cz = JiangnanWaterwaySpec.eastWestCanalCenterZ(lx);
            int hw = JiangnanWaterwaySpec.eastWestCanalHalfWidth(lx);
            carveLanding(plan, lx, cz - hw, 0, -1);
            carveLanding(plan, lx, cz + hw, 0, 1);
        }
    }

    private static void carveLanding(TownPlan plan, int edgeWaterX, int edgeWaterZ, int outDx, int outDz) {
        int wy = JiangnanWaterwaySpec.WATER_Y;
        for (int w = -1; w <= 1; w++) {
            int wx = edgeWaterX + (outDx == 0 ? w : 0);
            int wz = edgeWaterZ + (outDz == 0 ? w : 0);
            plan.set(wx, wy, wz, Cell.STONE_GROUND);
            plan.set(wx + outDx, wy + 1, wz + outDz, Cell.COBBLE_STREET);
        }
    }

    /** 河床下青砖暗渠网：井字闭合通道 + 8 个井口/水门。 */
    private static void buildCulvertNetwork(TownPlan plan) {
        int fy = JiangnanWaterwaySpec.CULVERT_FLOOR_Y;
        // 两条内街下方的井字暗渠，井口避开厢房屋檐与桥头。
        int west = 29, east = 90;
        int[] lines = {west, east};
        for (int lx : lines) {
            for (int z = west - 1; z <= east + 1; z++) {
                carveCulvertCell(plan, lx, fy, z);
                carveCulvertCell(plan, lx + 1, fy, z);
            }
        }
        for (int lz : lines) {
            for (int x = west - 1; x <= east + 1; x++) {
                carveCulvertCell(plan, x, fy, lz);
                carveCulvertCell(plan, x, fy, lz + 1);
            }
        }
        // 四坊地面枯井盖（4 处）+ 四坊外延水门井口（4 处），共 8 个井口
        int[][] shafts = {
                {west, west}, {east, west}, {west, east}, {east, east},
                {west, 48}, {east, 48}, {48, west}, {48, east}
        };
        for (int[] s : shafts) {
            int sx = s[0], sz = s[1];
            // 竖井直通地面
            for (int y = fy + 1; y <= JiangnanWaterwaySpec.GROUND_Y; y++) {
                plan.set(sx, y, sz, Cell.LADDER_N);
                if (y <= fy + 3) {
                    // 南侧保留砖墙支撑北向梯子，西/北/东向暗渠走廊敞开连通
                    plan.set(sx, y, sz + 1, Cell.BRICK_WALL);
                } else if (y < JiangnanWaterwaySpec.GROUND_Y) {
                    for (int dx = -1; dx <= 1; dx++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            if (dx == 0 && dz == 0) continue;
                            plan.set(sx + dx, y, sz + dz, Cell.BRICK_WALL);
                        }
                    }
                }
            }
            plan.set(sx, JiangnanWaterwaySpec.GROUND_Y + 1, sz, Cell.CULVERT_HATCH_FLOOR);
            plan.culvertHatches.add(new int[]{sx, JiangnanWaterwaySpec.GROUND_Y + 1, sz});
        }
    }

    private static void carveCulvertCell(TownPlan plan, int x, int fy, int z) {
        plan.set(x, fy, z, Cell.BRICK_WALL);
        plan.set(x, fy + 1, z, Cell.AIR);
        plan.set(x, fy + 2, z, Cell.AIR);
        plan.set(x, fy + 3, z, Cell.AIR);
        plan.set(x, fy + 4, z, Cell.BRICK_WALL);
    }

    /** 6 座双曲飞虹石拱桥：跨河 5 格宽，桥下净空 >= 3 格供乌篷船通行。 */
    private static void buildArchBridges(TownPlan plan) {
        int[] nsBridgesZ = {24, 43, 90};
        for (int bz : nsBridgesZ) {
            buildEastWestSpanBridge(plan, bz);
        }
        int[] ewBridgesX = {24, 43, 96};
        for (int bx : ewBridgesX) {
            buildNorthSouthSpanBridge(plan, bx);
        }
    }

    private static void buildEastWestSpanBridge(TownPlan plan, int centerZ) {
        int cx = JiangnanWaterwaySpec.northSouthCanalCenterX(centerZ);
        int halfW = JiangnanWaterwaySpec.northSouthCanalHalfWidth(centerZ) + 3;
        int gy = JiangnanWaterwaySpec.GROUND_Y;
        for (int dx = -halfW; dx <= halfW; dx++) {
            int x = cx + dx;
            double norm = Math.abs(dx) / (double) halfW;
            int lift = norm <= 0.38 ? 3 : (norm <= 0.64 ? 2 : (norm <= 0.88 ? 1 : 0));
            int deckY = gy + lift;
            for (int dz = -2; dz <= 2; dz++) {
                int z = centerZ + dz;
                // 清空桥洞上方，确保桥拱下方水面上方畅通
                for (int y = gy; y <= deckY + 4; y++) {
                    if (y < deckY && JiangnanWaterwaySpec.isCanal(x, z)) {
                        plan.set(x, y, z, Cell.AIR);
                    }
                }
                plan.set(x, deckY, z, Cell.COBBLE_STREET);
                for (int clearY = deckY + 1; clearY <= deckY + 4; clearY++) {
                    plan.set(x, clearY, z, Cell.AIR);
                }
                if (Math.abs(dz) == 2) {
                    plan.set(x, deckY + 1, z, Math.abs(dx) == halfW ? Cell.BRIDGE_PILLAR : Cell.BRIDGE_TRIM_EW);
                }
            }
        }
    }

    private static void buildNorthSouthSpanBridge(TownPlan plan, int centerX) {
        int cz = JiangnanWaterwaySpec.eastWestCanalCenterZ(centerX);
        int halfW = JiangnanWaterwaySpec.eastWestCanalHalfWidth(centerX) + 3;
        int gy = JiangnanWaterwaySpec.GROUND_Y;
        for (int dz = -halfW; dz <= halfW; dz++) {
            int z = cz + dz;
            double norm = Math.abs(dz) / (double) halfW;
            int lift = norm <= 0.38 ? 3 : (norm <= 0.64 ? 2 : (norm <= 0.88 ? 1 : 0));
            int deckY = gy + lift;
            for (int dx = -2; dx <= 2; dx++) {
                int x = centerX + dx;
                for (int y = gy; y <= deckY + 4; y++) {
                    if (y < deckY && JiangnanWaterwaySpec.isCanal(x, z)) {
                        plan.set(x, y, z, Cell.AIR);
                    }
                }
                plan.set(x, deckY, z, Cell.COBBLE_STREET);
                for (int clearY = deckY + 1; clearY <= deckY + 4; clearY++) {
                    plan.set(x, clearY, z, Cell.AIR);
                }
                if (Math.abs(dx) == 2) {
                    plan.set(x, deckY + 1, z, Math.abs(dz) == halfW ? Cell.BRIDGE_PILLAR : Cell.BRIDGE_TRIM_NS);
                }
            }
        }
    }

    /** 中心祠堂议事广场：古钟楼、36 座围坐太师椅/圆鼓凳、临水戏台。 */
    private static void buildCentralAncestralPlaza(TownPlan plan) {
        int gy = JiangnanWaterwaySpec.GROUND_Y;
        int mx = plan.meetingX, mz = plan.meetingZ;
        for (int x = mx - 9; x <= mx + 9; x++) {
            for (int z = mz - 8; z <= mz + 9; z++) {
                if (!JiangnanWaterwaySpec.isCanal(x, z)) {
                    plan.set(x, gy, z, Cell.COBBLE_STREET);
                    for (int y = gy + 1; y <= gy + 12; y++) {
                        plan.set(x, y, z, Cell.AIR);
                    }
                }
            }
        }

        int[][] bellPillars = {{mx - 2, mz - 2}, {mx + 2, mz - 2}, {mx - 2, mz + 2}, {mx + 2, mz + 2}};
        for (int[] p : bellPillars) {
            for (int y = gy + 1; y <= gy + 5; y++) {
                plan.set(p[0], y, p[1], Cell.DARK_TIMBER);
            }
        }
        for (int x = mx - 2; x <= mx + 2; x++) {
            for (int z = mz - 2; z <= mz + 2; z++) {
                plan.set(x, gy + 6, z, Cell.DARK_ROOF);
            }
        }
        plan.set(mx, gy + 7, mz, Cell.PAVILION_ROOF);
        plan.set(mx, gy + 1, mz, Cell.BRONZE_BELL);

        // 围绕古钟对称排布 36 把椅子，避开柱子与过道。
        int placedChairs = 0;
        for (int r = 4; r <= 10 && placedChairs < 36; r += 2) {
            for (int d = -r; d <= r && placedChairs < 36; d += 2) {
                int[][] ringSpots = {
                        {mx + d, mz - r}, {mx + d, mz + r},
                        {mx - r, mz + d}, {mx + r, mz + d}
                };
                for (int[] sp : ringSpots) {
                    if (placedChairs >= 36) break;
                    int cx = sp[0], cz = sp[1];
                    if (JiangnanWaterwaySpec.isCanal(cx, cz)) continue;
                    if (plan.get(cx, gy + 1, cz) != Cell.AIR) continue;
                    plan.set(cx, gy + 1, cz, (placedChairs % 2 == 0) ? Cell.TAISHI_CHAIR : Cell.DRUM_STOOL);
                    placedChairs++;
                }
            }
        }

        // 临水梨园戏台
        for (int x = mx - 9; x <= mx - 4; x++) {
            for (int z = mz + 7; z <= mz + 11; z++) {
                plan.set(x, gy, z, Cell.PLANK_FLOOR);
            }
        }
        plan.set(mx - 8, gy + 1, mz + 9, Cell.OPERA_GONG);
        plan.set(mx - 5, gy + 1, mz + 9, Cell.NOTE_BLOCK);
        plan.set(mx - 7, gy + 1, mz + 11, Cell.PALACE_LANTERN);
    }

    /** 每组院落建筑生成 4 间独立双出口厢房，保证无死胡同且自带钥匙门、床、净房与座椅。 */
    private static int buildRoomCluster(TownPlan plan, int startX, int startZ, boolean westSide, int firstRoomId, Random rng) {
        int gy = JiangnanWaterwaySpec.GROUND_Y;
        int roomId = firstRoomId;
        // 2x2 排布 4 间厢房，中间留 4 格宽公共天井廊道（x + 8..11）
        int[] offsetsX = {0, 12};
        int[] offsetsZ = {0, 9};
        for (int ox : offsetsX) {
            for (int oz : offsetsZ) {
                if (roomId > 32) return roomId;
                int rx = startX + ox;
                int rz = startZ + oz;
                // 厢房外壳 7x6x7
                for (int x = rx; x < rx + 7; x++) {
                    for (int z = rz; z < rz + 7; z++) {
                        plan.set(x, gy, z, Cell.PLANK_FLOOR);
                        for (int y = gy + 1; y <= gy + 4; y++) {
                            boolean wallX = (x == rx || x == rx + 6);
                            boolean wallZ = (z == rz || z == rz + 6);
                            if (wallX && wallZ) {
                                plan.set(x, y, z, Cell.DARK_TIMBER);
                            } else if (wallX || wallZ) {
                                plan.set(x, y, z, y == gy + 4 ? Cell.DARK_TIMBER : Cell.WHITE_WALL);
                            } else {
                                plan.set(x, y, z, Cell.AIR);
                            }
                        }
                        plan.set(x, gy + 5, z, Cell.DARK_ROOF);
                    }
                }
                // 屋檐四周飞檐翘角
                for (int x = rx - 1; x <= rx + 7; x++) {
                    plan.set(x, gy + 5, rz - 1, (x == rx - 1 || x == rx + 7) ? Cell.CURVED_EAVE_CORNER : Cell.CURVED_EAVE_N);
                    plan.set(x, gy + 5, rz + 7, (x == rx - 1 || x == rx + 7) ? Cell.CURVED_EAVE_CORNER : Cell.CURVED_EAVE_S);
                }
                for (int z = rz; z < rz + 7; z++) {
                    plan.set(rx - 1, gy + 5, z, Cell.CURVED_EAVE_W);
                    plan.set(rx + 7, gy + 5, z, Cell.CURVED_EAVE_E);
                }

                // 前门（南侧 z = rz + 6，朝南，带 Room N 钥匙）
                int doorX = rx + 3;
                int doorZ = rz + 6;
                plan.set(doorX, gy + 1, doorZ, Cell.ROOM_DOOR_LOWER);
                plan.set(doorX, gy + 2, doorZ, Cell.ROOM_DOOR_UPPER);
                plan.set(doorX, gy + 3, doorZ, Cell.DARK_TIMBER);
                plan.doors.add(new DoorData(doorX, gy + 1, doorZ, "south", roomId));
                plan.set(doorX - 1, gy + 3, doorZ + 1, Cell.PALACE_LANTERN);

                // 后侧第二逃生口（花窗格扇门，防堵门）
                int backX = rx + 3;
                int backZ = rz;
                plan.set(backX, gy + 1, backZ, Cell.LATTICE_DOOR_NS);
                plan.set(backX, gy + 2, backZ, Cell.LATTICE_DOOR_NS);

                // 室内雕花床（东侧贴墙，足朝西、头在 rx+5）
                plan.set(rx + 4, gy + 1, rz + 2, Cell.BED_FOOT);
                plan.set(rx + 5, gy + 1, rz + 2, Cell.BED_HEAD);

                // 室内净房（西北角）：恭桶 + 天花板花洒
                plan.set(rx + 1, gy + 1, rz + 1, Cell.TOILET);
                plan.set(rx + 1, gy + 4, rz + 2, Cell.SPRINKLER);

                // 室内圆鼓凳 + 吃喝小点托盘（偶尔点缀）
                plan.set(rx + 5, gy + 1, rz + 4, (roomId % 2 == 0) ? Cell.DRUM_STOOL : Cell.TAISHI_CHAIR);
                if (roomId % 4 == 0) {
                    plan.set(rx + 2, gy + 1, rz + 4, Cell.FOOD_PLATTER);
                    plan.platters.add(new PlatterData(rx + 2, gy + 1, rz + 4, "food"));
                }

                // 安全出生点位于房间中央
                plan.rooms.add(new RoomSpec(roomId, rx + 3, gy + 1, rz + 3, doorX, gy + 1, doorZ, westSide ? "east" : "west"));
                roomId++;
            }
        }
        return roomId;
    }

    /** 西北坊：翰林书院与藏书阁（挥毫画案、讲台、静修雕像、锻炼草垫、小游戏台）。 */
    private static void buildNorthWestAcademy(TownPlan plan) {
        int gy = JiangnanWaterwaySpec.GROUND_Y;
        int ax = 33, az = 7;
        for (int x = ax; x <= ax + 14; x++) {
            for (int z = az; z <= az + 14; z++) {
                plan.set(x, gy, z, Cell.PLANK_FLOOR);
                boolean wall = x == ax || x == ax + 14 || z == az || z == az + 14;
                for (int y = gy + 1; y <= gy + 5; y++) {
                    if (wall) {
                        boolean gate = (x >= ax + 6 && x <= ax + 8 && (z == az || z == az + 14) && y <= gy + 3)
                                || (z >= az + 6 && z <= az + 8 && (x == ax || x == ax + 14) && y <= gy + 3);
                        plan.set(x, y, z, gate ? Cell.AIR : Cell.WHITE_WALL);
                    } else {
                        plan.set(x, y, z, Cell.AIR);
                    }
                }
                plan.set(x, gy + 6, z, Cell.DARK_ROOF);
            }
        }
        plan.set(ax + 3, gy + 1, az + 4, Cell.CALLIGRAPHY_DESK);
        plan.set(ax + 11, gy + 1, az + 4, Cell.CALLIGRAPHY_DESK);
        plan.set(ax + 3, gy + 1, az + 10, Cell.LECTERN);
        plan.set(ax + 11, gy + 1, az + 10, Cell.LECTERN);
        plan.set(ax + 7, gy + 1, az + 7, Cell.STATUE_SCENE);
        plan.set(ax + 7, gy + 1, az + 3, Cell.EXERCISE_MAT);
        plan.set(ax + 7, gy + 1, az + 11, Cell.CROP_SCENE);
        plan.set(ax + 5, gy + 1, az + 7, Cell.MINIGAME_QUEST);
        plan.minigames.add(new MinigameData(ax + 5, gy + 1, az + 7, "math"));
        plan.set(ax + 9, gy + 1, az + 7, Cell.PALACE_LANTERN);
    }

    /** 东北坊：三层望江大茶楼与酒肆街（登高观景 + 煮茶席 + 饮食盘 + 售货机 + 补给箱）。 */
    private static void buildNorthEastTeaTower(TownPlan plan) {
        int gy = JiangnanWaterwaySpec.GROUND_Y;
        int tx = 72, tz = 33;
        int w = 13, d = 13;
        for (int floor = 0; floor < 3; floor++) {
            int base = gy + floor * 5;
            for (int x = tx; x < tx + w; x++) {
                for (int z = tz; z < tz + d; z++) {
                    plan.set(x, base, z, Cell.PLANK_FLOOR);
                    boolean edge = (x == tx || x == tx + w - 1 || z == tz || z == tz + d - 1);
                    for (int y = base + 1; y <= base + 4; y++) {
                        if (floor < 2 && edge) {
                            boolean openGate = (x >= tx + 5 && x <= tx + 7 && y <= base + 3)
                                    || (z >= tz + 5 && z <= tz + 7 && y <= base + 3);
                            plan.set(x, y, z, openGate ? Cell.AIR : Cell.WHITE_WALL);
                        } else if (floor == 2 && edge && y == base + 1) {
                            // 三楼四周镂空矮栏观景台，可俯瞰全镇与 360° 立体山水
                            plan.set(x, y, z, Cell.LATTICE_DOOR_NS);
                        } else {
                            plan.set(x, y, z, Cell.AIR);
                        }
                    }
                }
            }
            // 木梯上楼（靠东内侧）
            if (floor < 2) {
                for (int step = 1; step <= 5; step++) {
                    plan.set(tx + 10, base + step, tz + 2 + step, Cell.PLANK_FLOOR);
                }
            }
        }
        // 为一、二层梯间切出挑空净高（tz + 7 保留作为上层踏步平台）
        for (int floor = 1; floor <= 2; floor++) {
            int slabY = gy + floor * 5;
            for (int sz = tz + 2; sz <= tz + 6; sz++) {
                plan.set(tx + 10, slabY, sz, Cell.AIR);
            }
        }
        // 三楼亭顶高挑飞檐
        int top = gy + 15;
        int[][] topPillars = {{tx + 1, tz + 1}, {tx + w - 2, tz + 1}, {tx + 1, tz + d - 2}, {tx + w - 2, tz + d - 2}};
        for (int[] p : topPillars) {
            for (int y = gy + 11; y <= top; y++) {
                plan.set(p[0], y, p[1], Cell.DARK_TIMBER);
            }
        }
        plan.set(tx + 6, top, tz + 6, Cell.PAVILION_ROOF);

        // 一楼茶席、酒肆托盘、售货机、补给箱与暖炉
        plan.set(tx + 3, gy + 1, tz + 3, Cell.TEA_STOVE);
        plan.set(tx + 3, gy + 1, tz + 9, Cell.TEA_STOVE);
        plan.set(tx + 5, gy + 1, tz + 4, Cell.FOOD_PLATTER);
        plan.platters.add(new PlatterData(tx + 5, gy + 1, tz + 4, "food"));
        plan.set(tx + 5, gy + 1, tz + 8, Cell.DRINK_PLATTER);
        plan.platters.add(new PlatterData(tx + 5, gy + 1, tz + 8, "drink"));
        plan.set(tx + 2, gy + 1, tz + 6, Cell.VENDING_LOWER);
        plan.set(tx + 2, gy + 2, tz + 6, Cell.VENDING_UPPER);
        plan.set(tx + 9, gy + 1, tz + 9, Cell.SUPPLY_CRATE);
        plan.set(tx + 9, gy + 1, tz + 3, Cell.STOVE_SCENE);

        // 二楼茶席与小游戏桌
        plan.set(tx + 4, gy + 6, tz + 6, Cell.TEA_STOVE);
        plan.set(tx + 7, gy + 6, tz + 6, Cell.MINIGAME_QUEST);
        plan.minigames.add(new MinigameData(tx + 7, gy + 6, tz + 6, "cooking"));
        // 三楼观景雅座
        plan.set(tx + 6, gy + 11, tz + 4, Cell.DRUM_STOOL);
        plan.set(tx + 6, gy + 11, tz + 8, Cell.DRUM_STOOL);
        plan.set(tx + 4, gy + 11, tz + 6, Cell.PALACE_LANTERN);
    }

    /** 西南坊：织造染坊（成排蓝印花布迷阵）、古井打水、船坞货运与清扫台。 */
    private static void buildSouthWestDyeWorkshop(TownPlan plan) {
        int gy = JiangnanWaterwaySpec.GROUND_Y;
        int dx = 31, dz = 71;
        for (int x = dx; x <= dx + 18; x++) {
            for (int z = dz; z <= dz + 18; z++) {
                plan.set(x, gy, z, Cell.COBBLE_STREET);
            }
        }
        // 成排交错晾晒的青花长布阵（视距半遮挡博弈区）
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                int rx = dx + 2 + col * 5 + (row % 2) * 2;
                int rz = dz + 2 + row * 5;
                plan.set(rx, gy + 1, rz, Cell.DYE_RACK);
            }
        }
        plan.set(dx + 14, gy + 1, dz + 4, Cell.WELL_WINCH);
        plan.set(dx + 14, gy + 1, dz + 14, Cell.TRANSPORT_START);
        plan.set(dx + 2, gy + 1, dz + 14, Cell.DUST_SCENE);
        plan.set(dx + 3, gy + 1, dz + 14, Cell.BRUSH_PLATTER);
        plan.platters.add(new PlatterData(dx + 3, gy + 1, dz + 14, "brush"));
        plan.set(dx + 9, gy + 1, dz + 16, Cell.MINIGAME_QUEST);
        plan.minigames.add(new MinigameData(dx + 9, gy + 1, dz + 16, "wire_connect"));
        // 东北坊河岸货运终点站
        plan.set(70, gy + 1, 19, Cell.TRANSPORT_END);
    }

    /** 东南坊：曲水流觞私家园林（湖心六角亭、荷塘、太湖石、垂柳、修竹与修剪花木）。 */
    private static void buildSouthEastGarden(TownPlan plan, Random rng) {
        int gy = JiangnanWaterwaySpec.GROUND_Y;
        int gx = 70, gz = 72;
        // 园林池塘挖深两格注水 + 荷叶锦鲤
        for (int x = gx + 3; x <= gx + 15; x++) {
            for (int z = gz + 3; z <= gz + 15; z++) {
                boolean island = Math.abs(x - (gx + 9)) <= 2 && Math.abs(z - (gz + 9)) <= 2;
                boolean bridgePath = (x == gx + 9 && z < gz + 9) || (z == gz + 9 && x < gx + 9);
                if (island) {
                    plan.set(x, gy, z, Cell.COBBLE_STREET);
                } else if (bridgePath) {
                    plan.set(x, gy, z, Cell.PLANK_FLOOR);
                } else {
                    plan.set(x, gy, z, Cell.WATER);
                    plan.set(x, gy - 1, z, Cell.WATER);
                    if ((x + z) % 3 == 0) {
                        plan.set(x, gy + 1, z, Cell.LOTUS_POND);
                    }
                }
            }
        }
        // 湖心六角亭
        int px = gx + 9, pz = gz + 9;
        int[][] posts = {{px - 2, pz - 2}, {px + 2, pz - 2}, {px - 2, pz + 2}, {px + 2, pz + 2}};
        for (int[] pt : posts) {
            for (int y = gy + 1; y <= gy + 4; y++) {
                plan.set(pt[0], y, pt[1], Cell.DARK_TIMBER);
            }
        }
        plan.set(px, gy + 5, pz, Cell.PAVILION_ROOF);
        plan.set(px, gy + 1, pz, Cell.DRUM_STOOL);
        plan.set(px + 1, gy + 1, pz, Cell.TEA_STOVE);

        // 假山、垂柳、修竹与园艺修剪任务点
        plan.set(gx + 1, gy + 1, gz + 4, Cell.TAIHU_ROCK);
        plan.set(gx + 17, gy + 1, gz + 14, Cell.TAIHU_ROCK);
        plan.set(gx + 2, gy + 1, gz + 15, Cell.WILLOW);
        plan.set(gx + 16, gy + 1, gz + 3, Cell.WILLOW);
        plan.set(gx + 17, gy + 1, gz + 8, Cell.BAMBOO);
        plan.set(gx + 17, gy + 1, gz + 10, Cell.BAMBOO);
        plan.set(gx + 4, gy + 1, gz + 17, Cell.BUSH_SCENE);
        plan.set(gx + 5, gy + 1, gz + 17, Cell.SHEARS_PLATTER);
        plan.platters.add(new PlatterData(gx + 5, gy + 1, gz + 17, "shears"));
        plan.set(gx + 14, gy + 1, gz + 17, Cell.MINIGAME_QUEST);
        plan.minigames.add(new MinigameData(gx + 14, gy + 1, gz + 17, "box_sort"));
    }

    /** 用临水歇亭和外街庭院打断大块空地，亭内与街道均可穿行。 */
    private static void buildStreetscape(TownPlan plan) {
        // 每行：亭心坐标、接入原有街区的路口坐标。南北贯通的亭心与两侧柱列错开。
        int[][] sites = {
                {39, 27, 40, 22}, {78, 15, 78, 32}, {37, 98, 40, 90}, {82, 98, 79, 90},
                {14, 50, 10, 45}, {103, 50, 107, 45}, {46, 110, 37, 103}, {76, 110, 82, 103}
        };
        for (int[] site : sites) {
            int x = site[0], z = site[1];
            buildStreetPavilion(plan, x, z);
            paveLane(plan, x, z, x, site[3]);
            paveLane(plan, x, site[3], site[2], site[3]);
        }

        // 沿外街与河畔留出连续步道，树、竹、叠石只占巷道旁的小片空地。
        int[][] groves = {
                {6, 25}, {27, 6}, {30, 18}, {51, 14}, {51, 32}, {26, 51},
                {72, 7}, {86, 23}, {77, 28}, {110, 25}, {86, 42}, {76, 50},
                {11, 69}, {30, 69}, {52, 78}, {29, 99}, {33, 110}, {14, 113},
                {72, 95}, {88, 109}, {88, 71}, {103, 70}, {111, 91}, {99, 113}
        };
        for (int[] grove : groves) {
            int x = grove[0], z = grove[1];
            placeGroveProp(plan, x, z, Cell.WILLOW);
            placeGroveProp(plan, x + 2, z - 1, Cell.BAMBOO);
            placeGroveProp(plan, x + 3, z, Cell.BAMBOO);
            placeGroveProp(plan, x - 2, z + 1, Cell.TAIHU_ROCK);
        }
    }

    private static void buildStreetPavilion(TownPlan plan, int x, int z) {
        int ground = JiangnanWaterwaySpec.GROUND_Y;
        // 整座亭子只落在空地；无论如何不覆盖原有屋檐、桥头或玩法方块。
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                if (!isOpenGround(plan, x + dx, z + dz, 7)) return;
            }
        }
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                plan.set(x + dx, ground, z + dz, Math.abs(dx) <= 3 && Math.abs(dz) <= 2
                        ? Cell.PLANK_FLOOR : Cell.FLAGSTONE_PATH);
            }
        }
        // 四面敞开、两坡叠瓦，两个方向都能穿过。
        for (int dx : new int[]{-3, 3}) {
            for (int dz : new int[]{-2, 2}) {
                for (int dy = 1; dy <= 4; dy++) {
                    plan.set(x + dx, ground + dy, z + dz, Cell.DARK_TIMBER);
                }
            }
            for (int dz = -1; dz <= 1; dz++) {
                plan.set(x + dx, ground + 4, z + dz, Cell.DARK_TIMBER);
            }
            plan.set(x + dx, ground + 3, z, Cell.PALACE_LANTERN);
        }
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                int roofY = ground + 6 - Math.abs(dz);
                plan.set(x + dx, roofY, z + dz, Cell.DARK_ROOF);
                if (dz != 0) plan.set(x + dx, roofY - 1, z + dz, Cell.DARK_ROOF);
            }
            plan.set(x + dx, ground + 4, z - 3, Cell.CURVED_EAVE_N);
            plan.set(x + dx, ground + 4, z + 3, Cell.CURVED_EAVE_S);
        }
    }

    private static void paveLane(TownPlan plan, int x0, int z0, int x1, int z1) {
        int ground = JiangnanWaterwaySpec.GROUND_Y;
        boolean alongZ = x0 == x1;
        for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) {
            for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) {
                for (int w = -1; w <= 1; w++) {
                    int px = x + (alongZ ? w : 0), pz = z + (alongZ ? 0 : w);
                    if (isOpenGround(plan, px, pz, 2)) plan.set(px, ground, pz, Cell.FLAGSTONE_PATH);
                }
            }
        }
    }

    private static void placeGroveProp(TownPlan plan, int x, int z, Cell prop) {
        if (plan.get(x, JiangnanWaterwaySpec.GROUND_Y, z) == Cell.STONE_GROUND && isOpenGround(plan, x, z, 5)) {
            plan.set(x, JiangnanWaterwaySpec.GROUND_Y + 1, z, prop);
        }
    }

    private static boolean isOpenGround(TownPlan plan, int x, int z, int clearance) {
        int ground = JiangnanWaterwaySpec.GROUND_Y;
        if (JiangnanWaterwaySpec.isCanal(x, z)) return false;
        Cell floor = plan.get(x, ground, z);
        if (floor != Cell.STONE_GROUND && floor != Cell.COBBLE_STREET) return false;
        for (int y = ground + 1; y <= ground + clearance; y++) {
            if (plan.get(x, y, z) != Cell.AIR) return false;
        }
        return true;
    }

    private static void placeStreetLanterns(TownPlan plan) {
        int gy = JiangnanWaterwaySpec.GROUND_Y;
        for (int i = 14; i < plan.width - 4; i += 16) {
            int cx = JiangnanWaterwaySpec.northSouthCanalCenterX(i);
            int hw = JiangnanWaterwaySpec.northSouthCanalHalfWidth(i) + 1;
            tryPlaceStoneLantern(plan, cx - hw, gy + 1, i);
            tryPlaceStoneLantern(plan, cx + hw, gy + 1, i);
            int cz = JiangnanWaterwaySpec.eastWestCanalCenterZ(i);
            int ew = JiangnanWaterwaySpec.eastWestCanalHalfWidth(i) + 1;
            tryPlaceStoneLantern(plan, i, gy + 1, cz - ew);
            tryPlaceStoneLantern(plan, i, gy + 1, cz + ew);
        }
    }

    private static void tryPlaceStoneLantern(TownPlan plan, int x, int y, int z) {
        if (plan.get(x, y, z) == Cell.AIR && plan.get(x, y - 1, z) != Cell.WATER && plan.get(x, y - 1, z) != Cell.AIR) {
            plan.set(x, y, z, Cell.STONE_LANTERN);
        }
    }

    private static void registerWaypoints(TownPlan plan) {
        int gy = JiangnanWaterwaySpec.GROUND_Y + 2;
        plan.waypoints.add(new WaypointSpec(SreI18n.tr("sre.auto.1567dd562e39"), plan.meetingX, gy, plan.meetingZ, 0xFFD4AF37));
        plan.waypoints.add(new WaypointSpec(SreI18n.tr("sre.auto.6c5da462b5b2"), 78, gy, 39, 0xFF6EC6A8));
        plan.waypoints.add(new WaypointSpec(SreI18n.tr("sre.auto.f8cc8018aec9"), 40, gy, 14, 0xFFEBD294));
        plan.waypoints.add(new WaypointSpec(SreI18n.tr("sre.auto.5ebc2c35f7a1"), 40, gy, 80, 0xFF60A2E0));
        plan.waypoints.add(new WaypointSpec(SreI18n.tr("sre.auto.986e55c9b1c7"), 79, gy, 81, 0xFF7BC47F));
    }
}
