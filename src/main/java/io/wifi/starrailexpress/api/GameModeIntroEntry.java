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

package io.wifi.starrailexpress.api;

import net.minecraft.ChatFormatting;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * U 键介绍界面「地图模式」类别里的游戏模式条目。
 * <p>
 * 条目本身直接来自 {@link SREGameModes#GAME_MODES}，因此运行期新注册的模式会自动出现在列表里；
 * 「至少需要多少玩家」与模式 ID 一律读代码（{@link GameMode#minPlayerCount} / {@link GameMode#identifier}），
 * 不在语言文件里硬编码。
 * <p>
 * 全部文案放在独立命名空间 {@code assets/gamemode_intro/lang/}：
 * <ul>
 * <li>{@code gamemode_intro.<模式路径>.name} —— 模式显示名（缺键时回退到 {@link GameMode#getName()}）</li>
 * <li>{@code gamemode_intro.<模式路径>.desc} —— 模式介绍正文（用 {@code \n} 逐句换行）</li>
 * <li>{@code gamemode_intro.<模式路径>.map} —— 选填：该模式对地图的特殊要求；写了才展示这一行</li>
 * <li>{@code gamemode_intro.group.*} —— 娱乐模式 / 传统选角模式 / 其它模式</li>
 * </ul>
 */
public record GameModeIntroEntry(GameMode mode) {

    public static final String NAMESPACE = "gamemode_intro";

    /**
     * 模式分类：娱乐模式 / 传统选角模式 / 其它模式。
     * <p>
     * 分类口径：玩法不再是「传统谋杀」的（爆破、生化、恋人、三方会战、黑暗自选、职业变换、各类乱斗与派对玩法）属于娱乐模式；
     * 在传统谋杀玩法上只改了「怎么选职业」的（轮选、志愿、自选、各类轮抽、随机抽一个选角模式）属于传统选角模式；
     * 剩余的地图游览、分配测试、训练场等归入其它模式。
     */
    public enum Group {
        ENTERTAINMENT("gamemode_intro.group.entertainment", 0xFFFF8340, Items.FIREWORK_ROCKET),
        TRADITIONAL_PICK("gamemode_intro.group.traditional_pick", 0xFF4FC3A1, Items.NAME_TAG),
        OTHER("gamemode_intro.group.other", 0xFF9BB8D3, Items.COMPASS);

        public final String labelKey;
        public final int color;
        public final Item icon;

        Group(String labelKey, int color, Item icon) {
            this.labelKey = labelKey;
            this.color = color;
            this.icon = icon;
        }

        /** 分类显示名（娱乐模式 / 传统选角模式 / 其它模式）。 */
        public MutableComponent getName() {
            return Component.translatable(labelKey);
        }
    }

    /** 路径 → 分类。未列出的模式一律归入「其它模式」。 */
    private static final Map<String, Group> GROUP_BY_PATH = new LinkedHashMap<>();

    /**
     * 组内展示顺序（写路径即可）。不在此列表里的已注册模式会排在所属分类末尾、按路径排序，
     * 因此新增模式不需要改这里也能显示出来。
     */
    private static final List<String> DISPLAY_ORDER = List.of(
            // 娱乐模式
            "loose_ends", "gambler", "lover", "refugee", "refugee_lover", "hide_and_seek", "tnt_tag",
            "fourth_room", "chair_wheel_race", "wheelchair_war", "mob_riot", "door_mode",
            "ant_war", "sniper_war", "evil_war", "thief_mode", "devil_roulette", "three_way_war",
            "dark_role_mode", "class_change", "rival_blades_tournament",
            "breach", "biohazard", "echo_freight", "goose_duck", "nianshou",
            // 传统选角模式
            "murder", "tradition", "role_rotation", "role_rotation_single_select", "dark_role_rotation",
            "risky_reroll_rotation", "volunteer", "volunteer_open_select", "role_pick",
            "ban_pick_draft", "pass_the_pack", "white_elephant_draft", "blind_auction_draft", "dual_pocket",
            "three_random", "five_random",
            // 其它模式
            "discovery", "training", "debug");

    static {
        for (String path : List.of(
                "loose_ends", "gambler", "lover", "refugee", "refugee_lover", "hide_and_seek", "tnt_tag",
                "fourth_room", "chair_wheel_race", "wheelchair_war", "mob_riot", "door_mode",
                "ant_war", "sniper_war", "evil_war", "thief_mode", "devil_roulette", "three_way_war",
                "dark_role_mode", "class_change", "rival_blades_tournament",
                "breach", "biohazard", "echo_freight", "goose_duck", "nianshou")) {
            GROUP_BY_PATH.put(path, Group.ENTERTAINMENT);
        }
        for (String path : List.of(
                "murder", "tradition", "role_rotation", "role_rotation_single_select", "dark_role_rotation",
                "risky_reroll_rotation", "volunteer", "volunteer_open_select", "role_pick",
                "ban_pick_draft", "pass_the_pack", "white_elephant_draft", "blind_auction_draft", "dual_pocket",
                "three_random", "five_random")) {
            GROUP_BY_PATH.put(path, Group.TRADITIONAL_PICK);
        }
        for (String path : List.of("discovery", "training", "debug")) {
            GROUP_BY_PATH.put(path, Group.OTHER);
        }
    }

    public ResourceLocation identifier() {
        return mode.identifier;
    }

    public String path() {
        return mode.identifier.getPath();
    }

    public Group group() {
        return groupOf(mode.identifier);
    }

    /** 模式所属分类；未登记的新模式归入「其它模式」。 */
    public static Group groupOf(ResourceLocation id) {
        if (id == null)
            return Group.OTHER;
        return GROUP_BY_PATH.getOrDefault(id.getPath(), Group.OTHER);
    }

    /** 至少需要多少玩家才能启动（直接读代码里的最小人数需求）。 */
    public int minPlayerCount() {
        return mode.minPlayerCount;
    }

    /**
     * 该模式是否自带程序生成的地图。
     * <p>
     * 这类模式开局会重建自己的场景（如诡门酒店、轮椅大战、棱界爆破），因此不需要玩家事先用
     * {@code /tmm:switchmap} 选好地图就能直接开始；其它模式仍然必须先选地图。
     */
    public boolean usesProceduralMap() {
        return mode.usesProceduralMap();
    }

    private String key(String suffix) {
        return NAMESPACE + "." + path() + "." + suffix;
    }

    /** 模式显示名：优先取 {@code gamemode_intro.<路径>.name}，缺键时回退到模式自带名称。 */
    public MutableComponent getName() {
        return Component.translatableWithFallback(key("name"), mode.getName().getString());
    }

    public MutableComponent getNameWithColor() {
        return getName().copy().withColor(group().color);
    }

    public boolean hasDescription() {
        return Language.getInstance().has(key("desc"));
    }

    /** 模式介绍正文（面向玩家，逐句换行）。 */
    public MutableComponent getDescription() {
        if (!hasDescription())
            return Component.translatable(NAMESPACE + ".no_desc");
        return Component.translatable(key("desc"));
    }

    /** 该模式是否对地图有特殊要求（有对应文案才算）。 */
    public boolean hasMapNote() {
        return Language.getInstance().has(key("map"));
    }

    public MutableComponent getMapNote() {
        return Component.translatable(key("map"));
    }

    /** 类别卡片上的标签：分类名。 */
    public MutableComponent getTypeName() {
        return group().getName();
    }

    public int color() {
        return group().color;
    }

    public boolean isRunningMode(GameMode current) {
        return current != null && current == mode;
    }

    public static GameModeIntroEntry of(GameMode mode) {
        return mode == null ? null : new GameModeIntroEntry(mode);
    }

    /**
     * 当前已注册的全部游戏模式，按「娱乐模式 → 传统选角模式 → 其它模式」与组内展示顺序排列。
     */
    public static List<GameModeIntroEntry> all() {
        List<GameModeIntroEntry> result = new ArrayList<>();
        for (Group group : Group.values()) {
            Map<String, GameMode> ordered = new LinkedHashMap<>();
            for (String path : DISPLAY_ORDER) {
                GameMode found = byPath(path);
                if (found != null && groupOf(found.identifier) == group)
                    ordered.put(path, found);
            }
            List<GameMode> rest = new ArrayList<>();
            for (GameMode m : SREGameModes.GAME_MODES.values()) {
                if (m == null || m.identifier == null)
                    continue;
                if (groupOf(m.identifier) == group && !ordered.containsKey(m.identifier.getPath()))
                    rest.add(m);
            }
            rest.sort(Comparator.comparing(m -> m.identifier.getPath()));
            for (GameMode m : rest)
                ordered.put(m.identifier.getPath(), m);
            for (GameMode m : ordered.values())
                result.add(new GameModeIntroEntry(m));
        }
        return result;
    }

    private static GameMode byPath(String path) {
        for (GameMode m : SREGameModes.GAME_MODES.values()) {
            if (m != null && m.identifier != null && m.identifier.getPath().equals(path))
                return m;
        }
        return null;
    }

    public Component getSimpleName() {
        return getName().copy().withStyle(ChatFormatting.WHITE);
    }
}
