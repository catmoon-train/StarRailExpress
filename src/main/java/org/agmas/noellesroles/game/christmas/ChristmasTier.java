package org.agmas.noellesroles.game.christmas;

/** 按开局人数锁定档位。 */
public enum ChristmasTier {
    T12, T24, T32;

    public static ChristmasTier forPlayers(int players) {
        if (players <= 16) return T12;
        if (players <= 27) return T24;
        return T32;
    }

    public static ChristmasTier select(int players) { return forPlayers(players); }
}
