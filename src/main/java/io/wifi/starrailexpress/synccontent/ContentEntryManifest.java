package io.wifi.starrailexpress.synccontent;

import com.google.gson.*;

import java.util.*;

/**
 * 按条目粒度拆分、规范化序列化、计算指纹与差分重组的纯 Java 工具。
 *
 * <p>服务端与客户端均使用同一套规范化规则：对条目 JSON 对象按键名递归排序后再计算
 * 32 位十六进制指纹，确保不同编辑器或不同序列化顺序不会产生无意义的指纹抖动。
 */
public final class ContentEntryManifest {

    private static final Gson CANONICAL_GSON = new GsonBuilder().disableHtmlEscaping().create();

    public record Snapshot(
            String canonicalChannelJson,
            String channelHash,
            LinkedHashMap<String, String> fingerprints,
            Map<String, String> entryJsonById) {}

    private ContentEntryManifest() {}

    /** 递归按字典序重排 JsonObject 字段键名，数组保持原有序。 */
    public static JsonElement sortJsonKeys(JsonElement el) {
        if (el == null || el.isJsonNull() || el.isJsonPrimitive()) {
            return el;
        }
        if (el.isJsonArray()) {
            JsonArray arr = el.getAsJsonArray();
            JsonArray out = new JsonArray(arr.size());
            for (JsonElement child : arr) {
                out.add(sortJsonKeys(child));
            }
            return out;
        }
        if (el.isJsonObject()) {
            JsonObject obj = el.getAsJsonObject();
            TreeMap<String, JsonElement> sorted = new TreeMap<>();
            for (Map.Entry<String, JsonElement> e : obj.entrySet()) {
                sorted.put(e.getKey(), sortJsonKeys(e.getValue()));
            }
            JsonObject out = new JsonObject();
            for (Map.Entry<String, JsonElement> e : sorted.entrySet()) {
                out.add(e.getKey(), e.getValue());
            }
            return out;
        }
        return el;
    }

    /** 将通道完整 JSON 解析为规范化快照（通道整体哈希 + 每条 ID -> 32 位指纹 / 规范 JSON）。 */
    public static Snapshot buildSnapshot(ContentChannel channel, String rawChannelJson) {
        if (channel == null || rawChannelJson == null || rawChannelJson.isBlank()) {
            return new Snapshot("", "", new LinkedHashMap<>(), Map.of());
        }
        if (!channel.supportsEntryDiff()) {
            return new Snapshot(rawChannelJson, SyncCodec.hash(channel, rawChannelJson),
                    new LinkedHashMap<>(), Map.of());
        }

        JsonObject root;
        try {
            JsonElement parsed = JsonParser.parseString(rawChannelJson);
            if (!parsed.isJsonObject()) {
                return new Snapshot(rawChannelJson, SyncCodec.hash(channel, rawChannelJson),
                        new LinkedHashMap<>(), Map.of());
            }
            root = parsed.getAsJsonObject();
        } catch (Exception e) {
            return new Snapshot(rawChannelJson, SyncCodec.hash(channel, rawChannelJson),
                    new LinkedHashMap<>(), Map.of());
        }

        String arrayKey = channel.rootArrayKey();
        String idField = channel.entryIdField();
        JsonArray arr = root.has(arrayKey) && root.get(arrayKey).isJsonArray()
                ? root.getAsJsonArray(arrayKey) : null;
        if (arr == null || arr.isEmpty()) {
            return new Snapshot("", "", new LinkedHashMap<>(), Map.of());
        }

        LinkedHashMap<String, JsonObject> canonicalObjById = new LinkedHashMap<>();
        LinkedHashMap<String, String> entryJsonById = new LinkedHashMap<>();
        LinkedHashMap<String, String> fingerprints = new LinkedHashMap<>();
        for (JsonElement el : arr) {
            if (!el.isJsonObject()) continue;
            JsonObject obj = el.getAsJsonObject();
            String rawId = obj.has(idField) && obj.get(idField).isJsonPrimitive()
                    ? obj.get(idField).getAsString() : "";
            String id = rawId.trim().toLowerCase(Locale.ROOT);
            if (id.isEmpty()) continue;

            JsonObject copy = obj.deepCopy();
            copy.addProperty(idField, id);
            JsonObject sorted = sortJsonKeys(copy).getAsJsonObject();
            String canonicalEntryJson = CANONICAL_GSON.toJson(sorted);
            String fp = SyncCodec.entryFingerprint(channel, id, canonicalEntryJson);

            canonicalObjById.put(id, sorted);
            entryJsonById.put(id, canonicalEntryJson);
            fingerprints.put(id, fp);
        }

        if (canonicalObjById.isEmpty()) {
            return new Snapshot("", "", new LinkedHashMap<>(), Map.of());
        }

        JsonArray outArr = new JsonArray(canonicalObjById.size());
        for (JsonObject obj : canonicalObjById.values()) {
            outArr.add(obj);
        }
        JsonObject outRoot = new JsonObject();
        outRoot.add(arrayKey, outArr);
        String canonicalChannel = CANONICAL_GSON.toJson(outRoot);
        String channelHash = SyncCodec.hash(channel, canonicalChannel);
        return new Snapshot(canonicalChannel, channelHash, fingerprints, Collections.unmodifiableMap(entryJsonById));
    }

    /** 服务端打包仅缺失/变更条目的差分载荷：{ "entries": { "<id>": <obj>, ... } }。 */
    public static String encodeDiffEntries(Map<String, String> subsetById) {
        JsonObject entries = new JsonObject();
        if (subsetById != null) {
            for (Map.Entry<String, String> e : subsetById.entrySet()) {
                if (e.getKey() == null || e.getValue() == null) continue;
                try {
                    entries.add(e.getKey(), JsonParser.parseString(e.getValue()));
                } catch (Exception ignored) {
                }
            }
        }
        JsonObject root = new JsonObject();
        root.add("entries", entries);
        return CANONICAL_GSON.toJson(root);
    }

    /** 客户端解析服务端下发的差分条目集合，返回 id -> canonicalEntryJson。 */
    public static Map<String, String> decodeDiffEntries(ContentChannel channel, String diffJson) {
        Map<String, String> out = new LinkedHashMap<>();
        if (channel == null || diffJson == null || diffJson.isBlank()) {
            return out;
        }
        String idField = channel.entryIdField();
        JsonObject root = JsonParser.parseString(diffJson).getAsJsonObject();
        if (!root.has("entries") || !root.get("entries").isJsonObject()) {
            return out;
        }
        for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("entries").entrySet()) {
            if (!e.getValue().isJsonObject()) continue;
            JsonObject obj = e.getValue().getAsJsonObject().deepCopy();
            String id = e.getKey().trim().toLowerCase(Locale.ROOT);
            if (!idField.isEmpty()) {
                obj.addProperty(idField, id);
            }
            JsonObject sorted = sortJsonKeys(obj).getAsJsonObject();
            out.put(id, CANONICAL_GSON.toJson(sorted));
        }
        return out;
    }

    /** 按服务端指纹清单顺序组装规范化完整通道 JSON；任一指纹缺失则返回 null。 */
    public static String assembleFromFingerprints(
            ContentChannel channel,
            Map<String, String> orderedFingerprints,
            Map<String, String> entryJsonByFingerprint) {
        if (channel == null || !channel.supportsEntryDiff() || orderedFingerprints == null || orderedFingerprints.isEmpty()) {
            return null;
        }
        JsonArray arr = new JsonArray(orderedFingerprints.size());
        for (Map.Entry<String, String> e : orderedFingerprints.entrySet()) {
            String fp = e.getValue();
            String json = entryJsonByFingerprint == null ? null : entryJsonByFingerprint.get(fp);
            if (json == null || json.isBlank()) {
                return null;
            }
            try {
                arr.add(JsonParser.parseString(json));
            } catch (Exception ex) {
                return null;
            }
        }
        JsonObject root = new JsonObject();
        root.add(channel.rootArrayKey(), arr);
        return CANONICAL_GSON.toJson(root);
    }
}
