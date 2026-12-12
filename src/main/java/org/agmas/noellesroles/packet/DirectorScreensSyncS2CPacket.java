package org.agmas.noellesroles.packet;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 同步当前世界活动银幕与相机架暴露状态的 S2C 数据包。 */
public record DirectorScreensSyncS2CPacket(List<Entry> screens) implements CustomPacketPayload {

    public record Entry(int standEntityId, UUID ownerUuid, double ox, double oy, double oz, float yaw,
            boolean revealed) {
    }

    public static final Type<DirectorScreensSyncS2CPacket> ID = new Type<>(
            Noellesroles.id("director_screens_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, DirectorScreensSyncS2CPacket> CODEC = StreamCodec
            .ofMember(
                    (packet, buf) -> {
                        buf.writeVarInt(packet.screens().size());
                        for (Entry e : packet.screens()) {
                            buf.writeInt(e.standEntityId());
                            buf.writeUUID(e.ownerUuid());
                            buf.writeDouble(e.ox());
                            buf.writeDouble(e.oy());
                            buf.writeDouble(e.oz());
                            buf.writeFloat(e.yaw());
                            buf.writeBoolean(e.revealed());
                        }
                    },
                    buf -> {
                        int count = buf.readVarInt();
                        List<Entry> list = new ArrayList<>(Math.max(0, count));
                        for (int i = 0; i < count; i++) {
                            list.add(new Entry(
                                    buf.readInt(),
                                    buf.readUUID(),
                                    buf.readDouble(),
                                    buf.readDouble(),
                                    buf.readDouble(),
                                    buf.readFloat(),
                                    buf.readBoolean()));
                        }
                        return new DirectorScreensSyncS2CPacket(list);
                    });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
