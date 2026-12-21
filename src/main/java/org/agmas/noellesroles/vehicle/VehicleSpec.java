package org.agmas.noellesroles.vehicle;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;

import java.util.EnumMap;
import java.util.Locale;

/** 保存车型和相对该车型的覆盖值。旧卡片的 police 字段和 v1 顺序不变。 */
public final class VehicleSpec {
    public enum Setting {
        POLICE(0, 1, 0), SEATS(1, 14, 4), AUTO_START(0, 1, 1), AUTO_CLOSE(0, 1, 1),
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

    private final VehicleModel model;
    private final EnumMap<Setting, Integer> settings = new EnumMap<>(Setting.class);
    private final EnumMap<VehiclePart, Integer> parts = new EnumMap<>(VehiclePart.class);

    public VehicleSpec() { this(VehicleModel.SEDAN); }
    public VehicleSpec(VehicleModel model) { this.model = model; }
    public VehicleModel model() { return model; }
    public int max(Setting key) { return key == Setting.SEATS ? model.seats : key.max; }
    public int get(Setting key) { return settings.getOrDefault(key, model.initial(key)); }
    public void set(Setting key, int value) {
        if (key != Setting.POLICE) settings.put(key, Mth.clamp(value, key.min, max(key)));
    }
    public boolean enabled(Setting key) { return get(key) != 0; }
    public int limit(VehiclePart part) { return parts.getOrDefault(part, model.durability(part)); }
    public void limit(VehiclePart part, int value) { parts.put(part, Mth.clamp(value, 0, 5000)); }
    public boolean independent(VehiclePart part) { return enabled(Setting.PARTS) && limit(part) > 0 && model.supports(part); }

    public CompoundTag save() {
        CompoundTag data = new CompoundTag();
        data.putString("model", model.id);
        for (Setting key : Setting.values()) if (get(key) != model.initial(key)) data.putInt(key.key, get(key));
        for (VehiclePart part : VehiclePart.values()) if (limit(part) != model.durability(part)) data.putInt(part.key, limit(part));
        return data;
    }

    public static VehicleSpec read(CompoundTag data) {
        int[] values = data.getIntArray("v1");
        boolean legacy = !data.contains("model", Tag.TAG_STRING);
        boolean police = values.length > 0 ? values[0] == 1 : data.getBoolean("police");
        VehicleSpec spec = new VehicleSpec(legacy ? (police ? VehicleModel.PATROL : VehicleModel.SEDAN)
                : VehicleModel.byId(data.getString("model")));
        int i = 0;
        for (Setting key : Setting.values()) {
            if (i < values.length) spec.set(key, values[i]);
            else if (data.contains(key.key, Tag.TAG_ANY_NUMERIC)) spec.set(key, data.getInt(key.key));
            else if (legacy) spec.set(key, key.initial);
            i++;
        }
        for (VehiclePart part : VehiclePart.values()) {
            if (i < values.length) spec.limit(part, values[i]);
            else if (data.contains(part.key, Tag.TAG_ANY_NUMERIC)) spec.limit(part, data.getInt(part.key));
            else if (legacy) spec.limit(part, part.standard);
            i++;
        }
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
        compact.putString("model", model.id);
        compact.putIntArray("v1", values);
        return prefix + compact;
    }
}
