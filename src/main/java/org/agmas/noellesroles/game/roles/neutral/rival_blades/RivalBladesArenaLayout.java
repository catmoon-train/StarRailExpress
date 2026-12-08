package org.agmas.noellesroles.game.roles.neutral.rival_blades;

/** 地狱斗场的局部坐标蓝图，不读取世界或方块注册表。 */
final class RivalBladesArenaLayout {
    static final int SIZE = 30;
    static final int HEIGHT = 10;
    static final int SPAWN_Y = 1;
    static final int SPAWN_Z = 14;

    enum Tile {
        AIR, BLACKSTONE, BRICKS, CRACKED_BRICKS, BASALT, NETHER_BRICKS, RED_BRICKS,
        RED_TERRACOTTA, CYAN_TERRACOTTA, GILDED_BLACKSTONE, MAGMA, RED_GLASS,
        SHROOMLIGHT, CHAIN, SOUL_LANTERN
    }

    private RivalBladesArenaLayout() { }

    static int spawnX(int side) {
        return side == 1 ? SIZE - 6 : 5;
    }

    static Tile tile(int x, int y, int z) {
        // 对折后造型完全对称，仅出生纹章用不同阵营色。
        int a = Math.min(x, SIZE - 1 - x);
        int b = Math.min(z, SIZE - 1 - z);
        int edge = Math.min(a, b);
        int along = Math.max(a, b);
        if (y == 0) {
            if (edge < 3) return Tile.BASALT;
            if (Math.abs(a - 5) + Math.abs(z - SPAWN_Z) <= 2) {
                return x < SIZE / 2 ? Tile.RED_TERRACOTTA : Tile.CYAN_TERRACOTTA;
            }
            int ring = (14 - a) + (14 - b);
            if (ring == 7 || ring == 8) return Tile.RED_BRICKS;
            if (ring <= 2) return Tile.GILDED_BLACKSTONE;
            if (b == 14 || a == 14) return Tile.NETHER_BRICKS;
            return (a * 11 + b * 17) % 9 == 0 ? Tile.CRACKED_BRICKS : Tile.BRICKS;
        }
        if (y == HEIGHT - 1) {
            if ((a == 5 || a == 10) && (b == 5 || b == 10)) return Tile.SHROOMLIGHT;
            return edge == 0 || a % 5 == 0 || b % 5 == 0 ? Tile.BASALT : Tile.BLACKSTONE;
        }
        if (edge == 0) {
            if (along % 6 == 2 || along < 3) return Tile.BASALT;
            return y == 1 || y == 5 || y == 8 ? Tile.RED_BRICKS : Tile.NETHER_BRICKS;
        }
        // 岩浆块和光源藏在玻璃后面，保留熔岩视觉，不在战斗路线生成危险方块。
        if (along >= 10 && along <= 13 && (y == 2 || y == 3 || y == 4)) {
            if (edge == 1) return y == 3 && along % 2 == 0 ? Tile.SHROOMLIGHT : Tile.MAGMA;
            if (edge == 2) return Tile.RED_GLASS;
        }
        // 四组低矮玄武岩掩体；十字通路与中央决斗纹章保持畅通。
        if (a == 8 && (b == 7 || b == 8) || a == 7 && b == 8) {
            if (y == 1) return Tile.BASALT;
            if (y == 2 && a == 8 && b == 8) return Tile.BRICKS;
        }
        if ((a == 5 && b == 10) || (a == 10 && b == 5)) {
            if (y >= 7) return Tile.CHAIN;
            if (y == 6) return Tile.SOUL_LANTERN;
        }
        return Tile.AIR;
    }
}
