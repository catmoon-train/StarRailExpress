package org.agmas.noellesroles.mixin.roles.odm_scout;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.role.vigilante.OdmScoutRole;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 疯魔模式期间微型调查兵无实体推挤碰撞，避免穿行连招时被目标顶住。 */
@Mixin(LivingEntity.class)
public abstract class OdmScoutCollisionMixin {

    @Inject(method = "isPushable", at = @At("HEAD"), cancellable = true)
    private void odmScout$psychoNotPushable(CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof Player player && OdmScoutRole.isPsychoActive(player)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "doPush", at = @At("HEAD"), cancellable = true)
    private void odmScout$psychoNoPush(Entity entity, CallbackInfo ci) {
        if (((Object) this instanceof Player self && OdmScoutRole.isPsychoActive(self))
                || (entity instanceof Player other && OdmScoutRole.isPsychoActive(other))) {
            ci.cancel();
        }
    }
}
