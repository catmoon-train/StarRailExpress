package org.agmas.noellesroles.game.dragon;

/** 不依赖世界或实体的双人规则。 */
final class DragonRules {
    static final int REVIVE_COST = 150;
    /** 伙伴复活倒计时（30 秒），挂在冻结感知的局内时钟上，会议/时停期间不推进。 */
    static final int REVIVE_DELAY_TICKS = 30 * 20;
    static final int AID_INTERVAL = 5 * 20;
    static final int AID_AMOUNT = 5;
    static final int PSYCHO_DELAY = 20;
    static final int SOLO_PSYCHO_COST = 400;
    static final double MAX_FLIGHT_HEIGHT = 30.0;

    static boolean needsSummon(double distanceSquared) {
        return distanceSquared > 6 * 6;
    }

    static int clawCooldown(boolean boyDead) {
        return (boyDead ? 50 : 30) * 20;
    }

    static boolean needsAid(int balance, boolean dragonDead, boolean reviving) {
        return dragonDead && !reviving && balance < REVIVE_COST;
    }

    static double maxFeetY(double mapMaxY, double worldMaxY, double dragonHeight,
            boolean hasRider, double riderFeetOffset, double riderHeight) {
        double mapLimit = Double.isFinite(mapMaxY)
                ? mapMaxY - (hasRider ? Math.max(1.25, riderFeetOffset) + 0.25 : 0.25)
                : Double.POSITIVE_INFINITY;
        double topHeight = hasRider
                ? Math.max(dragonHeight, Math.max(1.25, riderFeetOffset) + riderHeight)
                : dragonHeight;
        double worldLimit = worldMaxY - topHeight - 0.05;
        return Math.min(mapLimit, worldLimit);
    }

    static double verticalSpeed(double height, double requested) {
        return verticalSpeed(height, 0.0, Double.POSITIVE_INFINITY, requested);
    }

    static double verticalSpeed(double height, double currentY, double maxFeetY, double requested) {
        double remaining = Math.min(MAX_FLIGHT_HEIGHT - height, maxFeetY - currentY);
        return Math.min(requested, Math.max(0.0, remaining));
    }

    static boolean covers(long summonTick, long hitTick) {
        return summonTick >= 0 && hitTick >= 0 && Math.abs(summonTick - hitTick) <= 20;
    }

    static final class Shield {
        private boolean intact = true;
        boolean intact() { return intact; }
        boolean absorb() {
            if (!intact) return false;
            intact = false;
            return true;
        }
    }

    /** 少年按笔获得九成击杀奖励，其他收入不变。少年阵亡后恶龙自己收款，不走此折扣。 */
    static int riderIncome(int amount, boolean kill) {
        return kill ? (int) (amount * 9L / 10) : amount;
    }
}
