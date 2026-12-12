package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.item.DrawingBoardItem;
import io.wifi.starrailexpress.network.DrawingBoardPayload;
import io.wifi.starrailexpress.util.DrawingBoardRecognizer;
import io.wifi.starrailexpress.util.drawing.DrawingBoardCanvas;
import io.wifi.starrailexpress.util.drawing.DrawingBoardCanvas.Symmetry;
import io.wifi.starrailexpress.util.drawing.DrawingBoardCanvas.Tool;
import io.wifi.starrailexpress.util.drawing.DrawingBoardPalette;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * 画板界面：16x16 像素画布 + 撤销/重做 + 连续连笔 + 几何工具 + 实时识别预览。
 */
@Environment(EnvType.CLIENT)
public class DrawingBoardScreen extends Screen {

    protected static final int CANVAS_SIZE = DrawingBoardPalette.CANVAS_SIZE;
    protected static final int[] PALETTE = DrawingBoardPalette.PALETTE;
    protected static final int BACKGROUND_WHITE = DrawingBoardPalette.BACKGROUND_WHITE;

    private static final int COLOR_COLS = 8;
    private static final int COLOR_ROWS = 2;
    private static final int COLOR_BTN_SIZE = 18;
    private static final int COLOR_BTN_GAP = 3;
    private static final int PANEL_WIDTH = 188;
    private static final int BTN_H = 18;

    protected final DrawingBoardCanvas boardCanvas = new DrawingBoardCanvas();
    protected final byte[][] canvas = boardCanvas.raw();
    protected int selectedColor = 0;
    protected Tool activeTool = Tool.BRUSH;
    protected int brushSize = 1;
    protected Symmetry symmetry = Symmetry.NONE;
    protected boolean checkerBackground = true;
    protected ItemStack boardStack;

    protected int pixelSize = 15;
    protected int canvasPixelSize = 240;
    protected int canvasX, canvasY;
    protected int colorPanelX, colorPanelY;

    private Button btnBrush, btnEraser, btnFill, btnEyedropper;
    private Button btnLine, btnRect, btnCircle, btnBrushSize;
    private Button btnSymmetry, btnGridBg;
    private Button btnUndo, btnRedo, btnClear;
    private Button btnCenter, btnFlipH, btnFlipV, btnRotate;
    private Button btnShiftUp, btnShiftDown, btnShiftLeft, btnShiftRight;
    protected Button btnGenerate, btnClose;

    private boolean isDragging = false;
    private int dragButton = -1;
    private int lastDragX = -1, lastDragY = -1;
    private int shapeStartX = -1, shapeStartY = -1;
    private int hoverX = -1, hoverY = -1;

    private int lastRecognizeResult = DrawingBoardRecognizer.UNKNOWN;
    private String lastRecognizeMessage = "";
    private String lastHint = "";
    private double lastSimilarityPercent = 0.0;
    private DrawingBoardRecognizer.RecognizeResult livePreviewResult;

    private static final int FALLBACK_THRESHOLD = 4;
    private int consecutiveSameCategoryCount = 0;
    private int lastClosestCategory = DrawingBoardRecognizer.UNKNOWN;
    private boolean canvasModifiedSinceLastRecognize = false;
    private int displayClosestCategory = DrawingBoardRecognizer.UNKNOWN;

    public DrawingBoardScreen() {
        super(Component.translatable("starrailexpress.drawing_board.title"));
    }

    public DrawingBoardScreen(ItemStack stack) {
        this();
        this.boardStack = stack;
        if (stack != null && stack.getItem() instanceof DrawingBoardItem) {
            boardCanvas.loadFrom(DrawingBoardItem.getPixelData(stack), true);
            this.selectedColor = Mth.clamp(DrawingBoardItem.getSelectedColor(stack), 0, PALETTE.length - 1);
        }
        refreshLivePreview();
    }

    @Override
    public void tick() {
        super.tick();
        var player = Minecraft.getInstance().player;
        if (player != null) {
            ItemStack mainHand = player.getMainHandItem();
            ItemStack offHand = player.getOffhandItem();
            if (!(mainHand.getItem() instanceof DrawingBoardItem)
                    && !(offHand.getItem() instanceof DrawingBoardItem)) {
                this.onClose();
            }
        }
    }

    @Override
    protected void init() {
        super.init();

        int maxCanvasByHeight = Math.max(160, height - 92);
        int maxCanvasByWidth = Math.max(160, width - PANEL_WIDTH - 48);
        pixelSize = Mth.clamp(Math.min(maxCanvasByHeight, maxCanvasByWidth) / CANVAS_SIZE, 10, 17);
        canvasPixelSize = CANVAS_SIZE * pixelSize;

        int totalWidth = canvasPixelSize + 18 + PANEL_WIDTH;
        canvasX = Math.max(14, (width - totalWidth) / 2);
        int panelHeightEst = 248;
        int contentHeight = Math.max(canvasPixelSize + 52, panelHeightEst);
        canvasY = Math.max(24, (height - contentHeight) / 2);

        colorPanelX = canvasX + canvasPixelSize + 18;
        colorPanelY = canvasY;

        int curY = colorPanelY + COLOR_ROWS * (COLOR_BTN_SIZE + COLOR_BTN_GAP) + 8;
        int gap = 4;
        int w4 = (PANEL_WIDTH - gap * 3) / 4;
        int w3 = (PANEL_WIDTH - gap * 2) / 3;
        int w2 = (PANEL_WIDTH - gap) / 2;

        // 工具第一行
        btnBrush = addRenderableWidget(Button.builder(
                Component.translatable("starrailexpress.drawing_board.tool.brush"),
                b -> selectTool(Tool.BRUSH)).bounds(colorPanelX, curY, w4, BTN_H).build());
        btnEraser = addRenderableWidget(Button.builder(
                Component.translatable("starrailexpress.drawing_board.tool.eraser"),
                b -> selectTool(Tool.ERASER)).bounds(colorPanelX + w4 + gap, curY, w4, BTN_H).build());
        btnFill = addRenderableWidget(Button.builder(
                Component.translatable("starrailexpress.drawing_board.tool.fill"),
                b -> selectTool(Tool.FILL)).bounds(colorPanelX + (w4 + gap) * 2, curY, w4, BTN_H).build());
        btnEyedropper = addRenderableWidget(Button.builder(
                Component.translatable("starrailexpress.drawing_board.tool.eyedropper"),
                b -> selectTool(Tool.EYEDROPPER)).bounds(colorPanelX + (w4 + gap) * 3, curY, w4, BTN_H).build());
        curY += BTN_H + 3;

        // 工具第二行
        btnLine = addRenderableWidget(Button.builder(
                Component.translatable("starrailexpress.drawing_board.tool.line"),
                b -> selectTool(Tool.LINE)).bounds(colorPanelX, curY, w4, BTN_H).build());
        btnRect = addRenderableWidget(Button.builder(
                Component.translatable("starrailexpress.drawing_board.tool.rect"),
                b -> selectTool(Tool.RECT)).bounds(colorPanelX + w4 + gap, curY, w4, BTN_H).build());
        btnCircle = addRenderableWidget(Button.builder(
                Component.translatable("starrailexpress.drawing_board.tool.circle"),
                b -> selectTool(Tool.CIRCLE)).bounds(colorPanelX + (w4 + gap) * 2, curY, w4, BTN_H).build());
        btnBrushSize = addRenderableWidget(Button.builder(
                Component.literal("1px"),
                b -> toggleBrushSize()).bounds(colorPanelX + (w4 + gap) * 3, curY, w4, BTN_H).build());
        curY += BTN_H + 3;

        // 对称 & 背景模式
        btnSymmetry = addRenderableWidget(Button.builder(
                Component.empty(), b -> cycleSymmetry())
                .bounds(colorPanelX, curY, w2, BTN_H).build());
        btnGridBg = addRenderableWidget(Button.builder(
                Component.empty(), b -> toggleCheckerBackground())
                .bounds(colorPanelX + w2 + gap, curY, w2, BTN_H).build());
        curY += BTN_H + 5;

        // 撤销 / 重做 / 清空
        btnUndo = addRenderableWidget(Button.builder(
                Component.translatable("starrailexpress.drawing_board.undo"), b -> performUndo())
                .bounds(colorPanelX, curY, w3, BTN_H).build());
        btnRedo = addRenderableWidget(Button.builder(
                Component.translatable("starrailexpress.drawing_board.redo"), b -> performRedo())
                .bounds(colorPanelX + w3 + gap, curY, w3, BTN_H).build());
        btnClear = addRenderableWidget(Button.builder(
                Component.translatable("starrailexpress.drawing_board.clear"), b -> clearCanvas())
                .bounds(colorPanelX + (w3 + gap) * 2, curY, w3, BTN_H).build());
        curY += BTN_H + 3;

        // 变换操作：居中 / 水平翻转 / 垂直翻转 / 旋转90°
        btnCenter = addRenderableWidget(Button.builder(
                Component.translatable("starrailexpress.drawing_board.center"), b -> applyTransform(boardCanvas.autoCenter()))
                .bounds(colorPanelX, curY, w4, BTN_H).build());
        btnFlipH = addRenderableWidget(Button.builder(
                Component.translatable("starrailexpress.drawing_board.flip_h"), b -> applyTransform(boardCanvas.flipHorizontal()))
                .bounds(colorPanelX + w4 + gap, curY, w4, BTN_H).build());
        btnFlipV = addRenderableWidget(Button.builder(
                Component.translatable("starrailexpress.drawing_board.flip_v"), b -> applyTransform(boardCanvas.flipVertical()))
                .bounds(colorPanelX + (w4 + gap) * 2, curY, w4, BTN_H).build());
        btnRotate = addRenderableWidget(Button.builder(
                Component.translatable("starrailexpress.drawing_board.rotate"), b -> applyTransform(boardCanvas.rotate90CW()))
                .bounds(colorPanelX + (w4 + gap) * 3, curY, w4, BTN_H).build());
        curY += BTN_H + 3;

        // 整体平移：4 方向键放一排紧凑排列
        if (showShiftButtons()) {
            btnShiftLeft = addRenderableWidget(Button.builder(
                    Component.translatable("starrailexpress.drawing_board.shift_left"), b -> shiftCanvas(-1, 0))
                    .bounds(colorPanelX, curY, w4, BTN_H).build());
            btnShiftUp = addRenderableWidget(Button.builder(
                    Component.translatable("starrailexpress.drawing_board.shift_up"), b -> shiftCanvas(0, -1))
                    .bounds(colorPanelX + w4 + gap, curY, w4, BTN_H).build());
            btnShiftDown = addRenderableWidget(Button.builder(
                    Component.translatable("starrailexpress.drawing_board.shift_down"), b -> shiftCanvas(0, 1))
                    .bounds(colorPanelX + (w4 + gap) * 2, curY, w4, BTN_H).build());
            btnShiftRight = addRenderableWidget(Button.builder(
                    Component.translatable("starrailexpress.drawing_board.shift_right"), b -> shiftCanvas(1, 0))
                    .bounds(colorPanelX + (w4 + gap) * 3, curY, w4, BTN_H).build());
            curY += BTN_H + 5;
        }

        curY = initExtraWidgets(colorPanelX, curY, PANEL_WIDTH);

        btnGenerate = addRenderableWidget(Button.builder(
                Component.translatable("starrailexpress.drawing_board.confirm"), b -> generateItem())
                .bounds(colorPanelX, curY, w2, 20).build());
        btnClose = addRenderableWidget(Button.builder(
                Component.translatable("starrailexpress.drawing_board.close"), b -> {
                    saveCanvas();
                    onClose();
                }).bounds(colorPanelX + w2 + gap, curY, w2, 20).build());

        refreshButtonStates();
        refreshLivePreview();
    }

    /**
     * 子类额外控件插槽，返回新控件之后的 Y 坐标。
     */
    protected int initExtraWidgets(int panelX, int startY, int panelWidth) {
        return startY;
    }

    protected boolean showShiftButtons() {
        return true;
    }

    protected void selectTool(Tool tool) {
        this.activeTool = tool;
        refreshButtonStates();
    }

    private void toggleBrushSize() {
        this.brushSize = (this.brushSize == 1) ? 2 : 1;
        refreshButtonStates();
    }

    private void cycleSymmetry() {
        this.symmetry = switch (this.symmetry) {
            case NONE -> Symmetry.HORIZONTAL;
            case HORIZONTAL -> Symmetry.QUAD;
            case QUAD -> Symmetry.NONE;
        };
        refreshButtonStates();
    }

    private void toggleCheckerBackground() {
        this.checkerBackground = !this.checkerBackground;
        refreshButtonStates();
    }

    protected void performUndo() {
        if (boardCanvas.undo()) {
            onCanvasEdited(true);
        }
    }

    protected void performRedo() {
        if (boardCanvas.redo()) {
            onCanvasEdited(true);
        }
    }

    protected void shiftCanvas(int dx, int dy) {
        applyTransform(boardCanvas.shift(dx, dy));
    }

    private void applyTransform(boolean changed) {
        if (changed) {
            onCanvasEdited(true);
        }
    }

    private void clearCanvas() {
        if (boardCanvas.clear()) {
            consecutiveSameCategoryCount = 0;
            lastClosestCategory = DrawingBoardRecognizer.UNKNOWN;
            displayClosestCategory = DrawingBoardRecognizer.UNKNOWN;
            onCanvasEdited(false);
        }
    }

    private void onCanvasEdited(boolean modifiedSinceRecognize) {
        canvasModifiedSinceLastRecognize = modifiedSinceRecognize;
        lastRecognizeResult = DrawingBoardRecognizer.UNKNOWN;
        lastRecognizeMessage = "";
        lastHint = "";
        refreshButtonStates();
        refreshLivePreview();
        saveCanvas();
    }

    private void refreshButtonStates() {
        if (btnBrush == null) {
            return;
        }
        setToolLabel(btnBrush, "starrailexpress.drawing_board.tool.brush", activeTool == Tool.BRUSH);
        setToolLabel(btnEraser, "starrailexpress.drawing_board.tool.eraser", activeTool == Tool.ERASER);
        setToolLabel(btnFill, "starrailexpress.drawing_board.tool.fill", activeTool == Tool.FILL);
        setToolLabel(btnEyedropper, "starrailexpress.drawing_board.tool.eyedropper", activeTool == Tool.EYEDROPPER);
        setToolLabel(btnLine, "starrailexpress.drawing_board.tool.line", activeTool == Tool.LINE);
        setToolLabel(btnRect, "starrailexpress.drawing_board.tool.rect", activeTool == Tool.RECT);
        setToolLabel(btnCircle, "starrailexpress.drawing_board.tool.circle", activeTool == Tool.CIRCLE);

        btnBrushSize.setMessage(Component.translatable("starrailexpress.drawing_board.brush_size", brushSize));
        String symKey = switch (symmetry) {
            case NONE -> "starrailexpress.drawing_board.symmetry.none";
            case HORIZONTAL -> "starrailexpress.drawing_board.symmetry.horizontal";
            case QUAD -> "starrailexpress.drawing_board.symmetry.quad";
        };
        btnSymmetry.setMessage(Component.translatable(symKey));
        btnGridBg.setMessage(Component.translatable(checkerBackground
                ? "starrailexpress.drawing_board.bg.checker"
                : "starrailexpress.drawing_board.bg.white"));

        btnUndo.active = boardCanvas.canUndo();
        btnRedo.active = boardCanvas.canRedo();
    }

    private static void setToolLabel(Button btn, String key, boolean selected) {
        Component base = Component.translatable(key);
        btn.setMessage(selected ? Component.literal("● ").append(base) : base);
    }

    private void refreshLivePreview() {
        if (boardCanvas.countColoredPixels() < 4) {
            livePreviewResult = null;
            return;
        }
        livePreviewResult = DrawingBoardRecognizer.getInstance().recognizeWithHint(canvas);
    }

    protected void generateItem() {
        int coloredCount = boardCanvas.countColoredPixels();
        if (coloredCount < 7) {
            lastRecognizeMessage = Component.translatable("starrailexpress.drawing_board.recognize.too_few").getString();
            lastRecognizeResult = DrawingBoardRecognizer.UNKNOWN;
            lastHint = "";
            return;
        }

        DrawingBoardRecognizer.RecognizeResult result = DrawingBoardRecognizer.getInstance().recognizeWithHint(canvas);
        int recognizedCategory = result.category;

        if (recognizedCategory == DrawingBoardRecognizer.UNKNOWN) {
            int closestCategory = result.closestCategory;
            displayClosestCategory = closestCategory;

            if (closestCategory != DrawingBoardRecognizer.UNKNOWN) {
                if (closestCategory == lastClosestCategory && canvasModifiedSinceLastRecognize) {
                    consecutiveSameCategoryCount++;
                    if (consecutiveSameCategoryCount >= FALLBACK_THRESHOLD) {
                        recognizedCategory = closestCategory;
                    }
                } else if (closestCategory != lastClosestCategory) {
                    consecutiveSameCategoryCount = 1;
                    lastClosestCategory = closestCategory;
                    canvasModifiedSinceLastRecognize = false;
                }
            } else {
                consecutiveSameCategoryCount = 0;
                lastClosestCategory = DrawingBoardRecognizer.UNKNOWN;
                canvasModifiedSinceLastRecognize = false;
            }
        } else {
            consecutiveSameCategoryCount = 0;
            lastClosestCategory = DrawingBoardRecognizer.UNKNOWN;
            canvasModifiedSinceLastRecognize = false;
            displayClosestCategory = DrawingBoardRecognizer.UNKNOWN;
        }

        lastRecognizeResult = recognizedCategory;
        lastHint = result.hint;
        lastSimilarityPercent = result.similarity;

        if (recognizedCategory == DrawingBoardRecognizer.UNKNOWN) {
            lastRecognizeMessage = Component.translatable("starrailexpress.drawing_board.recognize.fail").getString();
        } else {
            lastRecognizeMessage = Component.translatable("starrailexpress.drawing_board.recognize.success").getString();
            ResourceLocation itemId = DrawingBoardRecognizer.getItemIdForCategory(recognizedCategory);
            ClientPlayNetworking.send(new DrawingBoardPayload.DrawBoardRecognizePayload(
                    recognizedCategory, itemId != null ? itemId.toString() : ""));
            onClose();
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        graphics.fillGradient(0, 0, width, height, 0xC4101C2B, 0xD8080E16);
        super.render(graphics, mouseX, mouseY, delta);

        graphics.drawCenteredString(font, title, width / 2, 8, 0xEEEEFF);

        updateHoverCoord(mouseX, mouseY);
        renderCanvas(graphics);
        renderPalette(graphics, mouseX, mouseY);
        renderRecognitionAndHints(graphics);
    }

    private void updateHoverCoord(int mouseX, int mouseY) {
        int gx = (mouseX - canvasX) / pixelSize;
        int gy = (mouseY - canvasY) / pixelSize;
        if (mouseX >= canvasX && mouseY >= canvasY && gx >= 0 && gx < CANVAS_SIZE && gy >= 0 && gy < CANVAS_SIZE) {
            hoverX = gx;
            hoverY = gy;
        } else {
            hoverX = -1;
            hoverY = -1;
        }
    }

    private void renderCanvas(GuiGraphics graphics) {
        graphics.fill(canvasX - 2, canvasY - 2, canvasX + canvasPixelSize + 2, canvasY + canvasPixelSize + 2, 0xFF2B3544);

        for (int y = 0; y < CANVAS_SIZE; y++) {
            for (int x = 0; x < CANVAS_SIZE; x++) {
                int colorIndex = canvas[y][x] & 0xFF;
                int color;
                if (colorIndex == BACKGROUND_WHITE) {
                    if (checkerBackground) {
                        color = ((x + y) & 1) == 0 ? 0xFFF4F6FA : 0xFFE6EBF2;
                    } else {
                        color = DrawingBoardPalette.BACKGROUND_WHITE_COLOR;
                    }
                } else {
                    color = DrawingBoardPalette.getColorArgb(colorIndex);
                }
                graphics.fill(
                        canvasX + x * pixelSize,
                        canvasY + y * pixelSize,
                        canvasX + (x + 1) * pixelSize,
                        canvasY + (y + 1) * pixelSize,
                        color);
            }
        }

        // 纯白底模式下为调色盘白色颜料(1)加淡蓝荧光边框，方便和未涂色背景区分
        if (!checkerBackground) {
            int outlineColor = 0xAA66BBFF;
            for (int y = 0; y < CANVAS_SIZE; y++) {
                for (int x = 0; x < CANVAS_SIZE; x++) {
                    if ((canvas[y][x] & 0xFF) != DrawingBoardPalette.PALETTE_WHITE) {
                        continue;
                    }
                    int px = canvasX + x * pixelSize;
                    int py = canvasY + y * pixelSize;
                    if (y > 0 && (canvas[y - 1][x] & 0xFF) == BACKGROUND_WHITE) {
                        graphics.fill(px, py, px + pixelSize, py + 1, outlineColor);
                    }
                    if (y < CANVAS_SIZE - 1 && (canvas[y + 1][x] & 0xFF) == BACKGROUND_WHITE) {
                        graphics.fill(px, py + pixelSize - 1, px + pixelSize, py + pixelSize, outlineColor);
                    }
                    if (x > 0 && (canvas[y][x - 1] & 0xFF) == BACKGROUND_WHITE) {
                        graphics.fill(px, py, px + 1, py + pixelSize, outlineColor);
                    }
                    if (x < CANVAS_SIZE - 1 && (canvas[y][x + 1] & 0xFF) == BACKGROUND_WHITE) {
                        graphics.fill(px + pixelSize - 1, py, px + pixelSize, py + pixelSize, outlineColor);
                    }
                }
            }
        }

        // 对称轴辅助线
        if (symmetry == Symmetry.HORIZONTAL || symmetry == Symmetry.QUAD) {
            int midX = canvasX + (CANVAS_SIZE / 2) * pixelSize;
            graphics.fill(midX, canvasY, midX + 1, canvasY + canvasPixelSize, 0x6644CCFF);
        }
        if (symmetry == Symmetry.QUAD) {
            int midY = canvasY + (CANVAS_SIZE / 2) * pixelSize;
            graphics.fill(canvasX, midY, canvasX + canvasPixelSize, midY + 1, 0x6644CCFF);
        }

        // 网格线
        for (int i = 0; i <= CANVAS_SIZE; i++) {
            int vx = canvasX + i * pixelSize;
            graphics.fill(vx, canvasY, vx + 1, canvasY + canvasPixelSize, 0x2A000000);
            int hy = canvasY + i * pixelSize;
            graphics.fill(canvasX, hy, canvasX + canvasPixelSize, hy + 1, 0x2A000000);
        }

        // Ghost 实时预览（悬停笔刷/形状拖拽预览）
        int targetX = hoverX;
        int targetY = hoverY;
        if (isDragging && targetX < 0 && shapeStartX >= 0) {
            targetX = shapeStartX;
            targetY = shapeStartY;
        }
        if (targetX >= 0 && targetY >= 0) {
            Tool previewTool = (isDragging && dragButton == 1) ? Tool.ERASER : activeTool;
            int sx = (isDragging && (previewTool == Tool.LINE || previewTool == Tool.RECT || previewTool == Tool.CIRCLE))
                    ? shapeStartX
                    : targetX;
            int sy = (isDragging && (previewTool == Tool.LINE || previewTool == Tool.RECT || previewTool == Tool.CIRCLE))
                    ? shapeStartY
                    : targetY;
            boolean filled = hasShiftDown();
            List<int[]> pts = boardCanvas.computePreviewPoints(
                    previewTool, sx, sy, targetX, targetY, brushSize, symmetry, filled);
            int previewFill = (previewTool == Tool.ERASER)
                    ? 0x77FF5555
                    : (0x88000000 | (PALETTE[selectedColor] & 0x00FFFFFF));
            for (int[] p : pts) {
                int rx = canvasX + p[0] * pixelSize;
                int ry = canvasY + p[1] * pixelSize;
                if (previewTool != Tool.EYEDROPPER) {
                    graphics.fill(rx + 1, ry + 1, rx + pixelSize - 1, ry + pixelSize - 1, previewFill);
                }
                graphics.renderOutline(rx, ry, pixelSize, pixelSize, 0xCCFFFFFF);
            }
        }
    }

    private void renderPalette(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, Component.translatable("starrailexpress.drawing_board.color_palette"),
                colorPanelX, colorPanelY - 12, 0xFFFFFF);

        for (int i = 0; i < PALETTE.length; i++) {
            int row = i / COLOR_COLS;
            int col = i % COLOR_COLS;
            int bx = colorPanelX + col * (COLOR_BTN_SIZE + COLOR_BTN_GAP);
            int by = colorPanelY + row * (COLOR_BTN_SIZE + COLOR_BTN_GAP);

            boolean selected = i == selectedColor;
            graphics.fill(bx - 1, by - 1, bx + COLOR_BTN_SIZE + 1, by + COLOR_BTN_SIZE + 1,
                    selected ? 0xFFFFFFFF : 0xFF556070);
            graphics.fill(bx, by, bx + COLOR_BTN_SIZE, by + COLOR_BTN_SIZE, PALETTE[i]);
            if (selected) {
                graphics.renderOutline(bx - 2, by - 2, COLOR_BTN_SIZE + 4, COLOR_BTN_SIZE + 4, 0xFF33CCFF);
            }
        }

        int hoverColor = getColorAtMouse(mouseX, mouseY);
        if (hoverColor >= 0) {
            Component name = Component.translatable("starrailexpress.drawing_board.color_" + hoverColor);
            graphics.renderTooltip(font, name, mouseX, mouseY);
        }
    }

    private void renderRecognitionAndHints(GuiGraphics graphics) {
        int infoY = canvasY + canvasPixelSize + 6;
        // 实时识别预览条
        if (livePreviewResult != null && livePreviewResult.closestCategory != DrawingBoardRecognizer.UNKNOWN) {
            int topCat = livePreviewResult.category != DrawingBoardRecognizer.UNKNOWN
                    ? livePreviewResult.category
                    : livePreviewResult.closestCategory;
            Component itemName = DrawingBoardRecognizer.getCategoryDisplayName(topCat);
            boolean ready = livePreviewResult.category != DrawingBoardRecognizer.UNKNOWN;
            boolean alreadyDrawn = isCategoryDrawnThisGame(topCat);

            int sim = (int) Math.round(livePreviewResult.similarity);
            int nameColor = alreadyDrawn ? 0xFF5555 : (ready ? 0x55FF55 : 0xFFCC55);
            String statusPrefix = ready ? "✔ " : "≈ ";
            String line = statusPrefix + itemName.getString() + " (" + sim + "%)";
            if (alreadyDrawn) {
                line += " [" + Component.translatable("starrailexpress.drawing_board.already_drawn_tag").getString() + "]";
            }

            Item previewItem = DrawingBoardRecognizer.getItemForCategory(topCat);
            int textStartX = canvasX;
            if (previewItem != null) {
                graphics.renderFakeItem(new ItemStack(previewItem), canvasX, infoY - 2);
                textStartX += 19;
            }
            graphics.drawString(font, line, textStartX, infoY + 2, nameColor);

            // 若有第二/第三候选，简短列出供参考
            if (livePreviewResult.topCandidates.size() > 1) {
                StringBuilder others = new StringBuilder();
                for (int i = 1; i < livePreviewResult.topCandidates.size(); i++) {
                    DrawingBoardRecognizer.CandidateScore cs = livePreviewResult.topCandidates.get(i);
                    if (cs.similarity() < 32.0) {
                        continue;
                    }
                    if (others.length() > 0) {
                        others.append(" · ");
                    }
                    others.append(DrawingBoardRecognizer.getCategoryDisplayName(cs.category()).getString())
                            .append(" ")
                            .append((int) Math.round(cs.similarity()))
                            .append("%");
                }
                if (others.length() > 0) {
                    graphics.drawString(font, others.toString(), textStartX, infoY + 13, 0x99AABB);
                }
            }
        } else {
            graphics.drawString(font, Component.translatable("starrailexpress.drawing_board.hint"),
                    canvasX, infoY + 2, 0x8899AA);
        }

        if (!lastRecognizeMessage.isEmpty()) {
            int msgColor = lastRecognizeResult != DrawingBoardRecognizer.UNKNOWN ? 0x55FF55 : 0xFF6666;
            graphics.drawString(font, lastRecognizeMessage, canvasX, infoY + 26, msgColor);
            if (lastRecognizeResult == DrawingBoardRecognizer.UNKNOWN && !lastHint.isEmpty()) {
                String hintLine = Component.translatable(lastHint).getString();
                if (displayClosestCategory != DrawingBoardRecognizer.UNKNOWN) {
                    hintLine += " " + DrawingBoardRecognizer.getCategoryDisplayName(displayClosestCategory).getString()
                            + String.format(" (%.0f%%)", lastSimilarityPercent);
                }
                graphics.drawString(font, hintLine, canvasX, infoY + 37, 0xFFAA33);
            }
        } else {
            graphics.drawString(font, Component.translatable("starrailexpress.drawing_board.shortcuts_hint"),
                    canvasX, infoY + 28, 0x6F7E91);
        }
    }

    private boolean isCategoryDrawnThisGame(int category) {
        var level = Minecraft.getInstance().level;
        if (level == null) {
            return false;
        }
        try {
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(level);
            return gameWorld != null && gameWorld.isRunning() && gameWorld.isCategoryDrawn(category);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private int getColorAtMouse(int mouseX, int mouseY) {
        int step = COLOR_BTN_SIZE + COLOR_BTN_GAP;
        int totalW = COLOR_COLS * step;
        int totalH = COLOR_ROWS * step;
        if (mouseX >= colorPanelX && mouseX < colorPanelX + totalW
                && mouseY >= colorPanelY && mouseY < colorPanelY + totalH) {
            int col = (mouseX - colorPanelX) / step;
            int row = (mouseY - colorPanelY) / step;
            int localX = (mouseX - colorPanelX) % step;
            int localY = (mouseY - colorPanelY) % step;
            if (localX < COLOR_BTN_SIZE && localY < COLOR_BTN_SIZE && row >= 0 && row < COLOR_ROWS && col >= 0 && col < COLOR_COLS) {
                return row * COLOR_COLS + col;
            }
        }
        return -1;
    }

    private int getClampedGridX(double mouseX) {
        return Mth.clamp((int) Math.floor((mouseX - canvasX) / pixelSize), 0, CANVAS_SIZE - 1);
    }

    private int getClampedGridY(double mouseY) {
        return Mth.clamp((int) Math.floor((mouseY - canvasY) / pixelSize), 0, CANVAS_SIZE - 1);
    }

    private boolean isInsideCanvas(double mouseX, double mouseY) {
        return mouseX >= canvasX && mouseX < canvasX + canvasPixelSize
                && mouseY >= canvasY && mouseY < canvasY + canvasPixelSize;
    }

    private void pickColorFromCanvas(int x, int y) {
        int c = boardCanvas.getPixel(x, y);
        if (c != BACKGROUND_WHITE && c < PALETTE.length) {
            selectedColor = c;
            if (activeTool == Tool.EYEDROPPER || activeTool == Tool.ERASER) {
                activeTool = Tool.BRUSH;
                refreshButtonStates();
            }
        } else {
            activeTool = Tool.ERASER;
            refreshButtonStates();
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int colorIndex = getColorAtMouse((int) mouseX, (int) mouseY);
        if (colorIndex >= 0) {
            selectedColor = colorIndex;
            if (activeTool == Tool.ERASER || activeTool == Tool.EYEDROPPER) {
                activeTool = Tool.BRUSH;
                refreshButtonStates();
            }
            return true;
        }

        if (isInsideCanvas(mouseX, mouseY)) {
            int gx = getClampedGridX(mouseX);
            int gy = getClampedGridY(mouseY);

            if (button == 2 || (button == 0 && hasAltDown())) {
                pickColorFromCanvas(gx, gy);
                return true;
            }

            if (button == 1) {
                boardCanvas.beginStroke();
                boardCanvas.plotBrush(gx, gy, BACKGROUND_WHITE, brushSize, symmetry);
                isDragging = true;
                dragButton = 1;
                lastDragX = gx;
                lastDragY = gy;
                return true;
            }

            if (button == 0) {
                switch (activeTool) {
                    case EYEDROPPER -> {
                        pickColorFromCanvas(gx, gy);
                        return true;
                    }
                    case FILL -> {
                        if (boardCanvas.floodFill(gx, gy, selectedColor, symmetry)) {
                            onCanvasEdited(true);
                        }
                        return true;
                    }
                    case BRUSH, ERASER -> {
                        int paintColor = (activeTool == Tool.BRUSH) ? selectedColor : BACKGROUND_WHITE;
                        boardCanvas.beginStroke();
                        if (activeTool == Tool.BRUSH && hasShiftDown() && boardCanvas.hasLastPlot()) {
                            boardCanvas.strokeSegment(boardCanvas.getLastPlotX(), boardCanvas.getLastPlotY(),
                                    gx, gy, paintColor, brushSize, symmetry);
                        } else {
                            boardCanvas.plotBrush(gx, gy, paintColor, brushSize, symmetry);
                        }
                        isDragging = true;
                        dragButton = 0;
                        lastDragX = gx;
                        lastDragY = gy;
                        return true;
                    }
                    case LINE, RECT, CIRCLE -> {
                        isDragging = true;
                        dragButton = 0;
                        shapeStartX = gx;
                        shapeStartY = gy;
                        hoverX = gx;
                        hoverY = gy;
                        return true;
                    }
                }
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (!isDragging) {
            return super.mouseDragged(mouseX, mouseY, button, dx, dy);
        }
        int gx = getClampedGridX(mouseX);
        int gy = getClampedGridY(mouseY);
        hoverX = gx;
        hoverY = gy;

        if (dragButton == 1 || activeTool == Tool.ERASER) {
            boardCanvas.strokeSegment(lastDragX, lastDragY, gx, gy, BACKGROUND_WHITE, brushSize, symmetry);
            lastDragX = gx;
            lastDragY = gy;
            return true;
        }
        if (dragButton == 0 && activeTool == Tool.BRUSH) {
            boardCanvas.strokeSegment(lastDragX, lastDragY, gx, gy, selectedColor, brushSize, symmetry);
            lastDragX = gx;
            lastDragY = gy;
            return true;
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (isDragging) {
            int gx = getClampedGridX(mouseX);
            int gy = getClampedGridY(mouseY);
            boolean changed = false;

            if (dragButton == 0 && (activeTool == Tool.LINE || activeTool == Tool.RECT || activeTool == Tool.CIRCLE)) {
                boolean filled = hasShiftDown();
                changed = switch (activeTool) {
                    case LINE -> boardCanvas.drawLine(shapeStartX, shapeStartY, gx, gy, selectedColor, brushSize, symmetry);
                    case RECT -> boardCanvas.drawRect(shapeStartX, shapeStartY, gx, gy, selectedColor, filled, symmetry);
                    case CIRCLE -> boardCanvas.drawCircle(shapeStartX, shapeStartY, gx, gy, selectedColor, filled, symmetry);
                    default -> false;
                };
            } else {
                changed = boardCanvas.commitStroke();
            }

            isDragging = false;
            dragButton = -1;
            shapeStartX = -1;
            shapeStartY = -1;

            if (changed) {
                onCanvasEdited(true);
            }
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (verticalAmount > 0) {
            selectedColor = (selectedColor + PALETTE.length - 1) % PALETTE.length;
        } else if (verticalAmount < 0) {
            selectedColor = (selectedColor + 1) % PALETTE.length;
        }
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            saveCanvas();
            onClose();
            return true;
        }

        if (hasControlDown()) {
            if (keyCode == GLFW.GLFW_KEY_Z) {
                if (hasShiftDown()) {
                    performRedo();
                } else {
                    performUndo();
                }
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_Y) {
                performRedo();
                return true;
            }
        }

        switch (keyCode) {
            case GLFW.GLFW_KEY_B -> { selectTool(Tool.BRUSH); return true; }
            case GLFW.GLFW_KEY_E -> { selectTool(Tool.ERASER); return true; }
            case GLFW.GLFW_KEY_G, GLFW.GLFW_KEY_F -> { selectTool(Tool.FILL); return true; }
            case GLFW.GLFW_KEY_L -> { selectTool(Tool.LINE); return true; }
            case GLFW.GLFW_KEY_R -> { selectTool(Tool.RECT); return true; }
            case GLFW.GLFW_KEY_C -> { selectTool(Tool.CIRCLE); return true; }
            case GLFW.GLFW_KEY_I -> { selectTool(Tool.EYEDROPPER); return true; }
            case GLFW.GLFW_KEY_M -> { cycleSymmetry(); return true; }
            case GLFW.GLFW_KEY_LEFT_BRACKET, GLFW.GLFW_KEY_RIGHT_BRACKET -> { toggleBrushSize(); return true; }
            case GLFW.GLFW_KEY_UP -> { shiftCanvas(0, -1); return true; }
            case GLFW.GLFW_KEY_DOWN -> { shiftCanvas(0, 1); return true; }
            case GLFW.GLFW_KEY_LEFT -> { shiftCanvas(-1, 0); return true; }
            case GLFW.GLFW_KEY_RIGHT -> { shiftCanvas(1, 0); return true; }
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> { generateItem(); return true; }
            default -> {
                if (keyCode >= GLFW.GLFW_KEY_1 && keyCode <= GLFW.GLFW_KEY_9) {
                    selectedColor = keyCode - GLFW.GLFW_KEY_1;
                    return true;
                }
                if (keyCode == GLFW.GLFW_KEY_0) {
                    selectedColor = 9;
                    return true;
                }
            }
        }

        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    protected void saveCanvas() {
        if (boardStack != null && boardStack.getItem() instanceof DrawingBoardItem) {
            DrawingBoardItem.savePixelData(boardStack, canvas);
            DrawingBoardItem.setSelectedColor(boardStack, selectedColor);
        }

        byte[] pixels = new byte[256];
        for (int y = 0; y < 16; y++) {
            System.arraycopy(canvas[y], 0, pixels, y * 16, 16);
        }
        ClientPlayNetworking.send(new DrawingBoardPayload.DrawBoardSavePayload(selectedColor, pixels));
    }

    protected void applyPattern(byte[][] pattern) {
        if (boardCanvas.applyPattern(pattern)) {
            consecutiveSameCategoryCount = 0;
            lastClosestCategory = DrawingBoardRecognizer.UNKNOWN;
            onCanvasEdited(true);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
