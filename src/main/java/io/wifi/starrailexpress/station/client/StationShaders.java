package io.wifi.starrailexpress.station.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.compat.IrisHelper;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.minecraft.client.renderer.ShaderInstance;
import org.jetbrains.annotations.Nullable;

/**
 * 空间站科幻全息 Shader 与深空星空天幕 Shader 注册及 Iris 光影兼容调度。
 */
public final class StationShaders {

    @Nullable
    private static ShaderInstance hologramShader;
    @Nullable
    private static ShaderInstance skyShader;

    private StationShaders() {
    }

    public static void register() {
        CoreShaderRegistrationCallback.EVENT.register(context -> {
            context.register(
                    SRE.id("station_hologram"),
                    DefaultVertexFormat.POSITION_TEX_COLOR,
                    loaded -> hologramShader = loaded
            );
            context.register(
                    SRE.id("station_sky"),
                    DefaultVertexFormat.POSITION_COLOR,
                    loaded -> skyShader = loaded
            );
        });
    }

    /**
     * 当开启 Iris 光影包时主动返回 null，切换至 Iris 安全的 MAIN_TARGET 降级管线。
     */
    @Nullable
    public static ShaderInstance getHologramShader() {
        if (IrisHelper.isIrisShaderPackInUse()) {
            return null;
        }
        return hologramShader;
    }

    /**
     * 当开启 Iris 光影包时返回 null，避免覆盖光影天幕管线。
     */
    @Nullable
    public static ShaderInstance getSkyShader() {
        if (IrisHelper.isIrisShaderPackInUse()) {
            return null;
        }
        return skyShader;
    }
}
