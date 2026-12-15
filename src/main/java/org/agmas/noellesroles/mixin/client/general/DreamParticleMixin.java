package org.agmas.noellesroles.mixin.client.general;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import org.agmas.noellesroles.client.dream.DreamParticles;
import org.agmas.noellesroles.client.dream.TrueDreamClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

@Mixin(ParticleEngine.class)
public abstract class DreamParticleMixin {
    @Unique private final Set<Particle> noellesroles$dreamParticles = Collections.newSetFromMap(new WeakHashMap<>());

    @Inject(method = "add(Lnet/minecraft/client/particle/Particle;)V", at = @At("HEAD"))
    private void noellesroles$markParticle(Particle particle, CallbackInfo ci) {
        if (DreamParticles.creating()) noellesroles$dreamParticles.add(particle);
    }

    // 现实粒子继续正常老化，不清空世界粒子池。醒来时反向隐藏梦中尚未消亡的粒子。
    @WrapWithCondition(method = "render", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/particle/Particle;render(Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/client/Camera;F)V"))
    private boolean noellesroles$drawMatchingLayer(Particle particle, VertexConsumer buffer, Camera camera, float delta) {
        return TrueDreamClient.isImmersed() == noellesroles$dreamParticles.contains(particle);
    }
}
