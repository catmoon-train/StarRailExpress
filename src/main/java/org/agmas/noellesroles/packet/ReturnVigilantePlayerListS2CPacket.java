package org.agmas.noellesroles.packet;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 返魂义警「附魂」：服务端下发可选玩家，客户端用头像列表展示。 */
public record ReturnVigilantePlayerListS2CPacket(List<UUID> targets) implements CustomPacketPayload {
    public static final ResourceLocation PAYLOAD_ID =
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "return_vigilante_player_list");
    public static final Type<ReturnVigilantePlayerListS2CPacket> ID = new Type<>(PAYLOAD_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, ReturnVigilantePlayerListS2CPacket> CODEC =
            StreamCodec.ofMember(ReturnVigilantePlayerListS2CPacket::write, ReturnVigilantePlayerListS2CPacket::read);

    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(targets.size());
        for (UUID target : targets) {
            buf.writeUUID(target);
        }
    }

    public static ReturnVigilantePlayerListS2CPacket read(FriendlyByteBuf buf) {
        int size = buf.readVarInt();
        List<UUID> result = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            result.add(buf.readUUID());
        }
        return new ReturnVigilantePlayerListS2CPacket(result);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
