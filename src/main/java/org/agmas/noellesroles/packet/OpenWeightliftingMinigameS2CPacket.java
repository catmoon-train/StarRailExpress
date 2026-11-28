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

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;

/**
 * 服务端 -> 客户端：打开举重器材小游戏界面。
 */
public record OpenWeightliftingMinigameS2CPacket(BlockPos benchPos, boolean hasExerciseTask)
        implements CustomPacketPayload {

    public static final Type<OpenWeightliftingMinigameS2CPacket> ID = new Type<>(
            Noellesroles.id("open_weightlifting_minigame"));

    public static final StreamCodec<FriendlyByteBuf, OpenWeightliftingMinigameS2CPacket> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, OpenWeightliftingMinigameS2CPacket::benchPos,
            ByteBufCodecs.BOOL, OpenWeightliftingMinigameS2CPacket::hasExerciseTask,
            OpenWeightliftingMinigameS2CPacket::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
