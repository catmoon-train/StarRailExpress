package io.wifi.starrailexpress.game.modes.funny.nianshou;

import com.google.gson.JsonParser;
import io.wifi.starrailexpress.SREConfig;
import me.shedaniel.autoconfig.annotation.ConfigEntry;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import static io.wifi.starrailexpress.game.modes.funny.nianshou.NianShouRules.*;
import static org.junit.jupiter.api.Assertions.*;

class NianBattleRulesTest {
    private static final UUID FIRST = new UUID(0, 1), SECOND = new UUID(0, 2), HUNTER = new UUID(0, 3);
    private final NianShouRules rules = new NianShouRules(IntStream.rangeClosed(1, 12).mapToObj(i -> new UUID(0, i)).toList());

    private void start(Skill skill, long tick) {
        assertEquals(0, rules.use(FIRST, skill, tick, skill.cooldown));
    }

    private void roar(long tick) {
        start(Skill.ROAR, tick);
        assertNull(rules.takeStrike(FIRST, tick + 7));
        assertEquals(NianMovement.NORMAL, rules.movement(FIRST, tick + 7));
        assertEquals(Skill.ROAR, rules.takeStrike(FIRST, tick + 8));
        rules.finishRoar(FIRST, tick + 8);
    }

    @Test void speedIsTimedFromImpactAndIndependentOfHitsAndDoorCooldown() {
        roar(0);
        assertEquals(1.3, 1 + rules.movement(FIRST, 8).amount, 1e-6);
        assertEquals(NianMovement.NORMAL, rules.movement(SECOND, 8));
        assertEquals(NianMovement.NORMAL, rules.movement(HUNTER, 8));
        assertEquals(1, rules.roarDoors(FIRST, 8, () -> 1).opened());
        assertEquals(NianMovement.SPRINT, rules.movement(FIRST, 47));
        assertEquals(NianMovement.NORMAL, rules.movement(FIRST, 48));
        roar(240);
        assertEquals(48, rules.roarDoors(FIRST, 248, () -> fail("开门仍在冷却")).remainingSeconds());
        assertEquals(NianMovement.SPRINT, rules.movement(FIRST, 248));
        assertEquals(NianMovement.NORMAL, rules.movement(FIRST, 288));
    }

    @Test void blastRemovesSprintSlowsForTwoSecondsAndRespectsFourSecondsOfImmunity() {
        roar(0);
        assertTrue(rules.startle(FIRST, 9));
        for (long tick : new long[]{9, 9, 20, 48}) {
            assertEquals(0.1, 1 + rules.movement(FIRST, tick).amount, 1e-6);
            assertEquals(-1, rules.use(FIRST, Skill.CLAW, tick, Skill.CLAW.cooldown));
            assertFalse(rules.startle(FIRST, tick));
        }
        assertEquals(NianMovement.NORMAL, rules.movement(FIRST, 49));
        assertFalse(rules.startle(FIRST, 128));
        assertTrue(rules.startle(FIRST, 129));
        rules.retire(FIRST);
        assertEquals(NianMovement.NORMAL, rules.movement(FIRST, 130));
    }

    @Test void movementReplacesOnlyTheNianModifierAndRetainsOtherBonuses() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var speed = new AttributeInstance(Attributes.MOVEMENT_SPEED, ignored -> {});
        speed.setBaseValue(.1);
        var bonus = new AttributeModifier(ResourceLocation.parse("test:other_speed"), .2,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        speed.addTransientModifier(bonus);
        for (var movement : List.of(NianMovement.SPRINT, NianMovement.ROOTED, NianMovement.STARTLED,
                NianMovement.STARTLED, NianMovement.NORMAL)) {
            movement.applyTo(speed);
            assertEquals(1 + movement.amount, NianMovement.multiplier(speed), 1e-6);
            assertEquals(.12 * (1 + movement.amount), speed.getValue(), 1e-6);
            assertEquals(bonus, speed.getModifier(bonus.id()));
        }
        assertEquals(1, speed.getModifiers().size());
    }

    @Test void interruptedRoarDoesNotGrantSpeedAndInterruptedDashDoesNotKeepRoot() {
        start(Skill.ROAR, 0);
        assertTrue(rules.interrupt(FIRST, Skill.SHOT, 7));
        assertNull(rules.takeStrike(FIRST, 8));
        assertEquals(NianMovement.NORMAL, rules.movement(FIRST, 8));
        start(Skill.CHARGE, 12);
        assertEquals(NianMovement.ROOTED, rules.movement(FIRST, 12));
        assertEquals(NianMovement.ROOTED, rules.movement(FIRST, 32));
        assertTrue(rules.startle(FIRST, 33));
        assertEquals(NianMovement.STARTLED, rules.movement(FIRST, 33));
        assertFalse(rules.allowHit(FIRST, HUNTER, Skill.CHARGE, 34));
    }

    @Test void oneDashCanOnlyKnockEachHunterDownOnce() {
        start(Skill.CHARGE, 0);
        assertEquals(60, TRIP_TICKS);
        assertFalse(rules.allowHit(FIRST, HUNTER, Skill.CHARGE, WINDUP - 1));
        assertTrue(rules.allowHit(FIRST, HUNTER, Skill.CHARGE, WINDUP));
        assertFalse(rules.allowHit(FIRST, HUNTER, Skill.CHARGE, WINDUP + 1));
        assertTrue(rules.allowHit(FIRST, new UUID(0, 4), Skill.CHARGE, WINDUP + 1));
        assertFalse(rules.allowHit(FIRST, SECOND, Skill.CHARGE, WINDUP + 1));
        start(Skill.CHARGE, Skill.CHARGE.cooldown);
        assertTrue(rules.allowHit(FIRST, HUNTER, Skill.CHARGE, Skill.CHARGE.cooldown + WINDUP));
    }

    @Test void configuredDamageIsIndependentAndInvalidFieldsFallBackIndividually() {
        var defaults = new NianBeastDamage(0, -1, Integer.MAX_VALUE);
        assertEquals(new NianBeastDamage(10, 16, 6), defaults);
        var custom = new NianBeastDamage(4, 18, 12);
        assertEquals(4, custom.forSkill(Skill.CLAW));
        assertEquals(18, custom.forSkill(Skill.CHARGE));
        assertEquals(12, custom.forSkill(Skill.ROAR));
        assertEquals(new NianBeastDamage(1, 16, 9999), new NianBeastDamage(1, 10000, 9999));
        assertThrows(IllegalArgumentException.class, () -> custom.forSkill(Skill.SHOT));
        assertEquals(4, NianGunDamage.DEFAULT.base());
        assertEquals(2, Skill.BASH.damage);
    }

    @Test void allThreeSettingsAreBoundedAndTranslatedInTheGameModesCategory() throws Exception {
        for (String language : List.of("zh_cn", "zh_tw", "en_us")) {
            try (var stream = getClass().getResourceAsStream("/assets/config_translations/lang/" + language + ".json")) {
                assertNotNull(stream);
                var lang = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
                for (String name : List.of("nianClawDamage", "nianChargeDamage", "nianRoarDamage")) {
                    var field = SREConfig.class.getField(name);
                    assertEquals(int.class, field.getType());
                    assertEquals("gamemodes", field.getAnnotation(ConfigEntry.Category.class).value());
                    var range = field.getAnnotation(ConfigEntry.BoundedDiscrete.class);
                    assertEquals(1, range.min());
                    assertEquals(NianBeastDamage.MAX, range.max());
                    String key = "text.autoconfig.starrailexpress.option." + name;
                    assertFalse(lang.get(key).getAsString().isBlank());
                    assertFalse(lang.get(key + ".@Tooltip").getAsString().isBlank());
                }
            }
        }
    }
}
