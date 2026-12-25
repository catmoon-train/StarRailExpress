package org.agmas.noellesroles.game.roles.shinjuku;

/** 双方共用一个结界时钟。方向 1 是宿傩，2 是五条；不依赖客户端帧率。 */
public final class DomainClashRules {
    public static final int IDLE = 0, SIGN = 1, CLASH = 2, SURE = 3, BURN = 4;
    public static final int CLASH_TICKS = 270, SURE_TICKS = 90, BURN_TICKS = 100;
    static final int VOID_BIND_TICKS = 14;
    int phase, owner, remaining, pressure;
    double radius = 15, share = .5;
    private int pressing;

    /** 单位圆 x 左侧面积为 π·share。二分求弦，而非按直径线性划分。 */
    public static double chord(double share) {
        if (share <= 0) return -1;
        if (share >= 1) return 1;
        if (share == .5) return 0;
        double lo = -1, hi = 1, target = Math.PI * (share - .5);
        for (int i = 0; i < 28; i++) {
            double x = (lo + hi) / 2;
            if (Math.asin(x) + x * Math.sqrt(1 - x * x) < target) lo = x;
            else hi = x;
        }
        return (lo + hi) / 2;
    }

    boolean open(int side, double distance, int energy) {
        if (energy < 200 || (side != 1 && side != 2)) return false;
        if (phase == SIGN && owner != side) {
            radius = 15;
            set(CLASH, 0, CLASH_TICKS);
        } else if (phase == IDLE && distance <= (side == 1 ? 15 : 12)) {
            radius = side == 1 ? 15 : 12;
            set(SIGN, side, 25);
        } else return false;
        return true;
    }

    private void set(int next, int who, int ticks) {
        phase = next;
        owner = who;
        remaining = ticks;
        pressing = pressure = 0;
        if (next == SURE) share = who == 1 ? 1 : 0;
        else if (next != BURN) share = .5;
    }

    void measure(int red, int blue) {
        if (phase == CLASH && red + blue > 0) share = (double) red / (red + blue);
    }

    void tick(int red, int blue) {
        if (phase == IDLE || red <= 0 || blue <= 0) return;
        if (phase == CLASH) {
            measure(red, blue);
            int side = red >= 4 * blue ? 1 : blue >= 4 * red ? 2 : 0;
            pressure = side == 0 ? 0 : side == pressing ? pressure + 1 : 1;
            pressing = side;
            if (pressure >= 40) {
                set(SURE, side, SURE_TICKS);
                return;
            }
        }
        if (--remaining > 0) return;
        switch (phase) {
            case SIGN -> set(SURE, owner, SURE_TICKS);
            case CLASH, SURE -> set(BURN, 0, BURN_TICKS);
            case BURN -> set(IDLE, 0, 0);
        }
    }

    boolean inside() { return phase == CLASH || phase == SURE; }
    public static boolean voidLocked(int side, int phase, int owner) {
        return side == 1 && phase == SURE && owner == 2;
    }
    boolean voidLocked(int side) { return voidLocked(side, phase, owner); }
    boolean home(int side, double projection) {
        return phase == CLASH && (projection <= radius * chord(share)) == (side == 1);
    }
}
