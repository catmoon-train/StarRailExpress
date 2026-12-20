package org.agmas.noellesroles.vehicle;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;

import java.util.EnumMap;
import java.util.Locale;

/** 编辑界面、物品、指令和实体共享同一套单位和取值边界。 */
public final class VehicleSpec {
    public enum Setting {
        POLICE(0, 1, 0), SEATS(1, 5, 4), AUTO_START(0, 1, 1), AUTO_CLOSE(0, 1, 1),
        SPEED(10, 150, 85), REVERSE(4, 45, 22), ACCEL(1, 18, 6), BRAKE(2, 26, 12), TURN(12, 48, 34),
        FUEL(0, 1, 1), TANK(1, 500, 60), INITIAL(0, 500, 40), CONSUMPTION(0, 500, 8),
        HEALTH(10, 5000, 120), PARTS(0, 1, 1), CRASH(5, 155, 28), IMPACT(0, 300, 100),
        CRITICAL(0, 90, 10), DELAY(1, 30, 5), RADIUS(4, 24, 10), DAMAGE(1, 200, 20);

        public final int min, max, initial;
        public final String key;

        Setting(int min, int max, int initial) {
            this.min = min;
            this.max = max;
            this.initial = initial;
            this.key = name().toLowerCase(Locale.ROOT);
        }
    }

    private final EnumMap<Setting, Integer> settings = new EnumMap<>(Setting.class);
    private final EnumMap<VehiclePart, Integer> parts = new EnumMap<>(VehiclePart.class);

    public int get(Setting key) {
        return settings.getOrDefault(key, key.initial);
    }

    public void set(Setting key, int value) {
        settings.put(key, Mth.clamp(value, key.min, key.max));
    }

    public boolean enabled(Setting key) {
        return get(key) != 0;
    }

    public int limit(VehiclePart part) {
        return parts.getOrDefault(part, part.standard);
    }

    public void limit(VehiclePart part, int value) {
        parts.put(part, Mth.clamp(value, 0, 5000));
    }

    public boolean independent(VehiclePart part) {
        return enabled(Setting.PARTS) && limit(part) > 0 && (part != VehiclePart.BAR || enabled(Setting.POLICE));
    }

    public CompoundTag save() {
        CompoundTag data = new CompoundTag();
        for (Setting key : Setting.values()) {
            if (get(key) != key.initial) data.putInt(key.key, get(key));
        }
        for (VehiclePart part : VehiclePart.values()) {
            if (limit(part) != part.standard) data.putInt(part.key, limit(part));
        }
        return data;
    }

    public static VehicleSpec read(CompoundTag data) {
        VehicleSpec spec = new VehicleSpec();
        for (Setting key : Setting.values()) {
            if (data.contains(key.key, Tag.TAG_ANY_NUMERIC)) spec.set(key, data.getInt(key.key));
        }
        for (VehiclePart part : VehiclePart.values()) {
            if (data.contains(part.key, Tag.TAG_ANY_NUMERIC)) spec.limit(part, data.getInt(part.key));
        }
        // 只有超过聊天框长度的指令才使用紧凑格式；追加字段时保留枚举顺序。
        int[] values = data.getIntArray("v1");
        int i = 0;
        for (Setting key : Setting.values()) if (i < values.length) spec.set(key, values[i++]);
        for (VehiclePart part : VehiclePart.values()) if (i < values.length) spec.limit(part, values[i++]);
        return spec;
    }

    public String command() {
        String prefix = "/sre:vehicle spawn ";
        String full = prefix + save();
        if (full.length() <= 256) return full;
        int[] values = new int[Setting.values().length + VehiclePart.values().length];
        int i = 0;
        for (Setting key : Setting.values()) values[i++] = get(key);
        for (VehiclePart part : VehiclePart.values()) values[i++] = limit(part);
        CompoundTag compact = new CompoundTag();
        compact.putIntArray("v1", values);
        return prefix + compact;
    }
}
