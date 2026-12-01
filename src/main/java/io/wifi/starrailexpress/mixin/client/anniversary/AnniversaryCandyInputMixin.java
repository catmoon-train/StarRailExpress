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

import io.wifi.starrailexpress.content.anniversary.client.AnniversaryCandyClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 黄色糖果：保持一直冲刺；蓝色糖果：方向键全部颠倒。
 */
@Mixin(KeyboardInput.class)
public abstract class AnniversaryCandyInputMixin {

    @Inject(method = "tick", at = @At("TAIL"))
    private void sre$anniversaryCandyInput(boolean isSneaking, float sneakSpeed, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) {
            return;
        }
        Input self = (Input) (Object) this;

        if (AnniversaryCandyClient.hasBlueInvertedControls(mc.player)) {
            boolean oldUp = self.up;
            boolean oldDown = self.down;
            boolean oldLeft = self.left;
            boolean oldRight = self.right;
            self.up = oldDown;
            self.down = oldUp;
            self.left = oldRight;
            self.right = oldLeft;
            self.forwardImpulse = -self.forwardImpulse;
            self.leftImpulse = -self.leftImpulse;
        }

        if (AnniversaryCandyClient.hasYellowForcedSprint(mc.player)) {
            if (!AnniversaryCandyClient.hasBlueInvertedControls(mc.player)) {
                self.up = true;
                self.down = false;
                self.forwardImpulse = isSneaking ? sneakSpeed : 1.0F;
            }
            mc.player.setSprinting(true);
        }
    }
}
