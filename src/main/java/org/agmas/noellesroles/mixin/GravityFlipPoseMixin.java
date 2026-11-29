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
 * 反重力下的蹲下姿态处理。
 *
 * <p>倒立玩家的脚在碰撞箱<b>顶端</b>（贴着天花板），头在底端。原版
 * {@code updatePlayerPose} 按「脚底在下」判定：蹲下后碰撞箱顶端从天花板缩回 0.3 格，
 * 重力再把玩家往上拽，于是松开蹲下键时 {@code STANDING} 已经放不下，玩家就一直保持蹲下。
 *
 * <p>这里在姿态更新入口接管：
 * <ul>
 *     <li>按住蹲下键时保持 {@link Pose#CROUCHING}，并让碰撞箱<b>顶端</b>（脚）不动，
 *     只把底端（头）抬起来，避免钻进天花板；</li>
 *     <li>松开蹲下键时把高度还原成 {@link Pose#STANDING}，同时让顶端继续贴着天花板，
 *     因此能正常站起来。</li>
 * </ul>
 *
 * <p>闸门必须是真实的按键状态（{@code isShiftKeyDown()}），不能用 {@code isCrouching()}：
 * 后者由当前 Pose 派生，一旦被强制成 {@code CROUCHING} 就永远为 true，
 * 会导致原版姿态更新被永久取消，松开键也无法恢复站立。
 */
@Mixin(Player.class)
public abstract class GravityFlipPoseMixin {

    private static final double CLIP_STEP = 0.05D;
    private static final int MAX_CLIP_STEPS = 10;

    @Inject(method = "updatePlayerPose", at = @At("HEAD"), cancellable = true)
    private void noellesroles$updateFlippedCrouchPose(CallbackInfo ci) {
        Player self = (Player) (Object) this;
        if (!GravityFlipEffect.isFlipped(self)) {
            return;
        }
        // 这些姿态由原版优先处理，避免和原版（及其他姿态 mixin）互相打架
        if (self.isSleeping() || self.isInWater() || self.isFallFlying()
                || self.isAutoSpinAttack() || self.isSpectator() || self.isPassenger()) {
            return;
        }

        // 关键：用真实按键状态而不是 isCrouching()，否则强制蹲下后会自锁，松键也回不来
        boolean wantsCrouch = self.isShiftKeyDown() && !self.getAbilities().flying;
        Pose current = self.getPose();

        if (wantsCrouch) {
            if (current == Pose.STANDING && anchorTop(self, true)) {
                // anchorTop 已确认蹲下 AABB 无碰撞，不必再扫描一次
                self.setPose(Pose.CROUCHING);
                ci.cancel();
                return;
            }
            // 连蹲下尺寸都放不下（极窄空间），交给原版决定，避免强塞出穿模姿态
            if (!resolveCrouchClip(self)) {
                return;
            }
            self.setPose(Pose.CROUCHING);
            ci.cancel();
        } else if (current == Pose.CROUCHING) {
            // 松开蹲下键：还原站立高度，顶端保持在天花板处
            if (anchorTop(self, false)) {
                self.setPose(Pose.STANDING);
                ci.cancel();
                return;
            }
            // 下方被挡住站不起来时保持蹲下，但每 tick 都会重试，不会永久卡死
            if (!resolveCrouchClip(self)) {
                return;
            }
            self.setPose(Pose.CROUCHING);
            ci.cancel();
        }
    }

    /**
     * 切换站立/蹲下高度时保持碰撞箱顶端（倒立玩家的脚）不动：
     * 蹲下时整体上移高度差、站立时下移高度差，使 AABB 上沿始终贴着天花板。
     *
     * @return 目标 AABB 无碰撞且已应用位移
     */
    private static boolean anchorTop(Player player, boolean enteringCrouch) {
        EntityDimensions standing = player.getDimensions(Pose.STANDING);
        EntityDimensions crouching = player.getDimensions(Pose.CROUCHING);
        double delta = standing.height() - crouching.height();
        if (delta <= 0.0D) {
            return true;
        }
        double targetY = player.getY() + (enteringCrouch ? delta : -delta);
        EntityDimensions target = enteringCrouch ? crouching : standing;
        if (!isClear(player, player.getX(), targetY, player.getZ(), target)) {
            return false;
        }
        player.setPos(player.getX(), targetY, player.getZ());
        return true;
    }

    /**
     * 已经卡进方块时，沿反重力反方向（世界向下）逐步挪回无碰撞位置；挪不动就不动。
     *
     * @return 当前蹲下 AABB 是否无碰撞
     */
    private static boolean resolveCrouchClip(Player player) {
        EntityDimensions dimensions = player.getDimensions(Pose.CROUCHING);
        double x = player.getX();
        double z = player.getZ();
        double originalY = player.getY();
        if (isClear(player, x, originalY, z, dimensions)) {
            return true;
        }
        for (int i = 1; i <= MAX_CLIP_STEPS; i++) {
            double y = originalY - i * CLIP_STEP;
            if (isClear(player, x, y, z, dimensions)) {
                player.setPos(x, y, z);
                if (player.getDeltaMovement().y > 0.0D) {
                    player.setDeltaMovement(player.getDeltaMovement().multiply(1.0D, 0.0D, 1.0D));
                }
                return true;
            }
        }
        // 向下也放不下（例如脚下还有方块）：保持原位，让原版碰撞继续处理，不靠改姿态脱困。
        return false;
    }

    private static boolean isClear(Player player, double x, double y, double z, EntityDimensions dimensions) {
        double halfWidth = dimensions.width() / 2.0D;
        AABB box = new AABB(
                x - halfWidth, y, z - halfWidth,
                x + halfWidth, y + dimensions.height(), z + halfWidth);
        return player.level().noCollision(player, box);
    }
}
