package org.agmas.noellesroles.game.roles.neutral.roulette_devil;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import io.wifi.starrailexpress.index.TMMBlocks;
import org.agmas.noellesroles.content.block.DevilRouletteTable;
import org.agmas.noellesroles.init.ModBlocks;

/** 在远离列车的空区块生成封闭黑室；仅清除自己事先确认全为空气的范围。 */
final class RouletteDevilRoom {
    private static final int HALF_WIDTH = 6;
    private static final int CEILING_OFFSET = 7;
    final ServerLevel level;
    final BlockPos floor;
    final AABB bounds;
    final boolean alreadyForced;
    private RouletteDevilRoom(ServerLevel level, BlockPos floor) {
        this.level = level; this.floor = floor;
        bounds = new AABB(floor).inflate(HALF_WIDTH, 0, HALF_WIDTH).expandTowards(0, CEILING_OFFSET, 0);
        ChunkPos chunk = new ChunkPos(floor);
        alreadyForced = level.getForcedChunks().contains(chunk.toLong());
        level.setChunkForced(chunk.x, chunk.z, true);
    }
    BlockPos table() { return floor.above(); }
    BlockPos seat(boolean front) { return table().relative(Direction.NORTH, front ? 2 : -2); }
    static RouletteDevilRoom create(ServerLevel level) {
        int y = Math.min(280, level.getMaxBuildHeight() - 10);
        for (int slot = 0; slot < 128; slot++) {
            BlockPos floor = new BlockPos(240008 + slot * 32, y, 240008);
            if (!level.getWorldBorder().isWithinBounds(floor)) continue;
            boolean empty = true;
            for (BlockPos p : BlockPos.betweenClosed(floor.offset(-HALF_WIDTH, 0, -HALF_WIDTH),
                    floor.offset(HALF_WIDTH, CEILING_OFFSET, HALF_WIDTH))) {
                if (!level.getBlockState(p).isAir()) { empty = false; break; }
            }
            if (!empty) continue;
            RouletteDevilRoom room = new RouletteDevilRoom(level, floor);
            room.build(); return room;
        }
        return null;
    }
    private void build() {
        for (int x = -HALF_WIDTH; x <= HALF_WIDTH; x++) for (int z = -HALF_WIDTH; z <= HALF_WIDTH; z++) {
            for (int y = 0; y <= CEILING_OFFSET; y++) {
                if (y == 0 || y == CEILING_OFFSET || Math.abs(x) == HALF_WIDTH || Math.abs(z) == HALF_WIDTH)
                    set(floor.offset(x, y, z), (y == 0 && (x + z) % 3 == 0 ? Blocks.POLISHED_DEEPSLATE : Blocks.BLACK_CONCRETE));
            }
        }
        // 桌边两盏灯笼提供稳定暖光，支座不占座位和桌面操作区域。
        for (int x : new int[]{-2, 2}) {
            set(floor.offset(x, 1, 0), Blocks.POLISHED_DEEPSLATE);
            set(floor.offset(x, 2, 0), Blocks.LANTERN);
        }
        level.setBlock(table(), ModBlocks.DEVIL_ROULETTE_TABLE.defaultBlockState(), Block.UPDATE_CLIENTS);
        DevilRouletteTable.placeStructure(level, table(), Direction.NORTH);
        set(seat(true), TMMBlocks.BAR_STOOL); set(seat(false), TMMBlocks.BAR_STOOL);
    }
    private void set(BlockPos p, Block b) { level.setBlock(p, b.defaultBlockState(), Block.UPDATE_CLIENTS); }
    void clear() {
        for (BlockPos p : BlockPos.betweenClosed(floor.offset(-HALF_WIDTH, 0, -HALF_WIDTH),
                floor.offset(HALF_WIDTH, CEILING_OFFSET, HALF_WIDTH)))
            level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS);
        if (!alreadyForced) { ChunkPos chunk = new ChunkPos(floor); level.setChunkForced(chunk.x, chunk.z, false); }
    }
}
