/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package org.agmas.noellesroles.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.compat.IrisHelper;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.minecraft.client.renderer.ShaderInstance;
import org.jetbrains.annotations.Nullable;

public final class FlashlightShaders {
    @Nullable
    private static ShaderInstance beamShader;

    private FlashlightShaders() {
    }

    public static void register() {
        CoreShaderRegistrationCallback.EVENT.register(context -> context.register(
                SRE.id("flashlight_beam"),
                DefaultVertexFormat.POSITION_TEX_COLOR,
                loaded -> beamShader = loaded));
    }

    /**
     * Iris / Oculus / OptiFine 不跑自研 core program。非 null 也不代表光影能画，必须主动降级。
     */
    @Nullable
    public static ShaderInstance beam() {
        if (IrisHelper.isIrisShaderPackInUse() || oculusOrOptifineShaders()) {
            return null;
        }
        return beamShader;
    }

    private static boolean oculusOrOptifineShaders() {
        try {
            Class<?> api = Class.forName("net.coderbot.iris.api.v0.IrisApi");
            Object instance = api.getMethod("getInstance").invoke(null);
            if (Boolean.TRUE.equals(api.getMethod("isShaderPackInUse").invoke(instance))) {
                return true;
            }
        } catch (Throwable ignored) {
        }
        try {
            Class<?> config = Class.forName("net.optifine.Config");
            return Boolean.TRUE.equals(config.getMethod("isShaders").invoke(null));
        } catch (Throwable ignored) {
            return false;
        }
    }
}
