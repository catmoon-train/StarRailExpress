package io.wifi.starrailexpress.api.replay;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public enum ReplayTone {
    ROUND(0xFFDA83, 0x513717),
    EVENT(0xA6CCF5, 0x192F48),
    KILL(0xFF998B, 0x611F2C),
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
    private static final Map<ResourceLocation, ReplayTone> BY_FONT = new HashMap<>();
    private static final Map<String, ReplayTone> SKINS = new HashMap<>();
    public final String id;
    public final int accent;
    public final int background;
    public final ResourceLocation font;
    public final ResourceLocation sprite;

    static {
        for (var tone : values()) {
            BY_FONT.put(tone.font, tone);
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
        // 字体随原版文本样式一起参与折行，续行和聊天历史重排无需另存消息索引。
        this.font = ResourceLocation.fromNamespaceAndPath("starrailexpress", "replay/" + id);
        this.sprite = background == 0 ? font : null;
    }

    public static ReplayTone fromFont(ResourceLocation font) {
        return BY_FONT.get(font);
    }

    public static ReplayTone fromLine(net.minecraft.util.FormattedCharSequence line) {
        // 原版给折行追加无样式空格；只探测首个可见字符，不匹配玩家文本。
        ReplayTone[] result = {null};
        line.accept((index, style, codePoint) -> {
            if (Character.isWhitespace(codePoint)) return true;
            result[0] = fromFont(style.getFont());
            return false;
        });
        return result[0];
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
        return Component.empty().withStyle(s -> s.withFont(font).withColor(0xF1F3F7));
    }

    public MutableComponent label(Component text) {
        return text.copy().withStyle(s -> s.withBold(true).withColor(accent));
    }
}
