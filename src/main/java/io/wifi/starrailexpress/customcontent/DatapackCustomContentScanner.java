package io.wifi.starrailexpress.customcontent;

import com.google.gson.*;
import io.wifi.starrailexpress.customgui.GuiDefinition;
import io.wifi.starrailexpress.customitem.CustomItemConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import io.wifi.starrailexpress.customitem.CustomItemData;
import io.wifi.starrailexpress.customrole.CustomRoleConfig;
import io.wifi.starrailexpress.customrole.CustomRoleData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.level.storage.LevelResource;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * 扫描已启用世界数据包中的 {@code data/<ns>/sre_roles/*.json} 与 {@code data/<ns>/sre_items/*.json}，
 * 并与世界根目录 {@code sre_custom_roles.json} / {@code sre_custom_items.json} 合并（世界配置优先）。
 */
public final class DatapackCustomContentScanner {

    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final Logger LOGGER = LoggerFactory.getLogger("DatapackContent");

    private DatapackCustomContentScanner() {}

    public static CustomItemConfig loadEffectiveItems(MinecraftServer server) {
        if (server == null) {
            return CustomItemConfig.getInstance();
        }
        Path worldRoot = server.getWorldPath(LevelResource.ROOT);
        Path datapacksRoot = server.getWorldPath(LevelResource.DATAPACK_DIR);
        CustomItemConfig worldCfg = CustomItemConfig.loadFromFile(worldRoot);
        Set<String> enabledFilePacks = resolveEnabledPackNames(server);
        return mergeItems(datapacksRoot, enabledFilePacks, worldCfg);
    }

    public static CustomRoleConfig loadEffectiveRoles(MinecraftServer server) {
        if (server == null) {
            return CustomRoleConfig.getInstance();
        }
        Path worldRoot = server.getWorldPath(LevelResource.ROOT);
        Path datapacksRoot = server.getWorldPath(LevelResource.DATAPACK_DIR);
        CustomRoleConfig worldCfg = CustomRoleConfig.loadFromFile(worldRoot);
        Set<String> enabledFilePacks = resolveEnabledPackNames(server);
        return mergeRoles(datapacksRoot, enabledFilePacks, worldCfg);
    }

    /** 只加载明确启用的数据包，按原版优先级覆盖同名界面。 */
    public static Map<String, GuiDefinition> loadGuis(MinecraftServer server) {
        var enabled = new LinkedHashSet<String>();
        for (String id : server.getPackRepository().getSelectedIds()) {
            if (id.startsWith("file/")) enabled.add(id.substring(5));
        }
        return scanGuis(server.getWorldPath(LevelResource.DATAPACK_DIR), enabled);
    }

    static Map<String, GuiDefinition> scanGuis(Path root, Set<String> enabled) {
        var result = new LinkedHashMap<String, GuiDefinition>();
        List<String> priority = List.copyOf(enabled);
        var files = scanDatapackJsonFiles(root, enabled, "sre_guis");
        files.sort(Comparator.comparingInt(f -> priority.indexOf(f.packName)));
        for (ScannedJson file : files) {
            String prefix = "data/" + file.namespace + "/sre_guis/";
            String id = file.namespace + ":" + file.relPath.substring(prefix.length(), file.relPath.length() - 5);
            try {
                if (!GuiDefinition.validId(id)) throw new IllegalArgumentException(id);
                result.put(id, GuiDefinition.parse(file.element));
            } catch (RuntimeException e) {
                LOGGER.warn("[SRE GUI] {}: {}", file.sourceTag(), e.getMessage());
            }
        }
        return result;
    }

    /** 检查数据包下是否有任何 SRE 自定义内容。 */
    public static boolean hasAnyDatapackContent(MinecraftServer server) {
        if (server == null) {
            return false;
        }
        Path datapacksRoot = server.getWorldPath(LevelResource.DATAPACK_DIR);
        if (!Files.isDirectory(datapacksRoot)) {
            return false;
        }
        Set<String> enabled = resolveEnabledPackNames(server);
        return !scanDatapackJsonFiles(datapacksRoot, enabled, "sre_roles").isEmpty()
                || !scanDatapackJsonFiles(datapacksRoot, enabled, "sre_items").isEmpty()
                || !scanDatapackJsonFiles(datapacksRoot, enabled, "sre_guis").isEmpty();
    }

    static CustomItemConfig mergeItems(Path datapacksRoot, Set<String> enabledPackNames, CustomItemConfig worldCfg) {
        Map<String, CustomItemData> merged = new LinkedHashMap<>();
        for (ScannedJson scanned : scanDatapackJsonFiles(datapacksRoot, enabledPackNames, "sre_items")) {
            List<CustomItemData> entries = parseItems(scanned);
            for (CustomItemData d : entries) {
                d.sourcePack = scanned.sourceTag();
                d.sanitize();
                if (!d.id.isBlank()) {
                    merged.put(d.id, d);
                }
            }
        }
        if (worldCfg != null && worldCfg.items != null) {
            for (CustomItemData raw : worldCfg.items) {
                if (raw == null) continue;
                CustomItemData d = raw.copy();
                if (d.sourcePack == null || d.sourcePack.isBlank()) {
                    d.sourcePack = "world";
                }
                d.sanitize();
                if (!d.id.isBlank()) {
                    merged.put(d.id, d);
                }
            }
        }
        CustomItemConfig out = new CustomItemConfig();
        out.items = new ArrayList<>(merged.values());
        return out;
    }

    static CustomRoleConfig mergeRoles(Path datapacksRoot, Set<String> enabledPackNames, CustomRoleConfig worldCfg) {
        Map<String, CustomRoleData> merged = new LinkedHashMap<>();
        for (ScannedJson scanned : scanDatapackJsonFiles(datapacksRoot, enabledPackNames, "sre_roles")) {
            List<CustomRoleData> entries = parseRoles(scanned);
            for (CustomRoleData r : entries) {
                r.sourcePack = scanned.sourceTag();
                r.sanitize();
                if (!r.englishId.isBlank()) {
                    merged.put(r.englishId, r);
                }
            }
        }
        if (worldCfg != null && worldCfg.roles != null) {
            for (CustomRoleData raw : worldCfg.roles) {
                if (raw == null) continue;
                CustomRoleData r = raw.copy();
                if (r.sourcePack == null || r.sourcePack.isBlank()) {
                    r.sourcePack = "world";
                }
                r.sanitize();
                if (!r.englishId.isBlank()) {
                    merged.put(r.englishId, r);
                }
            }
        }
        CustomRoleConfig out = new CustomRoleConfig();
        out.roles = new ArrayList<>(merged.values());
        return out;
    }

    private static Set<String> resolveEnabledPackNames(MinecraftServer server) {
        try {
            PackRepository repo = server.getPackRepository();
            if (repo == null) {
                return null;
            }
            Collection<String> available = repo.getAvailableIds();
            Collection<String> selected = repo.getSelectedIds();
            if (available.stream().noneMatch(id -> id.startsWith("file/"))) {
                return null;
            }
            Set<String> enabled = new HashSet<>();
            for (String id : selected) {
                if (id.startsWith("file/")) {
                    enabled.add(id.substring("file/".length()));
                }
            }
            return enabled;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private record ScannedJson(String packName, String namespace, String fileStem, String relPath, JsonElement element) {
        String sourceTag() {
            return "datapack:" + packName + "/" + relPath;
        }
    }

    private static List<ScannedJson> scanDatapackJsonFiles(Path datapacksRoot, Set<String> enabledPackNames, String subFolder) {
        List<ScannedJson> results = new ArrayList<>();
        if (datapacksRoot == null || !Files.isDirectory(datapacksRoot)) {
            return results;
        }
        List<Path> packs;
        try (Stream<Path> s = Files.list(datapacksRoot)) {
            packs = s.sorted(Comparator.comparing(p -> p.getFileName().toString())).toList();
        } catch (Exception e) {
            return results;
        }

        for (Path pack : packs) {
            String packName = pack.getFileName().toString();
            if (enabledPackNames != null && !enabledPackNames.contains(packName)) {
                continue;
            }
            if (Files.isDirectory(pack)) {
                scanDirectoryPack(pack, packName, subFolder, results);
            } else if (Files.isRegularFile(pack) && packName.toLowerCase(Locale.ROOT).endsWith(".zip")) {
                scanZipPack(pack, packName, subFolder, results);
            }
        }
        return results;
    }

    private static void scanDirectoryPack(Path packDir, String packName, String subFolder, List<ScannedJson> out) {
        Path dataDir = packDir.resolve("data");
        if (!Files.isDirectory(dataDir)) {
            return;
        }
        try (Stream<Path> nsStream = Files.list(dataDir)) {
            for (Path nsDir : nsStream.filter(Files::isDirectory)
                    .sorted(Comparator.comparing(p -> p.getFileName().toString())).toList()) {
                String ns = nsDir.getFileName().toString();
                Path targetDir = nsDir.resolve(subFolder);
                if (!Files.isDirectory(targetDir)) {
                    continue;
                }
                try (Stream<Path> walk = Files.walk(targetDir)) {
                    List<Path> jsonFiles = walk.filter(p -> Files.isRegularFile(p)
                                    && p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".json"))
                            .sorted(Comparator.comparing(Path::toString))
                            .toList();
                    for (Path file : jsonFiles) {
                        String rel = packDir.relativize(file).toString().replace('\\', '/');
                        String stem = stripExtension(file.getFileName().toString());
                        try (var reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                            JsonElement el = JsonParser.parseReader(reader);
                            out.add(new ScannedJson(packName, ns, stem, rel, el));
                        } catch (Exception e) {
                            LOGGER.warn("[DatapackContent] Failed to parse {}/{}: {}", packName, rel, e.getMessage());
                        }
                    }
                }
            }
        } catch (Exception e) {
            LOGGER.warn("[DatapackContent] Failed to scan directory pack {}: {}", packName, e.getMessage());
        }
    }

    private static void scanZipPack(Path zipPath, String packName, String subFolder, List<ScannedJson> out) {
        String marker = "/" + subFolder + "/";
        try (ZipFile zip = new ZipFile(zipPath.toFile(), StandardCharsets.UTF_8)) {
            List<? extends ZipEntry> entries = zip.stream()
                    .filter(e -> !e.isDirectory())
                    .filter(e -> {
                        String name = e.getName().replace('\\', '/');
                        return name.startsWith("data/") && name.contains(marker)
                                && name.toLowerCase(Locale.ROOT).endsWith(".json");
                    })
                    .sorted(Comparator.comparing(ZipEntry::getName))
                    .toList();
            for (ZipEntry entry : entries) {
                String rel = entry.getName().replace('\\', '/');
                String afterData = rel.substring("data/".length());
                int nsSlash = afterData.indexOf('/');
                if (nsSlash <= 0) continue;
                String ns = afterData.substring(0, nsSlash);
                String afterNs = afterData.substring(nsSlash + 1);
                if (!afterNs.startsWith(subFolder + "/")) continue;
                String fileName = rel.substring(rel.lastIndexOf('/') + 1);
                String stem = stripExtension(fileName);
                try (InputStream in = zip.getInputStream(entry);
                     var reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                    JsonElement el = JsonParser.parseReader(reader);
                    out.add(new ScannedJson(packName, ns, stem, rel, el));
                } catch (Exception e) {
                    LOGGER.warn("[DatapackContent] Failed to parse {}/{}: {}", packName, rel, e.getMessage());
                }
            }
        } catch (Exception e) {
            LOGGER.warn("[DatapackContent] Failed to scan zip pack {}: {}", packName, e.getMessage());
        }
    }

    private static List<CustomRoleData> parseRoles(ScannedJson scanned) {
        List<CustomRoleData> out = new ArrayList<>();
        if (scanned.element == null || !scanned.element.isJsonObject()) {
            return out;
        }
        JsonObject obj = scanned.element.getAsJsonObject();
        if (obj.has("roles") && obj.get("roles").isJsonArray()) {
            for (JsonElement el : obj.getAsJsonArray("roles")) {
                if (el.isJsonObject()) {
                    CustomRoleData r = GSON.fromJson(el, CustomRoleData.class);
                    if (r != null) {
                        if (r.englishId == null || r.englishId.isBlank()) {
                            r.englishId = scanned.fileStem;
                        }
                        out.add(r);
                    }
                }
            }
        } else {
            CustomRoleData r = GSON.fromJson(obj, CustomRoleData.class);
            if (r != null) {
                if (r.englishId == null || r.englishId.isBlank()) {
                    r.englishId = scanned.fileStem;
                }
                out.add(r);
            }
        }
        return out;
    }

    private static List<CustomItemData> parseItems(ScannedJson scanned) {
        List<CustomItemData> out = new ArrayList<>();
        if (scanned.element == null || !scanned.element.isJsonObject()) {
            return out;
        }
        JsonObject obj = scanned.element.getAsJsonObject();
        if (obj.has("items") && obj.get("items").isJsonArray()) {
            for (JsonElement el : obj.getAsJsonArray("items")) {
                if (el.isJsonObject()) {
                    CustomItemData item = GSON.fromJson(el, CustomItemData.class);
                    if (item != null) {
                        if (item.id == null || item.id.isBlank()) {
                            item.id = scanned.fileStem;
                        }
                        out.add(item);
                    }
                }
            }
        } else {
            CustomItemData item = GSON.fromJson(obj, CustomItemData.class);
            if (item != null) {
                if (item.id == null || item.id.isBlank()) {
                    item.id = scanned.fileStem;
                }
                out.add(item);
            }
        }
        return out;
    }

    private static String stripExtension(String name) {
        int dot = name.lastIndexOf('.');
        String stem = dot > 0 ? name.substring(0, dot) : name;
        return stem.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]+", "_");
    }
}
