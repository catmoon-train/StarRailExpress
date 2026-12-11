/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.wifi.starrailexpress.mixin.client;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.lighting.LevelLightEngine;
import org.agmas.noellesroles.client.FlashlightLight;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 方块光查询在返回前叠加上手电筒锥体。只改客户端，不排队、不同步。
 */
@Mixin(LevelLightEngine.class)
public abstract class FlashlightLightEngineMixin {
    @Shadow
    @Final
    protected LevelHeightAccessor levelHeightAccessor;

    @Inject(method = "getRawBrightness", at = @At("RETURN"), cancellable = true)
    private void flashlight$simulateBeam(BlockPos pos, int ambientDarkness, CallbackInfoReturnable<Integer> cir) {
        if (!(this.levelHeightAccessor instanceof Level level) || !level.isClientSide) {
            return;
        }
        int beam = FlashlightLight.blockLight(level, pos);
        if (beam > cir.getReturnValue()) {
            cir.setReturnValue(beam);
        }
    }
}
