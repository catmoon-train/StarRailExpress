package org.agmas.noellesroles.packet;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

public record ChalkDrawC2SPacket(
        byte action,
        boolean offhand,
        byte chalkTypeOrdinal,
        boolean strokeStart,
        boolean entityAttached,
        int targetEntityId,
        float x,
        float y,
        float z,
        float nx,
        float ny,
        float nz,
        boolean connected,
        float prevX,
        float prevY,
        float prevZ) implements CustomPacketPayload {

    public static final byte ACTION_DRAW = 0;
    public static final byte ACTION_SWITCH_COLOR = 1;

    public static final ResourceLocation PAYLOAD_ID = Noellesroles.id("chalk_draw");
    public static final Type<ChalkDrawC2SPacket> ID = new Type<>(PAYLOAD_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, ChalkDrawC2SPacket> CODEC = StreamCodec.ofMember(
            (pkt, buf) -> {
                buf.writeByte(pkt.action());
                buf.writeBoolean(pkt.offhand());
                buf.writeByte(pkt.chalkTypeOrdinal());
                buf.writeBoolean(pkt.strokeStart());
                buf.writeBoolean(pkt.entityAttached());
                buf.writeVarInt(pkt.targetEntityId());
                buf.writeFloat(pkt.x());
                buf.writeFloat(pkt.y());
                buf.writeFloat(pkt.z());
                buf.writeFloat(pkt.nx());
                buf.writeFloat(pkt.ny());
                buf.writeFloat(pkt.nz());
                buf.writeBoolean(pkt.connected());
                if (pkt.connected()) {
                    buf.writeFloat(pkt.prevX());
                    buf.writeFloat(pkt.prevY());
                    buf.writeFloat(pkt.prevZ());
                }
            },
            buf -> {
                byte action = buf.readByte();
                boolean offhand = buf.readBoolean();
                byte typeOrdinal = buf.readByte();
                boolean strokeStart = buf.readBoolean();
                boolean entityAttached = buf.readBoolean();
                int targetEntityId = buf.readVarInt();
                float x = buf.readFloat();
                float y = buf.readFloat();
                float z = buf.readFloat();
                float nx = buf.readFloat();
                float ny = buf.readFloat();
                float nz = buf.readFloat();
                boolean connected = buf.readBoolean();
                float prevX = connected ? buf.readFloat() : 0.0F;
                float prevY = connected ? buf.readFloat() : 0.0F;
                float prevZ = connected ? buf.readFloat() : 0.0F;
                return new ChalkDrawC2SPacket(action, offhand, typeOrdinal, strokeStart, entityAttached,
                        targetEntityId, x, y, z, nx, ny, nz, connected, prevX, prevY, prevZ);
            });

    public static ChalkDrawC2SPacket draw(boolean offhand, int typeOrdinal, boolean strokeStart,
            boolean entityAttached, int targetEntityId,
            float x, float y, float z, float nx, float ny, float nz,
            boolean connected, float prevX, float prevY, float prevZ) {
        return new ChalkDrawC2SPacket(ACTION_DRAW, offhand, (byte) typeOrdinal, strokeStart, entityAttached,
                targetEntityId, x, y, z, nx, ny, nz, connected, prevX, prevY, prevZ);
    }

    public static ChalkDrawC2SPacket switchColor(boolean offhand) {
        return new ChalkDrawC2SPacket(ACTION_SWITCH_COLOR, offhand, (byte) 0, false, false, -1,
                0, 0, 0, 0, 1, 0, false, 0, 0, 0);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
