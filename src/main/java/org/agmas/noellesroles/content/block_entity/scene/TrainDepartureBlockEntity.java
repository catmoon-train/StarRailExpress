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
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.agmas.noellesroles.game.train.TrainRuntime;
import org.agmas.noellesroles.init.ModSceneBlocks;
import org.jetbrains.annotations.Nullable;

/** 列车出发点：保存选择的模型文件、发车间隔与绑定好的终点坐标。 */
public class TrainDepartureBlockEntity extends BlockEntity {
    public static final int DEFAULT_INTERVAL_SECONDS = 30;
    public static final int MIN_INTERVAL_SECONDS = 2;
    public static final int MAX_INTERVAL_SECONDS = 180;

    private String modelFile = "";
    private int intervalSeconds = DEFAULT_INTERVAL_SECONDS;
    private boolean reversed;
    private @Nullable BlockPos destination;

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
        return destination;
    }

    public boolean isReversed() {
        return reversed;
    }

    public void setConfig(String modelFile, int intervalSeconds, boolean reversed) {
        this.modelFile = modelFile == null ? "" : modelFile;
        this.intervalSeconds = Mth.clamp(intervalSeconds, MIN_INTERVAL_SECONDS, MAX_INTERVAL_SECONDS);
        this.reversed = reversed;
        setChanged();
        TrainRuntime.forget(getBlockPos());
    }

    public void setDestination(@Nullable BlockPos destination) {
        this.destination = destination == null ? null : destination.immutable();
        setChanged();
        TrainRuntime.forget(getBlockPos());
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
        if (destination != null) {
            tag.putInt("DestX", destination.getX());
            tag.putInt("DestY", destination.getY());
            tag.putInt("DestZ", destination.getZ());
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        modelFile = tag.getString("ModelFile");
        intervalSeconds = Mth.clamp(tag.getInt("IntervalSeconds"), MIN_INTERVAL_SECONDS, MAX_INTERVAL_SECONDS);
        reversed = tag.getBoolean("Reversed");
        destination = tag.contains("DestX")
                ? new BlockPos(tag.getInt("DestX"), tag.getInt("DestY"), tag.getInt("DestZ"))
                : null;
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
