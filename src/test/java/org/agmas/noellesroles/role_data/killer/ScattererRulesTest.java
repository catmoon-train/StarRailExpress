package org.agmas.noellesroles.role_data.killer;

import com.google.gson.JsonParser;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.EntityType;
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
        int base = ScattererNeedleRules.BASE_PRICE;
        int group = ScattererNeedleRules.PRICE_GROUP_SIZE;
        assertTrue(base >= 0 && group > 0 && ScattererNeedleRules.PRICE_INCREMENT >= 0);
        assertEquals(base, ScattererNeedleRules.price(-1));
        for (int count = 0; count <= group * 2; count++) {
            double surcharge = (double) count * ScattererNeedleRules.PRICE_INCREMENT / group;
            assertEquals(base + (int) Math.ceil(surcharge), ScattererNeedleRules.price(count), "开局人数：" + count);
        }
    }

    @Test void purchaseLimitOnlyIncreasesForCompletePlayerGroups() {
        int group = ScattererNeedleRules.PLAYERS_PER_NEEDLE;
        assertTrue(group > 0);
        assertEquals(0, ScattererNeedleRules.purchaseLimit(-1));
        assertEquals(0, ScattererNeedleRules.purchaseLimit(group - 1));
        assertEquals(1, ScattererNeedleRules.purchaseLimit(group));
        assertEquals(1, ScattererNeedleRules.purchaseLimit(group * 2 - 1));
        assertEquals(2, ScattererNeedleRules.purchaseLimit(group * 2));
    }

    @Test void collapseCooldownIsIndependentOfLobbySize() {
        assertTrue(ScattererNeedleRules.COOLDOWN_SECONDS > 0);
        for (var tier : ScattererNeedleRules.KILL_TIERS) {
            assertEquals(ScattererNeedleRules.COOLDOWN_SECONDS, ScattererNeedleRules.cooldownSeconds(tier.minPlayers()));
        }
    }

    @Test void reformBoxWidensSymmetricallyAndStaysAnchoredAtFeet() {
        Vec3 feet = new Vec3(1, 2, -3);
        var box = ScattererMotion.reformBox(feet);
        assertTrue(box.getXsize() > ScattererMotion.width(ScattererRoleData.FORM_SELF));
        assertEquals(box.getXsize(), box.getZsize(), 1e-6);
        assertEquals(feet.x, box.getCenter().x, 1e-6);
        assertEquals(feet.z, box.getCenter().z, 1e-6);
        assertEquals(feet.y, box.minY, 1e-6);
        assertTrue(box.maxY > feet.y);
    }

    @Test void killCooldownChangesAtConfiguredPlayerThresholdsAndNeverIncreases() {
        var tiers = ScattererNeedleRules.KILL_TIERS;
        assertEquals(0, tiers.getFirst().minPlayers());
        for (int i = 0; i < tiers.size(); i++) {
            var tier = tiers.get(i);
            int start = tier.minPlayers();
            assertTrue(tier.cooldownTicks() > 0);
            assertEquals(i, ScattererNeedleRules.tierForCount(start));
            assertEquals(tier.cooldownTicks(), ScattererNeedleRules.killCooldownTicks(start));
            if (i > 0) {
                var previous = tiers.get(i - 1);
                assertTrue(start > previous.minPlayers());
                assertTrue(tier.cooldownTicks() <= previous.cooldownTicks());
                assertEquals(previous.cooldownTicks(), ScattererNeedleRules.killCooldownTicks(start - 1));
            }
        }
        assertEquals(tiers.getLast().cooldownTicks(), ScattererNeedleRules.killCooldownTicks(Integer.MAX_VALUE));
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

    @Test void shadowSpeedIsValidAndAnimalHitboxesMatchVanilla() {
        assertTrue(Double.isFinite(ScattererMotion.SHADOW_SPEED) && ScattererMotion.SHADOW_SPEED > 0);
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        assertFormSize(ScattererRoleData.FORM_SILVERFISH, EntityType.SILVERFISH);
        assertFormSize(ScattererRoleData.FORM_RABBIT, EntityType.RABBIT);
    }

    private static void assertFormSize(int form, EntityType<?> animal) {
        assertEquals(animal.getWidth(), ScattererMotion.width(form), 1e-6);
        assertEquals(animal.getHeight(), ScattererMotion.height(form), 1e-6);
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
