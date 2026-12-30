package io.wifi.starrailexpress.client.model.entity;

import net.minecraft.client.animation.AnimationChannel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NianBeastModelTest {
    @Test void allTracksResolveOnBakedModel() {
        var model = new NianBeastModel(NianBeastModel.createBodyLayer().bakeRoot());
        for (var clip : List.of(NianBeastAnimations.IDLE, NianBeastAnimations.RUN, NianBeastAnimations.CLAW,
                NianBeastAnimations.CLAW_LEFT, NianBeastAnimations.CHARGE, NianBeastAnimations.DASH,
                NianBeastAnimations.ROAR, NianBeastAnimations.STUN, NianBeastAnimations.HURT)) {
            assertFalse(clip.boneAnimations().isEmpty());
            clip.boneAnimations().forEach((name, tracks) -> {
                assertTrue(model.getAnyDescendantWithName(name).isPresent(), name);
                for (var track : tracks) {
                    float last = -1;
                    for (var key : track.keyframes()) {
                        assertTrue(key.timestamp() > last && key.timestamp() <= clip.lengthInSeconds(), name);
                        last = key.timestamp();
                    }
                }
            });
        }
    }

    @Test void hurtOnlyRotatesTheUpperBodyAndReturnsToZero() {
        var clip = NianBeastAnimations.HURT;
        assertFalse(clip.looping());
        assertEquals(8, clip.lengthInSeconds() * 20, 1e-5);
        var upper = List.of("body", "head", "jaw", "bell", "tasselL", "tasselR");
        assertEquals(upper.size(), clip.boneAnimations().size());
        clip.boneAnimations().forEach((name, tracks) -> {
            assertTrue(upper.contains(name), name);
            for (var track : tracks) {
                assertSame(AnimationChannel.Targets.ROTATION, track.target());
                var keys = track.keyframes();
                assertEquals(0f, keys[0].timestamp());
                assertEquals(clip.lengthInSeconds(), keys[keys.length - 1].timestamp());
                assertEquals(0f, keys[0].target().lengthSquared());
                assertEquals(0f, keys[keys.length - 1].target().lengthSquared());
            }
        });
    }

    @Test void hurtKeepsRootAndAllFourFeetOnTheUnderlyingPose() {
        var model = new NianBeastModel(NianBeastModel.createBodyLayer().bakeRoot());
        var parts = model.root().getAllParts().toList();
        var upper = NianBeastAnimations.HURT.boneAnimations().keySet().stream()
                .map(name -> model.getAnyDescendantWithName(name).orElseThrow()).toList();
        for (String action : List.of("idle", "run", "claw", "claw_left", "roar", "charge", "dash", "stun")) {
            model.pose(action, 5, 2.7f, action.equals("idle") ? 0 : .8f, 20, 15, 5);
            var before = parts.stream().map(ModelPart::storePose).toList();
            model.applyHurt(1.5f, 1);
            for (int i = 0; i < parts.size(); i++) {
                var part = parts.get(i);
                var pose = before.get(i);
                assertEquals(pose.x, part.x, action);
                assertEquals(pose.y, part.y, action);
                assertEquals(pose.z, part.z, action);
                if (upper.contains(part)) continue;
                assertEquals(pose.xRot, part.xRot, action);
                assertEquals(pose.yRot, part.yRot, action);
                assertEquals(pose.zRot, part.zRot, action);
            }
        }
    }

    @Test void hurtAddsToTheCurrentFrameAndDoesNotLeakAcrossSkins() {
        var model = new NianBeastModel(NianBeastModel.createBodyLayer().bakeRoot());
        var head = model.getAnyDescendantWithName("head").orElseThrow();
        model.transition("idle", 1, "roar", 8, 2, .8f, 20, 15, 5);
        var base = head.storePose();
        for (float strength : new float[]{1, .35f}) {
            model.setBackvoice(strength == 1);
            model.transition("idle", 1, "roar", 8, 2, .8f, 20, 15, 5);
            assertEquals(base.xRot, head.xRot, 1e-5);
            model.applyHurt(1, strength);
            assertEquals(base.xRot + Math.toRadians(-16) * strength, head.xRot, 1e-5);
            assertEquals(base.yRot + Math.toRadians(11) * strength, head.yRot, 1e-5);
            assertEquals(base.zRot + Math.toRadians(-9) * strength, head.zRot, 1e-5);
            assertEquals(strength == 1, head.getChild("backvoice_crown").visible);
        }
        model.transition("idle", 1, "roar", 8, 2, .8f, 20, 15, 5);
        for (float tick : new float[]{-1, 0, 8, 9.5f}) {
            model.applyHurt(tick, 1);
            assertEquals(base.xRot, head.xRot, 1e-5);
            assertEquals(base.yRot, head.yRot, 1e-5);
            assertEquals(base.zRot, head.zRot, 1e-5);
        }
        model.applyHurt(3.5f, 1);
        assertTrue(head.xRot > base.xRot);
    }

    @Test void switchingActorsDoesNotLeakThePreviousPose() {
        var model = new NianBeastModel(NianBeastModel.createBodyLayer().bakeRoot());
        var head = model.getAnyDescendantWithName("head").orElseThrow();
        var claw = model.getAnyDescendantWithName("foreL").orElseThrow();
        model.pose("idle", 0, 0, 0, 0, 0, 0);
        PartPose rest = head.storePose();
        model.pose("roar", 10, 0, 0, 0, 0, 0);
        assertTrue(head.xRot < rest.xRot);
        model.pose("claw", 5, 0, 0, 0, 0, 0);
        assertNotEquals(claw.getInitialPose().z, claw.z);
        model.pose("idle", 0, 0, 0, 0, 0, 0);
        assertEquals(rest.xRot, head.xRot, 1e-5);
        assertEquals(claw.getInitialPose().z, claw.z, 1e-5);
    }

    @Test void clawsAlternateAndTheHindLegsKeepTheirRunningPhase() {
        var model = new NianBeastModel(NianBeastModel.createBodyLayer().bakeRoot());
        var right = model.getAnyDescendantWithName("foreL").orElseThrow();
        var left = model.getAnyDescendantWithName("foreR").orElseThrow();
        var hind = model.getAnyDescendantWithName("hindL").orElseThrow();
        model.pose("claw", 2, 0, 0, 0, 0, 0);
        var strike = right.storePose();
        assertTrue(Math.abs(strike.xRot) > 1);
        model.pose("claw_left", 2, 0, 0, 0, 0, 0);
        assertEquals(strike.xRot, left.xRot, 1e-5);
        assertEquals(-strike.yRot, left.yRot, 1e-5);
        assertEquals(-strike.zRot, left.zRot, 1e-5);
        model.pose("run", 0, 2.7f, .8f, 20, 0, 0);
        float phase = hind.xRot;
        assertNotEquals(0f, phase);
        for (String action : List.of("claw", "claw_left", "roar")) {
            model.pose(action, 2, 2.7f, .8f, 20, 0, 0);
            assertEquals(phase, hind.xRot, 1e-5, action);
        }
    }

    @Test void clawReachAndRoarPeakMatchDamageTicks() {
        var model = new NianBeastModel(NianBeastModel.createBodyLayer().bakeRoot());
        for (String action : List.of("claw", "claw_left")) {
            var arm = model.getAnyDescendantWithName(action.equals("claw") ? "foreL" : "foreR").orElseThrow();
            model.pose(action, 5, 0, 0, 0, 0, 0);
            float reach = arm.z;
            assertEquals(arm.getInitialPose().z - 12, reach, 1e-5);
            assertEquals(Math.toRadians(-69), arm.xRot, 1e-5);
            for (float tick : new float[]{2.5f, 4, 6}) {
                model.pose(action, tick, 0, 0, 0, 0, 0);
                assertTrue(arm.z > reach);
            }
        }
        var jaw = model.getAnyDescendantWithName("jaw").orElseThrow();
        model.pose("roar", 8, 0, 0, 0, 0, 0);
        float open = jaw.xRot;
        assertEquals(Math.toRadians(44), open, 1e-5);
        for (float tick : new float[]{4, 7, 9}) {
            model.pose("roar", tick, 0, 0, 0, 0, 0);
            assertTrue(jaw.xRot < open);
        }
    }

    @Test void retimedSkillsKeepTheSamePoseWhenInterruptedAndFadeToIdle() {
        var model = new NianBeastModel(NianBeastModel.createBodyLayer().bakeRoot());
        var head = model.getAnyDescendantWithName("head").orElseThrow();
        var hind = model.getAnyDescendantWithName("hindL").orElseThrow();
        model.pose("idle", 0, 0, 0, 20, 15, 5);
        float idle = head.xRot;
        for (String action : List.of("claw", "claw_left", "roar")) {
            int hit = action.equals("roar") ? 8 : 5;
            int end = action.equals("roar") ? 18 : 10;
            for (int tick : new int[]{hit, end - 1}) {
                model.pose(action, tick, 2.7f, .8f, 20, 15, 5);
                float angle = head.xRot, stride = hind.xRot;
                model.transition("idle", 0, action, tick, 2.7f, .8f, 20, 15, 5);
                assertEquals(angle, head.xRot, 1e-5, action);
                assertEquals(stride, hind.xRot, 1e-5, action);
            }
            model.pose(action, end - .01f, 0, 0, 20, 15, 5);
            assertEquals(idle, head.xRot, 1e-5, action);
            model.pose(action, end, 0, 0, 20, 15, 5);
            assertEquals(idle, head.xRot, 1e-5, action);
        }
    }

    @Test void interruptedDashBlendsOutWithoutRestartingTheStride() {
        var model = new NianBeastModel(NianBeastModel.createBodyLayer().bakeRoot());
        var body = model.getAnyDescendantWithName("body").orElseThrow();
        model.pose("dash", 3, 0, 0, 0, 0, 0);
        float peak = body.z;
        assertTrue(Math.abs(peak - body.getInitialPose().z) > 4);
        model.transition("idle", 0, "dash", 3, 0, 0, 0, 0, 0);
        assertEquals(peak, body.z, 1e-5);
        model.transition("idle", 1, "dash", 3, 0, 0, 0, 0, 0);
        assertEquals(peak / 2, body.z, 1e-5);
        model.transition("idle", 2, "dash", 3, 0, 0, 0, 0, 0);
        assertEquals(body.getInitialPose().z, body.z, 1e-5);
        assertEquals(8, Math.round(20 * NianBeastAnimations.DASH.lengthInSeconds()));
        assertEquals(20, Math.round(20 * NianBeastAnimations.CHARGE.lengthInSeconds()));
    }

    @Test void backvoiceAddsOnlyRemovableTrimWithoutResettingThePose() {
        var model = new NianBeastModel(NianBeastModel.createBodyLayer().bakeRoot());
        var body = model.root().getChild("beast").getChild("body");
        var head = body.getChild("head");
        var tuft = body.getChild("tail").getChild("tuft");
        var trim = List.of(head.getChild("backvoice_crown"), body.getChild("backvoice_ruff"),
                tuft.getChild("backvoice_aurora"));
        assertTrue(trim.stream().noneMatch(part -> part.visible));
        model.pose("roar", 4, .6f, .8f, 20, 15, 5);
        var initial = head.storePose();
        for (boolean backvoice : new boolean[]{true, false, true, false}) {
            model.setBackvoice(backvoice);
            assertTrue(trim.stream().allMatch(part -> part.visible == backvoice));
            assertTrue(head.visible && body.visible && tuft.visible);
            assertEquals(initial.xRot, head.xRot);
            assertEquals(initial.yRot, head.yRot);
        }
    }

    @Test void backvoiceHasTwoLightBlueIrisesWithDistinctPinkPupils() throws IOException {
        String base = "/assets/starrailexpress/textures/entity/backvoice";
        try (var stream = getClass().getResourceAsStream(base + ".png");
             var lights = getClass().getResourceAsStream(base + "_eyes.png")) {
            var skin = ImageIO.read(stream);
            var glow = ImageIO.read(lights);
            // 模型仍是 512 UV，眼面 10×8，每个逻辑单位细分为 4×4 像素。
            int scale = 4;
            assertEquals(512 * scale, skin.getWidth());
            assertEquals(512 * scale, skin.getHeight());
            for (boolean left : new boolean[]{true, false}) {
                int outer = left ? 368 * scale : (293 + 10) * scale - 1;
                int step = left ? 1 : -1;
                int top = 252 * scale;
                assertEquals(0xFF7DCEFB, skin.getRGB(outer + step * 18, top + 18));
                assertEquals(left ? 0xFFFFCADC : 0xFFFF77AC, skin.getRGB(outer + step * 19, top + 12));
                assertEquals(0xFFFFFFFF, skin.getRGB(outer + step * 8, top + 14));
                assertEquals(0, glow.getRGB(outer + step * 8, top + 14) >>> 24);
                assertNotEquals(0, glow.getRGB(outer + step * 18, top + 18) & 0xFFFFFF);
            }
        }
    }

    @Test void eyesOnlyIlluminatePaintedTexels() throws IOException {
        for (String id : List.of("nian_beast", "backvoice")) checkGlow(id);
    }

    private void checkGlow(String id) throws IOException {
        String base = "/assets/starrailexpress/textures/entity/" + id;
        try (var skin = getClass().getResourceAsStream(base + ".png");
             var eyes = getClass().getResourceAsStream(base + "_eyes.png")) {
            var a = ImageIO.read(skin);
            var b = ImageIO.read(eyes);
            assertEquals(a.getWidth(), b.getWidth());
            assertEquals(a.getHeight(), b.getHeight());
            int lit = 0;
            for (int y = 0; y < a.getHeight(); y++) for (int x = 0; x < a.getWidth(); x++) {
                if (b.getRGB(x, y) >>> 24 == 0) continue;
                assertEquals(255, a.getRGB(x, y) >>> 24);
                lit++;
            }
            assertTrue(lit > 0 && lit < a.getWidth() * a.getHeight() / 100);
        }
    }
}
