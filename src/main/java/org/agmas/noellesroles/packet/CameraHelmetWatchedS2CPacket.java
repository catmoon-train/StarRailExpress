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
 * 服务端告诉摄像头盔佩戴者「现在有没有人在通过记者终端看你」（S2C）。
 *
 * <p>
 * 佩戴者据此决定要不要上报自己的第一人称视角：
 * 没人看的时候一个包都不发，有人看的时候才按需上报。
 * 这样「没人观察」的常见情况下这条链路的带宽占用为 0。
 */
public record CameraHelmetWatchedS2CPacket(boolean watched) implements CustomPacketPayload {

    public static final Type<CameraHelmetWatchedS2CPacket> ID = new Type<>(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "camera_helmet_watched"));

    public static final StreamCodec<FriendlyByteBuf, CameraHelmetWatchedS2CPacket> CODEC = StreamCodec.ofMember(
            (packet, buf) -> buf.writeBoolean(packet.watched()),
            buf -> new CameraHelmetWatchedS2CPacket(buf.readBoolean()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
