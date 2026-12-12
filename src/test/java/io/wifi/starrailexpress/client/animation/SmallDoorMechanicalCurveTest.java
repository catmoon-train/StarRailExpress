package io.wifi.starrailexpress.client.animation;

import net.minecraft.client.animation.AnimationChannel;
import net.minecraft.client.animation.Keyframe;
import net.minecraft.client.animation.KeyframeAnimations;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SmallDoorMechanicalCurveTest {
    @Test
    void mechanicalPlugProgressIsBoundedAndMonotonic() {
        assertEquals(0.0f, SmallDoorAnimations.mechanicalPlugProgress(-0.1f), 1e-6f);
        assertEquals(0.0f, SmallDoorAnimations.mechanicalPlugProgress(0.0f), 1e-6f);
        assertEquals(1.0f, SmallDoorAnimations.mechanicalPlugProgress(1.0f), 1e-6f);
        assertEquals(1.0f, SmallDoorAnimations.mechanicalPlugProgress(1.2f), 1e-6f);

        float prev = 0.0f;
        for (int i = 1; i <= 50; i++) {
            float t = i / 50.0f;
            float cur = SmallDoorAnimations.mechanicalPlugProgress(t);
            assertTrue(cur >= prev - 1e-6f, "Curve regressed at t=" + t + ": " + prev + " -> " + cur);
            prev = cur;
        }
        assertTrue(SmallDoorAnimations.mechanicalPlugProgress(0.15f) < 0.12f, "Expected gentle initial unlatch");
        assertTrue(SmallDoorAnimations.mechanicalPlugProgress(0.78f) > 0.88f, "Expected cushioned end latch");
    }

    @Test
    void doorAnimationsPreserveExactStartAndEndPositions() {
        Keyframe[] openFrames = firstPositionKeyframes(SmallDoorAnimations.OPEN, "Door");
        assertEquals(0.0f, openFrames[0].target().x(), 1e-5f);
        assertEquals(14.0f, openFrames[openFrames.length - 1].target().x(), 1e-5f);

        Keyframe[] closeFrames = firstPositionKeyframes(SmallDoorAnimations.CLOSE, "Door");
        assertEquals(14.0f, closeFrames[0].target().x(), 1e-5f);
        assertEquals(0.0f, closeFrames[closeFrames.length - 1].target().x(), 1e-5f);

        Keyframe[] upOpenFrames = firstPositionKeyframes(SmallDoorAnimations.UP_OPEN, "UpDoor");
        Vector3f expectedUpStart = KeyframeAnimations.posVec(0f, 0f, 0f);
        Vector3f expectedUpEnd = KeyframeAnimations.posVec(0f, 30f, 0f);
        assertEquals(expectedUpStart.y(), upOpenFrames[0].target().y(), 1e-5f);
        assertEquals(expectedUpEnd.y(), upOpenFrames[upOpenFrames.length - 1].target().y(), 1e-5f);

        Keyframe[] planeOpen = firstPositionKeyframes(SmallDoorAnimations.PLANE_OPEN, "PlaneDoor");
        assertEquals(0.0f, planeOpen[0].target().x(), 1e-4f);
        assertEquals(0.0f, planeOpen[0].target().z(), 1e-4f);
        assertEquals(14.0f, planeOpen[planeOpen.length - 1].target().x(), 1e-3f);
        assertEquals(9.0f, planeOpen[planeOpen.length - 1].target().z(), 1e-3f);

        Keyframe[] planeClose = firstPositionKeyframes(SmallDoorAnimations.PLANE_CLOSE, "PlaneDoor");
        assertEquals(14.0f, planeClose[0].target().x(), 1e-3f);
        assertEquals(9.0f, planeClose[0].target().z(), 1e-3f);
        assertEquals(0.0f, planeClose[planeClose.length - 1].target().x(), 1e-4f);
        assertEquals(0.0f, planeClose[planeClose.length - 1].target().z(), 1e-4f);
    }

    private static Keyframe[] firstPositionKeyframes(net.minecraft.client.animation.AnimationDefinition def, String bone) {
        AnimationChannel channel = def.boneAnimations().get(bone).getFirst();
        return channel.keyframes();
    }
}
