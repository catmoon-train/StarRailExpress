package io.wifi.starrailexpress.jiangnan;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.wifi.starrailexpress.jiangnan.block.JiangnanJoineryBlock;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.EntityBlock;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class JiangnanJoineryTest {
    private static final List<String> PARTS = List.of("moon_window", "diamond_window", "transom", "carved_apron",
            "gilt_plaque", "timber_bracket", "drip_eave", "roof_ridge", "stone_balustrade", "silk_lantern");
    private static final String ASSETS = "/assets/starrailexpress/";

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static JsonObject read(String path) throws IOException {
        try (var stream = JiangnanJoineryTest.class.getResourceAsStream(ASSETS + path + ".json")) {
            assertNotNull(stream, path);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    void variantsHaveBakedGeometryAndItemModels() throws IOException {
        assertFalse(EntityBlock.class.isAssignableFrom(JiangnanJoineryBlock.class));
        for (String part : PARTS) {
            String id = "jiangnan_" + part;
            String model = "starrailexpress:block/" + id;
            var variants = read("blockstates/" + id).getAsJsonObject("variants");
            assertEquals(model, read("models/item/" + id).get("parent").getAsString());
            if (part.equals("silk_lantern")) {
                assertEquals(model, variants.getAsJsonObject("hanging=false").get("model").getAsString());
                assertEquals(model + "_hanging", variants.getAsJsonObject("hanging=true").get("model").getAsString());
                checkModel(id + "_hanging");
            } else {
                int angle = 0;
                for (String direction : List.of("north", "east", "south", "west")) {
                    var variant = variants.getAsJsonObject("facing=" + direction);
                    assertEquals(model, variant.get("model").getAsString());
                    assertEquals(angle, variant.has("y") ? variant.get("y").getAsInt() : 0, id);
                    angle += 90;
                }
            }
            checkModel(id);
        }
    }

    private static void checkModel(String id) throws IOException {
        var json = read("models/block/" + id);
        var textures = json.getAsJsonObject("textures");
        assertTrue(textures.has("particle"), id);
        var model = BlockModel.fromStream(new StringReader(json.toString()));
        assertFalse(model.getElements().isEmpty(), id);
        for (var element : model.getElements()) {
            for (var face : element.faces.values()) {
                String key = face.texture();
                assertTrue(key.startsWith("#") && textures.has(key.substring(1)), id + ": " + key);
            }
        }
        for (var entry : textures.entrySet()) {
            String texture = entry.getValue().getAsString();
            if (texture.startsWith("starrailexpress:")) {
                assertNotNull(getResource(texture.substring("starrailexpress:".length())), texture);
            }
        }
    }

    private static java.net.URL getResource(String path) {
        return JiangnanJoineryTest.class.getResource(ASSETS + "textures/" + path + ".png");
    }

    @Test
    void everyPartHasAllThreeNames() throws IOException {
        for (String locale : List.of("zh_cn", "zh_tw", "en_us")) {
            var lang = read("lang/" + locale);
            for (String part : PARTS) {
                var name = lang.get("block.starrailexpress.jiangnan_" + part);
                assertNotNull(name, locale + ": " + part);
                assertFalse(name.getAsString().isBlank(), part);
            }
        }
    }
}
