package org.agmas.noellesroles.mixin.client.roles.spirit_walker;

import com.mojang.blaze3d.platform.InputConstants;
import io.wifi.starrailexpress.api.data.RoleData;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.client.player.LocalPlayer;
import org.agmas.noellesroles.role_data.innocence.SpiritWalkerRoleData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 灵界行者灵魂离体的「飞行按键」。
 *
 * <p>
 * 地图 {@code canJump = false} 时，主模组会在 {@code KeyMapping#isDown} 层面直接压制跳跃键，
 * {@link KeyboardInput#tick} 读到的空格 / 蹲下键就永远是「没按下」。
 * 灵魂离体期间这里直接用物理按键状态覆盖 {@code jumping} 与 {@code shiftKeyDown}，
 * 让空格与蹲下键照常驱动上升和下降（与幽露自由镜头读物理键的做法一致）。
 * </p>
 */
@Mixin(KeyboardInput.class)
public abstract class SpiritWalkerKeyboardInputMixin {

    @Inject(method = "tick", at = @At("TAIL"))
    private void noellesroles$spiritWalkerFlightKeys(boolean isMovingSlowly, float sneakSpeed, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        Input self = (Input) (Object) this;
        if (player == null || player.input != self) {
            return;
        }
        SpiritWalkerRoleData data = RoleData.getNullable(SpiritWalkerRoleData.class, player);
        if (data == null || !data.isSoulOut()) {
            return;
        }
        Options options = client.options;
        self.jumping = isPhysicallyDown(client, options.keyJump);
        self.shiftKeyDown = isPhysicallyDown(client, options.keyShift);
    }

    /** 读取按键映射对应物理键的原始按下状态（绕过游戏内的按键压制）。 */
    private static boolean isPhysicallyDown(Minecraft client, KeyMapping mapping) {
        InputConstants.Key key = KeyBindingHelper.getBoundKeyOf(mapping);
        if (key == null || key.getType() != InputConstants.Type.KEYSYM
                || key.getValue() == InputConstants.UNKNOWN.getValue()) {
            return mapping.isDown();
        }
        return InputConstants.isKeyDown(client.getWindow().getWindow(), key.getValue());
    }
}
