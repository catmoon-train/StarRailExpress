package org.agmas.noellesroles.game.modes.breach;

/** 爆破专用控制状态。与伤害减免、技能次数和枪械冷却分开计时，避免药水效果相互覆盖。 */
public final class ControlEffects {
    private int slow, stun, blind, silence;
    private int slowPercent;

    public void reset() { slow = stun = blind = silence = slowPercent = 0; }

    public void tick() {
        if (slow > 0 && --slow == 0) slowPercent = 0;
        if (stun > 0) stun--;
        if (blind > 0) blind--;
        if (silence > 0) silence--;
    }

    /** 强效果覆盖弱效果，续控只延长，不叠乘移速。 */
    public boolean slow(int ticks, int percent) {
        if (ticks <= 0 || percent <= 0) return false;
        boolean changed = slow == 0 || percent > slowPercent || ticks > slow;
        if (percent >= slowPercent || slow == 0) slowPercent = Math.clamp(percent, 0, 75);
        slow = Math.max(slow, ticks);
        return changed;
    }

    public boolean stun(int ticks) {
        if (ticks <= 0 || stun >= ticks) return false;
        stun = ticks;
        return true;
    }

    public boolean blind(int ticks) {
        if (ticks <= 0 || blind >= ticks) return false;
        blind = ticks;
        return true;
    }

    public boolean silence(int ticks) {
        if (ticks <= 0 || silence >= ticks) return false;
        silence = ticks;
        return true;
    }

    public boolean cleanseSlow() {
        if (slow == 0 && slowPercent == 0) return false;
        slow = slowPercent = 0;
        return true;
    }

    /** 净化清除移动限制、失明、眩晕和技能封锁；伤害减免属于独立状态。 */
    public boolean cleanse() {
        boolean changed = slow > 0 || slowPercent > 0 || stun > 0 || blind > 0 || silence > 0;
        reset();
        return changed;
    }

    public int slowTicks() { return slow; }
    public int slowPercent() { return slowPercent; }
    public int stunTicks() { return stun; }
    public int blindTicks() { return blind; }
    public int silenceTicks() { return silence; }
    public boolean stunned() { return stun > 0; }
    public boolean blinded() { return blind > 0; }
    public boolean silenced() { return silence > 0; }

    /** 移动倍率乘数，0.25–1。 */
    public double movementFactor() {
        return slow == 0 ? 1 : 1 - slowPercent / 100.0;
    }
}
