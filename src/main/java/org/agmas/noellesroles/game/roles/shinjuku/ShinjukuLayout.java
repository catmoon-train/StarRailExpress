package org.agmas.noellesroles.game.roles.shinjuku;

import java.util.Arrays;

import static org.agmas.noellesroles.game.roles.shinjuku.ShinjukuLayout.Tile.*;

/** 路口中心是原点。开放区与楼群之间是一圈不可破坏的透明屏障。 */
final class ShinjukuLayout {
    static final int RADIUS = ShinjukuNet.ARENA_RADIUS;
    static final int EXTENT = 102, HEIGHT = 32, CHUNK_RADIUS = 6;
    private static final int WIDTH = EXTENT * 2 + 1;
    private static final Tile[] CELLS = new Tile[WIDTH * WIDTH * HEIGHT];
    private static final int[] TOP = new int[WIDTH * WIDTH];

    enum Tile {
        AIR, ROAD, PATCH, CURB, PAVING, WHITE, YELLOW, ORANGE, DARK, STEEL, CONCRETE, STRUT,
        TILES, RUBBLE, COPPER, RED, BLUE, TEAL, PINK, WINDOW, TINT, WARM, COLD, BEACON,
        LOUVER, POST, STEP_EAST, STEP_WEST, SCAR, BARRIER;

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
        Arrays.fill(TOP, -1);
        for (int x = -EXTENT; x <= EXTENT; x++) for (int z = -EXTENT; z <= EXTENT; z++) {
            int r2 = x*x + z*z;
            if (r2 <= 93*93) put(x, 0, z, pavement(Math.abs(x), Math.abs(z), r2));
            // 取圆外第一层八邻格，斜接处没有可以挤过去的缺口。包括击飞可达的最高处。
            int dx = Math.max(0, Math.abs(x)-1), dz = Math.max(0, Math.abs(z)-1);
            if (r2 > RADIUS*RADIUS && dx*dx + dz*dz <= RADIUS*RADIUS) {
                for (int y = 1; y < HEIGHT; y++) put(x, y, z, BARRIER);
            }
        }
        for (int sign : new int[]{-1, 1}) {
            for (int block = -7; block <= 7; block++) {
                tower(sign, block, true);
                tower(sign, block, false);
            }
            marquee(sign);
        }
    }

    private ShinjukuLayout() {}
    static int aligned(double coordinate) { return ((int)Math.floor(coordinate) & ~15) + 8; }
    static boolean nearMap(int x, int z, double minX, double minZ, double maxX, double maxZ) {
        int gap = EXTENT + 65;
        return x >= minX-gap && x <= maxX+gap && z >= minZ-gap && z <= maxZ+gap;
    }
    static int spawnX(boolean sukuna) { return sukuna ? -12 : 12; }
    static boolean inside(double x, double y, double z) {
        return x*x + z*z <= RADIUS*RADIUS && y >= -.125 && y <= 26;
    }
    static Tile tile(int x, int y, int z) {
        if (Math.abs(x) > EXTENT || Math.abs(z) > EXTENT || y < 0 || y >= HEIGHT) return AIR;
        return CELLS[column(x,z)*HEIGHT+y];
    }
    private static int column(int x, int z) { return (x+EXTENT)*WIDTH + z+EXTENT; }
    static int top(int x, int z) { return TOP[column(x,z)]; }
    private static void put(int x, int y, int z, Tile tile) {
        if (Math.abs(x)>EXTENT || Math.abs(z)>EXTENT || y<0 || y>=HEIGHT) throw new IllegalArgumentException("新宿街区蓝图越界");
        int col = column(x,z);
        CELLS[col*HEIGHT+y] = tile;
        TOP[col] = Math.max(TOP[col], y);
    }

    /** 十字主路、两圈环路和放射状人行道都是平面，冲刺不会被路沿卡住。 */
    private static Tile pavement(int x, int z, int r2) {
        int a = Math.min(x,z), b = Math.max(x,z), r = (int)Math.sqrt(r2);
        if (r >= RADIUS-1) return r == RADIUS-1 ? ((x+z)%6 < 3 ? ORANGE : DARK) : CURB;
        if (a <= 10) {
            if ((b >= 11 && b <= 16 || Math.abs(b-46) <= 2) && a%2 == 0) return WHITE;
            if (b <= 10 && a >= 2 && b-a <= 2 && (a+b)%4 < 2) return WHITE;
            if (a == 10) return b%12 == 0 ? COLD : CURB;
            if (b == 18 || b == 42 || b == 50) return WHITE;
            if (a == 1 && b > 16) return YELLOW;
            if (a == 6 && b > 16 && b%8 < 4) return WHITE;
            if (a == 9 && b%10 == 0) return LOUVER;
        } else if (Math.abs(r-46) <= 5 || Math.abs(r-72) <= 4) {
            int edge = Math.min(Math.abs(r-46),Math.abs(r-72));
            if (edge == 0) return YELLOW;
            if (edge == 4) return (a+b)%17 == 0 ? WARM : WHITE;
        } else {
            if (b-a < 3) return a%8 == 0 ? COLD : TILES;
            if (a%12 == 0 || b%12 == 0) return CURB;
            return (x+z)%4 == 0 ? CONCRETE : PAVING;
        }
        return (x*7+z*13)%17 == 0 ? PATCH : ROAD;
    }

    /** 环形街区外的错层立面。只建临街面、侧翼、挑檐与楼顶设备，不生成可进入的室内。 */
    private static void tower(int sign, int block, boolean east) {
        int seed = Math.floorMod(block*7 + (east ? 2 : 5) + sign, 13);
        int mid = block*10, depth = (int)Math.ceil(Math.sqrt(91*91 - Math.pow(Math.max(0, Math.abs(mid)-5), 2))) + seed%5;
        int height = block == 0 ? 29 : 14 + seed*7%16;
        Tile accent = switch (seed%4) { case 0 -> TEAL; case 1 -> RED; case 2 -> BLUE; default -> PINK; };
        for (int k = -5; k <= 4; k++) {
            int along = mid+k;
            for (int y=1; y<=height; y++) {
                boolean edge = k == -5 || k == 4;
                Tile panel = edge ? STRUT : y == height || y%4 == 0 ? STEEL : y == 1 ? DARK
                        : k == -3 && seed%2 == 0 ? accent : (y+along*3+seed)%19 == 0 ? WARM
                        : seed%3 == 0 ? WINDOW : TINT;
                facade(east, sign, along, depth, y, panel);
                if (edge) for (int j=1; j<=3; j++) facade(east,sign,along,depth+j,y,DARK);
            }
            facade(east,sign,along,depth-1,4,k%4 == 0 ? COLD : accent);
            if (k == 2) {
                facade(east,sign,along,depth,height+1,POST);
                facade(east,sign,along,depth,height+2,BEACON);
            }
        }
    }
    private static void facade(boolean east,int sign,int along,int depth,int y,Tile tile) {
        put(east ? sign*depth : along, y, east ? along : sign*depth, tile);
    }

    private static void marquee(int sign) {
        String[] glyph = {
                "..#......##", "#####.###..", ".#.#..#....", ".#.#..#....", "..#...#....", "#####.#####",
                "..#...#..#.", "#####.#..#.", ".###..#..#.", "#.#.#.#..#.", "..#..#...#.", "..#.#....#.",
                "...........", ".....#.....", "###########", "#..#......#", "..#.#######", "..#....#...",
                ".##.######.", "#.#.#....#.", "..#.######.", "..#.#....#.", "..#.######.", "..#.#....#."
        };
        for (int row=0; row<glyph.length; row++) for (int col=0; col<11; col++) {
            Tile pixel = glyph[row].charAt(col)=='#' ? ((row+col)%5 == 0 ? WARM : WHITE) : sign>0 ? BLUE : RED;
            put(sign*89,28-row,sign*(col-5),pixel);
        }
        for (int h=4; h<=29; h++) for (int k : new int[]{-6,6}) put(sign*89,h,k,h%5==0 ? COLD : STEEL);
    }
}
