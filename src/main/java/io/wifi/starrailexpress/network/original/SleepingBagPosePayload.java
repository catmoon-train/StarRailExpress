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

package io.wifi.starrailexpress.network.original;

import io.wifi.starrailexpress.SRE;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.UUID;

/**
 * 服务端 -> 客户端：同步某位玩家是否正躺在睡袋里（客户端据此维持 {@code Pose.SLEEPING} 躺姿）。
 * 服务端在开始 / 结束躺卧时广播给同维度的所有玩家。
 */
public record SleepingBagPosePayload(UUID playerId, boolean lying) implements CustomPacketPayload {
    public static final Type<SleepingBagPosePayload> ID = new Type<>(SRE.id("sleeping_bag_pose"));
    public static final StreamCodec<FriendlyByteBuf, SleepingBagPosePayload> CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, SleepingBagPosePayload::playerId,
            ByteBufCodecs.BOOL, SleepingBagPosePayload::lying,
            SleepingBagPosePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
