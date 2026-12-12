package io.wifi.starrailexpress.network.packet;

import io.netty.buffer.ByteBuf;
import io.wifi.starrailexpress.SRE;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record DualPocketSyncS2CPacket(
        boolean active,
        int remainingTicks,
        int totalWindowTicks,
        String primaryRoleId,
        String secondaryRoleId,
        boolean locked
) implements CustomPacketPayload {

    public static final Type<DualPocketSyncS2CPacket> TYPE =
            new Type<>(ResourceLocation.tryBuild(SRE.MOD_ID, "dual_pocket_sync"));

    public static final StreamCodec<ByteBuf, DualPocketSyncS2CPacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, DualPocketSyncS2CPacket::active,
            ByteBufCodecs.VAR_INT, DualPocketSyncS2CPacket::remainingTicks,
            ByteBufCodecs.VAR_INT, DualPocketSyncS2CPacket::totalWindowTicks,
            ByteBufCodecs.STRING_UTF8, DualPocketSyncS2CPacket::primaryRoleId,
            ByteBufCodecs.STRING_UTF8, DualPocketSyncS2CPacket::secondaryRoleId,
            ByteBufCodecs.BOOL, DualPocketSyncS2CPacket::locked,
            DualPocketSyncS2CPacket::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
