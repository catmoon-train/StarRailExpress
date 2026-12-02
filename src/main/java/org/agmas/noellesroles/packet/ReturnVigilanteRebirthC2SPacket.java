package org.agmas.noellesroles.packet;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

/** 返魂义警「反生」：确认出生房间；cancel 为真表示关闭页面。 */
public record ReturnVigilanteRebirthC2SPacket(int room, boolean cancel) implements CustomPacketPayload {
    public static final ResourceLocation PAYLOAD_ID =
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "return_vigilante_rebirth");
    public static final Type<ReturnVigilanteRebirthC2SPacket> ID = new Type<>(PAYLOAD_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, ReturnVigilanteRebirthC2SPacket> CODEC =
            StreamCodec.ofMember(ReturnVigilanteRebirthC2SPacket::write, ReturnVigilanteRebirthC2SPacket::read);

    public void write(FriendlyByteBuf buf) {
        buf.writeBoolean(cancel);
        buf.writeVarInt(room);
    }

    public static ReturnVigilanteRebirthC2SPacket read(FriendlyByteBuf buf) {
        boolean cancel = buf.readBoolean();
        return new ReturnVigilanteRebirthC2SPacket(buf.readVarInt(), cancel);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
