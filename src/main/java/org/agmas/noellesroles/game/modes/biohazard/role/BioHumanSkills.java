package org.agmas.noellesroles.game.modes.biohazard.role;

import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSession;
import org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSessions;
import org.agmas.noellesroles.init.ModEffects;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** 一次身份技能的服务端上下文。不挂载原职业数据，不保留延迟命中或跨局状态。 */
record BioHumanSkills(BiohazardSession session, ServerPlayer caster) {
    static boolean cast(ServerPlayer player, BioHumanSkill skill) {
        var session = BiohazardSessions.active(player.serverLevel());
        if (session == null || session.isResultFrozen() || (session.phase() != BiohazardSession.Phase.ACTIVE
                && session.phase() != BiohazardSession.Phase.CLIMAX)) return false;
        var state = session.state(player.getUUID());
        if (state == null || state.humanSkill != skill || !state.faction.isHumanAligned()) return false;
        var cast = new BioHumanSkills(session, player);
        return cast.available(player) && cast.use(skill);
    }

    private boolean available(ServerPlayer player) {
        var state = session.state(player.getUUID());
        return state != null && !state.permanentlyDead && state.respawnAtTick == 0 && state.cocoonUntilTick == 0
                && !session.isTransforming(player.getUUID()) && GameUtils.isPlayerAliveAndSurvival(player);
    }

    private Stream<ServerPlayer> nearby(int radius, boolean allies) {
        return caster.serverLevel().players().stream()
                .filter(p -> p != caster && caster.distanceToSqr(p) <= radius * radius && available(p))
                .filter(p -> session.state(p.getUUID()).faction.isHumanAligned() == allies)
                .filter(caster::hasLineOfSight)
                .sorted(Comparator.comparingDouble(p -> caster.distanceToSqr(p)));
    }

    private ServerPlayer aimed(int radius, boolean allies) {
        Vec3 start = caster.getEyePosition();
        Vec3 end = start.add(caster.getLookAngle().scale(radius));
        return nearby(radius, allies).filter(p -> {
            var box = p.getBoundingBox().inflate(0.25);
            return box.contains(start) || box.clip(start, end).isPresent();
        }).findFirst().orElse(null);
    }

    private static boolean effect(ServerPlayer player, Holder<MobEffect> type, int ticks, int amplifier) {
        return player.addEffect(new MobEffectInstance(type, ticks, amplifier, false, false, true));
    }

    private boolean use(BioHumanSkill skill) {
        return switch (skill) {
            case ATHLETE -> effect(caster, MobEffects.MOVEMENT_SPEED, 60, 2);
            case STRIKER -> {
                boolean speed = effect(caster, MobEffects.MOVEMENT_SPEED, 160, 0);
                yield effect(caster, ModEffects.NO_COLLIDE, 160, 0) || speed;
            }
            case VETERAN -> {
                Vec3 motion = caster.getDeltaMovement().multiply(1, 0, 1);
                dash(motion.lengthSqr() < 0.0025 ? forward() : motion.normalize(), 1.25);
                yield true;
            }
            case PHANTOM -> effect(caster, MobEffects.INVISIBILITY, 100, 0);
            case HOAN_MEIRIN -> effect(caster, MobEffects.LEVITATION, 50, 1);
            case FIGHTER -> session.grantTemporaryShield(caster, 2, 50);
            case NINJA -> session.grantTemporaryShield(caster, 1, 50);
            case WIZARD -> {
                var ally = aimed(10, true);
                yield session.grantTemporaryShield(ally == null ? caster : ally, 1, 160);
            }
            case SINGER -> {
                boolean applied = effect(caster, MobEffects.MOVEMENT_SPEED, 100, 0);
                for (var ally : nearby(8, true).limit(3).toList()) {
                    applied |= effect(ally, MobEffects.MOVEMENT_SPEED, 100, 0);
                }
                if (applied) caster.serverLevel().playSound(null, caster.blockPosition(),
                        SoundEvents.NOTE_BLOCK_HARP.value(), SoundSource.PLAYERS, 1F, 1.5F);
                yield applied;
            }
            case NOISEMAKER -> shout();
            case JADE_GENERAL, TARTAGLIA, WRAITH_ASSASSIN -> charge(skill);
            case BARBARIAN -> area(skill, 5, 3);
            case NAVIGATOR -> area(skill, 6, 3);
            case DIO -> area(skill, 5, 2);
            case SPELLBREAKER -> area(skill, 8, 4);
            case LEON -> strike(skill, 3);
            case AGENT47 -> strike(skill, 4);
            case WARLOCK, ECHO_LISTENER, ZHANG_ANGEL -> strike(skill, 12);
        };
    }

    private Vec3 forward() {
        return Vec3.directionFromRotation(0, caster.getYRot());
    }

    private Vec3 outward(ServerPlayer target) {
        Vec3 delta = target.position().subtract(caster.position()).multiply(1, 0, 1);
        return delta.lengthSqr() < 1.0e-4 ? forward() : delta.normalize();
    }

    private void dash(Vec3 direction, double strength) {
        caster.setDeltaMovement(direction.x * strength, caster.getDeltaMovement().y, direction.z * strength);
        caster.hurtMarked = true;
    }

    private static void push(ServerPlayer target, Vec3 direction, double strength) {
        target.push(direction.x * strength, 0.17, direction.z * strength);
        target.hurtMarked = true;
    }

    private boolean shout() {
        Vec3 facing = forward();
        var targets = nearby(6, false).filter(p -> facing.dot(outward(p)) >= 0.3).limit(3).toList();
        effect(caster, ModEffects.LOUD_VOICE, 120, 0);
        for (var target : targets) {
            push(target, outward(target), 1.05);
            effect(target, ModEffects.MOVE_BANED, 20, 0);
            effect(target, ModEffects.USED_BANED, 20, 0);
        }
        caster.serverLevel().playSound(null, caster.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM,
                SoundSource.PLAYERS, 0.8F, 1.2F);
        return true;
    }

    // 仅命中水平冲刺路径上的目标，不传送、不穿门，墙体截断判定。
    private boolean charge(BioHumanSkill skill) {
        Vec3 direction = forward();
        int radius = skill == BioHumanSkill.TARTAGLIA ? 6 : 5;
        Vec3 start = caster.getBoundingBox().getCenter();
        Vec3 end = start.add(direction.scale(radius));
        List<ServerPlayer> targets = nearby(radius, false).filter(p -> {
            var box = p.getBoundingBox().inflate(0.45, 0, 0.45);
            return box.contains(start) || box.clip(start, end).isPresent();
        }).limit(skill == BioHumanSkill.TARTAGLIA ? 2 : 1).toList();
        if (skill == BioHumanSkill.TARTAGLIA) effect(caster, ModEffects.NO_COLLIDE, 12, 0);
        dash(direction, skill == BioHumanSkill.TARTAGLIA ? 1.65 : 1.45);
        for (var target : targets) {
            if (!available(target)) continue;
            if (skill == BioHumanSkill.JADE_GENERAL) {
                Vec3 away = outward(target);
                boolean wall = caster.serverLevel().getBlockCollisions(target,
                        target.getBoundingBox().expandTowards(away.scale(2))).iterator().hasNext();
                push(target, away, 0.9);
                effect(target, ModEffects.MOVE_BANED, wall ? 40 : 20, 0);
            } else if (skill == BioHumanSkill.WRAITH_ASSASSIN) {
                effect(target, MobEffects.LEVITATION, 20, 1);
                effect(target, ModEffects.SKILL_BANED, 30, 0);
                session.applyVirtualDamage(target, caster, 24, GameConstants.DeathReasons.GENERAL_ATTACK, true, false);
            } else {
                session.applyVirtualDamage(target, caster, 40, GameConstants.DeathReasons.GENERAL_ATTACK, true, false);
            }
        }
        return true;
    }

    private boolean area(BioHumanSkill skill, int radius, int limit) {
        var targets = nearby(radius, false).limit(limit).toList();
        if (targets.isEmpty()) return false;
        if (skill == BioHumanSkill.BARBARIAN) {
            caster.serverLevel().sendParticles(ParticleTypes.LARGE_SMOKE, caster.getX(), caster.getY() + 1,
                    caster.getZ(), 40, 1.6, 0.5, 1.6, 0.02);
        }
        for (var target : targets) {
            switch (skill) {
                case BARBARIAN -> effect(target, MobEffects.BLINDNESS, 60, 0);
                case NAVIGATOR -> {
                    effect(target, ModEffects.MOVE_UPSIDE_DOWN, 40, 0);
                    effect(target, MobEffects.DARKNESS, 40, 0);
                    effect(target, MobEffects.BLINDNESS, 40, 0);
                }
                case DIO -> {
                    effect(target, ModEffects.MOVE_BANED, 30, 0);
                    effect(target, ModEffects.TURN_BANED, 30, 0);
                    effect(target, ModEffects.SKILL_BANED, 30, 0);
                    effect(target, ModEffects.USED_BANED, 30, 0);
                }
                case SPELLBREAKER -> effect(target, ModEffects.SKILL_BANED, 80, 0);
                default -> throw new IllegalArgumentException(skill.name());
            }
        }
        return true;
    }

    private boolean strike(BioHumanSkill skill, int radius) {
        var target = aimed(radius, false);
        if (target == null) return false;
        switch (skill) {
            case LEON -> {
                push(target, outward(target), 1.25);
                effect(target, MobEffects.MOVEMENT_SLOWDOWN, 40, 2);
            }
            case AGENT47 -> {
                if (Vec3.directionFromRotation(0, target.getYRot()).dot(outward(target)) < 0.5) return false;
                effect(target, ModEffects.MOVE_BANED, 40, 0);
                effect(target, ModEffects.TURN_BANED, 40, 0);
                effect(target, ModEffects.USED_BANED, 40, 0);
                effect(target, MobEffects.BLINDNESS, 40, 0);
            }
            case ECHO_LISTENER -> {
                effect(target, MobEffects.MOVEMENT_SLOWDOWN, 60, 1);
                effect(target, ModEffects.SKILL_BANED, 60, 0);
            }
            case WARLOCK -> {
                effect(target, ModEffects.PLAYER_ISOLATION, 40, 0);
                effect(target, MobEffects.MOVEMENT_SLOWDOWN, 60, 1);
                session.applyVirtualDamage(target, caster, 24, GameConstants.DeathReasons.POISON, false, false);
            }
            case ZHANG_ANGEL -> {
                // 不生成真实雷电实体，避免原版伤害、起火和误伤。
                switch (caster.getRandom().nextInt(4)) {
                    case 0 -> effect(target, MobEffects.MOVEMENT_SLOWDOWN, 60, 1);
                    case 1 -> effect(target, MobEffects.BLINDNESS, 60, 0);
                    case 2 -> effect(target, ModEffects.DEAFNESS, 60, 0);
                    default -> effect(target, ModEffects.LIMP, 60, 0);
                }
                target.serverLevel().playSound(null, target.blockPosition(), SoundEvents.LIGHTNING_BOLT_IMPACT,
                        SoundSource.PLAYERS, 0.6F, 1.4F);
                session.applyVirtualDamage(target, caster, 20, GameConstants.DeathReasons.GENERAL_ATTACK, false, false);
            }
            default -> throw new IllegalArgumentException(skill.name());
        }
        return true;
    }
}
