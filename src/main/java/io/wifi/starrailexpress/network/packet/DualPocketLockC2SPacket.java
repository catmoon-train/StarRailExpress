package io.wifi.starrailexpress.network.packet;

import io.netty.buffer.ByteBuf;
import io.wifi.starrailexpress.SRE;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record DualPocketLockC2SPacket(int choice) implements CustomPacketPayload {

    public static final Type<DualPocketLockC2SPacket> TYPE =
            new Type<>(ResourceLocation.tryBuild(SRE.MOD_ID, "dual_pocket_lock"));

    public static final StreamCodec<ByteBuf, DualPocketLockC2SPacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, DualPocketLockC2SPacket::choice,
            DualPocketLockC2SPacket::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
