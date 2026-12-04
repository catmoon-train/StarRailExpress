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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.agmas.noellesroles.game.train.TrainRuntime;
import org.agmas.noellesroles.init.ModSceneBlocks;
import org.jetbrains.annotations.Nullable;

/**
 * 时刻表锚点：每 5 tick 采样一次「距下一班发车还有几秒」并同步给客户端，渲染器只做展示。
 *
 * <p>倒计时属于派生数据，不写脏数据、不标脏区块，避免保存世界时反复重写区块。
 */
public class TrainTimetableBlockEntity extends BlockEntity {
    /** -1 表示当前没有已配置的班次。 */
    private int nextSeconds = -1;
    private int tickCounter;

    public TrainTimetableBlockEntity(BlockPos pos, BlockState state) {
        super(ModSceneBlocks.TRAIN_TIMETABLE_ENTITY, pos, state);
    }

    public int getNextSeconds() {
        return nextSeconds;
    }

    private void setNextSeconds(int seconds) {
        if (this.nextSeconds == seconds) {
            return;
        }
        this.nextSeconds = seconds;
        // 倒计时是每秒都会变的"派生数据"，不进存档、也不标脏 chunk：
        // 每 tick/每秒 setChanged() 会让区块一直处于 unsaved，保存世界时反复重写同一批区块。
        // 参考 DisplayBlockEntityBase / CameraBlockEntity，只把状态推给追踪中的客户端。
        if (level != null && !level.isClientSide && level.isLoaded(getBlockPos())) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(getBlockPos(), state, state, net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
        }
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, TrainTimetableBlockEntity be) {
        // 倒计时按秒变化，每 5 tick 采样一次即可，避免每个时刻表每 tick 都做一次全局查询。
        if (be.tickCounter++ % 5 != 0) {
            return;
        }
        long ticks = TrainRuntime.nextDepartureTicks();
        int seconds = ticks < 0 ? -1 : (int) ((ticks + 19L) / 20L);
        be.setNextSeconds(seconds);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("NextSeconds", nextSeconds);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        nextSeconds = tag.getInt("NextSeconds");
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
