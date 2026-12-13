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

package io.wifi.starrailexpress.progression;
import io.wifi.utils.SreI18n;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * 通行证可用操作（任务目标类型）。网站管理员只能从这份列表里编写任务。
 */
public final class ProgressionObjectives {
    private ProgressionObjectives() {
    }

    public static final String PLAY_MATCH = "PLAY_MATCH";
    public static final String WIN_MATCH = "WIN_MATCH";
    public static final String KILL_PLAYER = "KILL_PLAYER";
    public static final String KILL_PLAYER_DIFFERENT_TEAM = "KILL_PLAYER_DIFFERENT_TEAM";
    public static final String COMPLETE_ROUND_QUEST = "COMPLETE_ROUND_QUEST";
    public static final String COMPLETE_SPECIFIC_QUEST = "COMPLETE_SPECIFIC_QUEST";
    public static final String PLAY_AS_FACTION = "PLAY_AS_FACTION";
    public static final String BECOME_FACTION = "BECOME_FACTION";
    public static final String USE_ITEM = "USE_ITEM";
    public static final String WIN_AS_FACTION = "WIN_AS_FACTION";
    public static final String SURVIVE_MATCH = "SURVIVE_MATCH";
    public static final String PICKUP_ITEM = "PICKUP_ITEM";
    public static final String PLAY_AS_ROLE = "PLAY_AS_ROLE";
    public static final String WIN_AS_ROLE = "WIN_AS_ROLE";
    public static final String PLAY_GAME_MODE = "PLAY_GAME_MODE";
    public static final String WIN_GAME_MODE = "WIN_GAME_MODE";
    public static final String SURVIVE_AS_FACTION = "SURVIVE_AS_FACTION";
    public static final String KILL_AS_FACTION = "KILL_AS_FACTION";
    public static final String KILL_AS_ROLE = "KILL_AS_ROLE";
    public static final String LOVER_WIN = "LOVER_WIN";
    public static final String GOLD_SPENT = "GOLD_SPENT";
    public static final String GAME_TOKEN_SPENT = "GAME_TOKEN_SPENT";
    public static final String VENDING_PURCHASE = "VENDING_PURCHASE";
    public static final String LOTTERY_PURCHASE = "LOTTERY_PURCHASE";
    public static final String NEUTRAL_INDEPENDENT_WIN = "NEUTRAL_INDEPENDENT_WIN";
    public static final String REPORT_BODY = "REPORT_BODY";
    public static final String CALL_MEETING = "CALL_MEETING";
    public static final String CAST_VOTE = "CAST_VOTE";
    public static final String BUY_SHOP_ITEM = "BUY_SHOP_ITEM";
    public static final String USE_SKILL = "USE_SKILL";
    public static final String MINIGAME_TASK_COMPLETE = "MINIGAME_TASK_COMPLETE";
    public static final String SANITY_RESTORED = "SANITY_RESTORED";
    public static final String STAMINA_CONSUMED = "STAMINA_CONSUMED";
    public static final String STATUS_BAR_RESTORED = "STATUS_BAR_RESTORED";
    public static final String PLAYER_DEATH = "PLAYER_DEATH";
    public static final String ROLE_CHANGED = "ROLE_CHANGED";
    public static final String REVIVED = "REVIVED";
    public static final String VIRTUAL_DAMAGE_DEALT = "VIRTUAL_DAMAGE_DEALT";
    public static final String SHIELD_GAINED = "SHIELD_GAINED";
    public static final String MEETING_PARTICIPATED = "MEETING_PARTICIPATED";
    public static final String CHAT_MESSAGES = "CHAT_MESSAGES";
    public static final String ZIPLINE_USED = "ZIPLINE_USED";
    public static final String WATER_DISPENSER_USED = "WATER_DISPENSER_USED";
    public static final String REDEEM_CODE = "REDEEM_CODE";
    public static final String PLAY_SPECIFIC_MAP = "PLAY_SPECIFIC_MAP";

    public record Definition(
            String id,
            String label,
            String description,
            boolean usesKey,
            String keyHint) {
    }

    public static final List<Definition> ALL = List.of(
            def(PLAY_MATCH, SreI18n.tr("sre.auto.2194729116dd"), SreI18n.tr("sre.auto.21143d3432dd"), false, ""),
            def(WIN_MATCH, SreI18n.tr("sre.auto.4b0dd2148bb6"), SreI18n.tr("sre.auto.bf4a90f685a3"), false, ""),
            def(KILL_PLAYER, SreI18n.tr("sre.auto.255d5f21cd1b"), SreI18n.tr("sre.auto.2d09f8a6d6d0"), false, ""),
            def(KILL_PLAYER_DIFFERENT_TEAM, SreI18n.tr("sre.auto.2becca2b715a"), SreI18n.tr("sre.auto.063ad94f78f5"), false, ""),
            def(COMPLETE_ROUND_QUEST, SreI18n.tr("sre.auto.3b185d2d4f0a"), SreI18n.tr("sre.auto.5b8b9f29bd78"), false, ""),
            def(COMPLETE_SPECIFIC_QUEST, SreI18n.tr("sre.auto.9668b73769ba"), SreI18n.tr("sre.auto.2d4fb79d1fb9"), true, "signal_calibration"),
            def(PLAY_AS_FACTION, SreI18n.tr("sre.auto.3e96e6754a36"), "objectiveKey=killer/civilian/neutral", true, "killer"),
            def(BECOME_FACTION, SreI18n.tr("sre.auto.3926412805ad"), SreI18n.tr("sre.auto.b588f0b34cf2"), true, "civilian,neutral"),
            def(USE_ITEM, SreI18n.tr("sre.auto.646339d75512"), SreI18n.tr("sre.auto.dd56b7d824e0"), true, "minecraft:golden_apple"),
            def(WIN_AS_FACTION, SreI18n.tr("sre.auto.7489b5629831"), "objectiveKey=killer/civilian/neutral", true, "civilian"),
            def(SURVIVE_MATCH, SreI18n.tr("sre.auto.8be9e402b08d"), SreI18n.tr("sre.auto.323914855e9c"), false, ""),
            def(PICKUP_ITEM, SreI18n.tr("sre.auto.da3d117fef50"), SreI18n.tr("sre.auto.80ff4a31b158"), true, "starrailexpress:gun"),
            def(PLAY_AS_ROLE, SreI18n.tr("sre.auto.2c5250ab59fc"), SreI18n.tr("sre.auto.93c68707dedb"), true, "starrailexpress:civilian"),
            def(WIN_AS_ROLE, SreI18n.tr("sre.auto.67f74592885d"), SreI18n.tr("sre.auto.93c68707dedb"), true, "noellesroles:sheriff"),
            def(PLAY_GAME_MODE, SreI18n.tr("sre.auto.dc22d3a3d817"), SreI18n.tr("sre.auto.d12728c4565a"), true, "starrailexpress:murder"),
            def(WIN_GAME_MODE, SreI18n.tr("sre.auto.20b0931277c3"), SreI18n.tr("sre.auto.d12728c4565a"), true, "starrailexpress:murder"),
            def(SURVIVE_AS_FACTION, SreI18n.tr("sre.auto.cc6cb3e8c474"), "objectiveKey=killer/civilian/neutral", true, "civilian"),
            def(KILL_AS_FACTION, SreI18n.tr("sre.auto.34c449529fbb"), "objectiveKey=killer/civilian/neutral", true, "killer"),
            def(KILL_AS_ROLE, SreI18n.tr("sre.auto.8c3d02afad76"), SreI18n.tr("sre.auto.93c68707dedb"), true, "noellesroles:sheriff"),
            def(LOVER_WIN, SreI18n.tr("sre.auto.5845e923aa4b"), SreI18n.tr("sre.auto.80632252ff3a"), false, ""),
            def(GOLD_SPENT, SreI18n.tr("sre.auto.79c3f0aa4f10"), SreI18n.tr("sre.auto.38d2d782149c"), false, ""),
            def(GAME_TOKEN_SPENT, SreI18n.tr("sre.auto.30dcad0bfa5d"), SreI18n.tr("sre.auto.2a55c79eabfb"), false, ""),
            def(VENDING_PURCHASE, SreI18n.tr("sre.auto.d9699ad8460e"), SreI18n.tr("sre.auto.ca961d886eec"), true, "minecraft:golden_apple"),
            def(LOTTERY_PURCHASE, SreI18n.tr("sre.auto.f07f48b1147a"), SreI18n.tr("sre.auto.7528ed909b56"), false, ""),
            def(NEUTRAL_INDEPENDENT_WIN, SreI18n.tr("sre.auto.12a944eb77e3"), SreI18n.tr("sre.auto.37c5a7ef0e4e"), false, ""),
            def(REPORT_BODY, SreI18n.tr("sre.auto.8a233a2d1612"), SreI18n.tr("sre.auto.a5d67b344654"), false, ""),
            def(CALL_MEETING, SreI18n.tr("sre.auto.a5a2e46bcfdb"), SreI18n.tr("sre.auto.ff180114e674"), false, ""),
            def(CAST_VOTE, SreI18n.tr("sre.auto.f5b7f448416a"), SreI18n.tr("sre.auto.4f3a400258b6"), false, ""),
            def(BUY_SHOP_ITEM, SreI18n.tr("sre.auto.844bb7ab8597"), SreI18n.tr("sre.auto.79ac5fb248d9"), true, "starrailexpress:gun"),
            def(USE_SKILL, SreI18n.tr("sre.auto.4394946a2384"), SreI18n.tr("sre.auto.ee94d8d2c0e9"), true, ""),
            def(MINIGAME_TASK_COMPLETE, SreI18n.tr("sre.auto.af84baa8311e"), SreI18n.tr("sre.auto.e26ed1e22f8f"), true, "starrailexpress:signal_calibration"),
            def(SANITY_RESTORED, SreI18n.tr("sre.auto.b22d718f7e63"), SreI18n.tr("sre.auto.68e75f6c51ab"), false, ""),
            def(STAMINA_CONSUMED, SreI18n.tr("sre.auto.627563961aec"), SreI18n.tr("sre.auto.888a4c31e608"), false, ""),
            def(STATUS_BAR_RESTORED, SreI18n.tr("sre.auto.6c95a531e10f"), SreI18n.tr("sre.auto.fcd5d38b00c1"), true, "warmth"),
            def(PLAYER_DEATH, SreI18n.tr("sre.auto.713d2430e34f"), SreI18n.tr("sre.auto.6d511813a28b"), true, "starrailexpress:thirst"),
            def(ROLE_CHANGED, SreI18n.tr("sre.auto.ceed5af2f6e0"), SreI18n.tr("sre.auto.f21df88e78d9"), true, "noellesroles:sheriff"),
            def(REVIVED, SreI18n.tr("sre.auto.4390da91c7e4"), SreI18n.tr("sre.auto.404e6aba0242"), false, ""),
            def(VIRTUAL_DAMAGE_DEALT, SreI18n.tr("sre.auto.b726247a983e"), SreI18n.tr("sre.auto.b83a1d282f05"), false, ""),
            def(SHIELD_GAINED, SreI18n.tr("sre.auto.846bd1b6c29f"), SreI18n.tr("sre.auto.4bc49b835fe8"), true, "normal"),
            def(MEETING_PARTICIPATED, SreI18n.tr("sre.auto.088097f28191"), SreI18n.tr("sre.auto.fa028dc958e8"), true, "map"),
            def(CHAT_MESSAGES, SreI18n.tr("sre.auto.ab675b848677"), SreI18n.tr("sre.auto.78302396b272"), false, ""),
            def(ZIPLINE_USED, SreI18n.tr("sre.auto.93a2ecafdbe1"), SreI18n.tr("sre.auto.49faca50f30c"), false, ""),
            def(WATER_DISPENSER_USED, SreI18n.tr("sre.auto.2c5d1f1f8723"), SreI18n.tr("sre.auto.d5022fc15b2b"), false, ""),
            def(REDEEM_CODE, SreI18n.tr("sre.auto.1664e1e8d7b9"), SreI18n.tr("sre.auto.a550c8543cf1"), true, ""),
            def(PLAY_SPECIFIC_MAP, SreI18n.tr("sre.auto.a2545a9e0a71"), SreI18n.tr("sre.auto.5d1adc24fcdb"), true, ""));

    public static String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            return PLAY_MATCH;
        }
        String id = raw.trim().toUpperCase(Locale.ROOT);
        for (Definition definition : ALL) {
            if (definition.id.equals(id)) {
                return definition.id;
            }
        }
        return PLAY_MATCH;
    }

    public static boolean isKnown(String raw) {
        if (raw == null || raw.isBlank()) {
            return false;
        }
        String id = raw.trim().toUpperCase(Locale.ROOT);
        return ALL.stream().anyMatch(definition -> definition.id.equals(id));
    }

    public static List<String> ids() {
        return ALL.stream().map(Definition::id).toList();
    }

    public static boolean keyMatches(String questKey, String triggerKey) {
        if (questKey == null || questKey.isBlank()) {
            return true;
        }
        if (triggerKey == null || triggerKey.isBlank()) {
            return false;
        }
        if (questKey.equalsIgnoreCase(triggerKey)) {
            return true;
        }
        return Arrays.stream(questKey.split("[,|;]"))
                .map(String::trim)
                .anyMatch(candidate -> triggerKey.equalsIgnoreCase(candidate));
    }

    private static Definition def(String id, String label, String description, boolean usesKey, String keyHint) {
        return new Definition(id, label, description, usesKey, keyHint);
    }
}
