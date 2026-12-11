/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package org.agmas.noellesroles.client;

import io.wifi.starrailexpress.index.SREDataComponentTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.wheelchair.WheelchairModuleEntity;
/**
 * 手电筒亮度只在客户端按视线现算，不写入光照引擎，也不等服务端同步。
 */
public final class FlashlightLight {
    public static final float RADIUS = 5.0F;
    public static final float DEPTH = 10.0F;
    private static final float DISTANCE_DELTA = 0.5F;
    public static final float WORK_LAMP_RADIUS = 6.0F;
    public static final float WORK_LAMP_DEPTH = 12.0F;

    private FlashlightLight() {
    }

    public static boolean isLit(Player player) {
        if (player == null || player.isSpectator()) {
            return false;
        }
        ItemStack stack = player.getItemInHand(InteractionHand.MAIN_HAND);
        return stack.is(ModItems.FLASHLIGHT) && stack.getOrDefault(SREDataComponentTypes.STATUS, false);
    }

    public static int blockLight(Level level, BlockPos pos) {
        if (level == null || !level.isClientSide || pos == null) {
            return 0;
        }
        int light = 0;
        AABB holders = new AABB(pos).inflate(DEPTH + 4.0);
        for (Player player : level.getEntitiesOfClass(Player.class, holders)) {
            if (!isLit(player)) {
                continue;
            }
            light = Math.max(light, coneLight(pos, player.getEyePosition(1.0F), player.getViewVector(1.0F),
                    RADIUS, DEPTH));
            if (light >= 15) {
                return 15;
            }
        }
        AABB lamps = new AABB(pos).inflate(WORK_LAMP_DEPTH + 2.0);
        for (WheelchairModuleEntity lamp : level.getEntitiesOfClass(WheelchairModuleEntity.class, lamps)) {
            if (!lamp.lampLit() || lamp.isRemoved()) {
                continue;
            }
            light = Math.max(light, coneLight(pos, lamp.getEyePosition(1.0F), lamp.getViewVector(1.0F),
                    WORK_LAMP_RADIUS, WORK_LAMP_DEPTH));
            if (light >= 15) {
                return 15;
            }
        }
        return light;
    }

    public static int coneLight(BlockPos pos, Vec3 origin, Vec3 forward, float radius, float depth) {
        if (origin == null || forward == null || forward.lengthSqr() < 1.0E-6) {
            return 0;
        }
        Vec3 look = forward.normalize();
        double dx = pos.getX() + 0.5 - origin.x;
        double dy = pos.getY() + 0.5 - origin.y;
        double dz = pos.getZ() + 0.5 - origin.z;
        double along = dx * look.x + dy * look.y + dz * look.z;
        if (along < DISTANCE_DELTA || along > depth) {
            return 0;
        }
        double lateralSq = dx * dx + dy * dy + dz * dz - along * along;
        if (lateralSq < 0.0) {
            lateralSq = 0.0;
        }
        double lateral = Math.sqrt(lateralSq);
        double coneRadius = radius * (along / depth);
        double edge = coneRadius - lateral;
        if (edge < 0.0) {
            return 0;
        }
        double intensity = depth / Math.pow(Math.max(0.35, along - DISTANCE_DELTA), 1.5);
        double factor = Mth.smoothstep(edge);
        return Mth.floor(Mth.clamp(factor * intensity * 15.0, 0.0, 15.0));
    }
}
