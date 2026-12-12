package org.agmas.noellesroles.packet;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;

/** 张天使附身灯期间的客户端操作包（开关灯 / 主动退出）。 */
public record ZhangAngelLampActionC2SPacket(byte action) implements CustomPacketPayload {
    public static final byte ACTION_TOGGLE_LAMP = 0;
    public static final byte ACTION_EXIT = 1;

    public static final Type<ZhangAngelLampActionC2SPacket> ID = new Type<>(
            Noellesroles.id("zhang_angel_lamp_action"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ZhangAngelLampActionC2SPacket> CODEC = StreamCodec
            .composite(ByteBufCodecs.BYTE, ZhangAngelLampActionC2SPacket::action, ZhangAngelLampActionC2SPacket::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
