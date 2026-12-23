package org.agmas.noellesroles.packet;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;

/** 仅告知本次诡域成员应跟随哪个实体，不依赖客户端猜测职业或场上杨间的数量。 */
public record GhostEyeCenterS2CPacket(int ownerId) implements CustomPacketPayload {
    public static final Type<GhostEyeCenterS2CPacket> ID = new Type<>(Noellesroles.id("ghost_eye_center"));
    public static final StreamCodec<FriendlyByteBuf, GhostEyeCenterS2CPacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, GhostEyeCenterS2CPacket::ownerId, GhostEyeCenterS2CPacket::new);

    @Override
    public Type<GhostEyeCenterS2CPacket> type() { return ID; }
}
