package org.agmas.noellesroles.game.christmas.role;

final class StealRules {
    private StealRules() {}
    static boolean eligible(boolean eventItem, boolean gift, boolean coal, int count) {
        return eventItem && !gift && !coal && count > 0;
    }
    static boolean canTransfer(boolean eligible, boolean space, int cooldown) {
        return eligible && space && cooldown <= 0;
    }
}
