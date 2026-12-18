package org.agmas.noellesroles.mixin.client.breach;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.modes.breach.client.BreachClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

import java.util.stream.Stream;

/** Presence Footsteps 逐帧从附近实体推断脚步，与原版发声无关。仅在爆破中移除玩家，保留其余生物。 */
@Pseudo
@Mixin(targets = "eu.ha3.presencefootsteps.sound.SoundEngine", remap = false)
abstract class BreachFootstepPresenceMixin {
    @ModifyReturnValue(method = "getTargets", at = @At("RETURN"), require = 0, expect = 0, remap = false)
    private Stream<? extends Entity> breach$players(Stream<? extends Entity> targets) {
        if (!BreachClient.active() && !BreachClient.spectatorWithoutInstinct()) return targets;
        return targets.filter(entity -> !(entity instanceof Player));
    }
}
