package org.agmas.noellesroles.packet;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;

/** 股票页动作：0 请求快照，1 买入，2 卖出；market 0 金币 / 1 游戏币。 */
public record StockActionC2SPacket(byte action, byte market) implements CustomPacketPayload {
    public static final Type<StockActionC2SPacket> ID =
            new Type<>(Noellesroles.id("stock_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StockActionC2SPacket> CODEC = StreamCodec.ofMember(
            (packet, buf) -> {
                buf.writeByte(packet.action());
                buf.writeByte(packet.market());
            }, buf -> new StockActionC2SPacket(buf.readByte(), buf.readByte()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
