package io.wifi.starrailexpress.synccontent;

import com.google.gson.*;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * 客户端按条目指纹持久化的本地内容缓存：按 (channel, fingerprint) 存储单个自定义职业/物品配置，
 * 使跨服共享相同条目或服务端微调个别职业时，仅下载存在指纹差异的条目。
 */
public final class ContentEntryCache {

    public static final int MAX_ENTRIES_PER_CHANNEL = 512;
    private static final Logger LOGGER = LoggerFactory.getLogger("SRE-ContentEntryCache");
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private static final class CachedRecord {
        final String id;
        long lastAccessMs;
        final String canonicalJson;

        CachedRecord(String id, long lastAccessMs, String canonicalJson) {
            this.id = id;
            this.lastAccessMs = lastAccessMs;
            this.canonicalJson = canonicalJson;
        }
    }

    private final Path cacheDir;
    private final Map<ContentChannel, Map<String, CachedRecord>> loaded = new EnumMap<>(ContentChannel.class);

    public ContentEntryCache(Path cacheDir) {
        this.cacheDir = cacheDir;
    }

    private Map<String, CachedRecord> ensureLoaded(ContentChannel channel) {
        Map<String, CachedRecord> map = loaded.get(channel);
        if (map != null) {
            return map;
        }
        map = new LinkedHashMap<>();
        loaded.put(channel, map);
        if (cacheDir == null || !channel.supportsEntryDiff()) {
            return map;
        }
        Path file = storeFile(channel);
        if (!Files.isRegularFile(file)) {
            return map;
        }
        try {
            String raw = Files.readString(file, StandardCharsets.UTF_8);
            JsonObject root = JsonParser.parseString(raw).getAsJsonObject();
            if (root.has("entries") && root.get("entries").isJsonObject()) {
                for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("entries").entrySet()) {
                    if (!e.getValue().isJsonObject()) continue;
                    String fp = e.getKey();
                    JsonObject rec = e.getValue().getAsJsonObject();
                    String id = rec.has("id") ? rec.get("id").getAsString() : "";
                    long ts = rec.has("ts") ? rec.get("ts").getAsLong() : 0L;
                    String json = rec.has("json") ? rec.get("json").getAsString() : "";
                    if (!id.isEmpty() && !json.isEmpty()
                            && SyncCodec.isValidEntryFingerprint(fp)
                            && SyncCodec.entryFingerprint(channel, id, json).equals(fp)) {
                        map.put(fp, new CachedRecord(id, ts, json));
                    }
                }
            }
        } catch (Exception e) {
            LOGGER.warn("[ContentEntryCache] Failed to load cache for {}: {}", channel.id(), e.getMessage());
        }
        return map;
    }

    private Path storeFile(ContentChannel channel) {
        return cacheDir.resolve(channel.id() + "_v" + channel.protocolVersion() + ".json");
    }

    public synchronized boolean isEmpty(ContentChannel channel) {
        return ensureLoaded(channel).isEmpty();
    }

    @Nullable
    public synchronized String getByFingerprint(ContentChannel channel, String expectedId, String fingerprint) {
        if (channel == null || fingerprint == null) return null;
        CachedRecord rec = ensureLoaded(channel).get(fingerprint);
        if (rec == null) return null;
        if (expectedId != null && !expectedId.equalsIgnoreCase(rec.id)) {
            return null;
        }
        rec.lastAccessMs = System.currentTimeMillis();
        return rec.canonicalJson;
    }

    /** 对比服务端清单，返回本地缓存未命中的条目 ID（按服务端顺序）。 */
    public synchronized List<String> findMissingIds(ContentChannel channel, Map<String, String> serverFingerprints) {
        if (channel == null || serverFingerprints == null || serverFingerprints.isEmpty()) {
            return List.of();
        }
        Map<String, CachedRecord> store = ensureLoaded(channel);
        List<String> missing = new ArrayList<>();
        for (Map.Entry<String, String> e : serverFingerprints.entrySet()) {
            String id = e.getKey();
            String fp = e.getValue();
            CachedRecord rec = store.get(fp);
            if (rec == null || !id.equalsIgnoreCase(rec.id)) {
                missing.add(id);
            }
        }
        return missing;
    }

    /** 写入增量或完整同步得到的条目并落盘（按 LRU 控制每通道上限 512 条）。 */
    public synchronized void putEntries(ContentChannel channel, Map<String, String> entryJsonById) {
        if (channel == null || !channel.supportsEntryDiff() || entryJsonById == null || entryJsonById.isEmpty()) {
            return;
        }
        Map<String, CachedRecord> store = ensureLoaded(channel);
        long now = System.currentTimeMillis();
        boolean changed = false;
        for (Map.Entry<String, String> e : entryJsonById.entrySet()) {
            if (e.getKey() == null || e.getValue() == null || e.getValue().isBlank()) continue;
            String id = e.getKey().trim().toLowerCase(Locale.ROOT);
            JsonObject sorted = ContentEntryManifest.sortJsonKeys(JsonParser.parseString(e.getValue())).getAsJsonObject();
            String canonical = GSON.toJson(sorted);
            String fp = SyncCodec.entryFingerprint(channel, id, canonical);
            store.put(fp, new CachedRecord(id, now, canonical));
            changed = true;
        }
        if (changed) {
            enforceLimit(store);
            persist(channel, store);
        }
    }

    /** 将完整通道 JSON 拆分为单条目写入缓存。 */
    public synchronized void ingestChannelJson(ContentChannel channel, String fullChannelJson) {
        if (channel == null || !channel.supportsEntryDiff() || fullChannelJson == null || fullChannelJson.isBlank()) {
            return;
        }
        ContentEntryManifest.Snapshot snap = ContentEntryManifest.buildSnapshot(channel, fullChannelJson);
        if (!snap.entryJsonById().isEmpty()) {
            putEntries(channel, snap.entryJsonById());
        }
    }

    /** 若服务端清单中的所有条目均已在本地缓存命中，则直接拼装规范化通道 JSON 并返回。 */
    @Nullable
    public synchronized String assembleIfComplete(ContentChannel channel, Map<String, String> serverFingerprints) {
        if (channel == null || !channel.supportsEntryDiff() || serverFingerprints == null || serverFingerprints.isEmpty()) {
            return null;
        }
        Map<String, CachedRecord> store = ensureLoaded(channel);
        Map<String, String> byFp = new HashMap<>(serverFingerprints.size());
        long now = System.currentTimeMillis();
        boolean touched = false;
        for (Map.Entry<String, String> e : serverFingerprints.entrySet()) {
            String id = e.getKey();
            String fp = e.getValue();
            CachedRecord rec = store.get(fp);
            if (rec == null || !id.equalsIgnoreCase(rec.id)) {
                return null;
            }
            rec.lastAccessMs = now;
            touched = true;
            byFp.put(fp, rec.canonicalJson);
        }
        String assembled = ContentEntryManifest.assembleFromFingerprints(channel, serverFingerprints, byFp);
        if (assembled != null && touched) {
            persist(channel, store);
        }
        return assembled;
    }

    public synchronized void clearAll() {
        loaded.clear();
        if (cacheDir == null || !Files.isDirectory(cacheDir)) {
            return;
        }
        for (ContentChannel ch : ContentChannel.values()) {
            try {
                Files.deleteIfExists(storeFile(ch));
            } catch (Exception ignored) {
            }
        }
    }

    private void enforceLimit(Map<String, CachedRecord> store) {
        if (store.size() <= MAX_ENTRIES_PER_CHANNEL) {
            return;
        }
        int excess = store.size() - MAX_ENTRIES_PER_CHANNEL;
        List<Map.Entry<String, CachedRecord>> ordered = store.entrySet().stream()
                .sorted(Comparator.comparingLong(e -> e.getValue().lastAccessMs))
                .limit(excess)
                .toList();
        for (Map.Entry<String, CachedRecord> e : ordered) {
            store.remove(e.getKey());
        }
    }

    private void persist(ContentChannel channel, Map<String, CachedRecord> store) {
        if (cacheDir == null) return;
        try {
            Files.createDirectories(cacheDir);
            JsonObject entries = new JsonObject();
            for (Map.Entry<String, CachedRecord> e : store.entrySet()) {
                JsonObject rec = new JsonObject();
                rec.addProperty("id", e.getValue().id);
                rec.addProperty("ts", e.getValue().lastAccessMs);
                rec.addProperty("json", e.getValue().canonicalJson);
                entries.add(e.getKey(), rec);
            }
            JsonObject root = new JsonObject();
            root.add("entries", entries);
            Files.writeString(storeFile(channel), GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (Exception e) {
            LOGGER.warn("[ContentEntryCache] Failed to persist cache for {}: {}", channel.id(), e.getMessage());
        }
    }
}
