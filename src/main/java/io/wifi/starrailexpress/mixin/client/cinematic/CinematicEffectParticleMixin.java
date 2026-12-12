package io.wifi.starrailexpress.mixin.client.cinematic;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.wifi.starrailexpress.client.cinematic.CinematicFeelClient;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
public abstract class CinematicEffectParticleMixin {

    @WrapOperation(method = "tickEffects", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
    private void sre$suppressVanillaEffectSwirls(Level instance, ParticleOptions particle,
            double x, double y, double z, double xd, double yd, double zd, Operation<Void> original) {
        if (instance.isClientSide && CinematicFeelClient.isEnabled()) {
            return;
        }
        original.call(instance, particle, x, y, z, xd, yd, zd);
    }
}
