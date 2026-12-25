package org.agmas.noellesroles.vehicle.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.vehicle.VehicleEntity;
import org.agmas.noellesroles.vehicle.VehicleNetwork;
import org.agmas.noellesroles.vehicle.Vehicles;
import org.agmas.noellesroles.vehicle.pump.FuelPump;
import org.jetbrains.annotations.Nullable;

/** 车外精确门/椅射线交互：支持瞄准伸出车辆 AABB 的打开门板，带去抖动与准星提示。 */
public final class ExteriorInteraction {
    private static boolean held;
    private record Target(VehicleEntity car, VehicleEntity.ExteriorHit hit) {}

    private static boolean hasKey(Player player, VehicleEntity car) {
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (!stack.is(Vehicles.LOCK_KEY)) continue;
            var tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
            if (tag.hasUUID("Vehicle") && car.getUUID().equals(tag.getUUID("Vehicle"))) return true;
        }
        return false;
    }

    private static @Nullable Target findTarget(Minecraft mc) {
        var player = mc.player;
        if (player == null || mc.level == null || mc.screen != null || player.isSpectator() || player.isPassenger()) return null;
        var heldItem = player.getMainHandItem();
        if (!heldItem.isEmpty() && !(heldItem.is(Vehicles.LOCK_KEY) && !player.isShiftKeyDown())) return null;
        Vec3 eye = player.getEyePosition();
        double reach = Math.max(4.5, player.entityInteractionRange() + 1.5);
        double maxDistSq = reach * reach;
        if (mc.hitResult instanceof BlockHitResult block
                && mc.level.getBlockState(block.getBlockPos()).is(FuelPump.BLOCK)) {
            maxDistSq = Math.min(maxDistSq, eye.distanceToSqr(block.getLocation()));
            return null;
        }
        if (mc.hitResult instanceof EntityHitResult ent && !(ent.getEntity() instanceof VehicleEntity)) {
            maxDistSq = Math.min(maxDistSq, eye.distanceToSqr(ent.getLocation()));
        }
        Vec3 end = eye.add(player.getLookAngle().scale(reach));
        float delta = mc.getTimer().getGameTimeDeltaPartialTick(true);
        Target best = null;
        double bestDistSq = maxDistSq;
        for (VehicleEntity car : mc.level.getEntitiesOfClass(VehicleEntity.class,
                player.getBoundingBox().inflate(10.0),
                v -> v.isAlive() && !v.isCarriage() && v.model().doors() > 0
                        && v.fuse() == 0 && Math.abs(v.speed()) < .1)) {
            VehicleEntity.ExteriorHit hit = car.inspectExterior(player, eye, end, delta);
            if (hit == null) continue;
            double d = eye.distanceToSqr(hit.worldPoint());
            if (d <= bestDistSq) {
                bestDistSq = d;
                best = new Target(car, hit);
            }
        }
        return best;
    }

    static @Nullable Component hint(Minecraft mc) {
        Target target = findTarget(mc);
        if (target == null || mc.player == null) return null;
        VehicleEntity car = target.car();
        var hit = target.hit();
        if (car.active(VehicleEntity.LOCKED) && !hasKey(mc.player, car)) {
            return car.active(VehicleEntity.LOCK_HOLDER)
                    ? Component.translatable("vehicle.click", Component.translatable("vehicle.lock.request_hint"))
                    : Component.translatable("vehicle.lock.locked_hint");
        }
        return switch (hit.kind()) {
            case TOGGLE_DOOR -> Component.translatable("vehicle.click",
                    Component.translatable(car.active(1 << hit.index()) ? "vehicle.close_door" : "vehicle.open_door"));
            case BOARD_SEAT -> Component.translatable("vehicle.click", Component.translatable("vehicle.board_seat"));
            case BOARD_DECK -> Component.translatable("vehicle.click", Component.translatable("vehicle.board_deck"));
            case NEED_OPEN_DOOR -> Component.translatable("vehicle.open_door_first");
            case AIM_SEAT -> Component.translatable("vehicle.aim_seat");
        };
    }

    static void release() { held = false; }

    public static boolean use() {
        var mc = Minecraft.getInstance();
        Target target = findTarget(mc);
        if (target == null || mc.player == null) return false;
        if (!held) {
            held = true;
            ClientPlayNetworking.send(new VehicleNetwork.Exterior(target.car().getId()));
            mc.player.swing(InteractionHand.MAIN_HAND);
        }
        return true;
    }
}
