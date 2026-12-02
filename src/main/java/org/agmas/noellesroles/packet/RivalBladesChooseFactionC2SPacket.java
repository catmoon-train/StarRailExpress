package org.agmas.noellesroles.packet;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

/**
 * 客户端提交最终选择的阵营：{@code 1 = CIVILIAN}，{@code 2 = KILLER}，{@code 3 = NEUTRAL}。
 */
public record RivalBladesChooseFactionC2SPacket(int factionOrdinal) implements CustomPacketPayload {
    public static final ResourceLocation PAYLOAD_ID = Noellesroles.id("rival_blades_choose_faction");
    public static final Type<RivalBladesChooseFactionC2SPacket> ID = new Type<>(PAYLOAD_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, RivalBladesChooseFactionC2SPacket> CODEC = StreamCodec.ofMember(
            (packet, buf) -> buf.writeVarInt(packet.factionOrdinal()),
            buf -> new RivalBladesChooseFactionC2SPacket(buf.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
