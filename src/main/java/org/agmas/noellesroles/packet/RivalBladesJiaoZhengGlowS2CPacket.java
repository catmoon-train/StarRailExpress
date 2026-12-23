package org.agmas.noellesroles.packet;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

/**
 * 「角争」发光仅发给施法者本人：客户端在持续时间内本地高亮其他存活玩家，
 * 不向其他玩家广播任何发光效果。
 */
public record RivalBladesJiaoZhengGlowS2CPacket(int durationTicks) implements CustomPacketPayload {
    public static final ResourceLocation PAYLOAD_ID = Noellesroles.id("rival_blades_jiao_zheng_glow");
    public static final Type<RivalBladesJiaoZhengGlowS2CPacket> ID = new Type<>(PAYLOAD_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, RivalBladesJiaoZhengGlowS2CPacket> CODEC = StreamCodec
            .ofMember(
                    (packet, buf) -> buf.writeVarInt(packet.durationTicks()),
                    buf -> new RivalBladesJiaoZhengGlowS2CPacket(buf.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
