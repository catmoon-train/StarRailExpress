package org.agmas.noellesroles.mixin.client.rival_blades;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.client.RivalBladesClientState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 对立双刃的「战袍披风」与原版皮肤披风不能同时出现。
 *
 * <p>成为对立双刃后，玩家外观上应该只有那条随速度飘扬的战袍披风；
 * 原版 {@link CapeLayer} 仍会无条件去画皮肤里的披风贴图，于是会出现
 * 「一件外观叠成两层披风」。这里在原版披风层真正提交渲染之前直接拦掉，
 * 只针对已经在同步表里登记为「披战袍」的玩家，其他玩家一律放行。</p>
 *
 * <p>判定复用 {@link RivalBladesClientState#shouldRenderRivalCloak}，
 * 与本模组自绘披风层的开关是同一份数据，因此两者天然互斥，不会出现两边都不画或都画的情况。</p>
 */
@Mixin(CapeLayer.class)
public class CapeLayerRivalBladeMixin {

    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V"))
    private void rivalBlades$hideVanillaCape(PoseStack poseStack, Operation<Void> original,
            PoseStack poseStackArg, MultiBufferSource bufferSource, int packedLight,
            AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
            float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (RivalBladesClientState.shouldRenderRivalCloak(player.getUUID())) {
            return;
        }
        original.call(poseStack);
    }
}
