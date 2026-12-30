package io.wifi.starrailexpress.game.modes.funny.nianshou;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.*;

class NianGunResourceTest {
    private static final String MODELS = "/assets/starrailexpress/models/item/nian_firework_gun";
    private static final String TAGS = "/data/starrailexpress/tags/item/";

    private JsonObject json(String path) throws IOException {
        try (var stream = getClass().getResourceAsStream(path + ".json")) {
            assertNotNull(stream, path);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test void usesTheTrainGunPoseWithoutBecomingAGenericGun() throws IOException {
        var name = new JsonPrimitive("starrailexpress:nian_firework_gun");
        var held = json(TAGS + "held_like_guns").getAsJsonArray("values");
        assertTrue(held.contains(new JsonPrimitive("#starrailexpress:guns")));
        assertTrue(held.contains(name));
        assertFalse(json(TAGS + "guns").getAsJsonArray("values").contains(name));
        var display = json(MODELS + "_common").getAsJsonObject("display");
        for (String hand : new String[]{"righthand", "lefthand"}) {
            var view = display.getAsJsonObject("thirdperson_" + hand);
            assertTrue(Math.abs(view.getAsJsonArray("rotation").get(0).getAsFloat()) < 15,
                    "列车已抬起手臂，不再叠加普通手持的举枪角");
            assertNotNull(display.getAsJsonObject("firstperson_" + hand));
        }
    }

    @Test void everyModuleCombinationResolvesToDistinctGeometryAndTheSameGrip() throws IOException {
        var base = json(MODELS);
        var overrides = base.getAsJsonArray("overrides");
        assertEquals(26, overrides.size());
        var shapes = new HashSet<String>();
        for (int i = 0; i <= 26; i++) {
            var model = base;
            if (i > 0) {
                var entry = overrides.get(i - 1).getAsJsonObject();
                assertEquals(i, entry.getAsJsonObject("predicate").get("custom_model_data").getAsInt());
                assertEquals("starrailexpress:item/nian_firework_gun_" + i, entry.get("model").getAsString());
                model = json(MODELS + "_" + i);
            }
            assertEquals("starrailexpress:item/nian_firework_gun_common", model.get("parent").getAsString());
            assertFalse(model.has("display"));
            assertTrue(shapes.add(model.getAsJsonArray("elements").toString()), "重复模型：" + i);
        }
        try (var texture = getClass().getResourceAsStream("/assets/starrailexpress/textures/item/nian_firework_gun.png")) {
            assertNotNull(texture);
            assertNotNull(javax.imageio.ImageIO.read(texture));
        }
    }
}
