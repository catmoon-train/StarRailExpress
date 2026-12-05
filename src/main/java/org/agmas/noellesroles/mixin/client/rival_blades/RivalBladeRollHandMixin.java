package org.agmas.noellesroles.mixin.client.rival_blades;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.client.RivalBladeRollAnim;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.client.RivalBladesClientState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 第一人称翻滚收手（与「回声站」一致）：只把手往下收，不旋转相机，避免整周翻身造成眩晕。
 */
@Mixin(ItemInHandRenderer.class)
public class RivalBladeRollHandMixin {

    @Inject(method = "renderArmWithItem", at = @At("HEAD"))
    private void rivalBlades$rollHands(AbstractClientPlayer player, float partial, float pitch,
            InteractionHand hand, float swing, ItemStack stack, float equip, PoseStack pose,
            MultiBufferSource buffer, int light, CallbackInfo ci) {
        if (player == null || player != Minecraft.getInstance().player) {
            return;
        }
        float progress = RivalBladesClientState.rollProgress(player.getUUID());
        if (progress < 0.0F) {
            return;
        }
        float curl = RivalBladeRollAnim.handRetract(progress);
        if (curl <= 0.001F) {
            return;
        }
        pose.translate(0.0F, -0.35F * curl, 0.12F * curl);
        pose.mulPose(Axis.XP.rotationDegrees(15.0F * curl));
    }
}
