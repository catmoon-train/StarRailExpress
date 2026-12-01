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

package org.agmas.noellesroles.mixin.client.roles.manipulator;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pro.fazeclan.river.stupid_express.client.modifier.split_personality.SplitPersonalityControlClient;

/**
 * 零延迟视角预测：在相机计算前直接把控制端本地玩家的实时旋转角度写入被附身主体。
 */
@Mixin(Camera.class)
public class CameraMixin {

    @Inject(method = "setup", at = @At("HEAD"))
    private void noellesroles$predictRemoteCameraLook(
            BlockGetter level,
            Entity newFocusedEntity,
            boolean thirdPerson,
            boolean inverseView,
            float partialTick,
            CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        if (client == null) {
            return;
        }
        LocalPlayer local = client.player;
        if (local == null) {
            return;
        }
        if (newFocusedEntity instanceof Player focused && SplitPersonalityControlClient.isHostControlledByLocal(focused)) {
            focused.setYRot(local.getYRot());
            focused.setYHeadRot(local.getYRot());
            focused.setXRot(local.getXRot());
            focused.yRotO = local.yRotO;
            focused.xRotO = local.xRotO;
        }
    }
}
