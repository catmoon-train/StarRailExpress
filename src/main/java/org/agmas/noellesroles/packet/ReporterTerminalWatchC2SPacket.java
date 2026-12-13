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
 * 记者终端告诉服务端「我现在在看谁」（C2S）。
 *
 * <p>
 * 服务端据此建立观察关系：只有真正被观察的摄像头盔佩戴者才会被要求上报视角，
 * 观察者才能收到该佩戴者的第一人称画面。切换目标 / 关闭终端时各发一次，
 * 属于低频包，不用节流。
 */
public record ReporterTerminalWatchC2SPacket(boolean watching, UUID targetId) implements CustomPacketPayload {

    public static final Type<ReporterTerminalWatchC2SPacket> ID = new Type<>(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "reporter_terminal_watch"));

    public static final StreamCodec<FriendlyByteBuf, ReporterTerminalWatchC2SPacket> CODEC = StreamCodec.ofMember(
            (packet, buf) -> {
                buf.writeBoolean(packet.watching());
                buf.writeUUID(packet.targetId());
            },
            buf -> new ReporterTerminalWatchC2SPacket(buf.readBoolean(), buf.readUUID()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
