package io.wifi.starrailexpress.mixin.compat.iris;

import io.wifi.starrailexpress.client.render.ShaderPackFog;
import io.wifi.starrailexpress.jiangnan.client.JiangnanWorldShaderController;
import io.wifi.starrailexpress.skybox.ShaderPackSkybox;
import io.wifi.starrailexpress.skybox.SkyboxRenderer;
import net.irisshaders.iris.uniforms.CapturedRenderingState;
import net.irisshaders.iris.targets.RenderTargets;
import net.minecraft.client.Minecraft;
import org.agmas.noellesroles.client.FlashlightBeamRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 光影完成调色、泛光等世界合成后再补雾与天空盒，避免包内自定义天空/雾覆盖 SRE 效果。 */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.pipeline.IrisRenderingPipeline", remap = false)
public abstract class IrisShaderPackFogMixin {
    @Shadow @Final private RenderTargets renderTargets;

    @Inject(method = "beginLevelRendering", at = @At("HEAD"))
    private void sre$resetFog(CallbackInfo ci) {
        ShaderPackFog.beginFrame();
    }

    @Inject(method = "finalizeLevelRendering", at = @At("RETURN"))
    private void sre$applyFog(CallbackInfo ci) {
        var state = CapturedRenderingState.INSTANCE;
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        FlashlightBeamRenderer.render(camera,
                state.getGbufferProjection(), state.getGbufferModelView(),
                renderTargets.getDepthTextureNoHand().getTextureId());
        // 普通地图雾保留天空盒；失明、黑暗时让补雾遮住天空，不再叠画星空。
        ShaderPackFog.render(state.getGbufferProjection(), state.getGbufferModelView());
        if (!SkyboxRenderer.isSkyBlockedByEffects(camera)) {
            ShaderPackSkybox.render(this, state.getGbufferProjection(), state.getGbufferModelView());
        }
        JiangnanWorldShaderController.INSTANCE.renderIrisComposite(
                state.getGbufferProjection(), renderTargets.getDepthTextureNoHand().getTextureId());
    }

    @Inject(method = "destroy", at = @At("HEAD"))
    private void sre$releaseFog(CallbackInfo ci) {
        ShaderPackSkybox.destroy();
        ShaderPackFog.destroy();
        JiangnanWorldShaderController.INSTANCE.releaseIrisTargets();
    }
}
