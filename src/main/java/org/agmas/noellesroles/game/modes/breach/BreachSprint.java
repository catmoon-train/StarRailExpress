package org.agmas.noellesroles.game.modes.breach;

import net.minecraft.world.entity.player.Player;

/** 每个玩家独立的起跑进度。两端只在玩家移动帧推进，渲染采样不改变计时。 */
public final class BreachSprint {
    static final int RECOVERY_TICKS = 6, RAMP_TICKS = 8;
    private int blockedUntil, runningTicks;
    public final BreachFootwork footwork = new BreachFootwork();

    public interface Access {
        BreachSprint breach$sprint();
    }

    public static BreachSprint of(Player player) {
        return ((Access) player).breach$sprint();
    }

    public static void interrupt(Player player) {
        of(player).shot(player.tickCount);
        if (player.isSprinting()) player.setSprinting(false);
    }

    void shot(int tick) {
        runningTicks = 0;
        blockedUntil = tick + RECOVERY_TICKS;
    }

    public void reset() {
        blockedUntil = runningTicks = 0;
        footwork.reset();
    }

    public boolean blocked(int tick) { return tick < blockedUntil; }

    /** 在原版读取疾跑键后、实际移动前调用；按住疾跑也不能跳过开火恢复期。 */
    public boolean advance(int tick, boolean sprinting) {
        if (!sprinting || blocked(tick)) {
            runningTicks = 0;
            return false;
        }
        runningTicks = Math.min(RAMP_TICKS + 1, runningTicks + 1);
        return true;
    }

    public float progress(float partial) {
        float t = Math.clamp((runningTicks - 1 + partial) / RAMP_TICKS, 0f, 1f);
        return t*t*(3f-2f*t);
    }

    /** SRE 步行速度为疾跑的 0.07 / 0.10，只渐变这部分差值，保留装备和技能倍率。 */
    public float speedFactor() {
        return .7f + .3f * progress(1);
    }
}
