/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package org.agmas.noellesroles.mixin.client.time_stop;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.init.ModEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class EntityCantUpdatePositionMixin extends Entity {

    public EntityCantUpdatePositionMixin(EntityType<?> entityType, Level level) {
        super(entityType, level);
    }

    @Inject(method = "lerpTo", at = @At("HEAD"), cancellable = true)
    public void lerpTo(double d, double e, double f, float g, float h, int i, CallbackInfo ci) {
        if (this.level().isClientSide && org.agmas.noellesroles.client.RoadRollerClient.isPressing(this.getUUID())) return;
        if (this.level().isClientSide) {
            var localPlayer = Minecraft.getInstance().player;
            if (localPlayer != null && localPlayer.hasEffect(ModEffects.TIME_STOP)) {
                if (!TimeStopEffect.clientCanMovePlayers.contains(localPlayer.getUUID())) {
                    ci.cancel();
                } else if (!TimeStopEffect.clientCanMovePlayers.contains(this.getUUID())) {
                    ci.cancel();
                }
            }
        }
    }
}
