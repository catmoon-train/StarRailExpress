package net.exmo.sre.npc.runtime;

import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.mapsystem.MapPackageManifest;
import net.exmo.sre.npc.block.NpcSpawnBlock;
import net.exmo.sre.npc.block.NpcSpawnBlockEntity;
import net.exmo.sre.npc.data.NpcConfigData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 扫描世界或地图区域内的 {@link NpcSpawnBlockEntity}（通过区块 BlockEntity 索引高效扫描）。
 */
public final class NpcMapScanner {

    private NpcMapScanner() {
    }

    public static List<MapPackageManifest.NpcSpawnEntry> scanArea(ServerLevel level, AABB box) {
        List<MapPackageManifest.NpcSpawnEntry> result = new ArrayList<>();
        if (level == null || box == null || MapPackageManifest.isDegenerate(box)) {
            return result;
        }

        int minChunkX = (int) Math.floor(box.minX) >> 4;
        int maxChunkX = (int) Math.floor(box.maxX) >> 4;
        int minChunkZ = (int) Math.floor(box.minZ) >> 4;
        int maxChunkZ = (int) Math.floor(box.maxZ) >> 4;

        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                if (!level.hasChunk(cx, cz)) continue;
                LevelChunk chunk = level.getChunk(cx, cz);
                for (Map.Entry<BlockPos, BlockEntity> entry : chunk.getBlockEntities().entrySet()) {
                    BlockEntity be = entry.getValue();
                    if (!(be instanceof NpcSpawnBlockEntity npcBe)) continue;
                    BlockPos pos = entry.getKey();
                    if (pos.getX() < box.minX || pos.getX() > box.maxX
                            || pos.getY() < box.minY || pos.getY() > box.maxY
                            || pos.getZ() < box.minZ || pos.getZ() > box.maxZ) {
                        continue;
                    }
                    BlockState state = chunk.getBlockState(pos);
                    float yaw = state.hasProperty(NpcSpawnBlock.FACING)
                            ? state.getValue(NpcSpawnBlock.FACING).toYRot()
                            : 0.0f;
                    NpcConfigData cfg = npcBe.getConfig().copy();
                    cfg.persistentLobby = false;
                    result.add(new MapPackageManifest.NpcSpawnEntry(
                            pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, yaw, cfg));
                }
            }
        }
        return result;
    }

    public static List<MapPackageManifest.NpcSpawnEntry> scanWorldAreas(ServerLevel level, AreasWorldComponent areas) {
        if (areas == null) return List.of();
        AABB box = areas.getPlayArea();
        if (MapPackageManifest.isDegenerate(box)) {
            box = areas.getResetPasteArea();
        }
        return scanArea(level, box);
    }
}
