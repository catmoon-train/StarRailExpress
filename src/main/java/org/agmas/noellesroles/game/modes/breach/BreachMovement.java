package org.agmas.noellesroles.game.modes.breach;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** 地面速度以格/刻为单位。只接管主动移动，位移技能和碰撞仍由原版处理。 */
public final class BreachMovement {
    public static final double BLADE_SPEED = 4.75 / 20;
    public static final double WALK = .52;
    public final BreachFootwork footwork = new BreachFootwork();
    private Vec3 step = Vec3.ZERO, drift = Vec3.ZERO;
    private boolean walking;
    private double aimSpeed = 1, controlFactor = 1;
    private boolean stunned;
    private int tagged;
    private double slow;
    private int air, landing;

    public interface Access {
        BreachMovement breach$motion();
    }

    public static BreachMovement of(Player player) { return ((Access)player).breach$motion(); }
    public void reset() {
        step = drift = Vec3.ZERO;
        walking = false;
        aimSpeed = 1;
        controlFactor = 1;
        stunned = false;
        tagged = air = landing = 0;
        footwork.reset();
    }

    public void stance(boolean walk, double aim) {
        walking = walk;
        aimSpeed = aim;
    }
    /** 服务端与本地状态包共同下发，限制来自独立控制状态而不是药水。 */
    public void controls(double factor, boolean stunned) {
        controlFactor = Math.clamp(factor, .25, 1);
        this.stunned = stunned;
    }

    /** 续命中只刷新，不把减速连乘。与技能减速分开，不添加或清除药水。 */
    public void tag(double strength) {
        slow = Math.max(slowdown(), Math.clamp(strength, 0, .75));
        tagged = 8;
    }

    private double slowdown() { return slow * Math.min(1, tagged / 5.0); }

    public void tick(boolean grounded) {
        footwork.tick(grounded);
        if (tagged > 0) tagged--;
    }

    /** 每个移动帧结束后采样。跨台阶的短暂离地不会触发完整的落地惩罚。 */
    public void surface(boolean grounded) {
        if (!grounded) {
            air++;
            landing = air >= 3 ? 4 : 1;
        } else {
            if (air == 0 && landing > 0) landing--;
            air = 0;
        }
    }

    public double landing() { return landing * landing / 16.0; }
    public double speed() { return step.horizontalDistance(); }

    public Vec3 ground(Vec3 previous, Vec3 input, float yaw, double fullSpeed, boolean crouching) {
        double pace = Math.min(aimSpeed, crouching ? .42 : walking ? WALK : 1);
        double limit = fullSpeed * pace * footwork.movement() * (1 - slowdown()) * controlFactor;
        if (stunned) return Vec3.ZERO;
        Vec3 flat = previous.multiply(1, 0, 1);
        Vec3 wish = input.multiply(1, 0, 1).normalize().yRot((float)-Math.toRadians(yaw)).scale(limit);
        // 松键三刻收稳，直接反向先刹停；直角转向则平滑混合两个方向。
        boolean reverse = flat.dot(wish) < -.7 * flat.horizontalDistance() * limit;
        boolean stop = reverse || wish.horizontalDistanceSqr() < 1e-8;
        Vec3 target = stop ? Vec3.ZERO : wish;
        double response = reverse ? .72 : stop ? .58 : .33;
        Vec3 next = flat.lerp(target, response);
        double snap = .1 * Math.max(limit, fullSpeed * .25);
        return next.distanceToSqr(target) <= snap * snap ? target : next;
    }

    /** 上一帧实际位移用于下一帧加速，摩擦后的余速仅用于识别外加冲量。 */
    public Vec3 steer(Player player, Vec3 input) {
        Vec3 velocity = player.getDeltaMovement();
        if (stunned) {
            player.setDeltaMovement(0, velocity.y, 0);
            return Vec3.ZERO;
        }
        if (!player.onGround()) {
            Vec3 airInput = footwork.scaleInput(input);
            double scale = .5 / Math.max(1, airInput.horizontalDistance());
            return airInput.multiply(scale, 1, scale);
        }
        if (velocity.subtract(drift).horizontalDistanceSqr() > .025*.025 || velocity.horizontalDistanceSqr() > .32*.32)
            return Vec3.ZERO;
        Vec3 next = ground(step, input, player.getYRot(), BreachMode.runSpeed(player), player.isShiftKeyDown());
        player.setDeltaMovement(next.x, velocity.y, next.z);
        return Vec3.ZERO;
    }

    public void moved(Player player, Vec3 from) {
        step = player.position().subtract(from);
        drift = player.getDeltaMovement();
        surface(player.onGround());
    }
}
