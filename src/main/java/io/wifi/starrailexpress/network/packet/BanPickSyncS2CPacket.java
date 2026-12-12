package io.wifi.starrailexpress.network.packet;

import io.netty.buffer.ByteBuf;
import io.wifi.starrailexpress.SRE;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.*;

public record BanPickSyncS2CPacket(
        boolean active,
        int remainingTicks,
        int totalTimeLimit,
        List<String> candidateRoleIds,
        Map<String, Integer> voteCounts,
        String myBanRoleId,
        int votedPlayerCount,
        int totalPlayerCount,
        boolean resultShown,
        List<String> bannedRoleIds
) implements CustomPacketPayload {

    public static final Type<BanPickSyncS2CPacket> TYPE =
            new Type<>(ResourceLocation.tryBuild(SRE.MOD_ID, "ban_pick_sync"));

    private static final StreamCodec<ByteBuf, List<String>> STRING_LIST_CODEC =
            ByteBufCodecs.collection(ArrayList::new, ByteBufCodecs.STRING_UTF8, 256);

    private static final StreamCodec<ByteBuf, Map<String, Integer>> VOTE_MAP_CODEC =
            ByteBufCodecs.map(HashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.VAR_INT, 256);

    public static final StreamCodec<ByteBuf, BanPickSyncS2CPacket> CODEC = new StreamCodec<>() {
        @Override
        public BanPickSyncS2CPacket decode(ByteBuf buf) {
            return new BanPickSyncS2CPacket(
                    ByteBufCodecs.BOOL.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    STRING_LIST_CODEC.decode(buf),
                    VOTE_MAP_CODEC.decode(buf),
                    ByteBufCodecs.STRING_UTF8.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.BOOL.decode(buf),
                    STRING_LIST_CODEC.decode(buf));
        }

        @Override
        public void encode(ByteBuf buf, BanPickSyncS2CPacket pkt) {
            ByteBufCodecs.BOOL.encode(buf, pkt.active);
            ByteBufCodecs.VAR_INT.encode(buf, pkt.remainingTicks);
            ByteBufCodecs.VAR_INT.encode(buf, pkt.totalTimeLimit);
            STRING_LIST_CODEC.encode(buf, pkt.candidateRoleIds);
            VOTE_MAP_CODEC.encode(buf, pkt.voteCounts);
            ByteBufCodecs.STRING_UTF8.encode(buf, pkt.myBanRoleId);
            ByteBufCodecs.VAR_INT.encode(buf, pkt.votedPlayerCount);
            ByteBufCodecs.VAR_INT.encode(buf, pkt.totalPlayerCount);
            ByteBufCodecs.BOOL.encode(buf, pkt.resultShown);
            STRING_LIST_CODEC.encode(buf, pkt.bannedRoleIds);
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
