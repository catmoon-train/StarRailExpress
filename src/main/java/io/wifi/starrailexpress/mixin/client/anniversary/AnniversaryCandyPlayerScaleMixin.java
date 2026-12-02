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

package io.wifi.starrailexpress.mixin.client.anniversary;

import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.content.anniversary.AnniversaryCandySyncPayload.PlayerCandyState;
import io.wifi.starrailexpress.content.anniversary.client.AnniversaryCandyClient;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 红色糖果：碰撞箱仅缩小 20%（Attributes.SCALE -> 0.80），
 * 渲染体型在 {@link PlayerRenderer#scale} 中额外缩小至 0.40（总体型缩小 60%）。
 */
@Mixin(PlayerRenderer.class)
public abstract class AnniversaryCandyPlayerScaleMixin {

    @Inject(
            method = "scale(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;F)V",
            at = @At("RETURN"))
    private void sre$anniversaryRedCandyVisualScale(AbstractClientPlayer entity, PoseStack poseStack,
            float partialTick, CallbackInfo ci) {
        PlayerCandyState s = AnniversaryCandyClient.getState(entity.getUUID());
        if (s == null || s.redShrinkProgress() <= 0.001F) {
            return;
        }
        float p = Mth.clamp(s.redShrinkProgress(), 0.0F, 1.0F);
        float targetVisual = 1.0F - 0.60F * p;
        float hitboxScale = 1.0F - 0.20F * p;
        float extraFactor = targetVisual / Math.max(0.1F, hitboxScale);
        poseStack.scale(extraFactor, extraFactor, extraFactor);
    }
}
