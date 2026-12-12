package io.wifi.starrailexpress.network.packet;

import io.netty.buffer.ByteBuf;
import io.wifi.starrailexpress.SRE;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record RoleRotationRerollC2SPacket() implements CustomPacketPayload {

    public static final Type<RoleRotationRerollC2SPacket> TYPE =
            new Type<>(ResourceLocation.tryBuild(SRE.MOD_ID, "role_rotation_reroll"));

    public static final StreamCodec<ByteBuf, RoleRotationRerollC2SPacket> CODEC =
            StreamCodec.unit(new RoleRotationRerollC2SPacket());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
