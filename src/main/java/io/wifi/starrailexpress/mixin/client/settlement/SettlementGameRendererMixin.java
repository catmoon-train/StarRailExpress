package io.wifi.starrailexpress.mixin.client.settlement;

import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.settlement.client.SettlementClient;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 结算独占手、普通视场及屏幕抖动；最终叠层不受 HUD 取消影响。 */
@Mixin(value = GameRenderer.class, priority = 2500)
public abstract class SettlementGameRendererMixin {

    /**
     * 视场只在结算真正接管镜头时覆盖。
     *
     * <p>旧实现只判断 {@code isActive()}，收尾/离场（FINISHING/DONE）也继续把 FOV 锁在结算的
     * {@code smoothFov}（46°）上——镜头早已交回玩家，视野却还停在舞台广角，看起来就是“结束后视角被放大”。
     * 现在与相机接管保持同一口径：交还镜头后立刻回到原版（设置值 + 用户缩放/运镜）。
     */
    @Inject(method = "getFov", at = @At("HEAD"), cancellable = true)
    private void settlement$fov(Camera camera, float partial, boolean useSetting, CallbackInfoReturnable<Double> cir) {
        if (!SettlementClient.ownsCamera()) return;
        cir.setReturnValue(settlement$fovValue());
    }

    @Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
    private void settlement$hand(CallbackInfo ci) { if (SettlementClient.isPerforming()) ci.cancel(); }

    @Inject(method = {"bobView", "bobHurt"}, at = @At("HEAD"), cancellable = true)
    private void settlement$bob(PoseStack pose, float partial, CallbackInfo ci) {
        if (SettlementClient.isPerforming()) ci.cancel();
    }

    @Inject(method = "shouldRenderBlockOutline", at = @At("HEAD"), cancellable = true)
    private void settlement$outline(CallbackInfoReturnable<Boolean> cir) {
        if (SettlementClient.isPerforming()) cir.setReturnValue(false);
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/Camera;setup(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/world/entity/Entity;ZZF)V"))
    private void settlement$reassert(DeltaTracker delta, CallbackInfo ci) {
        if (SettlementClient.ownsCamera()) SettlementClient.reassertCamera(
                net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera());
    }

    @Inject(method = "resetProjectionMatrix", at = @At("HEAD"))
    private void settlement$projection(org.joml.Matrix4f matrix, CallbackInfo ci) {
        // 与 FOV 同一口径：只有结算接管镜头时才改写世界投影，交还后原版自行处理。
        if (!SettlementClient.ownsCamera()) return;
        GameRenderer renderer = (GameRenderer) (Object) this;
        // 覆盖眩晕/重力反转等世界投影修改，保留原版透视构造；不影响最终 GUI 投影。
        matrix.set(renderer.getProjectionMatrix(settlement$fovValue()));
        matrix.rotateZ(SettlementClient.cameraRoll(net.minecraft.client.Minecraft.getInstance()
                .getTimer().getGameTimeDeltaPartialTick(false)));
    }

    private static double settlement$fovValue() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        return SettlementClient.cameraFov(mc.getTimer().getGameTimeDeltaPartialTick(false));
    }
}
