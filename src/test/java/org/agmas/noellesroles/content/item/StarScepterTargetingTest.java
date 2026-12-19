package org.agmas.noellesroles.content.item;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.item.StarScepterTargeting.Candidate;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StarScepterTargetingTest {

    private static final double INF = Double.POSITIVE_INFINITY;
    private static final Vec3 EYE = new Vec3(0.0D, 1.62D, 0.0D);
    private static final Vec3 LOOK = new Vec3(0.0D, 0.0D, 1.0D);

    @Test void rayHitDistanceMeasuresEntryIntoBoxAndMissesBesideOrBehind() {
        AABB inFront = new AABB(-0.3D, 0.0D, 9.7D, 0.3D, 1.8D, 10.3D);
        assertEquals(9.7D, StarScepterTargeting.rayHitDistance(EYE, LOOK, inFront), 1e-6D);

        AABB beside = new AABB(1.0D, 0.0D, 9.0D, 2.0D, 1.8D, 11.0D);
        assertTrue(Double.isInfinite(StarScepterTargeting.rayHitDistance(EYE, LOOK, beside)));

        AABB behind = new AABB(-0.3D, 0.0D, -10.3D, 0.3D, 1.8D, -9.7D);
        assertTrue(Double.isInfinite(StarScepterTargeting.rayHitDistance(EYE, LOOK, behind)));
    }

    @Test void pointerTargetWinsOverCloserCandidateInsideCone() {
        // 候选 0：指针正指着的远处玩家（射线命中 20 格）
        // 候选 1：更近、略偏但在锥形内的玩家
        assertEquals(0, StarScepterTargeting.pick(List.of(
                new Candidate(20.0D, 0.99D, 20.0D),
                new Candidate(INF, 0.999D, 3.0D))));
    }

    @Test void overlappingPlayersOnSameRayPickNearest() {
        assertEquals(1, StarScepterTargeting.pick(List.of(
                new Candidate(18.0D, 0.999D, 18.5D),
                new Candidate(6.5D, 0.995D, 7.0D))));
    }

    @Test void coneFallbackPicksSmallestAngleThenNearest() {
        assertEquals(0, StarScepterTargeting.pick(List.of(
                new Candidate(INF, 0.999D, 8.0D),
                new Candidate(INF, 0.95D, 2.0D))));
        // 夹角相同（重叠在同一条判定线上）：取最近
        assertEquals(1, StarScepterTargeting.pick(List.of(
                new Candidate(INF, 0.99D, 8.0D),
                new Candidate(INF, 0.99D, 2.0D))));
    }

    @Test void nothingInsideConeReturnsNoTarget() {
        assertEquals(-1, StarScepterTargeting.pick(List.of(
                new Candidate(INF, StarScepterTargeting.CONE_MIN_DOT, 2.0D),
                new Candidate(INF, 0.5D, 5.0D))));
        assertEquals(-1, StarScepterTargeting.pick(List.of()));
    }
}
