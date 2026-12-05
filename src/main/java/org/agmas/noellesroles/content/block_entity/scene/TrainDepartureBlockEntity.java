/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package org.agmas.noellesroles.content.block_entity.scene;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.agmas.noellesroles.game.train.TrainRuntime;
import org.agmas.noellesroles.init.ModSceneBlocks;
import org.jetbrains.annotations.Nullable;

/** 列车出发点：保存选择的模型文件、发车间隔与绑定好的终点坐标。 */
public class TrainDepartureBlockEntity extends BlockEntity {
    public static final int DEFAULT_INTERVAL_SECONDS = 30;
    public static final int MIN_INTERVAL_SECONDS = 2;
    /** 发车间隔上限：20 分钟 = 1200 秒。 */
    public static final int MAX_INTERVAL_SECONDS = 1200;
    /** 行驶速度，单位：格/刻（0.75 约等于 15 格/秒）。 */
    public static final float DEFAULT_SPEED = 0.75F;
    public static final float MIN_SPEED = 0.05F;
    public static final float MAX_SPEED = 3.0F;

    private String modelFile = "";
    private int intervalSeconds = DEFAULT_INTERVAL_SECONDS;
    private boolean reversed;
    private float speed = DEFAULT_SPEED;
    /**
     * 终点相对本方块坐标的偏移，而不是绝对坐标。
     *
     * <p>整区复制（{@code BlockCopyUtils.copyLayer}、{@code FastMapPaster}、编辑器剪贴板）
     * 只会改写方块实体 NBT 顶层的 x/y/z，NBT 内部的绝对坐标会原样保留，
     * 导致复制到游玩区的出发点仍然驶向模板区里的终点。存相对偏移后，
     * 出发点被复制到哪，终点就跟着落在同一块复制区域里。
     */
    private @Nullable BlockPos destinationOffset;

    public TrainDepartureBlockEntity(BlockPos pos, BlockState state) {
        super(ModSceneBlocks.TRAIN_DEPARTURE_ENTITY, pos, state);
    }

    public String getModelFile() {
        return modelFile;
    }

    public int getIntervalSeconds() {
        return Mth.clamp(intervalSeconds, MIN_INTERVAL_SECONDS, MAX_INTERVAL_SECONDS);
    }

    public int getIntervalTicks() {
        return getIntervalSeconds() * 20;
    }

    public @Nullable BlockPos getDestination() {
        return destinationOffset == null ? null : getBlockPos().offset(destinationOffset);
    }

    public boolean isReversed() {
        return reversed;
    }

    /** 行驶速度，单位：格/刻。 */
    public float getSpeed() {
        return Mth.clamp(speed, MIN_SPEED, MAX_SPEED);
    }

    /** 行驶速度，单位：格/秒，供界面显示与输入。 */
    public float getSpeedPerSecond() {
        return getSpeed() * 20.0F;
    }

    public void setConfig(String modelFile, int intervalSeconds, boolean reversed, float speedPerTick) {
        this.modelFile = modelFile == null ? "" : modelFile;
        this.intervalSeconds = Mth.clamp(intervalSeconds, MIN_INTERVAL_SECONDS, MAX_INTERVAL_SECONDS);
        this.reversed = reversed;
        this.speed = Mth.clamp(speedPerTick, MIN_SPEED, MAX_SPEED);
        markUpdated();
        TrainRuntime.forget(getBlockPos());
    }

    public void setDestination(@Nullable BlockPos destination) {
        this.destinationOffset = destination == null ? null : destination.subtract(getBlockPos()).immutable();
        markUpdated();
        TrainRuntime.forget(getBlockPos());
    }

    /** 标记脏数据并把方块实体同步给客户端（界面需要用 bound 状态决定预览按钮是否可用）。 */
    private void markUpdated() {
        setChanged();
        Level level = getLevel();
        if (level == null || level.isClientSide || !level.isLoaded(getBlockPos())) {
            return;
        }
        level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    /** 由方块实体的 ticker 驱动；只登记配置，列车的推进交给全局调度。 */
    public static void serverTick(Level level, BlockPos pos, BlockState state, TrainDepartureBlockEntity be) {
        if (level instanceof ServerLevel serverLevel) {
            TrainRuntime.tickDeparture(serverLevel, pos, be);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("ModelFile", modelFile);
        tag.putInt("IntervalSeconds", intervalSeconds);
        tag.putBoolean("Reversed", reversed);
        tag.putFloat("Speed", speed);
        if (destinationOffset != null) {
            tag.putInt("DestOffX", destinationOffset.getX());
            tag.putInt("DestOffY", destinationOffset.getY());
            tag.putInt("DestOffZ", destinationOffset.getZ());
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        modelFile = tag.getString("ModelFile");
        intervalSeconds = Mth.clamp(tag.getInt("IntervalSeconds"), MIN_INTERVAL_SECONDS, MAX_INTERVAL_SECONDS);
        reversed = tag.getBoolean("Reversed");
        speed = tag.contains("Speed") ? Mth.clamp(tag.getFloat("Speed"), MIN_SPEED, MAX_SPEED) : DEFAULT_SPEED;
        if (tag.contains("DestOffX")) {
            destinationOffset = new BlockPos(tag.getInt("DestOffX"), tag.getInt("DestOffY"),
                    tag.getInt("DestOffZ"));
        } else if (tag.contains("DestX")) {
            // 旧存档存的是绝对坐标，这里换算成相对偏移；已被复制过的旧地图需要重新绑定一次。
            destinationOffset = new BlockPos(tag.getInt("DestX"), tag.getInt("DestY"), tag.getInt("DestZ"))
                    .subtract(getBlockPos()).immutable();
        } else {
            destinationOffset = null;
        }
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }
}
