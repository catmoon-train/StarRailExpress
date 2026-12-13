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

package io.wifi.starrailexpress.content.minigame;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 小游戏注册表（纯服务端安全，不引用任何客户端类）
 * 所有小游戏任务点可用的小游戏都在这里注册
 */
public class QuestMinigames {

    private static final Map<String, QuestMinigame> REGISTRY = new LinkedHashMap<>();

    /** 撬锁小游戏 */
    public static final QuestMinigame LOCKPICK = register(
            QuestMinigame.of("lockpick", "minigame.starrailexpress.lockpick"));

    /** 判定 */
    public static final QuestMinigame KEY_MAKING = register(
            QuestMinigame.of("key_making", "minigame.starrailexpress.key_making"));

    /** 数学题小游戏 */
    public static final QuestMinigame MATH = register(
            QuestMinigame.of("math", "minigame.starrailexpress.math"));

    /** 烹饪小游戏 */
    public static final QuestMinigame COOKING = register(
            QuestMinigame.of("cooking", "minigame.starrailexpress.cooking"));

    public static final QuestMinigame REACTOR_TEMPERATURE = register(
            QuestMinigame.of("reactor_temperature", "minigame.starrailexpress.reactor_temperature"));
    public static final QuestMinigame BOX_SORT = register(
            QuestMinigame.of("box_sort", "minigame.starrailexpress.box_sort"));
    public static final QuestMinigame WIRE_CONNECT = register(
            QuestMinigame.of("wire_connect", "minigame.starrailexpress.wire_connect"));
    public static final QuestMinigame HOLD_BUTTON = register(
            QuestMinigame.of("hold_button", "minigame.starrailexpress.hold_button"));
    public static final QuestMinigame CLEAN_DEBRIS = register(
            QuestMinigame.of("clean_debris", "minigame.starrailexpress.clean_debris"));
    public static final QuestMinigame SHOOTING = register(
            QuestMinigame.of("shooting", "minigame.starrailexpress.shooting"));
    public static final QuestMinigame WIRE_TUNING = register(
            QuestMinigame.of("wire_tuning", "minigame.starrailexpress.wire_tuning"));
    public static final QuestMinigame SIGNAL_CALIBRATION = register(
            QuestMinigame.of("signal_calibration", "minigame.starrailexpress.signal_calibration"));
    public static final QuestMinigame SHAPE_MATCH = register(
            QuestMinigame.of("shape_match", "minigame.starrailexpress.shape_match"));
    public static final QuestMinigame SEQUENCE_BUTTONS = register(
            QuestMinigame.of("sequence_buttons", "minigame.starrailexpress.sequence_buttons"));
    public static final QuestMinigame CLEAN_STAINS = register(
            QuestMinigame.of("clean_stains", "minigame.starrailexpress.clean_stains"));
    public static final QuestMinigame PULL_LEVER = register(
            QuestMinigame.of("pull_lever", "minigame.starrailexpress.pull_lever"));
    public static final QuestMinigame TRASH_RECYCLE = register(
            QuestMinigame.of("trash_recycle", "minigame.starrailexpress.trash_recycle"));
    public static final QuestMinigame ITEM_CHECKLIST = register(
            QuestMinigame.of("item_checklist", "minigame.starrailexpress.item_checklist"));
    public static final QuestMinigame SWIPE_CARD = register(
            QuestMinigame.of("swipe_card", "minigame.starrailexpress.swipe_card"));
    public static final QuestMinigame PLAY_MUSIC = register(
            QuestMinigame.of("play_music", "minigame.starrailexpress.play_music"));
    public static final QuestMinigame RHYTHM = register(
            QuestMinigame.of("rhythm", "minigame.starrailexpress.rhythm"));
    public static final QuestMinigame LIGHT_CANDLES = register(
            QuestMinigame.of("light_candles", "minigame.starrailexpress.light_candles"));
    public static final QuestMinigame WHACK_MOLE = register(
            QuestMinigame.of("whack_mole", "minigame.starrailexpress.whack_mole"));
    public static final QuestMinigame PUZZLE = register(
            QuestMinigame.of("puzzle", "minigame.starrailexpress.puzzle"));
    public static final QuestMinigame STORAGE = register(
            QuestMinigame.of("storage", "minigame.starrailexpress.storage"));
    public static final QuestMinigame SLICE_FOOD = register(
            QuestMinigame.of("slice_food", "minigame.starrailexpress.slice_food"));
    public static final QuestMinigame THREE_CARDS = register(
            QuestMinigame.of("three_cards", "minigame.starrailexpress.three_cards"));
    public static final QuestMinigame BREAK_JAR = register(
            QuestMinigame.of("break_jar", "minigame.starrailexpress.break_jar"));
    public static final QuestMinigame ZONE_CALIBRATION = register(
            QuestMinigame.of("zone_calibration", "minigame.starrailexpress.zone_calibration"));

    /** 水阀小游戏 */
    public static final QuestMinigame WATER_VALVE = register(
            QuestMinigame.of("water_valve", "minigame.starrailexpress.water_valve"));

    /** 打字小游戏 */
    public static final QuestMinigame TYPING = register(
            QuestMinigame.of("typing", "minigame.starrailexpress.typing"));

    /** 管道小鸟（Flappy Bird） */
    public static final QuestMinigame PIPE_BIRD = register(
            QuestMinigame.of("pipe_bird", "minigame.starrailexpress.pipe_bird"));

    /** 水果忍者 */
    public static final QuestMinigame FRUIT_NINJA = register(
            QuestMinigame.of("fruit_ninja", "minigame.starrailexpress.fruit_ninja"));

    /** 打老鼠 */
    public static final QuestMinigame MOUSE_WHACK = register(
            QuestMinigame.of("mouse_whack", "minigame.starrailexpress.mouse_whack"));

    /** 打砖块 */
    public static final QuestMinigame BRICK_BREAKER = register(
            QuestMinigame.of("brick_breaker", "minigame.starrailexpress.brick_breaker"));

    /** 找零钱 */
    public static final QuestMinigame MAKE_CHANGE = register(
            QuestMinigame.of("make_change", "minigame.starrailexpress.make_change"));

    /** 贪吃蛇 */
    public static final QuestMinigame SNAKE = register(
            QuestMinigame.of("snake", "minigame.starrailexpress.snake"));
    /** 扫雷 */
    public static final QuestMinigame MINESWEEPER = register(
            QuestMinigame.of("minesweeper", "minigame.starrailexpress.minesweeper"));
    /** 记忆游戏 */
    public static final QuestMinigame SIMON_SAYS = register(
            QuestMinigame.of("simon_says", "minigame.starrailexpress.simon_says"));
    /** 2048 */
    public static final QuestMinigame GAME_2048 = register(
            QuestMinigame.of("game_2048", "minigame.starrailexpress.game_2048"));
    /** 接蛋 */
    public static final QuestMinigame CATCH_EGGS = register(
            QuestMinigame.of("catch_eggs", "minigame.starrailexpress.catch_eggs"));
    /** 颜色分类 */
    public static final QuestMinigame COLOR_SORT = register(
            QuestMinigame.of("color_sort", "minigame.starrailexpress.color_sort"));
    /** 猜数字 */
    public static final QuestMinigame GUESS_NUMBER = register(
            QuestMinigame.of("guess_number", "minigame.starrailexpress.guess_number"));
    /** 反应测试 */
    public static final QuestMinigame REACTION_TEST = register(
            QuestMinigame.of("reaction_test", "minigame.starrailexpress.reaction_test"));
    /** 连连看 */
    public static final QuestMinigame LINK_MATCH = register(
            QuestMinigame.of("link_match", "minigame.starrailexpress.link_match"));
    /** 俄罗斯方块 */
    public static final QuestMinigame TETRIS = register(
            QuestMinigame.of("tetris", "minigame.starrailexpress.tetris"));
    /** 翻牌配对 */
    public static final QuestMinigame MEMORY_MATCH = register(
            QuestMinigame.of("memory_match", "minigame.starrailexpress.memory_match"));
    /** 接管道 */
    public static final QuestMinigame PIPE_CONNECT = register(
            QuestMinigame.of("pipe_connect", "minigame.starrailexpress.pipe_connect"));
    /** 点灯 */
    public static final QuestMinigame LIGHTS_OUT = register(
            QuestMinigame.of("lights_out", "minigame.starrailexpress.lights_out"));
    /** 24点 */
    public static final QuestMinigame GAME_24 = register(
            QuestMinigame.of("game_24", "minigame.starrailexpress.game_24"));
    /** 迷宫 */
    public static final QuestMinigame MAZE = register(
            QuestMinigame.of("maze", "minigame.starrailexpress.maze"));
    /** 平衡天平 */
    public static final QuestMinigame BALANCE_SCALE = register(
            QuestMinigame.of("balance_scale", "minigame.starrailexpress.balance_scale"));
    /** 华容道 */
    public static final QuestMinigame KLOTSKI = register(
            QuestMinigame.of("klotski", "minigame.starrailexpress.klotski"));
    public static final QuestMinigame GOLD_MINER = register(
            QuestMinigame.of("gold_miner", "minigame.starrailexpress.gold_miner"));
    public static final QuestMinigame ONE_STROKE = register(
            QuestMinigame.of("one_stroke", "minigame.starrailexpress.one_stroke"));
    public static final QuestMinigame CLAW_MACHINE = register(
            QuestMinigame.of("claw_machine", "minigame.starrailexpress.claw_machine"));
    public static final QuestMinigame BALLOON_SNIPER = register(
            QuestMinigame.of("balloon_sniper", "minigame.starrailexpress.balloon_sniper"));
    public static final QuestMinigame EXTINGUISH_FIRE = register(
            QuestMinigame.of("extinguish_fire", "minigame.starrailexpress.extinguish_fire"));
    public static final QuestMinigame PACHINKO = register(
            QuestMinigame.of("pachinko", "minigame.starrailexpress.pachinko"));
    public static final QuestMinigame MIX_DRINK = register(
            QuestMinigame.of("mix_drink", "minigame.starrailexpress.mix_drink"));
    public static final QuestMinigame BALLOON_PUMP = register(
            QuestMinigame.of("balloon_pump", "minigame.starrailexpress.balloon_pump"));
    public static final QuestMinigame THROW_BALL = register(
            QuestMinigame.of("throw_ball", "minigame.starrailexpress.throw_ball"));

    // ══════════════════════════════════════════════
    // 较难的小游戏
    // ══════════════════════════════════════════════

    /**
     * 较难的小游戏 ID 集合（2048 / 点灯 / 华容道 / 扫雷）。
     * <p>
     * 这些小游戏单独作为任务刷新给玩家时，难度过高（部分玩家无法完成或耗时过长），
     * 因此会改为按原逻辑分配一个普通任务，见
     * {@code SREPlayerTaskComponent#generateTaskInternal}。
     */
    public static final Set<String> HARD_MINIGAME_IDS = Set.of(
            GAME_2048.id(),
            LIGHTS_OUT.id(),
            KLOTSKI.id(),
            MINESWEEPER.id());

    /** 该小游戏是否属于「较难」的小游戏（2048 / 点灯 / 华容道 / 扫雷）。 */
    public static boolean isHard(String minigameId) {
        return minigameId != null && !minigameId.isEmpty() && HARD_MINIGAME_IDS.contains(minigameId);
    }

    // ══════════════════════════════════════════════
    // 注册方法
    // ══════════════════════════════════════════════

    private static QuestMinigame register(QuestMinigame minigame) {
        REGISTRY.put(minigame.id(), minigame);
        return minigame;
    }

    /** 根据ID获取小游戏信息 */
    public static QuestMinigame get(String id) {
        return REGISTRY.get(id);
    }

    /** 获取所有已注册的小游戏列表 */
    public static List<QuestMinigame> getAll() {
        return new ArrayList<>(REGISTRY.values());
    }

    /** 获取默认小游戏ID */
    public static String getDefaultId() {
        return REGISTRY.isEmpty() ? "" : REGISTRY.keySet().iterator().next();
    }
}
