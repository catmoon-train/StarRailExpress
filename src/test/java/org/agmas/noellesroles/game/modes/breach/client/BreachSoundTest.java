package org.agmas.noellesroles.game.modes.breach.client;

import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.agmas.noellesroles.game.modes.breach.client.BreachSound.*;
import static org.junit.jupiter.api.Assertions.*;

class BreachSoundTest {
    @Test void stepsKeepMidrangeClarityAndCutOffAtTheServerBoundary() {
        var step = profile("step");
        var land = profile("land");
        assertEquals(64, step.range());
        assertEquals(72, land.range());
        assertTrue(step.volume() * attenuation(16, step.range()) > .65f);
        assertTrue(step.volume() * attenuation(32, step.range()) > .5f);
        assertTrue(land.volume() > step.volume() && land.volume() <= 1);
        assertTrue(attenuation(63, step.range()) > 0);
        assertEquals(0, attenuation(64, step.range()));
        assertTrue(attenuation(71, land.range()) > 0);
        assertEquals(0, attenuation(72, land.range()));
    }

    @Test void presenceUsesOneImmediateMonoEventOrTheOriginalMaterial() {
        var sounds = new BreachFootstepSounds(
                JsonParser.parseString("{\"floor\":\"missing,panel\"}").getAsJsonObject(),
                JsonParser.parseString("{\"base\":\"generic\"}").getAsJsonObject(),
                JsonParser.parseString("""
                        {"panel":{"run":{"type":"basic","name":"stride"},
                                  "land":[{"delay":30,"name":"echo"},"impact","tail"]},
                         "generic":{"walk":"soft"}}
                        """).getAsJsonObject(), "pf_presence.");
        var fallback = ResourceLocation.parse("minecraft:block.stone.fall");
        assertEquals("presencefootstepsmono:pf_presence.stride",
                sounds.select("floor", "base", false, fallback, id -> true).toString());
        assertEquals("presencefootstepsmono:pf_presence.impact",
                sounds.select("floor", "base", true, fallback, id -> true).toString());
        assertEquals("presencefootstepsmono:pf_presence.soft",
                sounds.select("floor", "base", true, fallback, id -> id.getPath().endsWith(".soft")).toString());
        assertSame(fallback, sounds.select("floor", "base", true, fallback, id -> false));
        assertSame(fallback, sounds.select("unknown", "", false, fallback, id -> true));
    }

    @Test void audibleBeyondVanillaCutoffWithNoVolumeBoost() {
        assertTrue(attenuation(42, profile("step").range()) > .2f);
        assertTrue(attenuation(50, profile("land").range()) > .1f);
        for (String event : new String[]{"side", "smg", "shot", "rifle", "scope", "heavy"}) {
            var sound = profile(event);
            assertEquals(Kind.GUN, sound.kind());
            assertTrue(sound.volume() > 0 && sound.volume() < 1);
            assertTrue(attenuation(90, sound.range()) > 0);
            assertEquals(0, attenuation(110, sound.range()));
        }
    }

    @Test void fallsOffContinuouslyAndNeverLeaksPastTheRange() {
        for (String event : new String[]{"step", "land", "rifle", "swipe", "heavy_swipe", "reload", "skill",
                "plant", "defuse", "burst", "pulse", "plant_work", "defuse_work"}) {
            int range = profile(event).range();
            float last = attenuation(0, range);
            assertEquals(1, last);
            for (int i = 1; i < range; i++) {
                float current = attenuation(i, range);
                assertTrue(current > 0 && current < last);
                last = current;
            }
            assertEquals(0, attenuation(range, range));
            assertEquals(0, attenuation(Double.NaN, range));
        }
        assertTrue(profile("swipe").range() < profile("heavy_swipe").range());
        assertTrue(profile("reload").range() < profile("skill").range());
        assertNull(profile("purchase"));
    }

    @Test void sectorsMatchMinecraftYawWithoutDisclosingExactBearingOrDistance() {
        assertEquals(0, sector(0, 1));
        assertEquals(3, sector(-1, 0));
        assertEquals(6, sector(0, -1));
        assertEquals(9, sector(1, 0));
        assertEquals(sector(.2, 1), sector(-4, 40));
        assertEquals(sector(-.1, -3), sector(1, -30));
        assertEquals(11, sector(.5, 1));
    }
}
