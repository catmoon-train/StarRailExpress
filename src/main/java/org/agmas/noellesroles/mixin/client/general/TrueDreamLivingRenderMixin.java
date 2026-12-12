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
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntityRenderer.class)
public class TrueDreamLivingRenderMixin {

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
