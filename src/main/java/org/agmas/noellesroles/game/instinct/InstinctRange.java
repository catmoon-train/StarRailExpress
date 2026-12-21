package org.agmas.noellesroles.game.instinct;

/** 区块视距按水平距离换算，不能用客户端的实体距离滑块作为上限。 */
public final class InstinctRange {
    public static final int UPDATE_TICKS = 4;

    private InstinctRange() {}

    static double radius(int viewChunks, double multiplier) {
        double blocks = viewChunks * 16.0;
        double radius = blocks * Math.max(1.0, multiplier);
        return Double.isFinite(radius) ? radius : blocks * 1.5;
    }

    public static boolean contains(double radius, double dx, double dz) {
        return radius > 0 && dx * dx + dz * dz <= radius * radius;
    }
}
