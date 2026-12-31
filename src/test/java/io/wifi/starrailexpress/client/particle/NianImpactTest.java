package io.wifi.starrailexpress.client.particle;

import io.wifi.starrailexpress.client.model.entity.NianHunterPose;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianCombatFx.Impact;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NianImpactTest {
    @Test void directionsUseMinecraftYawAndPointTowardTheSource() {
        assertEquals(0, NianImpactState.angle(new Vec3(0, 0, 1), 0), 1e-5);
        assertEquals(Math.PI / 2, NianImpactState.angle(new Vec3(-1, 0, 0), 0), 1e-5);
        assertEquals(-Math.PI / 2, NianImpactState.angle(new Vec3(1, 0, 0), 0), 1e-5);
        assertEquals(Math.PI, Math.abs(NianImpactState.angle(new Vec3(0, 0, -1), 0)), 1e-5);
        assertEquals(Math.PI / 2, NianImpactState.angle(new Vec3(0, 0, -1), 450), 1e-5);
        assertEquals(0, NianImpactState.angle(Vec3.ZERO, 210), 1e-5);
    }

    @Test void edgeMarksStayOnScreenAndLeaveTheCenterClearEvenInNarrowWindows() {
        for (int width : new int[]{220, 480, 1280}) {
            int height = 300;
            for (int i = 0; i < 48; i++) {
                float angle = (float) (i * Math.TAU / 48);
                var edge = NianImpact.place(width, height, angle, true);
                var hit = NianImpact.place(width, height, angle, false);
                double x = Math.sin(angle), y = -Math.cos(angle);
                double distance = (edge.x() - width / 2f) * x + (edge.y() - height / 2f) * y;
                assertTrue(distance > Math.min(width, height) * .28);
                assertTrue(Math.hypot(hit.x() - width / 2f, hit.y() - height / 2f) < distance / 2);
                double dx = (Math.abs(y) * 64 + Math.abs(x) * 30) * edge.scale();
                double dy = (Math.abs(x) * 64 + Math.abs(y) * 30) * edge.scale();
                assertTrue(edge.x() >= dx && edge.x() + dx <= width);
                assertTrue(edge.y() >= dy && edge.y() + dy <= height);
            }
        }
    }

    @Test void firingAloneNeverProducesHitFeedbackAndSwitchingItemsOnlyEndsTheRecoil() {
        var fx = new NianImpactState();
        fx.fired(100);
        assertEquals(38, fx.recoilAge(138));
        assertTrue(fx.marks.isEmpty());
        assertEquals(0f, fx.fov(138));
        assertEquals(-1, fx.recoilAge(100 + NianHunterPose.RECOIL_MS));
        fx.contact(Impact.SHOT, false, 0, 140, true);
        fx.cancelRecoil();
        assertEquals(-1, fx.recoilAge(141));
        assertTrue(fx.fov(178) < 0);
        fx.tick(385);
        assertTrue(fx.empty());
    }

    @Test void simultaneousFireKeepsTwoDirectionsButOnlyOneSoundAndOneCameraPulse() {
        var fx = new NianImpactState();
        assertTrue(fx.contact(Impact.SHOT, true, 3.13f, 0, true));
        assertFalse(fx.contact(Impact.SHOT, true, -3.13f, 5, true));
        assertEquals(1, fx.marks.size());
        assertTrue(fx.contact(Impact.SHOT, false, 0, 10, true));
        assertFalse(fx.contact(Impact.SHOT, true, 1.5f, 20, true));
        assertFalse(fx.contact(Impact.SHOT, true, -1.5f, 30, true));
        assertEquals(3, fx.marks.size());
        assertFalse(fx.marks.getFirst().incoming());
        assertEquals(1.5f, fx.marks.get(1).angle());
        assertEquals(-1.5f, fx.marks.get(2).angle());
        assertTrue(fx.fov(38) > 0 && fx.fov(38) <= 1.35f);
        assertEquals(0f, fx.fov(165));
        fx.tick(465);
        assertEquals(1, fx.marks.size());
        fx.tick(470);
        assertTrue(fx.empty());
    }

    @Test void clawImpactKeepsTheSoundAndOptionalPulseButNeverDrawsAScreenMark() {
        for (boolean incoming : new boolean[]{true, false}) {
            var fx = new NianImpactState();
            assertTrue(fx.contact(Impact.CLAW, incoming, 1, 500, true));
            assertTrue(fx.marks.isEmpty());
            assertNotEquals(0f, fx.fov(538));
            assertDoesNotThrow(() -> NianImpact.draw(null, 320, 240, Impact.CLAW, incoming, 1, .25f));
            fx.clear();
            assertTrue(fx.contact(Impact.CLAW, incoming, 1, 540, false));
            assertTrue(fx.marks.isEmpty());
            assertEquals(0f, fx.fov(578));
        }
    }

    @Test void motionOptOutKeepsTheInformationAndRoundResetDropsAllTimers() {
        var fx = new NianImpactState();
        assertTrue(fx.contact(Impact.SHOT, true, 1, 500, false));
        assertEquals(1, fx.marks.size());
        assertEquals(0f, fx.fov(536));
        fx.fired(500);
        fx.clear();
        assertTrue(fx.empty());
        assertTrue(fx.contact(Impact.CLAW, true, 1, 510, true));
        fx.clear();
        assertEquals(0f, fx.fov(546));
        fx.contact(Impact.GENERIC, false, 0, 550, true);
        assertTrue(fx.marks.isEmpty());
        assertTrue(fx.fov(586) < 0);
    }
}
