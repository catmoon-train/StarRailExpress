package org.agmas.noellesroles.mixin.client.general;

import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.wheelchair.ModularWheelchairEntity;
import org.agmas.noellesroles.wheelchair.client.ChairClient;
import org.agmas.noellesroles.wheelchair.client.ChairViewLock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 在原版处理完鼠标、计算准星和相机之前，每帧合成一次水平视角。 */
@Mixin(MouseHandler.class)
abstract class ChairViewMouseMixin {
    @Unique private ChairViewLock chair$lock;
    @Unique private int chair$vehicleId = -1;
    @Unique private boolean chair$altDown;
    @Unique private boolean chair$locked;
    @Unique private long chair$lastFrame;
    @Unique private float chair$beforeMouse;

    @Inject(method = "handleAccumulatedMovement", at = @At("HEAD"))
    private void chair$sampleInput(CallbackInfo ci) {
        var player = Minecraft.getInstance().player;
        if (player != null) chair$beforeMouse = player.getYRot();
    }

    @Inject(method = "handleAccumulatedMovement", at = @At("RETURN"))
    private void chair$updateView(CallbackInfo ci) {
        var mc = Minecraft.getInstance();
        var player = mc.player;
        // 即使在界面中或车外也记录按键边沿，避免按住跟随键 上车或关闭界面时误触发。
        // 默认左 Alt 可与其他功能同键，直接读取物理键以免原版只派发给其中一个绑定。
        boolean down = ChairClient.FOLLOW.isDefault()
                ? com.mojang.blaze3d.platform.InputConstants.isKeyDown(mc.getWindow().getWindow(), org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_ALT)
                : ChairClient.FOLLOW.isDown();
        boolean pressed = down && !chair$altDown;
        chair$altDown = down;
        if (player == null || !(player.getVehicle() instanceof ModularWheelchairEntity chair)
                || !player.isAlive() || player.isSpectator()) {
            chair$vehicleId = -1;
            chair$locked = false;
            chair$lock = null;
            return;
        }
        if (chair$vehicleId != chair.getId()) {
            chair$vehicleId = chair.getId();
            chair$locked = false;
            chair$lock = null;
        }
        if (mc.getCameraEntity() != player || mc.screen != null || mc.isPaused() || !mc.isWindowActive()) {
            chair$lock = null;
            return;
        }
        if (!chair.isViewLockedFor(player)) {
            chair$locked = false;
            chair$lock = null;
            if (pressed) ChairClient.toggleBearing(chair);
            return;
        }
        if (pressed) chair$locked = !chair$locked;
        if (!chair$locked) {
            chair$lock = null;
            return;
        }

        // 读取原版实际施加的增量，保留灵敏度、平滑鼠标、反转和其他模组的输入调整。
        float mouseDelta = player.getYRot() - chair$beforeMouse;
        float partial = mc.getTimer().getGameTimeDeltaPartialTick(true);
        float heading = Mth.rotLerp(partial, chair.yRotO, chair.getYRot());
        long now = System.nanoTime();
        if (chair$lock == null) {
            chair$lock = new ChairViewLock(heading, player.getViewYRot(partial) - mouseDelta);
            chair$lastFrame = now;
        }
        float seconds = Mth.clamp((now - chair$lastFrame) * 1e-9f, 0f, .1f);
        chair$lastFrame = now;
        float yaw = chair$lock.advance(heading, mouseDelta, seconds);
        player.setYRot(yaw);
        // 已按渲染帧插值。避免乘客相机再按游戏刻插值，解除锁定时沿用最后一帧视角。
        player.yRotO = yaw;
        player.setYHeadRot(yaw);
    }
}
