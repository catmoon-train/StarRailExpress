package io.wifi.starrailexpress.game.modes.funny.wheelchair_war.client;

import java.util.Map;
import java.util.UUID;

/**
 * 客户端缓存轮椅大战组队信息，供描边高亮与 HUD 读取。
 */
public final class WheelchairWarClientState {
    private static boolean active = false;
    private static Map<UUID, Integer> teams = Map.of();

    private WheelchairWarClientState() {
    }

    public static void update(boolean isActive, Map<UUID, Integer> nextTeams) {
        active = isActive;
        teams = nextTeams == null ? Map.of() : Map.copyOf(nextTeams);
    }

    public static boolean isActive() {
        return active;
    }

    public static boolean isTeammate(UUID self, UUID target) {
        if (!active || self == null || target == null) return false;
        Integer selfTeam = teams.get(self);
        Integer targetTeam = teams.get(target);
        return selfTeam != null && selfTeam.equals(targetTeam);
    }
}
