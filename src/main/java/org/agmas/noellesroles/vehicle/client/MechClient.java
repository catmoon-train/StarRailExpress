package org.agmas.noellesroles.vehicle.client;

import io.wifi.starrailexpress.client.gui.ScopeOverlayRenderer;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.vehicle.*;
import org.lwjgl.glfw.GLFW;

/** 机甲扳机只发送边沿及保活，客户端不提交目标、方向或伤害。 */
public final class MechClient {
    static final KeyMapping MORPH = new KeyMapping("vehicle.mech.transform", GLFW.GLFW_KEY_KP_DIVIDE, "vehicle.controls");
    static final KeyMapping BOOST = new KeyMapping("vehicle.mech.dash", GLFW.GLFW_KEY_KP_MULTIPLY, "vehicle.controls");
    static final KeyMapping LOAD = new KeyMapping("vehicle.mech.reload", GLFW.GLFW_KEY_KP_SUBTRACT, "vehicle.controls");
    private static VehicleEntity firing;
    private static boolean switched, forward;
    private static int lastTap = -20;

    static void register() {
        KeyBindingHelper.registerKeyBinding(MORPH);
        KeyBindingHelper.registerKeyBinding(BOOST);
        KeyBindingHelper.registerKeyBinding(LOAD);
        MechEffects.register();
    }

    public static VehicleEntity controlled() {
        var p = Minecraft.getInstance().player;
        return p != null && !p.isSpectator() && p.isAlive() && p.getVehicle() instanceof VehicleEntity car
                && car.mech() != null && car.seat(p) >= 0 && car.fuse() == 0 ? car : null;
    }

    private static VehicleEntity weaponPlatform() {
        var p = Minecraft.getInstance().player;
        if (p != null && !p.isSpectator() && p.isAlive() && p.getVehicle() instanceof VehicleEntity car
                && GunshipControl.operator(car, p)) return car;
        return controlled();
    }

    public static boolean usingWeapons() { return weaponPlatform() != null || TankSight.gunner() != null; }

    static void send(VehicleEntity car, int action) {
        ClientPlayNetworking.send(new VehicleNetwork.Crew(car.getId(), action));
    }

    public static boolean attack() {
        var car = weaponPlatform();
        if (car == null) return false;
        if (firing == null && !car.mechTransforming()) {
            send(car, MechControl.PRESS);
            firing = car;
        }
        return true;
    }

    public static boolean use() {
        var car = weaponPlatform();
        if (car == null) return false;
        if (!switched && (car.mech() == null || car.seatedCount() == 1)) send(car, MechControl.SWITCH);
        switched = true;
        return true;
    }

    static void tick(Minecraft mc) {
        boolean morph = MORPH.consumeClick(), dash = BOOST.consumeClick(), reload = LOAD.consumeClick();
        VehicleEntity car = weaponPlatform();
        boolean focus = car != null && mc.screen == null && mc.isWindowActive() && mc.getCameraEntity() == mc.player;
        if (firing != null && (!focus || firing != car || !mc.options.keyAttack.isDown() || car.mechTransforming())) {
            if (firing == car) send(car, MechControl.RELEASE);
            firing = null;
        }
        if (!mc.options.keyUse.isDown() || !focus) switched = false;
        if (!focus) { forward = false; lastTap = -20; return; }
        ScopeOverlayRenderer.forceClose();
        boolean up = mc.options.keyUp.isDown();
        if (up && !forward) {
            if (mc.player.tickCount - lastTap <= 6) dash = true;
            lastTap = mc.player.tickCount;
        }
        forward = up;
        if (car.mechTransforming()) return;
        if (car.mech() != null && car.seat(mc.player) == 0) {
            if (morph) send(car, MechControl.TRANSFORM);
            else if (dash && !car.mechVehicle()) send(car, MechControl.DASH);
        }
        if (reload) send(car, MechControl.RELOAD);
        if (mc.options.keyAttack.isDown()) {
            if (firing == null) attack();
            else if (mc.player.tickCount % 4 == 0) send(car, MechControl.PRESS);
        }
    }

    public static double fov(double base, float partial) {
        VehicleEntity car = controlled();
        if (car == null || Minecraft.getInstance().screen != null) return base;
        var mech = car.mech();
        int slot = mech.slot(Minecraft.getInstance().player);
        float kick = mech.fire(slot, partial);
        float dash = Mth.clamp((mech.dash() - partial) / 6f, 0, 1);
        float charge = car.spec().weapon(slot) == MechWeapon.BEAM ? mech.charge(slot) : 0;
        return base + 5 * dash * dash + 1.35 * kick * kick - 3.5 * charge;
    }

    static void animate(VehicleEntity car) {
        if (car.mechVehicle() || car.fuse() > 0) return;
        var mech = car.mech();
        var level = car.level();
        if (!car.mechTransforming()) {
            for (int slot = 0; slot < 2; slot++) {
                if (car.spec().weapon(slot) == MechWeapon.SABER) MechEffects.sweep(car, slot);
            }
        }
        if (mech.flying() || mech.dash() > 0) {
            var pose = mech.pose(1);
            for (int slot = 0; slot < 2; slot++) {
                Vec3 p = car.world(new Vec3(MechRig.exhaust(slot, pose)));
                Vec3 plume = new Vec3(0, mech.flying() ? -.31 : -.06, mech.dash() > 0 ? -.68 : -.23)
                        .yRot(-car.getYRot() * Mth.DEG_TO_RAD);
                for (int i = 0; i < 3; i++) {
                    var q = p.add(plume.scale(i * .55));
                    level.addParticle(car.model() == VehicleModel.AETHER ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.FLAME,
                            q.x, q.y, q.z, plume.x, plume.y, plume.z);
                }
                level.addParticle(ParticleTypes.CLOUD, p.x, p.y, p.z, plume.x * .5, plume.y * .5, plume.z * .5);
            }
        } else if (mech.transforming() && car.tickCount % 2 == 0) {
            for (int side = -1; side <= 1; side += 2) {
                var p = car.world(new Vec3(side * 1.18, 1.1 + (1 - mech.fold()) * 2, .3));
                level.addParticle(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 0, -.13, 0);
            }
        } else if (car.grounded() && car.speed() > .1 && car.tickCount % 4 == 0) {
            var p = car.world(new Vec3((car.tickCount & 4) == 0 ? .7 : -.7, .08, -.45));
            var state = level.getBlockState(car.blockPosition().below());
            if (!state.isAir()) level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), p.x, p.y, p.z, 0, .07, 0);
        }
    }
}
