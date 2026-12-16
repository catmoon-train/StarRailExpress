package io.wifi.starrailexpress.client.gui.crosshair;

import io.wifi.starrailexpress.client.gui.crosshair.CrosshairPixelCanvas.Symmetry;
import io.wifi.starrailexpress.client.gui.crosshair.CrosshairShareCodec.DecodedShare;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CrosshairPixelCanvasTest {
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GOLD = 0xFFD9A441;

    @Test
    void symmetryModesMirrorAcrossAllAxes() {
        CrosshairPixelCanvas canvas = new CrosshairPixelCanvas(15);

        canvas.plotWithSymmetry(2, 3, WHITE, Symmetry.HORIZONTAL);
        assertEquals(WHITE, canvas.getPixel(2, 3));
        assertEquals(WHITE, canvas.getPixel(12, 3));
        assertEquals(0, canvas.getPixel(2, 11));

        canvas.clear();
        canvas.plotWithSymmetry(2, 3, WHITE, Symmetry.VERTICAL);
        assertEquals(WHITE, canvas.getPixel(2, 3));
        assertEquals(WHITE, canvas.getPixel(2, 11));

        canvas.clear();
        canvas.plotWithSymmetry(2, 3, WHITE, Symmetry.QUAD_MIRROR);
        assertEquals(WHITE, canvas.getPixel(2, 3));
        assertEquals(WHITE, canvas.getPixel(12, 3));
        assertEquals(WHITE, canvas.getPixel(2, 11));
        assertEquals(WHITE, canvas.getPixel(12, 11));

        canvas.clear();
        canvas.plotWithSymmetry(2, 4, WHITE, Symmetry.RADIAL_4);
        assertEquals(WHITE, canvas.getPixel(2, 4));
        assertEquals(WHITE, canvas.getPixel(10, 2));
        assertEquals(WHITE, canvas.getPixel(12, 10));
        assertEquals(WHITE, canvas.getPixel(4, 12));
    }

    @Test
    void shapesFloodFillAndUndoRedoWorkCleanly() {
        CrosshairPixelCanvas canvas = new CrosshairPixelCanvas(15);
        canvas.pushUndoSnapshot();
        canvas.drawRectOutline(3, 3, 11, 11, WHITE, Symmetry.NONE);
        assertEquals(WHITE, canvas.getPixel(3, 3));
        assertEquals(WHITE, canvas.getPixel(11, 11));
        assertEquals(0, canvas.getPixel(7, 7));

        canvas.pushUndoSnapshot();
        assertTrue(canvas.floodFill(7, 7, GOLD));
        assertEquals(GOLD, canvas.getPixel(7, 7));
        assertEquals(0, canvas.getPixel(0, 0));
        assertFalse(canvas.floodFill(7, 7, GOLD));

        assertTrue(canvas.undo());
        assertEquals(0, canvas.getPixel(7, 7));
        assertEquals(WHITE, canvas.getPixel(3, 3));

        assertTrue(canvas.redo());
        assertEquals(GOLD, canvas.getPixel(7, 7));

        // 撤销后重新落笔应清空 redo 栈
        assertTrue(canvas.undo());
        canvas.pushUndoSnapshot();
        canvas.drawCircleOutline(7, 7, 10, 7, GOLD, Symmetry.NONE);
        assertEquals(GOLD, canvas.getPixel(10, 7));
        assertEquals(GOLD, canvas.getPixel(4, 7));
        assertFalse(canvas.canRedo());
    }

    @Test
    void transformsAndGpuHelpersPreserveCenterAndOutline() {
        CrosshairPixelCanvas canvas = new CrosshairPixelCanvas(15);
        canvas.setPixelRaw(1, 2, WHITE);
        assertTrue(canvas.autoCenter());
        assertEquals(WHITE, canvas.getPixel(7, 7));

        canvas.setPixelRaw(7, 5, GOLD);
        canvas.rotate90CW();
        assertEquals(WHITE, canvas.getPixel(7, 7));
        assertEquals(GOLD, canvas.getPixel(9, 7));

        canvas.resizePreservingCenter(21);
        assertEquals(21, canvas.getSize());
        assertEquals(WHITE, canvas.getPixel(10, 10));
        assertEquals(GOLD, canvas.getPixel(12, 10));

        assertEquals(0xFF332211, CrosshairPixelCanvas.argbToAbgr(0xFF112233));

        int[] single = new int[15 * 15];
        single[7 * 15 + 7] = WHITE;
        int outline = 0x80080A10;
        int[] baked = CrosshairPixelCanvas.bakeOutline(single, 15, outline);
        assertEquals(WHITE, baked[7 * 15 + 7]);
        assertEquals(outline, baked[7 * 15 + 6]);
        assertEquals(outline, baked[7 * 15 + 8]);
        assertEquals(outline, baked[6 * 15 + 7]);
        assertEquals(outline, baked[8 * 15 + 7]);
        assertEquals(0, baked[6 * 15 + 6]);
    }

    @Test
    void shareCodecAndConfigSanitizeHandleRoundTripAndBadInputs() {
        int[] tpl = CrosshairTemplates.generate(CrosshairTemplates.Template.STAR_RAIL, 21);
        String compact = CrosshairShareCodec.encodePixels(21, tpl);
        int[] decodedCompact = CrosshairShareCodec.decodePixels(compact, 21);
        assertEquals(tpl[10 * 21 + 10], decodedCompact[10 * 21 + 10]);

        String share = CrosshairShareCodec.encodeShareCode("星轨预设", 21, tpl, true, 1.5f);
        assertTrue(share.startsWith(CrosshairShareCodec.SHARE_PREFIX));
        Optional<DecodedShare> parsed = CrosshairShareCodec.decodeShareCode(share);
        assertTrue(parsed.isPresent());
        assertEquals("星轨预设", parsed.get().name());
        assertEquals(21, parsed.get().size());
        assertEquals(1.5f, parsed.get().scale(), 1e-5f);
        assertEquals(tpl[10 * 21 + 10], parsed.get().pixels()[10 * 21 + 10]);

        assertTrue(CrosshairShareCodec.decodeShareCode(null).isEmpty());
        assertTrue(CrosshairShareCodec.decodeShareCode("BADPREFIX:abc").isEmpty());
        assertTrue(CrosshairShareCodec.decodeShareCode("SREX1:!!!not-base64!!!").isEmpty());
        assertTrue(CrosshairShareCodec.decodeShareCode("SREX1:" + "A".repeat(9000)).isEmpty());

        CrosshairConfigData cfg = new CrosshairConfigData();
        assertEquals(0xFFFFFFFF, cfg.primaryColor);
        assertFalse(cfg.pixelAutoOutline);
        assertFalse(cfg.outline);
        assertFalse(cfg.centerDot);
        // 默认极简准星：短臂 + 窄中心间隙（见 CrosshairConfigData 字段默认值与 resetToDefaults）
        assertEquals(2, cfg.armLength);
        assertEquals(1, cfg.centerGap);

        cfg.scale = 99.0f;
        cfg.offsetX = -999;
        cfg.armLength = 0;
        cfg.activeProfileIndex = 99;
        cfg.sanitize();
        assertEquals(3.0f, cfg.scale, 1e-6f);
        assertEquals(-32, cfg.offsetX);
        assertEquals(1, cfg.armLength);
        assertEquals(CrosshairConfigData.PROFILE_COUNT - 1, cfg.activeProfileIndex);
        for (CrosshairTemplates.Template t : CrosshairTemplates.Template.values()) {
            int[] gen15 = CrosshairTemplates.generate(t, 15);
            int nonEmptyCount = 0;
            for (int px : gen15) {
                if (px != 0) {
                    assertEquals(WHITE, px, "Template " + t + " should use pure white pixels");
                    nonEmptyCount++;
                }
            }
            assertTrue(nonEmptyCount > 0, "Template " + t + " should not be empty");
        }

        // 旧版本默认暖白配置自动迁移为纯白极简，用户自定义色与长度保留
        CrosshairConfigData legacy = new CrosshairConfigData();
        legacy.schemaVersion = 0;
        legacy.primaryColor = 0xFFF4EDE0;
        legacy.pixelAutoOutline = true;
        legacy.centerDot = true;
        legacy.dotSize = 2;
        legacy.armLength = 5;
        legacy.armThickness = 1;
        legacy.centerGap = 3;
        legacy.outline = true;
        legacy.outlineAlpha = 140;
        legacy.sanitize();
        assertEquals(CrosshairConfigData.CURRENT_SCHEMA_VERSION, legacy.schemaVersion);
        assertEquals(WHITE, legacy.primaryColor);
        assertFalse(legacy.pixelAutoOutline);
        assertFalse(legacy.outline);
        assertFalse(legacy.centerDot);
        assertEquals(3, legacy.armLength);
        assertEquals(2, legacy.centerGap);

        CrosshairConfigData customLegacy = new CrosshairConfigData();
        customLegacy.schemaVersion = 0;
        customLegacy.primaryColor = 0xFF72C17B;
        customLegacy.armLength = 7;
        customLegacy.sanitize();
        assertEquals(0xFF72C17B, customLegacy.primaryColor);
        assertEquals(7, customLegacy.armLength);
    }
}
