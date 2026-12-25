package io.wifi.starrailexpress.mixin.client.audio;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.audio.SREClientAudioVolume;
import io.wifi.starrailexpress.client.audio.SREClientAudioVolumeHeader;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.IntConsumer;

/**
 * 在原版「音乐和声音」页面末尾追加 SRE 额外音量分类滑块。
 */
@Environment(EnvType.CLIENT)
@Mixin(SoundOptionsScreen.class)
abstract class SREClientAudioOptionsMixin extends OptionsSubScreen {
    protected SREClientAudioOptionsMixin(Screen parent, Options options, Component title) {
        super(parent, options, title);
    }

    @Inject(method = "addOptions", at = @At("TAIL"))
    private void sre$addAudioVolumeOptions(CallbackInfo ci) {
        SREClientConfig config = SREClientConfig.instance();
        if (config == null) {
            return;
        }
        list.addSmall(new SREClientAudioVolumeHeader(font), null);
        list.addSmall(
                sre$slider("moment", config.momentMusicVolume, v -> config.momentMusicVolume = v),
                sre$slider("role", config.roleMusicVolume, v -> config.roleMusicVolume = v));
        list.addSmall(
                sre$slider("speaker", config.speakerMusicVolume, v -> config.speakerMusicVolume = v),
                sre$slider("map_ambient", config.mapAmbientVolume, v -> config.mapAmbientVolume = v));
        list.addSmall(
                sre$slider("event_ambient", config.eventAmbientVolume, v -> config.eventAmbientVolume = v),
                sre$slider("opening", config.openingMusicVolume, v -> config.openingMusicVolume = v));
    }

    @Unique
    private OptionInstance<Integer> sre$slider(String key, int initial, IntConsumer update) {
        return new OptionInstance<>("options.starrailexpress.audio." + key, OptionInstance.noTooltip(),
                (label, value) -> Component.translatable("options.generic_value", label, value + "%"),
                new OptionInstance.IntRange(0, 100, true), Math.clamp(initial, 0, 100), value -> {
                    update.accept(value);
                    SREClientAudioVolume.markConfigDirty();
                    // 像原版滑块一样立刻生效：不等下一 tick 的 SoundEngine#tickNonPaused（暂停时那一 tick 不会跑）。
                    SREClientAudioVolume.refreshPlayingSounds();
                });
    }
}
