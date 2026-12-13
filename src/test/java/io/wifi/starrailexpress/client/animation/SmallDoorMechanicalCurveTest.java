package io.wifi.starrailexpress.client.animation;

import net.minecraft.client.animation.AnimationChannel;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.Keyframe;
import net.minecraft.client.animation.KeyframeAnimations;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SmallDoorMechanicalCurveTest {
    @Test
    void doorAnimationsPreserveOriginalKeyframesAndEndpoints() {
        Keyframe[] openFrames = firstPositionKeyframes(SmallDoorAnimations.OPEN, "Door");
        assertEquals(2, openFrames.length);
        assertEquals(0.1f, openFrames[0].timestamp(), 1e-5f);
        assertEquals(0.7f, openFrames[1].timestamp(), 1e-5f);
        assertEquals(0.0f, openFrames[0].target().x(), 1e-5f);
        assertEquals(14.0f, openFrames[1].target().x(), 1e-5f);

        Keyframe[] closeFrames = firstPositionKeyframes(SmallDoorAnimations.CLOSE, "Door");
        assertEquals(2, closeFrames.length);
        assertEquals(0.1f, closeFrames[0].timestamp(), 1e-5f);
        assertEquals(0.7f, closeFrames[1].timestamp(), 1e-5f);
        assertEquals(14.0f, closeFrames[0].target().x(), 1e-5f);
        assertEquals(0.0f, closeFrames[1].target().x(), 1e-5f);

        Keyframe[] upOpenFrames = firstPositionKeyframes(SmallDoorAnimations.UP_OPEN, "UpDoor");
        Vector3f expectedUpStart = KeyframeAnimations.posVec(0f, 0f, 0f);
        Vector3f expectedUpEnd = KeyframeAnimations.posVec(0f, 30f, 0f);
        assertEquals(2, upOpenFrames.length);
        assertEquals(0.1f, upOpenFrames[0].timestamp(), 1e-5f);
        assertEquals(0.7f, upOpenFrames[1].timestamp(), 1e-5f);
        assertEquals(expectedUpStart.y(), upOpenFrames[0].target().y(), 1e-5f);
        assertEquals(expectedUpEnd.y(), upOpenFrames[1].target().y(), 1e-5f);

        Keyframe[] upCloseFrames = firstPositionKeyframes(SmallDoorAnimations.UP_CLOSE, "UpDoor");
        assertEquals(2, upCloseFrames.length);
        assertEquals(expectedUpEnd.y(), upCloseFrames[0].target().y(), 1e-5f);
        assertEquals(expectedUpStart.y(), upCloseFrames[1].target().y(), 1e-5f);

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

    private static Keyframe[] firstPositionKeyframes(AnimationDefinition def, String bone) {
        AnimationChannel channel = def.boneAnimations().get(bone).getFirst();
        return channel.keyframes();
    }
}
