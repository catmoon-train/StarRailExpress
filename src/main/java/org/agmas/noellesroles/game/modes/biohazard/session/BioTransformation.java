package org.agmas.noellesroles.game.modes.biohazard.session;

import io.wifi.starrailexpress.util.ParticleFx;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.modes.biohazard.BiohazardRules;
import org.agmas.noellesroles.game.modes.biohazard.cinematic.BiohazardIntroService;
import org.agmas.noellesroles.init.ModEffects;

final class BioTransformation {
    private static final AttributeModifier SPEED = new AttributeModifier(Noellesroles.id("bio_infected_speed"),
            BiohazardRules.INFECTED_SPEED_BONUS, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

    private BioTransformation() {}

    static void begin(ServerPlayer player, BiohazardSession.PlayerState state) {
        int duration = BiohazardRules.INFECTION_COCOON_TICKS;
        player.stopUsingItem();
        player.stopRiding();
        state.cocoonAnchor = player.position();
        state.cocoonUntilTick = player.level().getGameTime() + duration;
        for (var effect : java.util.List.of(ModEffects.MOVE_BANED, ModEffects.USED_BANED,
                ModEffects.SKILL_BANED, ModEffects.INVINCIBLE)) {
            player.addEffect(new MobEffectInstance(effect, duration, 0, false, false, false));
        }
        hold(player, state);
    }

    static void hold(ServerPlayer player, BiohazardSession.PlayerState state) {
        Vec3 pos = state.cocoonAnchor;
        if (pos == null) return;
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0;
        if (player.position().distanceToSqr(pos) > 0.0001D) player.teleportTo(pos.x, pos.y, pos.z);
        long left = state.cocoonUntilTick - player.level().getGameTime();
        if (left % 3 == 0) {
            ParticleFx.sendCustom(player.serverLevel(), BiohazardIntroService.FX_COCOON_HELIX, pos, 3,
                    1F - (float) left / BiohazardRules.INFECTION_COCOON_TICKS);
        }
    }

    static void finish(ServerPlayer player, BiohazardSession.PlayerState state) {
        state.cocoonUntilTick = 0;
        state.cocoonAnchor = null;
        grantSpeed(player);
        ParticleFx.sendCustom(player.serverLevel(), BiohazardIntroService.FX_COCOON_HELIX, player.position(), 6, 1F);
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.ZOMBIE_INFECT, SoundSource.PLAYERS, 0.9F, 1.2F);
    }

    static void grantSpeed(ServerPlayer player) {
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null && speed.getModifier(SPEED.id()) == null) speed.addTransientModifier(SPEED);
    }

    static void clear(ServerPlayer player) {
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(SPEED.id());
    }
}
