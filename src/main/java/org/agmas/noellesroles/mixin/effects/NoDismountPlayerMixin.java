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

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.init.ModEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 「无法下车」药水效果：持有该效果时，潜行键不再触发下车。
 *
 * <p>
 * 原版 {@code Player#rideTick} 只在服务端读取 {@code wantsToStopRiding()}（默认等于潜行键状态）
 * 来决定是否 {@code stopRiding()}，因此统一在这里把返回值压成 false，
 * 既覆盖警车这类自定义载具，也覆盖马匹、矿车等所有原版骑乘。
 */
@Mixin(Player.class)
public abstract class NoDismountPlayerMixin {

    @ModifyReturnValue(method = "wantsToStopRiding", at = @At("RETURN"))
    private boolean noellesroles$blockShiftDismount(boolean original) {
        if (!original) {
            return false;
        }
        final Player self = (Player) (Object) this;
        return !self.hasEffect(ModEffects.NO_DISMOUNT);
    }
}
