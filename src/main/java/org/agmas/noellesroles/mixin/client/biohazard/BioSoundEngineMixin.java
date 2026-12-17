package org.agmas.noellesroles.mixin.client.biohazard;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.agmas.noellesroles.game.modes.biohazard.client.BioSoundVolume;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SoundEngine.class)
abstract class BioSoundEngineMixin {
    // 首次播放和分类音量刷新都在原版限幅之后缩放，避免破盾声再次饱和。
    @ModifyExpressionValue(method = {"play", "calculateVolume(Lnet/minecraft/client/resources/sounds/SoundInstance;)F"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/sounds/SoundEngine;calculateVolume(FLnet/minecraft/sounds/SoundSource;)F"),
            require = 2)
    private float sre$adjustBioHurt(float volume, SoundInstance sound) {
        return BioSoundVolume.adjustHurt(volume, sound);
    }
}
