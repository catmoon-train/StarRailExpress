package org.agmas.noellesroles.client.motion;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import static org.agmas.noellesroles.client.motion.PoseClip.Bone.*;
import static org.junit.jupiter.api.Assertions.*;

class PlayerMotionTest {
    private static final PoseClip CAST = new PoseClip(10, (pose, t) -> {
        pose.rotate(MAIN_ARM, -80, 20, 10);
        pose.rotate(VIEW, 5, 0, 8);
    });

    @Test void interruptsBlendFromCurrentPoseAndExpireWithoutLeakingIntoNextAction() {
        var mixer = new PoseMixer();
        mixer.play(CAST, 0, 2);
        assertEquals(-40, mixer.sample(1, false).pitch(MAIN_ARM));
        mixer.play(new PoseClip(6, (p,t) -> p.rotate(TORSO, 12, 0, 0)), 1, 2);
        assertEquals(-40, mixer.sample(1, false).pitch(MAIN_ARM));
        var mid = mixer.sample(2, false);
        assertEquals(-20, mid.pitch(MAIN_ARM));
        assertEquals(6, mid.pitch(TORSO));
        assertEquals(0, mid.pitch(OFF_ARM));
        assertTrue(mixer.finished(7));
        assertEquals(0, mixer.sample(7, false).pitch(TORSO));
    }

    @Test void mirrorAndPunchyDoNotOverwriteTheUnderlyingRig() {
        var mixer = new PoseMixer();
        mixer.play(CAST, 10, 0);
        var pose = mixer.sample(12, true);
        assertEquals(-20, pose.yaw(MAIN_ARM));
        var stack = new PoseStack();
        stack.translate(1, 2, 3);
        var initial = new org.joml.Matrix4f(stack.last().pose());
        pose.apply(stack, VIEW, true);
        assertEquals(initial, stack.last().pose());
        stack.pushPose();
        pose.apply(stack, MAIN_ARM, true);
        assertNotEquals(initial, stack.last().pose());
        stack.popPose();
        assertEquals(initial, stack.last().pose());
        pose.apply(stack, VIEW, false);
        assertNotEquals(initial, stack.last().pose());
    }

    @Test void lateArmAnimationAlsoReachesSleeveAndItemWithoutChangingSharedParts() {
        for (boolean slim : new boolean[]{false, true}) {
            var model = new PlayerModel<>(PlayerModel.createMesh(CubeDeformation.NONE, slim).getRoot().bake(64,64), slim);
            for (HumanoidArm side : HumanoidArm.values()) {
                boolean left = side == HumanoidArm.LEFT;
                var arm = left ? model.leftArm : model.rightArm;
                var sleeve = left ? model.leftSleeve : model.rightSleeve;
                var frame = new PlayerMotion.Frame(model, CAST.sample(2), left);
                arm.setRotation(.38f, -.15f, .02f);
                sleeve.copyFrom(arm);
                var expected = new PoseStack();
                arm.translateAndRotate(expected);
                frame.pose().apply(expected, MAIN_ARM, false);
                for (int pass = 0; pass < 2; pass++) {
                    var stack = new PoseStack();
                    sleeve.translateAndRotate(stack);
                    frame.apply(sleeve, stack);
                    assertEquals(expected.last().pose(), stack.last().pose());
                    var hand = new PoseStack();
                    model.translateToHand(side, hand);
                    var anchor = new Matrix4f(hand.last().pose());
                    frame.apply(arm, hand);
                    assertEquals(expected.last().normal(), hand.last().normal());
                    assertEquals(anchor.m30(), hand.last().pose().m30());
                    assertEquals(.38f, arm.xRot);
                    assertEquals(-.15f, sleeve.yRot);
                }
            }
        }
    }
}
