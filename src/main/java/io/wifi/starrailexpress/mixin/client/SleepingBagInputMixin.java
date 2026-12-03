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

import io.wifi.starrailexpress.content.item.SleepingBagManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 躺在睡袋里时屏蔽移动 / 跳跃输入。
 *
 * <p>本地玩家在躺下期间如果还能走进度，服务端会不断把玩家传送回原位，
 * 每次传送都会让身体朝向重新计算一次，表现就是「躺下的人像陀螺一样旋转」。
 * 直接从输入端清零，玩家就完全不动了。
 */
@Mixin(KeyboardInput.class)
public abstract class SleepingBagInputMixin extends Input {

    @Inject(method = "tick", at = @At("TAIL"))
    private void sre$freezeInputWhileLying(boolean slowDown, float slowDownFactor, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null && SleepingBagManager.isLying(client.player)) {
            forwardImpulse = 0.0F;
            leftImpulse = 0.0F;
            jumping = false;
        }
    }
}
