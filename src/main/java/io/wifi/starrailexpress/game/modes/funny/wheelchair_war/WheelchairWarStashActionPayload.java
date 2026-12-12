package io.wifi.starrailexpress.game.modes.funny.wheelchair_war;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 客户端向服务端发送战备界面操作（请求打开、仓库↔战备背包迁移）。
 */
public record WheelchairWarStashActionPayload(int action, String entryId) implements CustomPacketPayload {
    public static final int ACTION_OPEN = 0;
    public static final int ACTION_TO_BACKPACK = 1;
    public static final int ACTION_TO_WAREHOUSE = 2;

    public static final Type<WheelchairWarStashActionPayload> ID =
            new Type<>(SRE.id("wheelchair_war_stash_action"));

    public static final StreamCodec<FriendlyByteBuf, WheelchairWarStashActionPayload> CODEC =
            StreamCodec.of(WheelchairWarStashActionPayload::write, WheelchairWarStashActionPayload::read);

    private static void write(FriendlyByteBuf buf, WheelchairWarStashActionPayload payload) {
        buf.writeVarInt(payload.action);
        buf.writeUtf(payload.entryId == null ? "" : payload.entryId, 128);
    }

    private static WheelchairWarStashActionPayload read(FriendlyByteBuf buf) {
        return new WheelchairWarStashActionPayload(buf.readVarInt(), buf.readUtf(128));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
