package org.agmas.noellesroles.vehicle;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** 一台机甲一套机构。两个武器槽的弹匣、瞄准和动作不依赖武器种类或乘员顺序。 */
public final class MechControl {
    public static final int TRANSFORM = -3, SWITCH = -4, DASH = -5, RELOAD = -6, PRESS = -7, RELEASE = -8;
    public static final int FOLD_TICKS = 32;
    // 变形中段轮舱会外移，凌霄还需要额外的翼尖回转空间。
    private static final AABB[] AIR_SWEEP = {new AABB(-3.69, -.001, -2.95, 3.69, 5.62, 2.91)};
    private static final AABB[] LAND_SWEEP = {new AABB(-2.48, -.001, -2.95, 2.48, 5.61, 2.91)};
    static AABB[] sweep(VehicleModel model) { return model == VehicleModel.AETHER ? AIR_SWEEP : LAND_SWEEP; }
    static final AABB[] ROAD = {new AABB(-1.4, 0, -2.46, 1.4, 1.08, 2.46),
            new AABB(-1.34, .32, -2.9, 1.34, 1.21, 2.9), new AABB(-1.07, 1.17, -1.55, 1.07, 1.89, 1.14)};
    private final VehicleEntity car;
    private final MechArsenal arsenal = new MechArsenal();
    final MechLocomotion legs = new MechLocomotion();
    private final Channel[] channels = {new Channel(), new Channel()};
    private int fold, solo, nextSwitch;
    private boolean folding;
    private float phase, walk, flight;
    private int lastUpdate;
    private boolean received;
    private float oldPhase, oldWalk, oldFlight, oldFold;

    public static final class Channel {
        private float yaw, pitch, oldYaw, oldPitch, oldCharge;
        private int ammo, reload, cooldown, charge, serial, hitSerial;
        private int firedAt = -100, hitAt = -100;
        public int ammo() { return ammo; }
        public int reload() { return reload; }
        public int cooldown() { return cooldown; }
        public int charge() { return charge; }
        public float yaw() { return yaw; }
        public float pitch() { return pitch; }
        public int hitAge(int tick) { return tick - hitAt; }
        public int shotAge(int tick) { return tick - firedAt; }
    }

    MechControl(VehicleEntity car) {
        this.car = car;
        arsenal.reset(car.spec());
        for (int i = 0; i < 2; i++) channels[i].ammo = car.spec().weapon(i).capacity;
    }

    public MechArsenal arsenal() { return arsenal; }
    public Channel channel(int i) { return channels[i]; }
    public boolean vehicle() { return fold == FOLD_TICKS; }
    public boolean transforming() { return fold > 0 && fold < FOLD_TICKS; }
    public boolean flying() { return legs.flying; }
    public int dash() { return legs.dash; }
    public int recovery() { return legs.recovery; }
    public float fold() { return fold / (float) FOLD_TICKS; }
    public float progress() { return folding ? fold() : 1 - fold(); }
    public int slot(Entity rider) { return car.seatedCount() > 1 ? car.seat(rider) : solo; }
    AABB[] hull() { return transforming() ? sweep(car.model()) : vehicle() ? ROAD : car.model().hull(); }

    @Nullable ServerPlayer rider(int seat) {
        var id = car.occupant(seat);
        if (id == null || !(car.level().getPlayerByUUID(id) instanceof ServerPlayer p)
                || p.getVehicle() != car || !car.hasPassenger(p) || !car.mayRide(p)) return null;
        return p;
    }

    @Nullable ServerPlayer operator(int slot) {
        if (car.fuse() > 0 || transforming() || !car.isAlive()) return null;
        if (car.seatedCount() > 1) return rider(slot);
        return slot == solo ? rider(car.occupant(0) == null ? 1 : 0) : null;
    }

    void action(ServerPlayer player, int action) {
        if (!car.hasPassenger(player) || car.seat(player) < 0 || transforming()) return;
        int slot = slot(player);
        if (action == TRANSFORM && car.seat(player) == 0) {
            if (!car.grounded() || legs.flying || Math.abs(car.speed()) > .075f || legs.dash > 0) {
                player.displayClientMessage(Component.translatable("vehicle.mech.stop"), true);
                return;
            }
            if (!VehicleCollision.canTransform(car)) {
                player.displayClientMessage(Component.translatable("vehicle.mech.clearance"), true);
                return;
            }
            folding = !vehicle();
            fold += folding ? 1 : -1;
            car.resetMechMotion();
            car.playSound(SoundEvents.PISTON_EXTEND, 1.15f, .66f);
        } else if (action == DASH && car.seat(player) == 0) {
            legs.boost(car, car.driveKeys());
        } else if (action == SWITCH && car.seatedCount() == 1 && car.tickCount >= nextSwitch) {
            arsenal.trigger(car, player, slot, false);
            solo ^= 1;
            nextSwitch = car.tickCount + 4;
            car.playSound(SoundEvents.IRON_TRAPDOOR_CLOSE, .47f, 1.65f);
        } else if (operator(slot) == player) {
            if (action == RELOAD) arsenal.reload(car, player, slot);
            else if (action == PRESS || action == RELEASE) arsenal.trigger(car, player, slot, action == PRESS);
        }
    }

    void beforeMove() {
        if (!transforming()) return;
        fold += folding ? 1 : -1;
        if (fold == 9 || fold == 22) car.playSound(SoundEvents.PISTON_CONTRACT, .85f, fold == 9 ? .8f : 1.2f);
        if (!transforming()) {
            car.playSound(SoundEvents.IRON_GOLEM_STEP, 1.2f, .65f);
            car.resetMechMotion();
            if (vehicle() && car.seatedCount() <= 1 && car.spec().weapon(solo) == MechWeapon.SABER
                    && car.spec().weapon(1 - solo) != MechWeapon.SABER) solo ^= 1;
        }
    }

    // 从乘员视线与地形的交点收束左右偏置的枪架。无目标时两门炮近似平行，不自动追踪玩家。
    private void aim(int slot) {
        ServerPlayer rider = operator(slot);
        Channel c = channels[slot];
        float yaw = 0, pitch = 0;
        if (rider != null) {
            Vec3 eye = rider.getEyePosition(), look = rider.getLookAngle(), delta = look;
            MechWeapon weapon = car.spec().weapon(slot);
            if (weapon != MechWeapon.SABER) {
                // 只向已加载的区块取准星落点；左右挂点各自扫掠，不允许借相机穿墙开火。
                Vec3 end = eye.add(look.scale(weapon.range));
                while (eye.distanceToSqr(end) > 64 && !car.level().hasChunksAt(
                        Mth.floor(Math.min(eye.x, end.x)), Mth.floor(Math.min(eye.z, end.z)),
                        Mth.floor(Math.max(eye.x, end.x)), Mth.floor(Math.max(eye.z, end.z)))) {
                    end = end.subtract(look.scale(8));
                }
                var hit = MechArsenal.trace(car, rider, eye, end, weapon);
                Vec3 target = hit == null ? end : hit.point();
                Vec3 converged = target.subtract(car.mechMount(slot));
                if (converged.dot(look) > .1) delta = converged;
            }
            yaw = Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-delta.x, delta.z)) - car.getYRot());
            pitch = (float) -Math.toDegrees(Math.atan2(delta.y, delta.horizontalDistance()));
        }
        float arc = vehicle() ? 88 : 78;
        c.yaw = Mth.approach(c.yaw, Mth.clamp(yaw, -arc, arc), 12);
        c.pitch = Mth.approach(c.pitch, Mth.clamp(pitch, vehicle() ? -38 : -62, vehicle() ? 17 : 60), 9);
    }

    void afterMove(ServerLevel level, Vec3 actual) {
        if (legs.recovery > 0) legs.recovery--;
        if (legs.dash > 0) legs.dash--;
        float speed = (float) actual.horizontalDistance();
        float target = vehicle() || transforming() || !car.grounded() ? 0 : Math.min(1, speed * 3.5f);
        walk = Mth.approach(walk, target, .19f);
        flight = Mth.approach(flight, legs.flying ? 1 : 0, .11f);
        if (walk > 0 && speed > .001f) {
            float before = phase;
            float sign = actual.dot(Vec3.directionFromRotation(0, car.getYRot())) < -.02 ? -1 : 1;
            phase += sign * Math.min(speed * 1.9f, .72f);
            if (Mth.floor(before / Mth.PI) != Mth.floor(phase / Mth.PI) && walk > .48f) {
                car.playSound(SoundEvents.IRON_GOLEM_STEP, .7f, car.model() == VehicleModel.AETHER ? 1.13f : .76f);
            }
            phase = Mth.wrapDegrees(phase * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
        }
        aim(0);
        aim(1);
        arsenal.tick(car, level);
        car.publishMech(snapshot());
    }

    void syncWeapon(int slot, int ammo, int reload, int cooldown, int charge, int serial) {
        Channel c = channels[slot];
        c.ammo = ammo;
        c.reload = reload;
        c.cooldown = cooldown;
        c.charge = charge;
        if (serial != c.serial) c.firedAt = car.tickCount;
        c.serial = serial;
    }

    void hit(int slot) { channels[slot].hitSerial++; }

    // 一次同步两侧动作和弹匣。整型向量避免逐字段 NBT 键，静止时内容相同不产生增量包。
    CompoundTag snapshot() {
        int[] v = new int[15];
        v[0] = fold | (folding ? 64 : 0) | solo << 7 | (legs.flying ? 256 : 0) | legs.dash << 9 | legs.recovery << 16;
        v[1] = Math.round(phase * 10000);
        v[2] = Math.round(walk * 1000) | Math.round(flight * 1000) << 16;
        for (int slot = 0; slot < 2; slot++) {
            Channel c = channels[slot];
            int i = 3 + slot * 6;
            v[i] = Math.round(c.yaw * 100) << 16 | (Math.round(c.pitch * 100) & 65535);
            v[i+1] = c.ammo;
            v[i+2] = c.reload;
            v[i+3] = c.cooldown << 16 | c.charge;
            v[i+4] = c.serial;
            v[i+5] = c.hitSerial;
        }
        CompoundTag tag = new CompoundTag();
        tag.putIntArray("m", v);
        return tag;
    }

    void receive(CompoundTag data) {
        int[] v = data.getIntArray("m");
        if (v.length != 15) return;
        lastUpdate = car.tickCount;
        oldFold = fold(); oldPhase = phase; oldWalk = walk; oldFlight = flight;
        fold = v[0] & 63;
        folding = (v[0] & 64) != 0;
        solo = v[0] >> 7 & 1;
        legs.flying = (v[0] & 256) != 0;
        legs.dash = v[0] >> 9 & 127;
        legs.recovery = v[0] >>> 16;
        phase = v[1] / 10000f;
        walk = (v[2] & 65535) / 1000f;
        flight = (v[2] >>> 16) / 1000f;
        for (int s = 0; s < 2; s++) {
            int i = 3 + s * 6;
            Channel c = channels[s];
            c.oldCharge = charge(s);
            c.oldYaw = c.yaw; c.oldPitch = c.pitch;
            c.yaw = (v[i] >> 16) / 100f;
            c.pitch = (short) v[i] / 100f;
            if (received && c.hitSerial != v[i+5]) c.hitAt = car.tickCount;
            c.hitSerial = v[i+5];
            syncWeapon(s, v[i+1], v[i+2], v[i+3] >>> 16, v[i+3] & 65535, v[i+4]);
            if (!received) c.firedAt = -100;
        }
        if (!received) lastUpdate--;
        received = true;
    }

    public MechRig.Pose pose(float partial) {
        float t = car.level().isClientSide && car.tickCount <= lastUpdate + 1 ? partial : 1;
        Channel a = channels[0], b = channels[1];
        return new MechRig.Pose(car.model() == VehicleModel.AETHER, Mth.lerp(t, oldFold, fold()),
                oldPhase + t * Mth.wrapDegrees((phase - oldPhase) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD,
                Mth.lerp(t, oldWalk, walk), Mth.lerp(t, oldFlight, flight), Math.min(1, legs.dash * .33f),
                Mth.lerp(partial, car.lastWheelAngle, car.wheelAngle), car.steering(), car.spec().weapon(0), car.spec().weapon(1),
                Mth.lerp(t, a.oldYaw, a.yaw), Mth.lerp(t, a.oldPitch, a.pitch), Mth.lerp(t, b.oldYaw, b.yaw), Mth.lerp(t, b.oldPitch, b.pitch),
                fire(0, partial), fire(1, partial), Mth.lerp(t, a.oldCharge, charge(0)), Mth.lerp(t, b.oldCharge, charge(1)));
    }

    public float fire(int slot, float partial) {
        MechWeapon weapon = car.spec().weapon(slot);
        // 连发武器在下一发前完成回位，重武器留出较长的缓冲时间。
        int ticks = switch (weapon) {
            case SABER, PULSE, CANNON -> weapon.cooldownTicks;
            case ROCKET -> 8;
            case BEAM -> 7;
        };
        return Mth.clamp(1 - (channels[slot].shotAge(car.tickCount) + partial - 1) / ticks, 0, 1);
    }
    public float charge(int slot) {
        return Mth.clamp(channels[slot].charge / (float) Math.max(1, car.spec().weapon(slot).chargeTicks), 0, 1);
    }

    public static MechRig.Pose preview(VehicleSpec spec, float ticks, float fold) {
        return new MechRig.Pose(spec.model() == VehicleModel.AETHER, fold, ticks * .12f, 0, 0, 0, 0, 0,
                spec.weapon(0), spec.weapon(1), -8, 4, 8, 4, 0, 0, 0, 0);
    }

    void save(CompoundTag data) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("Road", transforming() ? folding : vehicle());
        tag.putInt("Side", solo);
        tag.putInt("Boost", legs.recovery);
        arsenal.save(tag);
        data.put("Mech", tag);
    }

    void load(CompoundTag data) {
        if (!data.contains("Mech")) return;
        CompoundTag tag = data.getCompound("Mech");
        folding = tag.getBoolean("Road");
        fold = folding ? FOLD_TICKS : 0;
        solo = tag.getInt("Side") & 1;
        legs.recovery = Mth.clamp(tag.getInt("Boost"), 0, 38);
        arsenal.load(tag, car.spec());
        car.publishMech(snapshot());
    }
}
