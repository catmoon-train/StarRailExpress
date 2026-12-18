package org.agmas.noellesroles.mixin.roles.spirit_walker;

import io.wifi.starrailexpress.api.data.RoleData;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.role_data.innocence.SpiritWalkerRoleData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 灵界行者灵魂离体的「穿墙」。
 *
 * <p>
 * 原版 {@code Player.tick()} 每 tick 都会把 {@code noPhysics} 重置为 {@code isSpectator()}，
 * 因此在 tick 里写下的 {@code noPhysics = true} 在真正移动之前就被抹掉了。
 * 这里和「公路滚筒」同一套做法：在 {@code Player.aiStep}（移动 / {@code travel} 之前）重新打开无碰撞。
 * 双端都生效：客户端本地预测可以穿过墙体，服务端的玩家实体也保持同样的碰撞状态。
 * </p>
 */
@Mixin(Player.class)
public abstract class SpiritWalkerPhysicsMixin {

    @Inject(method = "aiStep", at = @At("HEAD"))
    private void noellesroles$spiritWalkerNoPhysics(CallbackInfo ci) {
        Player player = (Player) (Object) this;
        SpiritWalkerRoleData data = RoleData.getNullable(SpiritWalkerRoleData.class, player);
        if (data != null && data.isSoulOut()) {
            player.noPhysics = true;
            player.fallDistance = 0.0F;
            // 无碰撞时 Entity.move 不会更新 onGround，离体时站在地上会让 onGround 一直停在 true；
            // 原版 LocalPlayer.aiStep 末尾「onGround && flying → 关掉飞行」会每 tick 把飞行关掉
            // （服务器又开回来），表现为一直自然下落 + 视野（飞行 FOV）反复伸缩。这里直接判为悬空。
            player.setOnGround(false);
            // 灵魂态始终飞行：抵消双击空格切换飞行 / 离体瞬间 OnGround 带来的关闭。
            player.getAbilities().mayfly = true;
            player.getAbilities().flying = true;
        }
    }
}
