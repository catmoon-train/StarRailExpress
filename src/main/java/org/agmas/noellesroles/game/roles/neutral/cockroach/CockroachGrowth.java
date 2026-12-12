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

    public static boolean canScare(int steps) {
        return steps >= 10;
    }

    public static boolean sharesWin(int steps, boolean alive, boolean hasWinner) {
        return steps >= 20 && alive && hasWinner;
    }
}
