package org.agmas.noellesroles.game.modes.breach;

import io.wifi.starrailexpress.util.ParticleFx;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.modes.breach.BreachDevices.Kind;
import org.agmas.noellesroles.game.modes.breach.SkillStock.Skill;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiPredicate;

/** 施放、预警、控制效果和可布设装置均以比赛时钟为准。控制状态不写入原版药水。 */
final class Abilities {
    private static final int PULL_LIFE = 32;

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
                : hit.getLocation().add(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(.06));
    }

    /** 布设类技能要求命中实体地面或墙面，不允许在半空凭空生成装置。 */
    private static Vec3 anchored(ServerPlayer p, Skill skill) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        int range = Math.max(1, skill.aimRange());
        var hit = p.level().clip(new ClipContext(eye, eye.add(look.scale(range)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (hit.getType() != HitResult.Type.BLOCK) return null;
        return hit.getLocation().add(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(.08));
    }

    private static boolean solid(ServerPlayer p, Vec3 at) {
        BlockPos pos = BlockPos.containing(at);
        return !p.level().getBlockState(pos).getCollisionShape(p.level(), pos).isEmpty();
    }

    /** 以瞄准点为中心，沿视线横方向在两侧墙面间拉出屏障/绊索。 */
    private static Vec3[] across(ServerPlayer p, Vec3 at, double half) {
        Vec3 look = p.getLookAngle().multiply(1, 0, 1);
        if (look.lengthSqr() < 1e-5) look = Vec3.directionFromRotation(0, p.getYRot());
        look = look.normalize();
        Vec3 right = new Vec3(-look.z, 0, look.x).scale(half);
        double y = at.y + .55;
        Vec3 mid = new Vec3(at.x, y, at.z);
        Vec3 leftEnd = mid.subtract(right), rightEnd = mid.add(right);
        Vec3 leftHit = clip(p, mid, leftEnd), rightHit = clip(p, mid, rightEnd);
        Vec3 a = new Vec3(leftHit.x, y, leftHit.z), b = new Vec3(rightHit.x, y, rightHit.z);
        if (a.distanceToSqr(b) < 4) return null;
        return new Vec3[]{a, b};
    }

    private static Vec3 clip(ServerPlayer p, Vec3 from, Vec3 to) {
        var hit = p.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        return hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : to;
    }

    /** 只处理本局同维度的存活角色；侦察电波和消磁可以穿墙，实体效果必须从作用点可达。 */
    private static boolean area(ServerPlayer p, Operator caster, Map<UUID, Operator> roster, Skill skill,
                                Vec3 at, boolean allies, BiPredicate<ServerPlayer, Operator> apply) {
        int radius = skill.radius() + (allies && (skill == Skill.FREEZE || skill == Skill.REPEL) ? 1 : 0);
        boolean signal = switch (skill) {
            case SCAN, SONAR, JAM, PING, RESET -> true;
            default -> false;
        };
        Vec3 source = skill.aimRange() != 0 || skill == Skill.ECLIPSE ? at : at.add(0, .65, 0);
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

    /** 减速进入独立控制状态，避免与其他药水效果互相覆盖。 */
    private static boolean slow(Operator op, int ticks, int level) {
        return op.controls.slow(ticks, Math.min(75, (level + 1) * 15));
    }

    private static boolean silence(Operator op, int ticks) {
        return op.controls.silence(ticks);
    }

    private static boolean blind(Operator op, int ticks) {
        return op.controls.blind(ticks);
    }

    private static boolean heal(Operator op, int amount) {
        if (op.hp <= 0 || op.hp >= BreachNet.MAX_HP || amount <= 0) return false;
        op.hp = Math.min(BreachNet.MAX_HP, op.hp + amount);
        return true;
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

    static boolean barrier(ServerPlayer p, Operator caster, Vec3 at, BreachDevices devices, Kind kind) {
        if (at == null || solid(p, at.add(0, .05, 0))) return false;
        Vec3[] ends = across(p, at, kind == Kind.WARD ? 2.8 : 3.8);
        if (ends == null) return false;
        devices.add(kind, caster.team, p.getUUID(), ends[0], ends[1],
                kind == Kind.WARD ? BreachDevices.WARD_LIFE : BreachDevices.BARRIER_LIFE);
        return true;
    }

    static boolean cast(ServerPlayer p, Operator caster, Map<UUID, Operator> roster, Skill skill, BreachDevices devices) {
        if (skill.smoke() || !live(p, caster) || roster.get(p.getUUID()) != caster || caster.controls.silenced()
                || !caster.agent.skills.contains(skill)) return false;
        Vec3 at = origin(p, skill);
        if (skill.windup() > 0 || skill == Skill.PULL) {
            if (caster.field != null || skill == Skill.SEED && !p.onGround()) return false;
            caster.field = at;
            caster.skills.fieldSkill = skill;
            caster.fieldTicks = skill == Skill.PULL ? PULL_LIFE : skill.windup();
            cue(p, caster, skill, at, caster.fieldTicks, skill != Skill.PULL);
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
                if (!(armor(caster, 20) | caster.controls.cleanseSlow())) return false;
            }
            case CHILL -> area(p, caster, roster, skill, at, false, (other, op) -> {
                slow(op, 40, 2);
                push(other, op, other.position().subtract(at), .42, .12);
                return true;
            });
            case REPEL -> {
                // 镇域覆盖友方治疗/净化与敌方击退/眩晕，不另行消耗自身护甲。
                boolean changed = area(p, caster, roster, skill, at, true, (other, op) ->
                        heal(op, 20) | op.controls.cleanseSlow() | armor(op, 10));
                changed |= area(p, caster, roster, skill, at, false, (other, op) -> {
                    push(other, op, other.position().subtract(at), 1.05, .22);
                    slow(op, 45, 2);
                    op.controls.stun(10);
                    return true;
                });
                if (!changed) return false;
            }
            case HEAL -> {
                if (!area(p, caster, roster, skill, at, true, (other, op) -> {
                    boolean changed = heal(op, 35);
                    if (changed) speed(other, 40, 0);
                    return changed;
                })) return false;
            }
            case SEED -> {
                Vec3 spot = anchored(p, skill);
                if (spot == null || solid(p, spot.add(0, .3, 0))) return false;
                devices.add(Kind.HEAL, caster.team, p.getUUID(), spot.add(0, .3, 0), spot.add(0, .3, 0),
                        BreachDevices.HEAL_LIFE);
                // 装置位置已写入 BreachDevices，后续提示仍取瞄准点。
            }
            case CLEANSE -> {
                if (!area(p, caster, roster, skill, at, true, (other, op) -> {
                    boolean changed = op.controls.cleanse();
                    changed |= other.removeEffect(MobEffects.BLINDNESS);
                    return changed;
                })) return false;
            }
            case SPRINT -> {
                if (!speed(p, 75, 2)) return false;
            }
            case ARC -> area(p, caster, roster, skill, at, false, (other, op) -> {
                silence(op, 20);
                slow(op, 30, 1);
                return true;
            });
            case FADE -> {
                if (!(conceal(caster, 120) | speed(p, 50, 0))) return false;
            }
            case PLATE -> {
                if (!area(p, caster, roster, skill, at, true, (other, op) ->
                        heal(op, 30) | armor(op, 15) | op.controls.cleanseSlow())) return false;
            }
            case FORTIFY -> {
                Vec3 spot = anchored(p, skill);
                if (!barrier(p, caster, spot, devices, Kind.WARD)) return false;
                // 屏障位置由装置列表维护。
            }
            case PING -> area(p, caster, roster, skill, at, false, (other, op) -> {
                op.concealed = 0;
                return reveal(op, 40);
            });
            case RESET -> {
                if (!area(p, caster, roster, skill, at, false, (other, op) -> {
                    boolean changed = op.guard > 0 || op.concealed > 0;
                    op.guard = op.concealed = 0;
                    other.removeEffect(MobEffects.MOVEMENT_SPEED);
                    return changed;
                })) {
                    // 即使范围内没有敌人，也要能拆除无人值守的敌方装置。
                }
                for (var op : roster.values()) {
                    if (op.team != caster.team && op.field != null && op.field.distanceToSqr(at) <= skill.radius()*skill.radius())
                        clearField(op);
                }
                devices.removeEnemyInRange(caster.team, at, skill.radius());
            }
            case SNARE -> {
                Vec3 spot = anchored(p, skill);
                if (spot == null || solid(p, spot.add(0, .3, 0))) return false;
                devices.add(Kind.SENSOR, caster.team, p.getUUID(), spot.add(0, .35, 0), spot.add(0, .35, 0),
                        BreachDevices.SENSOR_LIFE);
                // 传感器位置由装置列表维护。
            }
            case THREAD -> {
                Vec3 spot = anchored(p, skill);
                if (!barrier(p, caster, spot, devices, Kind.BARRIER)) return false;
                // 屏障位置由装置列表维护。
            }
            case TRAP -> {
                Vec3 spot = anchored(p, skill);
                if (spot == null || solid(p, spot.add(0, .3, 0))) return false;
                Vec3 mid = new Vec3(spot.x, spot.y + .25, spot.z);
                if (solid(p, mid)) return false;
                Vec3[] ends = across(p, mid.subtract(0, .55, 0), 4.0);
                if (ends == null) return false;
                // 绊索贴在过道两侧之间，敌方穿行时一次触发；不会对自己人响。
                devices.add(Kind.TETHER, caster.team, p.getUUID(), ends[0], ends[1], BreachDevices.TETHER_LIFE);
                // 绊索位置由装置列表维护。
            }
            case ORBIT -> area(p, caster, roster, skill, at, false, (other, op) -> {
                Vec3 offset = other.position().subtract(at);
                push(other, op, new Vec3(-offset.z, 0, offset.x), .88, .16);
                silence(op, 30);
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
        if (skill == Skill.PULL) {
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
                    case SONAR -> { return reveal(op, 50); }
                    case FREEZE -> { return slow(op, 45, 2); }
                    case SILENCE -> {
                        silence(op, 60);
                        reveal(op, 30);
                        return true;
                    }
                    case ECLIPSE -> {
                        Vec3 eye = other.getEyePosition();
                        if (other.getLookAngle().dot(at.subtract(eye)) <= 0 || (smoke != null && smoke.blocksView(eye, at)))
                            return false;
                        return blind(op, 30);
                    }
                    default -> { return false; }
                }
            });
            cue(p, caster, skill, at, 12, false);
        }
        if (left == 0) clearField(caster);
    }

    private static void announce(ServerLevel level, Map<UUID, Operator> roster, String kind, Vec3 at, int team) {
        var tag = new CompoundTag();
        tag.putString("kind", kind);
        tag.putDouble("x", at.x); tag.putDouble("y", at.y); tag.putDouble("z", at.z);
        tag.putInt("team", team);
        for (var player : level.players()) {
            var member = roster.get(player.getUUID());
            if (member != null && member.online || player.isSpectator()) BreachNet.send(player, "device", tag);
        }
    }

    /** 装置判定：绊索一次触发，声感器在敌方跑动/刚开火时标记，屏障挡弹并拖慢敌方，疗愈场周期治疗友方。 */
    static void tickDevices(ServerLevel level, Map<UUID, Operator> roster, BreachDevices devices, int clock) {
        for (var d : new ArrayList<>(devices.active())) {
            if (d.life <= 0) continue;
            if (d.kind == Kind.TETHER) {
                for (var player : level.players()) {
                    var op = roster.get(player.getUUID());
                    if (!live(player, op) || op.team == d.team) continue;
                    Vec3 feet = player.position();
                    if (feet.y < d.a.y - 1.25 || feet.y > d.a.y + 1.2) continue;
                    if (BreachDevices.distanceToSegmentXZ(feet, d.a, d.b) > .62) continue;
                    slow(op, 70, 3);
                    op.controls.stun(22);
                    reveal(op, 60);
                    announce(level, roster, "tether", d.center(), d.team);
                    d.life = 0;
                    break;
                }
            } else if (d.kind == Kind.SENSOR) {
                if (d.cooldown > 0) continue;
                for (var player : level.players()) {
                    var op = roster.get(player.getUUID());
                    if (!live(player, op) || op.team == d.team || player.isShiftKeyDown() && player.isCrouching()) continue;
                    if (player.position().distanceToSqr(d.a) > BreachDevices.SENSOR_RADIUS * BreachDevices.SENSOR_RADIUS) continue;
                    boolean loud = op.speed > .065 || clock - op.lastFireTick <= 6;
                    if (!loud) continue;
                    reveal(op, 50);
                    d.cooldown = BreachDevices.SENSOR_REFRESH;
                    announce(level, roster, "sensor", d.center(), d.team);
                    break;
                }
            } else if (d.kind == Kind.BARRIER || d.kind == Kind.WARD) {
                double height = d.height();
                boolean pulse = d.kind == Kind.WARD && d.cooldown == 0;
                boolean healed = false;
                for (var player : level.players()) {
                    var op = roster.get(player.getUUID());
                    if (!live(player, op) || player == level.getPlayerByUUID(d.owner)) continue;
                    Vec3 feet = player.position();
                    double distance = BreachDevices.distanceToSegmentXZ(feet, d.a, d.b);
                    if (op.team != d.team) {
                        if (distance <= .66 && feet.y >= d.a.y - .25 && feet.y <= d.a.y + height + 1.1)
                            slow(op, 5, 4); // 65% 阻力，持续刷新；穿越即被明显拖慢，友方不受影响。
                    } else if (pulse && distance <= BreachDevices.WARD_RANGE
                            && Math.abs(feet.y - d.a.y) <= 3.2 && heal(op, 7)) {
                        healed = true;
                    }
                }
                if (pulse && healed) d.cooldown = 12;
            } else if (d.kind == Kind.HEAL && d.cooldown == 0) {
                boolean healed = false;
                for (var player : level.players()) {
                    var op = roster.get(player.getUUID());
                    if (!live(player, op) || op.team != d.team) continue;
                    if (player.position().distanceToSqr(d.a) > 5.2*5.2) continue;
                    if (heal(op, 6)) healed = true;
                }
                d.cooldown = 10;
                if (!healed) continue;
            }
        }
    }
}
