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
 * 服务端 -> 被控宿主客户端的平滑运动与状态同步包。
 * 替代每 tick 的硬 teleport，避免宿主端视角抖动与延迟。
 */
public record RemoteControlHostSyncS2CPacket(
        double x,
        double y,
        double z,
        double vx,
        double vy,
        double vz,
        float yaw,
        float pitch,
        boolean sneaking,
        boolean sprinting,
        int selectedSlot,
        int ackSeq,
        boolean forceCorrection,
        float stamina) implements CustomPacketPayload {

    public RemoteControlHostSyncS2CPacket(
            double x,
            double y,
            double z,
            double vx,
            double vy,
            double vz,
            float yaw,
            float pitch,
            boolean sneaking,
            boolean sprinting,
            int selectedSlot) {
        this(x, y, z, vx, vy, vz, yaw, pitch, sneaking, sprinting, selectedSlot, 0, false, -1f);
    }

    public static final ResourceLocation PAYLOAD_ID =
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "remote_control_host_sync");
    public static final CustomPacketPayload.Type<RemoteControlHostSyncS2CPacket> ID =
            new CustomPacketPayload.Type<>(PAYLOAD_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, RemoteControlHostSyncS2CPacket> CODEC =
            StreamCodec.ofMember(RemoteControlHostSyncS2CPacket::write, RemoteControlHostSyncS2CPacket::read);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeDouble(x);
        buf.writeDouble(y);
        buf.writeDouble(z);
        buf.writeDouble(vx);
        buf.writeDouble(vy);
        buf.writeDouble(vz);
        buf.writeFloat(yaw);
        buf.writeFloat(pitch);
        buf.writeBoolean(sneaking);
        buf.writeBoolean(sprinting);
        buf.writeVarInt(selectedSlot);
        buf.writeVarInt(ackSeq);
        buf.writeBoolean(forceCorrection);
        buf.writeFloat(stamina);
    }

    public static RemoteControlHostSyncS2CPacket read(FriendlyByteBuf buf) {
        return new RemoteControlHostSyncS2CPacket(
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readBoolean(),
                buf.readBoolean(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readBoolean(),
                buf.readFloat());
    }
}
