package io.wifi.starrailexpress.client.gui.screen.crosshair;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.gui.CrosshairGeometry;
import io.wifi.starrailexpress.client.gui.CrosshairRenderer;
import io.wifi.starrailexpress.client.gui.DynamicCrosshairState;
import io.wifi.starrailexpress.client.gui.DynamicCrosshairState.TargetKind;
import io.wifi.starrailexpress.client.gui.crosshair.CrosshairConfigData;
import io.wifi.starrailexpress.client.gui.crosshair.CrosshairConfigData.CrosshairCanvasProfile;
import io.wifi.starrailexpress.client.gui.crosshair.CrosshairI18n;
import io.wifi.starrailexpress.client.gui.crosshair.CrosshairConfigData.CrosshairMode;
import io.wifi.starrailexpress.client.gui.crosshair.CrosshairConfigData.ParametricShape;
import io.wifi.starrailexpress.client.gui.crosshair.CrosshairPixelCanvas;
import io.wifi.starrailexpress.client.gui.crosshair.CrosshairPixelCanvas.Symmetry;
import io.wifi.starrailexpress.client.gui.crosshair.CrosshairPixelCanvas.Tool;
import io.wifi.starrailexpress.client.gui.crosshair.CrosshairShareCodec;
import io.wifi.starrailexpress.client.gui.crosshair.CrosshairShareCodec.DecodedShare;
import io.wifi.starrailexpress.client.gui.crosshair.CrosshairTemplates;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * ESC 准心定制与自由手绘工作台：支持 4 种模式切换、15/21/31 像素绘制、对称与几何工具、
 * HSVA 拾色器、1:1 实时反馈预览（含实景透视）以及 SREX1 分享码导入导出。
 */
@Environment(EnvType.CLIENT)
public class CrosshairEditorScreen extends Screen {
    private record HitRect(int x, int y, int w, int h, Runnable onClick) {
        boolean contains(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private enum DragTarget {
        NONE,
        CANVAS_STROKE,
        CANVAS_ERASE,
        CANVAS_SHAPE,
        SV_BOX,
        HUE_BAR,
        ALPHA_BAR,
        SLIDER
    }

    private enum ActiveSlider {
        SCALE,
        PARAM_DOT,
        PARAM_LEN,
        PARAM_THICK,
        PARAM_GAP,
        PARAM_OUTLINE_ALPHA,
        OFFSET_X,
        OFFSET_Y
    }

    private static final int[] PRESET_PALETTE = {
            0xFFFFFFFF, 0xFFF4EDE0, 0xFFF0C878, 0xFFD9A441,
            0xFF72C17B, 0xFF5EB7D8, 0xFFE86A6A, 0xFFE06B65,
            0xFFFFB2C4, 0xFFC77DFF, 0xFF0A0A0A, 0xFF6B522D
    };

    private final Screen parent;
    private final CrosshairConfigData config;
    private final CrosshairPixelCanvas canvas;
    private final DynamicCrosshairState previewState = new DynamicCrosshairState();
    private final List<HitRect> clickTargets = new ArrayList<>();

    private Tool activeTool = Tool.PENCIL;
    private Symmetry symmetry = Symmetry.NONE;
    private boolean showGrid = true;
    private int previewBgMode = 0; // 0=实景/暗色车厢, 1=明亮白昼, 2=棋盘格
    private boolean previewInteractToggle = false;
    private int previewTargetKindIdx = 0; // 0=NONE, 1=INTERACTABLE, 2=COMBAT
    private int colorChannelTarget = 0; // 参数模式下 0=主色, 1=交互, 2=战斗
    private int templateCursor = 0;

    // HSVA 拾色器状态
    private int activeBrushArgb = 0xFFFFFFFF;
    private float hue = 0.0f;
    private float sat = 0.0f;
    private float val = 1.0f;
    private float alpha = 1.0f;
    private EditBox hexInput;
    private boolean updatingHexInternally;

    // 交互拖拽状态
    private DragTarget dragTarget = DragTarget.NONE;
    private ActiveSlider activeSlider;
    private int strokeLastCellX = -1;
    private int strokeLastCellY = -1;
    private int shapeStartCellX = -1;
    private int shapeStartCellY = -1;
    private int hoverCellX = -1;
    private int hoverCellY = -1;
    private boolean strokeSnapshotPushed;
    private long lastPreviewNanos;

    // 布局缓存
    private int leftX, leftW, centerX, centerW, rightX, rightW, topY, bottomY, bodyH;
    private int gridX, gridY, gridSide, cellPx;
    private int previewBoxX, previewBoxY, previewBoxW, previewBoxH;
    private int svX, svY, svW, svH, hueX, hueY, hueW, hueH, alphaX, alphaY, alphaW, alphaH;
    private int sliderX, sliderW;
    private final List<int[]> sliderBounds = new ArrayList<>();

    private String statusText = "";
    private int statusColor = SRETheme.BRASS_BRIGHT;
    private long statusExpireMs = 0L;

    private static String tr(String key, Object... args) {
        return CrosshairI18n.get(key, args);
    }

    public CrosshairEditorScreen(Screen parent) {
        super(Component.translatable("screen.starrailexpress.crosshair.title"));
        this.parent = parent;
        this.config = SREClientConfig.instance().crosshairConfig();
        this.config.sanitize();
        CrosshairCanvasProfile profile = this.config.activeProfile();
        this.canvas = new CrosshairPixelCanvas(
                profile.size,
                CrosshairShareCodec.decodePixels(profile.encodedPixels, profile.size));
        if (this.minecraft != null && this.minecraft.level == null) {
            this.previewBgMode = 0;
        }
        setColorFromArgb(this.config.primaryColor, true);
    }

    @Override
    protected void init() {
        super.init();
        computeLayout();

        int hexY = this.alphaY + this.alphaH + 6;
        int hexW = Math.max(66, this.rightW - 36);
        this.hexInput = new EditBox(this.font, this.rightX + 28, hexY, hexW, 14, Component.literal("HEX"));
        this.hexInput.setMaxLength(9);
        this.hexInput.setTextColor(SRETheme.BODY);
        this.hexInput.setResponder(this::onHexTyped);
        updateHexBoxText();
        this.addRenderableWidget(this.hexInput);
    }

    private void computeLayout() {
        this.topY = 34;
        this.bottomY = this.height - 8;
        this.bodyH = Math.max(160, this.bottomY - this.topY);

        this.leftX = 8;
        this.leftW = Mth.clamp((int) (this.width * 0.25f), 118, 166);
        this.rightW = Mth.clamp((int) (this.width * 0.27f), 136, 182);
        this.rightX = this.width - 8 - this.rightW;
        this.centerX = this.leftX + this.leftW + 6;
        this.centerW = Math.max(110, this.rightX - 6 - this.centerX);

        int maxGridSpace = Math.min(this.centerW - 14, this.bodyH - 36);
        int cSize = this.canvas.getSize();
        this.cellPx = Math.max(4, maxGridSpace / cSize);
        this.gridSide = this.cellPx * cSize;
        this.gridX = this.centerX + (this.centerW - this.gridSide) / 2;
        this.gridY = this.topY + 24 + Math.max(2, (this.bodyH - 28 - this.gridSide) / 2);

        this.previewBoxX = this.rightX + 6;
        this.previewBoxY = this.topY + 20;
        this.previewBoxW = this.rightW - 12;
        this.previewBoxH = Mth.clamp(this.bodyH / 4, 44, 68);

        int pickerTop = this.previewBoxY + this.previewBoxH + (this.config.mode == CrosshairMode.PARAMETRIC ? 24 : 8);
        this.svX = this.rightX + 6;
        this.svY = pickerTop;
        this.hueW = 10;
        this.svW = Math.max(60, this.rightW - 12 - this.hueW - 5);
        this.svH = Mth.clamp(this.bodyH - (pickerTop - this.topY) - 108, 28, 56);
        this.hueX = this.svX + this.svW + 5;
        this.hueY = this.svY;
        this.hueH = this.svH;

        this.alphaX = this.svX;
        this.alphaY = this.svY + this.svH + 4;
        this.alphaW = this.rightW - 12;
        this.alphaH = 7;

        this.sliderX = this.leftX + 6;
        this.sliderW = this.leftW - 12;
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        // 实景透视预览模式下使用半透底保留后方世界，不绘制死黑实底
        if (this.minecraft != null && this.minecraft.level != null && this.previewBgMode == 0) {
            g.fill(0, 0, this.width, this.height, 0x9E0D0A08);
        } else {
            UiSurface.backdrop(g, this.width, this.height);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        this.clickTargets.clear();
        this.sliderBounds.clear();

        super.render(g, mouseX, mouseY, delta);
        updatePreviewState();
        updateHoverCell(mouseX, mouseY);

        renderHeader(g, mouseX, mouseY);
        renderLeftPanel(g, mouseX, mouseY);
        renderCenterStage(g, mouseX, mouseY);
        renderRightPanel(g, mouseX, mouseY);

        // 重绘 EditBox 在前景面板之上
        if (this.hexInput != null) {
            this.hexInput.render(g, mouseX, mouseY, delta);
        }
    }

    private void renderHeader(GuiGraphics g, int mouseX, int mouseY) {
        UiSurface.panel(g, 8, 6, this.width - 16, 24, SRETheme.SURFACE_TOP, SRETheme.BORDER);
        g.drawString(this.font, tr("screen.starrailexpress.crosshair.header"), 14, 14, SRETheme.TITLE, false);

        int tabX = 74;
        int tabW = this.width < 540 ? 44 : 52;
        for (CrosshairMode mode : CrosshairMode.values()) {
            boolean active = this.config.mode == mode;
            drawChip(g, tabX, 9, tabW, 18, mode.displayName(), active, mouseX, mouseY, () -> {
                if (this.config.mode != mode) {
                    syncCanvasToProfile();
                    this.config.mode = mode;
                    computeLayout();
                    if (mode == CrosshairMode.PARAMETRIC) {
                        setColorFromArgb(getParametricColorChannel(), true);
                    } else if (mode == CrosshairMode.DYNAMIC_DEFAULT) {
                        setColorFromArgb(this.config.primaryColor, true);
                    } else {
                        setColorFromArgb(this.activeBrushArgb, true);
                    }
                    saveConfig();
                }
            });
            tabX += tabW + 3;
        }

        int rx = this.width - 12;
        rx -= 52;
        drawActionChip(g, rx, 9, 52, 18, tr("screen.starrailexpress.crosshair.save_back"), SRETheme.BRASS, mouseX, mouseY, this::onClose);
        rx -= 36;
        drawActionChip(g, rx, 9, 33, 18, tr("screen.starrailexpress.crosshair.reset"), SRETheme.RED, mouseX, mouseY, this::resetCurrentConfig);
        rx -= 36;
        drawActionChip(g, rx, 9, 33, 18, tr("screen.starrailexpress.crosshair.export"), SRETheme.GOLD, mouseX, mouseY, this::exportShareCode);
        rx -= 36;
        drawActionChip(g, rx, 9, 33, 18, tr("screen.starrailexpress.crosshair.import"), SRETheme.BLUE, mouseX, mouseY, this::importShareCode);

        if (Util.getMillis() < this.statusExpireMs && !this.statusText.isBlank()) {
            int msgW = this.font.width(this.statusText);
            int msgX = Math.max(tabX + 4, rx - msgW - 8);
            if (msgX + msgW < rx - 2) {
                g.drawString(this.font, this.statusText, msgX, 14, this.statusColor, false);
            }
        }
    }

    private void renderLeftPanel(GuiGraphics g, int mouseX, int mouseY) {
        UiSurface.panel(g, this.leftX, this.topY, this.leftW, this.bodyH);
        int x = this.leftX + 6;
        int y = this.topY + 6;
        int w = this.leftW - 12;

        if (this.config.mode == CrosshairMode.PIXEL_CANVAS || this.config.mode == CrosshairMode.HYBRID) {
            g.drawString(this.font, tr("screen.starrailexpress.crosshair.slots"), x, y, SRETheme.MUTED, false);
            y += 10;
            int slotW = (w - 9) / 4;
            for (int i = 0; i < CrosshairConfigData.PROFILE_COUNT; i++) {
                int sx = x + (i % 4) * (slotW + 3);
                int sy = y + (i / 4) * 15;
                int slotIdx = i;
                drawChip(g, sx, sy, slotW, 13, String.valueOf(i + 1), this.config.activeProfileIndex == i,
                        mouseX, mouseY, () -> switchProfileSlot(slotIdx));
            }
            y += 32;

            // 模板 + 网格尺寸
            CrosshairTemplates.Template[] tpls = CrosshairTemplates.Template.values();
            CrosshairTemplates.Template curTpl = tpls[Math.floorMod(this.templateCursor, tpls.length)];
            int tplW = w - 60;
            drawChip(g, x, y, tplW, 14, tr("screen.starrailexpress.crosshair.template") + curTpl.displayName(), false, mouseX, mouseY, () -> {
                this.canvas.pushUndoSnapshot();
                int[] generated = CrosshairTemplates.generate(curTpl, this.canvas.getSize());
                this.canvas.loadRaw(this.canvas.getSize(), generated, false);
                this.config.activeProfile().name = curTpl.displayName();
                syncCanvasToProfile();
                saveConfig();
                this.templateCursor = (this.templateCursor + 1) % tpls.length;
                setStatus(tr("screen.starrailexpress.crosshair.template_applied", curTpl.displayName()), SRETheme.GREEN);
            });
            int szX = x + tplW + 3;
            for (int s : CrosshairPixelCanvas.VALID_SIZES) {
                int szVal = s;
                drawChip(g, szX, y, 18, 14, String.valueOf(s), this.canvas.getSize() == s, mouseX, mouseY, () -> {
                    if (this.canvas.getSize() != szVal) {
                        this.canvas.pushUndoSnapshot();
                        this.canvas.resizePreservingCenter(szVal);
                        computeLayout();
                        syncCanvasToProfile();
                        saveConfig();
                    }
                });
                szX += 19;
            }
            y += 18;
            UiSurface.divider(g, x, y, w);
            y += 4;

            g.drawString(this.font, tr("screen.starrailexpress.crosshair.tools"), x, y, SRETheme.MUTED, false);
            y += 10;
            Tool[] tools = Tool.values();
            int toolW = (w - 3) / 2;
            for (int i = 0; i < tools.length; i++) {
                Tool t = tools[i];
                int tx = x + (i % 2) * (toolW + 3);
                int ty = y + (i / 2) * 15;
                drawChip(g, tx, ty, toolW, 13, t.label(), this.activeTool == t, mouseX, mouseY, () -> this.activeTool = t);
            }
            y += ((tools.length + 1) / 2) * 15 + 3;

            g.drawString(this.font, tr("screen.starrailexpress.crosshair.symmetry"), x, y, SRETheme.MUTED, false);
            y += 10;
            Symmetry[] syms = Symmetry.values();
            int symW = (w - 6) / 3;
            for (int i = 0; i < syms.length; i++) {
                Symmetry sym = syms[i];
                int sx = x + (i % 3) * (symW + 3);
                int sy = y + (i / 3) * 15;
                drawChip(g, sx, sy, symW, 13, sym.label(), this.symmetry == sym, mouseX, mouseY,
                        () -> this.symmetry = sym);
            }
            y += ((syms.length + 2) / 3) * 15 + 3;
            UiSurface.divider(g, x, y, w);
            y += 4;

            int actW = (w - 6) / 3;
            drawChip(g, x, y, actW, 13, tr("screen.starrailexpress.crosshair.undo"), false, mouseX, mouseY, this::performUndo);
            drawChip(g, x + actW + 3, y, actW, 13, tr("screen.starrailexpress.crosshair.redo"), false, mouseX, mouseY, this::performRedo);
            drawChip(g, x + (actW + 3) * 2, y, actW, 13, tr("screen.starrailexpress.crosshair.clear"), false, mouseX, mouseY, () -> {
                this.canvas.pushUndoSnapshot();
                this.canvas.clear();
                syncCanvasToProfile();
            });
            y += 15;

            drawChip(g, x, y, actW, 13, tr("screen.starrailexpress.crosshair.center"), false, mouseX, mouseY, () -> {
                this.canvas.pushUndoSnapshot();
                this.canvas.autoCenter();
                syncCanvasToProfile();
            });
            drawChip(g, x + actW + 3, y, actW, 13, tr("screen.starrailexpress.crosshair.rotate"), false, mouseX, mouseY, () -> {
                this.canvas.pushUndoSnapshot();
                this.canvas.rotate90CW();
                syncCanvasToProfile();
            });
            drawChip(g, x + (actW + 3) * 2, y, actW, 13, tr("screen.starrailexpress.crosshair.mirror"), false, mouseX, mouseY, () -> {
                this.canvas.pushUndoSnapshot();
                this.canvas.flipHorizontal();
                syncCanvasToProfile();
            });
            y += 15;

            int dirW = (w - 9) / 4;
            drawChip(g, x, y, dirW, 13, "←", false, mouseX, mouseY, () -> nudgeCanvas(-1, 0));
            drawChip(g, x + dirW + 3, y, dirW, 13, "↑", false, mouseX, mouseY, () -> nudgeCanvas(0, -1));
            drawChip(g, x + (dirW + 3) * 2, y, dirW, 13, "↓", false, mouseX, mouseY, () -> nudgeCanvas(0, 1));
            drawChip(g, x + (dirW + 3) * 3, y, dirW, 13, "→", false, mouseX, mouseY, () -> nudgeCanvas(1, 0));
            return;
        }

        if (this.config.mode == CrosshairMode.PARAMETRIC) {
            g.drawString(this.font, tr("screen.starrailexpress.crosshair.geometry"), x, y, SRETheme.MUTED, false);
            y += 10;
            ParametricShape[] shapes = ParametricShape.values();
            int sw = (w - 3) / 2;
            for (int i = 0; i < shapes.length; i++) {
                ParametricShape sh = shapes[i];
                int sx = x + (i % 2) * (sw + 3);
                int sy = y + (i / 2) * 15;
                drawChip(g, sx, sy, sw, 13, sh.displayName(), this.config.parametricShape == sh,
                        mouseX, mouseY, () -> {
                            this.config.parametricShape = sh;
                            saveConfig();
                        });
            }
            y += ((shapes.length + 1) / 2) * 15 + 4;
            UiSurface.divider(g, x, y, w);
            y += 4;

            y = drawSliderRow(g, x, y, w, tr("screen.starrailexpress.crosshair.center_dot"), this.config.centerDot ? this.config.dotSize : 0, 0, 6,
                    ActiveSlider.PARAM_DOT, mouseX, mouseY);
            y = drawSliderRow(g, x, y, w, tr("screen.starrailexpress.crosshair.arm_length"), this.config.armLength, 1, 20,
                    ActiveSlider.PARAM_LEN, mouseX, mouseY);
            y = drawSliderRow(g, x, y, w, tr("screen.starrailexpress.crosshair.arm_thickness"), this.config.armThickness, 1, 6,
                    ActiveSlider.PARAM_THICK, mouseX, mouseY);
            y = drawSliderRow(g, x, y, w, tr("screen.starrailexpress.crosshair.center_gap"), this.config.centerGap, 0, 16,
                    ActiveSlider.PARAM_GAP, mouseX, mouseY);
            drawSliderRow(g, x, y, w, tr("screen.starrailexpress.crosshair.outline"), this.config.outline ? this.config.outlineAlpha : 0, 0, 255,
                    ActiveSlider.PARAM_OUTLINE_ALPHA, mouseX, mouseY);
            return;
        }

        // DYNAMIC_DEFAULT 模式说明与快捷控制
        g.drawString(this.font, tr("screen.starrailexpress.crosshair.default_title"), x, y, SRETheme.TITLE, false);
        y += 13;
        g.drawString(this.font, tr("screen.starrailexpress.crosshair.default_feature1"), x, y, SRETheme.BODY, false);
        y += 11;
        g.drawString(this.font, tr("screen.starrailexpress.crosshair.default_feature2"), x, y, SRETheme.BODY, false);
        y += 11;
        g.drawString(this.font, tr("screen.starrailexpress.crosshair.default_feature3"), x, y, SRETheme.BODY, false);
        y += 16;

        drawChip(g, x, y, w, 16, tr("screen.starrailexpress.crosshair.import_to_canvas"), true, mouseX, mouseY, () -> {
            this.canvas.pushUndoSnapshot();
            int size = this.canvas.getSize();
            int[] pixels = new int[size * size];
            CrosshairGeometry.solidCross((x0, y0, x1, y1, color) -> {
                for (int row = y0; row < y1; row++) {
                    Arrays.fill(pixels, row * size + x0, row * size + x1, color);
                }
            }, size / 2, size / 2, this.config.primaryColor);
            this.canvas.loadRaw(size, pixels, false);
            this.config.mode = CrosshairMode.PIXEL_CANVAS;
            syncCanvasToProfile();
            computeLayout();
            saveConfig();
            setStatus(tr("screen.starrailexpress.crosshair.switched_to_freehand"), SRETheme.GREEN);
        });
        y += 22;
        UiSurface.divider(g, x, y, w);
        y += 6;
        y = drawSliderRow(g, x, y, w, tr("screen.starrailexpress.crosshair.offset_x"), this.config.offsetX, -32, 32, ActiveSlider.OFFSET_X, mouseX, mouseY);
        y = drawSliderRow(g, x, y, w, tr("screen.starrailexpress.crosshair.offset_y"), this.config.offsetY, -32, 32, ActiveSlider.OFFSET_Y, mouseX, mouseY);
        drawChip(g, x, y + 2, w, 14, tr("screen.starrailexpress.crosshair.reset_position"), false, mouseX, mouseY, () -> {
            this.config.offsetX = 0;
            this.config.offsetY = 0;
            saveConfig();
        });
    }

    private void renderCenterStage(GuiGraphics g, int mouseX, int mouseY) {
        UiSurface.panel(g, this.centerX, this.topY, this.centerW, this.bodyH);
        int headX = this.centerX + 8;
        int headY = this.topY + 6;

        boolean pixelMode = this.config.mode == CrosshairMode.PIXEL_CANVAS || this.config.mode == CrosshairMode.HYBRID;
        if (pixelMode) {
            int sz = this.canvas.getSize();
            String coord = this.hoverCellX >= 0
                    ? "(" + this.hoverCellX + "," + this.hoverCellY + ")"
                    : tr("screen.starrailexpress.crosshair.center_coord", sz / 2, sz / 2);
            g.drawString(this.font, sz + "×" + sz + " " + coord, headX, headY + 2, SRETheme.TEXT, false);
            drawChip(g, this.centerX + this.centerW - 44, headY, 36, 13, tr("screen.starrailexpress.crosshair.grid"), this.showGrid, mouseX, mouseY,
                    () -> this.showGrid = !this.showGrid);

            int c = sz / 2;
            // 棋盘背景 + 像素格
            for (int py = 0; py < sz; py++) {
                for (int px = 0; px < sz; px++) {
                    int rx = this.gridX + px * this.cellPx;
                    int ry = this.gridY + py * this.cellPx;
                    boolean even = ((px + py) & 1) == 0;
                    int bg = this.previewBgMode == 1
                            ? (even ? 0xFFC8C4BC : 0xFFB0ACA4)
                            : (even ? 0xFF1E1A16 : 0xFF28231E);
                    g.fill(rx, ry, rx + this.cellPx, ry + this.cellPx, bg);

                    int col = this.canvas.getPixel(px, py);
                    if ((col >>> 24) != 0) {
                        g.fill(rx, ry, rx + this.cellPx, ry + this.cellPx, col);
                    }
                }
            }

            // 预览悬停 / 形状拖曳虚影
            renderCanvasGhostPreview(g);

            if (this.showGrid && this.cellPx >= 6) {
                for (int i = 0; i <= sz; i++) {
                    int gx = this.gridX + i * this.cellPx;
                    int gy = this.gridY + i * this.cellPx;
                    g.fill(gx, this.gridY, gx + 1, this.gridY + this.gridSide, 0x20FFFFFF);
                    g.fill(this.gridX, gy, this.gridX + this.gridSide, gy + 1, 0x20FFFFFF);
                }
            }

            // 中心准星十字参考轴线
            int cx0 = this.gridX + c * this.cellPx;
            int cy0 = this.gridY + c * this.cellPx;
            g.fill(cx0, this.gridY, cx0 + 1, this.gridY + this.gridSide, 0x55D9A441);
            g.fill(cx0 + this.cellPx - 1, this.gridY, cx0 + this.cellPx, this.gridY + this.gridSide, 0x55D9A441);
            g.fill(this.gridX, cy0, this.gridX + this.gridSide, cy0 + 1, 0x55D9A441);
            g.fill(this.gridX, cy0 + this.cellPx - 1, this.gridX + this.gridSide, cy0 + this.cellPx, 0x55D9A441);

            g.renderOutline(this.gridX - 1, this.gridY - 1, this.gridSide + 2, this.gridSide + 2, SRETheme.BORDER);
            String canvasHint = tr("screen.starrailexpress.crosshair.canvas_hint");
            g.drawString(this.font, canvasHint,
                    this.centerX + (this.centerW - this.font.width(canvasHint)) / 2,
                    this.bottomY - 13, SRETheme.MUTED, false);
        } else {
            g.drawString(this.font, tr("screen.starrailexpress.crosshair.zoom_preview"), headX, headY + 2, SRETheme.TEXT, false);
            int boxSide = Math.min(this.centerW - 20, this.bodyH - 42);
            int bx = this.centerX + (this.centerW - boxSide) / 2;
            int by = this.topY + 24;
            drawPreviewSurface(g, bx, by, boxSide, boxSide);
            int mcx = bx + boxSide / 2;
            int mcy = by + boxSide / 2;
            var pose = g.pose();
            pose.pushPose();
            pose.translate(mcx, mcy, 0.0F);
            pose.scale(3.0F, 3.0F, 1.0F);
            CrosshairRenderer.renderReticleAt(
                    g, 0, 0, this.config, null,
                    currentPreviewTargetKind(),
                    this.config.sprintFade ? this.previewState.getSprintAlphaFactor() : 1.0f,
                    this.previewState.getExpand(),
                    this.previewState.getTargetWeight(),
                    this.previewState.getHitFlash(),
                    this.previewState.getKillFlash());
            pose.popPose();
            g.renderOutline(bx - 1, by - 1, boxSide + 2, boxSide + 2, SRETheme.BORDER);
            String hint = tr("screen.starrailexpress.crosshair.offset_coord", this.config.offsetX, this.config.offsetY);
            g.drawString(this.font, hint, this.centerX + (this.centerW - this.font.width(hint)) / 2,
                    this.bottomY - 13, SRETheme.MUTED, false);
        }
    }

    private void renderCanvasGhostPreview(GuiGraphics g) {
        int cSize = this.canvas.getSize();
        if (this.dragTarget == DragTarget.CANVAS_SHAPE && this.shapeStartCellX >= 0 && this.hoverCellX >= 0) {
            List<long[]> pts = this.canvas.computeShapePreview(
                    this.activeTool, this.shapeStartCellX, this.shapeStartCellY,
                    this.hoverCellX, this.hoverCellY, this.symmetry);
            int ghostCol = (0x88 << 24) | (this.activeBrushArgb & 0x00FFFFFF);
            for (long[] pt : pts) {
                int rx = this.gridX + (int) pt[0] * this.cellPx;
                int ry = this.gridY + (int) pt[1] * this.cellPx;
                g.fill(rx, ry, rx + this.cellPx, ry + this.cellPx, ghostCol);
            }
            return;
        }
        if (this.hoverCellX >= 0 && this.hoverCellX < cSize && this.hoverCellY >= 0 && this.hoverCellY < cSize) {
            List<long[]> pts = this.canvas.computeShapePreview(
                    Tool.PENCIL, this.hoverCellX, this.hoverCellY,
                    this.hoverCellX, this.hoverCellY, this.symmetry);
            int hoverBorder = this.activeTool == Tool.ERASER ? 0xCCFF6B6B : 0xCCFFF0C0;
            for (long[] pt : pts) {
                int rx = this.gridX + (int) pt[0] * this.cellPx;
                int ry = this.gridY + (int) pt[1] * this.cellPx;
                g.renderOutline(rx, ry, this.cellPx, this.cellPx, hoverBorder);
            }
        }
    }

    private void renderRightPanel(GuiGraphics g, int mouseX, int mouseY) {
        UiSurface.panel(g, this.rightX, this.topY, this.rightW, this.bodyH);
        int x = this.rightX + 6;
        int y = this.topY + 6;
        int w = this.rightW - 12;

        // 1. 1:1 实时预览区
        String bgName = switch (this.previewBgMode) {
            case 0 -> (this.minecraft != null && this.minecraft.level != null)
                    ? tr("screen.starrailexpress.crosshair.bg_world")
                    : tr("screen.starrailexpress.crosshair.bg_dark");
            case 1 -> tr("screen.starrailexpress.crosshair.bg_day");
            default -> tr("screen.starrailexpress.crosshair.bg_checker");
        };
        drawChip(g, x, y, 32, 12, bgName, false, mouseX, mouseY, () -> this.previewBgMode = (this.previewBgMode + 1) % 3);
        int tx = x + 35;
        int tw = (w - 39) / 3;
        drawChip(g, tx, y, tw, 12, tr("screen.starrailexpress.crosshair.hitmarker_test"), false, mouseX, mouseY, () -> this.previewState.triggerHit(false, System.nanoTime()));
        drawChip(g, tx + tw + 2, y, tw, 12, tr("screen.starrailexpress.crosshair.kill_test"), false, mouseX, mouseY, () -> this.previewState.triggerHit(true, System.nanoTime()));
        String targetLabel = switch (this.previewTargetKindIdx) {
            case 1 -> tr("screen.starrailexpress.crosshair.target_interact");
            case 2 -> tr("screen.starrailexpress.crosshair.target_combat");
            default -> tr("screen.starrailexpress.crosshair.target_none");
        };
        drawChip(g, tx + (tw + 2) * 2, y, tw, 12, targetLabel, this.previewTargetKindIdx != 0, mouseX, mouseY,
                () -> this.previewTargetKindIdx = (this.previewTargetKindIdx + 1) % 3);

        drawPreviewSurface(g, this.previewBoxX, this.previewBoxY, this.previewBoxW, this.previewBoxH);
        CrosshairRenderer.renderReticleAt(
                g,
                this.previewBoxX + this.previewBoxW / 2,
                this.previewBoxY + this.previewBoxH / 2,
                this.config,
                this.canvas,
                currentPreviewTargetKind(),
                this.config.sprintFade ? this.previewState.getSprintAlphaFactor() : 1.0f,
                this.previewState.getExpand(),
                this.previewState.getTargetWeight(),
                this.previewState.getHitFlash(),
                this.previewState.getKillFlash());
        g.renderOutline(this.previewBoxX - 1, this.previewBoxY - 1, this.previewBoxW + 2, this.previewBoxH + 2, SRETheme.BORDER);

        // 2. 参数模式色槽标签
        if (this.config.mode == CrosshairMode.PARAMETRIC) {
            int cy = this.previewBoxY + this.previewBoxH + 5;
            int cw = (w - 4) / 3;
            drawChip(g, x, cy, cw, 13, tr("screen.starrailexpress.crosshair.color_primary"), this.colorChannelTarget == 0, mouseX, mouseY, () -> selectColorChannel(0));
            drawChip(g, x + cw + 2, cy, cw, 13, tr("screen.starrailexpress.crosshair.target_interact"), this.colorChannelTarget == 1, mouseX, mouseY, () -> selectColorChannel(1));
            drawChip(g, x + (cw + 2) * 2, cy, cw, 13, tr("screen.starrailexpress.crosshair.target_combat"), this.colorChannelTarget == 2, mouseX, mouseY, () -> selectColorChannel(2));
        }

        // 3. HSVA 拾色器 + 预设色板
        renderHsvPicker(g);
        int hexY = this.alphaY + this.alphaH + 6;
        g.fill(x, hexY, x + 18, hexY + 14, this.activeBrushArgb);
        g.renderOutline(x - 1, hexY - 1, 20, 16, SRETheme.BORDER);

        int palY = hexY + 18;
        int cellW = Math.max(8, (w - 11) / 12);
        for (int i = 0; i < PRESET_PALETTE.length; i++) {
            int px = x + i * (cellW + 1);
            int col = PRESET_PALETTE[i];
            g.fill(px, palY, px + cellW, palY + 9, col);
            if (col == this.activeBrushArgb) {
                g.renderOutline(px - 1, palY - 1, cellW + 2, 11, SRETheme.BRASS_BRIGHT);
            }
            this.clickTargets.add(new HitRect(px, palY, cellW, 9, () -> {
                setColorFromArgb(col, true);
                applyPickedColorToConfig();
            }));
        }

        int botY = palY + 13;
        botY = drawScaleSliderRow(g, x, botY, w, mouseX, mouseY);
        int togW = (w - 3) / 2;
        drawChip(g, x, botY, togW, 13, tr("screen.starrailexpress.crosshair.auto_outline"), this.config.pixelAutoOutline, mouseX, mouseY, () -> {
            this.config.pixelAutoOutline = !this.config.pixelAutoOutline;
            saveConfig();
        });
        drawChip(g, x + togW + 3, botY, togW, 13, tr("screen.starrailexpress.crosshair.dynamic_expand"), this.config.dynamicExpand, mouseX, mouseY, () -> {
            this.config.dynamicExpand = !this.config.dynamicExpand;
            saveConfig();
        });
        botY += 15;
        drawChip(g, x, botY, togW, 13, tr("screen.starrailexpress.crosshair.sprint_fade"), this.config.sprintFade, mouseX, mouseY, () -> {
            this.config.sprintFade = !this.config.sprintFade;
            saveConfig();
        });
        drawChip(g, x + togW + 3, botY, togW, 13, tr("screen.starrailexpress.crosshair.hit_x"), this.config.showHitmarker, mouseX, mouseY, () -> {
            this.config.showHitmarker = !this.config.showHitmarker;
            saveConfig();
        });
        botY += 15;
        drawChip(g, x, botY, togW, 13, tr("screen.starrailexpress.crosshair.attack_indicator"), this.config.showAttackIndicator, mouseX, mouseY, () -> {
            this.config.showAttackIndicator = !this.config.showAttackIndicator;
            saveConfig();
        });
        drawChip(g, x + togW + 3, botY, togW, 13, tr("screen.starrailexpress.crosshair.target_tint"), this.config.dynamicColorTint, mouseX, mouseY, () -> {
            this.config.dynamicColorTint = !this.config.dynamicColorTint;
            saveConfig();
        });
    }

    private void renderHsvPicker(GuiGraphics g) {
        int step = 3;
        for (int py = 0; py < this.svH; py += step) {
            float v = 1.0f - (py / (float) Math.max(1, this.svH - 1));
            int bh = Math.min(step, this.svH - py);
            for (int px = 0; px < this.svW; px += step) {
                float s = px / (float) Math.max(1, this.svW - 1);
                int bw = Math.min(step, this.svW - px);
                g.fill(this.svX + px, this.svY + py, this.svX + px + bw, this.svY + py + bh,
                        hsvToRgb(this.hue, s, v) | 0xFF000000);
            }
        }
        g.renderOutline(this.svX - 1, this.svY - 1, this.svW + 2, this.svH + 2, SRETheme.BORDER);
        int curX = this.svX + Math.round(this.sat * (this.svW - 1));
        int curY = this.svY + Math.round((1.0f - this.val) * (this.svH - 1));
        g.renderOutline(curX - 2, curY - 2, 5, 5, 0xFFFFFFFF);

        for (int py = 0; py < this.hueH; py += 2) {
            float h = py / (float) Math.max(1, this.hueH - 1);
            int bh = Math.min(2, this.hueH - py);
            g.fill(this.hueX, this.hueY + py, this.hueX + this.hueW, this.hueY + py + bh,
                    hsvToRgb(h, 1.0f, 1.0f) | 0xFF000000);
        }
        g.renderOutline(this.hueX - 1, this.hueY - 1, this.hueW + 2, this.hueH + 2, SRETheme.BORDER);
        int hy = this.hueY + Math.round(this.hue * (this.hueH - 1));
        g.fill(this.hueX - 1, hy, this.hueX + this.hueW + 1, hy + 1, 0xFFFFFFFF);

        int baseRgb = hsvToRgb(this.hue, this.sat, this.val) & 0x00FFFFFF;
        for (int px = 0; px < this.alphaW; px += 2) {
            float a = px / (float) Math.max(1, this.alphaW - 1);
            int bw = Math.min(2, this.alphaW - px);
            int checker = ((px / 4) & 1) == 0 ? 0xFF33302B : 0xFF555048;
            g.fill(this.alphaX + px, this.alphaY, this.alphaX + px + bw, this.alphaY + this.alphaH, checker);
            g.fill(this.alphaX + px, this.alphaY, this.alphaX + px + bw, this.alphaY + this.alphaH,
                    (Math.round(a * 255.0f) << 24) | baseRgb);
        }
        g.renderOutline(this.alphaX - 1, this.alphaY - 1, this.alphaW + 2, this.alphaH + 2, SRETheme.BORDER);
        int ax = this.alphaX + Math.round(this.alpha * (this.alphaW - 1));
        g.fill(ax, this.alphaY - 1, ax + 1, this.alphaY + this.alphaH + 1, 0xFFFFFFFF);
    }

    private void drawPreviewSurface(GuiGraphics g, int x, int y, int w, int h) {
        if (this.previewBgMode == 0) {
            int col = (this.minecraft != null && this.minecraft.level != null) ? 0x26080A10 : 0xFF16181E;
            g.fill(x, y, x + w, y + h, col);
        } else if (this.previewBgMode == 1) {
            g.fill(x, y, x + w, y + h, 0xFFDDD8CE);
        } else {
            int step = 8;
            for (int py = 0; py < h; py += step) {
                for (int px = 0; px < w; px += step) {
                    int c = (((px / step) + (py / step)) & 1) == 0 ? 0xFF28241F : 0xFF423C34;
                    g.fill(x + px, y + py, Math.min(x + w, x + px + step), Math.min(y + h, y + py + step), c);
                }
            }
        }
    }

    private int drawSliderRow(GuiGraphics g, int x, int y, int w, String label, int value, int min, int max,
            ActiveSlider sliderType, int mouseX, int mouseY) {
        String txt = label + ": " + value;
        g.drawString(this.font, txt, x, y, SRETheme.TEXT, false);
        int barY = y + 10;
        float t = (value - min) / (float) Math.max(1, max - min);
        drawSliderTrack(g, x, barY, w, t, sliderType, min, max);
        return y + 18;
    }

    private int drawScaleSliderRow(GuiGraphics g, int x, int y, int w, int mouseX, int mouseY) {
        String txt = tr("screen.starrailexpress.crosshair.scale", this.config.scale);
        g.drawString(this.font, txt, x, y, SRETheme.TEXT, false);
        int barY = y + 10;
        float t = (this.config.scale - 0.5f) / 2.5f;
        drawSliderTrack(g, x, barY, w, t, ActiveSlider.SCALE, 50, 300);
        return y + 18;
    }

    private void drawSliderTrack(GuiGraphics g, int x, int y, int w, float t, ActiveSlider type, int min, int max) {
        t = Mth.clamp(t, 0.0f, 1.0f);
        g.fill(x, y, x + w, y + 5, 0xFF14110D);
        int fillW = Math.round(t * w);
        if (fillW > 0) {
            g.fill(x, y, x + fillW, y + 5, SRETheme.GOLD);
        }
        g.renderOutline(x, y, w, 5, SRETheme.BORDER);
        int knobX = Mth.clamp(x + fillW - 2, x, x + w - 4);
        g.fill(knobX, y - 1, knobX + 4, y + 6, SRETheme.BRASS_BRIGHT);
        this.sliderBounds.add(new int[] { x, y - 3, w, 11, type.ordinal(), min, max });
    }

    private void drawChip(GuiGraphics g, int x, int y, int w, int h, String label, boolean selected,
            int mouseX, int mouseY, Runnable onClick) {
        boolean hovered = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        int fill = selected ? SRETheme.SELECTED_TOP : (hovered ? SRETheme.CARD_BG_HOVER : SRETheme.CARD_BG);
        int border = selected ? SRETheme.BRASS_BRIGHT : (hovered ? SRETheme.BRASS : SRETheme.CARD_BORDER);
        UiSurface.card(g, x, y, w, h, fill, border, UiSurface.RADIUS_CHIP);
        int tw = this.font.width(label);
        int tx = x + Math.max(2, (w - tw) / 2);
        int ty = y + (h - 8) / 2;
        int txtCol = selected ? SRETheme.BRASS_BRIGHT : (hovered ? SRETheme.BODY : SRETheme.TEXT);
        g.drawString(this.font, label, tx, ty, txtCol, false);
        this.clickTargets.add(new HitRect(x, y, w, h, onClick));
    }

    private void drawActionChip(GuiGraphics g, int x, int y, int w, int h, String label, int accentColor,
            int mouseX, int mouseY, Runnable onClick) {
        boolean hovered = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        int fill = hovered ? SRETheme.CARD_BG_HOVER : SRETheme.CARD_BG;
        int border = hovered ? accentColor : SRETheme.BORDER;
        UiSurface.card(g, x, y, w, h, fill, border, UiSurface.RADIUS_CHIP);
        int tw = this.font.width(label);
        g.drawString(this.font, label, x + (w - tw) / 2, y + (h - 8) / 2, accentColor, false);
        this.clickTargets.add(new HitRect(x, y, w, h, onClick));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (this.hexInput != null && this.hexInput.mouseClicked(mouseX, mouseY, button)) {
            this.setFocused(this.hexInput);
            return true;
        }
        if (this.hexInput != null) {
            this.hexInput.setFocused(false);
        }

        if (button == 0) {
            for (int i = this.clickTargets.size() - 1; i >= 0; i--) {
                HitRect target = this.clickTargets.get(i);
                if (target.contains(mouseX, mouseY)) {
                    target.onClick().run();
                    return true;
                }
            }
            for (int[] sb : this.sliderBounds) {
                if (mouseX >= sb[0] && mouseX < sb[0] + sb[2] && mouseY >= sb[1] && mouseY < sb[1] + sb[3]) {
                    this.dragTarget = DragTarget.SLIDER;
                    this.activeSlider = ActiveSlider.values()[sb[4]];
                    applySliderDrag(mouseX, sb);
                    return true;
                }
            }
            if (isInside(mouseX, mouseY, this.svX, this.svY, this.svW, this.svH)) {
                this.dragTarget = DragTarget.SV_BOX;
                updateSvFromMouse(mouseX, mouseY);
                return true;
            }
            if (isInside(mouseX, mouseY, this.hueX, this.hueY, this.hueW, this.hueH)) {
                this.dragTarget = DragTarget.HUE_BAR;
                updateHueFromMouse(mouseY);
                return true;
            }
            if (isInside(mouseX, mouseY, this.alphaX, this.alphaY, this.alphaW, this.alphaH)) {
                this.dragTarget = DragTarget.ALPHA_BAR;
                updateAlphaFromMouse(mouseX);
                return true;
            }
        }

        if ((this.config.mode == CrosshairMode.PIXEL_CANVAS || this.config.mode == CrosshairMode.HYBRID)
                && isInside(mouseX, mouseY, this.gridX, this.gridY, this.gridSide, this.gridSide)) {
            int cx = toCellX(mouseX);
            int cy = toCellY(mouseY);
            if (button == 2 || (button == 0 && hasAltDown()) || (button == 0 && this.activeTool == Tool.EYEDROPPER)) {
                int picked = this.canvas.getPixel(cx, cy);
                if ((picked >>> 24) != 0) {
                    setColorFromArgb(picked, true);
                    setStatus(tr("screen.starrailexpress.crosshair.color_picked"), SRETheme.BRASS_BRIGHT);
                }
                return true;
            }
            if (button == 1) {
                this.canvas.pushUndoSnapshot();
                this.strokeSnapshotPushed = true;
                this.dragTarget = DragTarget.CANVAS_ERASE;
                this.strokeLastCellX = cx;
                this.strokeLastCellY = cy;
                this.canvas.plotWithSymmetry(cx, cy, 0, this.symmetry);
                return true;
            }
            if (button == 0) {
                if (this.activeTool == Tool.FILL) {
                    this.canvas.pushUndoSnapshot();
                    if (this.canvas.floodFill(cx, cy, this.activeBrushArgb)) {
                        syncCanvasToProfile();
                    }
                    return true;
                }
                if (this.activeTool == Tool.LINE || this.activeTool == Tool.RECT || this.activeTool == Tool.CIRCLE) {
                    this.dragTarget = DragTarget.CANVAS_SHAPE;
                    this.shapeStartCellX = cx;
                    this.shapeStartCellY = cy;
                    return true;
                }
                this.canvas.pushUndoSnapshot();
                this.strokeSnapshotPushed = true;
                this.dragTarget = this.activeTool == Tool.ERASER ? DragTarget.CANVAS_ERASE : DragTarget.CANVAS_STROKE;
                this.strokeLastCellX = cx;
                this.strokeLastCellY = cy;
                int paintCol = this.activeTool == Tool.ERASER ? 0 : this.activeBrushArgb;
                this.canvas.plotWithSymmetry(cx, cy, paintCol, this.symmetry);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        updateHoverCell(mouseX, mouseY);
        switch (this.dragTarget) {
            case SV_BOX -> {
                updateSvFromMouse(mouseX, mouseY);
                return true;
            }
            case HUE_BAR -> {
                updateHueFromMouse(mouseY);
                return true;
            }
            case ALPHA_BAR -> {
                updateAlphaFromMouse(mouseX);
                return true;
            }
            case SLIDER -> {
                for (int[] sb : this.sliderBounds) {
                    if (this.activeSlider != null && sb[4] == this.activeSlider.ordinal()) {
                        applySliderDrag(mouseX, sb);
                        break;
                    }
                }
                return true;
            }
            case CANVAS_STROKE, CANVAS_ERASE -> {
                if (isInside(mouseX, mouseY, this.gridX, this.gridY, this.gridSide, this.gridSide)) {
                    int cx = toCellX(mouseX);
                    int cy = toCellY(mouseY);
                    int col = this.dragTarget == DragTarget.CANVAS_ERASE ? 0 : this.activeBrushArgb;
                    if (this.strokeLastCellX >= 0) {
                        this.canvas.strokeLine(this.strokeLastCellX, this.strokeLastCellY, cx, cy, col, this.symmetry);
                    } else {
                        this.canvas.plotWithSymmetry(cx, cy, col, this.symmetry);
                    }
                    this.strokeLastCellX = cx;
                    this.strokeLastCellY = cy;
                }
                return true;
            }
            case CANVAS_SHAPE -> {
                return true;
            }
            case NONE -> {
            }
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (this.dragTarget == DragTarget.CANVAS_SHAPE && this.shapeStartCellX >= 0) {
            int endX = Mth.clamp(toCellX(mouseX), 0, this.canvas.getSize() - 1);
            int endY = Mth.clamp(toCellY(mouseY), 0, this.canvas.getSize() - 1);
            this.canvas.pushUndoSnapshot();
            switch (this.activeTool) {
                case LINE -> this.canvas.strokeLine(this.shapeStartCellX, this.shapeStartCellY, endX, endY,
                        this.activeBrushArgb, this.symmetry);
                case RECT -> this.canvas.drawRectOutline(this.shapeStartCellX, this.shapeStartCellY, endX, endY,
                        this.activeBrushArgb, this.symmetry);
                case CIRCLE -> this.canvas.drawCircleOutline(this.shapeStartCellX, this.shapeStartCellY, endX, endY,
                        this.activeBrushArgb, this.symmetry);
                default -> {
                }
            }
            syncCanvasToProfile();
        } else if (this.strokeSnapshotPushed) {
            syncCanvasToProfile();
        }

        if (this.dragTarget == DragTarget.SLIDER || this.dragTarget == DragTarget.SV_BOX
                || this.dragTarget == DragTarget.HUE_BAR || this.dragTarget == DragTarget.ALPHA_BAR) {
            applyPickedColorToConfig();
            saveConfig();
        }

        this.dragTarget = DragTarget.NONE;
        this.activeSlider = null;
        this.strokeLastCellX = -1;
        this.strokeLastCellY = -1;
        this.shapeStartCellX = -1;
        this.shapeStartCellY = -1;
        this.strokeSnapshotPushed = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        boolean hexFocused = this.hexInput != null && this.hexInput.isFocused();
        if (!hexFocused) {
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
                case GLFW.GLFW_KEY_B -> { this.activeTool = Tool.PENCIL; return true; }
                case GLFW.GLFW_KEY_E -> { this.activeTool = Tool.ERASER; return true; }
                case GLFW.GLFW_KEY_L -> { this.activeTool = Tool.LINE; return true; }
                case GLFW.GLFW_KEY_R -> { this.activeTool = Tool.RECT; return true; }
                case GLFW.GLFW_KEY_C -> { this.activeTool = Tool.CIRCLE; return true; }
                case GLFW.GLFW_KEY_G -> { this.activeTool = Tool.FILL; return true; }
                case GLFW.GLFW_KEY_I -> { this.activeTool = Tool.EYEDROPPER; return true; }
                case GLFW.GLFW_KEY_LEFT -> { nudgeCanvas(-1, 0); return true; }
                case GLFW.GLFW_KEY_RIGHT -> { nudgeCanvas(1, 0); return true; }
                case GLFW.GLFW_KEY_UP -> { nudgeCanvas(0, -1); return true; }
                case GLFW.GLFW_KEY_DOWN -> { nudgeCanvas(0, 1); return true; }
                default -> {
                }
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        syncCanvasToProfile();
        saveConfig();
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }

    @Override
    public void removed() {
        super.removed();
        syncCanvasToProfile();
        saveConfig();
    }

    private void switchProfileSlot(int slotIdx) {
        if (slotIdx == this.config.activeProfileIndex) {
            return;
        }
        syncCanvasToProfile();
        this.config.activeProfileIndex = slotIdx;
        CrosshairCanvasProfile profile = this.config.activeProfile();
        this.canvas.loadRaw(profile.size, CrosshairShareCodec.decodePixels(profile.encodedPixels, profile.size), true);
        if (this.config.mode != CrosshairMode.PIXEL_CANVAS && this.config.mode != CrosshairMode.HYBRID) {
            this.config.mode = CrosshairMode.PIXEL_CANVAS;
        }
        computeLayout();
        saveConfig();
    }

    private void performUndo() {
        if (this.canvas.undo()) {
            computeLayout();
            syncCanvasToProfile();
        }
    }

    private void performRedo() {
        if (this.canvas.redo()) {
            computeLayout();
            syncCanvasToProfile();
        }
    }

    private void nudgeCanvas(int dx, int dy) {
        if (this.config.mode != CrosshairMode.PIXEL_CANVAS && this.config.mode != CrosshairMode.HYBRID) {
            return;
        }
        this.canvas.pushUndoSnapshot();
        this.canvas.shift(dx, dy);
        syncCanvasToProfile();
    }

    private void exportShareCode() {
        syncCanvasToProfile();
        CrosshairCanvasProfile prof = this.config.activeProfile();
        String code = CrosshairShareCodec.encodeShareCode(
                prof.name, this.canvas.getSize(), this.canvas.rawPixels(),
                this.config.pixelAutoOutline, this.config.scale);
        if (this.minecraft != null && !code.isEmpty()) {
            this.minecraft.keyboardHandler.setClipboard(code);
            setStatus(tr("screen.starrailexpress.crosshair.code_copied"), SRETheme.GREEN);
        }
    }

    private void importShareCode() {
        if (this.minecraft == null) {
            return;
        }
        String clip = this.minecraft.keyboardHandler.getClipboard();
        Optional<DecodedShare> decoded = CrosshairShareCodec.decodeShareCode(clip);
        if (decoded.isEmpty()) {
            setStatus(tr("screen.starrailexpress.crosshair.code_invalid"), SRETheme.RED);
            return;
        }
        DecodedShare share = decoded.get();
        this.canvas.pushUndoSnapshot();
        this.canvas.loadRaw(share.size(), share.pixels(), false);
        this.config.activeProfile().name = share.name();
        this.config.pixelAutoOutline = share.autoOutline();
        this.config.scale = share.scale();
        if (this.config.mode == CrosshairMode.DYNAMIC_DEFAULT || this.config.mode == CrosshairMode.PARAMETRIC) {
            this.config.mode = CrosshairMode.PIXEL_CANVAS;
        }
        computeLayout();
        syncCanvasToProfile();
        saveConfig();
        setStatus(tr("screen.starrailexpress.crosshair.imported", share.name()), SRETheme.GREEN);
    }

    private void resetCurrentConfig() {
        this.config.resetToDefaults();
        CrosshairCanvasProfile prof = this.config.activeProfile();
        this.canvas.loadRaw(prof.size, CrosshairShareCodec.decodePixels(prof.encodedPixels, prof.size), true);
        setColorFromArgb(this.config.primaryColor, true);
        computeLayout();
        saveConfig();
        setStatus(tr("screen.starrailexpress.crosshair.restored_default"), SRETheme.BRASS_BRIGHT);
    }

    private void syncCanvasToProfile() {
        CrosshairCanvasProfile prof = this.config.activeProfile();
        prof.size = this.canvas.getSize();
        prof.encodedPixels = CrosshairShareCodec.encodePixels(this.canvas.getSize(), this.canvas.rawPixels());
    }

    private void saveConfig() {
        try {
            SREClientConfig.instance().save();
        } catch (Throwable ignored) {
        }
    }

    private void applySliderDrag(double mouseX, int[] sb) {
        float t = Mth.clamp((float) ((mouseX - sb[0]) / Math.max(1, sb[2])), 0.0f, 1.0f);
        ActiveSlider slider = ActiveSlider.values()[sb[4]];
        switch (slider) {
            case SCALE -> this.config.scale = 0.5f + Math.round(t * 25.0f) * 0.1f;
            case PARAM_DOT -> {
                int v = Math.round(t * 6.0f);
                this.config.centerDot = v > 0;
                this.config.dotSize = Math.max(1, v);
            }
            case PARAM_LEN -> this.config.armLength = 1 + Math.round(t * 19.0f);
            case PARAM_THICK -> this.config.armThickness = 1 + Math.round(t * 5.0f);
            case PARAM_GAP -> this.config.centerGap = Math.round(t * 16.0f);
            case PARAM_OUTLINE_ALPHA -> {
                int v = Math.round(t * 255.0f);
                this.config.outline = v > 0;
                this.config.outlineAlpha = v;
            }
            case OFFSET_X -> this.config.offsetX = Math.round(-32.0f + t * 64.0f);
            case OFFSET_Y -> this.config.offsetY = Math.round(-32.0f + t * 64.0f);
        }
    }

    private void updateSvFromMouse(double mouseX, double mouseY) {
        this.sat = Mth.clamp((float) ((mouseX - this.svX) / Math.max(1, this.svW - 1)), 0.0f, 1.0f);
        this.val = 1.0f - Mth.clamp((float) ((mouseY - this.svY) / Math.max(1, this.svH - 1)), 0.0f, 1.0f);
        recomputeBrushFromHsv(true);
        applyPickedColorToConfig();
    }

    private void updateHueFromMouse(double mouseY) {
        this.hue = Mth.clamp((float) ((mouseY - this.hueY) / Math.max(1, this.hueH - 1)), 0.0f, 1.0f);
        recomputeBrushFromHsv(true);
        applyPickedColorToConfig();
    }

    private void updateAlphaFromMouse(double mouseX) {
        this.alpha = Mth.clamp((float) ((mouseX - this.alphaX) / Math.max(1, this.alphaW - 1)), 0.0f, 1.0f);
        recomputeBrushFromHsv(true);
        applyPickedColorToConfig();
    }

    private void recomputeBrushFromHsv(boolean updateHex) {
        int rgb = hsvToRgb(this.hue, this.sat, this.val) & 0x00FFFFFF;
        int a = Mth.clamp(Math.round(this.alpha * 255.0f), 0, 255);
        this.activeBrushArgb = (a << 24) | rgb;
        if (updateHex) {
            updateHexBoxText();
        }
    }

    private void setColorFromArgb(int argb, boolean updateHex) {
        this.activeBrushArgb = argb;
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        float[] hsv = rgbToHsv(r, g, b);
        this.hue = hsv[0];
        this.sat = hsv[1];
        this.val = hsv[2];
        this.alpha = a / 255.0f;
        if (updateHex) {
            updateHexBoxText();
        }
    }

    private void updateHexBoxText() {
        if (this.hexInput == null) {
            return;
        }
        this.updatingHexInternally = true;
        this.hexInput.setValue(String.format("#%08X", this.activeBrushArgb));
        this.updatingHexInternally = false;
    }

    private void onHexTyped(String text) {
        if (this.updatingHexInternally || text == null) {
            return;
        }
        String raw = text.startsWith("#") ? text.substring(1) : text;
        if (raw.length() == 6 || raw.length() == 8) {
            try {
                long parsed = Long.parseLong(raw, 16);
                int argb = raw.length() == 6 ? (0xFF000000 | (int) parsed) : (int) parsed;
                setColorFromArgb(argb, false);
                applyPickedColorToConfig();
                saveConfig();
            } catch (NumberFormatException ignored) {
            }
        }
    }

    private void selectColorChannel(int idx) {
        this.colorChannelTarget = idx;
        setColorFromArgb(getParametricColorChannel(), true);
    }

    private int getParametricColorChannel() {
        return switch (this.colorChannelTarget) {
            case 1 -> this.config.interactColor;
            case 2 -> this.config.combatColor;
            default -> this.config.primaryColor;
        };
    }

    private void applyPickedColorToConfig() {
        if (this.config.mode == CrosshairMode.PARAMETRIC) {
            switch (this.colorChannelTarget) {
                case 1 -> this.config.interactColor = this.activeBrushArgb;
                case 2 -> this.config.combatColor = this.activeBrushArgb;
                default -> this.config.primaryColor = this.activeBrushArgb;
            }
        } else if (this.config.mode == CrosshairMode.DYNAMIC_DEFAULT) {
            this.config.primaryColor = this.activeBrushArgb;
        }
    }

    private void updateHoverCell(double mouseX, double mouseY) {
        if (isInside(mouseX, mouseY, this.gridX, this.gridY, this.gridSide, this.gridSide)) {
            this.hoverCellX = toCellX(mouseX);
            this.hoverCellY = toCellY(mouseY);
        } else {
            this.hoverCellX = -1;
            this.hoverCellY = -1;
        }
    }

    private void updatePreviewState() {
        long now = System.nanoTime();
        float dt = this.lastPreviewNanos == 0L
                ? 0.016f
                : Mth.clamp((now - this.lastPreviewNanos) / 1_000_000_000.0f, 0.0f, 0.05f);
        this.lastPreviewNanos = now;
        this.previewState.update(dt, currentPreviewTargetKind(), false, now);
    }

    private TargetKind currentPreviewTargetKind() {
        return switch (this.previewTargetKindIdx) {
            case 1 -> TargetKind.INTERACTABLE;
            case 2 -> TargetKind.COMBAT;
            default -> TargetKind.NONE;
        };
    }

    private int toCellX(double mouseX) {
        return Mth.clamp((int) ((mouseX - this.gridX) / Math.max(1, this.cellPx)), 0, this.canvas.getSize() - 1);
    }

    private int toCellY(double mouseY) {
        return Mth.clamp((int) ((mouseY - this.gridY) / Math.max(1, this.cellPx)), 0, this.canvas.getSize() - 1);
    }

    private void setStatus(String msg, int color) {
        this.statusText = msg;
        this.statusColor = color;
        this.statusExpireMs = Util.getMillis() + 3000L;
    }

    private static boolean isInside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private static int hsvToRgb(float h, float s, float v) {
        float h6 = (h - (float) Math.floor(h)) * 6.0f;
        int sector = (int) Math.floor(h6) % 6;
        float f = h6 - (float) Math.floor(h6);
        float p = v * (1.0f - s);
        float q = v * (1.0f - f * s);
        float t = v * (1.0f - (1.0f - f) * s);
        float r;
        float g;
        float b;
        switch (sector) {
            case 0 -> { r = v; g = t; b = p; }
            case 1 -> { r = q; g = v; b = p; }
            case 2 -> { r = p; g = v; b = t; }
            case 3 -> { r = p; g = q; b = v; }
            case 4 -> { r = t; g = p; b = v; }
            default -> { r = v; g = p; b = q; }
        }
        return (Mth.clamp(Math.round(r * 255.0f), 0, 255) << 16)
                | (Mth.clamp(Math.round(g * 255.0f), 0, 255) << 8)
                | Mth.clamp(Math.round(b * 255.0f), 0, 255);
    }

    private static float[] rgbToHsv(int r, int g, int b) {
        float rf = r / 255.0f;
        float gf = g / 255.0f;
        float bf = b / 255.0f;
        float max = Math.max(rf, Math.max(gf, bf));
        float min = Math.min(rf, Math.min(gf, bf));
        float delta = max - min;
        float h = 0.0f;
        if (delta > 1e-5f) {
            if (max == rf) {
                h = ((gf - bf) / delta) % 6.0f;
            } else if (max == gf) {
                h = ((bf - rf) / delta) + 2.0f;
            } else {
                h = ((rf - gf) / delta) + 4.0f;
            }
            h /= 6.0f;
            if (h < 0.0f) {
                h += 1.0f;
            }
        }
        float s = max <= 1e-5f ? 0.0f : delta / max;
        return new float[] { h, s, max };
    }
}
