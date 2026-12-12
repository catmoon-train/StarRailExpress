package io.wifi.starrailexpress.util.drawing;

import io.wifi.starrailexpress.util.drawing.DrawingBoardCanvas.Symmetry;
import io.wifi.starrailexpress.util.drawing.DrawingBoardCanvas.Tool;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DrawingBoardCanvasTest {

    @Test
    void undoRedoHandlesStrokesClearAndTransforms() {
        DrawingBoardCanvas canvas = new DrawingBoardCanvas();
        assertFalse(canvas.canUndo());
        assertFalse(canvas.canRedo());

        // 空笔不入栈
        canvas.beginStroke();
        assertFalse(canvas.commitStroke());
        assertFalse(canvas.canUndo());

        // 连续落笔合并为一步撤销
        canvas.beginStroke();
        canvas.strokeSegment(1, 1, 6, 1, 2, 1, Symmetry.NONE);
        assertTrue(canvas.commitStroke());
        assertTrue(canvas.canUndo());
        for (int x = 1; x <= 6; x++) {
            assertEquals(2, canvas.getPixel(x, 1));
        }

        // 填充作为第二步
        assertTrue(canvas.floodFill(0, 0, 5, Symmetry.NONE));
        assertEquals(5, canvas.getPixel(0, 0));

        // 清空也可撤销
        assertTrue(canvas.clear());
        assertEquals(DrawingBoardPalette.BACKGROUND_WHITE, canvas.getPixel(0, 0));
        assertEquals(DrawingBoardPalette.BACKGROUND_WHITE, canvas.getPixel(3, 1));

        // Ctrl+Z 恢复清空前
        assertTrue(canvas.undo());
        assertEquals(5, canvas.getPixel(0, 0));
        assertEquals(2, canvas.getPixel(3, 1));

        // Ctrl+Z 恢复填充前
        assertTrue(canvas.undo());
        assertEquals(DrawingBoardPalette.BACKGROUND_WHITE, canvas.getPixel(0, 0));
        assertEquals(2, canvas.getPixel(3, 1));

        // Ctrl+Y 重做
        assertTrue(canvas.redo());
        assertEquals(5, canvas.getPixel(0, 0));

        // 撤销后新画一笔应清空 redo 栈
        assertTrue(canvas.undo());
        canvas.drawRect(8, 8, 10, 10, 4, false, Symmetry.NONE);
        assertFalse(canvas.canRedo());
        assertEquals(4, canvas.getPixel(8, 8));
        assertEquals(DrawingBoardPalette.BACKGROUND_WHITE, canvas.getPixel(9, 9));
    }

    @Test
    void shapesSymmetryAndTransformsWorkAccurately() {
        DrawingBoardCanvas canvas = new DrawingBoardCanvas();

        // 对称矩形与实心圆
        canvas.drawRect(2, 2, 4, 4, 3, true, Symmetry.HORIZONTAL);
        assertEquals(3, canvas.getPixel(3, 3));
        assertEquals(3, canvas.getPixel(12, 3));

        canvas.clear();
        canvas.drawCircle(7, 7, 10, 7, 8, false, Symmetry.NONE);
        assertEquals(8, canvas.getPixel(10, 7));
        assertEquals(8, canvas.getPixel(4, 7));
        assertEquals(8, canvas.getPixel(7, 4));
        assertEquals(8, canvas.getPixel(7, 10));

        // 旋转与平移
        canvas.clear();
        canvas.beginStroke();
        canvas.plotBrush(2, 1, 9, 1, Symmetry.NONE);
        canvas.commitStroke();
        assertTrue(canvas.rotate90CW());
        assertEquals(9, canvas.getPixel(14, 2));
        assertTrue(canvas.autoCenter());
        assertTrue(canvas.getPixel(7, 7) == 9 || canvas.getPixel(8, 8) == 9
                || canvas.getPixel(7, 8) == 9 || canvas.getPixel(8, 7) == 9);

        // Ghost 预览点集
        List<int[]> preview = canvas.computePreviewPoints(Tool.LINE, 0, 0, 3, 3, 1, Symmetry.NONE, false);
        assertEquals(4, preview.size());
    }
}
