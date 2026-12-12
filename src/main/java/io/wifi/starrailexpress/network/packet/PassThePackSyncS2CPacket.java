package io.wifi.starrailexpress.network.packet;

import io.netty.buffer.ByteBuf;
import io.wifi.starrailexpress.SRE;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

public record PassThePackSyncS2CPacket(
        boolean active,
        int stepIndex,
        int totalSteps,
        int remainingTicks,
        int timeLimit,
        List<String> currentPackRoleIds,
        String myLockedRoleId,
        int completedCount,
        int totalPlayerCount,
        List<String> groupMemberNames
) implements CustomPacketPayload {

    public static final Type<PassThePackSyncS2CPacket> TYPE =
            new Type<>(ResourceLocation.tryBuild(SRE.MOD_ID, "pass_the_pack_sync"));

    private static final StreamCodec<ByteBuf, List<String>> STRING_LIST_CODEC =
            ByteBufCodecs.collection(ArrayList::new, ByteBufCodecs.STRING_UTF8, 64);

    public static final StreamCodec<ByteBuf, PassThePackSyncS2CPacket> CODEC = new StreamCodec<>() {
        @Override
        public PassThePackSyncS2CPacket decode(ByteBuf buf) {
            return new PassThePackSyncS2CPacket(
                    ByteBufCodecs.BOOL.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    STRING_LIST_CODEC.decode(buf),
                    ByteBufCodecs.STRING_UTF8.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    STRING_LIST_CODEC.decode(buf));
        }

        @Override
        public void encode(ByteBuf buf, PassThePackSyncS2CPacket pkt) {
            ByteBufCodecs.BOOL.encode(buf, pkt.active);
            ByteBufCodecs.VAR_INT.encode(buf, pkt.stepIndex);
            ByteBufCodecs.VAR_INT.encode(buf, pkt.totalSteps);
            ByteBufCodecs.VAR_INT.encode(buf, pkt.remainingTicks);
            ByteBufCodecs.VAR_INT.encode(buf, pkt.timeLimit);
            STRING_LIST_CODEC.encode(buf, pkt.currentPackRoleIds);
            ByteBufCodecs.STRING_UTF8.encode(buf, pkt.myLockedRoleId);
            ByteBufCodecs.VAR_INT.encode(buf, pkt.completedCount);
            ByteBufCodecs.VAR_INT.encode(buf, pkt.totalPlayerCount);
            STRING_LIST_CODEC.encode(buf, pkt.groupMemberNames);
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
