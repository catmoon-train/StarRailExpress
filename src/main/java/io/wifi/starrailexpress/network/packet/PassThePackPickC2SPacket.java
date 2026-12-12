package io.wifi.starrailexpress.network.packet;

import io.netty.buffer.ByteBuf;
import io.wifi.starrailexpress.SRE;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record PassThePackPickC2SPacket(int candidateIndex) implements CustomPacketPayload {

    public static final Type<PassThePackPickC2SPacket> TYPE =
            new Type<>(ResourceLocation.tryBuild(SRE.MOD_ID, "pass_the_pack_pick"));

    public static final StreamCodec<ByteBuf, PassThePackPickC2SPacket> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT,
                    PassThePackPickC2SPacket::candidateIndex,
                    PassThePackPickC2SPacket::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
