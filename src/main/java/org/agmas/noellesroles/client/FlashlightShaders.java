package org.agmas.noellesroles.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import io.wifi.starrailexpress.SRE;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.minecraft.client.renderer.ShaderInstance;

final class FlashlightShaders {
    private static ShaderInstance beamShader;

    private FlashlightShaders() {}

    static void register() {
        CoreShaderRegistrationCallback.EVENT.register(context -> context.register(
                SRE.id("flashlight_beam"), DefaultVertexFormat.POSITION, loaded -> beamShader = loaded));
    }

    static ShaderInstance beam() {
        return beamShader;
    }
}
