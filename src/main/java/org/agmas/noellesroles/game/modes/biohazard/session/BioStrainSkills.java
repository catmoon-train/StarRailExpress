package org.agmas.noellesroles.game.modes.biohazard.session;

import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.modes.biohazard.BioStrain;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;

import java.util.Comparator;
import java.util.List;

/** 形态主动技能由 RoleSkill 统一校验冷却；无合法目标时不消耗技能。 */
public final class BioStrainSkills {
    private BioStrainSkills() {}

    private static boolean available(ServerPlayer player, BiohazardSession.PlayerState state) {
        return state != null && !state.permanentlyDead && state.respawnAtTick == 0 && state.cocoonUntilTick == 0
                && GameUtils.isPlayerAliveAndSurvival(player);
    }

    private static List<ServerPlayer> nearby(BiohazardSession session, ServerPlayer caster, int radius,
                                             boolean allies, boolean requireSight) {
        return caster.serverLevel().players().stream().filter(p -> {
            if (p == caster || caster.distanceToSqr(p) > radius * radius) return false;
            var state = session.state(p.getUUID());
            return available(p, state) && state.faction.isInfected() == allies
                    && (!requireSight || caster.hasLineOfSight(p));
        }).sorted(Comparator.comparingDouble(p -> caster.distanceToSqr(p))).toList();
    }

    public static boolean cast(ServerPlayer player, BioStrain strain) {
        var level = player.serverLevel();
        var session = BiohazardSessions.active(level);
        if (session == null || (session.phase() != BiohazardSession.Phase.ACTIVE
                && session.phase() != BiohazardSession.Phase.CLIMAX)) return false;
        var state = session.state(player.getUUID());
        if (!available(player, state) || !state.faction.isInfected() || state.strain != strain) return false;
        long now = level.getGameTime();
        switch (strain) {
            case BASTION -> state.strainEffectUntil = now + 80;
            case MATRON -> {
                var wounded = nearby(session, player, 8, true, false).stream().filter(p -> {
                    var hp = DreamHealthComponent.KEY.get(p);
                    return hp.currentHealth() < hp.effectiveMaxHealth();
                }).limit(3).toList();
                if (wounded.isEmpty() && DreamHealthComponent.KEY.get(player).currentHealth() >= state.maxVirtualHp) return false;
                session.healInfectedHp(player, 20);
                wounded.forEach(p -> session.healInfectedHp(p, 45));
            }
            case TEMPEST -> {
                player.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60, 2, false, true, true));
            }
            case SEER, WARDEN -> {
                boolean reveal = strain == BioStrain.SEER;
                var humans = nearby(session, player, reveal ? 14 : 5, false, !reveal);
                if (humans.isEmpty()) return false;
                humans.stream().limit(reveal ? 4 : 3).forEach(p -> p.addEffect(reveal
                        ? new MobEffectInstance(MobEffects.GLOWING, 100, 0, false, false, true)
                        : new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1, false, true, true)));
            }
            case RAVAGER -> state.strainEffectUntil = now + 100;
            case SKITTER -> {
                Vec3 forward = Vec3.directionFromRotation(0, player.getYRot());
                player.setDeltaMovement(forward.x * 1.15D, Math.max(0.12D, player.getDeltaMovement().y), forward.z * 1.15D);
                player.hurtMarked = true;
            }
            case SHADE -> player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 60, 0, false, false, true));
            case LEECH -> {
                var humans = nearby(session, player, 5, false, true);
                if (humans.isEmpty()) return false;
                var target = humans.getFirst();
                var hp = DreamHealthComponent.KEY.get(target);
                int before = hp.currentHealth();
                if (before <= 1) return false;
                session.applyVirtualDamage(target, player, Math.min(8, before - 1), GameConstants.DeathReasons.POISON, false, false);
                session.healInfectedHp(player, 2 * Math.max(0, before - hp.currentHealth()));
            }
            case HUSK -> {
                if (!player.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)
                        && DreamHealthComponent.KEY.get(player).currentHealth() >= state.maxVirtualHp) return false;
                player.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
                session.healInfectedHp(player, 28);
            }
        }
        if (strain != BioStrain.SHADE) {
            level.sendParticles(strain.mother ? ParticleTypes.SOUL : ParticleTypes.SPORE_BLOSSOM_AIR,
                    player.getX(), player.getY() + 1, player.getZ(), 14, 0.5, 0.45, 0.5, 0.03);
        }
        level.playSound(null, player.blockPosition(), SoundEvents.SCULK_CATALYST_BLOOM, SoundSource.PLAYERS,
                0.7F, strain.mother ? 0.75F : 1.3F);
        return true;
    }
}
