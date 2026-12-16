package org.agmas.noellesroles.game.modes.breach;

import io.wifi.starrailexpress.util.ParticleFx;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.modes.breach.SkillStock.Skill;

import java.util.Map;
import java.util.UUID;
import java.util.function.BiPredicate;

/** 施放、预警和结算均以比赛时钟为准。每个角色至多有一个持续区域，不另起世界任务。 */
final class Abilities {
    private static final int TRAP_LIFE = 600, PULL_LIFE = 32;

    private static boolean live(ServerPlayer player, Operator op) {
        return op != null && op.online && op.hp > 0 && player.isAlive() && !player.isSpectator();
    }

    private static boolean clear(ServerPlayer target, Vec3 from, Vec3 to) {
        return target.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, target)).getType() == HitResult.Type.MISS;
    }

    private static Vec3 origin(ServerPlayer p, Skill skill) {
        if (skill == Skill.ECLIPSE) return p.getEyePosition();
        if (skill.aimRange() == 0) return p.position();
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        var hit = p.level().clip(new ClipContext(eye, eye.add(look.scale(skill.aimRange())),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        // 从命中的表面向外退一点，避免判定起点落进墙里，墙后目标仍然受掩体保护。
        return hit.getType() == HitResult.Type.MISS ? hit.getLocation()
                : hit.getLocation().add(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(.035));
    }

    /** 只处理本局同维度的存活角色；侦察电波和消磁可以穿墙，实体效果必须从作用点可达。 */
    private static boolean area(ServerPlayer p, Operator caster, Map<UUID, Operator> roster, Skill skill,
                                Vec3 at, boolean allies, BiPredicate<ServerPlayer, Operator> apply) {
        int radius = skill.radius() + (allies && skill == Skill.FREEZE ? 1 : 0);
        boolean signal = switch (skill) {
            case SCAN, SONAR, JAM, PING, RESET -> true;
            default -> false;
        };
        Vec3 source = skill.aimRange() != 0 || skill == Skill.ECLIPSE ? at
                : at.add(0, skill == Skill.TRAP ? .1 : .55, 0);
        boolean changed = false;
        for (var other : p.serverLevel().players()) {
            var op = roster.get(other.getUUID());
            if (!live(other, op) || (op.team == caster.team) != allies) continue;
            Vec3 point = skill == Skill.ECLIPSE ? other.getEyePosition() : other.position();
            if (at.distanceToSqr(point) > radius * radius) continue;
            if (!signal && !clear(other, source, skill == Skill.ECLIPSE ? point : other.getBoundingBox().getCenter())) continue;
            changed |= apply.test(other, op);
        }
        return changed;
    }

    private static void cue(ServerPlayer p, Operator caster, Skill skill, Vec3 center, int ticks, boolean warning) {
        // 不同步命中数、目标或远程施法者的位置；形状和动画只在客户端生成。
        float yaw = skill == Skill.DASH || skill == Skill.SLIDE || skill == Skill.SPRINT ? p.getYRot() : 0;
        ParticleFx.sendCustom(p.serverLevel(), SkillStock.FX_ID, center, ticks,
                skill.ordinal(), caster.team, yaw, warning ? 1 : 0);
    }

    private static void move(ServerPlayer p, Vec3 velocity) {
        p.setDeltaMovement(velocity);
        p.hurtMarked = true;
    }

    private static void push(ServerPlayer p, Operator op, Vec3 dir, double speed, double lift) {
        Vec3 flat = dir.multiply(1, 0, 1);
        if (flat.lengthSqr() < 1e-6) flat = Vec3.directionFromRotation(0, p.getYRot()).scale(-1);
        move(p, flat.normalize().scale(speed).add(0, lift, 0).scale(op.guard > 0 ? .5 : 1));
    }

    private static boolean speed(ServerPlayer p, int ticks, int level) {
        return p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, ticks, level, false, false));
    }

    private static void slow(ServerPlayer p, int ticks, int level) {
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, level, false, false));
    }

    private static boolean reveal(Operator op, int ticks) {
        // 隐蔽期间丢弃扫描，而非等隐蔽结束后补发剩余暴露。
        if (op.concealed > 0 || op.revealed >= ticks) return false;
        op.revealed = ticks;
        return true;
    }

    private static boolean conceal(Operator op, int ticks) {
        if (op.revealed == 0 && op.concealed >= ticks) return false;
        op.revealed = 0;
        op.concealed = Math.max(ticks, op.concealed);
        return true;
    }

    private static boolean guard(Operator op, int ticks) {
        if (op.guard >= ticks) return false;
        op.guard = ticks;
        return true;
    }

    private static boolean armor(Operator op, int amount) {
        if (op.armor >= 50) return false;
        op.armor = Math.min(50, op.armor + amount);
        return true;
    }

    static boolean cast(ServerPlayer p, Operator caster, Map<UUID, Operator> roster, Skill skill) {
        if (skill.smoke() || !live(p, caster) || roster.get(p.getUUID()) != caster || caster.silenced > 0
                || !caster.agent.skills.contains(skill)) return false;
        Vec3 at = origin(p, skill);
        if (skill.windup() > 0 || skill == Skill.TRAP || skill == Skill.PULL) {
            if (caster.field != null || (skill == Skill.TRAP && !p.onGround())) return false;
            caster.field = at;
            caster.skills.fieldSkill = skill;
            caster.fieldTicks = skill == Skill.TRAP ? TRAP_LIFE : skill == Skill.PULL ? PULL_LIFE : skill.windup();
            cue(p, caster, skill, at, skill == Skill.TRAP ? 20 : caster.fieldTicks, skill != Skill.PULL);
            return true;
        }
        // 攻击技能空放也消耗，避免通过扣费探测敌人；支援技能没有实际收益时退回次数。
        switch (skill) {
            case DASH, SLIDE -> {
                boolean slide = skill == Skill.SLIDE;
                if (slide && !p.onGround()) return false;
                Vec3 forward = Vec3.directionFromRotation(0, p.getYRot());
                double force = slide ? (p.hasEffect(MobEffects.MOVEMENT_SPEED) ? 1.36 : 1.12) : 1.45;
                move(p, forward.scale(force).add(0, slide ? .02 : .16, 0));
            }
            case UPDRAFT -> move(p, p.getDeltaMovement().multiply(1, 0, 1).add(0, .72, 0));
            case TAILWIND -> {
                if (!area(p, caster, roster, skill, at, true, (other, op) -> speed(other, 55, 1))) return false;
            }
            case SCAN -> area(p, caster, roster, skill, at, false, (other, op) ->
                    !(other.isShiftKeyDown() && other.onGround() && op.speed < .033) && reveal(op, 40));
            case JAM -> {
                if (!area(p, caster, roster, skill, at, true, (other, op) -> conceal(op, 100))) return false;
            }
            case SHELL -> {
                if (!(armor(caster, 20) | p.removeEffect(MobEffects.MOVEMENT_SLOWDOWN))) return false;
            }
            case CHILL, REPEL -> area(p, caster, roster, skill, at, false, (other, op) -> {
                boolean chill = skill == Skill.CHILL;
                if (chill) slow(other, 40, 2);
                push(other, op, other.position().subtract(at), chill ? .42 : 1.1, chill ? .12 : .25);
                return true;
            });
            case HEAL, SEED -> {
                boolean group = skill == Skill.HEAL;
                if (!area(p, caster, roster, skill, at, true, (other, op) -> {
                    boolean cleanse = !group && other.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
                    if (op.hp >= BreachNet.MAX_HP) return cleanse;
                    op.hp = Math.min(BreachNet.MAX_HP, op.hp + (group ? 25 : 20));
                    if (group) speed(other, 40, 0);
                    return true;
                })) return false;
            }
            case CLEANSE -> {
                if (!area(p, caster, roster, skill, at, true, (other, op) -> {
                    boolean changed = op.silenced > 0 || op.revealed > 0;
                    op.silenced = op.revealed = 0;
                    changed |= other.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
                    changed |= other.removeEffect(MobEffects.BLINDNESS);
                    return changed;
                })) return false;
            }
            case SPRINT -> {
                if (!speed(p, 75, 2)) return false;
            }
            case ARC -> area(p, caster, roster, skill, at, false, (other, op) -> {
                op.silenced = Math.max(op.silenced, 20);
                slow(other, 30, 1);
                return true;
            });
            case FADE -> {
                if (!(conceal(caster, 120) | speed(p, 50, 0))) return false;
            }
            case PLATE -> {
                if (!area(p, caster, roster, skill, at, true, (other, op) -> armor(op, 15))) return false;
            }
            case FORTIFY -> {
                if (!guard(caster, 70)) return false;
            }
            case PING -> area(p, caster, roster, skill, at, false, (other, op) -> {
                op.concealed = 0;
                return reveal(op, 40);
            });
            case RESET -> {
                area(p, caster, roster, skill, at, false, (other, op) -> {
                    op.guard = op.concealed = 0;
                    other.removeEffect(MobEffects.MOVEMENT_SPEED);
                    return true;
                });
                // 以装置所在位置为准，不能隔着地图通过施法者拆除远端阵地。
                for (var op : roster.values()) {
                    if (op.team != caster.team && op.field != null && op.field.distanceToSqr(at) <= skill.radius()*skill.radius())
                        clearField(op);
                }
            }
            case SNARE -> area(p, caster, roster, skill, at, false, (other, op) -> {
                reveal(op, 60);
                slow(other, 25, 5);
                return true;
            });
            case THREAD -> {
                if (!area(p, caster, roster, skill, at, true, (other, op) -> guard(op, 40))) return false;
            }
            case ORBIT -> area(p, caster, roster, skill, at, false, (other, op) -> {
                Vec3 offset = other.position().subtract(at);
                push(other, op, new Vec3(-offset.z, 0, offset.x), .88, .16);
                op.silenced = Math.max(op.silenced, 30);
                return true;
            });
            default -> { return false; }
        }
        cue(p, caster, skill, at, 12, false);
        return true;
    }

    private static void clearField(Operator caster) {
        caster.field = null;
        caster.skills.fieldSkill = null;
        caster.fieldTicks = 0;
    }

    static void tick(ServerPlayer p, Operator caster, Map<UUID, Operator> roster) {
        tick(p, caster, roster, null);
    }

    static void tick(ServerPlayer p, Operator caster, Map<UUID, Operator> roster, SmokeFields smoke) {
        Vec3 at = caster.field;
        Skill skill = caster.skills.fieldSkill;
        if (at == null || skill == null || caster.fieldTicks <= 0 || !live(p, caster)) {
            clearField(caster);
            return;
        }
        int left = --caster.fieldTicks;
        if (skill == Skill.TRAP) {
            // 布阵半秒后启用；短租约让晚进范围者也能看到丝阵，阵主死亡不会留下长时间假提示。
            if (left <= TRAP_LIFE - 10 && area(p, caster, roster, skill, at, false, (other, op) -> {
                reveal(op, 60);
                slow(other, 35, 2);
                return true;
            })) {
                cue(p, caster, skill, at, 12, false);
                clearField(caster);
                return;
            }
            if (left > 0 && left % 20 == 0) cue(p, caster, skill, at, 20, true);
        } else if (skill == Skill.PULL) {
            if (left % 4 == 0) area(p, caster, roster, skill, at, false, (other, op) -> {
                Vec3 dir = at.subtract(other.position()).multiply(1, 0, 1);
                if (dir.lengthSqr() < .16) return false;
                move(other, dir.normalize().scale(op.guard > 0 ? .17 : .34).add(0, other.getDeltaMovement().y, 0));
                return true;
            });
        } else if (left == 0) {
            if (skill == Skill.FREEZE) area(p, caster, roster, skill, at, true, (other, op) -> speed(other, 40, 0));
            area(p, caster, roster, skill, at, false, (other, op) -> {
                switch (skill) {
                    case SONAR -> reveal(op, 50);
                    case FREEZE -> slow(other, 45, 2);
                    case SILENCE -> {
                        op.silenced = Math.max(op.silenced, 60);
                        reveal(op, 30);
                    }
                    case ECLIPSE -> {
                        Vec3 eye = other.getEyePosition();
                        if (other.getLookAngle().dot(at.subtract(eye)) <= 0 || (smoke != null && smoke.blocksView(eye, at)))
                            return false;
                        other.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 30, 0, false, false));
                    }
                    default -> { return false; }
                }
                return true;
            });
            cue(p, caster, skill, at, 12, false);
        }
        if (left == 0) clearField(caster);
    }
}
