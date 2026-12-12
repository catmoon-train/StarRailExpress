package io.wifi.starrailexpress.settlement.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.wifi.starrailexpress.settlement.SettlementSnapshot;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** 28 套列车连环漫画模板路由、高光选优、定格窗口与三语资源完整性回归。 */
class SettlementComicTest {
    private static final UUID MVP = new UUID(0, 1);
    private static final UUID OTHER = new UUID(0, 2);

    private static SettlementSnapshot.Event ev(String type, UUID source, UUID target, String item) {
        return new SettlementSnapshot.Event(10000L, type, source, target, "{}", null, null, item);
    }

    @Test
    void hasAtLeastTwentyEightTemplatesWithCompleteMetadata() {
        SettlementComic.Template[] all = SettlementComic.Template.values();
        assertTrue(all.length >= 28, "至少需要 28 套列车连环漫画模板");
        for (var tpl : all) {
            assertNotNull(tpl.motif);
            assertNotNull(tpl.portraitStyle);
            assertTrue(tpl.titleKey().endsWith(".title"));
            assertTrue(tpl.sfxKey().endsWith(".sfx"));
        }
    }

    @Test
    void routesAllAttackStylesAndTacticalEventsAccurately() {
        assertEquals(SettlementComic.Template.KATANA_IAI,
                SettlementComic.matchTemplate(ev("PLAYER_KILL", MVP, OTHER, "noellesroles:katana"), true, null));
        assertEquals(SettlementComic.Template.DUAL_FLURRY,
                SettlementComic.matchTemplate(ev("PLAYER_KILL", MVP, OTHER, "noellesroles:opposite_dual_blade"), true, null));
        assertEquals(SettlementComic.Template.HEAVY_CLEAVE,
                SettlementComic.matchTemplate(ev("PLAYER_KILL", MVP, OTHER, "wathe:fire_axe"), true, null));
        assertEquals(SettlementComic.Template.BLADE_AMBUSH,
                SettlementComic.matchTemplate(ev("PLAYER_KILL", MVP, OTHER, "wathe:knife"), true, null));
        assertEquals(SettlementComic.Template.BLUNT_CRUSH,
                SettlementComic.matchTemplate(ev("PLAYER_KILL", MVP, OTHER, "wathe:bat"), true, null));
        assertEquals(SettlementComic.Template.SPEAR_PIERCE,
                SettlementComic.matchTemplate(ev("PLAYER_KILL", MVP, OTHER, "noellesroles:thunder_spear"), true, null));
        assertEquals(SettlementComic.Template.THROWING_EDGE,
                SettlementComic.matchTemplate(ev("PLAYER_KILL", MVP, OTHER, "noellesroles:throwing_knife"), true, null));
        assertEquals(SettlementComic.Template.ROPE_SNARE,
                SettlementComic.matchTemplate(ev("ROPE_PULL", MVP, OTHER, null), true, null));
        assertEquals(SettlementComic.Template.REVOLVER_NOON,
                SettlementComic.matchTemplate(ev("PLAYER_KILL", MVP, OTHER, "wathe:revolver"), false, null));
        assertEquals(SettlementComic.Template.DERRINGER_POINTBLANK,
                SettlementComic.matchTemplate(ev("PLAYER_KILL", MVP, OTHER, "wathe:derringer"), false, null));
        assertEquals(SettlementComic.Template.SNIPER_CROSSHAIR,
                SettlementComic.matchTemplate(ev("PLAYER_KILL", MVP, OTHER, "wathe:sniper_rifle"), false, null));
        assertEquals(SettlementComic.Template.SHOTGUN_BLAST,
                SettlementComic.matchTemplate(ev("PLAYER_KILL", MVP, OTHER, "noellesroles:short_shotgun"), false, null));
        assertEquals(SettlementComic.Template.BOW_BARRAGE,
                SettlementComic.matchTemplate(ev("PLAYER_KILL", MVP, OTHER, "minecraft:bow"), false, null));
        assertEquals(SettlementComic.Template.FLAME_INFERNO,
                SettlementComic.matchTemplate(ev("PLAYER_KILL", MVP, OTHER, "noellesroles:flamethrower"), true, null));
        assertEquals(SettlementComic.Template.GRENADE_DETONATION,
                SettlementComic.matchTemplate(ev("GRENADE_THROWN", MVP, OTHER, "wathe:grenade"), true, null));
        assertEquals(SettlementComic.Template.VENOM_CHALICE,
                SettlementComic.matchTemplate(ev("PLAYER_POISONED", MVP, OTHER, null), true, null));
        assertEquals(SettlementComic.Template.TRAP_AMBUSH,
                SettlementComic.matchTemplate(ev("TRAP_TRIGGERED", MVP, OTHER, null), true, null));
        assertEquals(SettlementComic.Template.TRAIN_ABYSS,
                SettlementComic.matchTemplate(ev("PLAYER_KILL", MVP, OTHER, "wathe:fell_out_of_train"), true, null));
        assertEquals(SettlementComic.Template.DARKNESS_TERROR,
                SettlementComic.matchTemplate(ev("BLACKOUT_START", MVP, null, null), true, null));
        assertEquals(SettlementComic.Template.ARCANE_STARFALL,
                SettlementComic.matchTemplate(ev("SKILL_RELEASE", MVP, OTHER, "noellesroles:wizard_fireball"), true, null));
        assertEquals(SettlementComic.Template.THUNDER_JUDGMENT,
                SettlementComic.matchTemplate(ev("PLAYER_KILL", MVP, OTHER, "noellesroles:dictator_judgment"), false, null));
        assertEquals(SettlementComic.Template.VOID_ANOMALY,
                SettlementComic.matchTemplate(ev("PLAYER_KILL", MVP, OTHER, "noellesroles:error404"), true, null));
        assertEquals(SettlementComic.Template.PSYCHIC_MADNESS,
                SettlementComic.matchTemplate(ev("PSYCHO_STATE_CHANGE", MVP, null, null), true, null));
        assertEquals(SettlementComic.Template.ARMOR_SHATTER,
                SettlementComic.matchTemplate(ev("ARMOR_BREAK", OTHER, null, null), false, null));
        assertEquals(SettlementComic.Template.BOMB_DEFUSAL,
                SettlementComic.matchTemplate(ev("BOMB_DEFUSE", MVP, null, null), false, null));
        assertEquals(SettlementComic.Template.AWAKEN_REVIVAL,
                SettlementComic.matchTemplate(ev("PLAYER_REVIVAL", MVP, null, null), false, null));
        assertEquals(SettlementComic.Template.BREACH_INFILTRATE,
                SettlementComic.matchTemplate(ev("DOOR_PRY", MVP, null, "wathe:crowbar"), false, null));
    }

    @Test
    void selectsFlashiestHighlightAndFourOrderedBeats() {
        var snapshot = new SettlementSnapshot("minecraft:overworld", 0, 0, 0, "{}", MVP,
                List.of(new SettlementSnapshot.Actor(MVP, "MVP", "wathe:killer", 0xD9384E, true, false, true, 3, 0),
                        new SettlementSnapshot.Actor(OTHER, "Vic", "wathe:civilian", 0x62C370, false, true, false, 0, 2)),
                List.of(
                        ev("GAME_START", null, null, null),
                        ev("STORE_BUY", MVP, null, "wathe:knife"),
                        ev("BLACKOUT_START", MVP, null, null),
                        ev("GRENADE_THROWN", MVP, OTHER, "wathe:grenade"),
                        ev("PLAYER_KILL", MVP, OTHER, "noellesroles:katana"),
                        ev("GAME_END", null, null, null)
                ));
        var feature = SettlementComic.selectFeature(snapshot, "wathe:knife");
        assertEquals(SettlementComic.Template.KATANA_IAI, feature.primary());
        assertEquals(4, feature.climaxEventIndex());
        assertEquals(4, feature.beats().size());
        int prev = -1;
        int climaxCount = 0;
        for (var b : feature.beats()) {
            assertTrue(b.eventIndex() > prev);
            prev = b.eventIndex();
            if (b.climax()) climaxCount++;
        }
        assertEquals(1, climaxCount);
    }

    @Test
    void climaxStrengthActivatesDuringClimaxEventAndFastForwardFreezeWindow() {
        // 密集多事件局（eventTicks = 10），尾段 [duration - 116, duration - 82] 应激活定格欣赏窗
        int count = 180;
        var events = java.util.stream.IntStream.range(0, count)
                .mapToObj(i -> ev("PLAYER_KILL", MVP, OTHER, "noellesroles:katana")).toList();
        var s = new SettlementSnapshot("minecraft:overworld", 0, 0, 0, "{}", MVP,
                List.of(new SettlementSnapshot.Actor(MVP, "MVP", "wathe:killer", 0xD9384E, true, false, true, 5, 0)),
                events);
        int et = s.eventTicks();
        int dur = s.durationTicks();
        assertTrue(et < 22);
        assertEquals(0, SettlementComic.climaxStrength(200, dur, et, count, 10), 1e-9);
        assertTrue(SettlementComic.climaxStrength(SettlementSnapshot.INTRO_TICKS + 10 * et + 6, dur, et, count, 10) > .5);
        assertTrue(SettlementComic.climaxStrength(dur - 98, dur, et, count, 10) > .5);
        assertEquals(0, SettlementComic.climaxStrength(dur - 40, dur, et, count, 10), 1e-9);
    }

    @Test
    void allTemplatesAndComicBadgesHaveTranslationsAcrossThreeLocales() throws IOException {
        for (String locale : new String[]{"zh_cn", "en_us", "zh_tw"}) {
            JsonObject lang;
            try (var reader = Files.newBufferedReader(Path.of("src/main/resources/assets/starrailexpress/lang/"
                    + locale + ".json"), StandardCharsets.UTF_8)) {
                lang = JsonParser.parseReader(reader).getAsJsonObject();
            }
            assertTrue(lang.has("settlement.starrailexpress.comic.highlight"), locale);
            assertTrue(lang.has("settlement.starrailexpress.hud.bonus.mvp_presence"), locale);
            for (var tpl : SettlementComic.Template.values()) {
                assertTrue(lang.has(tpl.titleKey()), locale + " missing " + tpl.titleKey());
                assertFalse(lang.get(tpl.titleKey()).getAsString().isBlank());
                assertTrue(lang.has(tpl.sfxKey()), locale + " missing " + tpl.sfxKey());
                assertFalse(lang.get(tpl.sfxKey()).getAsString().isBlank());
            }
        }
    }
}
