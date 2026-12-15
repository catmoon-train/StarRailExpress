package org.agmas.noellesroles.game.modes.breach;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.modes.breach.BreachNet.Agent;
import org.agmas.noellesroles.game.modes.breach.SkillStock.Skill;

import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;

/** 仅处理本局存活角色。锚点与区域按服务器回合推进，跨回合不保留。 */
final class Abilities {
    private static void nearby(ServerPlayer p, Operator caster, Map<UUID, Operator> roster,
                               Vec3 at, double radius, boolean allies, BiConsumer<ServerPlayer, Operator> effect) {
        for (var other : p.serverLevel().players()) {
            var op = roster.get(other.getUUID());
            if (op == null || !op.online || op.hp <= 0 || other.isSpectator() || (op.team == caster.team) != allies) continue;
            if (at.distanceToSqr(other.position()) <= radius * radius) effect.accept(other, op);
        }
    }

    private static void burst(ServerPlayer p, ParticleOptions type, Vec3 pos, int count, double radius) {
        p.serverLevel().sendParticles(type, pos.x, pos.y + .35, pos.z, count, radius, .25, radius, .03);
    }

    private static boolean support(ServerPlayer p, Operator caster, Map<UUID, Operator> roster,
                                   Vec3 center, double radius, java.util.function.BiPredicate<ServerPlayer, Operator> apply) {
        boolean changed = false;
        for (var other : p.serverLevel().players()) {
            var op = roster.get(other.getUUID());
            if (op != null && op.online && op.hp > 0 && !other.isSpectator() && op.team == caster.team
                    && center.distanceToSqr(other.position()) <= radius * radius) changed |= apply.test(other, op);
        }
        return changed;
    }

    private static void push(ServerPlayer target, Vec3 direction, double speed, double lift) {
        target.setDeltaMovement(direction.multiply(1, 0, 1).normalize().scale(speed).add(0, lift, 0));
        target.hurtMarked = true;
    }

    static boolean cast(ServerPlayer p, Operator caster, Map<UUID, Operator> roster, Skill skill, SmokeFields smoke) {
        Vec3 at = p.position();
        switch (skill) {
            case DASH -> {
                Vec3 dir = p.getLookAngle().multiply(1, 0, 1).normalize();
                p.setDeltaMovement(dir.scale(1.45).add(0, .16, 0));
                p.hurtMarked = true;
                burst(p, ParticleTypes.CLOUD, at, 18, .25);
            }
            case SCAN -> {
                nearby(p, caster, roster, at, 18, false, (other, op) -> op.revealed = Math.max(op.revealed, 40));
                burst(p, ParticleTypes.SONIC_BOOM, at, 1, 0);
            }
            case FREEZE -> {
                Vec3 center = p.pick(23, 1, false).getLocation();
                nearby(p, caster, roster, center, 5, false, (other, op) ->
                        other.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 45, 2, false, false)));
                nearby(p, caster, roster, center, 6, true, (other, op) ->
                        other.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 40, 0, false, false)));
                burst(p, ParticleTypes.SNOWFLAKE, center, 70, 2);
            }
            case HEAL, SEED -> {
                boolean group = skill == Skill.HEAL;
                Vec3 center = group ? at : p.pick(22, 1, false).getLocation();
                if (!support(p, caster, roster, center, group ? 8 : 4, (other, op) -> {
                    if (op.hp >= BreachNet.MAX_HP) return false;
                    op.hp = Math.min(BreachNet.MAX_HP, op.hp + (group ? 25 : 20));
                    if (group) other.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 40, 0, false, false));
                    return true;
                })) return false;
                burst(p, ParticleTypes.HAPPY_VILLAGER, center, 45, 2);
            }
            case SPRINT -> {
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 75, 2, false, false));
                burst(p, ParticleTypes.ELECTRIC_SPARK, at, 32, .35);
            }
            case DOME, CURTAIN -> {
                return smoke.place(p, skill == Skill.CURTAIN);
            }
            case PLATE, SHELL -> {
                if (!support(p, caster, roster, at, skill == Skill.PLATE ? 6 : 0, (other, op) -> {
                    if (op.armor >= 50 || (skill == Skill.SHELL && other != p)) return false;
                    op.armor = Math.min(50, op.armor + (skill == Skill.SHELL ? 20 : 15));
                    return true;
                })) return false;
                burst(p, ParticleTypes.WAX_ON, at, 46, 1.4);
            }
            case SILENCE -> {
                Vec3 center = p.pick(26, 1, false).getLocation();
                nearby(p, caster, roster, center, 6, false, (other, op) -> {
                    op.silenced = Math.max(op.silenced, 60);
                    op.revealed = Math.max(op.revealed, 30);
                });
                burst(p, ParticleTypes.ENCHANT, center, 65, 2);
            }
            case TRAP -> {
                caster.field = at;
                caster.fieldTicks = 600;
                burst(p, ParticleTypes.END_ROD, at, 12, .25);
            }
            case PULL -> {
                caster.field = p.pick(22, 1, false).getLocation();
                caster.fieldTicks = 32;
                burst(p, ParticleTypes.REVERSE_PORTAL, caster.field, 40, 1);
            }
            case UPDRAFT -> {
                p.setDeltaMovement(p.getDeltaMovement().multiply(1, 0, 1).add(0, .72, 0));
                p.hurtMarked = true;
                burst(p, ParticleTypes.CLOUD, at, 24, .5);
            }
            case TAILWIND -> {
                nearby(p, caster, roster, at, 7, true, (other, op) ->
                        other.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 55, 1, false, false)));
                burst(p, ParticleTypes.CLOUD, at, 36, 1.5);
            }
            case SONAR -> {
                Vec3 center = p.pick(30, 1, false).getLocation();
                nearby(p, caster, roster, center, 7, false, (other, op) -> op.revealed = Math.max(op.revealed, 50));
                burst(p, ParticleTypes.SONIC_BOOM, center, 1, 0);
            }
            case JAM -> {
                nearby(p, caster, roster, at, 10, true, (other, op) -> {
                    op.revealed = 0;
                    op.concealed = 100;
                });
                burst(p, ParticleTypes.ENCHANT, at, 32, 2);
            }
            case CHILL -> {
                nearby(p, caster, roster, at, 6, false, (other, op) -> {
                    other.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 2, false, false));
                    push(other, other.position().subtract(at), .42, .12);
                });
                burst(p, ParticleTypes.SNOWFLAKE, at, 50, 1.3);
            }
            case CLEANSE -> {
                if (!support(p, caster, roster, at, 8, (other, op) -> {
                    boolean changed = op.silenced > 0 || op.revealed > 0;
                    op.silenced = op.revealed = 0;
                    changed |= other.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
                    changed |= other.removeEffect(MobEffects.BLINDNESS);
                    return changed;
                })) return false;
                burst(p, ParticleTypes.HAPPY_VILLAGER, at, 38, 1.6);
            }
            case SLIDE -> {
                if (!p.onGround()) return false;
                push(p, p.getLookAngle(), 1.12, .02);
                burst(p, ParticleTypes.ELECTRIC_SPARK, at, 24, .4);
            }
            case ARC -> {
                Vec3 center = p.pick(14, 1, false).getLocation();
                nearby(p, caster, roster, center, 4, false, (other, op) -> {
                    op.silenced = Math.max(op.silenced, 20);
                    other.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 1, false, false));
                });
                burst(p, ParticleTypes.ELECTRIC_SPARK, center, 48, 1);
            }
            case FADE -> {
                caster.revealed = 0;
                caster.concealed = 120;
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 50, 0, false, false));
                burst(p, ParticleTypes.PORTAL, at, 28, .35);
            }
            case ECLIPSE -> {
                nearby(p, caster, roster, at, 6, false, (other, op) -> {
                    if (other.hasLineOfSight(p)) other.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 30, 0, false, false));
                });
                burst(p, ParticleTypes.SQUID_INK, at, 45, 1.6);
            }
            case FORTIFY -> {
                if (caster.guard > 0) return false;
                caster.guard = 70;
                burst(p, ParticleTypes.WAX_ON, at, 28, .4);
            }
            case REPEL -> {
                nearby(p, caster, roster, at, 5, false, (other, op) -> push(other, other.position().subtract(at), 1.1, .25));
                burst(p, ParticleTypes.POOF, at, 36, 1.2);
            }
            case PING -> {
                nearby(p, caster, roster, at, 10, false, (other, op) -> {
                    op.concealed = 0;
                    op.revealed = Math.max(op.revealed, 40);
                });
                burst(p, ParticleTypes.ELECTRIC_SPARK, at, 40, 2);
            }
            case RESET -> {
                nearby(p, caster, roster, at, 9, false, (other, op) -> {
                    op.field = null;
                    op.guard = op.fieldTicks = op.concealed = 0;
                    other.removeEffect(MobEffects.MOVEMENT_SPEED);
                });
                burst(p, ParticleTypes.ENCHANT, at, 60, 2);
            }
            case SNARE -> {
                Vec3 center = p.pick(18, 1, false).getLocation();
                nearby(p, caster, roster, center, 3, false, (other, op) -> {
                    op.revealed = Math.max(op.revealed, 60);
                    other.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 25, 5, false, false));
                });
                burst(p, ParticleTypes.END_ROD, center, 32, 1);
            }
            case THREAD -> {
                if (!support(p, caster, roster, at, 6, (other, op) -> {
                    if (op.guard > 0) return false;
                    op.guard = 40;
                    return true;
                })) return false;
                burst(p, ParticleTypes.END_ROD, at, 28, 1.2);
            }
            case ORBIT -> {
                Vec3 center = p.pick(16, 1, false).getLocation();
                nearby(p, caster, roster, center, 5, false, (other, op) -> {
                    Vec3 offset = other.position().subtract(center);
                    push(other, new Vec3(-offset.z, 0, offset.x), .88, .16);
                    op.silenced = Math.max(op.silenced, 30);
                });
                burst(p, ParticleTypes.PORTAL, center, 44, 1.4);
            }
        }
        return true;
    }

    static void tick(ServerPlayer p, Operator caster, Map<UUID, Operator> roster) {
        Vec3 center = caster.field;
        if (caster.agent == Agent.LATTICE) {
            if (caster.fieldTicks % 12 == 0) burst(p, ParticleTypes.END_ROD, center, 3, .22);
            nearby(p, caster, roster, center, 3, false, (other, op) -> {
                op.revealed = Math.max(op.revealed, 60);
                other.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 35, 2, false, false));
                caster.fieldTicks = 0;
            });
            if (caster.fieldTicks == 0) burst(p, ParticleTypes.FLASH, center, 1, 0);
        } else if (caster.fieldTicks % 4 == 0) {
            burst(p, ParticleTypes.REVERSE_PORTAL, center, 20, 1.1);
            nearby(p, caster, roster, center, 5, false, (other, op) -> {
                Vec3 dir = center.subtract(other.position()).multiply(1, 0, 1);
                if (dir.lengthSqr() < .16) return;
                other.setDeltaMovement(dir.normalize().scale(.34).add(0, other.getDeltaMovement().y, 0));
                other.hurtMarked = true;
            });
        }
        if (--caster.fieldTicks <= 0) {
            caster.field = null;
            caster.fieldTicks = 0;
        }
    }
}
