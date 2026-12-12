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

package io.wifi.starrailexpress.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

/** 客户端按需请求指定玩家统计快照；携带已知 updatedAt 版本号，未变更时服务端跳过下发。 */
public record RequestPlayerStatsPayload(UUID targetPlayerUuid, long knownUpdatedAt) implements CustomPacketPayload {
    public static final Type<RequestPlayerStatsPayload> ID =
            new Type<>(ResourceLocation.fromNamespaceAndPath("starrailexpress", "request_player_stats"));
    public static final StreamCodec<FriendlyByteBuf, RequestPlayerStatsPayload> CODEC =
            CustomPacketPayload.codec(RequestPlayerStatsPayload::write, RequestPlayerStatsPayload::new);

    private RequestPlayerStatsPayload(FriendlyByteBuf buffer) {
        this(buffer.readUUID(), buffer.readBoolean() ? buffer.readVarLong() : -1L);
    }

    private void write(FriendlyByteBuf buffer) {
        buffer.writeUUID(targetPlayerUuid);
        boolean hasKnown = knownUpdatedAt >= 0L;
        buffer.writeBoolean(hasKnown);
        if (hasKnown) {
            buffer.writeVarLong(knownUpdatedAt);
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
