package org.agmas.noellesroles.role.vigilante;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 微型调查兵的开关缩放、丝滑立体机动物理、瓦斯与虚拟生命伤害数值。 */
public final class OdmScoutPhysics {
    public static final double PLAYER_SCALE = 0.30D;
    public static final double NORMAL_SCALE = 1.00D;
    public static final int TRANSFORM_TICKS = 16;

    public static final float MAX_GAS = 100.0F;
    public static final float LAUNCH_GAS_COST = 8.0F;
    public static final float AIR_HOP_GAS_COST = 8.0F;
    public static final float SURGE_GAS_COST = 20.0F;
    public static final float BLADE_DANCE_GAS_COST = 25.0F;
    public static final float GRAPPLE_GAS_DRAIN_PER_TICK = 0.35F;
    public static final float BOOST_HOLD_EXTRA_DRAIN = 0.75F;
    public static final float GROUND_GAS_REGEN_PER_TICK = 1.4F;
    public static final float AIR_GAS_REGEN_PER_TICK = 0.65F;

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

    public static final int BLADE_BASE_DAMAGE = 5;
    public static final int BLADE_AERIAL_DAMAGE = 7;
    public static final int BLADE_SURGE_DAMAGE = 10;
    public static final int BLADE_DANCE_TICK_DAMAGE = 5;
    public static final int SHARP_BLADE_BONUS = 2;

    public static final double HURTBOX_SIZE = 2.6D;
    public static final double HURTBOX_SEARCH_PAD = 1.6D;
    public static final double KNIFE_VULNERABLE_CLIENT_RANGE = 5.5D;
    public static final float KNIFE_VULNERABLE_SERVER_RANGE = 6.0F;

    private OdmScoutPhysics() {
    }

    /** 开关变身时的三次缓动体型插值（1.0 ↔ 0.30）。 */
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

    /** 按空中/突袭/强化刀片状态计算单次双刃虚拟生命伤害。 */
    public static int resolveBladeDamage(boolean aerialOrFast, boolean surgeBuff, boolean sharpBuff) {
        int base = surgeBuff ? BLADE_SURGE_DAMAGE : (aerialOrFast ? BLADE_AERIAL_DAMAGE : BLADE_BASE_DAMAGE);
        return base + (sharpBuff ? SHARP_BLADE_BONUS : 0);
    }
}
