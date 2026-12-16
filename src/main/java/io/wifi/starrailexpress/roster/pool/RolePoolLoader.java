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

package io.wifi.starrailexpress.roster.pool;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import io.wifi.starrailexpress.SRE;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * 职业池 JSON 配置加载器。
 *
 * <p>
 * 默认配置来自 {@code data/starrailexpress/role_pools.json}；数据包可以在
 * {@code data/<命名空间>/role_pools/*.json} 添加新池子，或与默认配置同 id 覆盖 / 增量修改，
 * 也可以用 {@code "enabled": false} 删除已有池子。多个文件按资源路径排序后依次合并，
 * 后出现的定义覆盖先出现的同名字段。
 */
public final class RolePoolLoader {

    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final String DEFAULT_PATH = "data/starrailexpress/role_pools.json";
    private static final String POOL_DIR = "role_pools";

    /** 一次加载完成后的不可变快照，json 用于同步给客户端。 */
    public record Snapshot(List<RolePool> pools, Map<String, Integer> orders, String json) {
        public Snapshot {
            pools = List.copyOf(pools);
            orders = Map.copyOf(orders);
        }
    }

    private RolePoolLoader() {
    }

    /** 类路径中的默认配置，供尚未触发数据包重载时（含单元测试）使用。 */
    public static Snapshot loadFromClasspath() {
        try (InputStream in = RolePoolLoader.class.getClassLoader().getResourceAsStream(DEFAULT_PATH)) {
            if (in == null) {
                SRE.LOGGER.error("[RolePool] 缺少默认职业池配置：{}", DEFAULT_PATH);
                return new Snapshot(List.of(), Map.of(), "{\"pools\":[]}");
            }
            String json = readAll(in);
            return merge(parseConfigs(json, DEFAULT_PATH), DEFAULT_PATH);
        } catch (IOException e) {
            SRE.LOGGER.error("[RolePool] 读取默认职业池配置失败：{}", DEFAULT_PATH, e);
            return new Snapshot(List.of(), Map.of(), "{\"pools\":[]}");
        }
    }

    /** 服务端数据包重载：默认配置 + 所有 {@code role_pools/*.json}。 */
    public static Snapshot load(ResourceManager manager) {
        LinkedHashMap<ResourceLocation, String> sources = new LinkedHashMap<>();
        collect(manager, "", loc -> loc.getPath().equals("role_pools.json"), sources);
        collect(manager, POOL_DIR, loc -> loc.getPath().endsWith(".json"), sources);

        List<RolePoolConfig> configs = new ArrayList<>();
        for (Map.Entry<ResourceLocation, String> entry : sources.entrySet()) {
            try {
                configs.addAll(parseConfigs(entry.getValue(), entry.getKey().toString()));
            } catch (RuntimeException e) {
                SRE.LOGGER.error("[RolePool] 忽略非法职业池配置：{}", entry.getKey(), e);
            }
        }
        return merge(configs, "datapack");
    }

    /** 解析客户端同步过来的完整快照 JSON。 */
    public static Snapshot parseSnapshot(String json) {
        try {
            return merge(parseConfigs(json, "network"), "network");
        } catch (RuntimeException e) {
            SRE.LOGGER.error("[RolePool] 客户端忽略非法职业池同步数据", e);
            return new Snapshot(List.of(), Map.of(), "{\"pools\":[]}");
        }
    }

    /** 在已有快照上应用一段增量配置（单测与数据包合并共用）。 */
    public static Snapshot applyPatch(String patchJson, Snapshot base) {
        List<RolePoolConfig> configs = new ArrayList<>(parseConfigs(base.json(), "base"));
        configs.addAll(parseConfigs(patchJson, "patch"));
        return merge(configs, "patch");
    }

    private static void collect(ResourceManager manager, String prefix,
            java.util.function.Predicate<ResourceLocation> filter,
            Map<ResourceLocation, String> out) {
        for (Map.Entry<ResourceLocation, Resource> entry : manager.listResources(prefix, filter).entrySet()) {
            try (Reader reader = new InputStreamReader(entry.getValue().open(), StandardCharsets.UTF_8)) {
                out.put(entry.getKey(), readAll(reader));
            } catch (IOException e) {
                SRE.LOGGER.error("[RolePool] 读取职业池配置失败：{}", entry.getKey(), e);
            }
        }
    }

    private static String readAll(Reader reader) throws IOException {
        StringBuilder sb = new StringBuilder();
        char[] buffer = new char[4096];
        int read;
        while ((read = reader.read(buffer)) != -1) {
            sb.append(buffer, 0, read);
        }
        return sb.toString();
    }

    private static String readAll(InputStream in) throws IOException {
        return readAll(new InputStreamReader(in, StandardCharsets.UTF_8));
    }

    private static List<RolePoolConfig> parseConfigs(String json, String source) {
        JsonElement root = JsonParser.parseString(json);
        if (root == null || root.isJsonNull()) {
            return List.of();
        }
        if (root.isJsonArray()) {
            return List.of(GSON.fromJson(root, RolePoolConfig[].class));
        }
        JsonObject obj = root.getAsJsonObject();
        if (obj.has("pools")) {
            JsonArray array = obj.getAsJsonArray("pools");
            return List.of(GSON.fromJson(array, RolePoolConfig[].class));
        }
        return List.of(GSON.fromJson(obj, RolePoolConfig.class));
    }

    private static Snapshot merge(List<RolePoolConfig> configs, String source) {
        LinkedHashMap<String, Entry> entries = new LinkedHashMap<>();
        int nextOrder = 0;
        for (RolePoolConfig config : configs) {
            if (config == null || config.id == null || config.id.isBlank()) {
                SRE.LOGGER.warn("[RolePool] {} 中有缺少 id 的配置，已忽略", source);
                continue;
            }
            String id = config.id.trim();
            if (!id.matches("[a-z0-9_.-]+")) {
                SRE.LOGGER.warn("[RolePool] {} 中职业池 id 非法：{}", source, id);
                continue;
            }
            if (!config.isEnabled()) {
                entries.remove(id);
                continue;
            }
            Entry entry = entries.get(id);
            if (entry == null) {
                int order = config.orderOrDefault(nextOrder);
                entry = new Entry(id, config.name == null || config.name.isBlank() ? id : config.name.trim(), order);
                entries.put(id, entry);
            }
            nextOrder = Math.max(nextOrder, entry.order + 10);
            if (config.name != null && !config.name.isBlank()) {
                entry.name = config.name.trim();
            }
            if (config.order != null) {
                entry.order = config.order;
            }
            if (config.roles != null) {
                entry.roles = rolePaths(config.roles);
            }
            if (config.addRoles != null) {
                entry.roles = addAll(entry.roles, rolePaths(config.addRoles));
            }
            if (config.removeRoles != null) {
                entry.roles = removeAll(entry.roles, rolePaths(config.removeRoles));
            }
            if (config.modifiers != null) {
                entry.modifiers = cleanList(config.modifiers);
            }
            if (config.addModifiers != null) {
                entry.modifiers = addAll(entry.modifiers, config.addModifiers);
            }
            if (config.removeModifiers != null) {
                entry.modifiers = removeAll(entry.modifiers, config.removeModifiers);
            }
        }

        List<Entry> ordered = new ArrayList<>(entries.values());
        ordered.sort(Comparator.comparingInt((Entry e) -> e.order).thenComparing(e -> e.id));
        List<RolePool> pools = new ArrayList<>();
        Map<String, Integer> orders = new LinkedHashMap<>();
        JsonArray array = new JsonArray();
        for (Entry entry : ordered) {
            pools.add(RolePool.of(entry.id, entry.name, entry.roles, entry.modifiers));
            orders.put(entry.id, entry.order);
            JsonObject obj = new JsonObject();
            obj.addProperty("id", entry.id);
            obj.addProperty("name", entry.name);
            obj.addProperty("order", entry.order);
            obj.add("roles", strings(entry.roles));
            obj.add("modifiers", strings(entry.modifiers));
            array.add(obj);
        }
        JsonObject root = new JsonObject();
        root.add("pools", array);
        return new Snapshot(pools, orders, GSON.toJson(root));
    }

    private static JsonArray strings(List<String> values) {
        JsonArray array = new JsonArray();
        for (String value : values) {
            array.add(value);
        }
        return array;
    }

    // 职业池和编辑器使用唯一的 path，数据包也可填写自定义职业的完整 ID。
    private static List<String> rolePaths(List<String> values) {
        String prefix = "customrole:";
        return cleanList(values).stream()
                .map(id -> id.startsWith(prefix) && id.length() > prefix.length() ? id.substring(prefix.length()) : id)
                .distinct().toList();
    }

    private static List<String> cleanList(List<String> values) {
        LinkedHashMap<String, Boolean> seen = new LinkedHashMap<>();
        if (values != null) {
            for (String value : values) {
                if (value != null && !value.isBlank()) {
                    seen.put(value.trim(), Boolean.TRUE);
                }
            }
        }
        return List.copyOf(seen.keySet());
    }

    private static List<String> addAll(List<String> base, List<String> added) {
        LinkedHashMap<String, Boolean> seen = new LinkedHashMap<>();
        for (String value : base) {
            seen.put(value, Boolean.TRUE);
        }
        for (String value : cleanList(added)) {
            seen.put(value, Boolean.TRUE);
        }
        return List.copyOf(seen.keySet());
    }

    private static List<String> removeAll(List<String> base, List<String> removed) {
        List<String> drop = cleanList(removed);
        List<String> result = new ArrayList<>();
        for (String value : base) {
            if (!drop.contains(value)) {
                result.add(value);
            }
        }
        return List.copyOf(result);
    }

    private static final class Entry {
        final String id;
        String name;
        int order;
        List<String> roles = List.of();
        List<String> modifiers = List.of();

        Entry(String id, String name, int order) {
            this.id = id;
            this.name = name;
            this.order = order;
        }
    }
}
