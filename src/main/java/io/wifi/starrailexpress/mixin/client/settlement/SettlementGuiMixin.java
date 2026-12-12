package io.wifi.starrailexpress.mixin.client.settlement;

import io.wifi.starrailexpress.settlement.client.SettlementClient;
import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 关闭原版及挂在 Gui.render 上的普通 HUD；在 GuiRenderMixin 开启帧批次前取消以免文本缓存串扰。 */
@Mixin(value = Gui.class, priority = 500)
public abstract class SettlementGuiMixin {
    /**
     * 只有演出还在接管画面时才取消 HUD。
     *
     * <p>演出结束（STOP）后镜头已交还玩家、原版 HUD 必须立刻回来；
     * 否则跳过后玩家会有一段「世界在、界面全无」的空窗期。
     */
    @Inject(method = {"render", "renderSavingIndicator"}, at = @At("HEAD"), cancellable = true)
    private void settlement$hud(CallbackInfo ci) { if (SettlementClient.isPerforming()) ci.cancel(); }
}
