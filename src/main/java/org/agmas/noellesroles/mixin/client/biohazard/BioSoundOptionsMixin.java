package org.agmas.noellesroles.mixin.client.biohazard;

import io.wifi.starrailexpress.SREClientConfig;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.game.modes.biohazard.client.BioVolumeHeader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.IntConsumer;

@Mixin(SoundOptionsScreen.class)
abstract class BioSoundOptionsMixin extends OptionsSubScreen {
    @Unique private boolean sre$bioVolumeChanged;

    protected BioSoundOptionsMixin(Screen parent, Options options, Component title) {
        super(parent, options, title);
    }

    @Inject(method = "addOptions", at = @At(value = "INVOKE", ordinal = 0, shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/gui/components/OptionsList;addSmall([Lnet/minecraft/client/OptionInstance;)V"))
    private void sre$addBioVolumes(CallbackInfo ci) {
        SREClientConfig config = SREClientConfig.instance();
        list.addSmall(new BioVolumeHeader(font), null);
        list.addSmall(sre$bioSlider("self", config.bioSelfShotVolume, v -> config.bioSelfShotVolume = v),
                sre$bioSlider("others", config.bioOtherShotVolume, v -> config.bioOtherShotVolume = v));
        list.addSmall(sre$bioSlider("hit", config.bioHitVolume, v -> config.bioHitVolume = v),
                sre$bioSlider("hurt", config.bioHurtVolume, v -> config.bioHurtVolume = v));
        list.addBig(sre$bioSlider("handling", config.bioHandlingVolume, v -> config.bioHandlingVolume = v));
    }

    @Unique
    private OptionInstance<Integer> sre$bioSlider(String key, int initial, IntConsumer update) {
        return new OptionInstance<>("options.starrailexpress.bio." + key, OptionInstance.noTooltip(),
                (label, value) -> Component.translatable("options.generic_value", label, value + "%"),
                new OptionInstance.IntRange(0, 100, true), Math.clamp(initial, 0, 100), value -> {
                    update.accept(value);
                    sre$bioVolumeChanged = true;
                });
    }

    @Override
    public void removed() {
        super.removed();
        if (sre$bioVolumeChanged) {
            SREClientConfig.HANDLER.save();
            sre$bioVolumeChanged = false;
        }
    }
}
