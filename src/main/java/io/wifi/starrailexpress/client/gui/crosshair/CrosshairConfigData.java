package io.wifi.starrailexpress.client.gui.crosshair;

import java.util.ArrayList;
import java.util.List;

/**
 * 客户端自定义准星配置与多槽位像素画板持久化模型（Gson 安全序列化，无 MC 运行时依赖）。
 */
public final class CrosshairConfigData {
    public static final int PROFILE_COUNT = 8;

    public enum CrosshairMode {
        DYNAMIC_DEFAULT("gui.crosshair.mode.dynamic"),
        PARAMETRIC("gui.crosshair.mode.parametric"),
        PIXEL_CANVAS("gui.crosshair.mode.freehand"),
        HYBRID("gui.crosshair.mode.hybrid");

        private final String translationKey;

        CrosshairMode(String translationKey) {
            this.translationKey = translationKey;
        }

        public String displayName() {
            return CrosshairI18n.get(this.translationKey);
        }
    }

    public enum ParametricShape {
        DOT_ONLY("gui.crosshair.shape.dot_only"),
        TACTICAL_CROSS("gui.crosshair.shape.tactical_cross"),
        T_CROSS("gui.crosshair.shape.t_cross"),
        DIAGONAL_X("gui.crosshair.shape.diagonal_x"),
        HOLLOW_BOX("gui.crosshair.shape.hollow_box"),
        CIRCLE_RING("gui.crosshair.shape.circle_ring"),
        BRACKETS("gui.crosshair.shape.brackets");

        private final String translationKey;

        ParametricShape(String translationKey) {
            this.translationKey = translationKey;
        }

        public String displayName() {
            return CrosshairI18n.get(this.translationKey);
        }
    }

    public static final class CrosshairCanvasProfile {
        public String name = CrosshairI18n.get("gui.crosshair.slot");
        public int size = 21;
        public String encodedPixels = "";

        public CrosshairCanvasProfile() {
        }

        public CrosshairCanvasProfile(String name, int size, String encodedPixels) {
            this.name = name;
            this.size = CrosshairPixelCanvas.normalizeSize(size);
            this.encodedPixels = encodedPixels == null ? "" : encodedPixels;
        }
    }

    public CrosshairMode mode = CrosshairMode.DYNAMIC_DEFAULT;
    public float scale = 1.0f;
    public int offsetX = 0;
    public int offsetY = 0;

    public boolean dynamicExpand = true;
    public boolean sprintFade = true;
    public boolean showHitmarker = true;
    public boolean showAttackIndicator = true;
    public boolean dynamicColorTint = false;
    public boolean pixelAutoOutline = true;

    public ParametricShape parametricShape = ParametricShape.TACTICAL_CROSS;
    public boolean centerDot = true;
    public int dotSize = 2;
    public int armLength = 5;
    public int armThickness = 1;
    public int centerGap = 3;
    public boolean outline = true;
    public int outlineAlpha = 140;
    public int primaryColor = 0xFFF4EDE0;
    public int interactColor = 0xFFF0C878;
    public int combatColor = 0xFFE86A6A;

    public int activeProfileIndex = 0;
    public List<CrosshairCanvasProfile> profiles = new ArrayList<>();
    public List<Integer> recentColors = new ArrayList<>();

    public CrosshairConfigData() {
        ensureProfiles();
    }

    public void sanitize() {
        if (this.mode == null) {
            this.mode = CrosshairMode.DYNAMIC_DEFAULT;
        }
        if (this.parametricShape == null) {
            this.parametricShape = ParametricShape.TACTICAL_CROSS;
        }
        this.scale = Float.isFinite(this.scale) ? Math.max(0.5f, Math.min(3.0f, this.scale)) : 1.0f;
        this.offsetX = Math.max(-32, Math.min(32, this.offsetX));
        this.offsetY = Math.max(-32, Math.min(32, this.offsetY));
        this.dotSize = Math.max(1, Math.min(6, this.dotSize));
        this.armLength = Math.max(1, Math.min(20, this.armLength));
        this.armThickness = Math.max(1, Math.min(6, this.armThickness));
        this.centerGap = Math.max(0, Math.min(16, this.centerGap));
        this.outlineAlpha = Math.max(0, Math.min(255, this.outlineAlpha));

        ensureProfiles();
        this.activeProfileIndex = Math.max(0, Math.min(this.profiles.size() - 1, this.activeProfileIndex));
        if (this.recentColors == null) {
            this.recentColors = new ArrayList<>();
        }
    }

    public CrosshairCanvasProfile activeProfile() {
        sanitize();
        return this.profiles.get(this.activeProfileIndex);
    }

    public void pushRecentColor(int argb) {
        if ((argb >>> 24) == 0) {
            return;
        }
        if (this.recentColors == null) {
            this.recentColors = new ArrayList<>();
        }
        this.recentColors.removeIf(c -> c == null || c == argb);
        this.recentColors.add(0, argb);
        while (this.recentColors.size() > 6) {
            this.recentColors.remove(this.recentColors.size() - 1);
        }
    }

    public void resetToDefaults() {
        this.mode = CrosshairMode.DYNAMIC_DEFAULT;
        this.scale = 1.0f;
        this.offsetX = 0;
        this.offsetY = 0;
        this.dynamicExpand = true;
        this.sprintFade = true;
        this.showHitmarker = true;
        this.showAttackIndicator = true;
        this.dynamicColorTint = false;
        this.pixelAutoOutline = true;

        this.parametricShape = ParametricShape.TACTICAL_CROSS;
        this.centerDot = true;
        this.dotSize = 2;
        this.armLength = 5;
        this.armThickness = 1;
        this.centerGap = 3;
        this.outline = true;
        this.outlineAlpha = 140;
        this.primaryColor = 0xFFF4EDE0;
        this.interactColor = 0xFFF0C878;
        this.combatColor = 0xFFE86A6A;

        this.activeProfileIndex = 0;
        if (this.profiles == null) {
            this.profiles = new ArrayList<>();
        }
        this.profiles.clear();
        ensureProfiles();
    }

    private void ensureProfiles() {
        if (this.profiles == null) {
            this.profiles = new ArrayList<>();
        }
        CrosshairTemplates.Template[] presets = CrosshairTemplates.Template.values();
        while (this.profiles.size() < PROFILE_COUNT) {
            int idx = this.profiles.size();
            if (idx < presets.length) {
                CrosshairTemplates.Template tpl = presets[idx];
                int[] pixels = CrosshairTemplates.generate(tpl, 21);
                this.profiles.add(new CrosshairCanvasProfile(
                        tpl.displayName(),
                        21,
                        CrosshairShareCodec.encodePixels(21, pixels)));
            } else {
                this.profiles.add(new CrosshairCanvasProfile(
                        CrosshairI18n.get("gui.crosshair.blank_canvas", idx + 1), 21, ""));
            }
        }
        for (int i = 0; i < this.profiles.size(); i++) {
            CrosshairCanvasProfile p = this.profiles.get(i);
            if (p == null) {
                p = new CrosshairCanvasProfile(
                        CrosshairI18n.get("gui.crosshair.slot_numbered", i + 1), 21, "");
                this.profiles.set(i, p);
            } else {
                p.size = CrosshairPixelCanvas.normalizeSize(p.size);
                if (p.name == null || p.name.isBlank()) {
                    p.name = CrosshairI18n.get("gui.crosshair.slot_numbered", i + 1);
                }
                if (p.encodedPixels == null) {
                    p.encodedPixels = "";
                }
            }
        }
    }
}
