package org.agmas.noellesroles.mixin.client.rival_blades;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.agmas.noellesroles.content.item.RivalLongbladeItem;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.client.RivalBladesClientState;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.packet.RivalBladeClashInputC2SPacket;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 拼刀 AB 角力期间拦截左右键为 A/B 输入；平时手持觉醒长刀时立即播放无延迟客户端连招动作。
 */
@Mixin(Minecraft.class)
public class MinecraftRivalBladeInputMixin {

    @Shadow
    @Nullable
    public LocalPlayer player;

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void rivalBlades$onLeftClick(CallbackInfoReturnable<Boolean> cir) {
        LocalPlayer p = this.player;
        if (p == null) {
            return;
        }
        if (RivalBladesClientState.isLocalInClash()) {
            ClientPlayNetworking.send(new RivalBladeClashInputC2SPacket(RivalBladeClashInputC2SPacket.INPUT_A));
            cir.setReturnValue(false);
            return;
        }
        if (p.getMainHandItem().is(ModItems.RIVAL_LONGBLADE)
                && !RivalLongbladeItem.isBlank(p.getMainHandItem())
                && !p.isUsingItem()
                && p.getAttackStrengthScale(0.0F) >= 0.85F) {
            RivalBladesClientState.triggerOptimisticLocalSwing(p.getUUID());
        }
    }

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void rivalBlades$onRightClick(CallbackInfo ci) {
        if (this.player == null) {
            return;
        }
        if (RivalBladesClientState.isLocalInClash()) {
            ClientPlayNetworking.send(new RivalBladeClashInputC2SPacket(RivalBladeClashInputC2SPacket.INPUT_B));
            ci.cancel();
            return;
        }
        // 手持觉醒长刀按下右键时立刻开始抬手预判：服务端确认 isUsingItem 之前也不会有输入空窗。
        if (this.player.getMainHandItem().is(ModItems.RIVAL_LONGBLADE)
                && !RivalLongbladeItem.isBlank(this.player.getMainHandItem())) {
            RivalBladesClientState.triggerLocalParry();
        }
    }
}
