package org.agmas.noellesroles.game.roles.neutral.cockroach;

/** 成长只统计本次孵化后实际吸到的金币，按百分之一体型计算，消费不影响进度。 */
public final class CockroachGrowth {
    private final int coinsPerStep;
    private int stolen;

    public CockroachGrowth(int startingPlayers) {
        coinsPerStep = Math.max(1, Math.ceilDiv(startingPlayers, 4));
    }

    public boolean collectCoin() {
        return ++stolen % coinsPerStep == 0;
    }

    public int sizeSteps() {
        return 1 + stolen / coinsPerStep;
    }

    public void reset() {
        stolen = 0;
    }

    /**
     * 把当前体型步数直接翻倍（领袖招募蟑螂时的加成）。
     *
     * <p>这里改写的是「已统计到的金币数」，让 {@link #sizeSteps()} 自然翻倍，
     * 从而复用蟑螂原本的体型路线（{@code SCALE_ID} 属性修饰符 + 服务端 / 客户端同步），
     * 不需要额外新增属性修饰符。</p>
     */
    public void doubleSize() {
        int steps = sizeSteps();
        stolen = Math.max(0, steps * 2 - 1) * coinsPerStep;
    }

    public static boolean canScare(int steps) {
        return steps >= 10;
    }

    public static boolean sharesWin(int steps, boolean alive, boolean hasWinner) {
        return steps >= 20 && alive && hasWinner;
    }
}
