package io.wifi.starrailexpress.station.block;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.station.StationBlocks;
import io.wifi.starrailexpress.station.gen.StationZone;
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
 * 星穹量子传送阵方块实体：支持固定单目标传送与空间站 12 分区循环选址传送。
 */
public class WarpPadBlockEntity extends BlockEntity {

    public static final int COLOR_CYAN = 0;
    public static final int COLOR_VIOLET = 1;
    public static final int COLOR_SILVER = 2;
    public static final int COLOR_GOLD = 3;

    private String targetLabel = SreI18n.tr("sre.auto.0b7262c696be");
    private int targetX = 0;
    private int targetY = 66;
    private int targetZ = 0;
    private float targetYaw = 180.0f;
    private float radius = 2.0f;
    private int colorMode = COLOR_CYAN;
    private boolean multiZone = false;
    private int originX = 0;
    private int originY = 64;
    private int originZ = 0;
    private int selectedZone = 2;

    public WarpPadBlockEntity(BlockPos pos, BlockState state) {
        super(StationBlocks.WARP_PAD_ENTITY, pos, state);
    }

    public void configureSingle(String targetLabel, BlockPos targetPos, float targetYaw, float radius, int colorMode) {
        this.targetLabel = targetLabel != null ? targetLabel : SreI18n.tr("sre.auto.9f10f69c231a");
        this.targetX = targetPos.getX();
        this.targetY = targetPos.getY();
        this.targetZ = targetPos.getZ();
        this.targetYaw = targetYaw;
        this.radius = Math.max(0.8f, Math.min(8.0f, radius));
        this.colorMode = colorMode;
        this.multiZone = false;
        sync();
    }

    public void configureMultiZone(BlockPos origin, int initialZoneIndex, float radius, int colorMode) {
        this.originX = origin.getX();
        this.originY = origin.getY();
        this.originZ = origin.getZ();
        this.multiZone = true;
        this.radius = Math.max(1.2f, Math.min(8.0f, radius));
        this.colorMode = colorMode;
        this.selectedZone = Math.floorMod(initialZoneIndex, StationZone.values().length);
        applySelectedZone();
        sync();
    }

    public void cycleTargetZone() {
        this.selectedZone = (this.selectedZone + 1) % StationZone.values().length;
        applySelectedZone();
        sync();
    }

    private void applySelectedZone() {
        StationZone zone = StationZone.byIndex(this.selectedZone);
        BlockPos dest = zone.resolveTarget(new BlockPos(originX, originY, originZ));
        this.targetLabel = zone.displayName;
        this.targetX = dest.getX();
        this.targetY = dest.getY();
        this.targetZ = dest.getZ();
        this.targetYaw = zone.yaw;
    }

    public BlockPos resolveDestination() {
        return new BlockPos(targetX, targetY, targetZ);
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
        tag.putString("TargetLabel", targetLabel);
        tag.putInt("TargetX", targetX);
        tag.putInt("TargetY", targetY);
        tag.putInt("TargetZ", targetZ);
        tag.putFloat("TargetYaw", targetYaw);
        tag.putFloat("Radius", radius);
        tag.putInt("ColorMode", colorMode);
        tag.putBoolean("MultiZone", multiZone);
        tag.putInt("OriginX", originX);
        tag.putInt("OriginY", originY);
        tag.putInt("OriginZ", originZ);
        tag.putInt("SelectedZone", selectedZone);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("TargetLabel")) targetLabel = tag.getString("TargetLabel");
        if (tag.contains("TargetX")) targetX = tag.getInt("TargetX");
        if (tag.contains("TargetY")) targetY = tag.getInt("TargetY");
        if (tag.contains("TargetZ")) targetZ = tag.getInt("TargetZ");
        if (tag.contains("TargetYaw")) targetYaw = tag.getFloat("TargetYaw");
        if (tag.contains("Radius")) radius = tag.getFloat("Radius");
        if (tag.contains("ColorMode")) colorMode = tag.getInt("ColorMode");
        if (tag.contains("MultiZone")) multiZone = tag.getBoolean("MultiZone");
        if (tag.contains("OriginX")) originX = tag.getInt("OriginX");
        if (tag.contains("OriginY")) originY = tag.getInt("OriginY");
        if (tag.contains("OriginZ")) originZ = tag.getInt("OriginZ");
        if (tag.contains("SelectedZone")) selectedZone = tag.getInt("SelectedZone");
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

    public String getTargetLabel() { return targetLabel; }
    public float getTargetYaw() { return targetYaw; }
    public float getRadius() { return radius; }
    public int getColorMode() { return colorMode; }
    public boolean isMultiZone() { return multiZone; }
}
