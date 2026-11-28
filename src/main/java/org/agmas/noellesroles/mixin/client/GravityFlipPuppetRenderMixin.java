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

package org.agmas.noellesroles.mixin.client;

import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.content.effects.GravityFlipEffect;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 玩家傀儡的反重力倒立渲染。
 *
 * <p>原版钩子 {@code isEntityUpsideDown} 的已有混入只处理 {@link Player}；
 * 这里单独处理由 {@code GravityFlipEntityHandler} 标记的玩家形态实体，
 * 使技能 / 被动 / 愚者会议留下的傀儡与其源玩家一样倒立显示。
 */
@Mixin(LivingEntityRenderer.class)
public abstract class GravityFlipPuppetRenderMixin {

    @Inject(method = "isEntityUpsideDown", at = @At("HEAD"), cancellable = true)
    private static void noellesroles$flipPuppetRendering(LivingEntity entity,
            CallbackInfoReturnable<Boolean> cir) {
        if (!(entity instanceof Player) && GravityFlipEffect.isFlipped(entity)) {
            cir.setReturnValue(true);
        }
    }
}
