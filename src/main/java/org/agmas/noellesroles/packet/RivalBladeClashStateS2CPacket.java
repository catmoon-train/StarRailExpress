package org.agmas.noellesroles.packet;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

/**
 * 向拼刀角力中的双方玩家实时同步 AB 角力条、提示按键与倒计时。
 */
public record RivalBladeClashStateS2CPacket(
        boolean active,
        int gauge,
        int remainingTicks,
        int maxTicks,
        int expectedInput,
        int streak,
        String opponentName,
        int mySide
) implements CustomPacketPayload {
    public static final ResourceLocation PAYLOAD_ID = Noellesroles.id("rival_blade_clash_state");
    public static final Type<RivalBladeClashStateS2CPacket> ID = new Type<>(PAYLOAD_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, RivalBladeClashStateS2CPacket> CODEC = StreamCodec.ofMember(
            (packet, buf) -> {
                buf.writeBoolean(packet.active());
                buf.writeVarInt(packet.gauge());
                buf.writeVarInt(packet.remainingTicks());
                buf.writeVarInt(packet.maxTicks());
                buf.writeVarInt(packet.expectedInput());
                buf.writeVarInt(packet.streak());
                buf.writeUtf(packet.opponentName());
                buf.writeVarInt(packet.mySide());
            },
            buf -> new RivalBladeClashStateS2CPacket(
                    buf.readBoolean(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readUtf(),
                    buf.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
