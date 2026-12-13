package io.wifi.starrailexpress.station.block;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.station.StationBlocks;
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

/**
 * 星穹启程水晶方块实体：存储右键触发指令、悬浮铭牌文本、缩放与权限模式。
 */
public class StartCrystalBlockEntity extends BlockEntity {

    private String command = "tmm:votemap";
    private String label = SreI18n.tr("sre.auto.d1278f2603b6");
    private String sublabel = SreI18n.tr("sre.auto.67dd74b8bd36");
    private boolean requireOp = false;
    private boolean runElevated = true;
    private float scale = 1.85f;

    public StartCrystalBlockEntity(BlockPos pos, BlockState state) {
        super(StationBlocks.START_CRYSTAL_ENTITY, pos, state);
    }

    public void configure(String command, String label, String sublabel,
                          boolean requireOp, boolean runElevated, float scale) {
        this.command = command != null ? command : "";
        this.label = label != null ? label : SreI18n.tr("sre.auto.e0931b4975d0");
        this.sublabel = sublabel != null ? sublabel : "";
        this.requireOp = requireOp;
        this.runElevated = runElevated;
        this.scale = Math.max(0.8f, Math.min(3.6f, scale));
        sync();
    }

    public void setCommand(String command) {
        this.command = command != null ? command.trim() : "";
        sync();
    }

    public void setLabel(String label) {
        this.label = label != null ? label : "";
        sync();
    }

    public void setRequireOp(boolean requireOp) {
        this.requireOp = requireOp;
        sync();
    }

    public void sync() {
        setChanged();
        if (level != null && !level.isClientSide) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("Command", command);
        tag.putString("Label", label);
        tag.putString("Sublabel", sublabel);
        tag.putBoolean("RequireOp", requireOp);
        tag.putBoolean("RunElevated", runElevated);
        tag.putFloat("Scale", scale);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Command")) command = tag.getString("Command");
        if (tag.contains("Label")) label = tag.getString("Label");
        if (tag.contains("Sublabel")) sublabel = tag.getString("Sublabel");
        if (tag.contains("RequireOp")) requireOp = tag.getBoolean("RequireOp");
        if (tag.contains("RunElevated")) runElevated = tag.getBoolean("RunElevated");
        if (tag.contains("Scale")) scale = tag.getFloat("Scale");
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    public String getCommand() { return command; }
    public String getLabel() { return label; }
    public String getSublabel() { return sublabel; }
    public boolean isRequireOp() { return requireOp; }
    public boolean isRunElevated() { return runElevated; }
    public float getScale() { return scale; }
}
