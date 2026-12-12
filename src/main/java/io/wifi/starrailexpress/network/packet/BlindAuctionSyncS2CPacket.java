package io.wifi.starrailexpress.network.packet;

import io.netty.buffer.ByteBuf;
import io.wifi.starrailexpress.SRE;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.*;

public record BlindAuctionSyncS2CPacket(
        boolean active,
        boolean resultShown,
        int batchIndex,
        int totalBatches,
        int remainingTicks,
        int timeLimit,
        int myChips,
        int mySelectedLot,
        int myBidAmount,
        List<LotEntry> currentLots,
        Map<String, String> wonRoles
) implements CustomPacketPayload {

    public record LotEntry(
            int lotIndex,
            String roleId,
            int winningBid,
            String winnerName
    ) {
        public static final StreamCodec<ByteBuf, LotEntry> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, LotEntry::lotIndex,
                ByteBufCodecs.STRING_UTF8, LotEntry::roleId,
                ByteBufCodecs.VAR_INT, LotEntry::winningBid,
                ByteBufCodecs.STRING_UTF8, LotEntry::winnerName,
                LotEntry::new);
    }

    public static final Type<BlindAuctionSyncS2CPacket> TYPE =
            new Type<>(ResourceLocation.tryBuild(SRE.MOD_ID, "blind_auction_sync"));

    private static final StreamCodec<ByteBuf, List<LotEntry>> LOT_LIST_CODEC =
            ByteBufCodecs.collection(ArrayList::new, LotEntry.CODEC, 32);

    private static final StreamCodec<ByteBuf, Map<String, String>> WON_MAP_CODEC =
            ByteBufCodecs.map(LinkedHashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.STRING_UTF8, 128);

    public static final StreamCodec<ByteBuf, BlindAuctionSyncS2CPacket> CODEC = new StreamCodec<>() {
        @Override
        public BlindAuctionSyncS2CPacket decode(ByteBuf buf) {
            return new BlindAuctionSyncS2CPacket(
                    ByteBufCodecs.BOOL.decode(buf),
                    ByteBufCodecs.BOOL.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    LOT_LIST_CODEC.decode(buf),
                    WON_MAP_CODEC.decode(buf));
        }

        @Override
        public void encode(ByteBuf buf, BlindAuctionSyncS2CPacket pkt) {
            ByteBufCodecs.BOOL.encode(buf, pkt.active);
            ByteBufCodecs.BOOL.encode(buf, pkt.resultShown);
            ByteBufCodecs.VAR_INT.encode(buf, pkt.batchIndex);
            ByteBufCodecs.VAR_INT.encode(buf, pkt.totalBatches);
            ByteBufCodecs.VAR_INT.encode(buf, pkt.remainingTicks);
            ByteBufCodecs.VAR_INT.encode(buf, pkt.timeLimit);
            ByteBufCodecs.VAR_INT.encode(buf, pkt.myChips);
            ByteBufCodecs.VAR_INT.encode(buf, pkt.mySelectedLot);
            ByteBufCodecs.VAR_INT.encode(buf, pkt.myBidAmount);
            LOT_LIST_CODEC.encode(buf, pkt.currentLots);
            WON_MAP_CODEC.encode(buf, pkt.wonRoles);
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
