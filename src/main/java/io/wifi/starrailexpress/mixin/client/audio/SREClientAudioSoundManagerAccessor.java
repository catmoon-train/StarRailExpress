package io.wifi.starrailexpress.mixin.client.audio;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 暴露 {@link SoundManager} 内部的 {@link SoundEngine}，供 SRE 音量滑块改动后立刻重刷音量。
 */
@Environment(EnvType.CLIENT)
@Mixin(SoundManager.class)
public interface SREClientAudioSoundManagerAccessor {
    @Accessor("soundEngine")
    SoundEngine sre$getSoundEngine();
}
