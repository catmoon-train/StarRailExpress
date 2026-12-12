package io.wifi.starrailexpress.game.modes.funny.wheelchair_war;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 服务端向客户端同步玩家的战备仓库与战备背包数据。
 */
public record WheelchairWarStashSyncPayload(String warehouseJson, String backpackJson, boolean openScreen)
        implements CustomPacketPayload {
    public static final Type<WheelchairWarStashSyncPayload> ID =
            new Type<>(SRE.id("wheelchair_war_stash_sync"));

    public static final StreamCodec<FriendlyByteBuf, WheelchairWarStashSyncPayload> CODEC =
            StreamCodec.of(WheelchairWarStashSyncPayload::write, WheelchairWarStashSyncPayload::read);

    private static void write(FriendlyByteBuf buf, WheelchairWarStashSyncPayload payload) {
        buf.writeUtf(payload.warehouseJson, 262144);
        buf.writeUtf(payload.backpackJson, 262144);
        buf.writeBoolean(payload.openScreen);
    }

    private static WheelchairWarStashSyncPayload read(FriendlyByteBuf buf) {
        String warehouse = buf.readUtf(262144);
        String backpack = buf.readUtf(262144);
        boolean openScreen = buf.readBoolean();
        return new WheelchairWarStashSyncPayload(warehouse, backpack, openScreen);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
