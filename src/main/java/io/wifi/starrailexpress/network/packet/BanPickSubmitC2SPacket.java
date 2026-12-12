package io.wifi.starrailexpress.network.packet;

import io.netty.buffer.ByteBuf;
import io.wifi.starrailexpress.SRE;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record BanPickSubmitC2SPacket(String roleId) implements CustomPacketPayload {

    public static final Type<BanPickSubmitC2SPacket> TYPE =
            new Type<>(ResourceLocation.tryBuild(SRE.MOD_ID, "ban_pick_submit"));

    public static final StreamCodec<ByteBuf, BanPickSubmitC2SPacket> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8,
                    BanPickSubmitC2SPacket::roleId,
                    BanPickSubmitC2SPacket::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
