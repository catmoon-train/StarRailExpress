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
 * 全息星象浑天仪方块实体：控制星环缩放、悬浮高度、视觉模式与超频状态。
 */
public class HoloArmillaryBlockEntity extends BlockEntity {

    public static final int MODE_CENTRAL_ARMILLARY = 0;
    public static final int MODE_ARCHIVE_GLOBE = 1;
    public static final int MODE_MISSION_SPHERE = 2;
    public static final int MODE_CHANDELIER_HALO = 3;

    private float scale = 1.6f;
    private float offsetY = 3.2f;
    private int mode = MODE_CENTRAL_ARMILLARY;
    private String label = SreI18n.tr("sre.auto.6d38c887b325");
    private boolean overdrive = false;

    public HoloArmillaryBlockEntity(BlockPos pos, BlockState state) {
        super(StationBlocks.HOLO_ARMILLARY_ENTITY, pos, state);
    }

    public void configure(float scale, float offsetY, int mode, String label) {
        this.scale = Math.max(0.6f, Math.min(5.5f, scale));
        this.offsetY = Math.max(1.2f, Math.min(18.0f, offsetY));
        this.mode = mode;
        this.label = label != null ? label : "";
        sync();
    }

    public boolean toggleOverdrive() {
        this.overdrive = !this.overdrive;
        sync();
        return this.overdrive;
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
        tag.putFloat("Scale", scale);
        tag.putFloat("OffsetY", offsetY);
        tag.putInt("Mode", mode);
        tag.putString("Label", label);
        tag.putBoolean("Overdrive", overdrive);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Scale")) scale = tag.getFloat("Scale");
        if (tag.contains("OffsetY")) offsetY = tag.getFloat("OffsetY");
        if (tag.contains("Mode")) mode = tag.getInt("Mode");
        if (tag.contains("Label")) label = tag.getString("Label");
        if (tag.contains("Overdrive")) overdrive = tag.getBoolean("Overdrive");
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

    public float getScale() { return scale; }
    public float getOffsetY() { return offsetY; }
    public int getMode() { return mode; }
    public String getLabel() { return label; }
    public boolean isOverdrive() { return overdrive; }
}
