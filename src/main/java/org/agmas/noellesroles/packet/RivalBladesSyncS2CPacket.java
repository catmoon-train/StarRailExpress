package org.agmas.noellesroles.packet;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 广播「对立双刀」公开可见状态给所有客户端（用于披风渲染、全程发光配色、拼刀/格挡姿态与杀手阵营协同透视）。
 */
public record RivalBladesSyncS2CPacket(List<Entry> entries) implements CustomPacketPayload {
    public record Entry(
            UUID playerId,
            int side,
            int phaseOrdinal,
            int chosenFactionOrdinal,
            boolean wearingCloak,
            boolean inClash,
            boolean parrying,
            /** {@code 0} = 本局尚未抽签，{@code 1} = 粘液弹先出，{@code 2} = 燃烧弹先出。 */
            int slimeFirstOrdinal) {
    }

    public static final ResourceLocation PAYLOAD_ID = Noellesroles.id("rival_blades_sync");
    public static final Type<RivalBladesSyncS2CPacket> ID = new Type<>(PAYLOAD_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, RivalBladesSyncS2CPacket> CODEC = StreamCodec.ofMember(
            (packet, buf) -> {
                buf.writeVarInt(packet.entries().size());
                for (Entry e : packet.entries()) {
                    buf.writeUUID(e.playerId());
                    buf.writeVarInt(e.side());
                    buf.writeVarInt(e.phaseOrdinal());
                    buf.writeVarInt(e.chosenFactionOrdinal());
                    buf.writeBoolean(e.wearingCloak());
                    buf.writeBoolean(e.inClash());
                    buf.writeBoolean(e.parrying());
                    buf.writeVarInt(e.slimeFirstOrdinal());
                }
            },
            buf -> {
                int count = buf.readVarInt();
                List<Entry> list = new ArrayList<>(Math.max(0, count));
                for (int i = 0; i < count; i++) {
                    list.add(new Entry(
                            buf.readUUID(),
                            buf.readVarInt(),
                            buf.readVarInt(),
                            buf.readVarInt(),
                            buf.readBoolean(),
                            buf.readBoolean(),
                            buf.readBoolean(),
                            buf.readVarInt()));
                }
                return new RivalBladesSyncS2CPacket(list);
            });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
