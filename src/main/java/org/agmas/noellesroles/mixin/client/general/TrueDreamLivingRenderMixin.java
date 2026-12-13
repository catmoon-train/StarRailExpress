package org.agmas.noellesroles.mixin.client.general;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.client.dream.DreamActor;
import org.agmas.noellesroles.client.dream.TrueDreamClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntityRenderer.class)
public class TrueDreamLivingRenderMixin {
    @WrapOperation(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"))
    private void noellesroles$fadeDreamActor(EntityModel<?> model, PoseStack stack, VertexConsumer vertices,
            int light, int overlay, int color, Operation<Void> original,
            @Local(argsOnly = true) LivingEntity entity, @Local(argsOnly = true, ordinal = 1) float partialTick) {
        if (entity instanceof DreamActor actor) {
            int alpha = Math.round((color >>> 24) * actor.opacity(partialTick));
            color = (color & 0xFFFFFF) | (alpha << 24);
        }
        original.call(model, stack, vertices, light, overlay, color);
    }


    @Inject(method = "shouldShowName", at = @At("HEAD"), cancellable = true)
    private void noellesroles$hideRealNameInDream(LivingEntity entity, CallbackInfoReturnable<Boolean> cir) {
        if (!TrueDreamClient.isImmersed()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (entity instanceof Player && entity != mc.player && !(entity instanceof DreamActor)) {
            cir.setReturnValue(false);
        }
    }

    // 梦境只同步睡姿，不设置原版睡眠点。补上原版渲染时从枕头到脚的偏移。
    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", shift = At.Shift.AFTER, ordinal = 0))
    private void noellesroles$alignDreamBody(LivingEntity entity, float yaw, float partialTick,
                                             PoseStack stack, MultiBufferSource buffer, int light, CallbackInfo ci) {
        if (!(entity instanceof Player player) || player.getBedOrientation() != null
                || TrueDreamClient.getLyingYaw(player.getUUID()) == null) return;
        var state = player.level().getBlockState(player.blockPosition());
        if (state.getBlock() instanceof net.minecraft.world.level.block.BedBlock) {
            var facing = state.getValue(net.minecraft.world.level.block.BedBlock.FACING);
            float offset = player.getEyeHeight(net.minecraft.world.entity.Pose.STANDING) - 0.1F;
            stack.translate(-facing.getStepX() * offset, 0, -facing.getStepZ() * offset);
        } else {
            stack.translate(0, 0.125, 0);
        }
    }

    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), cancellable = true)
    private void noellesroles$manageDreamPlayers(LivingEntity entity, float entityYaw, float partialTick,
                                                 PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                                                 CallbackInfo ci) {
        if (!(entity instanceof Player player)) {
            return;
        }
        Float lockedYaw = TrueDreamClient.getLyingYaw(player.getUUID());
        if (lockedYaw != null) {
            player.setYBodyRot(lockedYaw);
            player.yBodyRotO = lockedYaw;
            player.setYHeadRot(lockedYaw);
            player.yHeadRotO = lockedYaw;
        }
        if (TrueDreamClient.isImmersed()) {
            Minecraft mc = Minecraft.getInstance();
            if (player != mc.player && !(player instanceof DreamActor)) {
                ci.cancel();
            }
        }
    }
}
