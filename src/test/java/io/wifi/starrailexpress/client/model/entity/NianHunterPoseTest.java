package io.wifi.starrailexpress.client.model.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NianHunterPoseTest {
    private static PlayerModel<?> model(boolean slim) {
        var mesh = PlayerModel.createMesh(CubeDeformation.NONE, slim);
        return new PlayerModel<>(LayerDefinition.create(mesh, 64, 64).bakeRoot(), slim);
    }

    private static float[] pose(ModelPart p) {
        return new float[]{p.x, p.y, p.z, p.xRot, p.yRot, p.zRot};
    }

    @Test void recoilKeepsAimAndStrideAndFadesFromTheCurrentFrame() {
        var m = model(false);
        m.leftLeg.xRot = -.6f;
        m.rightLeg.xRot = .6f;
        var left = pose(m.leftLeg);
        var right = pose(m.rightLeg);
        for (float age : new float[]{1.5f, 4, 9.5f, 10, -1, 0}) {
            // 模拟共享模型下一次 setupAnim 重算的基础姿势，保留蹲姿和持枪角度。
            m.body.xRot = .5f;
            m.body.yRot = 0;
            m.rightArm.setPos(-5, 5.2f, 0);
            m.leftArm.setPos(5, 5.2f, 0);
            m.rightArm.setRotation(-1.3f, -.3f, 0);
            m.leftArm.setRotation(.2f, 0, 0);
            NianHunterPose.apply(m, age, -1);
            assertEquals(-.3f, m.rightArm.yRot);
            assertArrayEquals(left, pose(m.leftLeg));
            assertArrayEquals(right, pose(m.rightLeg));
            if (age == 1.5f) {
                assertTrue(m.body.xRot < .4f && m.rightArm.xRot < -1.3f);
                assertTrue(m.rightArm.z > 0 && m.leftArm.y < 5.2f);
            } else if (age == 4) assertTrue(m.body.xRot > .34f && m.body.xRot < .5f);
            else assertEquals(.5f, m.body.xRot, .0001f);
        }
    }

    @Test void bashMirrorsTheGunArmAndKeepsBothSleevesAndJacketAttached() {
        var right = model(false);
        var left = model(true);
        right.rightArm.xRot = left.leftArm.xRot = -1.45f;
        NianHunterPose.apply(right, 1.5f, 2);
        NianHunterPose.apply(left, 1.5f, 2, true);
        assertTrue(right.rightArm.z < 0 && left.leftArm.z < 0 && right.leftArm.z > 0);
        assertTrue(right.rightArm.xRot < -1.45f && right.body.xRot < 0);
        assertEquals(right.rightArm.xRot, left.leftArm.xRot);
        assertEquals(right.rightArm.yRot, -left.leftArm.yRot);
        assertEquals(right.body.yRot, -left.body.yRot);
        for (var m : new PlayerModel<?>[]{right, left}) {
            assertArrayEquals(pose(m.rightArm), pose(m.rightSleeve));
            assertArrayEquals(pose(m.leftArm), pose(m.leftSleeve));
            assertArrayEquals(pose(m.body), pose(m.jacket));
        }
    }

    @Test void gunKicksBackAndUpFromEitherWristThenSettlesWithoutChangingTheNextHand() {
        var stack = new PoseStack();
        for (boolean left : new boolean[]{false, true}) {
            float side = left ? -1 : 1;
            for (int ms : new int[]{-1, 0, 38, 217, NianHunterPose.RECOIL_MS, 600}) {
                stack.pushPose();
                NianHunterPose.recoil(stack, left, ms);
                var matrix = stack.last().pose();
                var wrist = matrix.transformPosition(new Vector3f(.56f * side, -.52f, -.72f));
                if (ms == 38) {
                    assertTrue(wrist.z > -.62f && wrist.y > -.44f && side * wrist.x < .56f);
                    assertTrue(matrix.transformDirection(new Vector3f(0, 0, -1)).y > .15f);
                } else if (ms == 217) {
                    assertTrue(wrist.z < -.72f && wrist.z > -.74f);
                } else assertEquals(new Matrix4f(), matrix);
                stack.popPose();
                assertEquals(new Matrix4f(), stack.last().pose());
            }
        }
    }

    @Test void firstPersonDrawsBackThenStrikesInwardAndReturnsExactly() {
        for (boolean left : new boolean[]{false, true}) {
            var stack = new PoseStack();
            float side = left ? -1 : 1;
            for (float age : new float[]{-1, 0, 1, 2, 6, 7}) {
                stack.pushPose();
                NianHunterPose.firstPerson(stack, left, age);
                var matrix = stack.last().pose();
                var hand = matrix.transformPosition(new Vector3f(.56f * side, -.52f, -.72f));
                if (age == 1) assertTrue(hand.z > -.72f);
                else if (age == 2) assertTrue(hand.z < -.9f && side * hand.x < .45f && hand.y > -.52f);
                else assertEquals(new Matrix4f(), matrix);
                stack.popPose();
                assertTrue(stack.clear());
            }
        }
    }
}
