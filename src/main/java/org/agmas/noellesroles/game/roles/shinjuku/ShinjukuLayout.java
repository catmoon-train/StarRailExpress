package org.agmas.noellesroles.game.roles.shinjuku;

import java.util.Arrays;

import static org.agmas.noellesroles.game.roles.shinjuku.ShinjukuLayout.Tile.*;

/** 新宿街区的纯方块蓝图。原点是路口正中的路面方块，站立脚底在其上表面。 */
final class ShinjukuLayout {
    static final int RADIUS = 34;
    static final int EXTENT = 38;
    static final int HEIGHT = 32;
    static final int CHUNK_RADIUS = 2;
    private static final int WIDTH = EXTENT * 2 + 1;
    private static final Tile[] CELLS = new Tile[WIDTH * WIDTH * HEIGHT];

    enum Tile {
        AIR, ROAD, PATCH, CURB, PAVING, WHITE, YELLOW, ORANGE, DARK, STEEL, CONCRETE, STRUT,
        TILES, RUBBLE, COPPER, RED, BLUE, TEAL, PINK, WINDOW, TINT, WARM, COLD, BEACON,
        LOUVER, POST, STEP_EAST, STEP_WEST, SCAR;

        /** 只打碎非承重玻璃；路面、楼板和承重墙只换材质，不挖落脚点。 */
        Tile cut() {
            return switch (this) {
                case WINDOW, TINT -> AIR;
                case ROAD, PATCH, CURB, PAVING, WHITE, YELLOW, ORANGE, STEEL, CONCRETE,
                        STRUT, TILES, COPPER, RED, BLUE, TEAL, PINK, LOUVER -> SCAR;
                default -> this;
            };
        }
    }

    static {
        Arrays.fill(CELLS, AIR);
        for (int x = -EXTENT; x <= EXTENT; x++) {
            for (int z = -EXTENT; z <= EXTENT; z++) {
                put(x, 0, z, pavement(Math.abs(x), Math.abs(z)));
                int r2 = x * x + z * z;
                if (r2 >= 35 * 35 && r2 < 36 * 36) {
                    put(x, 1, z, (x + z & 3) < 2 ? CONCRETE : ORANGE);
                }
            }
        }
        for (int s : new int[]{-1, 1}) {
            for (int t : new int[]{-1, 1}) {
                office(s, t);
                bridge(s, t);
                street(s, t);
            }
            skyline(s, true);
            skyline(s, false);
            marquee(s);
        }
    }

    private ShinjukuLayout() { }

    static int aligned(double coordinate) {
        return ((int) Math.floor(coordinate) & ~15) + 8;
    }

    /** 按水平投影避开整块地图，连临街立面与地图之间也留出至少 64 格。 */
    static boolean nearMap(int x, int z, double minX, double minZ, double maxX, double maxZ) {
        int gap = EXTENT + 65;
        return x >= minX - gap && x <= maxX + gap && z >= minZ - gap && z <= maxZ + gap;
    }

    static int spawnX(boolean sukuna) {
        return sukuna ? -12 : 12;
    }

    /** 相对街口脚底的坐标；天际线不是战斗区。 */
    static boolean inside(double x, double y, double z) {
        return x * x + z * z <= RADIUS * RADIUS && y >= -0.125 && y <= 26;
    }

    static Tile tile(int x, int y, int z) {
        if (x < -EXTENT || x > EXTENT || z < -EXTENT || z > EXTENT || y < 0 || y >= HEIGHT) return AIR;
        return CELLS[index(x, y, z)];
    }

    private static int index(int x, int y, int z) {
        return ((x + EXTENT) * WIDTH + z + EXTENT) * HEIGHT + y;
    }

    private static void put(int x, int y, int z, Tile tile) {
        if (Math.abs(x) > EXTENT || Math.abs(z) > EXTENT || y < 0 || y >= HEIGHT) {
            throw new IllegalArgumentException("新宿街区蓝图越界：" + x + "," + y + "," + z);
        }
        CELLS[index(x, y, z)] = tile;
    }

    private static Tile pavement(int x, int z) {
        int a = Math.min(x, z), b = Math.max(x, z);
        if (a <= 8) {
            // 四向斑马线、对角横穿线、停止线、双黄线与车道虚线。
            if (b >= 10 && b <= 13 && a % 2 == 0) return WHITE;
            if (b <= 8 && a >= 2 && b - a <= 2 && (a + b) % 4 < 2) return WHITE;
            if (b == 15 && a != 0 || b >= 17 && a == 5 && b % 6 < 3) return WHITE;
            if (b >= 15 && a == 1) return YELLOW;
            if (a == 8) return b % 8 == 3 ? COLD : CURB;
            if (a == 7 && b % 9 == 0) return LOUVER;
            if (a == 0 && b % 10 == 0) return COLD;
            return (x * 7 + z * 13) % 17 == 0 ? PATCH : ROAD;
        }
        if (a == 10 && b >= 10) return b % 8 == 0 ? WARM : YELLOW;
        if (a == 9 || a == 12) return CURB;
        return (a + b) % 4 == 0 ? CONCRETE : PAVING;
    }

    /** 四角保留两种楼高，隔街对角旋转对称。两跑楼梯错开，平台和连廊口不封窗。 */
    private static void office(int sx, int sz) {
        boolean hotel = sx == sz;
        int floors = hotel ? 3 : 2;
        Tile band = hotel ? RED : TEAL;
        Tile lamp = hotel ? WARM : COLD;
        for (int n = 0; n < floors; n++) {
            int base = 5 * n;
            boolean outward = n % 2 == 0;
            for (int u = 13; u <= 23; u++) for (int v = 13; v <= 22; v++) {
                int x = sx * u, z = sz * v;
                boolean wall = u == 13 || u == 23 || v == 13 || v == 22;
                boolean door = (v == 13 || v == 22) && u >= 17 && u <= 21
                        || (u == 13 || u == 23) && v >= 18 && v <= 21;
                boolean broken = n > 0 && u - v >= 9 - n;
                if (wall && !door && !broken) {
                    boolean pillar = (u == 13 || u == 23) && (v == 13 || v == 17 || v == 22)
                            || (v == 13 || v == 22) && (u == 16 || u == 22);
                    for (int h = 1; h <= 4; h++) {
                        Tile material = pillar ? STRUT : h == 4 ? band : h == 1 && n > 0 ? CONCRETE
                                : hotel ? TINT : WINDOW;
                        if (!pillar && h < 4 && (u * 5 + v + h + n * 3) % 11 < 2) continue;
                        put(x, base + h, z, material);
                    }
                }
                if (u >= 15 && u <= 19 && (outward ? v == 19 || v == 20 : v == 15 || v == 16)) {
                    int rise = outward ? u - 14 : 20 - u;
                    put(x, base + rise, z, outward == (sx > 0) ? STEP_EAST : STEP_WEST);
                    if (rise > 1) put(x, base + rise - 1, z, STEEL);
                    if (rise >= 2) continue;
                }
                if (!broken) put(x, base + 5, z, wall ? STEEL : (u == 17 && v == 17 ? lamp : PAVING));
                else if (u - v == 9 - n) put(x, base + 5, z, RUBBLE);
            }
            // 雨棚、楼层灯箱和悬出的竖招牌，破口外露钢筋。
            for (int u = 13; u <= 22; u++) {
                put(sx * u, base + 4, sz * 12, u % 5 == 0 ? lamp : u % 2 == 0 ? band : WHITE);
            }
            for (int h = 1; h <= 5; h++) {
                put(sx * 12, base + h, sz * 14, band);
                put(sx * 12, base + h, sz * 15, h == 3 ? lamp : h == 1 ? DARK : WHITE);
                put(sx * 12, base + h, sz * 16, band);
            }
            if (n > 0) put(sx * 22, base + 1, sz * 14, POST);
        }
        int roof = floors * 5;
        for (int u = 20; u <= 22; u++) {
            put(sx * u, roof + 1, sz * 17, LOUVER);
            put(sx * u, roof + 2, sz * 17, u == 20 ? POST : STEEL);
        }
        for (int h = 1; h <= 4; h++) put(sx * 14, roof + h, sz * 14, h == 4 ? BEACON : POST);
    }

    /** 五格高的玻璃天桥和十格高的铜制检修栈道都可从楼内步行抵达，断口中央可冲刺跳过。 */
    private static void bridge(int sx, int sz) {
        for (int d = 1; d <= 12; d++) {
            for (int u = 18; u <= 21; u++) {
                boolean rail = u == 18 || u == 21;
                if (d >= (rail ? 2 + ((u + sx * sz) & 1) : 1)) {
                    put(sx * u, 5, sz * d, rail ? STEEL : d <= 2 ? RUBBLE : TILES);
                    if (rail && d >= 4) {
                        put(sx * u, 6, sz * d, d % 4 == 0 ? CONCRETE : WINDOW);
                        put(sx * u, 4, sz * d, d % 5 == 0 ? COLD : STRUT);
                    }
                }
                if (d >= (rail ? 4 : 2)) {
                    put(sx * d, 10, sz * u, rail ? COPPER : d <= 3 ? RUBBLE : STEEL);
                    if (rail && d % 3 == 0) put(sx * d, 11, sz * u, POST);
                    if (rail && d % 2 == 0) put(sx * d, 9, sz * u, d == 8 ? WARM : COPPER);
                }
            }
        }
        for (int h = 1; h <= 4; h++) put(sx * 21, h, sz * 10, h == 1 ? YELLOW : CONCRETE);
        for (int h = 1; h <= 9; h++) put(sx * 10, h, sz * 21, h % 4 == 0 ? COPPER : STRUT);
    }

    private static void street(int sx, int sz) {
        // 信号杆与悬臂路灯；杆脚离半径十五的结界留出整块余量。
        for (int h = 1; h <= 5; h++) put(sx * 16, h, sz * 9, h == 1 ? STEEL : POST);
        for (int d = 5; d <= 9; d++) put(sx * 16, 6, sz * d, d == 5 ? COLD : STEEL);
        for (int d = 5; d <= 7; d++) put(sx * 16, 5, sz * d, d == 5 ? RED : d == 6 ? ORANGE : TEAL);
        for (int h = 1; h <= 5; h++) put(sx * 9, h, sz * 16, h == 5 ? WARM : POST);
        // 侧车道的废车：轮胎、引擎盖、车灯和可打碎的风挡。另一条街是站台雨棚。
        int side = sx == sz ? 1 : -1;
        for (int u = 25; u <= 30; u++) for (int v = 4; v <= 6; v++) {
            boolean wheel = v != 5 && (u == 26 || u == 29);
            put(sx * u, 1, sz * v, wheel ? DARK : u == 25 && v != 5 ? WARM : side > 0 ? YELLOW : WHITE);
            if (u >= 27 && u <= 29) put(sx * u, 2, sz * v, u == 28 && v == 5 ? STEEL : TINT);
            if (u == 28) put(sx * u, 3, sz * v, side > 0 ? DARK : RED);
        }
        for (int u = 24; u <= 30; u++) {
            for (int v = 8; v <= 11; v++) put(sx * v, 4, sz * u, v == 8 ? TEAL : u % 3 == 0 ? WINDOW : STEEL);
            for (int h = 1; h <= 3; h++) put(sx * 11, h, sz * u, u % 3 == 0 ? STRUT : TINT);
            if (u >= 26 && u <= 28) put(sx * 10, 1, sz * u, COPPER);
            if (u == 25 || u == 29) put(sx * 9, 3, sz * u, COLD);
        }
    }

    /** 沿四条街的尽端交错退台。只建临街面和转角，避免在不可达的楼体内填充方块。 */
    private static void skyline(int sign, boolean eastWest) {
        for (int i = -3; i <= 3; i++) {
            int seed = Math.floorMod(7 * i + (eastWest ? 2 : 5) + sign, 11);
            int depth = i == 0 ? 38 : 35 + seed % 4;
            int top = i == 0 ? (eastWest ? 29 : 18) : 14 + seed * 3 % 16;
            int mid = i == 0 ? 0 : i * 10 + Integer.signum(i) * 2;
            int half = i == 0 ? 7 : 4;
            for (int k = -half; k <= half; k++) {
                int along = mid + k;
                for (int y = 1; y <= top; y++) {
                    boolean rib = Math.abs(k) == half || (k + seed) % 4 == 0;
                    Tile panel = rib ? (seed % 2 == 0 ? STRUT : CONCRETE)
                            : y == top || y % 4 == 0 ? STEEL : y % 4 == 1 ? DARK
                            : (along * 13 + y * 7 + seed) % 19 == 0 ? (seed % 2 == 0 ? WARM : COLD)
                            : seed % 3 == 0 ? BLUE : seed % 3 == 1 ? PATCH : TEAL;
                    int front = sign * depth;
                    put(eastWest ? front : along, y, eastWest ? along : front, panel);
                    if (Math.abs(k) == half) {
                        for (int d = depth + 1; d <= EXTENT; d++) {
                            put(eastWest ? d * sign : along, y, eastWest ? along : d * sign, DARK);
                        }
                    }
                }
            }
            for (int a = 1; a <= 2; a++) {
                put(eastWest ? depth * sign : mid, top + a, eastWest ? mid : depth * sign, a == 1 ? POST : BEACON);
            }
        }
    }

    /** 东西街尽头的「新宿」竖灯箱，从两边出生点朝前读都是正字。 */
    private static void marquee(int sign) {
        String[] glyph = {
                "..#......##", "#####.###..", ".#.#..#....", "..#...#....", "#####.#####",
                "..#...#..#.", "#####.#..#.", ".###..#..#.", "#.#.#.#..#.", "..#..#...#.", "..#.#....#.",
                "...........",
                ".....#.....", "###########", "#..#......#", "..#..######", ".##....#...",
                "#.#..######", "..#..#....#", "..#..######", "..#..#....#", "..#..######", "..#..#....#"
        };
        for (int row = 0; row < glyph.length; row++) for (int col = 0; col < 11; col++) {
            Tile pixel = glyph[row].charAt(col) == '#' ? ((row + col) % 5 == 0 ? COLD : WHITE)
                    : sign > 0 ? BLUE : RED;
            put(sign * 37, 27 - row, sign * (col - 5), pixel);
        }
        for (int h = 4; h <= 28; h++) {
            put(sign * 37, h, -6, h % 5 == 0 ? BEACON : PINK);
            put(sign * 37, h, 6, h % 5 == 0 ? BEACON : PINK);
        }
    }
}
