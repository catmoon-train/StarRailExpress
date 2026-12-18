package org.agmas.noellesroles.game.modes.breach.map;

import io.wifi.starrailexpress.mapsystem.MapPackageCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

import static org.agmas.noellesroles.game.modes.breach.map.MapZone.*;

/** 保留旧入口名。命令和自动开局均读取 tools/breach/generate_terminal.py 生成的浮港悬城。 */
final class AuroraTerminal {
    static final int WIDTH = 105, HEIGHT = 24, DEPTH = 113;
    static final int ENTRY_Z = 50;
    static final String SIZE = WIDTH + "×" + DEPTH;
    static final BlockPos DEFAULT = new BlockPos(99948, 100, 99944);
    private static MapPackageCodec.MapPackage cached;

    static MapPackageCodec.MapPackage read() throws IOException {
        if (cached != null) return cached;
        try (var input = AuroraTerminal.class.getResourceAsStream("/breach/skyharbor.sremap")) {
            if (input == null) throw new IOException("缺少浮港悬城地图包");
            var pkg = MapPackageCodec.decode(input.readAllBytes());
            var m = pkg.manifest();
            var payload = pkg.blocks();
            if (!"skyharbor".equals(m.id) || m.breachZones == null || m.breachZones.isEmpty()
                    || payload == null || payload.sizeX != WIDTH || payload.sizeY != HEIGHT || payload.sizeZ != DEPTH
                    || !DEFAULT.equals(new BlockPos(m.defaultOrigin.x, m.defaultOrigin.y, m.defaultOrigin.z)))
                throw new IOException("地图包尺寸或坐标错误");
            return cached = pkg;
        }
    }

    static List<MapZone> zones(BlockPos origin) throws IOException {
        return read().manifest().breachZones.stream().map(a -> new MapZone(a[0], origin.offset(a[1], a[2], a[3]),
                origin.offset(a[4], a[5], a[6]))).toList();
    }

    static BlockState[] blocks() throws IOException {
        var payload = read().blocks();
        var blocks = new BlockState[(int) payload.volume()];
        Arrays.fill(blocks, Blocks.AIR.defaultBlockState());
        var palette = payload.resolvePalette();
        for (int i = 1; i < palette.length; i++) {
            if (palette[i].isAir()) throw new IOException("浮港悬城方块无法解析：" + payload.palette.get(i));
        }
        for (var section : payload.sections) {
            for (int i = 0; i < 4096; i++) {
                int x = section.sx*16+(i&15), y = section.sy*16+(i>>8), z = section.sz*16+((i>>4)&15);
                if (x >= WIDTH || y >= HEIGHT || z >= DEPTH) continue;
                blocks[(y*DEPTH+z)*WIDTH+x] = palette[section.paletteIndexAt(x&15, y&15, z&15)];
            }
        }
        return blocks;
    }

    static BlockPos position(BlockPos origin, int i) {
        return origin.offset(i%WIDTH, i/(WIDTH*DEPTH), i/WIDTH%DEPTH);
    }

    static void generate(ServerLevel level, BlockPos center, BreachData data) {
        if (!legal(level, center)) throw new IllegalArgumentException("地板中心超出世界");
        BlockPos origin = center.offset(-WIDTH/2, 0, -DEPTH/2);
        List<MapZone> layout;
        BlockState[] plan;
        try {
            layout = zones(origin);
            plan = blocks();
            if (data.custom || !data.active.isEmpty() && !data.active.equals(zones(data.active.getFirst().min())))
                throw new IllegalArgumentException("已有自定义或旧版场地，不能覆盖其发布配置");
        } catch (IOException e) {
            throw new IllegalArgumentException("地图包读取失败", e);
        }
        validate(level, layout);
        preflight(level, origin.offset(-1, -2, -1), origin.offset(WIDTH, HEIGHT, DEPTH));
        int cursor = 0;
        try {
            for (; cursor < plan.length; cursor++) {
                if (plan[cursor].isAir()) continue;
                BlockPos pos = position(origin, cursor);
                if (!BreachMap.empty(level, pos) || !level.setBlock(pos, plan[cursor], BreachMap.FLAGS))
                    throw new IllegalArgumentException("写入失败，已中止：" + pos.toShortString());
            }
            new BreachMap(level, layout);
            data.install(layout);
        } catch (RuntimeException failure) {
            for (int i = 0; i < cursor; i++) {
                if (plan[i].isAir()) continue;
                BlockPos pos = position(origin, i);
                if (level.getBlockState(pos) == plan[i] && level.getBlockEntity(pos) == null)
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), BreachMap.FLAGS);
            }
            throw failure;
        }
    }

    private static void preflight(ServerLevel level, BlockPos low, BlockPos high) {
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
}
