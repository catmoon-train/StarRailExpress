package org.agmas.noellesroles.client.motion;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.agmas.noellesroles.game.motion.Gesture;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.agmas.noellesroles.client.motion.PoseClip.Bone.*;
import static org.junit.jupiter.api.Assertions.*;

class SkillGestureTest {
    @Test void kickWinsOverWalkDuringTheFiveTickDashAndThenGivesBackTheLeg() {
        var part = new ModelPart(List.of(), Map.of());
        var clip = SkillClips.of(Gesture.FLYING_KICK);
        for (float swing : new float[]{-1, .94f}) {
            part.setRotation(swing, .1f, -.08f);
            var stack = new PoseStack();
            part.translateAndRotate(stack);
            var pose = clip.sample(3);
            pose.applyPart(stack, MAIN_LEG, part);
            assertTrue(stack.last().pose().transformDirection(new Vector3f(0,1,0)).z < -.94f);
            assertTrue(pose.lift() > .15f);
            assertEquals(swing, part.xRot);
            var settled = clip.sample(clip.duration());
            assertEquals(0, settled.lift());
            var neutral = new PoseStack();
            settled.applyPart(neutral, MAIN_LEG, part);
            assertEquals(new org.joml.Matrix4f(), neutral.last().pose());
        }
    }

    @Test void shoutCupsBothHandsAndFallsBackToRestWhileVoiceBuffContinues() {
        var clip = SkillClips.of(Gesture.SHOUT);
        var pose = clip.sample(5);
        assertTrue(pose.pitch(MAIN_ARM) < -95);
        assertEquals(pose.pitch(MAIN_ARM), pose.pitch(OFF_ARM), 3);
        assertTrue(pose.yaw(MAIN_ARM) < 0 && pose.yaw(OFF_ARM) > 0);
        assertTrue(pose.pitch(HEAD) < -7);
        assertTrue(clip.duration() < 40);
        var stack = new PoseStack();
        pose.applyPart(stack, MAIN_ARM, new ModelPart(List.of(), Map.of()));
        var fist = stack.last().pose().transformPosition(new Vector3f(0,10f/16,0));
        assertTrue(fist.z < -.34 && fist.z > -.48);
        assertEquals(1, stack.last().pose().transformDirection(new Vector3f(0,1,0)).length(), .001);
    }

    @Test void interruptingKickDoesNotDropTheBodyOrKeepTheLegLocked() {
        var mixer = new PoseMixer();
        mixer.play(SkillClips.of(Gesture.FLYING_KICK),0,0);
        var high = mixer.sample(3,false);
        mixer.play(SkillClips.of(Gesture.SHOUT),3,2);
        assertEquals(high.lift(),mixer.sample(3,false).lift());
        assertEquals(high.lift()/2,mixer.sample(4,false).lift(),.001);
        assertEquals(0,mixer.sample(5,false).lift());
        assertEquals(-mixer.sample(6,false).yaw(MAIN_ARM),mixer.sample(6,true).yaw(MAIN_ARM));
    }

    @Test void allGesturesHaveFiniteClipsThatSettleBeforeExpiry() {
        for (Gesture g : Gesture.values()) {
            var clip = SkillClips.of(g);
            double peak = 0;
            for (float age=0; age<clip.duration(); age+=.25f) {
                var p = clip.sample(age);
                for (var b : PoseClip.Bone.values()) {
                    double turn = Math.abs(p.pitch(b)) + Math.abs(p.yaw(b)) + Math.abs(p.roll(b));
                    assertTrue(Double.isFinite(turn),g.name());
                    if (age >= clip.duration()-.25f) assertTrue(turn < 4, g.name());
                    if (b != VIEW) peak = Math.max(peak,turn);
                }
            }
            assertTrue(peak > 20,g.name());
        }
    }
}
