package io.wifi.starrailexpress.network.packet;

import io.netty.buffer.ByteBuf;
import io.wifi.starrailexpress.SRE;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record BlindAuctionBidC2SPacket(int lotIndex, int amount) implements CustomPacketPayload {

    public static final Type<BlindAuctionBidC2SPacket> TYPE =
            new Type<>(ResourceLocation.tryBuild(SRE.MOD_ID, "blind_auction_bid"));

    public static final StreamCodec<ByteBuf, BlindAuctionBidC2SPacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BlindAuctionBidC2SPacket::lotIndex,
            ByteBufCodecs.VAR_INT, BlindAuctionBidC2SPacket::amount,
            BlindAuctionBidC2SPacket::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
