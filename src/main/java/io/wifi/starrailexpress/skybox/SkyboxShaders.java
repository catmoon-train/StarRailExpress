package io.wifi.starrailexpress.skybox;

import org.jetbrains.annotations.Nullable;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.compat.IrisHelper;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.minecraft.client.renderer.ShaderInstance;

/**
 * 天空盒 Shader 注册与 Iris 光影兼容调度。
 */
public final class SkyboxShaders {

    @Nullable
    private static ShaderInstance skyboxShader;

    private SkyboxShaders() {
    }

    public static void register() {
        CoreShaderRegistrationCallback.EVENT.register(context -> context.register(
                SRE.id("skybox"),
                DefaultVertexFormat.POSITION_COLOR,
                loaded -> {
                    SkyboxRenderer.releaseSkySphere();
                    skyboxShader = loaded;
                }));
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> SkyboxRenderer.releaseSkySphere());
        ShaderPackSkybox.register();
    }

    /**
     * 开启 Iris 光影包时返回 null：Iris 会接管天空渲染管线，
     * 此时放弃自定义天空盒、保留原版天空，避免出现半黑的天空。
     */
    @Nullable
    public static ShaderInstance getSkyboxShader() {
        if (IrisHelper.isIrisShaderPackInUse()) {
            return null;
        }
        return skyboxShader;
    }
}
