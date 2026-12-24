package org.agmas.noellesroles.mixin.client.shinjuku;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import org.agmas.noellesroles.game.roles.shinjuku.client.ShinjukuClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 键盘和鼠标共用的原始点击入口。职业禁止丢弃时，consumeClick、matches 和 isDown 均会被过滤。 */
@Mixin(KeyMapping.class)
abstract class DuelDashMixin {
    @Inject(method = "click", at = @At("HEAD"), cancellable = true)
    private static void shinjuku$dash(InputConstants.Key key, CallbackInfo ci) {
        if (ShinjukuClient.dashClick(key)) ci.cancel();
    }

    @Inject(method = "set", at = @At("HEAD"))
    private static void shinjuku$release(InputConstants.Key key, boolean down, CallbackInfo ci) {
        if (!down) ShinjukuClient.dashRelease(key);
    }
}
