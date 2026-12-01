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
 * 远程附身/共用身体移动输入包。
 * 控制端客户端每 tick 发送当前输入位掩码、朝向与快捷栏槽位，服务端据此驱动宿主体移动。
 *
 * <p>{@code stop=true} 表示主动请求结束操控（仅操纵师模式有效）。
 *
 * <p>{@code selectedSlot}: 0..8 同步快捷栏槽位；-1 表示保持不变。
 */
public record ManipulatorControlInputC2SPacket(
        int movementBits,
        float yaw,
        float pitch,
        int selectedSlot,
        boolean stop) implements CustomPacketPayload {

    public static final int BIT_FORWARD = 1;
    public static final int BIT_BACK = 2;
    public static final int BIT_LEFT = 4;
    public static final int BIT_RIGHT = 8;
    public static final int BIT_JUMP = 16;
    public static final int BIT_SPRINT = 32;
    public static final int BIT_USE = 64;
    public static final int BIT_SNEAK = 128;
    public static final int BIT_ATTACK = 256;

    public static final ResourceLocation PAYLOAD_ID =
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "manipulator_control_input");
    public static final CustomPacketPayload.Type<ManipulatorControlInputC2SPacket> ID =
            new CustomPacketPayload.Type<>(PAYLOAD_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, ManipulatorControlInputC2SPacket> CODEC =
            StreamCodec.ofMember(ManipulatorControlInputC2SPacket::write, ManipulatorControlInputC2SPacket::read);

    public ManipulatorControlInputC2SPacket(int movementBits, float yaw, float pitch, boolean stop) {
        this(movementBits, yaw, pitch, -1, stop);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(this.movementBits);
        buf.writeFloat(this.yaw);
        buf.writeFloat(this.pitch);
        buf.writeVarInt(this.selectedSlot);
        buf.writeBoolean(this.stop);
    }

    public static ManipulatorControlInputC2SPacket read(FriendlyByteBuf buf) {
        return new ManipulatorControlInputC2SPacket(
                buf.readVarInt(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readVarInt(),
                buf.readBoolean());
    }
}
