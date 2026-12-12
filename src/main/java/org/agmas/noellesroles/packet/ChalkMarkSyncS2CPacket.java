package org.agmas.noellesroles.packet;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkMark;
import org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkType;

import java.util.ArrayList;
import java.util.List;

public record ChalkMarkSyncS2CPacket(byte mode, List<ChalkMark> marks) implements CustomPacketPayload {

    public static final byte MODE_ADD = 0;
    public static final byte MODE_FULL_SNAPSHOT = 1;
    public static final byte MODE_CLEAR_ALL = 2;

    public static final ResourceLocation PAYLOAD_ID = Noellesroles.id("chalk_mark_sync");
    public static final Type<ChalkMarkSyncS2CPacket> ID = new Type<>(PAYLOAD_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, ChalkMarkSyncS2CPacket> CODEC = StreamCodec.ofMember(
            (pkt, buf) -> {
                buf.writeByte(pkt.mode());
                List<ChalkMark> list = pkt.marks();
                buf.writeVarInt(list.size());
                for (ChalkMark m : list) {
                    buf.writeVarInt(m.id());
                    buf.writeResourceLocation(m.dimension());
                    buf.writeByte(m.type().ordinal());
                    buf.writeInt(m.colorRgb());
                    buf.writeBoolean(m.entityAttached());
                    buf.writeVarInt(m.entityId());
                    buf.writeFloat(m.x());
                    buf.writeFloat(m.y());
                    buf.writeFloat(m.z());
                    buf.writeFloat(m.nx());
                    buf.writeFloat(m.ny());
                    buf.writeFloat(m.nz());
                    buf.writeBoolean(m.connected());
                    if (m.connected()) {
                        buf.writeFloat(m.prevX());
                        buf.writeFloat(m.prevY());
                        buf.writeFloat(m.prevZ());
                    }
                    buf.writeLong(m.createdGameTime());
                    buf.writeLong(m.expireGameTime());
                }
            },
            buf -> {
                byte mode = buf.readByte();
                int count = buf.readVarInt();
                List<ChalkMark> list = new ArrayList<>(Math.min(count, 512));
                for (int i = 0; i < count; i++) {
                    int id = buf.readVarInt();
                    ResourceLocation dim = buf.readResourceLocation();
                    ChalkType type = ChalkType.byOrdinal(buf.readByte());
                    int colorRgb = buf.readInt();
                    boolean entityAttached = buf.readBoolean();
                    int entityId = buf.readVarInt();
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
                    long created = buf.readLong();
                    long expire = buf.readLong();
                    list.add(new ChalkMark(id, dim, type, colorRgb, entityAttached, entityId,
                            x, y, z, nx, ny, nz, connected, prevX, prevY, prevZ, created, expire));
                }
                return new ChalkMarkSyncS2CPacket(mode, list);
            });

    public static ChalkMarkSyncS2CPacket add(ChalkMark mark) {
        return new ChalkMarkSyncS2CPacket(MODE_ADD, List.of(mark));
    }

    public static ChalkMarkSyncS2CPacket snapshot(List<ChalkMark> marks) {
        return new ChalkMarkSyncS2CPacket(MODE_FULL_SNAPSHOT, List.copyOf(marks));
    }

    public static ChalkMarkSyncS2CPacket clearAll() {
        return new ChalkMarkSyncS2CPacket(MODE_CLEAR_ALL, List.of());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
