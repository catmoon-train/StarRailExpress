package io.wifi.starrailexpress.mixin.client;

import io.wifi.starrailexpress.station.client.StationAtmosphereClient;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 在空间站附近时，向夜空无缝叠加深空星海、银河星云与流星 Shader 天幕。
 */
@Mixin(LevelRenderer.class)
public abstract class StationSkyMixin {

    @Inject(method = "renderSky", at = @At("TAIL"))
    private void sre$renderStationStarfieldSky(Matrix4f modelView, Matrix4f projection, float partialTick,
                                               Camera camera, boolean foggy, Runnable fogSetup, CallbackInfo ci) {
        StationAtmosphereClient.renderStarfieldSky(modelView, partialTick);
    }
}
