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

package pro.fazeclan.river.stupid_express.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * 副人格客户端本地物理预测状态上报包。
 */
public record SplitPersonalityMoveC2SPacket(
        int seq,
        double x,
        double y,
        double z,
        double vx,
        double vy,
        double vz,
        float yaw,
        float pitch,
        int movementBits,
        int selectedSlot,
        boolean onGround,
        boolean sneaking,
        boolean sprinting) implements CustomPacketPayload {

    public static final ResourceLocation PAYLOAD_ID =
            ResourceLocation.fromNamespaceAndPath("stupid_express", "split_personality_move");
    public static final Type<SplitPersonalityMoveC2SPacket> ID = new Type<>(PAYLOAD_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, SplitPersonalityMoveC2SPacket> CODEC =
            StreamCodec.ofMember(SplitPersonalityMoveC2SPacket::write, SplitPersonalityMoveC2SPacket::read);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(seq);
        buf.writeDouble(x);
        buf.writeDouble(y);
        buf.writeDouble(z);
        buf.writeDouble(vx);
        buf.writeDouble(vy);
        buf.writeDouble(vz);
        buf.writeFloat(yaw);
        buf.writeFloat(pitch);
        buf.writeVarInt(movementBits);
        buf.writeVarInt(selectedSlot);
        buf.writeBoolean(onGround);
        buf.writeBoolean(sneaking);
        buf.writeBoolean(sprinting);
    }

    public static SplitPersonalityMoveC2SPacket read(FriendlyByteBuf buf) {
        return new SplitPersonalityMoveC2SPacket(
                buf.readVarInt(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readBoolean(),
                buf.readBoolean(),
                buf.readBoolean());
    }
}
