package io.wifi.starrailexpress.network;

import io.wifi.StarRailExpressID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.HashSet;
import java.util.Set;

/** 独立于全局开关的消息，旧端不会把围猎操作解读为整张地图的启停。 */
public final class NianRotationPayload {
    private NianRotationPayload() {}

    public record Toggle(String mapId, boolean enabled) implements CustomPacketPayload {
        public static final Type<Toggle> ID = new Type<>(ResourceLocation.fromNamespaceAndPath(
                StarRailExpressID.MOD_ID, "nian_rotation_toggle"));
        public static final StreamCodec<FriendlyByteBuf, Toggle> CODEC = StreamCodec.of((buf, p) -> {
            buf.writeUtf(p.mapId, 256);
            buf.writeBoolean(p.enabled);
        }, buf -> new Toggle(buf.readUtf(256), buf.readBoolean()));

        @Override public Type<Toggle> type() { return ID; }
    }

    public record Sync(Set<String> allowed) implements CustomPacketPayload {
        public static final Type<Sync> ID = new Type<>(ResourceLocation.fromNamespaceAndPath(
                StarRailExpressID.MOD_ID, "nian_rotation_sync"));
        public static final StreamCodec<FriendlyByteBuf, Sync> CODEC = StreamCodec.of(
                (buf, p) -> buf.writeCollection(p.allowed, (b, id) -> b.writeUtf(id, 256)),
                buf -> new Sync(buf.readCollection(FriendlyByteBuf.limitValue(HashSet::new, 4096), b -> b.readUtf(256))));

        @Override public Type<Sync> type() { return ID; }
    }
}
