/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.wifi.starrailexpress.mixin.client;

import io.wifi.starrailexpress.client.post.PostProcessController;
import io.wifi.starrailexpress.client.post.PostProcessStage;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class MixinGameRenderer {
    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;clear(IZ)V"))
    private void sre$renderWorldDepthPost(DeltaTracker deltaTracker, CallbackInfo ci) {
        @SuppressWarnings("resource")
        GameRenderer renderer = (GameRenderer) (Object) this;
        if (renderer != null && renderer.getMinecraft().level != null) {
            PostProcessController.renderStage(
                    PostProcessStage.WORLD_DEPTH,
                    renderer.getMinecraft(),
                    deltaTracker.getGameTimeDeltaPartialTick(true));
        }
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;bindWrite(Z)V"))
    private void render(DeltaTracker deltaTracker, boolean bl, CallbackInfo ci) {
        @SuppressWarnings("resource")
        GameRenderer renderer = (GameRenderer) (Object) this;
        if (renderer != null && bl && renderer.getMinecraft().level != null) {
            PostProcessController.renderStage(
                    PostProcessStage.AFTER_LEVEL,
                    renderer.getMinecraft(),
                    deltaTracker.getGameTimeDeltaPartialTick(true));
        }
    }

    @Inject(method = "resize(II)V", at = @At("TAIL"))
    private void resize(int pWidth, int pHeight, CallbackInfo ci) {
        PostProcessController.resize(pWidth, pHeight);
    }
}