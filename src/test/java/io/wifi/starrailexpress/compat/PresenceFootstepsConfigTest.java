package io.wifi.starrailexpress.compat;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PresenceFootstepsConfigTest {
    private static final Set<String> VALID_PF_ACOUSTICS = Set.of(
            "_SWIFT", "_SWIM_LAVA", "_SWIM_WATER", "_WING", "bedrock", "bluntwood", "bone", "boots",
            "brickstone", "brush", "brush_straw_transition", "chain", "chainmail", "chimes", "composite",
            "copper", "creaking", "crumblystone", "deckwood", "dirt", "equipment", "fire", "glass",
            "glowstone", "grass", "gravel", "hardmetal", "hardsteel", "heavyboots", "heavymetal",
            "hollowmetal", "honey", "ice", "ladder", "ladder_default", "lavafine", "leaves", "magma",
            "marble", "metalbar", "metalboots", "metalcompressed", "metalgrate", "metalsubparts", "mud",
            "mudfine", "mushroom", "none", "obsidian", "ore", "organic", "organic_dry", "organic_solid",
            "quicksand", "rails", "resin", "rough_slate", "rug", "sand", "sandstone", "scaffold", "slate",
            "slate_ore", "slick", "slime", "snow", "softgrass", "softleaves", "softrug", "softwood",
            "souls", "splash", "squeakycopper", "squeakywood", "stone", "stonemachine", "stoneutility",
            "straw", "waterfine", "wood", "wood_sticky", "woodutility",
            "NOT_EMITTER", "NON_EMITTER", "UNASSIGNED", "MESSY_GROUND"
    );

    @Test
    void blockmapAndPrimitivemapAreValidAndCoverAllModNamespaces() throws Exception {
        Path base = Path.of("src/main/resources/assets/presencefootsteps/config");
        Path blockmapPath = base.resolve("blockmap.json");
        Path primitivemapPath = base.resolve("primitivemap.json");

        assertTrue(Files.isRegularFile(blockmapPath));
        assertTrue(Files.isRegularFile(primitivemapPath));

        JsonObject blockmap = JsonParser.parseString(Files.readString(blockmapPath, StandardCharsets.UTF_8)).getAsJsonObject();
        JsonObject primitivemap = JsonParser.parseString(Files.readString(primitivemapPath, StandardCharsets.UTF_8)).getAsJsonObject();

        assertTrue(blockmap.size() >= 600, "Expected full namespace coverage, got " + blockmap.size());
        assertEquals("rug", blockmap.get("wathe:red_moquette").getAsString());
        assertEquals("hardmetal", blockmap.get("wathe:anthracite_steel").getAsString());
        assertEquals("hardmetal", blockmap.get("starrailexpress:scp_door").getAsString());
        assertEquals("hardmetal", blockmap.get("noellesroles:echo_beacon").getAsString());
        assertTrue(blockmap.has("trainmurdermystery:camera"));
        assertEquals("hollowmetal", primitivemap.get("wathe:block.vent_shaft.step").getAsString());
        assertEquals("hollowmetal", primitivemap.get("trainmurdermystery:block.vent_shaft.step").getAsString());

        assertAllValidAcoustics(blockmap);
        assertAllValidAcoustics(primitivemap);
    }

    private static void assertAllValidAcoustics(JsonObject obj) {
        assertFalse(obj.isEmpty());
        for (Map.Entry<String, JsonElement> entry : obj.entrySet()) {
            String value = entry.getValue().getAsString();
            for (String token : value.split(",")) {
                assertTrue(VALID_PF_ACOUSTICS.contains(token.trim()),
                        "Unknown PF acoustic token '" + token + "' for key " + entry.getKey());
            }
        }
    }
}
