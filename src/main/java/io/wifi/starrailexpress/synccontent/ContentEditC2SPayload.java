package io.wifi.starrailexpress.synccontent;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 远程自定义内容保存请求（客户端 → 服务端）：支持 OP 在局域网/独立服务器上分块保存配置。
 */
public record ContentEditC2SPayload(long requestId, String channel, int chunkIndex, int totalChunks, byte[] data)
        implements CustomPacketPayload {

    public static final int MAX_C2S_CHUNK_BYTES = 24 * 1024;
    public static final Type<ContentEditC2SPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("starrailexpress", "content_edit_c2s"));
    public static final StreamCodec<FriendlyByteBuf, ContentEditC2SPayload> CODEC = StreamCodec
            .ofMember(ContentEditC2SPayload::write, ContentEditC2SPayload::read);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeVarLong(requestId);
        buf.writeUtf(channel);
        buf.writeVarInt(chunkIndex);
        buf.writeVarInt(totalChunks);
        buf.writeByteArray(data);
    }

    public static ContentEditC2SPayload read(FriendlyByteBuf buf) {
        long reqId = buf.readVarLong();
        String ch = buf.readUtf(64);
        int idx = buf.readVarInt();
        int total = buf.readVarInt();
        byte[] bytes = buf.readByteArray(32767);
        return new ContentEditC2SPayload(reqId, ch, idx, total, bytes);
    }

    public static List<byte[]> splitChunks(byte[] compressed) {
        byte[] src = compressed == null ? new byte[0] : compressed;
        if (src.length == 0) {
            return List.of(new byte[0]);
        }
        int total = (src.length + MAX_C2S_CHUNK_BYTES - 1) / MAX_C2S_CHUNK_BYTES;
        List<byte[]> parts = new ArrayList<>(total);
        for (int i = 0; i < total; i++) {
            int from = i * MAX_C2S_CHUNK_BYTES;
            int to = Math.min(from + MAX_C2S_CHUNK_BYTES, src.length);
            parts.add(Arrays.copyOfRange(src, from, to));
        }
        return parts;
    }

    public static byte[] mergeChunks(byte[][] chunks) {
        int total = 0;
        for (byte[] chunk : chunks) {
            if (chunk != null) {
                total += chunk.length;
            }
        }
        byte[] out = new byte[total];
        int offset = 0;
        for (byte[] chunk : chunks) {
            if (chunk != null && chunk.length > 0) {
                System.arraycopy(chunk, 0, out, offset, chunk.length);
                offset += chunk.length;
            }
        }
        return out;
    }
}
