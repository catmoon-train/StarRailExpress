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
 * 科幻交互终端台方块实体：存储终端标题、副标题、交互动作与棱晶强调色。
 */
public class TechTerminalBlockEntity extends BlockEntity {

    private String label = SreI18n.tr("sre.auto.e2707e1bf85b");
    private String sublabel = SreI18n.tr("sre.auto.8c08cd7f24a9");
    private String action = "directory";
    private int accentColor = 0x66E5FF;

    public TechTerminalBlockEntity(BlockPos pos, BlockState state) {
        super(StationBlocks.TECH_TERMINAL_ENTITY, pos, state);
    }

    public void configure(String label, String sublabel, String action, int accentColor) {
        this.label = label != null ? label : SreI18n.tr("sre.auto.e0e570339ab6");
        this.sublabel = sublabel != null ? sublabel : "";
        this.action = action != null ? action : "directory";
        this.accentColor = accentColor;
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
        tag.putString("Label", label);
        tag.putString("Sublabel", sublabel);
        tag.putString("Action", action);
        tag.putInt("AccentColor", accentColor);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Label")) label = tag.getString("Label");
        if (tag.contains("Sublabel")) sublabel = tag.getString("Sublabel");
        if (tag.contains("Action")) action = tag.getString("Action");
        if (tag.contains("AccentColor")) accentColor = tag.getInt("AccentColor");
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

    public String getLabel() { return label; }
    public String getSublabel() { return sublabel; }
    public String getAction() { return action; }
    public int getAccentColor() { return accentColor; }
}
