package org.agmas.noellesroles.role_data.killer;

/** 以开局参战人数计算补形针的基础价格、触发间隔与购买上限。 */
final class ScattererNeedleRules {
    private static final int[] KILL_COOLDOWNS = {720, 640, 560, 480}; // 36s / 32s / 28s / 24s

    private ScattererNeedleRules() {}

    static int price(int count) { return 120 + (Math.max(0, count) * 3 + 1) / 2; }
    static int cooldownSeconds(int count) { return Math.max(1, 120 - Math.max(0, count)); }
    static int purchaseLimit(int count) { return Math.max(0, count) / 8; }

    static int tierForCount(int count) {
        return count >= 24 ? 3 : count >= 16 ? 2 : count >= 10 ? 1 : 0;
    }

    static int killCooldownTicks(int count) {
        return KILL_COOLDOWNS[tierForCount(count)];
    }
}
