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

package org.agmas.noellesroles.mixin.effects;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.init.ModEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 「禁止跳跃」药水效果：持有该效果时无法起跳。
 *
 * <p>
 * 客户端按键侧由 {@code MobEffectKeyMixin} 静默跳跃键，这里再拦一次
 * {@code LivingEntity#jumpFromGround}，覆盖服务端校验以及跳跃键之外（脚本、载具、
 * 其它模组）触发的起跳。
 */
@Mixin(LivingEntity.class)
public abstract class NoJumpEffectMixin {

    @Inject(method = "jumpFromGround", at = @At("HEAD"), cancellable = true)
    private void noellesroles$blockJump(CallbackInfo ci) {
        if ((Object) this instanceof Player player && player.hasEffect(ModEffects.NO_JUMP)) {
            ci.cancel();
        }
    }
}
