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
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.agmas.noellesroles.game.train.TrainRuntime;
import org.agmas.noellesroles.game.train.TrainRuntime.DepartureInfo;
import org.agmas.noellesroles.init.ModSceneBlocks;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 时刻表锚点：每 5 tick 采样一次当前游玩区内的发车班次并同步给客户端，
 * 渲染器只负责把每一条画成「A班次：还有 xx 秒」这样的文字。
 *
 * <p>班次属于派生数据，不写脏数据、不标脏区块，避免保存世界时反复重写区块；
 * 只有数值真正变化时才把状态推给追踪中的客户端。
 */
public class TrainTimetableBlockEntity extends BlockEntity {
    /** 面板最多显示的班次数，避免文字溢出薄板。 */
    public static final int MAX_ROWS = 3;

    private DepartureInfo[] schedule = new DepartureInfo[0];
    private int tickCounter;

    public TrainTimetableBlockEntity(BlockPos pos, BlockState state) {
        super(ModSceneBlocks.TRAIN_TIMETABLE_ENTITY, pos, state);
    }

    /** 当前游玩区内的班次（按剩余时间升序）。 */
    public DepartureInfo[] getSchedule() {
        return schedule;
    }

    private void setSchedule(List<DepartureInfo> values, boolean forceSync) {
        if (!forceSync && values.size() == schedule.length) {
            boolean same = true;
            for (int i = 0; i < values.size(); i++) {
                if (!schedule[i].equals(values.get(i))) {
                    same = false;
                    break;
                }
            }
            if (same) {
                return;
            }
        }
        schedule = values.toArray(new DepartureInfo[0]);
        // 参考 CameraBlockEntity.syncToClient()：必须 setChanged() 才会让原版发出
        // ClientboundBlockEntityDataPacket，把班次数据真正推给追踪中的客户端；
        // 只调 sendBlockUpdated 不会同步方块实体数据，客户端会一直显示空班次。
        this.setChanged();
        if (level != null && !level.isClientSide && level.isLoaded(getBlockPos())) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(getBlockPos(), state, state, Block.UPDATE_CLIENTS);
        }
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, TrainTimetableBlockEntity be) {
        // 倒计时按秒变化，每 5 tick 采样一次；TrainRuntime 内部只做一次线性扫描。
        if (be.tickCounter++ % 5 != 0) {
            return;
        }
        List<DepartureInfo> values = TrainRuntime.departureSchedule(
                level instanceof ServerLevel serverLevel ? serverLevel : null);
        if (values.size() > MAX_ROWS) {
            values = values.subList(0, MAX_ROWS);
        }
        // 每 20 次采样（约 5 秒）强制发一次全量同步：客户端 BE 在地图复制 / 重进世界后会
        // 重建为空数组，此时服务端数据没变化，靠「数值变化才发」会永远补不到客户端。
        be.setSchedule(values, be.tickCounter % 20 == 0);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ListTag list = new ListTag();
        for (DepartureInfo info : schedule) {
            CompoundTag entry = new CompoundTag();
            entry.putString("L", String.valueOf(info.label()));
            entry.putInt("S", info.seconds());
            list.add(entry);
        }
        tag.put("Schedule", list);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ListTag list = tag.getList("Schedule", Tag.TAG_COMPOUND);
        if (list.isEmpty() && tag.contains("Countdowns")) {
            // 兼容上一版：只有倒计时数字时按 A/B/C 顺序恢复。
            ListTag old = tag.getList("Countdowns", Tag.TAG_COMPOUND);
            int count = Math.min(old.size(), MAX_ROWS);
            DepartureInfo[] restored = new DepartureInfo[count];
            for (int i = 0; i < count; i++) {
                restored[i] = new DepartureInfo((char) ('A' + i), old.getCompound(i).getInt("S"));
            }
            schedule = restored;
            return;
        }
        int count = Math.min(list.size(), MAX_ROWS);
        DepartureInfo[] restored = new DepartureInfo[count];
        for (int i = 0; i < count; i++) {
            CompoundTag entry = list.getCompound(i);
            String label = entry.getString("L");
            char letter = label.isEmpty() ? (char) ('A' + i) : label.charAt(0);
            restored[i] = new DepartureInfo(letter, entry.getInt("S"));
        }
        schedule = restored;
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
