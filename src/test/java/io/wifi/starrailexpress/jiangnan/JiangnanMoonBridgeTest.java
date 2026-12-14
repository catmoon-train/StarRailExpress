package io.wifi.starrailexpress.jiangnan;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.wifi.starrailexpress.jiangnan.block.JiangnanMoonBridgeBlock.Orientation;
import io.wifi.starrailexpress.jiangnan.mesh.JiangnanMoonBridgeGeometry;
import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.StringJoiner;

import static org.junit.jupiter.api.Assertions.*;

class JiangnanMoonBridgeTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void structureTransformsKeepCenterOnCorrectSide() {
        for (Direction.Axis axis : List.of(Direction.Axis.X, Direction.Axis.Z)) {
            for (boolean reversed : new boolean[]{false, true}) {
                var original = new Orientation(axis, reversed);
                Direction center = axis == Direction.Axis.X ? Direction.NORTH : Direction.WEST;
                if (reversed) center = center.getOpposite();
                for (Mirror mirror : Mirror.values()) {
                    for (Rotation rotation : Rotation.values()) {
                        var result = original.transform(mirror, Rotation.NONE).transform(Mirror.NONE, rotation);
                        Direction expected = rotation.rotate(mirror.mirror(center));
                        boolean alongZ = result.axis() == Direction.Axis.Z;
                        int shift = JiangnanMoonBridgeGeometry.transverseShift(result.reversed());
                        for (boolean wide : new boolean[]{false, true}) {
                            var parts = JiangnanMoonBridgeGeometry.build(alongZ, wide);
                            double x = parts.stream().mapToDouble(p -> p.x() - .5).average().orElseThrow();
                            double z = parts.stream().mapToDouble(p -> p.z() - .5).average().orElseThrow();
                            assertEquals(4 * expected.getStepX(), x + (alongZ ? shift : 0), 1e-6);
                            assertEquals(4 * expected.getStepZ(), z + (alongZ ? 0 : shift), 1e-6);
                            for (var part : parts) {
                                int light = (alongZ ? part.lightX() : part.lightZ()) + shift;
                                assertEquals(4, Math.abs(light - 4 * (expected.getStepX() + expected.getStepZ())));
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    void matchesMoonBridgeReference() throws NoSuchAlgorithmException {
        checkBridge(false, true, "f2506b3eef2851d93bd066f8c861a2815adf26d32e1f29a70ccfbfda62687003");
        checkBridge(false, false, "98c1db6a61ca598280eb0036bb5d50412c11c77eff673c80f52306ff9f98346c");
        checkBridge(true, true, "af037f465fb4a87d3a9be5f443dc90f03dd3c67cad3783590e08edd87505e29a");
        checkBridge(true, false, "7f247499f810fd065d8ec33e9c96e0165264ec939eae9d4fc03b63b97d990ea7");
    }

    private static void checkBridge(boolean alongZ, boolean wide, String expected) throws NoSuchAlgorithmException {
        var parts = JiangnanMoonBridgeGeometry.build(alongZ, wide);
        assertEquals(alongZ ? 94 : 102, parts.size());
        // 参考值来自 moonbridge.cjs 原始 part 调用：锚点 (0,69,0)，按材质、中心、缩放、四元数逐件记录。
        StringJoiner records = new StringJoiner("\n");
        for (var p : parts) {
            var q = p.rotation();
            StringJoiner record = new StringJoiner(",");
            record.add(BuiltInRegistries.BLOCK.getKey(p.material()).getPath());
            for (double value : new double[]{p.x(), p.y() + 69, p.z(), p.scaleX(), p.scaleY(), p.scaleZ(), q.x, q.y, q.z, q.w}) {
                record.add(Long.toString(Math.round(value * 100000)));
            }
            records.add(record.toString());
            int transverse = alongZ ? p.lightX() : p.lightZ();
            assertEquals((alongZ ? p.x() : p.z()) > -3.5 ? 0 : -8, transverse);
            assertEquals((int) Math.floor(p.y()), p.lightY());
        }
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(records.toString().getBytes(StandardCharsets.UTF_8));
        assertEquals(expected, HexFormat.of().formatHex(digest), "alongZ=" + alongZ + ", wide=" + wide);
    }

    @Test
    void allStatesHaveResourcesAndNames() throws IOException {
        var variants = read("blockstates/jiangnan_moon_bridge").getAsJsonObject("variants");
        assertEquals(4, variants.size());
        for (String axis : List.of("x", "z")) {
            for (boolean wide : new boolean[]{true, false}) {
                var variant = variants.getAsJsonObject("axis=" + axis + ",wide=" + wide);
                assertEquals("starrailexpress:block/jiangnan_moon_bridge", variant.get("model").getAsString());
            }
        }
        var textures = read("models/block/jiangnan_moon_bridge").getAsJsonObject("textures");
        assertEquals("minecraft:block/chiseled_stone_bricks", textures.get("particle").getAsString());
        assertEquals("minecraft:block/chiseled_stone_bricks", read("models/item/jiangnan_moon_bridge").get("parent").getAsString());
        for (String locale : List.of("zh_cn", "zh_tw", "en_us")) {
            assertFalse(read("lang/" + locale).get("block.starrailexpress.jiangnan_moon_bridge").getAsString().isBlank());
        }
    }

    private static JsonObject read(String path) throws IOException {
        try (var stream = JiangnanMoonBridgeTest.class.getResourceAsStream("/assets/starrailexpress/" + path + ".json")) {
            assertNotNull(stream, path);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
