package org.agmas.noellesroles.game.modes.breach.map;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static net.minecraft.world.level.block.Blocks.*;
import static org.agmas.noellesroles.game.modes.breach.map.MapZone.*;

/** 极光转运站。坐标原点是中央钟楼下的地板，北为 -Z，西侧暖色货运线，东侧冷色观景线。 */
final class AuroraTerminal {
    private static final int X = 52, Z = 56, TOP = 13, GATE = 44;
    static final int ENTRY_Z = (GATE + Z) / 2;
    static final String SIZE = (2 * X + 1) + "×" + (2 * Z + 1);
    private static final Block STEEL = POLISHED_DEEPSLATE, TRIM = SMOOTH_QUARTZ, LAMP = SEA_LANTERN;
    private static final Block WEST = ORANGE_CONCRETE, EAST = CYAN_CONCRETE;
    private final BlockPos origin;
    private final List<MapZone> zones = new ArrayList<>();
    private final Map<BlockPos, Block> plan = new LinkedHashMap<>();

    private AuroraTerminal(BlockPos center) {
        origin = center;
        zone(BOUNDS, -X, 0, -Z, X, TOP, Z);
        deck();
        lobby(true);
        lobby(false);
        concourse();
        approaches();
        freight();
        gardens();
        zones.sort(Comparator.comparingInt(MapZone::type));
    }

    static void generate(ServerLevel level, BlockPos center, BreachData data) {
        if (!legal(level, center)) throw new IllegalArgumentException("地板中心超出世界");
        AuroraTerminal terminal = new AuroraTerminal(center);
        validate(level, terminal.zones);
        terminal.preflight(level);
        // 蓝图内叠色和开窗都在内存中完成；对世界每格只放一次，失败仅回收本次写入。
        List<BlockPos> written = new ArrayList<>();
        try {
            for (var entry : terminal.plan.entrySet()) {
                BlockPos pos = entry.getKey();
                if (!BreachMap.empty(level, pos) || !level.setBlock(pos, entry.getValue().defaultBlockState(), BreachMap.FLAGS))
                    throw new IllegalArgumentException("写入失败，已中止：" + pos.toShortString());
                written.add(pos);
            }
            new BreachMap(level, terminal.zones);
            data.publish(terminal.zones);
        } catch (RuntimeException failure) {
            for (BlockPos pos : written) {
                if (level.getBlockState(pos) == terminal.plan.get(pos).defaultBlockState() && level.getBlockEntity(pos) == null)
                    level.setBlock(pos, AIR.defaultBlockState(), BreachMap.FLAGS);
            }
            throw failure;
        }
    }

    private void preflight(ServerLevel level) {
        BlockPos low = origin.offset(-X-1, -2, -Z-1), high = origin.offset(X+1, TOP+1, Z+1);
        if (!legal(level, low) || !legal(level, high)) throw new IllegalArgumentException("安全边距超出世界或建筑高度");
        for (int x = low.getX(); x <= high.getX(); x++) {
            for (int z = low.getZ(); z <= high.getZ(); z++) {
                BlockPos base = new BlockPos(x, low.getY(), z);
                if (!level.hasChunkAt(base)) throw new IllegalArgumentException("请靠近中心，确保整个安全区已加载：" + base.toShortString());
                if (level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) > low.getY())
                    throw new IllegalArgumentException("地板须高于全部地形并留两格净空：" + base.toShortString());
            }
        }
        if (!level.getEntities(null, new AABB(low.getX(), low.getY(), low.getZ(),
                high.getX() + 1, high.getY() + 1, high.getZ() + 1)).isEmpty())
            throw new IllegalArgumentException("安全区有实体，请从下方执行命令");
        for (BlockPos pos : BlockPos.betweenClosed(low, high)) {
            if (!BreachMap.empty(level, pos)) throw new IllegalArgumentException("非空区域：" + pos.toShortString());
        }
    }

    private void zone(int type, int x, int y, int z, int ex, int ey, int ez) {
        zones.add(new MapZone(type, origin.offset(x, y, z), origin.offset(ex, ey, ez)));
    }

    private void put(int x, int y, int z, Block block) {
        BlockPos pos = origin.offset(x, y, z);
        if (!zones.getFirst().covers(pos)) throw new IllegalArgumentException("蓝图超出边界：" + pos.toShortString());
        plan.put(pos, block);
    }

    private void fill(int x, int y, int z, int ex, int ey, int ez, Block block) {
        for (int i = Math.min(x, ex); i <= Math.max(x, ex); i++)
            for (int j = Math.min(y, ey); j <= Math.max(y, ey); j++)
                for (int k = Math.min(z, ez); k <= Math.max(z, ez); k++) put(i, j, k, block);
    }

    /** 凡可阻挡地面通行的结构，同时输出雷达矩形；悬空檐口、天窗等不记。 */
    private void wall(int x, int z, int ex, int ez, int h, Block block) {
        fill(x, 1, z, ex, h, ez, block);
        zone(WALL, x, 1, z, ex, h, ez);
    }

    private void deck() {
        for (int x = -X; x <= X; x++) {
            for (int z = -Z; z <= Z; z++) {
                Block tile = Math.abs(x) < 10 ? POLISHED_ANDESITE : SMOOTH_STONE;
                if (x % 8 == 0 || z % 8 == 0) tile = STONE_BRICKS;
                if (x % 8 == 0 && z % 8 == 0) tile = LAMP;
                if (Math.abs(x) == 34 || (Math.abs(z) == 38 && Math.abs(x) < 34))
                    tile = (x + z) % 6 == 0 ? LAMP : x < 0 ? WEST : EAST;
                if ((Math.abs(x) == 2 || Math.abs(x) == 4) && Math.abs(z) < 28) tile = IRON_BLOCK;
                put(x, 0, z, tile);
            }
        }
        // 全景风挡、窗间肋柱和两条连续的发光航标带。
        for (int s : new int[]{-1, 1}) {
            wall(X*s, -Z, X*s, Z, TOP, STEEL);
            wall(1-X, Z*s, X-1, Z*s, TOP, STEEL);
            for (int n = 1-Z; n < Z; n++) {
                Block pane = n % 8 == 0 ? TRIM : LIGHT_BLUE_STAINED_GLASS;
                fill(X*s, 3, n, X*s, TOP-1, n, pane);
                put(X*s, 2, n, n % 8 == 0 ? LAMP : s < 0 ? WEST : EAST);
                if (Math.abs(n) < X) {
                    fill(n, 3, Z*s, n, TOP-1, Z*s, pane);
                    put(n, 2, Z*s, n % 8 == 0 ? LAMP : TRIM);
                }
            }
        }
    }

    private void lobby(boolean attack) {
        int s = attack ? 1 : -1;
        Block paint = attack ? RED_CONCRETE : BLUE_CONCRETE;
        int z = GATE*s, back = (Z-1)*s;
        zone(attack ? ATTACK : DEFENSE, -11, 1, z+s, 11, 4, back);
        fill(-12, 6, z, 12, 6, back, STEEL);
        fill(-10, 6, z+2*s, 10, 6, back-2*s, WHITE_STAINED_GLASS);
        for (int side : new int[]{-1, 1}) {
            wall(12*side, z, 12*side, back, 6, TRIM);
            fill(12*side, 2, z+3*s, 12*side, 4, back-2*s, TINTED_GLASS);
            wall(4*side, z, 5*side, z, 5, STEEL);
            wall(11*side, z, 11*side, z, 5, STEEL);
            fill(11*side, 0, z, 11*side, 0, back, paint);
            fill(4*side, 1, z, 4*side, 4, z, LAMP);
        }
        fill(-11, 5, z, 11, 5, z, paint);
        fill(-11, 0, back, 11, 0, back, paint);
        for (int x : new int[]{-8, 0, 8}) {
            int r = x == 0 ? 3 : 2;
            zone(CURTAIN, x-r, 1, z, x+r, 4, z);
            fill(x-r, 0, z, x+r, 0, z, LAMP);
            fill(x, 6, z+2*s, x, 6, back-2*s, LAMP);
            for (int d = -2; d <= 2; d++) put(x+d, 0, z+(2+Math.abs(d))*s, paint);
        }
        // 出闸后先横向分流；第二道错位检票台把两翼与中路入口分开。
        crate(-5, 35*s-3, 11, 7, 4, paint);
        for (int side : new int[]{-1, 1}) {
            Block line = side < 0 ? WEST : EAST;
            crate(10*side-3, 28*s-2, 7, 5, 4, line);
            wall(20*side, 35*s, 24*side, 48*s, 6, STEEL);
            fill(20*side, 3, 36*s, 24*side, 5, 47*s, TINTED_GLASS);
            fill(20*side, 2, 35*s, 24*side, 2, 48*s, line);
            crate(32*side-4, 49*s-2, 9, 5, 3, line);
            crate(44*side-3, 39*s-3, 7, 7, 3, STEEL);
            wall(38*side, 55*s, 51*side, 47*s, 7, DEEPSLATE_TILES);
            fill(38*side, 4, 47*s, 51*side, 4, 47*s, line);
            fill(38*side, 5, 47*s, 51*side, 5, 47*s, LAMP);
        }
    }

    private void crate(int x, int z, int w, int d, int h, Block paint) {
        wall(x, z, x+w-1, z+d-1, h, paint);
        for (int i : new int[]{x, x+w-1}) {
            for (int k : new int[]{z, z+d-1}) {
                fill(i, 1, k, i, h, k, CHISELED_DEEPSLATE);
                put(i, h, k, h > 2 ? LAMP : IRON_BLOCK);
            }
        }
        if (w >= 4) fill(x+1, h, z, x+1, h, z+d-1, TRIM);
    }

    private void concourse() {
        // 中央换乘厅四面开门。双排廊柱之间有联络道，中央钟塔打断贯穿视线。
        for (int s : new int[]{-1, 1}) {
            for (int t : new int[]{-1, 1}) {
                wall(9*s, 4*t, 10*s, 13*t, 7, DEEPSLATE_TILES);
                fill(9*s, 3, 5*t, 10*s, 5, 12*t, CYAN_STAINED_GLASS);
                fill(9*s, 1, 4*t, 10*s, 6, 4*t, TRIM);
                fill(9*s, 6, 5*t, 10*s, 6, 12*t, LAMP);
                wall(5*s, 13*t, 8*s, 13*t, 6, STEEL);
                wall(16*s, 10*t, 18*s, 21*t, 6, STEEL);
                fill(16*s, 3, 11*t, 18*s, 5, 20*t, TINTED_GLASS);
                fill(16*s, 2, 10*t, 18*s, 2, 21*t, s < 0 ? WEST : EAST);
            }
            fill(9*s, 5, -4, 10*s, 7, 4, TRIM);
            fill(9*s, 5, -2, 10*s, 5, 2, LAMP);
            fill(-8, 5, 13*s, 8, 6, 13*s, TRIM);
            fill(-4, 5, 13*s, 4, 5, 13*s, LAMP);
        }
        fill(-11, 7, -14, 11, 7, 14, STEEL);
        for (int z = -12; z <= 12; z += 4) {
            fill(-8, 7, z, 8, 7, z+2, LIGHT_BLUE_STAINED_GLASS);
            fill(-8, 7, z, 8, 7, z, TRIM);
        }
        wall(-2, -2, 2, 2, 12, STEEL);
        for (int y : new int[]{1, 5, 8, 12}) fill(-2, y, -2, 2, y, 2, y == 5 ? LAMP : WAXED_CUT_COPPER);
        for (int s : new int[]{-1, 1}) {
            fill(-1, 9, 2*s, 1, 11, 2*s, LAMP);
            fill(0, 10, 2*s, 0, 11, 2*s, BLACK_CONCRETE);
            put(s, 10, 2*s, BLACK_CONCRETE);
            fill(2*s, 9, -1, 2*s, 11, 1, LAMP);
            fill(2*s, 10, 0, 2*s, 11, 0, BLACK_CONCRETE);
            put(2*s, 10, -s, BLACK_CONCRETE);
        }
        fill(-3, 13, -3, 3, 13, 3, DARK_PRISMARINE);
        crate(-5, 7, 4, 2, 2, WEST);
        crate(2, -9, 4, 2, 2, EAST);
        // 北侧回防廊从钟楼背后经过，南侧行李转盘迫使中路进场时换一次线。
        crate(-4, -22, 9, 3, 3, BLUE_CONCRETE);
        crate(-4, 19, 9, 3, 3, RED_CONCRETE);
        for (int s : new int[]{-1, 1}) {
            crate(20*s-2, -8, 5, 3, 3, s < 0 ? WEST : EAST);
            crate(15*s-2, -2, 5, 5, 3, s < 0 ? WEST : EAST);
            crate(10*s-2, -19, 5, 3, 3, STEEL);
        }
    }

    private void approaches() {
        for (int s : new int[]{-1, 1}) {
            Block line = s < 0 ? WEST : EAST;
            // 观景折廊：三段伸到风挡的设备舱，外线在舱头绕行，不与主入口共用门洞。
            for (int z : new int[]{-29, -3, 24}) {
                wall(44*s, z-3, 51*s, z+3, 6, STEEL);
                fill(44*s, 2, z-3, 51*s, 2, z+3, line);
                fill(44*s, 3, z-2, 44*s, 5, z+2, TINTED_GLASS);
                fill(44*s, 6, z-3, 51*s, 6, z+3, LAMP);
            }
            // 回防廊的双排站台；里侧接钟楼，外侧通往包点背门。
            crate(30*s-5, -39, 11, 4, 3, line);
            crate(34*s-3, -29, 7, 5, 3, STEEL);
            wall(22*s, -32, 25*s, -22, 6, DEEPSLATE_TILES);
            fill(22*s, 3, -31, 25*s, 5, -23, CYAN_STAINED_GLASS);
            fill(22*s, 2, -32, 25*s, 2, -22, line);
            crate(25*s-3, -17, 7, 4, 3, line);
            crate(41*s-3, -20, 7, 4, 3, STEEL);
            // 中路侧门到两翼的短接道与候车线错位。
            wall(22*s, 3, 25*s, 13, 5, STEEL);
            fill(22*s, 2, 3, 25*s, 2, 13, line);
            fill(22*s, 5, 3, 25*s, 5, 13, LAMP);
            crate(26*s-4, 26, 9, 4, 3, line);
            crate(34*s-3, 36, 7, 5, 3, STEEL);
            crate(41*s-3, 9, 7, 5, 3, line);
        }
    }

    private void site(int x, Block paint, String... glyph) {
        zone(x < 0 ? A : B, x-5, 1, -10, x+5, 3, 0);
        for (int i = -5; i <= 5; i++) {
            for (int k = -5; k <= 5; k++) {
                int r = Math.max(Math.abs(i), Math.abs(k));
                put(x+i, 0, k-5, r < 5 ? STEEL : (i*k == 0 || Math.abs(i*k) == 25) ? LAMP : paint);
            }
        }
        // 地面字标和朝南亮字牌共用点阵。
        fill(x-3, 4, -13, x+3, 10, -13, paint);
        for (int k = 0; k < 5; k++) {
            for (int i = 0; i < 5; i++) {
                if (glyph[k].charAt(i) == '#') {
                    put(x+i-2, 0, k-7, paint);
                    put(x+i-2, 9-k, -13, LAMP);
                }
            }
        }
        for (int s : new int[]{-1, 1}) wall(x+3*s, -13, x+3*s, -13, 4, STEEL);
    }

    private void freight() {
        site(-33, WEST, ".###.", "#...#", "#####", "#...#", "#...#");
        // A：货箱坪，跨线桥吊、垂挂的条纹吊具、错列集装箱与西侧绕行道。
        for (int x : new int[]{-41, -26}) {
            wall(x, -11, x+1, -10, 9, WEST);
            wall(x, 1, x+1, 2, 9, WEST);
            fill(x, 9, -11, x+1, 9, 2, STEEL);
            for (int z : new int[]{-10, 1}) fill(x, 4, z, x+1, 4, z, LAMP);
        }
        fill(-42, 10, -7, -24, 10, -5, WEST);
        for (int x = -42; x <= -24; x += 3) fill(x, 10, -7, x, 10, -5, STEEL);
        for (int x : new int[]{-36, -30}) fill(x, 6, -6, x, 9, -6, IRON_BLOCK);
        for (int x = -36; x <= -30; x++) put(x, 6, -6, x % 2 == 0 ? BLACK_CONCRETE : SHROOMLIGHT);
        crate(-38, -9, 3, 5, 3, WEST);
        crate(-30, -3, 3, 4, 2, WAXED_CUT_COPPER);
        crate(-38, 5, 7, 3, 3, STEEL);
        crate(-35, 13, 4, 10, 3, WEST);
        crate(-28, 18, 7, 3, 3, RED_TERRACOTTA);
        crate(-45, 18, 5, 3, 2, WEST);
        crate(-40, 29, 6, 3, 3, STEEL);
    }

    private void gardens() {
        site(33, EAST, "####.", "#...#", "####.", "#...#", "####.");
        // B：阶梯玻璃温室。花池和晶簇分隔内外环，东西侧门通中厅和外侧观景廊。
        for (int x : new int[]{25, 40}) {
            for (int z : new int[]{-12, -1}) {
                wall(x, z, x+1, z+4, 6, DARK_PRISMARINE);
                fill(x, 3, z+1, x+1, 5, z+3, CYAN_STAINED_GLASS);
                fill(x, 6, z, x+1, 6, z+4, LAMP);
            }
            fill(x, 5, -7, x+1, 6, -2, TRIM);
        }
        for (int x = 23; x <= 43; x++) {
            int y = 7 + Math.min(3, (10 - Math.abs(33-x)) / 2);
            fill(x, y, -14, x, y, 4, CYAN_STAINED_GLASS);
            for (int z : new int[]{-12, -7, -2, 3}) fill(x, y-1, z, x, y, z, TRIM);
        }
        planter(28, -4, 3, 5);
        planter(36, -10, 3, 4);
        planter(32, 5, 7, 3);
        planter(40, 18, 5, 3);
        planter(35, 29, 6, 3);
        // 南端候车长廊，开敞侧面与双列座椅之间可穿行。
        for (int x : new int[]{22, 35}) {
            for (int z : new int[]{14, 22, 26}) {
                wall(x, z, x+1, z+1, 5, TRIM);
                fill(x, 4, z, x+1, 4, z+1, LAMP);
            }
            fill(x, 6, 13, x+1, 6, 28, DARK_PRISMARINE);
        }
        fill(24, 6, 13, 34, 6, 28, LIGHT_BLUE_STAINED_GLASS);
        for (int z : new int[]{14, 22, 26}) fill(21, 6, z, 37, 6, z, TRIM);
        crate(29, 14, 5, 2, 2, EAST);
        crate(24, 19, 6, 2, 2, EAST);
    }

    private void planter(int x, int z, int w, int d) {
        wall(x, z, x+w-1, z+d-1, 2, MOSS_BLOCK);
        fill(x, 1, z, x+w-1, 1, z+d-1, DARK_PRISMARINE);
        int cx = x+w/2, cz = z+d/2;
        fill(cx, 2, cz, cx, 4, cz, AMETHYST_BLOCK);
        put(cx, 5, cz, LAMP);
        put(cx-1, 3, cz, PURPLE_STAINED_GLASS);
        put(cx+1, 3, cz, MAGENTA_STAINED_GLASS);
        put(x, 1, z, LAMP);
    }
}
