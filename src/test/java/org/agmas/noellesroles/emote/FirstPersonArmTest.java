package org.agmas.noellesroles.emote;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import org.agmas.noellesroles.client.emote.EmoteClips;
import org.agmas.noellesroles.client.motion.FirstPersonArm;
import org.agmas.noellesroles.client.motion.PoseClip;
import org.agmas.noellesroles.client.motion.PoseMixer;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static net.minecraft.world.InteractionHand.*;
import static net.minecraft.world.entity.HumanoidArm.*;
import static org.agmas.noellesroles.client.motion.PoseClip.Bone.*;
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

    private static PoseClip.Pose singleArm(PoseClip.Bone bone, float pitch, float yaw, float roll) {
        var pose = new PoseClip.Pose();
        pose.aim(bone, 1f, pitch, yaw, roll);
        return pose;
    }

    private static float thirdPersonOutward(float side, float pitch, float yaw, float roll) {
        float rad = (float) Math.PI / 180f;
        float p = pitch * rad, y = yaw * rad, r = roll * rad;
        return side * ((float) Math.sin(r) * (float) Math.cos(p)
                - (float) Math.cos(r) * (float) Math.sin(y) * (float) Math.sin(p));
    }

    @Test void shrugSpreadsBothArmsOutwardInsteadOfInward() throws Exception {
        var shrug = gesture("shrug");
        var peak = shrug.sample(6, false);
        var dip = shrug.sample(11, false);

        var peakMain = FirstPersonArm.sample(peak, MAIN_HAND, RIGHT);
        var peakOff = FirstPersonArm.sample(peak, OFF_HAND, LEFT);
        var dipMain = FirstPersonArm.sample(dip, MAIN_HAND, RIGHT);
        var dipOff = FirstPersonArm.sample(dip, OFF_HAND, LEFT);

        var peakRight = wrist(peakMain, false);
        var peakLeft = wrist(peakOff, true);
        var dipRight = wrist(dipMain, false);
        var dipLeft = wrist(dipOff, true);

        assertTrue(peakRight.x > 0.65f && peakLeft.x < -0.65f);
        assertTrue(dipRight.x > 0.65f && dipLeft.x < -0.65f);
        assertEquals(0, peakRight.distance(new Vector3f(peakLeft).mul(-1, 1, 1)), 1e-5);
        assertEquals(0, dipRight.distance(new Vector3f(dipLeft).mul(-1, 1, 1)), 1e-5);
        assertTrue(peakMain.roll() < 0 && peakOff.roll() > 0);
        assertTrue(dipMain.roll() < 0 && dipOff.roll() > 0);
        assertTrue(peakRight.y > dipRight.y + 0.02f);
    }

    @Test void highRollAndLowPitchPosesMatchThirdPersonDirection() {
        var starRight = wrist(FirstPersonArm.sample(singleArm(MAIN_ARM, -8, 0, 132), MAIN_HAND, RIGHT), false);
        var starLeft = wrist(FirstPersonArm.sample(singleArm(OFF_ARM, -8, 0, -132), OFF_HAND, LEFT), true);
        assertTrue(starRight.x > 0.65f && starRight.y > 0f);
        assertTrue(starLeft.x < -0.65f && starLeft.y > 0f);

        var heartRight = wrist(FirstPersonArm.sample(singleArm(MAIN_ARM, -102, -26, 44), MAIN_HAND, RIGHT), false);
        var heartLeft = wrist(FirstPersonArm.sample(singleArm(OFF_ARM, -102, 26, -44), OFF_HAND, LEFT), true);
        assertTrue(Math.abs(heartRight.x) < 0.25f && Math.abs(heartLeft.x) < 0.25f);

        var peekRight = wrist(FirstPersonArm.sample(singleArm(MAIN_ARM, -28, -10, -24), MAIN_HAND, RIGHT), false);
        var peekLeft = wrist(FirstPersonArm.sample(singleArm(OFF_ARM, -28, 10, 24), OFF_HAND, LEFT), true);
        assertTrue(Math.abs(peekRight.x) < 0.25f && Math.abs(peekLeft.x) < 0.25f);
    }

    @Test void allEmotesMatchThirdPersonSpreadAndStayInView() throws Exception {
        try (var reader = new InputStreamReader(FirstPersonArmTest.class.getResourceAsStream(
                "/assets/noellesroles/emotes.json"), StandardCharsets.UTF_8)) {
            for (var entry : EmoteCatalog.read(reader, "noellesroles").entrySet()) {
                String id = entry.getKey();
                for (var track : entry.getValue().tracks().entrySet()) {
                    String boneName = track.getKey();
                    if (!boneName.equals("main_arm") && !boneName.equals("off_arm")) continue;
                    boolean main = boneName.equals("main_arm");
                    var bone = main ? MAIN_ARM : OFF_ARM;
                    var hand = main ? MAIN_HAND : OFF_HAND;
                    var armSide = main ? RIGHT : LEFT;
                    float side = main ? 1f : -1f;
                    for (var key : track.getValue()) {
                        var sample = FirstPersonArm.sample(singleArm(bone, key.pitch(), key.yaw(), key.roll()), hand, armSide);
                        assertNotNull(sample, id + " " + boneName + " @" + key.tick());
                        var joint = wrist(sample, !main);
                        float outward = thirdPersonOutward(side, key.pitch(), key.yaw(), key.roll());
                        if (outward > 0.25f) {
                            assertTrue(side * joint.x > 0.45f,
                                    id + " " + boneName + " @" + key.tick() + " expected outward, got x=" + joint.x);
                        } else if (outward < -0.25f) {
                            assertTrue(side * joint.x < 0.25f,
                                    id + " " + boneName + " @" + key.tick() + " expected inward, got x=" + joint.x);
                        }
                        assertTrue(Math.abs(joint.x) < -joint.z && Math.abs(joint.y) < -0.7f * joint.z,
                                id + " " + boneName + " @" + key.tick() + " out of view: " + joint);
                    }
                }
            }
        }
    }
}
