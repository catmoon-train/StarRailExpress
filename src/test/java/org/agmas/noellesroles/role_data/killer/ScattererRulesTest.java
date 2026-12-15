package org.agmas.noellesroles.role_data.killer;

import com.google.gson.JsonParser;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.killer.scatterer.ScattererMotion;
import org.agmas.noellesroles.game.roles.killer.scatterer.ScattererPhysics;
import org.agmas.noellesroles.game.roles.killer.scatterer.ScattererVisuals;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ScattererRulesTest {
    @Test void priceUsesStartingPlayerCountAndRoundsUp() {
        assertEquals(120, ScattererNeedleRules.price(0));
        assertEquals(132, ScattererNeedleRules.price(8));
        assertEquals(134, ScattererNeedleRules.price(9));
        assertEquals(156, ScattererNeedleRules.price(24));
    }

    @Test void oneNeedlePerEightPlayers() {
        assertEquals(0, ScattererNeedleRules.purchaseLimit(7));
        assertEquals(1, ScattererNeedleRules.purchaseLimit(8));
        assertEquals(1, ScattererNeedleRules.purchaseLimit(15));
        assertEquals(2, ScattererNeedleRules.purchaseLimit(16));
    }

    @Test void collapseCooldownIsFiveMinutesRegardlessOfLobbySize() {
        assertEquals(300, ScattererNeedleRules.cooldownSeconds(8));
        assertEquals(300, ScattererNeedleRules.cooldownSeconds(24));
    }

    @Test void reformBoxWidensHorizontallyOnly() {
        var box = ScattererMotion.reformBox(Vec3.ZERO);
        assertTrue(box.contains(.79, 1.69, -.79));
        assertFalse(box.contains(.81, 1, 0));
        assertFalse(box.contains(0, 1.71, 0));
    }

    @Test void killCooldownScalesAround32SecondsByPlayerCount() {
        assertEquals(720, ScattererNeedleRules.killCooldownTicks(8));
        assertEquals(640, ScattererNeedleRules.killCooldownTicks(10));
        assertEquals(640, ScattererNeedleRules.killCooldownTicks(15));
        assertEquals(560, ScattererNeedleRules.killCooldownTicks(16));
        assertEquals(480, ScattererNeedleRules.killCooldownTicks(24));
        int prev = Integer.MAX_VALUE;
        for (int n = 0; n <= 30; n++) {
            int cd = ScattererNeedleRules.killCooldownTicks(n);
            assertTrue(cd > 0 && cd <= prev, "Kill cooldown must remain positive and non-increasing at " + n);
            prev = cd;
        }
    }

    @Test void visualsBitPackingRoundTripsLosslesslyWithinFloat24Bits() {
        UUID id = UUID.fromString("f47ac10b-58cc-4372-a567-0e02b2c3d479");
        for (int mode = 0; mode <= 15; mode++) {
            for (int extra = 0; extra <= 3; extra++) {
                float yaw = (mode * 23.5F) - 180F;
                float pitch = (extra * 50F) - 75F;
                float[] encoded = ScattererVisuals.encode(42, id, yaw, pitch, mode, extra);
                int packed = (int) encoded[1];
                assertEquals(42, (int) encoded[0]);
                assertEquals(mode, packed & 15);
                assertEquals(extra, ScattererVisuals.extra(packed));
                assertEquals(id, ScattererVisuals.skinId(encoded));
                assertEquals(Math.round(yaw * 512 / 360) & 511, Math.round(ScattererVisuals.yaw(packed) * 512 / 360) & 511);
                assertEquals(pitch, ScattererVisuals.pitch(packed), 0.5F);
            }
        }
    }

    @Test void formCyclingWrapsInBothDirections() {
        assertEquals(3, Math.floorMod(0 - 1, 4));
        assertEquals(0, Math.floorMod(3 + 1, 4));
        assertEquals(2, Math.floorMod(5, 3));
    }

    @Test void springDamperConvergesAndPreservesSquashVolume() {
        var spring = new ScattererPhysics.SpringState();
        spring.step(0, 0, 0, 0.5F, -0.3F, 0.2F, 0.34F, 0.72F, 0.45F);
        assertTrue(Math.hypot(spring.x, spring.z) <= 0.451F);
        for (int i = 0; i < 60; i++) {
            spring.step(0, 0, 0, 0, 0, 0, 0.34F, 0.72F, 0.45F);
        }
        assertTrue(Math.abs(spring.x) < 0.01F && Math.abs(spring.y) < 0.01F && Math.abs(spring.z) < 0.01F);

        float tan = ScattererPhysics.volumeConservingTangentialScale(0.25F);
        assertEquals(1.0F, (1.0F + 0.25F) * tan * tan, 1e-4F);
    }

    @Test void shadowSpeedReducedAndAnimalHitboxesMatch() {
        assertEquals(0.2975, ScattererMotion.SHADOW_SPEED, 1e-6);
        assertEquals(0.40F, ScattererMotion.width(1), 1e-6);
        assertEquals(0.30F, ScattererMotion.height(1), 1e-6);
        assertEquals(0.40F, ScattererMotion.width(3), 1e-6);
        assertEquals(0.50F, ScattererMotion.height(3), 1e-6);
    }

    @Test void hermiteDeltaAndSmoothFollowBehaveContinuously() {
        Vec3 straight = ScattererPhysics.hermiteRenderDelta(new Vec3(0.3, 0, 0), new Vec3(0.3, 0, 0), 0.5F);
        assertEquals(0.0, straight.length(), 1e-9);
        assertEquals(0.0, ScattererPhysics.hermiteRenderDelta(new Vec3(0.3, 0, 0), new Vec3(0.2, 0, 0.2), 0F).length(), 1e-9);
        assertEquals(0.0, ScattererPhysics.hermiteRenderDelta(new Vec3(0.3, 0, 0), new Vec3(0.2, 0, 0.2), 1F).length(), 1e-9);

        Vec3 turn = ScattererPhysics.hermiteRenderDelta(new Vec3(0.3, 0, 0), new Vec3(0.2, 0, 0.2), 0.5F);
        assertTrue(turn.length() > 1e-4, "Turning should produce non-zero Hermite curve compensation");

        Vec3 reversed = ScattererPhysics.hermiteRenderDelta(new Vec3(0.3, 0, 0), new Vec3(-0.3, 0, 0), 0.5F);
        assertEquals(0.0, reversed.length(), 1e-9);

        Vec3 tele = ScattererPhysics.hermiteRenderDelta(new Vec3(2.0, 0, 0), new Vec3(0.2, 0, 0), 0.5F);
        assertEquals(0.0, tele.length(), 1e-9);

        Vec3 origin = new Vec3(0, 64, 0);
        Vec3 target = new Vec3(1, 64, 0);
        assertEquals(origin, ScattererPhysics.smoothFollow(origin, target, 0.0, 22.0, 12.25));
        Vec3 stepped = ScattererPhysics.smoothFollow(origin, target, 0.016, 22.0, 12.25);
        assertTrue(stepped.x > 0.0 && stepped.x < 1.0);
        assertEquals(new Vec3(5, 64, 0), ScattererPhysics.smoothFollow(origin, new Vec3(5, 64, 0), 0.016, 22.0, 12.25));
    }

    @Test void echoTimelineSmoothsJitterAndWrapsYawAcross180() {
        var timeline = new ScattererPhysics.EchoTimeline();
        timeline.push(0, new Vec3(0, 64, 0), 175F, 0F, 4);
        timeline.push(1, new Vec3(0.3, 64, 0), 178F, 0F, 4);
        // 模拟网络抖动：第 2 tick 未到，第 3 tick 连续推入两帧。
        timeline.push(3, new Vec3(0.6, 64, 0), -179F, 0F, 4);
        timeline.push(3, new Vec3(0.9, 64, 0), -176F, 0F, 4);
        timeline.push(4, new Vec3(1.2, 64, 0), -173F, 0F, 4);

        double prevX = -1.0;
        for (int t = 1; t <= 4; t++) {
            var sample = timeline.advanceTick(t);
            assertNotNull(sample);
            assertTrue(sample.pos().x >= prevX, "Echo X must advance monotonically without snapping back");
            prevX = sample.pos().x;
            assertTrue(Math.abs(sample.yaw()) > 165F, "Yaw interpolation should take shortest arc across +-180");
        }
    }

    @Test void scattererAndItemIntroTranslationsExistWithoutBom() throws Exception {
        Path assets = Path.of("src/main/resources/assets");
        List<String> locales = List.of("zh_cn.json", "zh_tw.json", "en_us.json");
        List<String> nrKeys = List.of(
                "item.noellesroles.scatter_decoy.tooltip",
                "item.noellesroles.scatter_burst.tooltip",
                "item.noellesroles.scatter_core.tooltip",
                "item.noellesroles.scatter_core.status",
                "item.noellesroles.scatter_core.status_cd",
                "message.noellesroles.scatterer.no_space_to_morph",
                "hud.noellesroles.scatterer.morph_label",
                "hud.noellesroles.scatterer.phase.human",
                "hud.noellesroles.scatterer.corpse_exit_short",
                "hud.noellesroles.scatterer.echo_charging",
                "hud.noellesroles.scatterer.echo_active",
                "hud.noellesroles.scatterer.shadow_armour",
                "hud.noellesroles.scatterer.armour_intact",
                "hud.noellesroles.scatterer.armour_broken",
                "hud.noellesroles.scatterer.core_cooldown",
                "hud.noellesroles.scatterer.scatter_hint",
                "hud.noellesroles.scatterer.escape_hint",
                "screen.noellesroles.scatterer.panel_title",
                "screen.noellesroles.scatterer.scatter_pending_hint",
                "screen.noellesroles.scatterer.form.self.desc",
                "screen.noellesroles.scatterer.form.silverfish.desc",
                "screen.noellesroles.scatterer.form.pig.desc",
                "screen.noellesroles.scatterer.form.rabbit.desc",
                "screen.noellesroles.scatterer.form.corpse.desc",
                "screen.noellesroles.scatterer.form.player_tip"
        );
        for (String loc : locales) {
            for (String ns : List.of("noellesroles", "item_intro", "skill_intro", "role_modifier_intro")) {
                byte[] bytes = Files.readAllBytes(assets.resolve(ns + "/lang/" + loc));
                assertFalse(bytes.length >= 3 && bytes[0] == (byte) 0xEF && bytes[1] == (byte) 0xBB && bytes[2] == (byte) 0xBF,
                        ns + "/" + loc + " must not contain UTF-8 BOM");
            }
            var nr = JsonParser.parseString(Files.readString(assets.resolve("noellesroles/lang/" + loc))).getAsJsonObject();
            for (String k : nrKeys) {
                assertTrue(nr.has(k) && !nr.get(k).getAsString().isBlank(), "Missing " + k + " in " + loc);
            }
            var intro = JsonParser.parseString(Files.readString(assets.resolve("item_intro/lang/" + loc))).getAsJsonObject();
            for (String k : List.of("item.noellesroles.bullet.desc", "item.noellesroles.danmuku.desc",
                    "item.noellesroles.flashlight.desc", "item.noellesroles.lightup.desc", "item.noellesroles.monitor_recovery.desc")) {
                assertTrue(intro.has(k) && !intro.get(k).getAsString().isBlank(), "Missing " + k + " in " + loc);
            }
            var rmi = JsonParser.parseString(Files.readString(assets.resolve("role_modifier_intro/lang/" + loc))).getAsJsonObject();
            assertTrue(rmi.has("info.screen.roleid.scatterer") && rmi.has("info.screen.roleid.scatterer.simple"));
        }
    }
}
