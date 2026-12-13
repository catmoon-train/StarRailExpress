package org.agmas.noellesroles.game.modes.biohazard.session;

import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.ParticleFx;
import org.agmas.noellesroles.Noellesroles;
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
        Vec3 direction = Vec3.directionFromRotation(0, player.getYRot());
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
            case SEER -> {
                Vec3 facing = direction;
                var targets = nearby(session, player, 7, false, true).stream().filter(p -> {
                    Vec3 offset = p.position().subtract(player.position()).multiply(1, 0, 1);
                    return offset.lengthSqr() > 1 && facing.dot(offset.normalize()) >= 0.5D;
                }).limit(2).toList();
                if (targets.isEmpty()) return false;
                for (ServerPlayer target : targets) {
                    Vec3 pull = player.position().subtract(target.position()).multiply(1, 0, 1).normalize();
                    target.setDeltaMovement(pull.x * 0.62D, target.getDeltaMovement().y, pull.z * 0.62D);
                    target.hurtMarked = true;
                }
            }
            case WARDEN -> {
                var humans = nearby(session, player, 5, false, true);
                if (humans.isEmpty()) return false;
                humans.stream().limit(3).forEach(p -> p.addEffect(
                        new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1, false, true, true)));
            }
            case RAVAGER -> state.strainEffectUntil = now + 100;
            case SKITTER -> {
                player.setDeltaMovement(direction.x * 1.15D, Math.max(0.12D, player.getDeltaMovement().y), direction.z * 1.15D);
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
                direction = target.position().subtract(player.position());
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
        ParticleFx.sendCustom(level, Noellesroles.id("bio_strain_cast"), player.position(), 12,
                strain.ordinal(), (float) direction.x, (float) direction.y, (float) direction.z);
        var sound = switch (strain) {
            case BASTION -> SoundEvents.IRON_GOLEM_REPAIR;
            case MATRON -> SoundEvents.AMETHYST_BLOCK_CHIME;
            case TEMPEST -> SoundEvents.PHANTOM_FLAP;
            case SEER -> SoundEvents.ENDERMAN_TELEPORT;
            case WARDEN -> SoundEvents.RAVAGER_STEP;
            case RAVAGER -> SoundEvents.RAVAGER_ROAR;
            case SKITTER -> SoundEvents.SPIDER_STEP;
            case SHADE -> SoundEvents.FIRE_EXTINGUISH;
            case LEECH -> SoundEvents.SCULK_CATALYST_BLOOM;
            case HUSK -> SoundEvents.TURTLE_EGG_CRACK;
        };
        level.playSound(null, player.blockPosition(), sound, SoundSource.PLAYERS,
                strain == BioStrain.SHADE ? 0.35F : 0.7F, strain.mother ? 0.8F : 1.25F);
        return true;
    }
}
