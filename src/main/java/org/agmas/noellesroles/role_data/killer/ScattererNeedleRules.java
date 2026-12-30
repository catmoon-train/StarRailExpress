package org.agmas.noellesroles.role_data.killer;

import java.util.List;

/** 以开局参战人数计算补形针的基础价格、触发间隔与购买上限。 */
final class ScattererNeedleRules {
    static final int BASE_PRICE = 120;
    static final int PRICE_INCREMENT = 3;
    static final int PRICE_GROUP_SIZE = 2;
    static final int PLAYERS_PER_NEEDLE = 8;
    static final int COOLDOWN_SECONDS = 300;

    /** 按开局人数下限升序排列，档位索引也用于职业的持续时间和技能冷却。 */
    record KillTier(int minPlayers, int cooldownTicks) {}
    static final List<KillTier> KILL_TIERS = List.of(
            new KillTier(0, 720), new KillTier(10, 640), new KillTier(16, 560), new KillTier(24, 480));

    private ScattererNeedleRules() {}

    static int price(int count) {
        int scaled = Math.max(0, count) * PRICE_INCREMENT;
        return BASE_PRICE + (scaled + PRICE_GROUP_SIZE - 1) / PRICE_GROUP_SIZE;
    }
    static int cooldownSeconds(int count) { return COOLDOWN_SECONDS; }
    static int purchaseLimit(int count) { return Math.max(0, count) / PLAYERS_PER_NEEDLE; }

    static int tierForCount(int count) {
        for (int i = KILL_TIERS.size() - 1; i > 0; i--) {
            if (count >= KILL_TIERS.get(i).minPlayers()) return i;
        }
        return 0;
    }

    static int killCooldownTicks(int count) {
        return KILL_TIERS.get(tierForCount(count)).cooldownTicks();
    }
}
