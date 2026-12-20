package org.agmas.noellesroles.mixin.roles.southern_cockroach;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.RelativeMovement;
import org.agmas.noellesroles.game.roles.neutral.cockroach.CockroachPounce;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;

/**
 * 南方大蟑螂附着期间，绝不能被宿主的一次传送一起拖到世界另一端。
 *
 * <p>
 * 镜像卡布奇诺咖啡师的 {@code ChinoHeadRideTeleportMixin}：领域（咒术师角斗场、游记放逐、
 * 塔罗会）会把玩家瞬移到两万格外，随后宿主的 {@code positionRider} 会把骑在身上的蟑螂一并
 * 拖过去，领域崩解时人就留在虚空里或被列车碾死。
 *
 * <p>
 * 这里在 {@code teleportTo} 之前松手：只要落点离「另一方」超过
 * {@link CockroachPounce#MAX_ATTACH_DISTANCE} 格，就先把附着解除再让传送生效。
 * 两个入口都要拦：7 参变体（技能 / 领域 / 命令传送，3 参变体也会走到这里）与 5 参的
 * 跨维度变体。{@code onTeleportStarting} 是幂等的，第二个入口命中时已无附着对象，直接返回。
 */
@Mixin(ServerPlayer.class)
public abstract class CockroachTeleportMixin {

    @Inject(method = "teleportTo(Lnet/minecraft/server/level/ServerLevel;DDDLjava/util/Set;FF)Z", at = @At("HEAD"))
    private void noellesroles$releaseCockroachOnFarTeleport(ServerLevel level, double x, double y, double z,
            Set<RelativeMovement> relativeMovements, float yRot, float xRot, CallbackInfoReturnable<Boolean> cir) {
        CockroachPounce.onTeleportStarting((ServerPlayer) (Object) this, x, y, z);
    }

    @Inject(method = "teleportTo(Lnet/minecraft/server/level/ServerLevel;DDDFF)V", at = @At("HEAD"))
    private void noellesroles$releaseCockroachOnFarDimensionTeleport(ServerLevel level, double x, double y, double z,
            float yRot, float xRot, CallbackInfo ci) {
        CockroachPounce.onTeleportStarting((ServerPlayer) (Object) this, x, y, z);
    }
}
