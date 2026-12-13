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

/**
 * 摄像头盔佩戴者把自己当前的第一人称视角上报给服务端（C2S）。
 *
 * <p>
 * 只有「正被记者终端观察」时才会发这个包（服务端会告诉佩戴者有人在看），
 * 且客户端自身做了节流：一 tick 最多一次，视角没变就不发。
 * 因此没人观察时带宽占用为 0。
 *
 * <p>
 * 上报的 yaw 是「回绕后」的偏航角（[-180, 180)），pitch 是俯仰角（[-90, 90]）。
 * 两者都和佩戴者自己第一人称看到的方向完全一致，观察端按角度插值即可还原。
 */
public record CameraHelmetLookC2SPacket(float yaw, float pitch) implements CustomPacketPayload {

    public static final Type<CameraHelmetLookC2SPacket> ID = new Type<>(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "camera_helmet_look"));

    public static final StreamCodec<FriendlyByteBuf, CameraHelmetLookC2SPacket> CODEC = StreamCodec.ofMember(
            (packet, buf) -> {
                buf.writeFloat(packet.yaw());
                buf.writeFloat(packet.pitch());
            },
            buf -> new CameraHelmetLookC2SPacket(buf.readFloat(), buf.readFloat()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
