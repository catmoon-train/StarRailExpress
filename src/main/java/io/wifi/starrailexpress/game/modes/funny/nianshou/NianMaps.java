package io.wifi.starrailexpress.game.modes.funny.nianshou;

import io.wifi.starrailexpress.api.GameModeIds;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.game.MapManager;
import io.wifi.starrailexpress.game.data.MapConfig.MapEntry;
import io.wifi.starrailexpress.game.data.ServerMapConfig;
import io.wifi.starrailexpress.network.MapIntroData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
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

    public static boolean canVote(MinecraftServer server, String id) {
        var entry = ServerMapConfig.getInstance(server).getMapById(id);
        var declared = MapIntroData.mapModes(server).get(id);
        return entry != null && declared != null && entry.isSelectable(server.getPlayerCount()) && allows(entry, declared);
    }

    public static boolean allowsCurrent(ServerLevel level) {
        var areas = AreasWorldComponent.KEY.get(level);
        if (areas.mapName == null) return false;
        var entry = ServerMapConfig.getInstance(level).getMapById(areas.mapName);
        // 管理员直接启动未登记的地图仍按原地图声明判断；自动选择只认登记候选。
        return entry == null ? GameModeIds.matchesAny(areas.gameModes, MODE)
                : entry.isSelectable(level.getServer().getPlayerCount()) && allows(entry, areas.gameModes);
    }

    public static boolean loadRandom(ServerLevel level) {
        var pool = ServerMapConfig.getInstance(level).getSelectableMaps(MODE);
        if (pool.isEmpty()) return false;
        String id = pool.get(level.random.nextInt(pool.size())).id;
        return MapManager.loadMap(level, id) && allowsCurrent(level);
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
