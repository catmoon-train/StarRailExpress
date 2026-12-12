package org.agmas.noellesroles.game.roles.innocence.chalk_master;

import org.jetbrains.annotations.Nullable;

public enum ChalkType {
    NORMAL("chalk_normal", 50, 100, 120 * 20, null, 0xF5F5F5, true, false),
    FORBID("chalk_forbid", 150, 25, 8 * 20, ChalkColor.RED, 0xFF2A2A, false, true),
    SPEED("chalk_speed", 125, 25, 45 * 20, ChalkColor.BLUE, 0x42B6FF, false, true),
    DARKNESS("chalk_darkness", 125, 25, 45 * 20, ChalkColor.BLUE, 0x3647A8, false, true),
    NIGHT_VISION("chalk_night_vision", 125, 25, 45 * 20, ChalkColor.GREEN, 0x3DFF78, false, true),
    DASH("chalk_dash", 140, 10, 25 * 20, ChalkColor.BLACK, 0xFFFFFF, false, true);

    private final String itemId;
    private final int price;
    private final int maxDurability;
    private final int durationTicks;
    private final @Nullable ChalkColor requiredColor;
    private final int renderColor;
    private final boolean canDrawOnEntity;
    private final boolean specialGlowing;

    ChalkType(String itemId, int price, int maxDurability, int durationTicks,
            @Nullable ChalkColor requiredColor, int renderColor,
            boolean canDrawOnEntity, boolean specialGlowing) {
        this.itemId = itemId;
        this.price = price;
        this.maxDurability = maxDurability;
        this.durationTicks = durationTicks;
        this.requiredColor = requiredColor;
        this.renderColor = renderColor;
        this.canDrawOnEntity = canDrawOnEntity;
        this.specialGlowing = specialGlowing;
    }

    public String itemId() {
        return itemId;
    }

    public int price() {
        return price;
    }

    public int maxDurability() {
        return maxDurability;
    }

    public int durationTicks() {
        return durationTicks;
    }

    public @Nullable ChalkColor requiredColor() {
        return requiredColor;
    }

    public int renderColor() {
        return renderColor;
    }

    public boolean canDrawOnEntity() {
        return canDrawOnEntity;
    }

    public boolean isSpecialGlowing() {
        return specialGlowing;
    }

    public int glowColor() {
        return switch (this) {
            case FORBID -> 0xFF5555;
            case SPEED -> 0x7AD4FF;
            case DARKNESS -> 0x7082FF;
            case NIGHT_VISION -> 0x80FF9E;
            case DASH -> 0xE6F7FF;
            case NORMAL -> renderColor;
        };
    }

    public String aimEffectKey() {
        return switch (this) {
            case FORBID -> "hud.noellesroles.chalk.effect.forbid";
            case SPEED -> "hud.noellesroles.chalk.effect.speed";
            case DARKNESS -> "hud.noellesroles.chalk.effect.darkness";
            case NIGHT_VISION -> "hud.noellesroles.chalk.effect.night_vision";
            case DASH -> "hud.noellesroles.chalk.effect.dash";
            case NORMAL -> "";
        };
    }

    public static ChalkType byOrdinal(int ordinal) {
        ChalkType[] all = values();
        if (ordinal < 0 || ordinal >= all.length) {
            return NORMAL;
        }
        return all[ordinal];
    }
}
