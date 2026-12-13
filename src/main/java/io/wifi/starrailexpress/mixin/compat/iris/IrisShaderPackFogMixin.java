package io.wifi.starrailexpress.mixin.compat.iris;

import io.wifi.starrailexpress.client.render.ShaderPackFog;
import io.wifi.starrailexpress.jiangnan.client.JiangnanWorldShaderController;
import io.wifi.starrailexpress.skybox.ShaderPackSkybox;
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
        FlashlightBeamRenderer.render(Minecraft.getInstance().gameRenderer.getMainCamera(),
                state.getGbufferProjection(), state.getGbufferModelView(),
                renderTargets.getDepthTextureNoHand().getTextureId());
        // 顺序很重要：先画雾，再画天空盒。
        //
        // SRE 深度雾会把「深度 = 1（天空）」的像素整片涂成雾色（见 shader_pack_fog.fsh），
        // 如果天空盒先画，就会被这层雾整片盖住 —— 地图天空盒（例如「银河」）在光影下会完全看不见，
        // 而空间站星空因为主城/大厅没有雾所以看不出来。
        //
        // 原版路径里天空盒是在 renderSky 里用自绘球面画的，那个 shader 不吃雾，
        // 所以天空盒永远不会被雾盖住；这里把天空盒放到雾之后画，才能和无光影时表现一致。
        ShaderPackFog.render(state.getGbufferProjection(), state.getGbufferModelView());
        ShaderPackSkybox.render(this, state.getGbufferProjection(), state.getGbufferModelView());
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
