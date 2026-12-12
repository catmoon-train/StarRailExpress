package io.wifi.starrailexpress.synccontent;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * 差分同步数据（服务端 → 客户端）：仅携带客户端缺失/发生变更的条目集合（deflate 压缩）。
 */
public record ContentDiffDataS2CPayload(String channel, String manifestHash, int chunkIndex, int totalChunks, byte[] data)
        implements CustomPacketPayload {

    public static final Type<ContentDiffDataS2CPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("starrailexpress", "content_diff_data"));
    public static final StreamCodec<FriendlyByteBuf, ContentDiffDataS2CPayload> CODEC = StreamCodec
            .ofMember(ContentDiffDataS2CPayload::write, ContentDiffDataS2CPayload::read);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeUtf(channel == null ? "" : channel, 64);
        buf.writeUtf(manifestHash == null ? "" : manifestHash, 128);
        buf.writeVarInt(chunkIndex);
        buf.writeVarInt(totalChunks);
        buf.writeByteArray(data == null ? new byte[0] : data);
    }

    public static ContentDiffDataS2CPayload read(FriendlyByteBuf buf) {
        return new ContentDiffDataS2CPayload(
                buf.readUtf(64),
                buf.readUtf(128),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readByteArray());
    }
}
