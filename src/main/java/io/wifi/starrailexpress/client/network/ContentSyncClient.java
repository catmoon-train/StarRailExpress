/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.wifi.starrailexpress.client.network;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.customcontent.CustomContentReload;
import io.wifi.starrailexpress.synccontent.ContentChannel;
import io.wifi.starrailexpress.synccontent.ContentDataS2CPayload;
import io.wifi.starrailexpress.synccontent.ContentDiffDataS2CPayload;
import io.wifi.starrailexpress.synccontent.ContentDiffRequestC2SPayload;
import io.wifi.starrailexpress.synccontent.ContentEditAckS2CPayload;
import io.wifi.starrailexpress.synccontent.ContentEditC2SPayload;
import io.wifi.starrailexpress.synccontent.ContentEntryCache;
import io.wifi.starrailexpress.synccontent.ContentEntryManifest;
import io.wifi.starrailexpress.synccontent.ContentHandshakeS2CPayload;
import io.wifi.starrailexpress.synccontent.ContentRequestC2SPayload;
import io.wifi.starrailexpress.synccontent.SyncCodec;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * 自定义内容同步的客户端：**本地磁盘缓存 + 按需请求**。
 *
 * <p>
 * 收到握手后：本地已有同哈希缓存 → 直接应用（服务端一个字节都不用发）；没有 → 向服务端请求
 * 完整内容。收到内容后解压、校验哈希、应用到对应系统，并把内容按哈希写进本地缓存
 * （{@code config/sre_sync_cache/<通道>/}，每通道最多 {@link #MAX_CACHED_PER_CHANNEL} 份，
 * 按最近使用时间淘汰）——所以「再次加入同一台配置未变的服务器」是完全零流量的。
 *
 * <p>
 * 每个系统通过 {@link #registerChannel} 注册自己的应用回调（回调里做的事与旧的
 * {@code XxxClientNetwork} 一致：落盘 config 目录副本 + 重载本地索引）。
 *
 * <p>
 * 断开连接时调用 {@link #clearSession()}：只清「本次会话已应用」的记录与内存态，
 * **保留磁盘缓存**（这正是下次零流量的前提）。
 */
@Environment(EnvType.CLIENT)
public final class ContentSyncClient {

    /** 每个通道在本地保留的缓存份数（不同服务器配置不同，故保留多份）。 */
    public static final int MAX_CACHED_PER_CHANNEL = 5;

    /** 单包压缩数据上限（与服务端 {@code ContentSyncServer.MAX_CHUNK_BYTES} 对应）。 */
    public static final int MAX_CHUNK_BYTES = 512 * 1024;

    /** 把某个通道的完整 JSON 应用到本地系统。 */
    public interface Applier {
        void apply(String json);
    }

    private static final Path CACHE_ROOT = FabricLoader.getInstance().getConfigDir().resolve("sre_sync_cache");
    private static final ContentEntryCache ENTRY_CACHE = new ContentEntryCache(CACHE_ROOT.resolve("entries"));

    private static final Map<ContentChannel, Applier> APPLIERS = new EnumMap<>(ContentChannel.class);
    /** 本次会话已应用的哈希（含空内容的 ""）。 */
    private static final Map<ContentChannel, String> APPLIED_HASHES = new EnumMap<>(ContentChannel.class);
    /** 本次会话已应用的内容（供各系统查询，等价于旧的 getSyncedJson()）。 */
    private static final Map<ContentChannel, String> APPLIED_JSON = new EnumMap<>(ContentChannel.class);
    /** 等待差分同步回包的服务端指纹清单。 */
    private static final Map<ContentChannel, PendingManifest> PENDING_MANIFESTS = new EnumMap<>(ContentChannel.class);
    /** 正在接收的整通道分块：key = 通道 + 哈希。 */
    private static final Map<String, Assembly> ASSEMBLIES = new HashMap<>();
    /** 正在接收的差分分块：key = 通道 + manifestHash。 */
    private static final Map<String, Assembly> DIFF_ASSEMBLIES = new HashMap<>();
    private static final AtomicLong EDIT_REQ_SEQ = new AtomicLong(1L);
    private static final Map<Long, BiConsumer<Boolean, String>> PENDING_SAVE_ACKS = new ConcurrentHashMap<>();

    private record PendingManifest(String channelHash, LinkedHashMap<String, String> fingerprints) {}

    private ContentSyncClient() {
    }

    /** 分块接收状态。 */
    private static final class Assembly {
        private final byte[][] chunks;
        private int received;

        private Assembly(int totalChunks) {
            this.chunks = new byte[Math.max(1, totalChunks)][];
        }
    }

    // ==================== 注册 ====================

    /** 注册四个同步包的接收器（客户端初始化时调用一次）。 */
    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(ContentHandshakeS2CPayload.TYPE, (payload, context) ->
                context.client().execute(() -> handleHandshake(payload)));
        ClientPlayNetworking.registerGlobalReceiver(ContentDataS2CPayload.TYPE, (payload, context) ->
                context.client().execute(() -> handleData(payload)));
        ClientPlayNetworking.registerGlobalReceiver(ContentDiffDataS2CPayload.TYPE, (payload, context) ->
                context.client().execute(() -> handleDiffData(payload)));
        ClientPlayNetworking.registerGlobalReceiver(ContentEditAckS2CPayload.TYPE, (payload, context) ->
                context.client().execute(() -> handleEditAck(payload)));
    }

    private static void handleEditAck(ContentEditAckS2CPayload payload) {
        BiConsumer<Boolean, String> cb = PENDING_SAVE_ACKS.remove(payload.requestId());
        if (cb != null) {
            cb.accept(payload.success(), payload.message());
        }
    }

    /** 保存自定义内容（单人本地写入+重载；联机/局域网 OP 客户端分块发包到服务端保存并联动重载）。 */
    public static void submitSave(ContentChannel channel, String json, @Nullable BiConsumer<Boolean, String> callback) {
        Minecraft mc = Minecraft.getInstance();
        String safeJson = json == null ? "{}" : json;
        if (channel.supportsEntryDiff()) {
            ENTRY_CACHE.ingestChannelJson(channel, safeJson);
        }
        MinecraftServer singleplayer = mc.getSingleplayerServer();
        if (singleplayer != null) {
            try {
                Path target = singleplayer.getWorldPath(LevelResource.ROOT).resolve(channel.fileName());
                Files.createDirectories(target.getParent());
                Files.writeString(target, safeJson, StandardCharsets.UTF_8);
                singleplayer.execute(() -> {
                    try {
                        CustomContentReload.withDependents(singleplayer, channel);
                    } catch (Exception e) {
                        SRE.LOGGER.error("[ContentSync] Local reload failed for {}", channel.id(), e);
                    }
                });
                if (callback != null) {
                    callback.accept(true, "Saved & reloaded locally");
                }
            } catch (Exception e) {
                if (callback != null) {
                    callback.accept(false, e.getMessage());
                }
            }
            return;
        }
        if (mc.getConnection() != null) {
            if (mc.player == null || !mc.player.hasPermissions(2)) {
                if (callback != null) {
                    callback.accept(false, "Requires OP permission (>= 2)");
                }
                return;
            }
            try {
                byte[] compressed = SyncCodec.deflate(safeJson);
                List<byte[]> chunks = ContentEditC2SPayload.splitChunks(compressed);
                long reqId = EDIT_REQ_SEQ.getAndIncrement();
                if (callback != null) {
                    PENDING_SAVE_ACKS.put(reqId, callback);
                }
                for (int i = 0; i < chunks.size(); i++) {
                    ClientPlayNetworking.send(new ContentEditC2SPayload(reqId, channel.id(), i, chunks.size(), chunks.get(i)));
                }
            } catch (Exception e) {
                if (callback != null) {
                    callback.accept(false, e.getMessage());
                }
            }
            return;
        }
        try {
            Path fallback = FabricLoader.getInstance().getConfigDir().resolve(channel.fileName());
            Files.createDirectories(fallback.getParent());
            Files.writeString(fallback, safeJson, StandardCharsets.UTF_8);
            if (callback != null) {
                callback.accept(true, "Saved to client config");
            }
        } catch (Exception e) {
            if (callback != null) {
                callback.accept(false, e.getMessage());
            }
        }
    }

    /** 注册某通道的应用回调（各系统的客户端网络类在自己 register() 里调用）。 */
    public static void registerChannel(ContentChannel channel, Applier applier) {
        APPLIERS.put(channel, applier);
    }

    // ==================== 握手 / 数据 ====================

    private static void handleHandshake(ContentHandshakeS2CPayload payload) {
        if (payload.protocolVersion() != ContentChannel.PROTOCOL_VERSION) {
            SRE.LOGGER.warn("[ContentSync] Protocol version mismatch: server {} / client {}",
                    payload.protocolVersion(), ContentChannel.PROTOCOL_VERSION);
        }
        // 内容没变（哈希相同）的通道：不重新下载，但也不能当没发生——见循环后的重新解析
        List<ContentChannel> unchanged = new ArrayList<>();
        // 这里按 LOAD_ORDER 遍历，而不是按包里的顺序：通道之间有解析依赖，自定义职业 / 修饰符
        // 注册时会按 id 查自定义物品索引（初始物品 / 任务奖励 / 商店条目），物品索引没就绪就
        // 会把那些条目静默丢掉（不显示也买不到）。包里的顺序不可依赖（Map 迭代顺序未定义）。
        for (ContentChannel channel : ContentChannel.LOAD_ORDER) {
            if (!APPLIERS.containsKey(channel)) {
                continue;
            }
            String hash = payload.hashes().get(channel.id());
            if (hash == null) {
                // 握手包里没有这个通道（对端版本更旧）：不动本地内容
                continue;
            }
            if (hash.isEmpty()) {
                // 服务端该通道为空：本地清空，无需回请求。
                if (!"".equals(APPLIED_HASHES.get(channel))) {
                    apply(channel, "", "");
                }
                continue;
            }
            if (hash.equals(APPLIED_HASHES.get(channel))) {
                unchanged.add(channel);
                continue;
            }
            String cached = readCache(channel, hash);
            if (cached != null) {
                if (channel.supportsEntryDiff()) {
                    ENTRY_CACHE.ingestChannelJson(channel, cached);
                }
                apply(channel, hash, cached);
                continue;
            }
            Map<String, String> manifest = payload.entryFingerprints().get(channel.id());
            if (channel.supportsEntryDiff() && manifest != null && !manifest.isEmpty()) {
                seedEntryCacheIfEmpty(channel);
                String assembled = ENTRY_CACHE.assembleIfComplete(channel, manifest);
                if (assembled != null) {
                    apply(channel, hash, assembled, true);
                    continue;
                }
                List<String> missing = ENTRY_CACHE.findMissingIds(channel, manifest);
                if (!missing.isEmpty() && missing.size() < manifest.size()
                        && missing.size() <= ContentDiffRequestC2SPayload.MAX_IDS_PER_REQUEST) {
                    PENDING_MANIFESTS.put(channel, new PendingManifest(hash, new LinkedHashMap<>(manifest)));
                    ClientPlayNetworking.send(new ContentDiffRequestC2SPayload(channel.id(), hash, missing));
                    continue;
                }
            }
            ClientPlayNetworking.send(new ContentRequestC2SPayload(channel.id(), hash));
        }
        // 「内容没变」不代表「客户端不用动」：服务端执行 /sre:reload 时内容本来就可能一个字节都没变
        // （哈希因此不变），但服务端已经按最新索引重建过一遍（例如自定义物品 → 职业商店）。这里把
        // 没变的通道在本地重新解析一遍（不重新下载、不重新落盘），并级联它依赖的内容，客户端才会
        // 跟着重建。unchanged 按 LOAD_ORDER 收集，所以「物品索引 → 职业 → 修饰符」的依赖一定先就绪。
        for (int i = 0; i < unchanged.size(); i++) {
            ContentChannel channel = unchanged.get(i);
            boolean coveredByEarlier = false;
            for (int j = 0; j < i; j++) {
                if (unchanged.get(j).dependentsTransitive().contains(channel)) {
                    // 排在前面的通道会级联到它（顺序还是 LOAD_ORDER），不用再来一次
                    coveredByEarlier = true;
                    break;
                }
            }
            if (coveredByEarlier) {
                continue;
            }
            String json = APPLIED_JSON.get(channel);
            if (json == null) {
                continue;
            }
            apply(channel, APPLIED_HASHES.getOrDefault(channel, ""), json);
        }
    }

    private static void handleData(ContentDataS2CPayload payload) {
        ContentChannel channel = ContentChannel.byId(payload.channel());
        if (channel == null || !APPLIERS.containsKey(channel)) {
            return;
        }
        String hash = payload.hash();
        if (hash == null || hash.isEmpty() || payload.totalChunks() <= 1) {
            // 单包（含空内容）：直接解压应用。
            String json = inflate(payload.data());
            if (json != null) {
                apply(channel, hash == null ? "" : hash, json, true);
            }
            return;
        }
        String key = channel.id() + "@" + hash;
        String json = receiveChunkedJson(ASSEMBLIES, key, payload.chunkIndex(), payload.totalChunks(), payload.data());
        if (json != null) {
            PENDING_MANIFESTS.remove(channel);
            apply(channel, hash, json, true);
        }
    }

    private static void handleDiffData(ContentDiffDataS2CPayload payload) {
        ContentChannel channel = ContentChannel.byId(payload.channel());
        if (channel == null || !channel.supportsEntryDiff() || !APPLIERS.containsKey(channel)) {
            return;
        }
        String manifestHash = payload.manifestHash() == null ? "" : payload.manifestHash();
        String diffJson = receiveChunkedJson(DIFF_ASSEMBLIES, channel.id() + "@diff@" + manifestHash,
                payload.chunkIndex(), payload.totalChunks(), payload.data());
        if (diffJson == null) {
            return;
        }
        try {
            Map<String, String> decoded = ContentEntryManifest.decodeDiffEntries(channel, diffJson);
            ENTRY_CACHE.putEntries(channel, decoded);
        } catch (Exception e) {
            SRE.LOGGER.error("[ContentSync] Failed to decode diff entries for {}", channel.id(), e);
        }
        PendingManifest pending = PENDING_MANIFESTS.remove(channel);
        if (pending == null) {
            return;
        }
        String assembled = ENTRY_CACHE.assembleIfComplete(channel, pending.fingerprints());
        if (assembled != null) {
            apply(channel, pending.channelHash(), assembled, true);
        } else {
            // 若服务端在传输期间重载导致条目变化，兜底拉取一次完整通道内容
            ClientPlayNetworking.send(new ContentRequestC2SPayload(channel.id(), manifestHash));
        }
    }

    @Nullable
    private static String receiveChunkedJson(Map<String, Assembly> map, String key,
                                             int index, int totalChunks, byte[] data) {
        if (totalChunks <= 1) {
            if (data == null || data.length == 0) {
                return "";
            }
            return inflate(data);
        }
        Assembly assembly = map.get(key);
        if (assembly == null || assembly.chunks.length != totalChunks) {
            assembly = new Assembly(totalChunks);
            map.put(key, assembly);
        }
        if (index < 0 || index >= assembly.chunks.length || assembly.chunks[index] != null) {
            return null;
        }
        assembly.chunks[index] = data;
        assembly.received++;
        if (assembly.received < assembly.chunks.length) {
            return null;
        }
        map.remove(key);
        int total = 0;
        for (byte[] chunk : assembly.chunks) {
            total += chunk.length;
        }
        byte[] merged = new byte[total];
        int offset = 0;
        for (byte[] chunk : assembly.chunks) {
            System.arraycopy(chunk, 0, merged, offset, chunk.length);
            offset += chunk.length;
        }
        return inflate(merged);
    }

    private static void seedEntryCacheIfEmpty(ContentChannel channel) {
        if (!ENTRY_CACHE.isEmpty(channel)) {
            return;
        }
        Path dir = channelCacheDir(channel);
        if (Files.isDirectory(dir)) {
            try (Stream<Path> stream = Files.list(dir)) {
                stream.filter(Files::isRegularFile).forEach(file -> {
                    try {
                        ENTRY_CACHE.ingestChannelJson(channel, Files.readString(file, StandardCharsets.UTF_8));
                    } catch (IOException ignored) {
                    }
                });
            } catch (IOException ignored) {
            }
        }
        Path localCopy = FabricLoader.getInstance().getConfigDir().resolve(channel.fileName());
        if (Files.isRegularFile(localCopy)) {
            try {
                ENTRY_CACHE.ingestChannelJson(channel, Files.readString(localCopy, StandardCharsets.UTF_8));
            } catch (IOException ignored) {
            }
        }
    }

    @Nullable
    private static String inflate(byte[] data) {
        try {
            return SyncCodec.inflateToString(data);
        } catch (IOException e) {
            SRE.LOGGER.error("[ContentSync] Failed to decompress synced content", e);
            return null;
        }
    }

    // ==================== 应用 ====================

    private static void apply(ContentChannel channel, String hash, String json) {
        apply(channel, hash, json, false);
    }

    /**
     * 应用内容、记录哈希，并把依赖它的通道重新解析一遍。
     *
     * @param persist 是否写入本地缓存（来自网络的新内容才需要；命中缓存时已经有了）
     */
    private static void apply(ContentChannel channel, String hash, String json, boolean persist) {
        if (!applyChannel(channel, hash, json, persist)) {
            return;
        }
        // 本通道是别的通道的解析依赖（自定义物品索引 → 职业 / 修饰符）：已经应用过的依赖者要
        // 重新注册一遍。否则「职业先到、物品后到」时，职业商店里那条自定义物品会一直缺失。
        refreshDependents(channel);
    }

    /**
     * 各系统自己应用内容。返回是否成功；失败时保留该通道旧的「已应用」记录，
     * 下次握手会再试一次（不会把失败当成功）。
     */
    private static boolean applyChannel(ContentChannel channel, String hash, String json, boolean persist) {
        Applier applier = APPLIERS.get(channel);
        if (applier == null) {
            return false;
        }
        String content = json == null ? "" : json;
        try {
            applier.apply(content);
        } catch (Exception e) {
            SRE.LOGGER.error("[ContentSync] Failed to apply synced content for {}", channel.id(), e);
            return false;
        }
        APPLIED_HASHES.put(channel, hash == null ? "" : hash);
        APPLIED_JSON.put(channel, content);
        if (persist && hash != null && !hash.isEmpty()) {
            writeCache(channel, hash, content);
            if (channel.supportsEntryDiff()) {
                ENTRY_CACHE.ingestChannelJson(channel, content);
            }
        }
        return true;
    }

    /**
     * 把「本次会话已经应用过、且依赖 {@code channel}」的通道重新解析一遍（含间接依赖，见
     * {@link ContentChannel#dependentsTransitive()}）。
     *
     * <p>
     * 内容没有变化，所以不重新落盘、不改已应用哈希（否则会把同一个哈希当成新内容）。
     */
    private static void refreshDependents(ContentChannel channel) {
        for (ContentChannel dependent : channel.dependentsTransitive()) {
            String json = APPLIED_JSON.get(dependent);
            if (json == null) {
                continue; // 本次会话还没同步过这个通道，没有需要刷新的东西
            }
            String hash = APPLIED_HASHES.getOrDefault(dependent, "");
            applyChannel(dependent, hash, json, false);
        }
    }

    /** 本次会话该通道已应用的内容（未同步返回 null）。 */
    @Nullable
    public static String appliedJson(ContentChannel channel) {
        return APPLIED_JSON.get(channel);
    }

    /** 本次会话该通道已应用的哈希（未同步返回 null）。 */
    @Nullable
    public static String appliedHash(ContentChannel channel) {
        return APPLIED_HASHES.get(channel);
    }

    // ==================== 本地缓存 ====================

    private static Path channelCacheDir(ContentChannel channel) {
        return CACHE_ROOT.resolve(channel.id());
    }

    private static Path cacheFile(ContentChannel channel, String hash) {
        return channelCacheDir(channel).resolve(hash + ".json");
    }

    /** 读缓存并校验哈希（文件损坏 / 不是同一份内容都按未命中处理）。 */
    @Nullable
    private static String readCache(ContentChannel channel, String hash) {
        Path file = cacheFile(channel, hash);
        if (!SyncCodec.isValidHash(hash) || !Files.isRegularFile(file)) {
            return null;
        }
        try {
            String json = Files.readString(file, StandardCharsets.UTF_8);
            if (!SyncCodec.hash(channel, json).equals(hash)) {
                Files.deleteIfExists(file);
                return null;
            }
            touch(file);
            return json;
        } catch (IOException e) {
            SRE.LOGGER.warn("[ContentSync] Failed to read cached content {}", file, e);
            return null;
        }
    }

    private static void writeCache(ContentChannel channel, String hash, String json) {
        try {
            Path dir = channelCacheDir(channel);
            Files.createDirectories(dir);
            Path file = cacheFile(channel, hash);
            Files.writeString(file, json, StandardCharsets.UTF_8);
            touch(file);
            enforceLimit(dir);
        } catch (IOException e) {
            SRE.LOGGER.warn("[ContentSync] Failed to persist synced content for {}", channel.id(), e);
        }
    }

    private static void touch(Path file) {
        try {
            Files.setLastModifiedTime(file, FileTime.fromMillis(System.currentTimeMillis()));
        } catch (IOException ignored) {
        }
    }

    /** 超过上限时按最近使用时间淘汰最旧的缓存。 */
    private static void enforceLimit(Path dir) {
        try (Stream<Path> stream = Files.list(dir)) {
            List<Path> files = stream.filter(Files::isRegularFile).toList();
            if (files.size() <= MAX_CACHED_PER_CHANNEL) {
                return;
            }
            files.stream()
                    .sorted(Comparator.comparingLong(ContentSyncClient::lastModified))
                    .limit(files.size() - MAX_CACHED_PER_CHANNEL)
                    .forEach(path -> {
                        try {
                            Files.deleteIfExists(path);
                        } catch (IOException ignored) {
                        }
                    });
        } catch (IOException e) {
            SRE.LOGGER.warn("[ContentSync] Failed to clean cache dir {}", dir, e);
        }
    }

    private static long lastModified(Path path) {
        try {
            return Files.getLastModifiedTime(path).toMillis();
        } catch (IOException e) {
            return 0L;
        }
    }

    // ==================== 会话清理 ====================

    /**
     * 断开连接 / 离开世界时调用：清掉「本次会话已应用」的记录与未接收完的分块，
     * 磁盘缓存保留（下次加入同一台服务器可以直接命中）。
     */
    public static void clearSession() {
        APPLIED_HASHES.clear();
        APPLIED_JSON.clear();
        PENDING_MANIFESTS.clear();
        ASSEMBLIES.clear();
        DIFF_ASSEMBLIES.clear();
        for (BiConsumer<Boolean, String> cb : PENDING_SAVE_ACKS.values()) {
            cb.accept(false, "Disconnected");
        }
        PENDING_SAVE_ACKS.clear();
    }

    /** 清掉全部本地缓存（调试 / 排障用）。 */
    public static void clearDiskCache() {
        ENTRY_CACHE.clearAll();
        try {
            if (!Files.isDirectory(CACHE_ROOT)) {
                return;
            }
            try (Stream<Path> stream = Files.walk(CACHE_ROOT)) {
                stream.sorted(Comparator.reverseOrder()).forEach(path -> {
                    try {
                        Files.deleteIfExists(path);
                    } catch (IOException ignored) {
                    }
                });
            }
        } catch (IOException e) {
            SRE.LOGGER.warn("[ContentSync] Failed to clear disk cache", e);
        }
    }
}
