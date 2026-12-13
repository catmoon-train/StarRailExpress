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

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

import java.util.UUID;

/**
 * 服务端把摄像头盔佩戴者的第一人称视角下发给正在观察他的记者（S2C）。
 *
 * <p>
 * 只发给「确实在看这个人」的观察者，别的玩家收不到。
 * 观察端用 {@code wearerId} 校验数据属于当前目标，避免切换目标时用错上一人的视角。
 */
public record CameraHelmetLookS2CPacket(UUID wearerId, float yaw, float pitch) implements CustomPacketPayload {

    public static final Type<CameraHelmetLookS2CPacket> ID = new Type<>(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "camera_helmet_look_sync"));

    public static final StreamCodec<FriendlyByteBuf, CameraHelmetLookS2CPacket> CODEC = StreamCodec.ofMember(
            (packet, buf) -> {
                buf.writeUUID(packet.wearerId());
                buf.writeFloat(packet.yaw());
                buf.writeFloat(packet.pitch());
            },
            buf -> new CameraHelmetLookS2CPacket(buf.readUUID(), buf.readFloat(), buf.readFloat()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
