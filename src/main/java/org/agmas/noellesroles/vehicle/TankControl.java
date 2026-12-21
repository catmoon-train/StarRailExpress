package org.agmas.noellesroles.vehicle;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

import static org.agmas.noellesroles.vehicle.VehicleSpec.Setting.*;

/** 炮手的视线是目标，炮口实际朝向由服务器按转速逐刻追随。车体转向不直接改写炮手的目标。 */
public final class TankControl {
    public static final int RELOAD_TICKS = 60;
    public static final Vec3 RING = new Vec3(0, 1.52, -.32);
    public static final Vec3 PIVOT = new Vec3(0, 2.01, .74);
    public static final double LENGTH = 4.13;
    public static final float SHELL_SPEED = 2.85f;
    public static final double SHELL_GRAVITY = .026;

    public static Vec3 rotate(Vec3 point, float yaw) {
        return point.subtract(RING).yRot(-yaw * Mth.DEG_TO_RAD).add(RING);
    }

    public static float recoil(VehicleEntity car, float partial) {
        return .024f * Math.max(0, car.reloadTicks() - (RELOAD_TICKS - 10) - partial);
    }

    static Vec3 inverse(Vec3 point, VehicleEntity car, boolean gun) {
        Vec3 local = rotate(point, -car.turretYaw());
        if (!gun) return local;
        return local.subtract(PIVOT).xRot(-car.gunPitch() * Mth.DEG_TO_RAD).add(PIVOT).add(0, 0, recoil(car, 0));
    }

    public static Vec3 direction(VehicleEntity car) {
        return Vec3.directionFromRotation(-car.gunPitch(), car.getYRot() + car.turretYaw());
    }

    public static Vec3 pivot(VehicleEntity car) { return car.world(rotate(PIVOT, car.turretYaw())); }

    void tick(VehicleEntity car, ServerLevel level) {
        if (car.reloadTicks() > 0) {
            car.setReloadTicks(car.reloadTicks() - 1);
            if (car.reloadTicks() == 0 && car.fuse() == 0) car.playSound(SoundEvents.IRON_TRAPDOOR_CLOSE, .65f, .75f);
        }
        UUID occupant = car.occupant(1);
        if (occupant == null || car.fuse() > 0 || !(level.getPlayerByUUID(occupant) instanceof ServerPlayer p)
                || p.getVehicle() != car || !car.mayRide(p)) return;
        float yaw = car.turretYaw(), elevation = car.gunPitch();
        if (!car.broken(VehiclePart.TURRET)) {
            float delta = Mth.wrapDegrees(p.getYRot() - car.getYRot() - yaw);
            yaw = Mth.wrapDegrees(yaw + Mth.clamp(delta, -3.5f, 3.5f));
        }
        if (!car.broken(VehiclePart.CANNON)) elevation = Mth.approach(elevation, Mth.clamp(-p.getXRot(), -12, 30), 1.8f);
        car.setTurret(yaw, elevation);
    }

    private static ItemStack ammunition(ServerPlayer gunner) {
        var inventory = gunner.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.is(Vehicles.AMMO)) return stack;
        }
        return ItemStack.EMPTY;
    }

    void fire(VehicleEntity car, ServerPlayer gunner) {
        if (car.reloadTicks() != 0 || car.fuse() > 0 || car.broken(VehiclePart.CANNON)) return;
        ServerLevel level = gunner.serverLevel();
        boolean unlimited = car.spec().enabled(INFINITE_AMMO);
        ItemStack ammo = unlimited ? ItemStack.EMPTY : ammunition(gunner);
        if (!unlimited && ammo.isEmpty()) {
            gunner.displayClientMessage(Component.translatable("vehicle.no_shell"), true);
            return;
        }
        Vec3 origin = pivot(car), direction = direction(car), muzzle = origin.add(direction.scale(LENGTH));
        if (!level.hasChunkAt(net.minecraft.core.BlockPos.containing(muzzle))
                || level.clip(new ClipContext(origin, muzzle, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, car)).getType() != HitResult.Type.MISS
                || VehicleGunfire.clip(gunner, origin, muzzle) != null) {
            gunner.displayClientMessage(Component.translatable("vehicle.gun_blocked"), true);
            return;
        }
        TankShell shot = new TankShell(Vehicles.SHELL, level);
        shot.launch(gunner, car, muzzle, direction);
        if (!level.addFreshEntity(shot)) return;
        if (!unlimited) {
            ammo.shrink(1);
            gunner.getInventory().setChanged();
        }
        car.setReloadTicks(RELOAD_TICKS);
        level.playSound(null, muzzle.x, muzzle.y, muzzle.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 2.2f, .62f);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.CAMPFIRE_COSY_SMOKE, muzzle.x, muzzle.y, muzzle.z, 5, .16, .14, .16, .025);
    }
}
