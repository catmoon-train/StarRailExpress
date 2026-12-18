package org.agmas.noellesroles.mixin.dragon;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.dragon.DragonData;
import org.agmas.noellesroles.game.dragon.link.DragonInstinct;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 原版发光为真时底座会跳过直觉事件；只补拦未相认双方之间的这条旁路。 */
@Mixin(value = Minecraft.class, priority = 750)
abstract class DragonGlowMixin {
    @ModifyReturnValue(method = "shouldEntityAppearGlowing", at = @At("RETURN"))
    private boolean dragon$hideUnbonded(boolean original, @Local(argsOnly = true) Entity entity) {
        if (!original || !(entity instanceof Player other)) return original;
        var self = Minecraft.getInstance().player;
        if (self == null || !DragonInstinct.opposite(self, other) || !GameUtils.isPlayerAliveAndSurvival(self)) {
            return original;
        }
        return DragonData.partners(self, other);
    }
}
