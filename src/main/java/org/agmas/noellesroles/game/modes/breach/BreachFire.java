package org.agmas.noellesroles.game.modes.breach;

import org.agmas.noellesroles.game.modes.breach.Arsenal.Recoil;

/** 客户端预演与服务端判定分别持有实例。用各自的刻时钟，不接受客户端时间或命中数据。 */
public final class BreachFire {
    public record Shot(int chain, boolean ads, Recoil offset, Recoil kick) {}

    private final double[] next = new double[2];
    private Arsenal weapon;
    private int shots, last = -100, aimSince, aimUntil = -1;
    private Recoil start = Recoil.ZERO, end = Recoil.ZERO;

    public void reset() {
        lower();
        next[0] = next[1] = 0;
        last = -100;
    }

    /** 切枪与换弹清除据枪和后坐，但不能切走再切回跳过栓动间隔。 */
    public void lower() {
        aimUntil = -1;
        weapon = null;
        shots = 0;
        start = end = Recoil.ZERO;
    }

    public void aim(boolean held, int tick) {
        if (held && tick > aimUntil) aimSince = tick;
        aimUntil = held ? tick + 6 : -1;
    }

    public boolean aimed(Arsenal gun, int tick) {
        return gun != null && tick <= aimUntil && tick - aimSince >= gun.kind.aimTicks;
    }

    public int delay(Arsenal gun, int tick) {
        return Math.max(last == tick ? 1 : 0, (int)Math.ceil(next[gun.slot()] - tick - 1e-8));
    }

    public int bloom(int tick) {
        return weapon == null ? 0 : weapon.recoveredChain(shots, tick-last);
    }

    public Recoil offset(double tick) {
        if (weapon == null) return Recoil.ZERO;
        double age = Math.max(0, tick-last);
        float k = weapon.recovery(shots, age);
        // 一刻内平滑抬枪，保持下一发的相机位置与服务器弹道起点一致。
        if (age >= 1) return end.scale(k);
        float t = (float)(1 - age);
        return new Recoil(end.pitch() + (start.pitch()-end.pitch())*t*t,
                end.yaw() + (start.yaw()-end.yaw())*t*t);
    }

    public Shot trigger(Arsenal gun, int tick, boolean crouching) {
        if (delay(gun, tick) > 0) return null;
        if (weapon != null && weapon != gun) lower();
        int chain = bloom(tick);
        boolean ads = aimed(gun, tick);
        start = offset(tick);
        weapon = gun;
        shots = chain + 1;
        float control = (ads ? .72f : 1f) * (crouching ? .82f : 1f);
        Recoil goal = gun.recoil(shots).scale(control);
        // 回正中续射、开关镜或改变姿态时，不能一发跨越横摆的两端。
        // 正常连射的相邻点在步长内，直接使用曲线值，不累计浮点误差。
        float lateral = 1.05f * control;
        float vertical = (gun.automatic ? 1f : 1.6f) * control;
        end = new Recoil(Math.clamp(goal.pitch(), start.pitch()-vertical, start.pitch()+vertical),
                Math.clamp(goal.yaw(), start.yaw()-lateral, start.yaw()+lateral));
        // 仅连续射击保留不足一刻的余数。暂停后不得积攒多发，单刻也不能重复发射。
        double due = next[gun.slot()];
        next[gun.slot()] = (tick - due < 1 ? due : tick) + gun.period(chain, ads);
        last = tick;
        return new Shot(chain, ads, start, end);
    }

    /** 校正最近一次预测的终点，不重启枪口动作或延长回正时间。 */
    public void confirm(Arsenal gun, int chain, Recoil kick) {
        if (weapon != gun) return;
        shots = chain + 1;
        end = kick;
    }
}
