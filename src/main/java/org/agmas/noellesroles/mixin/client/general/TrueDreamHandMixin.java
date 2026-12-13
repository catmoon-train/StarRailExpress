package org.agmas.noellesroles.mixin.client.general;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.agmas.noellesroles.client.dream.TrueDreamClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 只让手部通道跟随梦中的第一人称，不改变本体睡姿、F1 或旁观判定。 */
@Mixin(GameRenderer.class)
public abstract class TrueDreamHandMixin {
    private static boolean noellesroles$dreamView() {
        Minecraft mc = Minecraft.getInstance();
        return TrueDreamClient.isImmersed() && mc.player != null && mc.getCameraEntity() == mc.player;
    }

    @ModifyExpressionValue(method = "renderItemInHand", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;isSleeping()Z"))
    private boolean noellesroles$awakeHands(boolean sleeping) {
        return sleeping && !noellesroles$dreamView();
    }

    @ModifyExpressionValue(method = "renderItemInHand", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/CameraType;isFirstPerson()Z"))
    private boolean noellesroles$firstPersonHands(boolean firstPerson) {
        return firstPerson || noellesroles$dreamView();
    }

    @ModifyExpressionValue(method = "renderItemInHand", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;getPlayerMode()Lnet/minecraft/world/level/GameType;"))
    private net.minecraft.world.level.GameType noellesroles$loopHands(net.minecraft.world.level.GameType mode) {
        return TrueDreamClient.isPermanentDream() && noellesroles$dreamView()
                ? net.minecraft.world.level.GameType.ADVENTURE : mode;
    }

    @WrapOperation(method = "renderItemInHand", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lnet/minecraft/client/player/LocalPlayer;I)V"))
    private void noellesroles$walkHands(ItemInHandRenderer renderer, float partial, PoseStack pose,
            MultiBufferSource.BufferSource buffers, LocalPlayer player, int light, Operation<Void> original) {
        if (!noellesroles$dreamView()) {
            original.call(renderer, partial, pose, buffers, player, light);
            return;
        }
        pose.pushPose();
        try {
            TrueDreamClient.applyHandSway(pose, partial);
            BlockPos eye = BlockPos.containing(TrueDreamClient.getCameraPos(partial));
            int localLight = LevelRenderer.getLightColor(player.level(), eye);
            original.call(renderer, partial, pose, buffers, player, localLight);
        } finally {
            pose.popPose();
        }
    }
}
