package io.wifi.starrailexpress.settlement;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * 停局后冻结的舞台事实；客户端只能演出，不能修改胜负或统计。
 *
 * @param mvpSkin 本局 MVP 装备的结算皮肤 ID；{@code "default"} 表示无额外布景。
 *                本体不解释这个字符串，具体表现由客户端的
 *                {@code SettlementSkins} 注册表按 ID 分发。
 */
public record SettlementSnapshot(String dimension, double x, double y, double z, String titleJson,
                                 UUID mvp, List<Actor> actors, List<Event> events, String mvpSkin) {
    /** 无额外布景的默认皮肤 ID。 */
    public static final String DEFAULT_SKIN = "default";

    /** 兼容旧快照与未指定皮肤的结算。 */
    public SettlementSnapshot(String dimension, double x, double y, double z, String titleJson,
                              UUID mvp, List<Actor> actors, List<Event> events) {
        this(dimension, x, y, z, titleJson, mvp, actors, events, DEFAULT_SKIN);
    }

    /**
     * 本局是否使用了「非默认」结算皮肤。
     * <p>
     * 本体只关心「有没有额外布景」，不再知道任何具体皮肤 ID；
     * 具体是哪一款由客户端注册表按 {@link #mvpSkin()} 解析。
     */
    public boolean hasSkin() {
        return mvpSkin != null && !mvpSkin.isBlank() && !DEFAULT_SKIN.equals(mvpSkin);
    }

    public static final int INTRO_TICKS = 320;
    public static final int HOLD_TICKS = 30;
    public static final int SKIP_AFTER_TICKS = 100;

    public int eventTicks() {
        return Math.max(3, Math.min(30, 1800 / Math.max(1, events.size())));
    }

    public int durationTicks() {
        return INTRO_TICKS + events.size() * eventTicks() + 80;
    }

    public static UUID selectMvp(List<Actor> actors) {
        return actors.stream().filter(Actor::winner)
                .sorted(Comparator.comparingInt(Actor::score).reversed()
                        .thenComparing(Comparator.comparingInt(Actor::creditedKills).reversed())
                        .thenComparing(actor -> actor.id().toString()))
                .map(Actor::id).findFirst().orElse(null);
    }

    /** 击杀敌对阵营玩家（高价值击杀）的得分。 */
    public static final int ELITE_KILL_POINTS = 5;
    /** 普通击杀（中立击杀、同阵营但不算误杀的击杀）的得分。 */
    public static final int NORMAL_KILL_POINTS = 3;
    /** 误杀同阵营玩家（平民 / 警长杀平民或警长、杀手杀杀手）的得分，倒扣。 */
    public static final int FRIENDLY_KILL_POINTS = -5;
    /** 每消耗多少金币折算 1 分购物分。 */
    public static final int GOLD_PER_POINT = 175;
    /** 每消耗多少游戏币折算 1 分购物分。 */
    public static final int TOKEN_PER_POINT = 4;

    /**
     * 演员的本局评分事实。
     *
     * @param killer        是否拥有杀手能力（拥有者不计任务分）
     * @param eliteKills    高价值击杀数（击杀敌对阵营）
     * @param kills         普通击杀数
     * @param friendlyKills 误杀次数（击杀己方阵营）
     * @param purchases     购物得分（金币消耗 /175 + 游戏币消耗 /4，由服务端折算好）
     */
    public record Actor(UUID id, String name, String role, int color, boolean winner, boolean dead,
                        boolean killer, int eliteKills, int kills, int friendlyKills, int tasks, int skills,
                        int purchases, boolean survived) {
        /** 兼容旧快照 / 测试的简化构造：只给普通击杀与任务数。 */
        public Actor(UUID id, String name, String role, int color, boolean winner, boolean dead,
                     boolean killer, int kills, int tasks) {
            this(id, name, role, color, winner, dead, killer, 0, kills, 0, tasks, 0, 0, winner && !dead);
        }

        public int survivalPoints() { return survived ? 2 : 0; }
        public int skillPoints() { return skills / 2; }
        /** 击杀得分：高价值击杀 +5、普通击杀 +3、误杀同阵营 -5。 */
        public int killPoints() {
            return eliteKills * ELITE_KILL_POINTS + kills * NORMAL_KILL_POINTS
                    + friendlyKills * FRIENDLY_KILL_POINTS;
        }
        /** 有效击杀（高价值 + 普通），用于 MVP 同分时的比较。 */
        public int creditedKills() { return eliteKills + kills; }
        public int score() {
            return killPoints() + (killer ? 0 : tasks * 2) + skillPoints() + purchases + survivalPoints();
        }
    }

    /** textJson 保留原回放的翻译键、职业和事件说明；item 是事件涉及的物品 ID（可为空）。 */
    public record Event(long time, String type, UUID source, UUID target, String textJson,
                        String sourceRole, String targetRole, String item) { }

    /** 事件是否与 MVP 直接相关：MVP 是发起者或目标，或 MVP 的换职事件。 */
    public static boolean involves(UUID mvp, Event event) {
        if (mvp == null || event == null) return false;
        return mvp.equals(event.source()) || mvp.equals(event.target());
    }

    /** 回放只保留 MVP 相关事件，但始终保留开局与终局两条锚点。 */
    public static List<Event> mvpTimeline(UUID mvp, List<Event> events) {
        List<Event> kept = new java.util.ArrayList<>();
        for (Event event : events) {
            if (involves(mvp, event) || "GAME_START".equals(event.type()) || "GAME_END".equals(event.type()))
                kept.add(event);
        }
        return kept;
    }
}
