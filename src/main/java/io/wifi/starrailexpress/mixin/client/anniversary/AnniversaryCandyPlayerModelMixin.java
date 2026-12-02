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

import io.wifi.starrailexpress.content.anniversary.AnniversaryCandySyncPayload.PlayerCandyState;
import io.wifi.starrailexpress.content.anniversary.client.AnniversaryCandyClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 紫色糖果：在其他玩家视野内，双手举起保持直升机姿态。
 */
@Mixin(PlayerModel.class)
public abstract class AnniversaryCandyPlayerModelMixin {

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void sre$purpleHelicopterArms(LivingEntity entity, float limbSwing, float limbSwingAmount,
            float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo ci) {
        if (!(entity instanceof Player player)) {
            return;
        }
        PlayerCandyState s = AnniversaryCandyClient.getState(player.getUUID());
        if (s == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        boolean isSelf = mc != null && player == mc.player;
        boolean raiseArms = s.pinkSpiralTicks() > 0 || (!isSelf && s.purpleHeliTicks() > 0);
        if (raiseArms) {
            PlayerModel<?> model = (PlayerModel<?>) (Object) this;
            model.rightArm.xRot = -(float) Math.PI * 0.92F;
            model.leftArm.xRot = -(float) Math.PI * 0.92F;
            model.rightArm.zRot = 0.26F;
            model.leftArm.zRot = -0.26F;
            model.rightSleeve.copyFrom(model.rightArm);
            model.leftSleeve.copyFrom(model.leftArm);
        }
    }
}
