package org.agmas.noellesroles.packet;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;

import java.util.UUID;

public record TrueDreamStateS2CPacket(
        UUID playerUuid,
        byte stage,
        float lockedYaw,
        int phaseTicks,
        long seed,
        boolean seamlessStart,
        double startX,
        double startY,
        double startZ,
        UUID pursuer
) implements CustomPacketPayload {
    public TrueDreamStateS2CPacket(UUID playerUuid, byte stage, float lockedYaw, int phaseTicks,
                                   long seed, boolean seamlessStart, double startX, double startY, double startZ) {
        this(playerUuid, stage, lockedYaw, phaseTicks, seed, seamlessStart, startX, startY, startZ, null);
    }

    public static final Type<TrueDreamStateS2CPacket> ID = new Type<>(
            Noellesroles.id("true_dream_state"));

    public static final StreamCodec<RegistryFriendlyByteBuf, TrueDreamStateS2CPacket> CODEC =
            StreamCodec.ofMember(TrueDreamStateS2CPacket::write, TrueDreamStateS2CPacket::read);

    private void write(FriendlyByteBuf buf) {
        buf.writeUUID(playerUuid);
        buf.writeByte(stage);
        buf.writeFloat(lockedYaw);
        buf.writeVarInt(phaseTicks);
        buf.writeLong(seed);
        buf.writeBoolean(seamlessStart);
        buf.writeDouble(startX);
        buf.writeDouble(startY);
        buf.writeDouble(startZ);
        if (pursuer != null) buf.writeUUID(pursuer);
    }

    private static TrueDreamStateS2CPacket read(FriendlyByteBuf buf) {
        return new TrueDreamStateS2CPacket(
                buf.readUUID(),
                buf.readByte(),
                buf.readFloat(),
                buf.readVarInt(),
                buf.readLong(),
                buf.readBoolean(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readableBytes() >= 16 ? buf.readUUID() : null
        );
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
