package io.wifi.starrailexpress.mixin.client.audio;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.wifi.starrailexpress.client.audio.SREClientAudioVolume;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 在原版声音分类音量限幅之后，再按 SRE 客户端额外音量分类缩放。
 */
@Environment(EnvType.CLIENT)
@Mixin(SoundEngine.class)
abstract class SREClientAudioSoundEngineMixin {
    // 首次播放和分类音量刷新都在原版限幅之后缩放，避免高音量音效重新饱和。
    @ModifyExpressionValue(method = {"play", "calculateVolume(Lnet/minecraft/client/resources/sounds/SoundInstance;)F"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/sounds/SoundEngine;calculateVolume(FLnet/minecraft/sounds/SoundSource;)F"), require = 2)
    private float sre$adjustClientAudioVolume(float volume, SoundInstance sound) {
        return SREClientAudioVolume.adjust(volume, sound);
    }
}
