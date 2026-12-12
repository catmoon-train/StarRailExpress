package io.wifi.starrailexpress.network.packet;

import io.netty.buffer.ByteBuf;
import io.wifi.starrailexpress.SRE;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

public record WhiteElephantSyncS2CPacket(
        boolean active,
        int remainingTicks,
        int turnTimeLimit,
        String activePlayerUuid,
        String activePlayerName,
        int forbiddenSlot,
        int maxSteals,
        List<SlotEntry> slots,
        List<String> turnQueueNames
) implements CustomPacketPayload {

    public record SlotEntry(
            int slotIndex,
            boolean revealed,
            String roleId,
            String ownerUuid,
            String ownerName,
            int stealCount
    ) {
        public static final StreamCodec<ByteBuf, SlotEntry> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, SlotEntry::slotIndex,
                ByteBufCodecs.BOOL, SlotEntry::revealed,
                ByteBufCodecs.STRING_UTF8, SlotEntry::roleId,
                ByteBufCodecs.STRING_UTF8, SlotEntry::ownerUuid,
                ByteBufCodecs.STRING_UTF8, SlotEntry::ownerName,
                ByteBufCodecs.VAR_INT, SlotEntry::stealCount,
                SlotEntry::new);
    }

    public static final Type<WhiteElephantSyncS2CPacket> TYPE =
            new Type<>(ResourceLocation.tryBuild(SRE.MOD_ID, "white_elephant_sync"));

    private static final StreamCodec<ByteBuf, List<SlotEntry>> SLOT_LIST_CODEC =
            ByteBufCodecs.collection(ArrayList::new, SlotEntry.CODEC, 128);

    private static final StreamCodec<ByteBuf, List<String>> STRING_LIST_CODEC =
            ByteBufCodecs.collection(ArrayList::new, ByteBufCodecs.STRING_UTF8, 128);

    public static final StreamCodec<ByteBuf, WhiteElephantSyncS2CPacket> CODEC = new StreamCodec<>() {
        @Override
        public WhiteElephantSyncS2CPacket decode(ByteBuf buf) {
            return new WhiteElephantSyncS2CPacket(
                    ByteBufCodecs.BOOL.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.STRING_UTF8.decode(buf),
                    ByteBufCodecs.STRING_UTF8.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    SLOT_LIST_CODEC.decode(buf),
                    STRING_LIST_CODEC.decode(buf));
        }

        @Override
        public void encode(ByteBuf buf, WhiteElephantSyncS2CPacket pkt) {
            ByteBufCodecs.BOOL.encode(buf, pkt.active);
            ByteBufCodecs.VAR_INT.encode(buf, pkt.remainingTicks);
            ByteBufCodecs.VAR_INT.encode(buf, pkt.turnTimeLimit);
            ByteBufCodecs.STRING_UTF8.encode(buf, pkt.activePlayerUuid);
            ByteBufCodecs.STRING_UTF8.encode(buf, pkt.activePlayerName);
            ByteBufCodecs.VAR_INT.encode(buf, pkt.forbiddenSlot);
            ByteBufCodecs.VAR_INT.encode(buf, pkt.maxSteals);
            SLOT_LIST_CODEC.encode(buf, pkt.slots);
            STRING_LIST_CODEC.encode(buf, pkt.turnQueueNames);
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
