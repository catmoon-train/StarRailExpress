package io.wifi.starrailexpress.mixin.client.skybox;

import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import io.wifi.starrailexpress.skybox.SkyboxRenderer;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;

/**
 * 用地图配置指定的天空盒替换原版天空。
 *
 * <p>只有地图配置里「启用天空盒」为真、且选中了具体类型时才会接管；
 * 否则原版天空（太阳、月亮、星星）照常绘制。
 *
 * <p>priority 取 900，低于结算演出的 {@code SettlementLevelMixin}（2500）：
 * 结算时结算 Mixin 先取消渲染，本 Mixin 随后通过 {@code isCancelled()} 自动让位。
 */
@Mixin(value = LevelRenderer.class, priority = 900)
public abstract class SkyboxMixin {

    @Inject(method = "renderSky", at = @At("HEAD"), cancellable = true)
    private void sre$renderSkybox(Matrix4f modelView, Matrix4f projection, float partialTick, Camera camera,
            boolean thickFog, Runnable fogSetup, CallbackInfo ci) {
        if (ci.isCancelled()) {
            // 已经被别的 Mixin 取消（例如结算演出），不要再画天空盒
            return;
        }
        // 失明或黑暗时交给原版：它仍会设置雾，但不会绘制天空。
        if (!SkyboxRenderer.isActive() || SkyboxRenderer.isSkyBlockedByEffects(camera)) {
            return;
        }
        // 原版 renderSky 的第一条指令就是 fogCallback.run()（设置天空雾）。
        // 我们取消整个原版方法，所以必须在这里补上，否则天空雾会丢失。
        fogSetup.run();
        if (SkyboxRenderer.render(modelView, projection, camera, partialTick)) {
            ci.cancel();
        }
    }
}
