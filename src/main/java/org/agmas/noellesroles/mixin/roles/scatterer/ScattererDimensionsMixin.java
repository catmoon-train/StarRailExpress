package org.agmas.noellesroles.mixin.roles.scatterer;

import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.killer.scatterer.ScattererMotion;
import org.agmas.noellesroles.game.roles.killer.scatterer.ScattererVisuals;
import org.agmas.noellesroles.role_data.killer.ScattererRoleData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class ScattererDimensionsMixin {
    @Inject(method = "getDefaultDimensions", at = @At("RETURN"), cancellable = true)
    private void scatterer$dimensions(Pose pose, CallbackInfoReturnable<EntityDimensions> cir) {
        Player self = (Player)(Object)this;
        if (!self.isAlive() || self.isSpectator()) return;
        var data = ScattererRoleData.get(self);
        int form = data != null ? data.hitboxForm()
                : (self.level().isClientSide() ? ScattererVisuals.resolveClientHitbox(self) : -1);
        if (form < 0) return;
        float height = ScattererMotion.height(form);
        cir.setReturnValue(EntityDimensions.scalable(ScattererMotion.width(form), height).withEyeHeight(height * .85F));
    }
}
