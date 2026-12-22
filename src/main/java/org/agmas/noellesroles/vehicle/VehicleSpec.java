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
        CRITICAL(0, 90, 10), DELAY(1, 30, 5), RADIUS(4, 24, 10), DAMAGE(1, 200, 20),
        INFINITE_AMMO(0, 1, 1), SHELL_CENTER(0, 1000, 80), SHELL_EDGE(0, 1000, 10);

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
    private int stepHundredths;
    private final MechWeapon[] mounts = new MechWeapon[2];
    private final int[] damage = new int[2];

    public VehicleSpec() { this(VehicleModel.SEDAN); }
    public VehicleSpec(VehicleModel model) {
        this.model = model;
        stepHundredths = (int) Math.round(model.stepHeight() * 100);
        if (model.mech()) {
            weapon(0, model == VehicleModel.AETHER ? MechWeapon.PULSE : MechWeapon.CANNON);
            weapon(1, model == VehicleModel.AETHER ? MechWeapon.SABER : MechWeapon.ROCKET);
        }
    }
    public MechWeapon weapon(int slot) { return mounts[slot]; }
    public int weaponDamage(int slot) { return damage[slot]; }
    public void weapon(int slot, MechWeapon weapon) {
        mounts[slot] = weapon;
        damage[slot] = weapon.damage;
    }
    public void weaponDamage(int slot, int value) {
        damage[slot] = Mth.clamp(value, 1, 1000);
    }
    public double stepHeight() { return stepHundredths / 100d; }
    public void stepHeight(double blocks) {
        if (Double.isFinite(blocks)) stepHundredths = (int) Math.round(Mth.clamp(blocks, 0, 3) * 100);
    }
    // 每节两座，沿用紧凑指令的座位字段，不移动旧卡的部件下标。
    public int carriages() { return model == VehicleModel.TRAIN ? get(Setting.SEATS) / 2 - 1 : 0; }
    public void carriages(int count) {
        if (model == VehicleModel.TRAIN) set(Setting.SEATS, 2 + 2 * Mth.clamp(count, 1, 6));
    }
    public int min(Setting key) {
        if (key == Setting.SEATS && model == VehicleModel.TRAIN) return 4;
        return key == Setting.SEATS && model == VehicleModel.TANK ? 2 : key.min;
    }
    public VehicleModel model() { return model; }
    public int max(Setting key) { return key == Setting.SEATS ? model.seats : key.max; }
    public int get(Setting key) { return settings.getOrDefault(key, model.initial(key)); }
    public void set(Setting key, int value) {
        if (model == VehicleModel.TRAIN && key == Setting.SEATS) value &= ~1;
        if (key != Setting.POLICE) settings.put(key, Mth.clamp(value, min(key), max(key)));
    }
    public boolean enabled(Setting key) { return get(key) != 0; }
    public int limit(VehiclePart part) { return parts.getOrDefault(part, model.durability(part)); }
    public void limit(VehiclePart part, int value) { parts.put(part, Mth.clamp(value, 0, 5000)); }
    public boolean independent(VehiclePart part) { return enabled(Setting.PARTS) && limit(part) > 0 && model.supports(part); }

    public CompoundTag save() {
        CompoundTag data = new CompoundTag();
        data.putString("model", model.id);
        if (stepHeight() != model.stepHeight()) data.putDouble("step_height", stepHeight());
        for (Setting key : Setting.values()) if (get(key) != model.initial(key)) data.putInt(key.key, get(key));
        for (VehiclePart part : VehiclePart.values()) if (limit(part) != model.durability(part)) data.putInt(part.key, limit(part));
        if (model.mech()) for (int slot = 0; slot < 2; slot++) {
            String side = slot == 0 ? "left" : "right";
            data.putString(side, mounts[slot].id);
            data.putInt(side + "_damage", damage[slot]);
        }
        return data;
    }

    public static VehicleSpec read(CompoundTag data) {
        boolean v2 = data.contains("v2", Tag.TAG_INT_ARRAY);
        int[] values = data.getIntArray(v2 ? "v2" : "v1");
        boolean legacy = !data.contains("model", Tag.TAG_STRING);
        boolean police = values.length > 0 ? values[0] == 1 : data.getBoolean("police");
        VehicleSpec spec = new VehicleSpec(legacy ? (police ? VehicleModel.PATROL : VehicleModel.SEDAN)
                : VehicleModel.byId(data.getString("model")));
        if (data.contains("step_height", Tag.TAG_ANY_NUMERIC)) spec.stepHeight(data.getDouble("step_height"));
        if (spec.model.mech()) for (int slot = 0; slot < 2; slot++) {
            String side = slot == 0 ? "left" : "right";
            for (MechWeapon weapon : MechWeapon.values()) {
                if (weapon.id.equals(data.getString(side))) spec.weapon(slot, weapon);
            }
            if (data.contains(side + "_damage", Tag.TAG_ANY_NUMERIC)) spec.weaponDamage(slot, data.getInt(side + "_damage"));
            // 长指令只给机甲追加两项，不改变既有 v2 数组的任何下标。
            int index = Setting.values().length + VehiclePart.values().length + slot;
            if (v2 && values.length > index) {
                int packed = values[index];
                if (packed >= 0 && (packed >>> 10) < MechWeapon.values().length) {
                    spec.weapon(slot, MechWeapon.values()[packed >>> 10]);
                    spec.weaponDamage(slot, packed & 1023);
                }
            }
        }
        int i = 0;
        for (Setting key : Setting.values()) {
            if (i < values.length && (v2 || i < 21)) spec.set(key, values[i]);
            else if (data.contains(key.key, Tag.TAG_ANY_NUMERIC)) spec.set(key, data.getInt(key.key));
            else if (legacy) spec.set(key, key.initial);
            i++;
        }
        // v1 的第 22 个整数已是左前轮，不能把它当作无限备弹。
        if (!v2) i = 21;
        for (VehiclePart part : VehiclePart.values()) {
            if (i < values.length && (!v2 || values[i] >= 0)) spec.limit(part, values[i]);
            else if (data.contains(part.key, Tag.TAG_ANY_NUMERIC)) spec.limit(part, data.getInt(part.key));
            else if (legacy) spec.limit(part, part.standard);
            i++;
        }
        if (data.contains("carriages", Tag.TAG_ANY_NUMERIC)) spec.carriages(data.getInt("carriages"));
        return spec;
    }

    public String command() {
        String prefix = "/sre:vehicle spawn ";
        String full = prefix + save();
        if (full.length() <= 256) return full;
        int[] values = new int[Setting.values().length + VehiclePart.values().length + (model.mech() ? 2 : 0)];
        int i = 0;
        for (Setting key : Setting.values()) values[i++] = get(key);
        for (VehiclePart part : VehiclePart.values()) values[i++] = model.supports(part) ? limit(part) : -1;
        if (model.mech()) for (int slot = 0; slot < 2; slot++) values[i++] = mounts[slot].ordinal() << 10 | damage[slot];
        CompoundTag compact = new CompoundTag();
        compact.putString("model", model.id);
        if (stepHeight() != model.stepHeight()) compact.putDouble("step_height", stepHeight());
        compact.putIntArray("v2", values);
        return prefix + compact;
    }
}
