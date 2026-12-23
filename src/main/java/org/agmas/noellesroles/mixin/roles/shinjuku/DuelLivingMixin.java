package org.agmas.noellesroles.mixin.roles.shinjuku;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuDuel;
import org.agmas.noellesroles.init.ModEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 全图技能即便未走选人接口，也不能越过结界施加药水控制。 */
@Mixin(LivingEntity.class)
abstract class DuelLivingMixin {
    @Inject(method = "canBeAffected", at = @At("HEAD"), cancellable = true)
    private void shinjuku$filter(MobEffectInstance effect, CallbackInfoReturnable<Boolean> cir) {
        if ((Object)this instanceof ServerPlayer p && ShinjukuDuel.locked(p)
                && !(effect.is(ModEffects.DOMAIN_MARK) && effect.getAmplifier() == 8)
                && !effect.is(MobEffects.NIGHT_VISION)) cir.setReturnValue(false);
    }
}
