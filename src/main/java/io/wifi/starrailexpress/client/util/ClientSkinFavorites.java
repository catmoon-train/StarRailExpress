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

package io.wifi.starrailexpress.client.util;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 客户端本地皮肤收藏存储（JSON 文件保存在 config 目录，不同步服务端）。
 */
@Environment(EnvType.CLIENT)
public final class ClientSkinFavorites {
    private static final Logger LOGGER = LoggerFactory.getLogger("SRE-SkinFavorites");
    private static final String FILE_NAME = "starrailexpress_favorite_skins.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public record SkinKey(String skinType, String skinName) {}

    public static final String DEFAULT_SKIN = "default";
    // 与 ItemSkinManager.RANDOM_SKIN 保持一致，避免纯工具方法触发 MC 引导
    public static final String RANDOM_SKIN = "random";

    private static volatile Map<String, Set<String>> favorites = Map.of();
    private static volatile boolean loaded = false;

    private ClientSkinFavorites() {
    }

    public static String normalizeSkinType(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String trimmed = raw.trim();
        int colon = trimmed.lastIndexOf(':');
        if (colon >= 0) {
            trimmed = trimmed.substring(colon + 1).trim();
        }
        return trimmed.toLowerCase(Locale.ROOT);
    }

    public static String normalizeSkinName(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        return raw.trim();
    }

    public static boolean isFavoriteable(String skinType, String skinName) {
        String type = normalizeSkinType(skinType);
        String name = normalizeSkinName(skinName);
        return !type.isEmpty() && !name.isEmpty()
                && !DEFAULT_SKIN.equals(name) && !RANDOM_SKIN.equals(name);
    }

    public static int compareFavoriteFirst(boolean favA, boolean favB) {
        return favA == favB ? 0 : (favA ? -1 : 1);
    }

    public static Map<String, Set<String>> toggledCopy(
            Map<String, ? extends Collection<String>> current, String skinType, String skinName) {
        Map<String, Set<String>> copy = normalizeMap(current);
        if (!isFavoriteable(skinType, skinName)) {
            return copy;
        }
        String type = normalizeSkinType(skinType);
        String name = normalizeSkinName(skinName);
        Set<String> bucket = copy.get(type);
        if (bucket != null && bucket.remove(name)) {
            if (bucket.isEmpty()) {
                copy.remove(type);
            }
        } else {
            copy.computeIfAbsent(type, k -> new LinkedHashSet<>()).add(name);
        }
        return copy;
    }

    public static JsonObject toJson(Map<String, ? extends Collection<String>> data) {
        Map<String, Set<String>> normalized = normalizeMap(data);
        JsonObject root = new JsonObject();
        root.addProperty("version", 1);
        JsonObject favObj = new JsonObject();
        for (Map.Entry<String, Set<String>> entry : normalized.entrySet()) {
            JsonArray arr = new JsonArray();
            for (String skinName : entry.getValue()) {
                arr.add(skinName);
            }
            favObj.add(entry.getKey(), arr);
        }
        root.add("favorites", favObj);
        return root;
    }

    public static Map<String, Set<String>> fromJson(JsonObject root) {
        Map<String, Set<String>> result = new LinkedHashMap<>();
        if (root == null) {
            return result;
        }
        JsonElement favEl = root.get("favorites");
        if (favEl == null || !favEl.isJsonObject()) {
            return result;
        }
        for (Map.Entry<String, JsonElement> entry : favEl.getAsJsonObject().entrySet()) {
            String type = normalizeSkinType(entry.getKey());
            if (type.isEmpty() || entry.getValue() == null || !entry.getValue().isJsonArray()) {
                continue;
            }
            for (JsonElement item : entry.getValue().getAsJsonArray()) {
                if (item == null || !item.isJsonPrimitive() || !item.getAsJsonPrimitive().isString()) {
                    continue;
                }
                String name = normalizeSkinName(item.getAsString());
                if (isFavoriteable(type, name)) {
                    result.computeIfAbsent(type, k -> new LinkedHashSet<>()).add(name);
                }
            }
        }
        return result;
    }

    public static Map<String, Set<String>> loadFrom(Path path) {
        if (path == null || !Files.exists(path)) {
            return new LinkedHashMap<>();
        }
        try {
            String raw = Files.readString(path, StandardCharsets.UTF_8);
            if (raw.isBlank()) {
                return new LinkedHashMap<>();
            }
            JsonElement parsed = JsonParser.parseString(raw);
            if (!parsed.isJsonObject()) {
                return new LinkedHashMap<>();
            }
            return fromJson(parsed.getAsJsonObject());
        } catch (Exception e) {
            LOGGER.warn("读取客户端皮肤收藏配置失败，已回退为空：{}", path, e);
            return new LinkedHashMap<>();
        }
    }

    public static void saveTo(Path path, Map<String, ? extends Collection<String>> data) {
        if (path == null) {
            return;
        }
        try {
            Path parent = path.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            String json = GSON.toJson(toJson(data));
            Path tmp = path.resolveSibling(path.getFileName().toString() + ".tmp");
            Files.writeString(tmp, json, StandardCharsets.UTF_8);
            try {
                Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicUnsupported) {
                Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (Exception e) {
            LOGGER.warn("保存客户端皮肤收藏配置失败：{}", path, e);
        }
    }

    public static Path defaultConfigPath() {
        return FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
    }

    public static synchronized void reload() {
        favorites = toImmutableSnapshot(loadFrom(defaultConfigPath()));
        loaded = true;
    }

    private static Map<String, Set<String>> snapshot() {
        if (!loaded) {
            reload();
        }
        return favorites;
    }

    public static boolean isFavorite(String skinType, String skinName) {
        String type = normalizeSkinType(skinType);
        String name = normalizeSkinName(skinName);
        if (type.isEmpty() || name.isEmpty()) {
            return false;
        }
        Set<String> bucket = snapshot().get(type);
        return bucket != null && bucket.contains(name);
    }

    public static synchronized boolean toggleFavorite(String skinType, String skinName) {
        if (!isFavoriteable(skinType, skinName)) {
            return false;
        }
        Map<String, Set<String>> updated = toggledCopy(snapshot(), skinType, skinName);
        favorites = toImmutableSnapshot(updated);
        saveTo(defaultConfigPath(), updated);
        String type = normalizeSkinType(skinType);
        String name = normalizeSkinName(skinName);
        Set<String> bucket = favorites.get(type);
        return bucket != null && bucket.contains(name);
    }

    public static List<SkinKey> listFavorites() {
        List<SkinKey> list = new ArrayList<>();
        for (Map.Entry<String, Set<String>> entry : snapshot().entrySet()) {
            for (String skinName : entry.getValue()) {
                list.add(new SkinKey(entry.getKey(), skinName));
            }
        }
        return List.copyOf(list);
    }

    public static int count() {
        int total = 0;
        for (Set<String> bucket : snapshot().values()) {
            total += bucket.size();
        }
        return total;
    }

    private static Map<String, Set<String>> normalizeMap(Map<String, ? extends Collection<String>> source) {
        Map<String, Set<String>> copy = new LinkedHashMap<>();
        if (source == null) {
            return copy;
        }
        for (Map.Entry<String, ? extends Collection<String>> entry : source.entrySet()) {
            String type = normalizeSkinType(entry.getKey());
            Collection<String> values = entry.getValue();
            if (type.isEmpty() || values == null) {
                continue;
            }
            for (String rawName : values) {
                String name = normalizeSkinName(rawName);
                if (isFavoriteable(type, name)) {
                    copy.computeIfAbsent(type, k -> new LinkedHashSet<>()).add(name);
                }
            }
        }
        return copy;
    }

    private static Map<String, Set<String>> toImmutableSnapshot(Map<String, Set<String>> normalized) {
        if (normalized.isEmpty()) {
            return Map.of();
        }
        Map<String, Set<String>> immutable = new LinkedHashMap<>(normalized.size());
        for (Map.Entry<String, Set<String>> entry : normalized.entrySet()) {
            if (!entry.getValue().isEmpty()) {
                immutable.put(entry.getKey(), Collections.unmodifiableSet(new LinkedHashSet<>(entry.getValue())));
            }
        }
        return Collections.unmodifiableMap(immutable);
    }
}
