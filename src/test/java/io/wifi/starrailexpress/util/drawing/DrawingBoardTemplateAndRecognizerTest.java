package io.wifi.starrailexpress.util.drawing;

import io.wifi.starrailexpress.util.DrawingBoardRecognizer;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DrawingBoardTemplateAndRecognizerTest {

    private static ZipFile watheZip;
    private static Path mainResourcesDir;
    private static DrawingBoardTemplateExtractor.AssetStreamProvider realBuiltInProvider;

    @BeforeAll
    static void setupBuiltInResources() throws IOException {
        Path cwd = Path.of("").toAbsolutePath();
        Path projectRoot = cwd.endsWith("StarRailExpress") ? cwd : cwd.resolve("StarRailExpress");
        mainResourcesDir = projectRoot.resolve("src/main/resources");
        Path watheJar = projectRoot.resolve("libs/wathe-1.3.2.jar");
        if (Files.isRegularFile(watheJar)) {
            watheZip = new ZipFile(watheJar.toFile());
        }

        realBuiltInProvider = (namespace, relativePath) -> {
            String full = "assets/" + namespace + "/" + relativePath;
            Path local = mainResourcesDir.resolve(full);
            if (Files.isRegularFile(local)) {
                return Files.newInputStream(local);
            }
            if (watheZip != null) {
                ZipEntry entry = watheZip.getEntry(full);
                if (entry != null) {
                    return watheZip.getInputStream(entry);
                }
            }
            return null;
        };

        DrawingBoardRecognizer.getInstance().setAssetProviderForTesting(realBuiltInProvider);
    }

    @AfterAll
    static void tearDown() throws IOException {
        if (watheZip != null) {
            watheZip.close();
        }
    }

    @Test
    void all49BuiltInItemsExtractNonEmptyTemplatesAndSelfRecognize() {
        DrawingBoardRecognizer recognizer = DrawingBoardRecognizer.getInstance();
        int[] categories = recognizer.getAvailableCategories();
        assertEquals(49, categories.length, "Expected all 49 built-in categories to register");

        List<String> emptyFailures = new ArrayList<>();
        List<String> selfRecFailures = new ArrayList<>();

        for (int cat : categories) {
            byte[][] pattern = recognizer.getPatternForCategory(cat);
            assertNotNull(pattern, "Pattern should not be null for category " + cat);
            int fg = countForeground(pattern);
            if (fg < 8 || fg >= 256) {
                emptyFailures.add(cat + "(" + DrawingBoardRecognizer.getItemIdForCategory(cat) + "): fg=" + fg);
            }
            DrawingBoardRecognizer.RecognizeResult res = recognizer.recognizeWithHint(pattern);
            if (res.category != cat) {
                selfRecFailures.add(cat + "->" + res.category + " sim=" + String.format("%.1f", res.similarity));
            }
        }

        assertTrue(emptyFailures.isEmpty(), "Some items failed template extraction: " + emptyFailures);
        assertTrue(selfRecFailures.isEmpty(), "Self-recognition mismatches: " + selfRecFailures);
    }

    @Test
    void builtInProviderIgnoresResourcePackOverrides() throws IOException {
        // 模拟被外部材质包改成全红方块，真实内置资源提供器仍应提取原始小刀贴图
        DrawingBoardTemplateExtractor.AssetStreamProvider overriddenPackProvider = (ns, rel) -> {
            if ("wathe".equals(ns) && rel.equals("textures/item/knife.png")) {
                BufferedImage redBlock = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
                for (int y = 0; y < 16; y++) {
                    for (int x = 0; x < 16; x++) {
                        redBlock.setRGB(x, y, 0xFFFF0000);
                    }
                }
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                ImageIO.write(redBlock, "png", bos);
                return new ByteArrayInputStream(bos.toByteArray());
            }
            return realBuiltInProvider.open(ns, rel);
        };

        ResourceLocation knifeId = ResourceLocation.fromNamespaceAndPath("trainmurdermystery", "knife");
        List<byte[][]> builtInKnife = DrawingBoardTemplateExtractor.extractTemplates(knifeId, null, realBuiltInProvider);
        List<byte[][]> packKnife = DrawingBoardTemplateExtractor.extractTemplates(knifeId, null, overriddenPackProvider);
        assertEquals(1, builtInKnife.size());
        assertEquals(1, packKnife.size());
        // 两者产生明显差异，说明真实识别器不走外部材质包就能免疫覆盖
        int fgBuiltIn = countForeground(builtInKnife.get(0));
        int fgPack = countForeground(packKnife.get(0));
        assertTrue(fgBuiltIn < 120 && fgPack == 256,
                "Built-in knife fg=" + fgBuiltIn + ", overridden pack fg=" + fgPack);
    }

    @Test
    void recognizerHandlesMirrorsRotationsOutlinesAndCustomItems() {
        DrawingBoardRecognizer recognizer = DrawingBoardRecognizer.getInstance();

        // 1. 水平镜像（反方向画的小刀与撬棍）
        byte[][] knifeFlipped = flipH(recognizer.getPatternForCategory(DrawingBoardRecognizer.KNIFE));
        assertEquals(DrawingBoardRecognizer.KNIFE, recognizer.recognize(knifeFlipped));

        byte[][] crowbarFlipped = flipH(recognizer.getPatternForCategory(DrawingBoardRecognizer.CROWBAR));
        assertEquals(DrawingBoardRecognizer.CROWBAR, recognizer.recognize(crowbarFlipped));

        // 2. 平移 + 逆时针旋转 90 度（手枪/斧头等）
        byte[][] axeRot = shift(rotate90(recognizer.getPatternForCategory(DrawingBoardRecognizer.FIRE_AXE)), 1, 0);
        assertEquals(DrawingBoardRecognizer.FIRE_AXE, recognizer.recognize(axeRot));

        // 3. 空心外轮廓画法（类似手铐或炸弹/锁环的空心轮廓，内部留背景白）
        byte[][] notePattern = recognizer.getPatternForCategory(DrawingBoardRecognizer.NOTE);
        byte[][] hollowNote = DrawingBoardPalette.createEmptyCanvas();
        for (int y = 2; y <= 12; y++) {
            for (int x = 3; x <= 12; x++) {
                if (y == 2 || y == 12 || x == 3 || x == 12) {
                    hollowNote[y][x] = 11;
                }
            }
        }
        DrawingBoardRecognizer.RecognizeResult hollowRes = recognizer.recognizeWithHint(hollowNote);
        assertTrue(hollowRes.closestCategory == DrawingBoardRecognizer.NOTE
                        || hollowRes.closestCategory == DrawingBoardRecognizer.PROBLEM_SET
                        || hollowRes.closestCategory == DrawingBoardRecognizer.PASSBOOK,
                "Expected square document-like item, got " + hollowRes.closestCategory + " (note fg=" + countForeground(notePattern) + ")");

        // 4. 极少像素应拒绝
        byte[][] tiny = DrawingBoardPalette.createEmptyCanvas();
        tiny[5][5] = 0;
        tiny[5][6] = 0;
        assertEquals(DrawingBoardRecognizer.UNKNOWN, recognizer.recognize(tiny));

        // 5. 快速添加新物品（以 noellesroles:pliers 为例，无需手写像素，自动提取贴图）
        ResourceLocation pliersId = ResourceLocation.fromNamespaceAndPath("noellesroles", "pliers");
        int customCat = recognizer.registerOrUpdateCustomItem(pliersId, null, false);
        assertTrue(customCat >= 100);
        byte[][] pliersTpl = recognizer.getPatternForCategory(customCat);
        assertNotNull(pliersTpl);
        assertTrue(countForeground(pliersTpl) >= 8);
        assertEquals(customCat, recognizer.recognize(pliersTpl));

        // 清理测试注册的新条目，保持单例状态整洁
        assertTrue(recognizer.removeCustomItem(pliersId));
    }

    private static int countForeground(byte[][] canvas) {
        int c = 0;
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                if ((canvas[y][x] & 0xFF) != DrawingBoardPalette.BACKGROUND_WHITE) {
                    c++;
                }
            }
        }
        return c;
    }

    private static byte[][] flipH(byte[][] src) {
        byte[][] out = DrawingBoardPalette.createEmptyCanvas();
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                out[y][15 - x] = src[y][x];
            }
        }
        return out;
    }

    private static byte[][] rotate90(byte[][] src) {
        byte[][] out = DrawingBoardPalette.createEmptyCanvas();
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                out[x][15 - y] = src[y][x];
            }
        }
        return out;
    }

    private static byte[][] shift(byte[][] src, int dx, int dy) {
        byte[][] out = DrawingBoardPalette.createEmptyCanvas();
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int nx = x + dx;
                int ny = y + dy;
                if (nx >= 0 && nx < 16 && ny >= 0 && ny < 16) {
                    out[ny][nx] = src[y][x];
                }
            }
        }
        return out;
    }
}
