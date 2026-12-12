package org.agmas.noellesroles.packet;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;

import java.util.UUID;

/** 广播张天使附身灯状态给同维度所有客户端，用于本体隐藏、相机接管与灯贴图替换。 */
public record ZhangAngelLampStateS2CPacket(
        UUID playerUuid,
        boolean active,
        BlockPos lampPos,
        long endGameTime,
        boolean manualLitVisual) implements CustomPacketPayload {

    public static final Type<ZhangAngelLampStateS2CPacket> ID = new Type<>(
            Noellesroles.id("zhang_angel_lamp_state"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ZhangAngelLampStateS2CPacket> CODEC = StreamCodec
            .ofMember(
                    (packet, buf) -> {
                        buf.writeUUID(packet.playerUuid());
                        buf.writeBoolean(packet.active());
                        buf.writeBlockPos(packet.lampPos() != null ? packet.lampPos() : BlockPos.ZERO);
                        buf.writeLong(packet.endGameTime());
                        buf.writeBoolean(packet.manualLitVisual());
                    },
                    buf -> new ZhangAngelLampStateS2CPacket(
                            buf.readUUID(),
                            buf.readBoolean(),
                            buf.readBlockPos(),
                            buf.readLong(),
                            buf.readBoolean()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
