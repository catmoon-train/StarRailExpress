package io.wifi.starrailexpress.client.gui.crosshair;

import java.util.ArrayList;
import java.util.List;

/**
 * 客户端自定义准星配置与多槽位像素画板持久化模型（Gson 安全序列化，无 MC 运行时依赖）。
 */
public final class CrosshairConfigData {
    public static final int PROFILE_COUNT = 8;
    public static final int CURRENT_SCHEMA_VERSION = 2;
    private static final String[] LEGACY_TEMPLATE_NAMES = {
            "星轨准心", "战术十字", "圆环微点", "狙击分划", "菱形刻度", "趣味猫爪"
    };

    public enum CrosshairMode {
        DYNAMIC_DEFAULT("默认动态"),
        PARAMETRIC("参数定制"),
        PIXEL_CANVAS("自由手绘"),
        HYBRID("手绘+动态");

        private final String displayName;

        CrosshairMode(String displayName) {
            this.displayName = displayName;
        }

        public String displayName() {
            return this.displayName;
        }
    }

    public enum ParametricShape {
        DOT_ONLY("极简单点"),
        TACTICAL_CROSS("经典十字"),
        T_CROSS("T 形缺顶"),
        DIAGONAL_X("斜向 X 形"),
        HOLLOW_BOX("方框准星"),
        CIRCLE_RING("圆环准星"),
        BRACKETS("侧翼括号");

        private final String displayName;

        ParametricShape(String displayName) {
            this.displayName = displayName;
        }

        public String displayName() {
            return this.displayName;
        }
    }

    public static final class CrosshairCanvasProfile {
        public String name = "槽位";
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

    public int schemaVersion = CURRENT_SCHEMA_VERSION;
    public CrosshairMode mode = CrosshairMode.DYNAMIC_DEFAULT;
    public float scale = 1.0f;
    public int offsetX = 0;
    public int offsetY = 0;

    public boolean dynamicExpand = true;
    public boolean sprintFade = true;
    public boolean showHitmarker = true;
    public boolean showAttackIndicator = true;
    public boolean dynamicColorTint = false;
    public boolean pixelAutoOutline = false;

    public ParametricShape parametricShape = ParametricShape.TACTICAL_CROSS;
    public boolean centerDot = false;
    public int dotSize = 1;
    public int armLength = 3;
    public int armThickness = 1;
    public int centerGap = 2;
    public boolean outline = false;
    public int outlineAlpha = 0;
    public int primaryColor = 0xFFFFFFFF;
    public int interactColor = 0xFFDCE8F8;
    public int combatColor = 0xFFFF7A7A;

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
        migrateLegacyDefaultsIfNeeded();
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
        this.schemaVersion = CURRENT_SCHEMA_VERSION;
        this.mode = CrosshairMode.DYNAMIC_DEFAULT;
        this.scale = 1.0f;
        this.offsetX = 0;
        this.offsetY = 0;
        this.dynamicExpand = true;
        this.sprintFade = true;
        this.showHitmarker = true;
        this.showAttackIndicator = true;
        this.dynamicColorTint = false;
        this.pixelAutoOutline = false;

        this.parametricShape = ParametricShape.TACTICAL_CROSS;
        this.centerDot = false;
        this.dotSize = 1;
        this.armLength = 3;
        this.armThickness = 1;
        this.centerGap = 2;
        this.outline = false;
        this.outlineAlpha = 0;
        this.primaryColor = 0xFFFFFFFF;
        this.interactColor = 0xFFDCE8F8;
        this.combatColor = 0xFFFF7A7A;

        this.activeProfileIndex = 0;
        if (this.profiles == null) {
            this.profiles = new ArrayList<>();
        }
        this.profiles.clear();
        ensureProfiles();
    }

    // 一次性升级 v1 暖白/粗描边默认配置到 v2 纯白极简配置，不覆盖用户显式改过的参数或手绘像素
    private void migrateLegacyDefaultsIfNeeded() {
        if (this.schemaVersion >= CURRENT_SCHEMA_VERSION) {
            return;
        }
        if (this.primaryColor == 0xFFF4EDE0) {
            this.primaryColor = 0xFFFFFFFF;
        }
        if (this.interactColor == 0xFFF0C878) {
            this.interactColor = 0xFFDCE8F8;
        }
        if (this.combatColor == 0xFFE86A6A) {
            this.combatColor = 0xFFFF7A7A;
        }
        this.pixelAutoOutline = false;
        if (this.dotSize == 2 && this.armLength == 5 && this.armThickness == 1
                && this.centerGap == 3 && this.outline && this.outlineAlpha == 140) {
            this.centerDot = false;
            this.dotSize = 1;
            this.armLength = 3;
            this.centerGap = 2;
            this.outline = false;
            this.outlineAlpha = 0;
        }
        CrosshairTemplates.Template[] presets = CrosshairTemplates.Template.values();
        int count = Math.min(presets.length, this.profiles.size());
        for (int i = 0; i < count; i++) {
            CrosshairCanvasProfile p = this.profiles.get(i);
            CrosshairTemplates.Template tpl = presets[i];
            if (p != null && (LEGACY_TEMPLATE_NAMES[i].equals(p.name) || tpl.displayName().equals(p.name))) {
                int[] pixels = CrosshairShareCodec.decodePixels(p.encodedPixels, p.size);
                if (containsLegacyPresetPalette(pixels)) {
                    int[] updated = CrosshairTemplates.generate(tpl, p.size);
                    p.name = tpl.displayName();
                    p.encodedPixels = CrosshairShareCodec.encodePixels(p.size, updated);
                }
            }
        }
        this.schemaVersion = CURRENT_SCHEMA_VERSION;
    }

    private static boolean containsLegacyPresetPalette(int[] pixels) {
        if (pixels == null) {
            return false;
        }
        for (int px : pixels) {
            if (px == 0xFFF4EDE0 || px == 0xFFD9A441 || px == 0xFFF0C878
                    || px == 0xFFFFB2C4 || px == 0xD8F0C878 || px == 0xB0F4EDE0 || px == 0xFFE86A6A) {
                return true;
            }
        }
        return false;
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
                this.profiles.add(new CrosshairCanvasProfile("空白画布 " + (idx + 1), 21, ""));
            }
        }
        for (int i = 0; i < this.profiles.size(); i++) {
            CrosshairCanvasProfile p = this.profiles.get(i);
            if (p == null) {
                p = new CrosshairCanvasProfile("槽位 " + (i + 1), 21, "");
                this.profiles.set(i, p);
            } else {
                p.size = CrosshairPixelCanvas.normalizeSize(p.size);
                if (p.name == null || p.name.isBlank()) {
                    p.name = "槽位 " + (i + 1);
                }
                if (p.encodedPixels == null) {
                    p.encodedPixels = "";
                }
            }
        }
    }
}
