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
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

/**
 * 远程操控离散即时动作包（点击/按键边沿即刻发送，零 tick 等待）。
 */
public record RemoteControlActionC2SPacket(
        int actionOrdinal,
        int targetEntityId,
        float yaw,
        float pitch,
        int extra) implements CustomPacketPayload {

    public enum Action {
        ATTACK,
        USE_START,
        USE_RELEASE,
        DROP_ONE,
        DROP_ALL,
        SWAP_OFFHAND,
        USE_ABILITY,
        GUN_SHOOT,
        KNIFE_STAB,
        SELECT_SLOT;

        public static Action byOrdinal(int ordinal) {
            Action[] values = values();
            if (ordinal < 0 || ordinal >= values.length) {
                return ATTACK;
            }
            return values[ordinal];
        }
    }

    public static final ResourceLocation PAYLOAD_ID =
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "remote_control_action");
    public static final CustomPacketPayload.Type<RemoteControlActionC2SPacket> ID =
            new CustomPacketPayload.Type<>(PAYLOAD_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, RemoteControlActionC2SPacket> CODEC =
            StreamCodec.ofMember(RemoteControlActionC2SPacket::write, RemoteControlActionC2SPacket::read);

    public RemoteControlActionC2SPacket(Action action, int targetEntityId, float yaw, float pitch, int extra) {
        this(action.ordinal(), targetEntityId, yaw, pitch, extra);
    }

    public Action action() {
        return Action.byOrdinal(actionOrdinal);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(this.actionOrdinal);
        buf.writeVarInt(this.targetEntityId);
        buf.writeFloat(this.yaw);
        buf.writeFloat(this.pitch);
        buf.writeVarInt(this.extra);
    }

    public static RemoteControlActionC2SPacket read(FriendlyByteBuf buf) {
        return new RemoteControlActionC2SPacket(
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readVarInt());
    }
}
