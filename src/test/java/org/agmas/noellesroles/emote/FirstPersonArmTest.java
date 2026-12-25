package org.agmas.noellesroles.emote;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import org.agmas.noellesroles.client.emote.EmoteClips;
import org.agmas.noellesroles.client.motion.FirstPersonArm;
import org.agmas.noellesroles.client.motion.PoseMixer;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static net.minecraft.world.InteractionHand.*;
import static net.minecraft.world.entity.HumanoidArm.*;
import static org.junit.jupiter.api.Assertions.*;

class FirstPersonArmTest {
    private static PoseMixer gesture(String id) throws Exception {
        try (var reader = new InputStreamReader(FirstPersonArmTest.class.getResourceAsStream(
                "/assets/noellesroles/emotes.json"), StandardCharsets.UTF_8)) {
            var mixer = new PoseMixer();
            mixer.play(EmoteClips.build(EmoteCatalog.read(reader, "noellesroles").get(id)), 0, 1);
            return mixer;
        }
    }

    private static Vector3f wrist(FirstPersonArm motion, boolean extra) {
        var stack = new PoseStack();
        motion.arm(stack, extra);
        return stack.last().pose().transformPosition(new Vector3f(motion.side() * .694f, -.538f, -1.036f));
    }

    @Test void waveStaysInViewMirrorsAndLeavesTheUnusedArmAlone() throws Exception {
        var wave = gesture("wave");
        assertNull(FirstPersonArm.sample(wave.sample(0, false), MAIN_HAND, RIGHT));
        var first = wrist(FirstPersonArm.sample(wave.sample(5, false), MAIN_HAND, RIGHT), false);
        var next = wrist(FirstPersonArm.sample(wave.sample(10, false), MAIN_HAND, RIGHT), false);
        assertTrue(first.x - next.x > .1f);
        for (float t = 1; t < 37; t += .5f) {
            var pose = wave.sample(t, false);
            assertNull(FirstPersonArm.sample(pose, OFF_HAND, LEFT));
            var right = wrist(FirstPersonArm.sample(pose, MAIN_HAND, RIGHT), false);
            var left = wrist(FirstPersonArm.sample(wave.sample(t, true), MAIN_HAND, LEFT), false);
            assertEquals(0, right.distance(left.mul(-1, 1, 1)), 1e-5);
            assertTrue(Math.abs(right.x) < -right.z && Math.abs(right.y) < -.7f * right.z);
        }
        assertNull(FirstPersonArm.sample(wave.sample(37, false), MAIN_HAND, RIGHT));
    }

    @Test void clapClosesBothHandsAndHeldItemsMeetTheWrists() throws Exception {
        var clap = gesture("clap");
        for (HumanoidArm dominant : HumanoidArm.values()) {
            var open = clap.sample(6, dominant == LEFT);
            var closed = clap.sample(9, dominant == LEFT);
            for (InteractionHand hand : InteractionHand.values()) {
                var side = hand == MAIN_HAND ? dominant : dominant.getOpposite();
                var arm = FirstPersonArm.sample(closed, hand, side);
                var joint = wrist(arm, true);
                assertTrue(Math.abs(joint.x) < .15f);
                assertTrue(Math.abs(wrist(FirstPersonArm.sample(open, hand, side), true).x) > .4f);
                var stack = new PoseStack();
                arm.item(stack);
                var item = stack.last().pose().transformPosition(new Vector3f(.56f * arm.side(), -.52f, -.72f));
                assertEquals(0, joint.distance(item), 1e-5);
            }
        }
    }

    @Test void bowLowersBothArmsAndExtraArmWithdrawsOnRelease() throws Exception {
        var bow = gesture("bow");
        var held = bow.sample(9, false);
        var right = wrist(FirstPersonArm.sample(held, MAIN_HAND, RIGHT), false);
        var left = wrist(FirstPersonArm.sample(held, OFF_HAND, LEFT), true);
        assertEquals(0, right.distance(left.mul(-1, 1, 1)), 1e-5);
        assertTrue(right.y < -.35f && right.y > -.55f);
        assertTrue(wrist(FirstPersonArm.sample(bow.sample(28, false), OFF_HAND, LEFT), true).y < -1);
        assertNull(FirstPersonArm.sample(bow.sample(29, false), OFF_HAND, LEFT));
    }
}
