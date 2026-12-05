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
 * <p>倒立玩家的「脚」在碰撞箱<b>顶端</b>（贴着天花板），头在底端。这里要维持一条
 * 不变量：<b>姿态切换时碰撞箱顶端（脚）绝不移动</b>。
 *
 * <p>实现方式：切换姿态必然改变碰撞箱高度（站立 1.8 → 蹲下 1.5），因此要把实体
 * 整体位移「身高差」，让碰撞箱顶端原地不动：
 * <ul>
 *     <li>站立 → 蹲下：实体上移身高差（脚仍贴天花板），底端（头）抬高同样的距离；</li>
 *     <li>蹲下 → 站立：实体下移身高差（脚仍贴天花板），底端（头）重新垂下来。</li>
 * </ul>
 *
 * <p>模型倒立的渲染支点取自碰撞箱高度（见 {@code LivingEntityRendererMixin}），
 * 也就是说<b>模型脚部 = 碰撞箱顶端</b>。所以只要碰撞箱顶端不动，模型脚部就不动；
 * 反过来，一旦碰撞箱「自己」变矮而实体没跟着动，脚就会离开天花板、整块模型往下掉
 * （站立→蹲下掉 0.3 格，若退化成 {@link Pose#SWIMMING} 趴下姿态则一次掉 1.2 格，
 * 看上去像整个人坠下去）。因此这里<b>绝不让碰撞箱自己缩短</b>：放不下时保持原姿态，
 * 而不是交给原版重新判定。
 *
 * <p>闸门必须是真实的按键状态（{@code isShiftKeyDown()}），不能用 {@code isCrouching()}：
 * 后者由当前 Pose 派生，一旦被强制成 {@code CROUCHING} 就永远为 true，
 * 会导致原版姿态更新被永久取消，松开键也无法恢复站立。
 */
@Mixin(Player.class)
public abstract class GravityFlipPoseMixin {

    /** 脱困时的最小步长（格）。 */
    private static final double CLIP_STEP = 0.05D;
    /** 脱困时最多尝试的步数。 */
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
            if (current != Pose.CROUCHING) {
                // 站立 → 蹲下：实体上移身高差，碰撞箱顶端（脚）留在天花板
                if (anchorTop(self, Pose.CROUCHING)) {
                    self.setPose(Pose.CROUCHING);
                }
                // 目标位置放不下就保持原姿态并取消原版更新：
                // 绝不能让碰撞箱自己缩短，否则脚会离开天花板（最多掉 1.2 格）。
                ci.cancel();
                return;
            }
            // 已经在蹲下：只在卡进方块时脱困（脱困方向见 resolveCrouchClip）
            if (!resolveCrouchClip(self)) {
                ci.cancel();
                return;
            }
            self.setPose(Pose.CROUCHING);
            ci.cancel();
            return;
        }

        if (current == Pose.CROUCHING) {
            // 松开蹲下键：高度还原成站立，顶端继续贴着天花板
            if (anchorTop(self, Pose.STANDING)) {
                self.setPose(Pose.STANDING);
            } else {
                // 下方被挡住站不起来时保持蹲下，但每 tick 都会重试，不会永久卡死
                self.setPose(Pose.CROUCHING);
            }
            ci.cancel();
        }
    }

    /**
     * 切换到目标姿态时保持碰撞箱顶端（倒立玩家的脚）不动：
     * 实体位移与身高差同步，使 AABB 上沿始终贴着天花板。
     *
     * @param targetPose 要切换到的姿态
     * @return 目标 AABB 无碰撞且已应用位移
     */
    private static boolean anchorTop(Player player, Pose targetPose) {
        EntityDimensions current = player.getDimensions(player.getPose());
        EntityDimensions target = player.getDimensions(targetPose);
        double delta = current.height() - target.height();
        if (Math.abs(delta) < 1.0E-6D) {
            return true;
        }
        double targetY = player.getY() + delta;
        if (!isClear(player, player.getX(), targetY, player.getZ(), target)) {
            return false;
        }
        player.setPos(player.getX(), targetY, player.getZ());
        return true;
    }

    /**
     * 已经卡进方块时，沿反重力反方向（世界向下）逐步挪回无碰撞位置；挪不动就不动。
     *
     * <p>这里只处理「已经卡住」的极端情况：此时碰撞箱顶端本来就已经离开天花板，
     * 挪动只是脱困，交给原版碰撞继续处理。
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
