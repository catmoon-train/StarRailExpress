package io.wifi.starrailexpress.synccontent;

import com.google.gson.JsonParser;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.customcontent.CustomContentReload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 服务端接收并校验 OP 客户端提交的自定义内容修改，写入世界存档后联动重载。
 */
public final class ContentEditServer {

    private static final int MAX_CHUNKS = 512;
    private static final long STALE_MILLIS = 30_000L;

    private static final class Assembly {
        final String channelId;
        final byte[][] chunks;
        final long createdMs = System.currentTimeMillis();
        int received = 0;

        Assembly(String channelId, int totalChunks) {
            this.channelId = channelId;
            this.chunks = new byte[totalChunks][];
        }
    }

    private static final Map<String, Assembly> PENDING = new ConcurrentHashMap<>();

    private ContentEditServer() {}

    public static void clearPlayer(UUID uuid) {
        if (uuid == null) return;
        String prefix = uuid + "|";
        PENDING.keySet().removeIf(k -> k.startsWith(prefix));
    }

    public static void receive(ServerPlayer player, ContentEditC2SPayload payload) {
        if (player == null || player.getServer() == null) {
            return;
        }
        if (!player.hasPermissions(2)) {
            ServerPlayNetworking.send(player, new ContentEditAckS2CPayload(
                    payload.requestId(), payload.channel(), false, "Permission denied: OP (>=2) required"));
            return;
        }
        ContentChannel channel = ContentChannel.byId(payload.channel());
        if (channel == null) {
            ServerPlayNetworking.send(player, new ContentEditAckS2CPayload(
                    payload.requestId(), payload.channel(), false, "Unknown content channel: " + payload.channel()));
            return;
        }
        int total = payload.totalChunks();
        int idx = payload.chunkIndex();
        if (total < 1 || total > MAX_CHUNKS || idx < 0 || idx >= total) {
            ServerPlayNetworking.send(player, new ContentEditAckS2CPayload(
                    payload.requestId(), channel.id(), false, "Invalid chunk bounds"));
            return;
        }

        cleanupStale();
        String key = player.getUUID() + "|" + payload.requestId();
        byte[] merged = null;
        synchronized (PENDING) {
            if (total == 1) {
                merged = payload.data();
                PENDING.remove(key);
            } else {
                Assembly asm = PENDING.computeIfAbsent(key, k -> new Assembly(channel.id(), total));
                if (asm.chunks.length != total || !asm.channelId.equals(channel.id())) {
                    PENDING.remove(key);
                    ServerPlayNetworking.send(player, new ContentEditAckS2CPayload(
                            payload.requestId(), channel.id(), false, "Chunk header mismatch"));
                    return;
                }
                if (asm.chunks[idx] == null) {
                    asm.chunks[idx] = payload.data();
                    asm.received++;
                }
                if (asm.received >= total) {
                    PENDING.remove(key);
                    merged = ContentEditC2SPayload.mergeChunks(asm.chunks);
                }
            }
        }
        if (merged == null) {
            return;
        }

        MinecraftServer server = player.getServer();
        try {
            String json = SyncCodec.inflateToString(merged);
            var root = JsonParser.parseString(json);
            if (channel == ContentChannel.CUSTOM_ITEM || channel == ContentChannel.CUSTOM_ROLE) {
                boolean items = channel == ContentChannel.CUSTOM_ITEM;
                var gson = new com.google.gson.Gson();
                for (var entry : root.getAsJsonObject().getAsJsonArray(items ? "items" : "roles")) {
                    if (items) {
                        var data = gson.fromJson(entry, io.wifi.starrailexpress.customitem.CustomItemData.class);
                        data.sanitize();
                        String error = data.activeUseError();
                        if (!error.isEmpty()) throw new IllegalArgumentException(data.id + ": " + error);
                    } else {
                        var data = gson.fromJson(entry, io.wifi.starrailexpress.customrole.CustomRoleData.class);
                        data.sanitize();
                        String error = io.wifi.starrailexpress.customrole.CustomRoleModules.validate(data);
                        if (error != null) throw new IllegalArgumentException(data.englishId + ": " + error);
                    }
                }
            }
            Path target = server.getWorldPath(LevelResource.ROOT).resolve(channel.fileName());
            Files.createDirectories(target.getParent());
            Files.writeString(target, json, StandardCharsets.UTF_8);
            CustomContentReload.withDependents(server, channel);
            ServerPlayNetworking.send(player, new ContentEditAckS2CPayload(
                    payload.requestId(), channel.id(), true, "Saved & reloaded " + channel.id()));
        } catch (Exception e) {
            SRE.LOGGER.warn("[ContentEdit] Failed to apply remote edit from {} on {}",
                    player.getName().getString(), channel.id(), e);
            ServerPlayNetworking.send(player, new ContentEditAckS2CPayload(
                    payload.requestId(), channel.id(), false, "Save failed: " + e.getMessage()));
        }
    }

    private static void cleanupStale() {
        long now = System.currentTimeMillis();
        PENDING.entrySet().removeIf(e -> now - e.getValue().createdMs > STALE_MILLIS);
    }
}
