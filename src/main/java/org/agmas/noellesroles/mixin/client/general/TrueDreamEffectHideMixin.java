package org.agmas.noellesroles.mixin.client.general;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import org.agmas.noellesroles.init.ModEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.ArrayList;
import java.util.Collection;

@Mixin(EffectRenderingInventoryScreen.class)
public abstract class TrueDreamEffectHideMixin {

    @WrapOperation(method = "renderEffects",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/player/LocalPlayer;getActiveEffects()Ljava/util/Collection;"))
    private Collection<MobEffectInstance> noellesroles$hideTrueDreamFromInventory(
            LocalPlayer instance, Operation<Collection<MobEffectInstance>> original) {
        Collection<MobEffectInstance> active = original.call(instance);
        if (active.isEmpty()) {
            return active;
        }
        Collection<MobEffectInstance> filtered = new ArrayList<>(active.size());
        for (MobEffectInstance inst : active) {
            if (!inst.is(ModEffects.TRUE_DREAM)) {
                filtered.add(inst);
            }
        }
        return filtered;
    }
}
