package org.agmas.noellesroles.game.modes.breach;

import net.minecraft.world.phys.Vec3;

/** 普通跳跃的落地恢复和急停。垂直速度、技能施加的额外冲量不计入移动输入。 */
public final class BreachFootwork {
    public static final double STOP_RATE = 1.15 * 1.10;
    private static final int LAND_TICKS = 4, RECOVER_TICKS = 20;
    private int grounded = RECOVER_TICKS, repeats;
    private boolean held;

    void reset() {
        grounded = RECOVER_TICKS;
        repeats = 0;
        held = false;
    }

    public void tick(boolean onGround) {
        if (!onGround || grounded == RECOVER_TICKS) return;
        grounded++;
        if (grounded == RECOVER_TICKS) repeats = 0;
    }

    /** 只接受落地后的新按键，空中提前按住不会在落地时补跳。 */
    public boolean jumpInput(boolean down, boolean onGround) {
        boolean pressed = down && !held;
        held = down;
        return pressed && onGround && ready();
    }

    public boolean ready() { return grounded >= LAND_TICKS; }

    public void jumped() {
        if (grounded < RECOVER_TICKS) repeats = Math.min(3, repeats + 1);
        grounded = 0;
    }

    /** 迅速重复起跳时保留完整惩罚，落地半秒后逐步恢复。 */
    public double movement() {
        double penalty = Math.min(1, (RECOVER_TICKS - grounded) / 10.0);
        return 1 - repeats * .2 * penalty;
    }

    /** 在缩放前处理斜向输入，否则原版对长度大于 1 的向量归一化会抵消部分惩罚。 */
    public Vec3 scaleInput(Vec3 input) {
        if (repeats == 0) return input;
        double scale = movement() / Math.max(1, input.horizontalDistance());
        return input.multiply(scale, 1, scale);
    }

    public static boolean braking(Vec3 velocity, Vec3 input, float yaw) {
        // 不截断冲刺、滑行、击退等独立冲量。
        double speed2 = velocity.horizontalDistanceSqr();
        if (velocity.y > 0 || speed2 < 1e-8 || speed2 > .25*.25) return false;
        if (input.horizontalDistanceSqr() < 1e-8) return true;
        Vec3 direction = input.yRot((float)-Math.toRadians(yaw));
        return velocity.x*direction.x + velocity.z*direction.z < -1e-6;
    }

    /** 原版下一帧仍会乘一次地面摩擦 q，仅补足让总衰减达到 q^STOP_RATE 的部分。 */
    public static double brakeFactor(float friction) {
        return Math.pow(Math.clamp(friction*.91, 0, 1), STOP_RATE - 1);
    }
}
