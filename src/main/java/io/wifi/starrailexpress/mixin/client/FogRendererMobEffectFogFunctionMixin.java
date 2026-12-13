package io.wifi.starrailexpress.mixin.client;

import io.wifi.starrailexpress.game.modes.doors.client.DoorBlindnessClient;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 软化原版致盲的纯黑雾：
 * 原版 BLINDNESS 会用 FogRenderer 的「失明雾」把画面彻底涂黑，Doors 模式的致盲只想让玩家处于暗视野，
 * 因此在 Doors 致盲生效时停用效果雾，只保留 DARKNESS 对光照贴图的压暗（场景轮廓仍可见）。
 */
@Mixin(targets = "net.minecraft.client.renderer.FogRenderer$MobEffectFogFunction")
public interface FogRendererMobEffectFogFunctionMixin {

    @Inject(method = "isEnabled", at = @At("HEAD"), cancellable = true, require = 0)
    default void starrailexpress$softenDoorsBlindness(LivingEntity entity, float partialTick,
                                                       CallbackInfoReturnable<Boolean> cir) {
        if (DoorBlindnessClient.isDoorsBlindness(entity)) {
            cir.setReturnValue(false);
        }
    }
}
