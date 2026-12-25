package org.agmas.noellesroles.emote;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.agmas.noellesroles.client.emote.EmoteClips;
import org.agmas.noellesroles.client.motion.PlayerMotion;
import org.agmas.noellesroles.client.motion.PoseClip.Bone;
import org.agmas.noellesroles.client.motion.PoseMixer;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class EmoteClipsTest {
    @Test void defaultsExistAndEveryGestureMovesThenSettlesBeforeExpiry() throws Exception {
        try (var reader = new InputStreamReader(getClass().getResourceAsStream("/assets/noellesroles/emotes.json"), StandardCharsets.UTF_8)) {
            var catalog = EmoteCatalog.read(reader, "noellesroles");
            assertTrue(catalog.keySet().containsAll(EmoteWheel.DEFAULT.slots()));
            Set<String> actions = new HashSet<>();
            for (var entry : catalog.values()) {
                if (entry.kind() == EmoteCooldowns.Kind.STICKER) {
                    assertNotNull(getClass().getResource("/assets/noellesroles/textures/emote/" + entry.id() + ".png"));
                    continue;
                }
                actions.add(entry.id());
                var clip = EmoteClips.build(entry);
                var mixer = new PoseMixer();
                mixer.play(clip, 0, 0);
                float motion = 0;
                for (float t = 0; t < clip.duration(); t += .5f) {
                    var right = mixer.sample(t, false);
                    var left = mixer.sample(t, true);
                    for (var bone : Bone.values()) {
                        assertEquals(right.pitch(bone), left.pitch(bone), .001f);
                        assertEquals(-right.yaw(bone), left.yaw(bone), .001f);
                        assertEquals(-right.roll(bone), left.roll(bone), .001f);
                        float angle = Math.abs(right.pitch(bone)) + Math.abs(right.yaw(bone)) + Math.abs(right.roll(bone));
                        if (t == 0 || t >= clip.duration() - .5f) assertTrue(angle < 5, entry.id());
                        if (bone != Bone.VIEW) motion = Math.max(motion, angle);
                    }
                }
                assertTrue(motion >= 15, entry.id());
                assertTrue(mixer.finished(clip.duration()));
            }
            assertTrue(actions.size() >= 12);
            assertTrue(actions.containsAll(Set.of("salute", "wave", "point")));
        }
    }

    @Test void gesturesKeepTheWaistAtTheLegRootsAndCarryTheNeckAndShoulders() throws Exception {
        try (var reader = new InputStreamReader(getClass().getResourceAsStream("/assets/noellesroles/emotes.json"), StandardCharsets.UTF_8)) {
            var catalog = EmoteCatalog.read(reader, "noellesroles");
            assertTrue(catalog.containsKey("bow"));
            for (boolean slim : new boolean[]{false, true}) {
                var rig = new PlayerModel<>(PlayerModel.createMesh(CubeDeformation.NONE, slim).getRoot().bake(64, 64), slim);
                rig.rightArm.setRotation(.6f, -.1f, .05f);
                rig.rightSleeve.copyFrom(rig.rightArm);
                rig.leftSleeve.copyFrom(rig.leftArm);
                for (var entry : catalog.values()) {
                    if (entry.kind() != EmoteCooldowns.Kind.ACTION) continue;
                    var clip = EmoteClips.build(entry);
                    var mixer = new PoseMixer();
                    mixer.play(clip, 0, 0);
                    for (float t = 0; t <= clip.duration(); t += .5f) {
                        var frame = new PlayerMotion.Frame(rig, mixer.sample(t, slim), slim);
                        String at = entry.id() + " @ " + t;
                        var body = render(frame, rig.body);
                        var hips = render(frame, rig.rightLeg).getTranslation(new Vector3f())
                                .lerp(render(frame, rig.leftLeg).getTranslation(new Vector3f()), .5f);
                        assertEquals(0, hips.distance(body.transformPosition(new Vector3f(0, 12 / 16f, 0))), 1e-5, at);
                        assertEquals(body, render(frame, rig.jacket), at);
                        for (var part : List.of(rig.head, rig.hat, rig.rightArm, rig.leftArm, rig.rightSleeve, rig.leftSleeve)) {
                            var joint = body.transformPosition(new Vector3f(part.x, part.y, part.z).div(16));
                            assertEquals(0, joint.distance(render(frame, part).getTranslation(new Vector3f())), 1e-5, at);
                        }
                        if (entry.id().equals("bow") && t == 9) {
                            assertEquals(-12 * Math.sin(Math.toRadians(22)), body.m32() * 16, .001);
                            assertEquals(Math.sin(Math.toRadians(38)), render(frame, rig.head).m12(), .001);
                        }
                        if (t == clip.duration()) assertEquals(new Matrix4f(), body, at);
                    }
                }
            }
        }
    }

    private static Matrix4f render(PlayerMotion.Frame frame, ModelPart part) {
        var stack = new PoseStack();
        frame.anchor(part, stack);
        part.translateAndRotate(stack);
        frame.apply(part, stack);
        return stack.last().pose();
    }

    @Test void pointingKeepsTheArmForwardDuringTheWalkAndReturnsItUnchanged() throws Exception {
        try (var reader = new InputStreamReader(getClass().getResourceAsStream("/assets/noellesroles/emotes.json"), StandardCharsets.UTF_8)) {
            var clip = EmoteClips.build(EmoteCatalog.read(reader, "noellesroles").get("point"));
            var part = new ModelPart(List.of(), Map.of());
            for (float swing : new float[]{-1, 1}) {
                part.setRotation(swing, .08f, -.09f);
                var stack = new PoseStack();
                part.translateAndRotate(stack);
                clip.sample(12).applyPart(stack, Bone.MAIN_ARM, part);
                assertTrue(stack.last().pose().transformDirection(new Vector3f(0, 1, 0)).z < -.95f);
                assertEquals(swing, part.xRot);
                var settled = new PoseStack();
                clip.sample(clip.duration()).applyPart(settled, Bone.MAIN_ARM, part);
                assertEquals(new org.joml.Matrix4f(), settled.last().pose());
            }
        }
    }
}
