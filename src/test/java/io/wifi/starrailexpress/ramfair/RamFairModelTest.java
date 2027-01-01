package io.wifi.starrailexpress.ramfair;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RamFairModelTest {
    private static final String ASSETS = "/assets/starrailexpress/";
    private static final String BED = "ram_fair_cloud_bed";
    private static final List<String> FACING = List.of("north", "east", "south", "west");

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void furnitureHasCompleteItemsModelsTranslationsAndDrops() throws IOException {
        List<String> ids = new ArrayList<>(List.of(BED));
        for (RamFairStyle style : RamFairStyle.values()) {
            ids.add(style.id());
            if (style.cells().size() > 1 && style.kind != RamFairStyle.Kind.SEAT) {
                var part = variants(style.id() + "_part").getAsJsonObject("");
                assertModel(part.get("model").getAsString(), false);
            }
        }
        assertEquals(24, new HashSet<>(ids).size());
        var servings = List.of("ram_fair_custard_bun", "ram_fair_plum_tea", "ram_fair_fortune_cake");
        for (String serving : servings) assertModel("starrailexpress:item/" + serving, true);
        for (String lang : List.of("zh_cn", "zh_tw", "en_us")) {
            var names = read(ASSETS + "lang/" + lang);
            for (String id : ids) assertTrue(names.has("block.starrailexpress." + id), lang + ": " + id);
            var introductions = read("/assets/map_intro/lang/" + lang);
            assertTrue(introductions.has("map_intro.block.starrailexpress." + BED + ".desc"));
            assertTrue(names.has("item_group.starrailexpress.ram_fair"));
            assertTrue(names.has("tooltip.starrailexpress.ram_fair.train_light"));
            assertTrue(names.has("tooltip.starrailexpress.ram_fair.cart"));
            assertTrue(names.has("hud.sre.interaction_hint.ram_fair_light"));
            assertTrue(names.has("hud.sre.interaction_hint.ram_fair_drum"));
            for (String serving : servings) assertTrue(names.has("item.starrailexpress." + serving));
            for (RamFairStyle style : RamFairStyle.values()) {
                if (style.isTaskPoint()) {
                    String key = "map_intro.block.starrailexpress." + style.id() + ".desc";
                    assertTrue(introductions.has(key), lang + ": " + key);
                    assertFalse(introductions.get(key).getAsString().isBlank(), lang + ": " + key);
                }
            }
        }
        for (String id : ids) {
            assertModel("starrailexpress:item/" + id, true);
            var states = variants(id);
            for (var entry : states.entrySet()) {
                var variant = entry.getValue().getAsJsonObject();
                assertModel(variant.get("model").getAsString(), true);
            }
            var pool = read("/data/starrailexpress/loot_table/blocks/" + id).getAsJsonArray("pools").get(0).getAsJsonObject();
            assertEquals("starrailexpress:" + id, pool.getAsJsonArray("entries").get(0).getAsJsonObject().get("name").getAsString());
            if (id.equals(BED) || id.equals("ram_fair_cloud_loveseat")) {
                var condition = pool.getAsJsonArray("conditions").get(1).getAsJsonObject();
                assertEquals("starrailexpress:" + id, condition.get("block").getAsString());
                var properties = condition.getAsJsonObject("properties");
                if (id.equals(BED)) assertEquals("head", properties.get("part").getAsString());
                else assertEquals("false", properties.get("right").getAsString());
            }
        }
    }

    @Test
    void lampLooksLitOnlyWhenBothSwitchAndPowerAreOn() throws IOException {
        for (RamFairStyle style : RamFairStyle.values()) {
            if (!style.hasTrainLight()) continue;
            var states = variants(style.id());
            assertEquals(16, states.size(), style.id());
            for (String facing : FACING) {
                for (boolean active : new boolean[]{true, false}) {
                    for (boolean lit : new boolean[]{true, false}) {
                        String key = "active=" + active + ",facing=" + facing + ",lit=" + lit;
                        var variant = states.getAsJsonObject(key);
                        assertNotNull(variant, key);
                        String on = "starrailexpress:block/ram_fair/" + style.getSerializedName();
                        assertEquals(on + (active && lit ? "" : "_off"), variant.get("model").getAsString());
                        assertEquals(FACING.indexOf(facing) * 90, variant.get("y").getAsInt());
                    }
                }
            }
        }
    }

    @Test
    void bedPillowsFollowTheHeadAndBothHalvesMeetAtTheSeam() throws IOException {
        var states = variants(BED);
        assertEquals(8, states.size());
        for (String part : List.of("foot", "head")) {
            String path = "block/ram_fair/cloud_bed_" + part;
            for (String facing : FACING) {
                var variant = states.getAsJsonObject("facing=" + facing + ",part=" + part);
                assertEquals("starrailexpress:" + path, variant.get("model").getAsString());
                assertEquals((FACING.indexOf(facing) * 90 + 180) % 360, variant.get("y").getAsInt());
            }
            var elements = read(ASSETS + "models/" + path).getAsJsonArray("elements");
            boolean pillow = false, seam = false;
            for (var element : elements) {
                var box = element.getAsJsonObject();
                if (box.get("name").getAsString().equals("枕芯")) pillow = true;
                if (box.get("name").getAsString().equals("木床")) {
                    boolean head = part.equals("head");
                    assertEquals(head ? 0 : 16, box.getAsJsonArray(head ? "from" : "to").get(2).getAsDouble(), 1e-6);
                    assertFalse(box.getAsJsonObject("faces").has(head ? "north" : "south"));
                    seam = true;
                }
            }
            assertTrue(seam);
            assertEquals(part.equals("head"), pillow);
        }
    }

    private static JsonObject variants(String id) throws IOException {
        return read(ASSETS + "blockstates/" + id).getAsJsonObject("variants");
    }

    private static JsonObject read(String path) throws IOException {
        try (var stream = RamFairModelTest.class.getResourceAsStream(path + ".json")) {
            assertNotNull(stream, path);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static void assertModel(String id, boolean visible) throws IOException {
        Map<String, String> textures = new HashMap<>();
        var seen = new HashSet<String>();
        JsonObject geometry = null;
        String parent = id;
        while (parent.startsWith("starrailexpress:")) {
            assertTrue(seen.add(parent), id);
            var data = read(ASSETS + "models/" + parent.substring(parent.indexOf(':') + 1));
            assertFalse(data.has("credit"), id);
            if (data.has("textures")) data.getAsJsonObject("textures").entrySet().forEach(entry ->
                    textures.putIfAbsent(entry.getKey(), entry.getValue().getAsString()));
            if (geometry == null && data.has("elements")) geometry = data;
            if (!data.has("parent")) break;
            parent = data.get("parent").getAsString();
        }
        assertNotNull(geometry, id);
        assertEquals(visible, !geometry.getAsJsonArray("elements").isEmpty(), id);
        assertTrue(textures.containsKey("particle"), id);
        for (var element : geometry.getAsJsonArray("elements")) {
            for (var face : element.getAsJsonObject().getAsJsonObject("faces").entrySet()) {
                String ref = face.getValue().getAsJsonObject().get("texture").getAsString();
                assertTrue(textures.containsKey(ref.substring(1)), id + ": " + ref);
            }
        }
        for (String texture : new HashSet<>(textures.values())) {
            String path = ASSETS + "textures/" + texture.substring(texture.indexOf(':') + 1) + ".png";
            try (var stream = RamFairModelTest.class.getResourceAsStream(path)) {
                assertNotNull(stream, path);
                var png = new DataInputStream(stream);
                assertEquals(0x89504E470D0A1A0AL, png.readLong(), path);
                while (true) {
                    int length = png.readInt();
                    String chunk = new String(png.readNBytes(4), StandardCharsets.US_ASCII);
                    assertFalse(List.of("tEXt", "zTXt", "iTXt").contains(chunk), path);
                    png.skipNBytes(length + 4L);
                    if (chunk.equals("IEND")) break;
                }
            }
        }
    }
}
