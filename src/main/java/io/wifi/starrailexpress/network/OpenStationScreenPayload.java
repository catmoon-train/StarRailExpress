package io.wifi.starrailexpress.network;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record OpenStationScreenPayload(String screenId) implements CustomPacketPayload {
    public static final Type<OpenStationScreenPayload> ID = new Type<>(SRE.id("open_station_screen"));
    public static final StreamCodec<FriendlyByteBuf, OpenStationScreenPayload> CODEC =
            CustomPacketPayload.codec(OpenStationScreenPayload::encode, OpenStationScreenPayload::decode);

    public static void encode(OpenStationScreenPayload payload, FriendlyByteBuf buf) {
        buf.writeUtf(payload.screenId == null ? "" : payload.screenId, 64);
    }

    public static OpenStationScreenPayload decode(FriendlyByteBuf buf) {
        return new OpenStationScreenPayload(buf.readUtf(64));
    }

    @Override
    public Type<OpenStationScreenPayload> type() {
        return ID;
    }
}
