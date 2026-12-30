package io.wifi.starrailexpress.client.particle;

import io.wifi.starrailexpress.client.particle.NianEffects.Kind;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NianEffectsTest {
    private static final Vec3 SOUTH = new Vec3(0, 0, 1);

    private static List<Vec3> frame(Kind kind, Vec3 facing, int reach, int age) {
        List<Vec3> points = new ArrayList<>();
        NianEffects.sample(kind, facing, reach, age, (ink, p, v) -> points.add(p));
        return points;
    }

    @Test
    void threeCurvedTrailsSweepAcrossTheLowerViewAndMirrorAtEveryYaw() {
        for (int yaw : new int[]{0, 45, 90, 180, -90}) {
            Vec3 f = Vec3.directionFromRotation(0, yaw);
            Vec3 right = new Vec3(-f.z, 0, f.x);
            List<Vec3> sweep = new ArrayList<>();
            for (int age = 0; age < Kind.CLAW.ticks; age++) {
                var r = frame(Kind.CLAW, f, 0, age);
                var l = frame(Kind.CLAW_LEFT, f, 0, age);
                assertEquals(r.size(), l.size());
                assertEquals(0, r.size() % 3);
                for (int i = 0; i < r.size(); i++) {
                    var a = r.get(i);
                    var b = l.get(i);
                    assertTrue(a.dot(f) > 0 && a.length() < 3.5);
                    assertEquals(a.dot(f), b.dot(f), 1e-6);
                    assertEquals(a.dot(right), -b.dot(right), 1e-6);
                    assertEquals(a.y, b.y, 1e-6);
                    if (i % 3 != 0) assertTrue(a.y > r.get(i - 1).y);
                }
                sweep.addAll(r);
            }
            var start = sweep.getFirst();
            var middle = sweep.get(sweep.size() / 2);
            var end = sweep.getLast();
            assertTrue(start.dot(right) > 0 && end.dot(right) < 0);
            assertTrue(middle.dot(f) > Math.max(start.dot(f), end.dot(f)));
            assertTrue(end.y < 1 && end.y < start.y);
        }
        assertTrue(frame(Kind.CLAW, SOUTH, 0, 0).getFirst().x < 0);
        assertTrue(frame(Kind.CLAW, SOUTH, 0, 2).size() > frame(Kind.CLAW, SOUTH, 0, 0).size());
    }

    @Test
    void warningNeverExceedsTheLastClearStepEvenWhenBlockedImmediately() {
        for (int reach : new int[]{-1, 0, 1, 5, 8, 999}) {
            int limit = Math.clamp(reach, 0, 8);
            for (int age = 0; age < Kind.CHARGE.ticks; age++) {
                var points = frame(Kind.CHARGE, SOUTH, reach, age);
                assertTrue(points.stream().allMatch(p -> p.z >= 0 && p.z <= limit && Math.abs(p.x) < .3));
                if (age == 0) assertTrue(points.stream().anyMatch(p -> p.z == limit));
            }
        }
    }

    @Test
    void gunBloomIsBoundedMulticolorAndLeavesGoldTrails() {
        var colors = java.util.EnumSet.noneOf(NianEffects.Ink.class);
        int count = 0;
        for (int age = -1; age <= NianEffects.BLOOM_TICKS; age++) {
            var frame = new ArrayList<NianEffects.Ink>();
            NianEffects.sampleFirework(age, (ink, pos, velocity) -> {
                frame.add(ink);
                assertTrue(pos.length() <= 1.5);
                assertTrue(velocity.length() <= .121);
            });
            if (age < 0 || age == NianEffects.BLOOM_TICKS) assertTrue(frame.isEmpty());
            else {
                assertTrue(frame.size() <= 32 && !frame.isEmpty());
                if (age > 5) assertTrue(frame.stream().allMatch(ink -> ink == NianEffects.Ink.GOLD));
            }
            colors.addAll(frame);
            count += frame.size();
        }
        assertTrue(colors.containsAll(List.of(NianEffects.Ink.STAR, NianEffects.Ink.ROSE, NianEffects.Ink.JADE, NianEffects.Ink.GOLD)));
        assertTrue(count <= 140);
    }

    @Test
    void waveReachesSixBlocksAndAllEffectsHaveBoundedLifetimesAndCost() {
        double radius = 0;
        for (Kind kind : Kind.values()) {
            assertTrue(frame(kind, SOUTH, 8, -1).isEmpty());
            assertTrue(frame(kind, SOUTH, 8, kind.ticks).isEmpty());
            int total = 0;
            for (int age = 0; age < kind.ticks; age++) {
                var points = frame(kind, SOUTH, 8, age);
                assertTrue(points.size() <= 32);
                total += points.size();
                if (kind == Kind.ROAR) {
                    double next = points.getFirst().horizontalDistance();
                    assertTrue(next > radius);
                    for (Vec3 point : points) assertEquals(next, point.horizontalDistance(), 1e-6);
                    radius = next;
                }
            }
            assertTrue(total > 0 && total <= 140);
        }
        assertEquals(6, radius, 1e-6);
    }
}
