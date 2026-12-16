package org.agmas.noellesroles.game.modes.breach;

/** 使用比赛时钟。手持栈身份也参与判定，覆盖同槽同款地面交换。 */
public final class EquipDelay {
    public static final int TICKS = 6;
    private Object hand;
    private int readyAt;

    void reset(Object initial) {
        hand = initial;
        readyAt = 0;
    }

    boolean observe(Object current, int clock) {
        if (current == hand) return false;
        hand = current;
        readyAt = clock + TICKS;
        return true;
    }

    int remaining(int clock) { return Math.max(0, readyAt-clock); }
}
