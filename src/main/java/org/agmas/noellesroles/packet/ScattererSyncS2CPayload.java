package org.agmas.noellesroles.packet;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;

/** 散相客权威位置与状态校对包：由服务端每 tick 仅同步给本人用于无回弹重放预测。 */
public record ScattererSyncS2CPayload(
        int ackSeq,
        double x, double y, double z,
        float vx, float vy, float vz,
        byte surface,
        byte flags,
        short remainingTicks,
        short totalTicks
) implements CustomPacketPayload {
    public static final Type<ScattererSyncS2CPayload> ID = new Type<>(Noellesroles.id("scatterer_sync"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScattererSyncS2CPayload> CODEC = StreamCodec.ofMember(
            (msg, buf) -> {
                buf.writeVarInt(msg.ackSeq);
                buf.writeDouble(msg.x);
                buf.writeDouble(msg.y);
                buf.writeDouble(msg.z);
                buf.writeFloat(msg.vx);
                buf.writeFloat(msg.vy);
                buf.writeFloat(msg.vz);
                buf.writeByte(msg.surface);
                buf.writeByte(msg.flags);
                buf.writeShort(msg.remainingTicks);
                buf.writeShort(msg.totalTicks);
            },
            buf -> new ScattererSyncS2CPayload(
                    buf.readVarInt(),
                    buf.readDouble(), buf.readDouble(), buf.readDouble(),
                    buf.readFloat(), buf.readFloat(), buf.readFloat(),
                    buf.readByte(),
                    buf.readByte(),
                    buf.readShort(),
                    buf.readShort()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
