package org.agmas.noellesroles.mixin.vehicle;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemCooldowns;
import org.agmas.noellesroles.vehicle.VehicleCombat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 冷却写入的唯一转发点：枪械与刀命中载具后，写入的冷却时长统一在这里缩短为三分之一。
 * 是否缩短、缩短多少全部由 {@link VehicleCombat#applyCooldownScale} 决定。
 */
@Mixin(ItemCooldowns.class)
public class VehicleCooldownMixin {
    @Inject(method = "addCooldown(Lnet/minecraft/world/item/Item;I)V", at = @At("HEAD"), cancellable = true)
    private void sre$scaleVehicleCooldown(Item item, int ticks, CallbackInfo ci) {
        ItemCooldowns cooldowns = (ItemCooldowns) (Object) this;
        int scaled = VehicleCombat.applyCooldownScale(cooldowns, item, ticks);
        if (scaled != ticks) {
            ci.cancel();
            cooldowns.addCooldown(item, scaled);
        }
    }
}
