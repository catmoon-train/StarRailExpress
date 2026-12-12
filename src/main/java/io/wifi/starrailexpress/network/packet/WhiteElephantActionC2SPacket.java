package io.wifi.starrailexpress.network.packet;

import io.netty.buffer.ByteBuf;
import io.wifi.starrailexpress.SRE;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record WhiteElephantActionC2SPacket(int actionType, int targetIndex) implements CustomPacketPayload {

    public static final int ACTION_FLIP = 0;
    public static final int ACTION_STEAL = 1;

    public static final Type<WhiteElephantActionC2SPacket> TYPE =
            new Type<>(ResourceLocation.tryBuild(SRE.MOD_ID, "white_elephant_action"));

    public static final StreamCodec<ByteBuf, WhiteElephantActionC2SPacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, WhiteElephantActionC2SPacket::actionType,
            ByteBufCodecs.VAR_INT, WhiteElephantActionC2SPacket::targetIndex,
            WhiteElephantActionC2SPacket::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
