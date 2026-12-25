package org.agmas.noellesroles.vehicle;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.modes.biohazard.BiohazardVehicles;
import org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSessions;

import java.util.UUID;

/** 武装直升机：二号位优先，空位时驾驶员接管。弹匣和冷却属于机体，换座不重置。 */
public final class GunshipControl {
    public enum Weapon {
        GUN("gun", 48, 2, 44), ROCKET("rocket", 6, 8, 64), HEAVY("heavy", 1, 60, 60);
        public final String key;
        public final int capacity, interval, reload;
        Weapon(String key, int capacity, int interval, int reload) {
            this.key = "vehicle.gunship." + key;
            this.capacity = capacity;
            this.interval = interval;
            this.reload = reload;
        }
    }

    private static final Weapon[] WEAPONS = Weapon.values();
    private static final Vec3 CHIN = new Vec3(0, .78, 1.88);
    private static final Vec3 LEFT = new Vec3(1.38, .83, .34), RIGHT = new Vec3(-1.38, .83, .34);
    private final int[] ammo = new int[WEAPONS.length], delay = new int[WEAPONS.length];
    private int selected, nextSwitch, until, warnAt;
    private UUID trigger;
    private boolean tap;

    GunshipControl() {
        for (Weapon w : WEAPONS) ammo[w.ordinal()] = w.capacity;
    }

    public static boolean operator(VehicleEntity car, Entity player) {
        return car.model() == VehicleModel.GUNSHIP && player.getVehicle() == car && car.fuse() == 0
                && car.seat(player) == (car.occupant(1) == null ? 0 : 1);
    }

    public static boolean moving(String name) {
        return name.equals("gunshipMount") || name.equals("gunshipBarrel") || name.equals("podL") || name.equals("podR");
    }

    // 机腹两侧有武器架，舱门沿机身向前、后滑开而非外摆。
    public static double slide(int door, float angle) {
        return (door < 2 ? .72 : -.78) * Math.abs(angle) / 65;
    }

    public static float bearing(VehicleEntity car, boolean pod) {
        return pod ? Mth.clamp(car.turretYaw(), -4, 4) : car.turretYaw();
    }

    public static float elevation(VehicleEntity car, boolean pod) {
        return pod ? Math.max(-42, car.gunPitch()) : car.gunPitch();
    }

    static Vec3 inverse(Vec3 point, Vec3 pivot, VehicleEntity car) {
        boolean pod = Math.abs(pivot.x) > 1;
        return point.subtract(car.tilted(pivot)).yRot(bearing(car, pod) * Mth.DEG_TO_RAD)
                .xRot(-elevation(car, pod) * Mth.DEG_TO_RAD).add(pivot);
    }

    public static Weapon weapon(VehicleEntity car) { return WEAPONS[car.gunshipState() & 3]; }
    public static int ammo(VehicleEntity car) { return car.gunshipState() >>> 2; }

    public static Vec3 mount(VehicleEntity car) {
        Vec3 socket = weapon(car) == Weapon.ROCKET ? ((ammo(car) & 1) == 0 ? LEFT : RIGHT) : CHIN;
        return car.world(car.tilted(socket));
    }

    public static Vec3 muzzle(VehicleEntity car) {
        Vec3 offset = switch (weapon(car)) {
            case GUN -> new Vec3(0, 0, 1.54);
            case HEAVY -> new Vec3(.26, 0, 1.35);
            case ROCKET -> new Vec3(0, 0, 1.02);
        };
        return mount(car).add(offset.xRot(car.gunPitch() * Mth.DEG_TO_RAD)
                .yRot(-(car.getYRot() + car.turretYaw()) * Mth.DEG_TO_RAD));
    }

    void action(VehicleEntity car, ServerPlayer p, int action) {
        if (!operator(car, p) || !MechArsenal.live(car, p)) return;
        switch (action) {
            case MechControl.SWITCH -> {
                if (car.tickCount < nextSwitch) return;
                nextSwitch = car.tickCount + 5;
                selected = (selected + 1) % WEAPONS.length;
                trigger = null;
                tap = false;
            }
            case MechControl.PRESS -> {
                trigger = p.getUUID();
                until = car.tickCount + 8;
                tap = true;
            }
            case MechControl.RELEASE -> until = 0;
            case MechControl.RELOAD -> {
                if (ammo[selected] > 0 && ammo[selected] < WEAPONS[selected].capacity) {
                    ammo[selected] = 0;
                    delay[selected] = WEAPONS[selected].reload;
                }
            }
        }
    }

    void tick(VehicleEntity car, ServerLevel level) {
        for (int i = 0; i < delay.length; i++) {
            if (delay[i] > 0 && --delay[i] == 0 && ammo[i] == 0) ammo[i] = WEAPONS[i].capacity;
        }
        car.setGunshipState(selected | ammo[selected] << 2);
        car.setReloadTicks(delay[selected]);
        // 即使炮手已离座，落地时也要把炮管抬出地面。
        if (car.grounded() && car.gunPitch() < -16) car.setTurret(car.turretYaw(), -16);
        UUID id = car.occupant(1);
        if (id == null) id = car.occupant(0);
        boolean pressed = tap || until > car.tickCount;
        tap = false;
        if (id == null || !(level.getPlayerByUUID(id) instanceof ServerPlayer p) || !operator(car, p)
                || !MechArsenal.live(car, p)) {
            trigger = null;
            return;
        }
        if (!id.equals(trigger)) trigger = null;
        Weapon weapon = WEAPONS[selected];
        float limit = weapon == Weapon.ROCKET ? 4 : 67;
        float heading = Mth.clamp(Mth.wrapDegrees(p.getYRot() - car.getYRot()), -limit, limit);
        float elevation = Mth.clamp(-p.getXRot(), car.grounded() ? -16 : weapon == Weapon.ROCKET ? -42 : -66, 12);
        car.setTurret(Mth.approach(car.turretYaw(), heading, 6), Mth.approach(car.gunPitch(), elevation, 4));
        if (!pressed || trigger == null || delay[selected] != 0 || Math.abs(car.turretYaw()) > limit
                || weapon == Weapon.ROCKET && car.gunPitch() < -42) return;
        Vec3 pivot = mount(car), tip = muzzle(car), direction = TankControl.direction(car);
        if (!level.hasChunkAt(BlockPos.containing(tip))
                || MechArsenal.trace(car, p, car.getBoundingBox().getCenter(), pivot, MechWeapon.CANNON) != null
                || MechArsenal.trace(car, p, pivot, tip, MechWeapon.CANNON) != null) {
            if (car.tickCount >= warnAt) {
                warnAt = car.tickCount + 12;
                p.displayClientMessage(Component.translatable("vehicle.gun_blocked"), true);
            }
            return;
        }
        boolean bioActive = BiohazardSessions.active(level) != null;
        int gunDamage = bioActive ? BiohazardVehicles.GUNSHIP_BIO_GUN_DAMAGE : 5;
        int rocketDamage = bioActive ? BiohazardVehicles.GUNSHIP_BIO_ROCKET_DAMAGE : 32;
        if (weapon == Weapon.HEAVY) {
            var shell = new TankShell(Vehicles.SHELL, level);
            shell.launchGunship(p, car, tip, direction);
            if (!level.addFreshEntity(shell)) return;
        } else if (!MechArsenal.shoot(car, p, 0, weapon == Weapon.GUN ? MechWeapon.CANNON : MechWeapon.ROCKET,
                weapon == Weapon.GUN ? gunDamage : rocketDamage, pivot, tip, direction)) return;
        String sound = weapon == Weapon.ROCKET ? "launcher" : "gunship_cannon";
        level.playSound(null, tip.x, tip.y, tip.z, Vehicles.SOUNDS.get(sound), SoundSource.PLAYERS,
                weapon == Weapon.GUN ? .9f : 2, weapon == Weapon.GUN ? 1.26f : weapon == Weapon.HEAVY ? .65f : .95f);
        delay[selected] = --ammo[selected] == 0 ? weapon.reload : weapon.interval;
        car.setGunshipState(selected | ammo[selected] << 2);
        car.setReloadTicks(delay[selected]);
    }

    void save(CompoundTag tag) {
        tag.putInt("Hardpoint", selected);
        tag.putIntArray("Magazines", ammo);
        tag.putIntArray("Timers", delay);
    }

    void load(CompoundTag tag) {
        selected = Mth.clamp(tag.getInt("Hardpoint"), 0, WEAPONS.length - 1);
        int[] rounds = tag.getIntArray("Magazines"), timers = tag.getIntArray("Timers");
        if (rounds.length != ammo.length || timers.length != delay.length) return;
        for (int i = 0; i < ammo.length; i++) {
            ammo[i] = Mth.clamp(rounds[i], 0, WEAPONS[i].capacity);
            delay[i] = Mth.clamp(timers[i], ammo[i] == 0 ? 1 : 0, WEAPONS[i].reload);
        }
    }
}
