package org.agmas.noellesroles.game.roles.neutral.director;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.ints.IntSets;

/**
 * 银幕生效区域（前方 20 格、宽 8 格、高 3 格）通用几何计算，以及客户端暴露相机架 ID 缓存（避免 Mixin 引用客户端类）。
 */
public final class DirectorScreenGeometry {

    public static final double LENGTH = 20.0D;
    public static final double HALF_WIDTH = 4.0D;
    public static final double HEIGHT = 3.0D;
    public static final double BOTTOM_TOLERANCE = -0.25D;

    private static volatile IntSet clientRevealedIds = IntSets.EMPTY_SET;
    private static volatile IntSet clientStandIds = IntSets.EMPTY_SET;

    private DirectorScreenGeometry() {
    }

    public static boolean contains(double ox, double oy, double oz, float yaw,
            double px, double py, double pz) {
        double dy = py - oy;
        if (dy < BOTTOM_TOLERANCE || dy > HEIGHT) {
            return false;
        }
        double rad = Math.toRadians(yaw);
        double fx = -Math.sin(rad);
        double fz = Math.cos(rad);
        double rx = -fz;
        double rz = fx;
        double dx = px - ox;
        double dz = pz - oz;
        double forward = dx * fx + dz * fz;
        if (forward < 0.0D || forward > LENGTH) {
            return false;
        }
        double right = dx * rx + dz * rz;
        return Math.abs(right) <= HALF_WIDTH;
    }

    public static void updateClientStandStates(IntSet allIds, IntSet revealedIds) {
        clientStandIds = allIds == null ? IntSets.EMPTY_SET : IntSets.unmodifiable(new IntOpenHashSet(allIds));
        clientRevealedIds = revealedIds == null ? IntSets.EMPTY_SET
                : IntSets.unmodifiable(new IntOpenHashSet(revealedIds));
    }

    public static void clearClientStandStates() {
        clientStandIds = IntSets.EMPTY_SET;
        clientRevealedIds = IntSets.EMPTY_SET;
    }

    public static boolean isClientDirectorStand(int entityId) {
        return clientStandIds.contains(entityId);
    }

    public static boolean isClientStandRevealed(int entityId) {
        return clientRevealedIds.contains(entityId);
    }
}
