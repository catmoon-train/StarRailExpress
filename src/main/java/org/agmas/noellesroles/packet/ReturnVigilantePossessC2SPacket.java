package org.agmas.noellesroles.packet;

import net.minecraft.Util;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

import java.util.UUID;

/** 返魂义警「附魂」：确认附身的玩家；cancel 为真表示关闭页面。 */
public record ReturnVigilantePossessC2SPacket(UUID target, boolean cancel) implements CustomPacketPayload {
    public static final ResourceLocation PAYLOAD_ID =
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "return_vigilante_possess");
    public static final Type<ReturnVigilantePossessC2SPacket> ID = new Type<>(PAYLOAD_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, ReturnVigilantePossessC2SPacket> CODEC =
            StreamCodec.ofMember(ReturnVigilantePossessC2SPacket::write, ReturnVigilantePossessC2SPacket::read);

    public void write(FriendlyByteBuf buf) {
        buf.writeBoolean(cancel);
        buf.writeUUID(target == null ? Util.NIL_UUID : target);
    }

    public static ReturnVigilantePossessC2SPacket read(FriendlyByteBuf buf) {
        boolean cancel = buf.readBoolean();
        UUID target = buf.readUUID();
        return new ReturnVigilantePossessC2SPacket(cancel || Util.NIL_UUID.equals(target) ? null : target, cancel);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
