package org.agmas.noellesroles.emote;

import com.google.gson.JsonParser;
import org.agmas.noellesroles.client.emote.EmoteClips;
import org.agmas.noellesroles.client.motion.PoseMixer;
import org.agmas.noellesroles.client.motion.PoseClip.Bone;
import org.junit.jupiter.api.Test;

import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class SreEmoteAddonTest {
    private static final Path ADDON = Path.of("../sre-skin/src/main/resources/assets/sre_emotes");

    @Test void addonCatalogRequiresUnlockUnlessExplicitlyOptedOut() throws Exception {
        var addon = EmoteCatalog.read(new StringReader("""
                [{"id":"new_sticker"},{"id":"free_sticker","requires_unlock":false}]
                """), "sre_emotes", true);
        assertTrue(addon.get("new_sticker").requiresUnlock());
        assertFalse(addon.get("free_sticker").requiresUnlock());
        var builtIn = EmoteCatalog.read(new StringReader("[{\"id\":\"default_sticker\"}]"), "noellesroles");
        assertFalse(builtIn.get("default_sticker").requiresUnlock());
    }

    @Test void addonEmotesAreLockedLocalizedAndPlayable() throws Exception {
        assumeTrue(Files.exists(ADDON.resolve("emotes.json")), "sre-skin is not checked out");
        try (var reader = Files.newBufferedReader(ADDON.resolve("emotes.json"), StandardCharsets.UTF_8)) {
            var catalog = EmoteCatalog.read(reader, "sre_emotes", true);
            assertTrue(catalog.keySet().containsAll(Set.of("star_pose", "doze", "stretch", "think", "flex",
                    "heart_hands", "peek", "eureka", "disco", "slump", "shiver", "sneeze", "kick",
                    "lucky_star", "sleepy_moon", "heart_eyes", "thumbs_up", "sparkles", "sweat_drop")));
            for (var lang : List.of("zh_cn", "zh_tw", "en_us")) {
                try (var langReader = Files.newBufferedReader(ADDON.resolve("lang/" + lang + ".json"), StandardCharsets.UTF_8)) {
                    var names = JsonParser.parseReader(langReader).getAsJsonObject();
                    for (var entry : catalog.values()) assertTrue(names.has(entry.nameKey()), entry.id() + " / " + lang);
                }
            }
            for (var entry : catalog.values()) {
                assertTrue(entry.requiresUnlock(), entry.id());
                if (entry.kind() == EmoteCooldowns.Kind.STICKER) {
                    assertTrue(Files.exists(ADDON.resolve("textures/emote/" + entry.id() + ".png")), entry.id());
                    continue;
                }
                var clip = EmoteClips.build(entry);
                var mixer = new PoseMixer();
                mixer.play(clip, 0, 0);
                float motion = 0;
                for (float t = 0; t < clip.duration(); t += .5f) {
                    var right = mixer.sample(t, false);
                    var left = mixer.sample(t, true);
                    for (var bone : Bone.values()) {
                        assertEquals(right.pitch(bone), left.pitch(bone), .001f, entry.id());
                        assertEquals(-right.yaw(bone), left.yaw(bone), .001f, entry.id());
                        assertEquals(-right.roll(bone), left.roll(bone), .001f, entry.id());
                        float angle = Math.abs(right.pitch(bone)) + Math.abs(right.yaw(bone)) + Math.abs(right.roll(bone));
                        if (t == 0 || t >= clip.duration() - .5f) assertTrue(angle < 5, entry.id());
                        if (bone != Bone.VIEW) motion = Math.max(motion, angle);
                    }
                }
                assertTrue(motion >= 15, entry.id());
                assertTrue(mixer.finished(clip.duration()));
            }
        }
    }
}
