package org.agmas.noellesroles.game.modes.biohazard;

/** 只随本局玩家状态存在。复活保留累计经验，成长只乘形态基础血量。 */
public final class InfectedGrowth {
    public static final int MAX_LEVEL = 5;
    public static final int XP_PER_LEVEL = 100;
    public static final int MAX_XP = (MAX_LEVEL - 1) * XP_PER_LEVEL;
    public static final int INFECTION_XP = 35;
    private int xp;
    private int aliveTicks;
    private int quietTicks;
    private long nextHitTick;

    public int xp() { return xp; }
    public static int level(int xp) { return 1 + Math.clamp(xp, 0, MAX_XP) / XP_PER_LEVEL; }
    public int level() { return level(xp); }
    public static int maxHpAtLevel(int base, int level) {
        return Math.round(base * (100 + 5 * (level - 1)) / 100F);
    }
    public int maxHp(int base) { return maxHpAtLevel(base, level()); }
    public int regeneration() { return (level() - 1) * 3; }

    public void gain(int amount) {
        xp += Math.clamp(amount, 0, MAX_XP - xp);
    }

    public void onHit(long now) {
        onCombat();
        if (now >= nextHitTick) {
            gain(10);
            nextHitTick = now + 20;
        }
    }

    public void onCombat() { quietTicks = 0; }

    /** 仅在存活阶段调用。连续脱战 6 秒首次回复，此后每 5 秒回复。 */
    public int tickAlive() {
        if (++aliveTicks >= 100) {
            aliveTicks = 0;
            gain(5);
        }
        if (++quietTicks < 120) return 0;
        quietTicks -= 100;
        return regeneration();
    }
}
