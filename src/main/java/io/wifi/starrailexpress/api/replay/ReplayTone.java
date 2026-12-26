package io.wifi.starrailexpress.api.replay;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public enum ReplayTone {
    ROUND(0xFFDA83, 0x513717),
    EVENT(0xA6CCF5, 0x192F48),
    KILL(0xFFAD96, 0x401D28),
    DEATH(0xE6B1BF, 0x472734),
    COMBAT(0xFFB07C, 0x532F1D),
    SKILL(0x78E7F4, 0x103D50),
    REVIVE(0x92F7BD, 0x0F503C),
    ROLE(0xDAB5FF, 0x40295B),
    TASK(0xAFE697, 0x25452E),
    SHOP(0xFBD78B, 0x493C21),
    MAP(0xAABCF4, 0x263056),
    INFERNO(0xFFBB68), GLACIER(0x97F6FF), STORM(0xDFC0FF), SAKURA(0xFFBDD9), ECLIPSE(0xFFE39A);

    public static final String SKIN_TYPE = "kill_message";
    private static final Map<String, ReplayTone> ROWS = new HashMap<>();
    private static final Map<String, ReplayTone> SKINS = new HashMap<>();
    public final String id;
    public final int accent;
    public final int background;
    public final ResourceLocation font;
    public final ResourceLocation sprite;

    static {
        for (var tone : values()) {
            ROWS.put("sre.replay.row." + tone.id, tone);
            if (tone.sprite != null) SKINS.put(tone.id, tone);
        }
    }

    ReplayTone(int accent) {
        this(accent, 0);
    }

    ReplayTone(int accent, int background) {
        this.id = name().toLowerCase(Locale.ROOT);
        this.accent = accent;
        this.background = background;
        this.font = ResourceLocation.fromNamespaceAndPath("starrailexpress", "replay/" + id);
        this.sprite = background == 0 ? font : null;
    }

    public static ReplayTone fromRow(Component row) {
        return row != null && row.getContents() instanceof TranslatableContents key ? ROWS.get(key.getKey()) : null;
    }

    public static ReplayTone forEvent(GameReplayData.ReplayEvent event) {
        return switch (event.type) {
            case GAME_START, GAME_END -> ROUND;
            case PLAYER_KILL -> event.sourcePlayer == null || event.sourcePlayer.equals(event.targetPlayer)
                    ? DEATH : SKINS.getOrDefault(event.killMessageSkin, KILL);
            case PLAYER_REVIVAL -> REVIVE;
            case ARMOR_BREAK, PLAYER_POISONED, GRENADE_THROWN, BOMB_DETONATE, TRAP_TRIGGERED -> COMBAT;
            case SKILL_RELEASE, SKILL_USED, ITEM_USED, DISGUISE, ROPE_PULL -> SKILL;
            case ROLE_ASSIGNMENT, CHANGE_ROLE, PSYCHO_STATE_CHANGE, MOOD_CHANGE -> ROLE;
            case TASK_COMPLETE, BOMB_DEFUSE -> TASK;
            case STORE_BUY -> SHOP;
            case BLACKOUT_START, BLACKOUT_END, LOCKPICK_ATTEMPT, DOOR_OPEN, DOOR_CLOSE,
                    DOOR_LOCK, DOOR_UNLOCK, DOOR_PRY, DOOR_SEAL -> MAP;
            case PLAYER_JOIN, PLAYER_LEAVE, CUSTOM_MESSAGE -> EVENT;
        };
    }

    public MutableComponent row() {
        // 用空回退翻译标识逻辑行，不改变正文的字体、悬停事件或 Shift 点击行为。
        return Component.translatableWithFallback("sre.replay.row." + id, "").withColor(0xF1F3F7);
    }

    public MutableComponent label(Component text) {
        return text.copy().withStyle(s -> s.withBold(true).withColor(accent));
    }
}
