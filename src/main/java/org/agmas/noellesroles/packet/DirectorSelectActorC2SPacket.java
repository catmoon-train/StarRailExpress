package org.agmas.noellesroles.packet;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;

import java.util.UUID;

/** 导演选择/更改主演的 C2S 数据包。 */
public record DirectorSelectActorC2SPacket(UUID targetUuid) implements CustomPacketPayload {
    public static final Type<DirectorSelectActorC2SPacket> ID = new Type<>(
            Noellesroles.id("director_select_actor"));

    public static final StreamCodec<RegistryFriendlyByteBuf, DirectorSelectActorC2SPacket> CODEC = StreamCodec
            .ofMember(
                    (packet, buf) -> buf.writeUUID(packet.targetUuid()),
                    buf -> new DirectorSelectActorC2SPacket(buf.readUUID()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
