package org.agmas.noellesroles.emote;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/** 存在皮肤装备表里的一份完整布局。空字符串占位，增删扩展不会挤动其它格子。 */
public record EmoteWheel(List<String> slots) {
    public static final int PAGE = 6, SIZE = 2 * PAGE, MAX_ID = 48;
    public static final String KEY = "emote_wheel";
    public static final Pattern ID = Pattern.compile("[a-z0-9_]{1," + MAX_ID + "}");
    public static final EmoteWheel DEFAULT = new EmoteWheel(List.of(
            "salute", "wave", "point", "bow", "clap", "cheer",
            "love", "laugh", "question", "surprise", "cry", "angry"));

    public EmoteWheel {
        slots = List.copyOf(slots);
        if (slots.size() != SIZE) throw new IllegalArgumentException("轮盘必须有 12 格");
    }

    public static EmoteWheel load(String value) {
        if (value == null || value.length() > SIZE * (MAX_ID + 1)) return DEFAULT;
        String[] ids = value.split(",", -1);
        if (ids.length != SIZE) return DEFAULT;
        for (String id : ids) if (!id.isEmpty() && !ID.matcher(id).matches()) return DEFAULT;
        return new EmoteWheel(Arrays.asList(ids));
    }

    public String encode() { return String.join(",", slots); }

    public boolean allows(int slot, String id, Predicate<String> owned) {
        return slot >= 0 && slot < SIZE && !id.isEmpty() && id.equals(slots.get(slot)) && owned.test(id);
    }

    public EmoteWheel assign(int slot, String id, Predicate<String> owned) {
        if (slot < 0 || slot >= SIZE || slots.get(slot).equals(id)) return this;
        if (!id.isEmpty() && (!ID.matcher(id).matches() || !owned.test(id))) return this;
        var next = new ArrayList<>(slots);
        int previous = id.isEmpty() ? -1 : slots.indexOf(id);
        if (previous >= 0) next.set(previous, slots.get(slot));
        next.set(slot, id);
        return new EmoteWheel(next);
    }
}
