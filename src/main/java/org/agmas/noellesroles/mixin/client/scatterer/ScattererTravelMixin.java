package org.agmas.noellesroles.mixin.client.scatterer;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.role_data.killer.ScattererRoleData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 散相输入由服务端处理，不让本机原版预测再推一次；鼠标视角仍由本机处理。 */
@Mixin(Player.class)
public abstract class ScattererTravelMixin {
    @Inject(method = "travel", at = @At("HEAD"), cancellable = true)
    private void scatterer$onlyServerMovement(Vec3 movement, CallbackInfo ci) {
        if (!((Object) this instanceof LocalPlayer player)) return;
        var data = ScattererRoleData.get(player);
        if (data != null && (data.moving() || data.isCorpseInHuman())) {
            player.setDeltaMovement(Vec3.ZERO);
            ci.cancel();
        }
    }
}
