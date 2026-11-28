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

package org.agmas.noellesroles.packet;

import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;

import java.util.UUID;

/**
 * 服务端 -> 客户端：同步玩家是否正躺在举重器材上（用于客户端维持躺姿）。
 */
public record WeightliftingPoseS2CPacket(UUID playerId, boolean lying) implements CustomPacketPayload {

    public static final Type<WeightliftingPoseS2CPacket> ID = new Type<>(
            Noellesroles.id("weightlifting_pose"));

    public static final StreamCodec<FriendlyByteBuf, WeightliftingPoseS2CPacket> CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, WeightliftingPoseS2CPacket::playerId,
            ByteBufCodecs.BOOL, WeightliftingPoseS2CPacket::lying,
            WeightliftingPoseS2CPacket::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
