package org.agmas.noellesroles.mixin.client.rival_blades;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import io.wifi.starrailexpress.api.data.RoleData;
import org.agmas.noellesroles.content.item.RivalDuelWeaponItem;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.client.RivalBladesClientState;
import org.agmas.noellesroles.role_data.neutral.RivalBladesRoleData;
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
        if (RivalDuelWeaponItem.isAwakenedDuelWeapon(p.getMainHandItem())
                && !p.isUsingItem()
                && p.getAttackStrengthScale(0.0F) >= 0.85F) {
            var data = RoleData.getNullable(RivalBladesRoleData.class, p);
            if (data == null || data.phase != RivalBladesRoleData.Phase.DUELING) return;
            var kind = RivalDuelWeaponItem.kindOf(p.getMainHandItem());
            int step = kind.progress(data.comboStep, data.comboResetAt, p.level().getGameTime());
            RivalBladesClientState.triggerOptimisticLocalSwing(p.getUUID(), kind.next(step).move());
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
        if (RivalDuelWeaponItem.isAwakenedDuelWeapon(this.player.getMainHandItem())) {
            RivalBladesClientState.triggerLocalParry();
        }
    }
}
