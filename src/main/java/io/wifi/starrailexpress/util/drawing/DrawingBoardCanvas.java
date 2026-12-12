package io.wifi.starrailexpress.util.drawing;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 画板 16x16 纯 Java 像素画布引擎：
 * 支持 64 步整笔撤销/重做、Bresenham 连笔插值、1px/2px 笔刷、几何图元、油漆桶填充、对称绘制与画布变换。
 */
public final class DrawingBoardCanvas {

    public static final int SIZE = DrawingBoardPalette.CANVAS_SIZE;
    public static final int BACKGROUND = DrawingBoardPalette.BACKGROUND_WHITE;
    public static final int MAX_UNDO = 64;

    public enum Tool {
        BRUSH,
        ERASER,
        FILL,
        LINE,
        RECT,
        CIRCLE,
        EYEDROPPER
    }

    public enum Symmetry {
        NONE,
        HORIZONTAL,
        QUAD
    }

    private final byte[][] pixels = DrawingBoardPalette.createEmptyCanvas();
    private final Deque<byte[]> undoStack = new ArrayDeque<>();
    private final Deque<byte[]> redoStack = new ArrayDeque<>();

    private byte[] pendingSnapshot;
    private int lastPlotX = -1;
    private int lastPlotY = -1;

    public DrawingBoardCanvas() {
    }

    public byte[][] raw() {
        return pixels;
    }

    public int getPixel(int x, int y) {
        if (!inBounds(x, y)) {
            return BACKGROUND;
        }
        return pixels[y][x] & 0xFF;
    }

    public void loadFrom(byte[][] src, boolean clearHistory) {
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                int v = (src != null && y < src.length && src[y] != null && x < src[y].length)
                        ? (src[y][x] & 0xFF)
                        : BACKGROUND;
                pixels[y][x] = (byte) v;
            }
        }
        if (clearHistory) {
            undoStack.clear();
            redoStack.clear();
            pendingSnapshot = null;
            lastPlotX = -1;
            lastPlotY = -1;
        }
    }

    public boolean hasLastPlot() {
        return lastPlotX >= 0 && lastPlotY >= 0;
    }

    public int getLastPlotX() {
        return lastPlotX;
    }

    public int getLastPlotY() {
        return lastPlotY;
    }

    public void setLastPlot(int x, int y) {
        if (inBounds(x, y)) {
            lastPlotX = x;
            lastPlotY = y;
        }
    }

    public void beginStroke() {
        if (pendingSnapshot == null) {
            pendingSnapshot = flatten();
        }
    }

    public boolean commitStroke() {
        if (pendingSnapshot == null) {
            return false;
        }
        byte[] current = flatten();
        byte[] snap = pendingSnapshot;
        pendingSnapshot = null;
        if (Arrays.equals(snap, current)) {
            return false;
        }
        pushSnapshot(snap);
        return true;
    }

    public void discardPendingStroke() {
        pendingSnapshot = null;
    }

    public boolean canUndo() {
        return !undoStack.isEmpty();
    }

    public boolean canRedo() {
        return !redoStack.isEmpty();
    }

    public boolean undo() {
        if (undoStack.isEmpty()) {
            return false;
        }
        redoStack.addFirst(flatten());
        restore(undoStack.removeFirst());
        return true;
    }

    public boolean redo() {
        if (redoStack.isEmpty()) {
            return false;
        }
        undoStack.addFirst(flatten());
        restore(redoStack.removeFirst());
        return true;
    }

    private void pushSnapshot(byte[] snap) {
        if (undoStack.size() >= MAX_UNDO) {
            undoStack.removeLast();
        }
        undoStack.addFirst(snap);
        redoStack.clear();
    }

    private byte[] flatten() {
        byte[] flat = new byte[SIZE * SIZE];
        for (int y = 0; y < SIZE; y++) {
            System.arraycopy(pixels[y], 0, flat, y * SIZE, SIZE);
        }
        return flat;
    }

    private void restore(byte[] flat) {
        for (int y = 0; y < SIZE; y++) {
            System.arraycopy(flat, y * SIZE, pixels[y], 0, SIZE);
        }
    }

    public boolean setPixelRaw(int x, int y, int colorIndex) {
        if (!inBounds(x, y)) {
            return false;
        }
        int cur = pixels[y][x] & 0xFF;
        if (cur == (colorIndex & 0xFF)) {
            return false;
        }
        pixels[y][x] = (byte) colorIndex;
        return true;
    }

    public boolean plotBrush(int x, int y, int colorIndex, int brushSize, Symmetry symmetry) {
        boolean changed = false;
        for (long pt : brushPoints(x, y, brushSize, symmetry)) {
            changed |= setPixelRaw(unpackX(pt), unpackY(pt), colorIndex);
        }
        setLastPlot(x, y);
        return changed;
    }

    public boolean strokeSegment(int x0, int y0, int x1, int y1, int colorIndex, int brushSize, Symmetry symmetry) {
        boolean changed = false;
        for (long pt : rasterLine(x0, y0, x1, y1)) {
            changed |= plotBrush(unpackX(pt), unpackY(pt), colorIndex, brushSize, symmetry);
        }
        setLastPlot(x1, y1);
        return changed;
    }

    public boolean drawLine(int x0, int y0, int x1, int y1, int colorIndex, int brushSize, Symmetry symmetry) {
        beginStroke();
        boolean changed = strokeSegment(x0, y0, x1, y1, colorIndex, brushSize, symmetry);
        commitStroke();
        return changed;
    }

    public boolean drawRect(int x0, int y0, int x1, int y1, int colorIndex, boolean filled, Symmetry symmetry) {
        beginStroke();
        boolean changed = false;
        List<Long> pts = filled ? rasterFilledRect(x0, y0, x1, y1) : rasterRect(x0, y0, x1, y1);
        for (long p : pts) {
            for (long sp : symmetricPoints(unpackX(p), unpackY(p), symmetry)) {
                changed |= setPixelRaw(unpackX(sp), unpackY(sp), colorIndex);
            }
        }
        commitStroke();
        return changed;
    }

    public boolean drawCircle(int cx, int cy, int edgeX, int edgeY, int colorIndex, boolean filled, Symmetry symmetry) {
        beginStroke();
        boolean changed = false;
        List<Long> pts = filled ? rasterFilledCircle(cx, cy, edgeX, edgeY) : rasterCircle(cx, cy, edgeX, edgeY);
        for (long p : pts) {
            for (long sp : symmetricPoints(unpackX(p), unpackY(p), symmetry)) {
                changed |= setPixelRaw(unpackX(sp), unpackY(sp), colorIndex);
            }
        }
        commitStroke();
        return changed;
    }

    public boolean floodFill(int startX, int startY, int replacementColor, Symmetry symmetry) {
        if (!inBounds(startX, startY)) {
            return false;
        }
        byte[] before = flatten();
        boolean changed = false;
        for (long sp : symmetricPoints(startX, startY, symmetry)) {
            changed |= floodFillSingle(unpackX(sp), unpackY(sp), replacementColor);
        }
        if (changed) {
            pushSnapshot(before);
        }
        return changed;
    }

    private boolean floodFillSingle(int startX, int startY, int replacementColor) {
        if (!inBounds(startX, startY)) {
            return false;
        }
        int target = pixels[startY][startX] & 0xFF;
        int rep = replacementColor & 0xFF;
        if (target == rep) {
            return false;
        }
        ArrayDeque<Long> q = new ArrayDeque<>();
        q.add(pack(startX, startY));
        boolean changed = false;
        while (!q.isEmpty()) {
            long cur = q.removeFirst();
            int x = unpackX(cur);
            int y = unpackY(cur);
            if (!inBounds(x, y) || (pixels[y][x] & 0xFF) != target) {
                continue;
            }
            pixels[y][x] = (byte) rep;
            changed = true;
            if (x > 0) q.add(pack(x - 1, y));
            if (x + 1 < SIZE) q.add(pack(x + 1, y));
            if (y > 0) q.add(pack(x, y - 1));
            if (y + 1 < SIZE) q.add(pack(x, y + 1));
        }
        return changed;
    }

    public boolean clear() {
        byte[] before = flatten();
        boolean any = false;
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                if ((pixels[y][x] & 0xFF) != BACKGROUND) {
                    pixels[y][x] = (byte) BACKGROUND;
                    any = true;
                }
            }
        }
        if (any) {
            pushSnapshot(before);
            lastPlotX = -1;
            lastPlotY = -1;
        }
        return any;
    }

    public boolean applyPattern(byte[][] pattern) {
        if (pattern == null) {
            return false;
        }
        byte[] before = flatten();
        loadFrom(pattern, false);
        byte[] after = flatten();
        if (Arrays.equals(before, after)) {
            return false;
        }
        pushSnapshot(before);
        return true;
    }

    public boolean shift(int dx, int dy) {
        if (dx == 0 && dy == 0) {
            return false;
        }
        byte[] before = flatten();
        byte[][] next = DrawingBoardPalette.createEmptyCanvas();
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                int nx = x + dx;
                int ny = y + dy;
                if (inBounds(nx, ny)) {
                    next[ny][nx] = pixels[y][x];
                }
            }
        }
        loadFrom(next, false);
        byte[] after = flatten();
        if (Arrays.equals(before, after)) {
            return false;
        }
        pushSnapshot(before);
        return true;
    }

    public boolean flipHorizontal() {
        byte[] before = flatten();
        byte[][] next = DrawingBoardPalette.createEmptyCanvas();
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                next[y][SIZE - 1 - x] = pixels[y][x];
            }
        }
        loadFrom(next, false);
        byte[] after = flatten();
        if (Arrays.equals(before, after)) {
            return false;
        }
        pushSnapshot(before);
        return true;
    }

    public boolean flipVertical() {
        byte[] before = flatten();
        byte[][] next = DrawingBoardPalette.createEmptyCanvas();
        for (int y = 0; y < SIZE; y++) {
            System.arraycopy(pixels[y], 0, next[SIZE - 1 - y], 0, SIZE);
        }
        loadFrom(next, false);
        byte[] after = flatten();
        if (Arrays.equals(before, after)) {
            return false;
        }
        pushSnapshot(before);
        return true;
    }

    public boolean rotate90CW() {
        byte[] before = flatten();
        byte[][] next = DrawingBoardPalette.createEmptyCanvas();
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                next[x][SIZE - 1 - y] = pixels[y][x];
            }
        }
        loadFrom(next, false);
        byte[] after = flatten();
        if (Arrays.equals(before, after)) {
            return false;
        }
        pushSnapshot(before);
        return true;
    }

    public boolean autoCenter() {
        int minX = SIZE, minY = SIZE, maxX = -1, maxY = -1;
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                if ((pixels[y][x] & 0xFF) != BACKGROUND) {
                    minX = Math.min(minX, x);
                    maxX = Math.max(maxX, x);
                    minY = Math.min(minY, y);
                    maxY = Math.max(maxY, y);
                }
            }
        }
        if (maxX < minX) {
            return false;
        }
        int cx = (minX + maxX) / 2;
        int cy = (minY + maxY) / 2;
        int dx = (SIZE / 2 - 1 + ((minX + maxX) % 2 == 0 ? 0 : 1)) - cx;
        int dy = (SIZE / 2 - 1 + ((minY + maxY) % 2 == 0 ? 0 : 1)) - cy;
        // 尽量对齐 16x16 中心 (7.5, 7.5)
        dx = (int) Math.round(7.5 - (minX + maxX) * 0.5);
        dy = (int) Math.round(7.5 - (minY + maxY) * 0.5);
        return shift(dx, dy);
    }

    public int countColoredPixels() {
        int count = 0;
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                if ((pixels[y][x] & 0xFF) != BACKGROUND) {
                    count++;
                }
            }
        }
        return count;
    }

    public List<int[]> computePreviewPoints(Tool tool, int x0, int y0, int x1, int y1,
            int brushSize, Symmetry symmetry, boolean filledShape) {
        if (!inBounds(x1, y1)) {
            return List.of();
        }
        Set<Long> pts = new LinkedHashSet<>();
        switch (tool) {
            case LINE -> {
                for (long p : rasterLine(x0, y0, x1, y1)) {
                    pts.addAll(brushPoints(unpackX(p), unpackY(p), brushSize, symmetry));
                }
            }
            case RECT -> {
                List<Long> base = filledShape ? rasterFilledRect(x0, y0, x1, y1) : rasterRect(x0, y0, x1, y1);
                for (long p : base) {
                    pts.addAll(symmetricPoints(unpackX(p), unpackY(p), symmetry));
                }
            }
            case CIRCLE -> {
                List<Long> base = filledShape ? rasterFilledCircle(x0, y0, x1, y1) : rasterCircle(x0, y0, x1, y1);
                for (long p : base) {
                    pts.addAll(symmetricPoints(unpackX(p), unpackY(p), symmetry));
                }
            }
            case BRUSH, ERASER -> pts.addAll(brushPoints(x1, y1, brushSize, symmetry));
            case FILL, EYEDROPPER -> pts.add(pack(x1, y1));
        }
        List<int[]> out = new ArrayList<>(pts.size());
        for (long p : pts) {
            int px = unpackX(p);
            int py = unpackY(p);
            if (inBounds(px, py)) {
                out.add(new int[] { px, py });
            }
        }
        return out;
    }

    private static List<Long> brushPoints(int cx, int cy, int brushSize, Symmetry symmetry) {
        int size = Math.max(1, Math.min(2, brushSize));
        Set<Long> pts = new LinkedHashSet<>();
        for (int dy = 0; dy < size; dy++) {
            for (int dx = 0; dx < size; dx++) {
                int px = cx + dx;
                int py = cy + dy;
                if (inBounds(px, py)) {
                    pts.addAll(symmetricPoints(px, py, symmetry));
                }
            }
        }
        return new ArrayList<>(pts);
    }

    private static List<Long> symmetricPoints(int x, int y, Symmetry mode) {
        int last = SIZE - 1;
        return switch (mode == null ? Symmetry.NONE : mode) {
            case NONE -> List.of(pack(x, y));
            case HORIZONTAL -> List.of(pack(x, y), pack(last - x, y));
            case QUAD -> List.of(pack(x, y), pack(last - x, y), pack(x, last - y), pack(last - x, last - y));
        };
    }

    private static List<Long> rasterLine(int x0, int y0, int x1, int y1) {
        List<Long> pts = new ArrayList<>();
        int dx = Math.abs(x1 - x0);
        int dy = Math.abs(y1 - y0);
        int sx = x0 < x1 ? 1 : -1;
        int sy = y0 < y1 ? 1 : -1;
        int err = dx - dy;
        int x = x0;
        int y = y0;
        while (true) {
            pts.add(pack(x, y));
            if (x == x1 && y == y1) {
                break;
            }
            int e2 = err * 2;
            if (e2 > -dy) {
                err -= dy;
                x += sx;
            }
            if (e2 < dx) {
                err += dx;
                y += sy;
            }
        }
        return pts;
    }

    private static List<Long> rasterRect(int x0, int y0, int x1, int y1) {
        int minX = Math.min(x0, x1);
        int maxX = Math.max(x0, x1);
        int minY = Math.min(y0, y1);
        int maxY = Math.max(y0, y1);
        List<Long> pts = new ArrayList<>();
        for (int x = minX; x <= maxX; x++) {
            pts.add(pack(x, minY));
            if (maxY != minY) {
                pts.add(pack(x, maxY));
            }
        }
        for (int y = minY + 1; y < maxY; y++) {
            pts.add(pack(minX, y));
            if (maxX != minX) {
                pts.add(pack(maxX, y));
            }
        }
        return pts;
    }

    private static List<Long> rasterFilledRect(int x0, int y0, int x1, int y1) {
        int minX = Math.min(x0, x1);
        int maxX = Math.max(x0, x1);
        int minY = Math.min(y0, y1);
        int maxY = Math.max(y0, y1);
        List<Long> pts = new ArrayList<>();
        for (int y = minY; y <= maxY; y++) {
            for (int x = minX; x <= maxX; x++) {
                pts.add(pack(x, y));
            }
        }
        return pts;
    }

    private static List<Long> rasterCircle(int cx, int cy, int edgeX, int edgeY) {
        int r = (int) Math.round(Math.hypot(edgeX - cx, edgeY - cy));
        if (r <= 0) {
            return List.of(pack(cx, cy));
        }
        Set<Long> pts = new LinkedHashSet<>();
        int x = r;
        int y = 0;
        int err = 1 - r;
        while (x >= y) {
            pts.add(pack(cx + x, cy + y));
            pts.add(pack(cx + y, cy + x));
            pts.add(pack(cx - y, cy + x));
            pts.add(pack(cx - x, cy + y));
            pts.add(pack(cx - x, cy - y));
            pts.add(pack(cx - y, cy - x));
            pts.add(pack(cx + y, cy - x));
            pts.add(pack(cx + x, cy - y));
            y++;
            if (err < 0) {
                err += 2 * y + 1;
            } else {
                x--;
                err += 2 * (y - x) + 1;
            }
        }
        return new ArrayList<>(pts);
    }

    private static List<Long> rasterFilledCircle(int cx, int cy, int edgeX, int edgeY) {
        int r = (int) Math.round(Math.hypot(edgeX - cx, edgeY - cy));
        if (r <= 0) {
            return List.of(pack(cx, cy));
        }
        List<Long> pts = new ArrayList<>();
        int r2 = r * r;
        for (int dy = -r; dy <= r; dy++) {
            for (int dx = -r; dx <= r; dx++) {
                if (dx * dx + dy * dy <= r2 + r * 0.35) {
                    pts.add(pack(cx + dx, cy + dy));
                }
            }
        }
        return pts;
    }

    public static boolean inBounds(int x, int y) {
        return x >= 0 && x < SIZE && y >= 0 && y < SIZE;
    }

    private static long pack(int x, int y) {
        return ((long) x << 32) | (y & 0xFFFFFFFFL);
    }

    private static int unpackX(long packed) {
        return (int) (packed >> 32);
    }

    private static int unpackY(long packed) {
        return (int) packed;
    }
}
