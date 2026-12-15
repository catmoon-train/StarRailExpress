package org.agmas.noellesroles.game.modes.breach;

final class Reinforcements {
    private Reinforcements() {}
    /** 仅在回合间调用。平队时保留落单的候补，不拆已有队伍。 */
    static int team(int first, int second, int waiting) {
        if (waiting <= 0 || first == second && waiting < 2) return -1;
        return first <= second ? 0 : 1;
    }
}
