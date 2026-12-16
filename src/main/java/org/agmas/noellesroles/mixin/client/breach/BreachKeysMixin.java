package org.agmas.noellesroles.mixin.client.breach;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import org.agmas.noellesroles.game.modes.breach.client.BreachClient;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.Map;

/** 原版每个物理键只保存一个映射。重绑和切换模式后，仅处理爆破键占用的键位。 */
@Mixin(KeyMapping.class)
abstract class BreachKeysMixin {
    @Shadow @Final private static Map<String, KeyMapping> ALL;
    @Shadow @Final private static Map<InputConstants.Key, KeyMapping> MAP;

    @Inject(method = "isDown", at = @At("HEAD"), cancellable = true)
    private void breach$blockSpectatorInstinct(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> cir) {
        if ((Object)this == io.wifi.starrailexpress.client.SREClient.instinctKeybind && BreachClient.spectatorWithoutInstinct())
            cir.setReturnValue(false);
    }

    @Inject(method = "resetMapping", at = @At("RETURN"))
    private static void breach$contexts(CallbackInfo ci) {
        for (var binding : ALL.values()) {
            if (!binding.getCategory().equals("category.noellesroles.breach") || binding.isUnbound()) continue;
            var key = KeyBindingHelper.getBoundKeyOf(binding);
            if (BreachClient.active()) MAP.put(key, binding);
            else if (MAP.remove(key, binding)) {
                for (var normal : ALL.values()) {
                    if (!normal.getCategory().equals(binding.getCategory()) && normal.same(binding)) MAP.put(key, normal);
                }
            }
        }
        // 同一物理键只保留一个映射，优先保留玩家自定义的使用键。
        if (BreachClient.active()) {
            var use = net.minecraft.client.Minecraft.getInstance().options.keyUse;
            if (!use.isUnbound()) MAP.put(KeyBindingHelper.getBoundKeyOf(use), use);
        }
    }
}
