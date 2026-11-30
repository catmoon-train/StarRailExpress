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

package io.wifi.starrailexpress.content.vote.network;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 把服务端当前职业池快照（JSON）同步给客户端，保证投票界面展示数据包修改后的池子。 */
public record RolePoolSyncS2CPacket(String json) implements CustomPacketPayload {

    private static final int MAX_JSON_LENGTH = 1 << 20;

    public static final Type<RolePoolSyncS2CPacket> TYPE = new Type<>(SRE.id("role_pool_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RolePoolSyncS2CPacket> CODEC = StreamCodec.of(
            (buf, packet) -> buf.writeUtf(packet.json, MAX_JSON_LENGTH),
            buf -> new RolePoolSyncS2CPacket(buf.readUtf(MAX_JSON_LENGTH)));

    @Override
    public Type<RolePoolSyncS2CPacket> type() {
        return TYPE;
    }
}
