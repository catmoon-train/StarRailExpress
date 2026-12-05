package org.agmas.noellesroles.mixin.client.rival_blades;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.client.RivalBladeRollAnim;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.client.RivalBladesClientState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 「对立双刀」翻滚镜头效果（对齐「回声站」翻滚的思路：相机不整周翻转，避免眩晕）。
 *
 * <p>表现分两部分，都在动作两端归零、结束后自动复位：</p>
 * <ul>
 *   <li><b>翻身失重</b>：镜头先下压再抬起，用 {@link RivalBladeRollAnim#cameraDrop} 驱动；</li>
 *   <li><b>位移方向感</b>：镜头朝翻滚方向轻微甩出，再用一段向另一侧的横移收尾，
 *       近似「翻身带动的晃镜」，不改变 yaw / pitch，因此不影响玩家瞄准与射线判定。</li>
 * </ul>
 *
 * <p>相机 {@code setup} 每帧重建位置与朝向，这里不保存偏移，也不会多帧累积导致漂移。</p>
 */
@Mixin(Camera.class)
public abstract class RivalBladeRollCameraMixin {

    @Shadow
    protected abstract void move(float forward, float up, float sideways);

    @Inject(method = "setup", at = @At("RETURN"))
    private void rivalBlades$rollCamera(BlockGetter area, Entity focusedEntity, boolean thirdPerson,
            boolean inverseView, float partialTick, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || focusedEntity != client.player) {
            return;
        }
        float progress = RivalBladesClientState.rollProgress(focusedEntity.getUUID());
        if (progress < 0.0F) {
            return;
        }
        float curl = RivalBladeRollAnim.curl(progress);
        if (curl <= 0.001F) {
            return;
        }

        Camera camera = (Camera) (Object) this;
        // 前半程朝翻滚方向甩出、后半程收回并略向反方向过冲，形成一次自然的晃镜。
        float swing = RivalBladeRollAnim.cameraTilt(progress);
        Vec3 rollDir = RivalBladesClientState.rollDirection(focusedEntity.getUUID());
        float lateral = 0.0F;
        if (rollDir != null && rollDir.horizontalDistanceSqr() > 1e-6) {
            Vec3 dir = rollDir.normalize();
            // 翻滚方向相对镜头朝向的左右分量：右为 +1，左为 -1。
            float yawRad = (float) Math.toRadians(camera.getYRot());
            Vec3 left = new Vec3(Math.cos(yawRad), 0.0, Math.sin(yawRad));
            lateral = (float) dir.dot(left) * swing * 0.02F;
        }
        // 先下沉，再按翻滚方向横移：都是纯定位偏移，不触碰朝向。
        move(-0.10F * curl, RivalBladeRollAnim.cameraDrop(progress), lateral);
    }
}
