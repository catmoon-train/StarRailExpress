package org.agmas.noellesroles.game.modes.breach;

import java.util.Locale;

/** 分区边界最大 256×256，网络只传相对格坐标，不把世界坐标压成浮点数。 */
public enum TacticalPing {
    LOOK(0xff58f5d0, "O"), DANGER(0xffff596b, "!"), ATTACK(0xffffaf53, ">"),
    DEFEND(0xff78bcff, "#"), GROUP(0xffd4a3ff, "+"), RETREAT(0xffffdf75, "<");

    public static final int CLEAR = -1, QUICK = -2, QUICK_DANGER = -3;
    public static final int LIFE = 160, INTERVAL = 10;
    public final String key = "breach.ping." + name().toLowerCase(Locale.ROOT);
    public final int color;
    public final String symbol;

    TacticalPing(int color, String symbol) {
        this.color = color;
        this.symbol = symbol;
    }

    public int pack(int x, int z) {
        if ((x | z) < 0 || x > 255 || z > 255) throw new IllegalArgumentException("标点超过分区上限");
        return ordinal()<<16 | z<<8 | x;
    }

    public static TacticalPing type(int value) {
        if (value == QUICK) return LOOK;
        if (value == QUICK_DANGER) return DANGER;
        int id = value >>> 16;
        return id < values().length ? values()[id] : null;
    }

    public static int x(int value) { return value & 255; }
    public static int z(int value) { return value >>> 8 & 255; }
}
