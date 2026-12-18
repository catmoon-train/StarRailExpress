package org.agmas.noellesroles.game.dragon;

/** 不依赖世界或实体的双人规则。 */
final class DragonRules {
    static double verticalSpeed(double height, double requested) {
        return Math.min(requested, Math.max(-.65, 15 - height));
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

    record Split(int rider, int dragon) {}

    static final class Income {
        private boolean dragonNext;

        Split split(int amount) {
            int dragon = amount / 2;
            if ((amount & 1) != 0) {
                if (dragonNext) dragon++;
                dragonNext = !dragonNext;
            }
            return new Split(amount - dragon, dragon);
        }
    }
}
