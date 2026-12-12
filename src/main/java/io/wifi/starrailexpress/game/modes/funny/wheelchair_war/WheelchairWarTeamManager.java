package io.wifi.starrailexpress.game.modes.funny.wheelchair_war;

import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.*;

/**
 * 轮椅大战组队管理器：
 * <= 8 人单人赛；9~16 人双人赛；17+ 人三人赛；人数不足时不补齐。
 */
public final class WheelchairWarTeamManager {
    private static final Map<UUID, Integer> playerTeams = new HashMap<>();
    private static final Map<Integer, Set<UUID>> teamMembers = new LinkedHashMap<>();
    private static boolean active = false;

    private WheelchairWarTeamManager() {
    }

    public static int teamSizeForPlayerCount(int count) {
        if (count <= 8) return 1;
        if (count <= 16) return 2;
        return 3;
    }

    /**
     * 根据玩家人数执行随机分组，最后一组不足 teamSize 时直接成队不补齐。
     */
    public static List<List<UUID>> assignTeams(List<UUID> players, Random random) {
        if (players == null || players.isEmpty()) {
            return List.of();
        }
        List<UUID> shuffled = new ArrayList<>(players);
        Collections.shuffle(shuffled, random);
        int teamSize = teamSizeForPlayerCount(shuffled.size());
        List<List<UUID>> teams = new ArrayList<>();
        for (int i = 0; i < shuffled.size(); i += teamSize) {
            int end = Math.min(shuffled.size(), i + teamSize);
            teams.add(List.copyOf(shuffled.subList(i, end)));
        }
        return teams;
    }

    public static void setupRound(ServerLevel level, List<ServerPlayer> players) {
        clear();
        active = true;
        List<UUID> uuids = players.stream().map(ServerPlayer::getUUID).toList();
        List<List<UUID>> teams = assignTeams(uuids, new Random(level.random.nextLong()));
        for (int teamId = 0; teamId < teams.size(); teamId++) {
            Set<UUID> members = new LinkedHashSet<>(teams.get(teamId));
            teamMembers.put(teamId, members);
            for (UUID member : members) {
                playerTeams.put(member, teamId);
            }
        }
        syncAll(level);
    }

    public static void clear() {
        active = false;
        playerTeams.clear();
        teamMembers.clear();
    }

    public static boolean isActive() {
        return active;
    }

    public static int getTeamId(UUID playerUuid) {
        return playerTeams.getOrDefault(playerUuid, -1);
    }

    public static boolean isSameTeam(UUID a, UUID b) {
        if (a == null || b == null) return false;
        if (a.equals(b)) return true;
        int ta = getTeamId(a);
        int tb = getTeamId(b);
        return ta >= 0 && ta == tb;
    }

    public static int getTeamCount() {
        return teamMembers.size();
    }

    public static Map<Integer, Set<UUID>> getAllTeams() {
        return Collections.unmodifiableMap(teamMembers);
    }

    public static Set<Integer> getAliveTeamIds(ServerLevel level) {
        Set<Integer> alive = new LinkedHashSet<>();
        for (ServerPlayer player : level.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(player)) continue;
            int teamId = getTeamId(player.getUUID());
            if (teamId >= 0) {
                alive.add(teamId);
            }
        }
        return alive;
    }

    public static void syncAll(ServerLevel level) {
        var payload = new WheelchairWarTeamSyncPayload(active, Map.copyOf(playerTeams));
        for (ServerPlayer player : level.players()) {
            ServerPlayNetworking.send(player, payload);
        }
    }

    public static void syncToPlayer(ServerPlayer player) {
        ServerPlayNetworking.send(player, new WheelchairWarTeamSyncPayload(active, Map.copyOf(playerTeams)));
    }
}
