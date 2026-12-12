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

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

import java.util.UUID;

/**
 * 怨灵附身状态同步（S2C，只发给怨灵本人）。
 *
 * <p>{@code possessing=true}：怨灵已触发修饰符并附身在 {@code targetUuid} 身上，
 * {@code targetName} 为被附身玩家的玩家名；
 * {@code possessing=false}：附身已解除（目标死亡 / 自身复活 / 游戏结束等）。
 */
public record VengefulSpiritStateS2CPacket(boolean possessing, UUID targetUuid, String targetName)
        implements CustomPacketPayload {
    public static final ResourceLocation PAYLOAD_ID = Noellesroles.id("vengeful_spirit_state");
    public static final Type<VengefulSpiritStateS2CPacket> ID = new Type<>(PAYLOAD_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, VengefulSpiritStateS2CPacket> CODEC = StreamCodec.ofMember(
            (packet, buf) -> {
                buf.writeBoolean(packet.possessing());
                UUID uuid = packet.targetUuid();
                buf.writeBoolean(uuid != null);
                if (uuid != null) {
                    buf.writeUUID(uuid);
                }
                buf.writeUtf(packet.targetName() == null ? "" : packet.targetName(), 64);
            },
            buf -> {
                boolean possessing = buf.readBoolean();
                UUID uuid = buf.readBoolean() ? buf.readUUID() : null;
                String name = buf.readUtf(64);
                return new VengefulSpiritStateS2CPacket(possessing, uuid, name);
            });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
