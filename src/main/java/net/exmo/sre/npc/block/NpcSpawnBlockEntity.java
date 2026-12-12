package net.exmo.sre.npc.block;

import io.wifi.starrailexpress.index.SREBlocks;
import net.exmo.sre.npc.data.NpcConfigData;
import net.exmo.sre.npc.data.NpcWaypoint;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 地图 NPC 生成点方块实体：保存该点位绑定的 {@link NpcConfigData} 并自动同步给客户端渲染预览。
 */
public class NpcSpawnBlockEntity extends BlockEntity {

    private NpcConfigData config = new NpcConfigData();
    private BlockPos anchorPos;

    public NpcSpawnBlockEntity(BlockPos pos, BlockState state) {
        super(SREBlocks.NPC_SPAWN_BLOCK_ENTITY, pos, state);
        this.anchorPos = pos;
        this.config.persistentLobby = false;
        this.config.normalize();
    }

    public NpcConfigData getConfig() {
        return config;
    }

    public void setConfig(NpcConfigData newConfig) {
        if (newConfig == null) return;
        this.config = newConfig.copy();
        this.config.persistentLobby = false;
        this.config.normalize();
        this.anchorPos = this.worldPosition;
        syncToClients();
    }

    public void setAnchorPos(BlockPos pos) {
        this.anchorPos = pos;
        setChanged();
    }

    public void loadConfigAndTranslateFromTag(CompoundTag tag, BlockPos currentPos) {
        if (tag == null) return;
        if (tag.contains("NpcConfigJson")) {
            this.config = NpcConfigData.fromJson(tag.getString("NpcConfigJson"));
            this.config.persistentLobby = false;
        }
        if (tag.contains("AnchorX") && tag.contains("AnchorY") && tag.contains("AnchorZ")) {
            int ax = tag.getInt("AnchorX");
            int ay = tag.getInt("AnchorY");
            int az = tag.getInt("AnchorZ");
            int dx = currentPos.getX() - ax;
            int dy = currentPos.getY() - ay;
            int dz = currentPos.getZ() - az;
            if (dx != 0 || dy != 0 || dz != 0) {
                List<NpcWaypoint> shifted = new ArrayList<>(config.waypoints.size());
                for (NpcWaypoint wp : config.waypoints) {
                    shifted.add(wp.offset(dx, dy, dz));
                }
                config.waypoints = shifted;
            }
        }
        this.anchorPos = currentPos;
        this.config.normalize();
        syncToClients();
    }

    public void syncToClients() {
        setChanged();
        if (level != null && !level.isClientSide()) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        config.persistentLobby = false;
        tag.putString("NpcConfigJson", config.toJson());
        BlockPos anchor = anchorPos != null ? anchorPos : worldPosition;
        tag.putInt("AnchorX", anchor.getX());
        tag.putInt("AnchorY", anchor.getY());
        tag.putInt("AnchorZ", anchor.getZ());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("NpcConfigJson")) {
            this.config = NpcConfigData.fromJson(tag.getString("NpcConfigJson"));
            this.config.persistentLobby = false;
        }
        if (tag.contains("AnchorX") && tag.contains("AnchorY") && tag.contains("AnchorZ")) {
            this.anchorPos = new BlockPos(tag.getInt("AnchorX"), tag.getInt("AnchorY"), tag.getInt("AnchorZ"));
        } else {
            this.anchorPos = worldPosition;
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
