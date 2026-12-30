package org.agmas.noellesroles.role.vigilante;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 微型调查兵的开关缩放、丝滑立体机动物理、瓦斯消耗、碰撞分离与虚拟生命伤害数值。 */
public final class OdmScoutPhysics {
    public static final double PLAYER_SCALE = 0.25D;
    public static final double NORMAL_SCALE = 1.00D;
    public static final int TRANSFORM_TICKS = 16;
    public static final int MINI_MODE_TICKS = 20 * 20;
    public static final int SWITCH_COOLDOWN_TICKS = 40 * 20;

    public static final float MAX_GAS = 100.0F;
    public static final float LAUNCH_GAS_COST = 10.0F;
    public static final float AIR_HOP_GAS_COST = 10.0F;
    public static final float GROUND_TAKEOFF_GAS_COST = 10.0F;
    public static final float SURGE_GAS_COST = 25.0F;
    public static final float BLADE_DANCE_GAS_COST = 31.25F;
    public static final float GRAPPLE_GAS_DRAIN_PER_TICK = 0.4375F;
    public static final float BOOST_HOLD_EXTRA_DRAIN = 0.9375F;
    public static final float GROUND_GAS_REGEN_PER_TICK = 1.4F * 0.85F;
    public static final float AIR_GAS_REGEN_PER_TICK = 0.65F * 0.85F;

    public static final double GRAPPLE_RANGE = 32.0D;
    public static final int MAX_GRAPPLE_TICKS = 140;
    public static final double AUTO_RELEASE_DIST = 1.6D;

    public static final double MAX_SWING_SPEED = 1.25D;
    public static final double MAX_BOOST_SWING_SPEED = 1.52D;
    public static final double PULL_ACCEL = 0.28D;
    public static final double SWING_TANGENT_ACCEL = 0.22D;
    public static final double BOOST_HOLD_ACCEL = 0.24D;
    public static final double AIR_CONTROL_ACCEL = 0.085D;
    public static final double AIR_MAX_HORIZONTAL = 0.72D;

    public static final int BLADE_BASE_DAMAGE = 3;
    public static final int BLADE_AERIAL_DAMAGE = 5;
    public static final int BLADE_SURGE_DAMAGE = 7;
    public static final int BLADE_DANCE_FIRST_DAMAGE = 4;
    public static final int BLADE_DANCE_SECOND_DAMAGE = 3;
    public static final int SHARP_BLADE_BONUS = 1;
    public static final float PSYCHO_DAMAGE_MULTIPLIER = 1.5F;
    static final float FINAL_DAMAGE_MULTIPLIER = 0.6F;
    static final int PSYCHO_COMBO_FIRST_DAMAGE = 5;
    static final int PSYCHO_COMBO_SECOND_DAMAGE = 6;
    static final int PSYCHO_COMBO_FINISHER_DAMAGE = 9;

    public static final int KILL_COOLDOWN_TICKS = 10 * 20;
    public static final int BLADE_DANCE_COOLDOWN_TICKS = 12 * 20;

    public static final double HURTBOX_SIZE = 2.6D;
    public static final double HURTBOX_SEARCH_PAD = 1.6D;
    public static final double GUN_HURTBOX_WIDTH = (HURTBOX_SIZE + 0.30D) * 1.30D;
    static final double GUN_HURTBOX_HEIGHT = HURTBOX_SIZE * 1.30D;
    public static final double KNIFE_VULNERABLE_CLIENT_RANGE = 5.5D;
    public static final float KNIFE_VULNERABLE_SERVER_RANGE = 6.0F;

    private OdmScoutPhysics() {
    }

    /** 在正常体型与微型体型之间做三次缓动插值。 */
    public static double transformScale(float progress, boolean toMini) {
        double t = Math.max(0.0D, Math.min(1.0D, progress));
        double smooth = t * t * (3.0D - 2.0D * t);
        double from = toMini ? NORMAL_SCALE : PLAYER_SCALE;
        double to = toMini ? PLAYER_SCALE : NORMAL_SCALE;
        return from + (to - from) * smooth;
    }

    /** 放大被攻击时的受击判定框，同时保底不小于原包围盒。 */
    public static AABB expandedHurtbox(AABB baseBox) {
        AABB expanded = AABB.ofSize(baseBox.getCenter(), HURTBOX_SIZE, HURTBOX_SIZE, HURTBOX_SIZE);
        return expanded.minmax(baseBox);
    }

    public static AABB gunHurtbox(AABB baseBox) {
        return AABB.ofSize(baseBox.getCenter(), GUN_HURTBOX_WIDTH, GUN_HURTBOX_HEIGHT, GUN_HURTBOX_WIDTH)
                .minmax(baseBox);
    }

    /** 推进一 tick 瓦斯消耗或恢复，并夹紧到合法范围。 */
    public static float stepGas(float currentGas, boolean grappling, boolean boostHold,
            boolean onGround, boolean infiniteGas) {
        float next;
        if (grappling) {
            float drain = GRAPPLE_GAS_DRAIN_PER_TICK + (boostHold ? BOOST_HOLD_EXTRA_DRAIN : 0.0F);
            next = infiniteGas ? currentGas : currentGas - drain;
        } else {
            float regen = onGround ? GROUND_GAS_REGEN_PER_TICK : AIR_GAS_REGEN_PER_TICK;
            next = currentGas + regen;
        }
        return Math.max(0.0F, Math.min(MAX_GAS, next));
    }

    /** 计算高灵活度双钢索牵引与横向圆弧摆荡合成速度（支持按住空格加压喷射）。 */
    public static Vec3 computeAgileSwingVelocity(Vec3 currentVel, Vec3 playerCenter, Vec3 anchorCenter,
            Vec3 lookDir, float strafeInput, float forwardInput, boolean boostHold) {
        Vec3 toAnchorVec = anchorCenter.subtract(playerCenter);
        double dist = toAnchorVec.length();
        Vec3 toAnchor = dist > 1.0E-4D ? toAnchorVec.scale(1.0D / dist) : new Vec3(0.0D, 1.0D, 0.0D);

        double pullFactor = dist < 3.6D ? Math.max(0.28D, dist / 3.6D) : 1.0D;
        double forwardScale = 1.0D + forwardInput * 0.35D;
        Vec3 pull = toAnchor.scale(PULL_ACCEL * pullFactor * Math.max(0.45D, forwardScale));

        Vec3 lookNorm = lookDir.lengthSqr() > 1.0E-6D ? lookDir.normalize() : new Vec3(0.0D, 0.0D, 1.0D);
        double rightLen = Math.hypot(lookNorm.x, lookNorm.z);
        Vec3 right = rightLen > 1.0E-4D
                ? new Vec3(-lookNorm.z / rightLen, 0.0D, lookNorm.x / rightLen)
                : new Vec3(1.0D, 0.0D, 0.0D);

        Vec3 tangentSteer = Vec3.ZERO;
        if (Math.abs(strafeInput) > 1.0E-4F) {
            Vec3 rawSide = right.scale(strafeInput);
            Vec3 tangent = rawSide.subtract(toAnchor.scale(rawSide.dot(toAnchor)));
            if (tangent.lengthSqr() > 1.0E-6D) {
                tangentSteer = tangent.normalize().scale(SWING_TANGENT_ACCEL);
            }
        }
        if (Math.abs(forwardInput) > 1.0E-4F) {
            Vec3 forwardSteer = lookNorm.scale(forwardInput * SWING_TANGENT_ACCEL * 0.45D);
            tangentSteer = tangentSteer.add(forwardSteer);
        }

        Vec3 boost = boostHold
                ? lookNorm.add(0.0D, 0.14D, 0.0D).normalize().scale(BOOST_HOLD_ACCEL)
                : Vec3.ZERO;

        Vec3 next = currentVel.scale(0.96D).add(pull).add(tangentSteer).add(boost);
        double cap = boostHold ? MAX_BOOST_SWING_SPEED : MAX_SWING_SPEED;
        double speedSq = next.lengthSqr();
        if (speedSq > cap * cap) {
            next = next.scale(cap / Math.sqrt(speedSq));
        }
        return next;
    }

    /** 小型模式未挂索时的空中气动微操：增强空中转向灵活性并轻微缓解下坠。 */
    public static Vec3 computeAirControlVelocity(Vec3 currentVel, Vec3 lookDir,
            float strafeInput, float forwardInput) {
        Vec3 lookNorm = lookDir.lengthSqr() > 1.0E-6D ? lookDir.normalize() : new Vec3(0.0D, 0.0D, 1.0D);
        double flatLen = Math.hypot(lookNorm.x, lookNorm.z);
        Vec3 forwardFlat = flatLen > 1.0E-4D
                ? new Vec3(lookNorm.x / flatLen, 0.0D, lookNorm.z / flatLen)
                : new Vec3(0.0D, 0.0D, 1.0D);
        Vec3 right = new Vec3(-forwardFlat.z, 0.0D, forwardFlat.x);

        Vec3 steer = Vec3.ZERO;
        if (Math.abs(strafeInput) > 1.0E-4F || Math.abs(forwardInput) > 1.0E-4F) {
            Vec3 desired = right.scale(strafeInput).add(forwardFlat.scale(forwardInput));
            if (desired.lengthSqr() > 1.0E-6D) {
                steer = desired.normalize().scale(AIR_CONTROL_ACCEL);
            }
        }

        double vx = currentVel.x + steer.x;
        double vz = currentVel.z + steer.z;
        double horizSq = vx * vx + vz * vz;
        double minCap = Math.max(AIR_MAX_HORIZONTAL, Math.hypot(currentVel.x, currentVel.z));
        if (horizSq > minCap * minCap && horizSq > 1.0E-6D) {
            double scale = minCap / Math.sqrt(horizSq);
            vx *= scale;
            vz *= scale;
        }
        double vy = currentVel.y > -0.35D ? currentVel.y : currentVel.y * 0.92D;
        return new Vec3(vx, vy, vz);
    }

    /** 所有加成先结算为整数，再统一应用最终伤害倍率。 */
    private static int reducedDamage(int damage) {
        return Math.round(damage * FINAL_DAMAGE_MULTIPLIER);
    }

    /** 按空中/突袭/刀片强化/疯魔状态计算双刃单次虚拟生命伤害。 */
    public static int resolveBladeDamage(boolean aerialOrFast, boolean surgeBuff,
            boolean sharpBuff, boolean psychoActive) {
        int base = surgeBuff ? BLADE_SURGE_DAMAGE : (aerialOrFast ? BLADE_AERIAL_DAMAGE : BLADE_BASE_DAMAGE);
        int raw = base + (sharpBuff ? SHARP_BLADE_BONUS : 0);
        return reducedDamage(psychoActive ? Math.round(raw * PSYCHO_DAMAGE_MULTIPLIER) : raw);
    }

    /** 疯魔三段连招的基础值及加成统一在最后折算。 */
    public static int resolvePsychoComboDamage(int comboStep, boolean surgeBuff, boolean sharpBuff) {
        int base = switch (Math.floorMod(comboStep, 3)) {
            case 0 -> PSYCHO_COMBO_FIRST_DAMAGE;
            case 1 -> PSYCHO_COMBO_SECOND_DAMAGE;
            default -> PSYCHO_COMBO_FINISHER_DAMAGE;
        };
        if (surgeBuff) {
            base += 3;
        }
        if (sharpBuff) {
            base += 2;
        }
        return reducedDamage(base);
    }

    /** Shift+左键回旋刃舞两段脉冲虚拟生命伤害。 */
    public static int resolveBladeDanceDamage(boolean firstPulse, boolean sharpBuff, boolean psychoActive) {
        int base = firstPulse ? BLADE_DANCE_FIRST_DAMAGE : BLADE_DANCE_SECOND_DAMAGE;
        int raw = base + (sharpBuff ? SHARP_BLADE_BONUS : 0);
        return reducedDamage(psychoActive ? Math.round(raw * PSYCHO_DAMAGE_MULTIPLIER) : raw);
    }

    /** 计算玩家碰撞时「把自身推离对方」的水平单位向量。 */
    public static Vec3 computeBumpSeparation(Vec3 selfPos, Vec3 otherPos, Vec3 fallbackDir) {
        double dx = selfPos.x - otherPos.x;
        double dz = selfPos.z - otherPos.z;
        double len = Math.hypot(dx, dz);
        if (len > 1.0E-4D) {
            return new Vec3(dx / len, 0.0D, dz / len);
        }
        double fx = fallbackDir.x;
        double fz = fallbackDir.z;
        double flen = Math.hypot(fx, fz);
        if (flen > 1.0E-4D) {
            return new Vec3(fx / flen, 0.0D, fz / flen);
        }
        return new Vec3(1.0D, 0.0D, 0.0D);
    }
}
