package io.wifi.starrailexpress.jiangnan;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** 江南方块放置后走像素模型：逐向方块状态要对齐模型朝向，模型元素与贴图变量都要能解析。 */
class JiangnanBlockModelTest {
    /** 有水平朝向、需要按 facing 旋转模型的江南方块。 */
    private static final List<String> FACING_BLOCKS = List.of(
            "jiangnan_arch_bridge_trim", "jiangnan_bronze_bell",
            "jiangnan_lattice_panel",
            "jiangnan_stone_lantern", "jiangnan_taishi_chair");
    private static final String[] FACING_ORDER = {"north", "east", "south", "west"};
    private static final int[] FACING_TURN = {0, 90, 180, 270};
    private static final List<String> MODEL_BLOCKS = List.of(
            "jiangnan_arch_bridge_trim", "jiangnan_bamboo_cluster", "jiangnan_bronze_bell",
            "jiangnan_carved_apron", "jiangnan_calligraphy_desk", "jiangnan_culvert_hatch",
            "jiangnan_curved_eave", "jiangnan_diamond_window", "jiangnan_drip_eave",
            "jiangnan_drum_stool", "jiangnan_dye_rack", "jiangnan_gilt_plaque",
            "jiangnan_lattice_panel", "jiangnan_lotus_pond", "jiangnan_moon_bridge",
            "jiangnan_moon_window", "jiangnan_opera_gong", "jiangnan_palace_lantern",
            "jiangnan_pavilion_roof", "jiangnan_roof_ridge", "jiangnan_silk_lantern",
            "jiangnan_stone_balustrade", "jiangnan_stone_lantern", "jiangnan_taihu_rock",
            "jiangnan_taishi_chair", "jiangnan_tea_stove", "jiangnan_timber_bracket",
            "jiangnan_transom", "jiangnan_well_winch", "jiangnan_willow_canopy");

    @Test
    void facingBlocksRotateTheirModel() throws IOException {
        for (String block : FACING_BLOCKS) {
            JsonObject variants = read("blockstates/" + block).getAsJsonObject("variants");
            assertEquals(4, variants.size(), block + " 缺少逐向方块状态");
            for (int i = 0; i < FACING_ORDER.length; i++) {
                JsonObject variant = variants.getAsJsonObject("facing=" + FACING_ORDER[i]);
                String where = block + " facing=" + FACING_ORDER[i];
                assertNotNull(variant, where);
                assertEquals("starrailexpress:block/" + block, variant.get("model").getAsString(), where);
                int turn = variant.has("y") ? variant.get("y").getAsInt() : 0;
                assertEquals(FACING_TURN[i], turn, where);
            }
        }
    }

    @Test
    void palaceLanternSelectsWallBracketForEveryFacing() throws IOException {
        var variants = read("blockstates/jiangnan_palace_lantern").getAsJsonObject("variants");
        assertEquals(8, variants.size());
        for (int i = 0; i < FACING_ORDER.length; i++) {
            for (boolean mounted : new boolean[]{false, true}) {
                var variant = variants.getAsJsonObject("facing=" + FACING_ORDER[i] + ",wall_mounted=" + mounted);
                assertEquals("starrailexpress:block/jiangnan_palace_lantern" + (mounted ? "_wall" : ""),
                        variant.get("model").getAsString());
                assertEquals(FACING_TURN[i], variant.has("y") ? variant.get("y").getAsInt() : 0);
            }
        }
    }

    @Test
    void connectedEavesAndCeilingHatchesSelectTheirModels() throws IOException {
        var eaves = read("blockstates/jiangnan_curved_eave").getAsJsonObject("variants");
        var hatches = read("blockstates/jiangnan_culvert_hatch").getAsJsonObject("variants");
        assertEquals(16, eaves.size());
        assertEquals(24, hatches.size());
        for (int i = 0; i < FACING_ORDER.length; i++) {
            String facing = FACING_ORDER[i];
            for (boolean left : new boolean[]{false, true}) {
                for (boolean right : new boolean[]{false, true}) {
                    var variant = eaves.getAsJsonObject("facing=" + facing + ",left=" + left + ",right=" + right);
                    String suffix = left && right ? "_middle" : left ? "_right" : right ? "_left" : "";
                    assertEquals("starrailexpress:block/jiangnan_curved_eave" + suffix, variant.get("model").getAsString());
                    assertEquals(FACING_TURN[i], variant.has("y") ? variant.get("y").getAsInt() : 0);
                }
            }
            for (String face : List.of("floor", "ceiling", "wall")) {
                for (boolean open : new boolean[]{false, true}) {
                    var variant = hatches.getAsJsonObject("face=" + face + ",facing=" + facing + ",open=" + open);
                    assertEquals("starrailexpress:block/jiangnan_culvert_hatch" + (open ? "_open" : ""), variant.get("model").getAsString());
                    assertEquals(FACING_TURN[i], variant.has("y") ? variant.get("y").getAsInt() : 0);
                    assertEquals(face.equals("ceiling") ? 180 : 0, variant.has("x") ? variant.get("x").getAsInt() : 0);
                }
            }
        }
    }

    @Test
    void everyBambooStemReachesBothBlockBoundaries() throws IOException {
        var elements = read("models/block/jiangnan_bamboo_cluster").getAsJsonArray("elements");
        int stems = 0;
        for (var element : elements) {
            var box = element.getAsJsonObject();
            if (!box.getAsJsonObject("faces").getAsJsonObject("up").get("texture").getAsString().equals("#bamboo")) continue;
            assertEquals(0, box.getAsJsonArray("from").get(1).getAsInt());
            assertEquals(16, box.getAsJsonArray("to").get(1).getAsInt());
            stems++;
        }
        assertEquals(3, stems);
    }

    @Test
    void blockModelsResolveElementsAndTextures() throws IOException {
        for (String block : MODEL_BLOCKS) {
            JsonObject variants = read("blockstates/" + block).getAsJsonObject("variants");
            for (Map.Entry<String, JsonElement> entry : variants.entrySet()) {
                JsonObject variant = entry.getValue().getAsJsonObject();
                String where = block + "[" + entry.getKey() + "]";
                ResolvedModel model = resolve(variant.get("model").getAsString());
                assertFalse(model.elements().isEmpty(), where + " 模型没有元素");
                for (int i = 0; i < model.elements().size(); i++) {
                    JsonObject faces = model.elements().get(i).getAsJsonObject().getAsJsonObject("faces");
                    assertNotNull(faces, where + " elements[" + i + "] 没有 faces");
                    for (Map.Entry<String, JsonElement> face : faces.entrySet()) {
                        String faceWhere = where + " elements[" + i + "]." + face.getKey();
                        verifyTexture(face.getValue().getAsJsonObject().get("texture").getAsString(),
                                model.textures(), faceWhere);
                    }
                }
            }
        }
    }

    private static void verifyTexture(String reference, Map<String, String> textures, String where) {
        String current = reference;
        while (current.startsWith("#")) {
            current = textures.get(current.substring(1));
            assertNotNull(current, where + " 贴图变量 " + reference + " 未定义");
        }
        int colon = current.indexOf(':');
        String namespace = colon < 0 ? "minecraft" : current.substring(0, colon);
        String path = colon < 0 ? current : current.substring(colon + 1);
        if ("minecraft".equals(namespace)) {
            return;
        }
        String resource = "assets/" + namespace + "/textures/" + path + ".png";
        try (InputStream stream = JiangnanBlockModelTest.class.getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(stream, where + " 缺少贴图 " + resource);
        } catch (IOException e) {
            throw new AssertionError(where + " 无法读取贴图 " + resource, e);
        }
    }

    private static ResolvedModel resolve(String modelId) throws IOException {
        Map<String, String> textures = new LinkedHashMap<>();
        List<JsonElement> elements = new ArrayList<>();
        String current = modelId;
        while (current != null && current.startsWith("starrailexpress:")) {
            JsonObject data = read("models/" + current.substring("starrailexpress:".length()));
            JsonObject textureObject = data.getAsJsonObject("textures");
            if (textureObject != null) {
                for (Map.Entry<String, JsonElement> entry : textureObject.entrySet()) {
                    textures.putIfAbsent(entry.getKey(), entry.getValue().getAsString());
                }
            }
            // 只取最近一层定义的 elements，与游戏内继承规则一致。
            if (elements.isEmpty() && data.has("elements")) {
                data.getAsJsonArray("elements").forEach(elements::add);
            }
            current = data.has("parent") ? data.get("parent").getAsString() : null;
        }
        return new ResolvedModel(textures, elements);
    }

    private static JsonObject read(String path) throws IOException {
        try (InputStream stream = JiangnanBlockModelTest.class.getResourceAsStream(
                "/assets/starrailexpress/" + path + ".json")) {
            assertNotNull(stream, path);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private record ResolvedModel(Map<String, String> textures, List<JsonElement> elements) {
    }
}
