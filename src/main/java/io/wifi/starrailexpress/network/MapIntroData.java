package io.wifi.starrailexpress.network;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.AreasSettingUtils.MapSpecialFeatures;
import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.cca.MapVotingComponent;
import io.wifi.starrailexpress.game.MapManager;
import io.wifi.starrailexpress.game.data.MapConfig;
import io.wifi.starrailexpress.game.data.ServerMapConfig;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianMaps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.LevelResource;
import org.agmas.noellesroles.config.NoellesRolesConfig;

/**
 * 地图介绍 / 轮抽 / 投票界面用的展示数据（{@link MapDisplayInfo}）的服务端来源。
 *
 * <p>
 * 两点约定：
 * <ul>
 * <li><b>只收集投票配置（{@code <world>/train_vote_maps.json}）里登记过的地图</b>；
 * 管理员请求 {@code includeAll} 时才临时收集磁盘上的全部地图（临时构建、不写缓存）。</li>
 * <li><b>缓存在每次 {@link MapManager#loadMap} 时重建</b>（每局一次），
 * 平时请求直接读缓存，不再每次请求都重新读盘/解析。</li>
 * </ul>
 *
 * <p>
 * 地图特性 = 地图自身 {@code AreasSettings.customMapFeatures} ∪ 旧的 NoellesRolesConfig 地图列表
 * ——旧配置在这里被兼容成「地图特性」，因此不再单独把 config 同步给客户端。
 */
public final class MapIntroData {

    // 展示数据与地图自身的模式名单取自同一次读盘；后者只在服务端使用，不改变原展示包格式。
    private record Snapshot(List<MapDisplayInfo> maps, Map<String, List<String>> modes) {}
    private static volatile Snapshot cache;

    private MapIntroData() {
    }

    /** 每次 loadMap 时调用（本局唯一权威刷新点）；任何异常都不允许影响地图加载。 */
    public static void rebuild(MinecraftServer server, String loadedMapId) {
        if (server == null) {
            return;
        }
        try {
            Snapshot collected = collect(server, false);
            cache = collected;
            SRE.LOGGER.info("[MapIntro] display cache rebuilt: {} maps (current map: {})", collected.maps.size(),
                    loadedMapId == null ? "-" : loadedMapId);
        } catch (Exception e) {
            SRE.LOGGER.warn("[MapIntro] failed to rebuild display cache", e);
        }
    }

    /** 异步重建展示缓存（不阻塞服务端主线程）。 */
    public static void rebuildAsync(MinecraftServer server, String loadedMapId) {
        if (server == null) {
            return;
        }
        io.wifi.starrailexpress.mapsystem.MapAsyncExecutor.runAsync(() -> rebuild(server, loadedMapId));
    }

    /**
     * 取展示数据。
     *
     * @param includeAll 管理员视图：临时收集磁盘上全部地图（不写缓存）
     */
    public static List<MapDisplayInfo> get(MinecraftServer server, boolean includeAll) {
        if (server == null) {
            return List.of();
        }
        if (includeAll) return collect(server, true).maps;
        if (NianMaps.legacyRandom(server)) {
            var vote = MapVotingComponent.KEY.get(server.overworld());
            if (vote.isVotingActive() && NianMaps.isMode(vote.getPresetGameMode())) {
                return List.of(randomOption(ServerMapConfig.getInstance(server).getMaps().getFirst()));
            }
        }
        return snapshot(server).maps;
    }

    /** 随机票没有对应的地图文件。只供投票列表展示，不作为实体地图出现在轮换设置里。 */
    public static MapDisplayInfo randomOption(MapConfig.MapEntry entry) {
        return new MapDisplayInfo("random",
                entry.displayName == null || entry.displayName.isBlank() ? "gui.sre.map_selector.random" : entry.displayName,
                entry.description == null || entry.description.isBlank() ? "gui.sre.map_selector.random.desc" : entry.description,
                entry.getColor(), List.of(), false, entry.minCount, entry.maxCount, entry.canSelect, List.of(),
                0, List.of(), List.of(), List.of(), false, false, false, false, "NONE",
                false, false, false, false, false, false, false, false, false, false, 0, "clear",
                0, 18000L, false, false, List.of(), List.of());
    }

    /** 仅包含已成功读取的登记地图。缺失和空名单（不限模式）不能混淆。 */
    public static Map<String, List<String>> mapModes(MinecraftServer server) {
        return snapshot(server).modes;
    }

    private static Snapshot snapshot(MinecraftServer server) {
        Snapshot local = cache;
        if (local == null) {
            rebuild(server, null);
            local = cache;
        }
        return local == null ? new Snapshot(List.of(), Map.of()) : local;
    }

    /** 轮抽开关：就地更新缓存里这一张图的 canSelect，避免同一局内显示过期。 */
    public static void updateCanSelect(String mapId, boolean canSelect) {
        Snapshot local = cache;
        if (local == null || mapId == null) {
            return;
        }
        List<MapDisplayInfo> updated = new ArrayList<>(local.maps.size());
        for (MapDisplayInfo info : local.maps) {
            updated.add(info.id().equals(mapId) ? info.withCanSelect(canSelect) : info);
        }
        cache = new Snapshot(List.copyOf(updated), local.modes);
    }

    /** 强制失效（例如投票配置重载后想立刻刷新）。 */
    public static void invalidate() {
        cache = null;
    }

    // ==================== 收集 ====================

    private static Snapshot collect(MinecraftServer server, boolean includeAll) {
        ServerLevel overworld = server.overworld();
        Map<String, List<String>> modes = new LinkedHashMap<>();
        Map<String, MapConfig.MapEntry> voteEntries = new LinkedHashMap<>();
        for (MapConfig.MapEntry entry : ServerMapConfig.getInstance(server).getMaps()) {
            if (entry != null && entry.id != null) {
                voteEntries.put(entry.id, entry);
            }
        }

        List<String> ids = new ArrayList<>();
        if (includeAll) {
            ids.addAll(MapManager.getAvailableMaps(overworld, true));
        } else {
            ids.addAll(voteEntries.keySet());
        }

        Path mapsDir = server.getWorldPath(LevelResource.ROOT).resolve("train_maps");
        NoellesRolesConfig config = NoellesRolesConfig.HANDLER.instance();
        List<MapDisplayInfo> result = new ArrayList<>(ids.size());
        for (String id : ids) {
            // 优先极速窥探 .sremap 的 Manifest 帧（跳过方块数据，耗时 <1ms）
            var peekOpt = io.wifi.starrailexpress.mapsystem.MapPackageRepository.peekManifestSync(server, id);
            if (peekOpt.isPresent()) {
                var manifest = peekOpt.get().manifest();
                MapConfig.MapEntry entry = voteEntries.get(id);
                if (entry == null) {
                    entry = manifest.toVoteEntry();
                }
                result.add(buildFromManifest(id, manifest, entry, config));
                modes.put(id, manifest.gameModes == null ? List.of()
                        : manifest.gameModes.stream().filter(java.util.Objects::nonNull).toList());
                continue;
            }
            Path path = mapsDir.resolve(id + ".json").normalize();
            if (!Files.isRegularFile(path)) {
                SRE.LOGGER.warn("[MapIntro] map config not found, skipped: {}", id);
                continue;
            }
            JsonObject root;
            try {
                root = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonObject();
            } catch (Exception e) {
                SRE.LOGGER.warn("[MapIntro] failed to read map config: {}", id, e);
                continue;
            }
            result.add(build(id, root, voteEntries.get(id), config));
            modes.put(id, stringArray(root, "gameModes"));
        }
        return new Snapshot(List.copyOf(result), Map.copyOf(modes));
    }

    private static MapDisplayInfo buildFromManifest(String id,
            io.wifi.starrailexpress.mapsystem.MapPackageManifest manifest,
            MapConfig.MapEntry voteEntry,
            NoellesRolesConfig config) {
        AreasSettings settings = manifest.settings != null ? manifest.settings : new AreasSettings();
        boolean hasVoteConfig = voteEntry != null;
        return new MapDisplayInfo(
                id,
                hasVoteConfig && voteEntry.displayName != null ? voteEntry.displayName : "",
                hasVoteConfig && voteEntry.description != null ? voteEntry.description : "",
                hasVoteConfig ? voteEntry.getColor() : 0,
                featureNames(settings, id, config),
                hasVoteConfig,
                hasVoteConfig ? voteEntry.minCount : -1,
                hasVoteConfig ? voteEntry.maxCount : -1,
                hasVoteConfig && voteEntry.canSelect,
                hasVoteConfig && voteEntry.gameModes != null ? List.copyOf(voteEntry.gameModes) : List.of(),
                Math.max(1, manifest.roomCount),
                safeList(settings.disabledTasks),
                safeList(settings.disabledRoles),
                safeList(settings.enableSceneTask),
                settings.minigameQuestEnabled,
                settings.meetingEnabled,
                settings.meetingVoteEnabled,
                settings.bellMeetingEnabled,
                settings.mapStatusBar == null ? "NONE" : settings.mapStatusBar.name(),
                settings.canJump,
                settings.canSimpleSwim,
                settings.canUnderWater,
                settings.allowInDeepWater,
                settings.canSwim,
                settings.enableOxygenDrowning,
                settings.snowEnabled,
                settings.sandEnabled,
                settings.planeCrashEventEnabled,
                settings.fogEnabled,
                settings.fogEnd,
                settings.weather == null ? "clear" : settings.weather.name(),
                settings.gravityModifier,
                settings.time,
                settings.daylightCycle,
                settings.weatherCycle,
                settings.mobEffects == null ? List.of() : List.copyOf(settings.mobEffects),
                settings.initialItems == null ? List.of() : List.copyOf(settings.initialItems));
    }

    private static MapDisplayInfo build(String id, JsonObject root, MapConfig.MapEntry voteEntry,
            NoellesRolesConfig config) {
        AreasSettings settings = MapManager.parseAreasSettings(root);
        boolean hasVoteConfig = voteEntry != null;
        return new MapDisplayInfo(
                id,
                hasVoteConfig && voteEntry.displayName != null ? voteEntry.displayName : "",
                hasVoteConfig && voteEntry.description != null ? voteEntry.description : "",
                hasVoteConfig ? voteEntry.getColor() : 0,
                featureNames(settings, id, config),
                hasVoteConfig,
                hasVoteConfig ? voteEntry.minCount : -1,
                hasVoteConfig ? voteEntry.maxCount : -1,
                hasVoteConfig && voteEntry.canSelect,
                hasVoteConfig && voteEntry.gameModes != null ? List.copyOf(voteEntry.gameModes) : List.of(),
                intValue(root, "roomCount", 1),
                safeList(settings.disabledTasks),
                safeList(settings.disabledRoles),
                stringArray(root, "enableSceneTask"),
                settings.minigameQuestEnabled,
                settings.meetingEnabled,
                settings.meetingVoteEnabled,
                settings.bellMeetingEnabled,
                settings.mapStatusBar == null ? "NONE" : settings.mapStatusBar.name(),
                settings.canJump,
                settings.canSimpleSwim,
                settings.canUnderWater,
                settings.allowInDeepWater,
                settings.canSwim,
                settings.enableOxygenDrowning,
                settings.snowEnabled,
                settings.sandEnabled,
                settings.planeCrashEventEnabled,
                settings.fogEnabled,
                settings.fogEnd,
                settings.weather == null ? "clear" : settings.weather.name(),
                settings.gravityModifier,
                settings.time,
                settings.daylightCycle,
                settings.weatherCycle,
                settings.mobEffects == null ? List.of() : List.copyOf(settings.mobEffects),
                settings.initialItems == null ? List.of() : List.copyOf(settings.initialItems));
    }

    /**
     * 地图特性（枚举名列表）：地图自己声明的 {@code customMapFeatures} 为主，
     * 旧的 NoellesRolesConfig 列表（奇遇村/大图/水下/天空/机关/骑马/实验室）作为兼容来源一并并入。
     */
    private static List<String> featureNames(AreasSettings settings, String mapId, NoellesRolesConfig config) {
        LinkedHashSet<String> names = new LinkedHashSet<>();
        if (settings.customMapFeatures != null) {
            for (MapSpecialFeatures feature : settings.customMapFeatures) {
                if (feature != null) {
                    names.add(feature.name());
                }
            }
        }
        if (config != null) {
            addFeature(names, MapSpecialFeatures.QIYUCUN, config.maChenXuMaps, mapId);
            addFeature(names, MapSpecialFeatures.SWAST, config.swastMaps, mapId);
            addFeature(names, MapSpecialFeatures.UNDERWATER, config.underwaterRolesMaps, mapId);
            addFeature(names, MapSpecialFeatures.FLY, config.airRolesMaps, mapId);
            addFeature(names, MapSpecialFeatures.TRAP, config.trapRolesMaps, mapId);
            addFeature(names, MapSpecialFeatures.HORSE, config.horseRolesMaps, mapId);
            addFeature(names, MapSpecialFeatures.LAB, config.labRolesMaps, mapId);
        }
        return List.copyOf(names);
    }

    private static void addFeature(LinkedHashSet<String> names, MapSpecialFeatures feature, List<String> maps,
            String mapId) {
        if (contains(maps, mapId)) {
            names.add(feature.name());
        }
    }

    private static boolean contains(List<String> list, String mapId) {
        return list != null && mapId != null && list.contains(mapId);
    }

    private static int intValue(JsonObject root, String key, int fallback) {
        if (root == null || !root.has(key)) {
            return fallback;
        }
        try {
            return root.get(key).getAsInt();
        } catch (Exception e) {
            return fallback;
        }
    }

    private static List<String> stringArray(JsonObject root, String key) {
        if (root == null || !root.has(key)) {
            return List.of();
        }
        JsonElement element = root.get(key);
        if (element == null || !element.isJsonArray()) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (JsonElement child : element.getAsJsonArray()) {
            if (child != null && child.isJsonPrimitive()) {
                out.add(child.getAsString());
            }
        }
        return List.copyOf(out);
    }

    /** settings 里的集合可能为 null（Gson 缺字段），统一兜底为空列表。 */
    private static List<String> safeList(Collection<String> values) {
        return values == null ? List.of() : List.copyOf(values);
    }
}
