package io.wifi.starrailexpress.synccontent;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * 远程自定义内容保存确认（服务端 → 客户端）。
 */
public record ContentEditAckS2CPayload(long requestId, String channel, boolean success, String message)
        implements CustomPacketPayload {

    public static final Type<ContentEditAckS2CPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("starrailexpress", "content_edit_ack_s2c"));
    public static final StreamCodec<FriendlyByteBuf, ContentEditAckS2CPayload> CODEC = StreamCodec
            .ofMember(ContentEditAckS2CPayload::write, ContentEditAckS2CPayload::read);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeVarLong(requestId);
        buf.writeUtf(channel);
        buf.writeBoolean(success);
        buf.writeUtf(message);
    }

    public static ContentEditAckS2CPayload read(FriendlyByteBuf buf) {
        return new ContentEditAckS2CPayload(buf.readVarLong(), buf.readUtf(64), buf.readBoolean(), buf.readUtf(1024));
    }
}
