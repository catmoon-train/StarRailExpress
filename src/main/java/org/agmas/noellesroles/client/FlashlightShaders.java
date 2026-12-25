package org.agmas.noellesroles.client;

import io.wifi.starrailexpress.client.post.ShaderRegistry;
import net.minecraft.client.renderer.ShaderInstance;

final class FlashlightShaders {
    private static ShaderInstance beamShader;

    private FlashlightShaders() {}

    static void register() {
        ShaderRegistry.Core.FLASHLIGHT_BEAM.bind(loaded -> beamShader = loaded);
    }

    static ShaderInstance beam() {
        return beamShader;
    }
}
