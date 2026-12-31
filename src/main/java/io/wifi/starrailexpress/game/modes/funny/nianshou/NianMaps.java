package io.wifi.starrailexpress.game.modes.funny.nianshou;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.GameModeIds;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.game.MapManager;
import io.wifi.starrailexpress.game.data.MapConfig;
import io.wifi.starrailexpress.game.data.MapConfig.MapEntry;
import io.wifi.starrailexpress.game.data.ServerMapConfig;
import io.wifi.starrailexpress.game.modes.doors.map.DoorMapConfig;
import io.wifi.starrailexpress.mapsystem.MapPackageManifest;
import io.wifi.starrailexpress.mapsystem.MapPackageRepository;
import io.wifi.starrailexpress.network.MapIntroData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.random.RandomGenerator;

/** 围猎独立轮换。管理员只覆盖本模式的名单，不能绕过全局停用、人数和地图加载检查。 */
public final class NianMaps {
    public static final String MODE = "starrailexpress:nianshou";

    private NianMaps() {}

    public static boolean isMode(String mode) {
        return GameModeIds.matches(mode, MODE);
    }

    static boolean allows(MapEntry entry, List<String> mapModes) {
        if (entry.nianSelectable != null) return entry.nianSelectable;
        return entry.isSupportedGameMode(MODE) && GameModeIds.matchesAny(mapModes, MODE);
    }

    /** 只表示围猎开关，不能把暂时人数不符、全局关闭误存为围猎禁用。 */
    public static Set<String> rotation(MinecraftServer server) {
        return rotation(ServerMapConfig.getInstance(server).getMaps(), MapIntroData.mapModes(server));
    }

    static Set<String> rotation(List<MapEntry> entries, Map<String, List<String>> modes) {
        Set<String> enabled = new HashSet<>();
        for (MapEntry entry : entries) {
            if (entry == null || !MapManager.isValidMapName(entry.id) || "random".equals(entry.id)) continue;
            List<String> declared = modes.get(entry.id);
            if (declared != null && allows(entry, declared)) enabled.add(entry.id);
        }
        return enabled;
    }

    /** 只能根据未过滤的完整配置判断。已登记的图全被禁用时，不能借随机票绕过管理员。 */
    public static boolean legacyRandom(MinecraftServer server) {
        return legacyRandom(ServerMapConfig.getInstance(server).getMaps(),
                SREConfig.instance().allowRandomChooseMapNotInMapConfig, server.getPlayerCount());
    }

    static boolean legacyRandom(List<MapEntry> configured, boolean allowUnlisted, int players) {
        if (!allowUnlisted || configured.size() != 1) return false;
        var entry = configured.getFirst();
        return entry != null && "random".equals(entry.id) && entry.isSelectable(players) && entry.isSupportedGameMode(MODE);
    }

    /** 不把磁盘上的未登记地图下发给玩家。先打乱再找第一张符合条件的图，避免逐张加载世界。 */
    public static String pickLegacyMap(MinecraftServer server) {
        if (!legacyRandom(server)) return null;
        var ids = MapPackageRepository.listAllMapIds(server, true);
        Collections.shuffle(ids);
        for (String id : ids) if (eligibleFile(server, id)) return id;
        return null;
    }

    private static boolean eligibleFile(MinecraftServer server, String id) {
        if (!validRandomTarget(id)) return false;
        try {
            var peek = MapPackageRepository.peekManifestSync(server, id);
            return eligibleSource(id, peek.isPresent() ? peek.get().manifest() : null,
                    MapPackageRepository.resolveLegacyJsonPath(server, id), server.getPlayerCount());
        } catch (IOException | RuntimeException invalid) {
            SRE.LOGGER.warn("围猎年兽：跳过无法读取的随机地图 {}", id, invalid);
            return false;
        }
    }

    /** 与 MapManager.loadMap 保持相同优先级，不能用同名旧 JSON 绕过地图包的限制。 */
    static boolean eligibleSource(String id, MapPackageManifest manifest, Path legacyFile, int players) throws IOException {
        if (manifest != null) return id.equals(manifest.id) && eligibleMetadata(manifest.toVoteEntry(), players);
        if (!Files.isRegularFile(legacyFile)) return false;
        try (var reader = Files.newBufferedReader(legacyFile)) {
            return eligibleMetadata(MapConfig.gson.fromJson(reader, MapEntry.class), players);
        }
    }

    static boolean validRandomTarget(String id) {
        return MapManager.isValidMapName(id) && !"random".equalsIgnoreCase(id) && !DoorMapConfig.isBuiltInId(id);
    }

    static boolean eligibleMetadata(MapEntry map, int players) {
        return map != null && map.isSelectable(players) && !Boolean.FALSE.equals(map.nianSelectable)
                && GameModeIds.matchesAny(map.gameModes, MODE);
    }

    public static boolean canDepart(MinecraftServer server, String id, Set<String> candidates) {
        if (candidates.size() == 1 && candidates.contains("random")) {
            return legacyRandom(server) && eligibleFile(server, id);
        }
        return candidates.contains(id) && canVote(server, id);
    }

    public static boolean canVote(MinecraftServer server, String id) {
        if ("random".equals(id)) return legacyRandom(server);
        var entry = ServerMapConfig.getInstance(server).getMapById(id);
        var declared = MapIntroData.mapModes(server).get(id);
        return entry != null && declared != null && entry.isSelectable(server.getPlayerCount()) && allows(entry, declared);
    }

    public static boolean allowsCurrent(ServerLevel level) {
        var areas = AreasWorldComponent.KEY.get(level);
        if (areas.mapName == null) return false;
        var entry = ServerMapConfig.getInstance(level).getMapById(areas.mapName);
        // 未登记图仍按实际加载后的模式声明复核；仅旧随机图池可自动选中它们。
        return entry == null ? GameModeIds.matchesAny(areas.gameModes, MODE)
                : entry.isSelectable(level.getServer().getPlayerCount()) && allows(entry, areas.gameModes);
    }

    public static boolean loadRandom(ServerLevel level) {
        var pool = ServerMapConfig.getInstance(level).getSelectableMaps(MODE);
        if (pool.isEmpty()) return false;
        String id = pool.get(level.random.nextInt(pool.size())).id;
        if ("random".equals(id)) id = pickLegacyMap(level.getServer());
        return id != null && MapManager.loadMap(level, id) && allowsCurrent(level);
    }

    /** 结算只在本轮展示过、且当前仍有效的候选中进行；零票也不扩大到整个图池。 */
    public static String winner(Set<String> candidates, List<MapEntry> eligible, Map<String, Integer> votes,
                                RandomGenerator random) {
        int best = 0;
        var tied = new ArrayList<String>();
        for (MapEntry entry : eligible) {
            if (!candidates.contains(entry.id)) continue;
            int score = votes.getOrDefault(entry.id, 0);
            if (score > best) {
                tied.clear();
                best = score;
            }
            if (score == best) tied.add(entry.id);
        }
        return tied.isEmpty() ? null : tied.get(random.nextInt(tied.size()));
    }
}
