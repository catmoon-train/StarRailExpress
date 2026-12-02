package org.agmas.noellesroles.packet;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

/**
 * 打开或刷新「对立双刀胜出者阵营选择」界面，同步当前场上剩余平民/杀手/中立人数。
 */
public record RivalBladesOpenFactionS2CPacket(
        int civilianCount,
        int killerCount,
        int neutralCount,
        boolean openScreen
) implements CustomPacketPayload {
    public static final ResourceLocation PAYLOAD_ID = Noellesroles.id("rival_blades_open_faction");
    public static final Type<RivalBladesOpenFactionS2CPacket> ID = new Type<>(PAYLOAD_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, RivalBladesOpenFactionS2CPacket> CODEC = StreamCodec.ofMember(
            (packet, buf) -> {
                buf.writeVarInt(packet.civilianCount());
                buf.writeVarInt(packet.killerCount());
                buf.writeVarInt(packet.neutralCount());
                buf.writeBoolean(packet.openScreen());
            },
            buf -> new RivalBladesOpenFactionS2CPacket(
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readBoolean()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
