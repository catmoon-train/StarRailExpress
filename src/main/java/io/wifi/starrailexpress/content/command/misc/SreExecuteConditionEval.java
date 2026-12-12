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

package io.wifi.starrailexpress.content.command.misc;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * 纯 Java 的 SRE execute 条件辅助判定工具（与 MC/Fabric 启动隔离，便于单元测试）。
 */
public final class SreExecuteConditionEval {

    private SreExecuteConditionEval() {
    }

    public enum TeamFilter {
        INNOCENT("innocent"),
        VIGILANTE("vigilante"),
        GOOD("good"),
        KILLER("killer"),
        KILLER_PURE("killer_pure"),
        NEUTRAL("neutral"),
        NEUTRAL_SOLO("neutral_solo"),
        NEUTRAL_KILLER("neutral_killer"),
        CAN_USE_KILLER("can_use_killer");

        private static final List<String> ALL_NAMES = java.util.Arrays.stream(values())
                .map(TeamFilter::id)
                .toList();

        private final String id;

        TeamFilter(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }

        public static TeamFilter fromName(String raw) {
            if (raw == null || raw.isBlank()) {
                return null;
            }
            String normalized = raw.trim().toLowerCase(Locale.ROOT);
            for (TeamFilter value : values()) {
                if (value.id.equals(normalized)) {
                    return value;
                }
            }
            return null;
        }

        public static List<String> allNames() {
            return ALL_NAMES;
        }
    }

    public record RoleFlags(
            boolean innocent,
            boolean vigilante,
            boolean neutral,
            boolean neutralForKiller,
            boolean canUseKiller,
            boolean killerTeam) {
    }

    public static boolean matchesTeam(RoleFlags flags, TeamFilter filter) {
        if (flags == null || filter == null) {
            return false;
        }
        return switch (filter) {
            case INNOCENT -> flags.innocent() && !flags.neutral() && !flags.vigilante();
            case VIGILANTE -> flags.vigilante();
            case GOOD -> flags.vigilante() || (flags.innocent() && !flags.neutral());
            case KILLER -> flags.killerTeam();
            case KILLER_PURE -> !flags.innocent() && !flags.neutral() && !flags.vigilante();
            case NEUTRAL -> flags.neutral();
            case NEUTRAL_SOLO -> flags.neutral() && !flags.neutralForKiller();
            case NEUTRAL_KILLER -> flags.neutral() && flags.neutralForKiller();
            case CAN_USE_KILLER -> flags.canUseKiller();
        };
    }

    public static double aliveRatio(int alive, int total) {
        if (total <= 0) {
            return 0.0D;
        }
        return ((double) Math.max(0, alive)) / total;
    }

    public static int deadCount(int alive, int total) {
        return Math.max(0, total - Math.max(0, alive));
    }

    public static int ticksToSeconds(int ticks) {
        return Math.max(0, ticks) / 20;
    }

    public static int elapsedSeconds(int resetTimeTicks, int remainingTimeTicks) {
        return Math.max(0, resetTimeTicks - remainingTimeTicks) / 20;
    }

    public static boolean hasTagIgnoreCase(Collection<String> tags, String query) {
        if (tags == null || tags.isEmpty() || query == null) {
            return false;
        }
        String trimmed = query.trim();
        if (trimmed.isEmpty()) {
            return false;
        }
        for (String tag : tags) {
            if (tag != null && tag.trim().equalsIgnoreCase(trimmed)) {
                return true;
            }
        }
        return false;
    }
}
