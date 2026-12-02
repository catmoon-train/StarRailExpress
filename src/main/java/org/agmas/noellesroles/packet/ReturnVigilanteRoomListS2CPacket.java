package org.agmas.noellesroles.packet;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

import java.util.ArrayList;
import java.util.List;

/** 返魂义警「反生」：服务端下发可选房间编号。 */
public record ReturnVigilanteRoomListS2CPacket(List<Integer> rooms) implements CustomPacketPayload {
    public static final ResourceLocation PAYLOAD_ID =
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "return_vigilante_room_list");
    public static final Type<ReturnVigilanteRoomListS2CPacket> ID = new Type<>(PAYLOAD_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, ReturnVigilanteRoomListS2CPacket> CODEC =
            StreamCodec.ofMember(ReturnVigilanteRoomListS2CPacket::write, ReturnVigilanteRoomListS2CPacket::read);

    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(rooms.size());
        for (int room : rooms) {
            buf.writeVarInt(room);
        }
    }

    public static ReturnVigilanteRoomListS2CPacket read(FriendlyByteBuf buf) {
        int size = buf.readVarInt();
        List<Integer> result = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            result.add(buf.readVarInt());
        }
        return new ReturnVigilanteRoomListS2CPacket(result);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
