package io.wifi.starrailexpress.mixin.client.audio;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Map;

/**
 * 暴露 {@link SoundEngine} 的在播音效表与音量计算，供 SRE 音量滑块改动后立刻重刷音量。
 */
@Environment(EnvType.CLIENT)
@Mixin(SoundEngine.class)
public interface SREClientAudioSoundEngineAccessor {
    /** 正在播放的音效 → 通道句柄。 */
    @Accessor("instanceToChannel")
    Map<SoundInstance, ChannelAccess.ChannelHandle> sre$getInstanceToChannel();

    /** 原版音量计算（内部已含 SRE 分类缩放，见 {@code SREClientAudioSoundEngineMixin}）。 */
    @Invoker("calculateVolume")
    float sre$calculateVolume(SoundInstance sound);
}
