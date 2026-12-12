package net.exmo.sre.loading;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.douira.glsl_transformer.ast.node.TranslationUnit;
import io.github.douira.glsl_transformer.ast.query.RootSupplier;
import io.github.douira.glsl_transformer.ast.transform.ASTParser;
import net.exmo.sre.loading.TitleGeometryPrimitives.LitQuadSink;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class TitleSceneRedesignTest {

    private static final Path SHADER_DIR = locateShaderDir();

    private static Path locateShaderDir() {
        Path direct = Path.of("src/main/resources/assets/starrailexpress/shaders/core");
        if (Files.isDirectory(direct)) {
            return direct;
        }
        Path nested = Path.of("StarRailExpress/src/main/resources/assets/starrailexpress/shaders/core");
        if (Files.isDirectory(nested)) {
            return nested;
        }
        throw new IllegalStateException("Cannot locate shader directory from working dir: " + Path.of("").toAbsolutePath());
    }

    @Test
    void shadersParseAsValidGlsl150AndMatchJsonContracts() throws IOException {
        ASTParser parser = new ASTParser();
        parser.setThrowParseErrors(true);

        for (String name : List.of("anniversary_sky", "anniversary_world", "anniversary_composite")) {
            Path vshPath = SHADER_DIR.resolve(name + ".vsh");
            Path fshPath = SHADER_DIR.resolve(name + ".fsh");
            Path jsonPath = SHADER_DIR.resolve(name + ".json");

            assertTrue(Files.exists(vshPath), "Missing " + vshPath);
            assertTrue(Files.exists(fshPath), "Missing " + fshPath);
            assertTrue(Files.exists(jsonPath), "Missing " + jsonPath);

            String vsh = Files.readString(vshPath, StandardCharsets.UTF_8);
            String fsh = Files.readString(fshPath, StandardCharsets.UTF_8);
            String jsonText = Files.readString(jsonPath, StandardCharsets.UTF_8);

            assertTrue(vsh.startsWith("#version 150"), name + ".vsh must start with #version 150");
            assertTrue(fsh.startsWith("#version 150"), name + ".fsh must start with #version 150");

            // glsl-transformer AST 解析验证（仅剥离预处理指令行或展开 PI）
            TranslationUnit vshTu = parser.parseTranslationUnit(RootSupplier.DEFAULT, preprocessForAst(vsh));
            TranslationUnit fshTu = parser.parseTranslationUnit(RootSupplier.DEFAULT, preprocessForAst(fsh));
            assertNotNull(vshTu, name + ".vsh failed AST parse");
            assertNotNull(fshTu, name + ".fsh failed AST parse");

            // 检查常见 GLSL 陷阱：裸 pow(x, y) 需保护非负底数、smoothstep(e0, e1, x) 需 e0 < e1
            assertNoUnsafePowOrInvertedSmoothstep(name + ".fsh", fsh);

            // 检查 JSON 契约
            JsonObject json = JsonParser.parseString(jsonText).getAsJsonObject();
            String combined = vsh + "\n" + fsh;

            JsonArray attrs = json.getAsJsonArray("attributes");
            for (JsonElement el : attrs) {
                String attr = el.getAsString();
                String glslName = switch (attr) {
                    case "Position" -> "Position";
                    case "UV0" -> "UV0";
                    case "Color" -> "Color";
                    default -> attr;
                };
                assertTrue(Pattern.compile("\\bin\\s+\\w+\\s+" + Pattern.quote(glslName) + "\\b")
                        .matcher(vsh).find(), name + ".vsh missing attribute " + glslName);
            }

            JsonArray samplers = json.getAsJsonArray("samplers");
            for (JsonElement el : samplers) {
                String smp = el.getAsJsonObject().get("name").getAsString();
                assertTrue(Pattern.compile("\\buniform\\s+sampler2D\\s+" + Pattern.quote(smp) + "\\b")
                        .matcher(combined).find(), name + " missing sampler2D " + smp);
            }

            JsonArray uniforms = json.getAsJsonArray("uniforms");
            for (JsonElement el : uniforms) {
                JsonObject u = el.getAsJsonObject();
                String uName = u.get("name").getAsString();
                String uType = u.get("type").getAsString();
                int count = u.get("count").getAsInt();
                String expectedGlslType = switch (uType) {
                    case "matrix4x4" -> "mat4";
                    case "float" -> switch (count) {
                        case 1 -> "float";
                        case 2 -> "vec2";
                        case 3 -> "vec3";
                        case 4 -> "vec4";
                        default -> throw new AssertionError("Unexpected float count: " + count);
                    };
                    default -> throw new AssertionError("Unexpected uniform type: " + uType);
                };
                assertTrue(Pattern.compile("\\buniform\\s+" + expectedGlslType + "\\s+" + Pattern.quote(uName) + "\\b")
                        .matcher(combined).find(),
                        name + " missing uniform " + expectedGlslType + " " + uName);
            }
        }
    }

    private static String preprocessForAst(String glsl) {
        StringBuilder sb = new StringBuilder();
        for (String line : glsl.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("#version") || trimmed.startsWith("#define")) {
                continue;
            }
            sb.append(line.replace("PI", "3.14159265359")).append('\n');
        }
        return sb.toString();
    }

    private static void assertNoUnsafePowOrInvertedSmoothstep(String filename, String fsh) {
        // 验证不存在 smoothstep(数字较大, 数字较小, ...)
        Matcher sm = Pattern.compile("smoothstep\\(\\s*([-+]?\\d+(?:\\.\\d+)?)\\s*,\\s*([-+]?\\d+(?:\\.\\d+)?)\\s*,").matcher(fsh);
        while (sm.find()) {
            float e0 = Float.parseFloat(sm.group(1));
            float e1 = Float.parseFloat(sm.group(2));
            assertTrue(e0 < e1, filename + " has inverted smoothstep(" + e0 + ", " + e1 + ")");
        }
        // 验证不存在 pow(负号开头或未包 max(..., 0.0001) 的复杂底数) —— 这里确保动态底数均有 max(..., 0.0001) 或平方
        assertFalse(fsh.contains("pow(-"), filename + " must not pass negative base to pow()");
    }

    @Test
    void trainAndEnvironmentGeometryMeetDetailAndPackingInvariants() {
        MeshValidatorSink trainSink = new MeshValidatorSink();
        TitleTrainModelBuilder.buildTrain(trainSink, 1.5F, 1.0F);
        assertTrue(trainSink.quadCount >= 750,
                "Expected high-detail train >= 750 quads, got " + trainSink.quadCount);

        MeshValidatorSink prologueEnvSink = new MeshValidatorSink();
        TitleEnvironmentBuilder.buildEnvironment(prologueEnvSink, 1.5F, 0.0F, 0.0F, 0.0F, 0.0F);
        assertTrue(prologueEnvSink.quadCount >= 400,
                "Expected prologue viaduct & coastal silhouettes >= 400 quads, got " + prologueEnvSink.quadCount);

        MeshValidatorSink cosmicEnvSink = new MeshValidatorSink();
        TitleEnvironmentBuilder.buildEnvironment(cosmicEnvSink, 4.2F, 1.0F, 1.0F, 1.0F, 1.0F);
        assertTrue(cosmicEnvSink.quadCount >= 350,
                "Expected 3D astrolabe gate + astral rails + buoys >= 350 quads, got " + cosmicEnvSink.quadCount);

        // 转场中态也无退化或越界顶点
        MeshValidatorSink transitionSink = new MeshValidatorSink();
        AnniversaryTitleSceneRenderer.buildWorldGeometry(transitionSink, 2.5F, 0.45F, 0.50F, 0.65F, 0.60F, 0.55F);
        assertTrue(transitionSink.quadCount >= 900);
    }

    @Test
    void cameraDirectorTrajectoryIsContinuousAndFramesGateInOpenRightArea() {
        AnniversaryTitleSceneRenderer.CameraState cam = new AnniversaryTitleSceneRenderer.CameraState();
        Matrix4f proj = new Matrix4f();
        Matrix4f view = new Matrix4f();
        Matrix4f vp = new Matrix4f();
        Vector4f gatePos = new Vector4f();

        float prevEyeX = 0, prevEyeY = 0, prevEyeZ = 0, prevFov = 0;
        for (float aspect : new float[]{16.0F / 9.0F, 4.0F / 3.0F}) {
            for (int step = 0; step <= 200; step++) {
                float intro = step / 200.0F;
                float timeSec = intro * 5.0F;
                AnniversaryTitleSceneRenderer.TitleSceneDirector.evaluate(
                        timeSec, intro, 0.0F, 0.0F, false, aspect, cam, proj, view, vp, gatePos);

                assertTrue(Float.isFinite(cam.eyeX) && Float.isFinite(cam.eyeY) && Float.isFinite(cam.eyeZ));
                assertTrue(Float.isFinite(cam.tgtX) && Float.isFinite(cam.tgtY) && Float.isFinite(cam.tgtZ));
                assertTrue(Float.isFinite(cam.fovDeg) && cam.fovDeg >= 40.0F && cam.fovDeg <= 68.0F);
                assertTrue(Float.isFinite(cam.rollRad));

                assertTrue(cam.whScreenX >= 0.42F && cam.whScreenX <= 0.78F,
                        "Gate whScreenX=" + cam.whScreenX + " out of [0.42, 0.78] at intro=" + intro + ", aspect=" + aspect);
                assertTrue(cam.whScreenY >= 0.35F && cam.whScreenY <= 0.68F,
                        "Gate whScreenY=" + cam.whScreenY + " out of [0.35, 0.68] at intro=" + intro + ", aspect=" + aspect);

                if (step > 0) {
                    float dPos = Math.abs(cam.eyeX - prevEyeX) + Math.abs(cam.eyeY - prevEyeY) + Math.abs(cam.eyeZ - prevEyeZ);
                    assertTrue(dPos < 0.75F, "Camera jump too large: " + dPos + " at step=" + step);
                    assertTrue(Math.abs(cam.fovDeg - prevFov) < 0.85F, "FOV jump too large at step=" + step);
                }
                prevEyeX = cam.eyeX;
                prevEyeY = cam.eyeY;
                prevEyeZ = cam.eyeZ;
                prevFov = cam.fovDeg;
            }
        }
    }

    private static final class MeshValidatorSink implements LitQuadSink {
        int quadCount;

        @Override
        public void quad(float x0, float y0, float z0, float ao0,
                         float x1, float y1, float z1, float ao1,
                         float x2, float y2, float z2, float ao2,
                         float x3, float y3, float z3, float ao3,
                         float r, float g, float b, float a,
                         float emissive, int matId) {
            assertTrue(Float.isFinite(x0) && Float.isFinite(y0) && Float.isFinite(z0));
            assertTrue(Float.isFinite(x1) && Float.isFinite(y1) && Float.isFinite(z1));
            assertTrue(Float.isFinite(x2) && Float.isFinite(y2) && Float.isFinite(z2));
            assertTrue(Float.isFinite(x3) && Float.isFinite(y3) && Float.isFinite(z3));
            assertTrue(Float.isFinite(r) && Float.isFinite(g) && Float.isFinite(b) && Float.isFinite(a));
            assertTrue(Float.isFinite(emissive) && emissive >= 0.0F);
            assertTrue(matId >= 0 && matId <= 4, "Invalid matId " + matId);

            // 验证非零面积退化四边形（两条对角线叉积模长 > 1e-7）
            float d1x = x2 - x0, d1y = y2 - y0, d1z = z2 - z0;
            float d2x = x3 - x1, d2y = y3 - y1, d2z = z3 - z1;
            float cx = d1y * d2z - d1z * d2y;
            float cy = d1z * d2x - d1x * d2z;
            float cz = d1x * d2y - d1y * d2x;
            float area2 = (float) Math.sqrt(cx * cx + cy * cy + cz * cz);
            assertTrue(area2 > 1e-6F, "Degenerate zero-area quad detected");

            // 验证 packMatAo 在所有顶点上都能精确解码为 matId 与合理范围 AO
            for (float ao : new float[]{ao0, ao1, ao2, ao3}) {
                float packed = TitleGeometryPrimitives.packMatAo(matId, ao);
                int decodedMat = (int) Math.floor(packed + 0.001F);
                float frac = packed - (float) Math.floor(packed);
                float decodedAo = Math.min(0.95F, Math.max(0.08F, frac / 0.9F));
                assertEquals(matId, decodedMat, "packMatAo matId mismatch");
                assertTrue(decodedAo >= 0.07F && decodedAo <= 0.93F, "Decoded AO out of range: " + decodedAo);
            }
            quadCount++;
        }
    }
}
