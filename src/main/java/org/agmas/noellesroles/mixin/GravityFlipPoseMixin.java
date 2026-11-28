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

package org.agmas.noellesroles.mixin;

import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import org.agmas.noellesroles.content.effects.GravityFlipEffect;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 反重力下按住蹲下时保持蹲下姿态，并阻止碰撞箱钻进天花板。
 *
 * <p>倒立玩家的脚在碰撞箱<b>顶端</b>（贴着天花板），头在底端。原版
 * {@code updatePlayerPose} 按「脚底在下」判定：蹲下后碰撞箱顶端从天花板缩回 0.3 格，
 * 重力再把玩家往上拽，反复判定后 {@code STANDING} / {@code CROUCHING} 都不放得下，
 * 最终退化成 {@link Pose#SWIMMING}（趴下），看起来就像一直往自己下方的方块里钻。
 *
 * <p>这里在姿态更新入口接管：倒立且按住蹲下时<b>始终保持 {@link Pose#CROUCHING}</b>
 *（{@code isCrouching()} 因此继续为 true），并在应用蹲下尺寸前做一次有界的脱困检查——
 * 若当前碰撞箱已经卡进方块，就沿反重力方向往回挪直到无碰撞，挪不动则保持原位，
 * 绝不靠切到趴下姿态来「钻出去」。
 */
@Mixin(Player.class)
public abstract class GravityFlipPoseMixin {

    private static final double CLIP_STEP = 0.05D;
    private static final int MAX_CLIP_STEPS = 10;

    @Inject(method = "updatePlayerPose", at = @At("HEAD"), cancellable = true)
    private void noellesroles$keepCrouchPoseWhileFlipped(CallbackInfo ci) {
        Player self = (Player) (Object) this;
        if (!GravityFlipEffect.isFlipped(self) || !self.isCrouching()
                || self.isSleeping() || self.isInWater()) {
            return;
        }
        resolveCrouchClip(self);
        self.setPose(Pose.CROUCHING);
        ci.cancel();
    }

    /** 已经卡进方块时，沿反重力反方向（世界向下）逐步挪回无碰撞位置；挪不动就不动。 */
    private static void resolveCrouchClip(Player player) {
        EntityDimensions dimensions = player.getDimensions(Pose.CROUCHING);
        double x = player.getX();
        double z = player.getZ();
        double originalY = player.getY();
        if (isClear(player, x, originalY, z, dimensions)) {
            return;
        }
        for (int i = 1; i <= MAX_CLIP_STEPS; i++) {
            double y = originalY - i * CLIP_STEP;
            if (isClear(player, x, y, z, dimensions)) {
                player.setPos(x, y, z);
                if (player.getDeltaMovement().y > 0.0D) {
                    player.setDeltaMovement(player.getDeltaMovement().multiply(1.0D, 0.0D, 1.0D));
                }
                return;
            }
        }
        // 向下也放不下（例如脚下还有方块）：保持原位，让原版碰撞继续处理，不靠改姿态脱困。
    }

    private static boolean isClear(Player player, double x, double y, double z, EntityDimensions dimensions) {
        double halfWidth = dimensions.width() / 2.0D;
        AABB box = new AABB(
                x - halfWidth, y, z - halfWidth,
                x + halfWidth, y + dimensions.height(), z + halfWidth);
        return player.level().noCollision(player, box);
    }
}
