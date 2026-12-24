package org.agmas.noellesroles.game.roles.shinjuku;

/** 局内资格不绑在可被重新创建的职业实例上。只在主线程推进。 */
final class ShinjukuRoundRules {
    private int count, loser, wait = -1;
    private boolean inherited;

    boolean start() {
        if (count >= 3 || (count > 0 && loser == 0)) return false;
        count++;
        loser = 0;
        return true;
    }

    boolean finish(int side) {
        if (loser != 0 || count == 0 || (side != 1 && side != 2)) return false;
        loser = side;
        return true;
    }

    int count() { return count; }
    int loser() { return loser; }
    boolean inherited() { return inherited; }
    int remaining() { return wait; }

    boolean claim(boolean civilian, boolean validBody, boolean revived) {
        if (!civilian || !validBody || revived || inherited) return false;
        inherited = true;
        return true;
    }

    void releaseFailedClaim() { inherited = false; }

    boolean fall() {
        if (wait != -1) return false;
        wait = ShinjukuNet.REBIRTH_TICKS;
        return true;
    }

    /** 败者已定、自身复活尚未排定：死亡事件里各监听器先后顺序不同，用它判断「即将进入待复活」。 */
    boolean awaitingFall() { return wait == -1 && loser == 1; }

    boolean advance() { return wait > 0 && --wait == 0; }
    void cancelRevival() { wait = 0; }
    boolean delayAllKilled(boolean ordinaryElimination, boolean eligible) {
        return wait > 0 && ordinaryElimination && eligible;
    }
}
