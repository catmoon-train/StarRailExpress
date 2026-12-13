package io.wifi.starrailexpress.client.gui.crosshair;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 自由手绘准星像素画板引擎（纯 Java 逻辑，无 OpenGL/Minecraft 依赖）：
 * 支持 15/21/31 奇数网格、5 种对称模式、几何图形绘制、洪泛填充、撤销/重做与图像变换。
 */
public final class CrosshairPixelCanvas {
    public static final int[] VALID_SIZES = { 15, 21, 31 };
    private static final int MAX_UNDO_HISTORY = 40;

    public enum Tool {
        PENCIL("gui.crosshair.tool.pencil"),
        ERASER("gui.crosshair.tool.eraser"),
        LINE("gui.crosshair.tool.line"),
        RECT("gui.crosshair.tool.rect"),
        CIRCLE("gui.crosshair.tool.circle"),
        FILL("gui.crosshair.tool.fill"),
        EYEDROPPER("gui.crosshair.tool.eyedropper");

        private final String translationKey;

        Tool(String translationKey) {
            this.translationKey = translationKey;
        }

        public String label() {
            return CrosshairI18n.get(this.translationKey);
        }
    }

    public enum Symmetry {
        NONE("gui.crosshair.symmetry.none"),
        HORIZONTAL("gui.crosshair.symmetry.horizontal"),
        VERTICAL("gui.crosshair.symmetry.vertical"),
        QUAD_MIRROR("gui.crosshair.symmetry.quad"),
        RADIAL_4("gui.crosshair.symmetry.radial");

        private final String translationKey;

        Symmetry(String translationKey) {
            this.translationKey = translationKey;
        }

        public String label() {
            return CrosshairI18n.get(this.translationKey);
        }
    }

    private record Snapshot(int size, int[] pixels) {
    }

    private int size;
    private int[] pixels;
    private final Deque<Snapshot> undoStack = new ArrayDeque<>();
    private final Deque<Snapshot> redoStack = new ArrayDeque<>();
    private int revision = 1;

    public CrosshairPixelCanvas(int size) {
        this.size = normalizeSize(size);
        this.pixels = new int[this.size * this.size];
    }

    public CrosshairPixelCanvas(int size, int[] sourcePixels) {
        this.size = normalizeSize(size);
        this.pixels = new int[this.size * this.size];
        if (sourcePixels != null) {
            System.arraycopy(sourcePixels, 0, this.pixels, 0, Math.min(sourcePixels.length, this.pixels.length));
        }
    }

    public static int normalizeSize(int requested) {
        int best = VALID_SIZES[0];
        int bestDiff = Math.abs(requested - best);
        for (int candidate : VALID_SIZES) {
            int diff = Math.abs(requested - candidate);
            if (diff < bestDiff) {
                best = candidate;
                bestDiff = diff;
            }
        }
        return best;
    }

    public int getSize() {
        return this.size;
    }

    public int getRevision() {
        return this.revision;
    }

    public int[] copyPixels() {
        return Arrays.copyOf(this.pixels, this.pixels.length);
    }

    public int[] rawPixels() {
        return this.pixels;
    }

    public int getPixel(int x, int y) {
        if (x < 0 || y < 0 || x >= this.size || y >= this.size) {
            return 0;
        }
        return this.pixels[y * this.size + x];
    }

    public void loadRaw(int newSize, int[] newPixels, boolean clearHistory) {
        this.size = normalizeSize(newSize);
        this.pixels = new int[this.size * this.size];
        if (newPixels != null) {
            System.arraycopy(newPixels, 0, this.pixels, 0, Math.min(newPixels.length, this.pixels.length));
        }
        if (clearHistory) {
            this.undoStack.clear();
            this.redoStack.clear();
        }
        this.revision++;
    }

    public void pushUndoSnapshot() {
        if (this.undoStack.size() >= MAX_UNDO_HISTORY) {
            this.undoStack.removeLast();
        }
        this.undoStack.addFirst(new Snapshot(this.size, Arrays.copyOf(this.pixels, this.pixels.length)));
        this.redoStack.clear();
    }

    public boolean canUndo() {
        return !this.undoStack.isEmpty();
    }

    public boolean canRedo() {
        return !this.redoStack.isEmpty();
    }

    public boolean undo() {
        if (this.undoStack.isEmpty()) {
            return false;
        }
        this.redoStack.addFirst(new Snapshot(this.size, Arrays.copyOf(this.pixels, this.pixels.length)));
        Snapshot prev = this.undoStack.removeFirst();
        this.size = prev.size();
        this.pixels = Arrays.copyOf(prev.pixels(), prev.pixels().length);
        this.revision++;
        return true;
    }

    public boolean redo() {
        if (this.redoStack.isEmpty()) {
            return false;
        }
        this.undoStack.addFirst(new Snapshot(this.size, Arrays.copyOf(this.pixels, this.pixels.length)));
        Snapshot next = this.redoStack.removeFirst();
        this.size = next.size();
        this.pixels = Arrays.copyOf(next.pixels(), next.pixels().length);
        this.revision++;
        return true;
    }

    public boolean setPixelRaw(int x, int y, int argb) {
        if (x < 0 || y < 0 || x >= this.size || y >= this.size) {
            return false;
        }
        int idx = y * this.size + x;
        int normalized = (argb >>> 24) == 0 ? 0 : argb;
        if (this.pixels[idx] == normalized) {
            return false;
        }
        this.pixels[idx] = normalized;
        this.revision++;
        return true;
    }

    public boolean plotWithSymmetry(int x, int y, int argb, Symmetry symmetry) {
        boolean changed = false;
        Symmetry mode = symmetry == null ? Symmetry.NONE : symmetry;
        for (long packed : symmetricPoints(x, y, this.size, mode)) {
            changed |= setPixelRaw(unpackX(packed), unpackY(packed), argb);
        }
        return changed;
    }

    public boolean strokeLine(int x0, int y0, int x1, int y1, int argb, Symmetry symmetry) {
        boolean changed = false;
        Symmetry mode = symmetry == null ? Symmetry.NONE : symmetry;
        for (long packed : rasterLine(x0, y0, x1, y1)) {
            changed |= plotWithSymmetry(unpackX(packed), unpackY(packed), argb, mode);
        }
        return changed;
    }

    public boolean drawRectOutline(int x0, int y0, int x1, int y1, int argb, Symmetry symmetry) {
        boolean changed = false;
        Symmetry mode = symmetry == null ? Symmetry.NONE : symmetry;
        for (long packed : rasterRect(x0, y0, x1, y1)) {
            changed |= plotWithSymmetry(unpackX(packed), unpackY(packed), argb, mode);
        }
        return changed;
    }

    public boolean drawCircleOutline(int cx, int cy, int edgeX, int edgeY, int argb, Symmetry symmetry) {
        boolean changed = false;
        Symmetry mode = symmetry == null ? Symmetry.NONE : symmetry;
        for (long packed : rasterCircle(cx, cy, edgeX, edgeY)) {
            changed |= plotWithSymmetry(unpackX(packed), unpackY(packed), argb, mode);
        }
        return changed;
    }

    public boolean floodFill(int startX, int startY, int replacementArgb) {
        if (startX < 0 || startY < 0 || startX >= this.size || startY >= this.size) {
            return false;
        }
        int normalized = (replacementArgb >>> 24) == 0 ? 0 : replacementArgb;
        int target = this.pixels[startY * this.size + startX];
        if (target == normalized) {
            return false;
        }
        ArrayDeque<Long> queue = new ArrayDeque<>();
        queue.add(pack(startX, startY));
        boolean changed = false;
        while (!queue.isEmpty()) {
            long cur = queue.removeFirst();
            int x = unpackX(cur);
            int y = unpackY(cur);
            if (x < 0 || y < 0 || x >= this.size || y >= this.size) {
                continue;
            }
            int idx = y * this.size + x;
            if (this.pixels[idx] != target) {
                continue;
            }
            this.pixels[idx] = normalized;
            changed = true;
            if (x > 0) queue.add(pack(x - 1, y));
            if (x + 1 < this.size) queue.add(pack(x + 1, y));
            if (y > 0) queue.add(pack(x, y - 1));
            if (y + 1 < this.size) queue.add(pack(x, y + 1));
        }
        if (changed) {
            this.revision++;
        }
        return changed;
    }

    public List<long[]> computeShapePreview(Tool tool, int x0, int y0, int x1, int y1, Symmetry symmetry) {
        Symmetry mode = symmetry == null ? Symmetry.NONE : symmetry;
        List<Long> base = switch (tool) {
            case LINE -> rasterLine(x0, y0, x1, y1);
            case RECT -> rasterRect(x0, y0, x1, y1);
            case CIRCLE -> rasterCircle(x0, y0, x1, y1);
            default -> List.of(pack(x1, y1));
        };
        Set<Long> expanded = new LinkedHashSet<>();
        for (long p : base) {
            int px = unpackX(p);
            int py = unpackY(p);
            for (long sym : symmetricPoints(px, py, this.size, mode)) {
                int sx = unpackX(sym);
                int sy = unpackY(sym);
                if (sx >= 0 && sy >= 0 && sx < this.size && sy < this.size) {
                    expanded.add(sym);
                }
            }
        }
        List<long[]> out = new ArrayList<>(expanded.size());
        for (long p : expanded) {
            out.add(new long[] { unpackX(p), unpackY(p) });
        }
        return out;
    }

    public void clear() {
        Arrays.fill(this.pixels, 0);
        this.revision++;
    }

    public void shift(int dx, int dy) {
        if (dx == 0 && dy == 0) {
            return;
        }
        int[] next = new int[this.pixels.length];
        for (int y = 0; y < this.size; y++) {
            for (int x = 0; x < this.size; x++) {
                int nx = x + dx;
                int ny = y + dy;
                if (nx >= 0 && ny >= 0 && nx < this.size && ny < this.size) {
                    next[ny * this.size + nx] = this.pixels[y * this.size + x];
                }
            }
        }
        this.pixels = next;
        this.revision++;
    }

    public void rotate90CW() {
        int[] next = new int[this.pixels.length];
        for (int y = 0; y < this.size; y++) {
            for (int x = 0; x < this.size; x++) {
                int nx = this.size - 1 - y;
                int ny = x;
                next[ny * this.size + nx] = this.pixels[y * this.size + x];
            }
        }
        this.pixels = next;
        this.revision++;
    }

    public void flipHorizontal() {
        int[] next = new int[this.pixels.length];
        for (int y = 0; y < this.size; y++) {
            for (int x = 0; x < this.size; x++) {
                next[y * this.size + (this.size - 1 - x)] = this.pixels[y * this.size + x];
            }
        }
        this.pixels = next;
        this.revision++;
    }

    public void flipVertical() {
        int[] next = new int[this.pixels.length];
        for (int y = 0; y < this.size; y++) {
            System.arraycopy(this.pixels, y * this.size, next, (this.size - 1 - y) * this.size, this.size);
        }
        this.pixels = next;
        this.revision++;
    }

    public boolean autoCenter() {
        int minX = this.size;
        int minY = this.size;
        int maxX = -1;
        int maxY = -1;
        for (int y = 0; y < this.size; y++) {
            for (int x = 0; x < this.size; x++) {
                if ((this.pixels[y * this.size + x] >>> 24) != 0) {
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                }
            }
        }
        if (maxX < minX) {
            return false;
        }
        int bboxCenterX = (minX + maxX) / 2;
        int bboxCenterY = (minY + maxY) / 2;
        int targetCenter = this.size / 2;
        int dx = targetCenter - bboxCenterX;
        int dy = targetCenter - bboxCenterY;
        if (dx == 0 && dy == 0) {
            return false;
        }
        shift(dx, dy);
        return true;
    }

    public void resizePreservingCenter(int requestedSize) {
        int nextSize = normalizeSize(requestedSize);
        if (nextSize == this.size) {
            return;
        }
        int[] next = new int[nextSize * nextSize];
        int oldCenter = this.size / 2;
        int newCenter = nextSize / 2;
        for (int y = 0; y < this.size; y++) {
            for (int x = 0; x < this.size; x++) {
                int nx = x - oldCenter + newCenter;
                int ny = y - oldCenter + newCenter;
                if (nx >= 0 && ny >= 0 && nx < nextSize && ny < nextSize) {
                    next[ny * nextSize + nx] = this.pixels[y * this.size + x];
                }
            }
        }
        this.size = nextSize;
        this.pixels = next;
        this.revision++;
    }

    public static int argbToAbgr(int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        return (a << 24) | (b << 16) | (g << 8) | r;
    }

    public static int[] bakeOutline(int[] src, int size, int outlineArgb) {
        if (src == null || src.length < size * size) {
            return new int[size * size];
        }
        int[] out = Arrays.copyOf(src, size * size);
        int[] dx = { -1, 1, 0, 0 };
        int[] dy = { 0, 0, -1, 1 };
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int idx = y * size + x;
                if ((src[idx] >>> 24) != 0) {
                    continue;
                }
                boolean touchesForeground = false;
                for (int dir = 0; dir < 4; dir++) {
                    int nx = x + dx[dir];
                    int ny = y + dy[dir];
                    if (nx >= 0 && ny >= 0 && nx < size && ny < size) {
                        int nAlpha = src[ny * size + nx] >>> 24;
                        if (nAlpha >= 48) {
                            touchesForeground = true;
                            break;
                        }
                    }
                }
                if (touchesForeground) {
                    out[idx] = outlineArgb;
                }
            }
        }
        return out;
    }

    private static List<Long> symmetricPoints(int x, int y, int size, Symmetry mode) {
        int last = size - 1;
        return switch (mode) {
            case NONE -> List.of(pack(x, y));
            case HORIZONTAL -> List.of(pack(x, y), pack(last - x, y));
            case VERTICAL -> List.of(pack(x, y), pack(x, last - y));
            case QUAD_MIRROR -> List.of(pack(x, y), pack(last - x, y), pack(x, last - y), pack(last - x, last - y));
            case RADIAL_4 -> List.of(pack(x, y), pack(last - y, x), pack(last - x, last - y), pack(y, last - x));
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
