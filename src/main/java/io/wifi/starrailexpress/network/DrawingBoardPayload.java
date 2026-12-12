package io.wifi.starrailexpress.network;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * 画板网络数据包
 */
public class DrawingBoardPayload {

    public static final String ID = "drawing_board";

    public record DrawBoardSavePayload(int selectedColor, byte[] pixels) implements CustomPacketPayload {
        public static final Type<DrawBoardSavePayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(SRE.MOD_ID, ID + "_save"));
        public static final StreamCodec<FriendlyByteBuf, DrawBoardSavePayload> CODEC = StreamCodec.ofMember(
                DrawBoardSavePayload::encode,
                DrawBoardSavePayload::decode);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public void encode(FriendlyByteBuf buf) {
            buf.writeByte(selectedColor);
            buf.writeByteArray(pixels);
        }

        public static DrawBoardSavePayload decode(FriendlyByteBuf buf) {
            int color = buf.readByte();
            byte[] pixels = buf.readByteArray();
            return new DrawBoardSavePayload(color, pixels);
        }
    }

    public record DrawBoardRecognizePayload(int category, String itemId) implements CustomPacketPayload {
        public static final Type<DrawBoardRecognizePayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(SRE.MOD_ID, ID + "_recognize"));
        public static final StreamCodec<FriendlyByteBuf, DrawBoardRecognizePayload> CODEC = StreamCodec.ofMember(
                DrawBoardRecognizePayload::encode,
                DrawBoardRecognizePayload::decode);

        public DrawBoardRecognizePayload(int category) {
            this(category, "");
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public void encode(FriendlyByteBuf buf) {
            buf.writeInt(category);
            buf.writeUtf(itemId == null ? "" : itemId, 256);
        }

        public static DrawBoardRecognizePayload decode(FriendlyByteBuf buf) {
            int category = buf.readInt();
            String itemId = buf.readableBytes() > 0 ? buf.readUtf(256) : "";
            return new DrawBoardRecognizePayload(category, itemId);
        }
    }

    /**
     * C2S: 管理员画板快速新增/覆盖/移除可画物品。
     */
    public record DrawBoardAdminActionPayload(String action, String itemId, byte[] customPixels,
            boolean overrideDefault) implements CustomPacketPayload {
        public static final Type<DrawBoardAdminActionPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(SRE.MOD_ID, ID + "_admin_action"));
        public static final StreamCodec<FriendlyByteBuf, DrawBoardAdminActionPayload> CODEC = StreamCodec.ofMember(
                DrawBoardAdminActionPayload::encode,
                DrawBoardAdminActionPayload::decode);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public void encode(FriendlyByteBuf buf) {
            buf.writeUtf(action == null ? "" : action, 32);
            buf.writeUtf(itemId == null ? "" : itemId, 256);
            buf.writeByteArray(customPixels == null ? new byte[0] : customPixels);
            buf.writeBoolean(overrideDefault);
        }

        public static DrawBoardAdminActionPayload decode(FriendlyByteBuf buf) {
            String action = buf.readUtf(32);
            String itemId = buf.readUtf(256);
            byte[] pixels = buf.readByteArray(512);
            boolean overrideDefault = buf.readBoolean();
            return new DrawBoardAdminActionPayload(action, itemId, pixels, overrideDefault);
        }
    }

    public record SyncedCustomEntry(String itemId, String customPatternHex, boolean overrideDefault) {
    }

    /**
     * S2C: 服务端向客户端同步自定义画板条目列表。
     */
    public record DrawBoardRegistrySyncPayload(List<SyncedCustomEntry> entries) implements CustomPacketPayload {
        public static final Type<DrawBoardRegistrySyncPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(SRE.MOD_ID, ID + "_registry_sync"));
        public static final StreamCodec<FriendlyByteBuf, DrawBoardRegistrySyncPayload> CODEC = StreamCodec.ofMember(
                DrawBoardRegistrySyncPayload::encode,
                DrawBoardRegistrySyncPayload::decode);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public void encode(FriendlyByteBuf buf) {
            List<SyncedCustomEntry> list = entries == null ? List.of() : entries;
            buf.writeVarInt(list.size());
            for (SyncedCustomEntry entry : list) {
                buf.writeUtf(entry.itemId() == null ? "" : entry.itemId(), 256);
                buf.writeUtf(entry.customPatternHex() == null ? "" : entry.customPatternHex(), 512);
                buf.writeBoolean(entry.overrideDefault());
            }
        }

        public static DrawBoardRegistrySyncPayload decode(FriendlyByteBuf buf) {
            int count = buf.readVarInt();
            List<SyncedCustomEntry> list = new ArrayList<>(Math.min(count, 256));
            for (int i = 0; i < count; i++) {
                String id = buf.readUtf(256);
                String hex = buf.readUtf(512);
                boolean overrideDefault = buf.readBoolean();
                list.add(new SyncedCustomEntry(id, hex.isEmpty() ? null : hex, overrideDefault));
            }
            return new DrawBoardRegistrySyncPayload(list);
        }
    }
}
