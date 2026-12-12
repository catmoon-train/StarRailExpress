package org.agmas.noellesroles.game.roles.innocence.chalk_master;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public enum ChalkColor {
    WHITE("white", 0xF5F5F5),
    RED("red", 0xFF3B3B),
    BLUE("blue", 0x3B9EFF),
    GREEN("green", 0x3EE068),
    YELLOW("yellow", 0xFFE042),
    PURPLE("purple", 0xB85CFF),
    CYAN("cyan", 0x38F2E6),
    BLACK("black", 0x2B2B33);

    public static final int ALL_MASK = (1 << values().length) - 1;

    private final String id;
    private final int rgb;

    ChalkColor(String id, int rgb) {
        this.id = id;
        this.rgb = rgb;
    }

    public String id() {
        return id;
    }

    public int rgb() {
        return rgb;
    }

    public int bit() {
        return 1 << ordinal();
    }

    public String translationKey() {
        return "color.noellesroles.chalk." + id;
    }

    public MutableComponent displayName() {
        return Component.translatable(translationKey()).withColor(rgb);
    }

    public static ChalkColor byOrdinal(int ordinal) {
        ChalkColor[] all = values();
        if (ordinal < 0 || ordinal >= all.length) {
            return WHITE;
        }
        return all[ordinal];
    }
}
