package org.agmas.noellesroles.mixin.client.general;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.Minecraft;
import org.agmas.noellesroles.game.roles.SmallRoleJump;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 仅对本地玩家的地图禁跳判断放行，不改服务端世界开关。 */
@Mixin(value = SREGameWorldComponent.class, remap = false)
public abstract class SmallRoleJumpMixin {
    @ModifyReturnValue(method = "isJumpAvailable", at = @At("RETURN"))
    private boolean noellesroles$allowSmallRoleJump(boolean original) {
        if (original || (Object) this != SREClient.gameComponent) return original;
        var player = Minecraft.getInstance().player;
        return player != null && !player.isSpectator() && SmallRoleJump.allowed(player);
    }
}
