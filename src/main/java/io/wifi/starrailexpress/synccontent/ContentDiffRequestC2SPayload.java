package io.wifi.starrailexpress.synccontent;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * 差分同步请求（客户端 → 服务端）：仅请求本地条目缓存未命中或指纹不一致的 ID 列表。
 */
public record ContentDiffRequestC2SPayload(String channel, String manifestHash, List<String> missingIds)
        implements CustomPacketPayload {

    public static final int MAX_IDS_PER_REQUEST = 2048;
    public static final Type<ContentDiffRequestC2SPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("starrailexpress", "content_diff_request"));
    public static final StreamCodec<FriendlyByteBuf, ContentDiffRequestC2SPayload> CODEC = StreamCodec
            .ofMember(ContentDiffRequestC2SPayload::write, ContentDiffRequestC2SPayload::read);

    public ContentDiffRequestC2SPayload {
        channel = channel == null ? "" : channel;
        manifestHash = manifestHash == null ? "" : manifestHash;
        if (missingIds == null) {
            missingIds = List.of();
        } else {
            List<String> clean = new ArrayList<>(Math.min(MAX_IDS_PER_REQUEST, missingIds.size()));
            for (String id : missingIds) {
                if (id != null && !id.isBlank()) {
                    clean.add(id);
                    if (clean.size() >= MAX_IDS_PER_REQUEST) break;
                }
            }
            missingIds = List.copyOf(clean);
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeUtf(channel, 64);
        buf.writeUtf(manifestHash, 128);
        buf.writeVarInt(missingIds.size());
        for (String id : missingIds) {
            buf.writeUtf(id, 128);
        }
    }

    public static ContentDiffRequestC2SPayload read(FriendlyByteBuf buf) {
        String channel = buf.readUtf(64);
        String manifestHash = buf.readUtf(128);
        int count = Math.max(0, Math.min(MAX_IDS_PER_REQUEST, buf.readVarInt()));
        List<String> ids = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            ids.add(buf.readUtf(128));
        }
        return new ContentDiffRequestC2SPayload(channel, manifestHash, ids);
    }
}
