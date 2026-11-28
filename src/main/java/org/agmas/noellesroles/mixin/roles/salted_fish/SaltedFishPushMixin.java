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

package org.agmas.noellesroles.mixin.roles.salted_fish;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.role_data.innocence.SaltedFishRoleData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 咸鱼「晒咸鱼」期间本体不可被其他实体推挤，也不推挤其他实体，
 * 避免路过玩家把隐身本体（及每 tick 跟随本体的假尸体）推着移动。
 */
@Mixin(LivingEntity.class)
public abstract class SaltedFishPushMixin {
    @Inject(method = "isPushable", at = @At("HEAD"), cancellable = true)
    private void noellesroles$saltedFishNotPushable(CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof Player player && SaltedFishRoleData.isCorpseForm(player)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "doPush", at = @At("HEAD"), cancellable = true)
    private void noellesroles$saltedFishNoDoPush(Entity entity, CallbackInfo ci) {
        if ((Object) this instanceof Player player && SaltedFishRoleData.isCorpseForm(player)) {
            ci.cancel();
        }
    }
}
