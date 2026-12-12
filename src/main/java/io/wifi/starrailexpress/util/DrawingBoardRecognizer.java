package io.wifi.starrailexpress.util;

import io.wifi.starrailexpress.util.drawing.DrawingBoardCustomConfig;
import io.wifi.starrailexpress.util.drawing.DrawingBoardPalette;
import io.wifi.starrailexpress.util.drawing.DrawingBoardTemplateExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 画板图像识别器（程序化默认贴图提取 + 多模态形状/轮廓/色彩融合）。
 */
public class DrawingBoardRecognizer {

    private static DrawingBoardRecognizer instance;

    public static final int UNKNOWN = -1;

    // 保留全部固有物品类别 ID，确保现有数据组件/本局去重/语言键兼容
    public static final int KNIFE = 0;
    public static final int CROWBAR = 1;
    public static final int FIRECRACKER = 2;
    public static final int REVOLVER = 3;
    public static final int NOTE = 4;
    public static final int BODY_BAG = 5;
    public static final int DEFENSE_VIAL = 6;
    public static final int ANTIDOTE = 7;
    public static final int TOXIN = 8;
    public static final int CATALYST = 9;
    public static final int BOTTLE_OF_WATER = 10;
    public static final int LINGSHI = 11;
    public static final int KUNAI = 12;
    public static final int SHURIKEN = 13;
    public static final int HANDCUFFS = 14;
    public static final int NIGHT_VISION = 15;
    public static final int DIVING_HELMET = 16;
    public static final int DIVING_BOOTS = 17;
    public static final int MASTER_KEY_P = 18;
    public static final int DEFIBRILLATOR = 19;
    public static final int BOXING_GLOVE = 20;
    public static final int ANTIDOTE_REAGENT = 21;
    public static final int SMOKE_GRENADE = 22;
    public static final int FLASH_GRENADE = 23;
    public static final int REPAIR_TOOL = 24;
    public static final int SCREWDRIVER = 25;
    public static final int ALARM_TRAP = 26;
    public static final int DELIVERY_BOX = 27;
    public static final int HALLUCINATION = 28;
    public static final int MINT_CANDIES = 29;
    public static final int WHEELCHAIR = 31;
    public static final int SHORT_SHOTGUN = 32;
    public static final int BATON = 33;
    public static final int RADIO = 34;
    public static final int MONITORING_TERMINAL = 35;
    public static final int LOCK = 36;
    public static final int POCKET_WATCH = 37;
    public static final int VITAMIN = 38;
    public static final int FIRE_AXE = 39;
    public static final int THROWING_KNIFE = 40;
    public static final int ROPE = 41;
    public static final int EXTINGUISHER = 42;
    public static final int PASSBOOK = 43;
    public static final int TIME_STOP_CLOCK = 44;
    public static final int SHISYE = 45;
    public static final int PROBLEM_SET = 46;
    public static final int POISON_VIAL = 47;
    public static final int PAPERCLIP = 48;
    public static final int DECOY_GRENADE = 49;

    public static final int CATEGORY_COUNT = 49;
    private static final int CUSTOM_ID_BASE = 100;

    public record CandidateScore(int category, ResourceLocation itemId, double similarity) {
    }

    public static class RecognizeResult {
        public final int category;
        public final int closestCategory;
        public final String hint;
        public final int voteCount;
        public final int totalVotes;
        public final double similarity;
        public final @Nullable ResourceLocation itemId;
        public final List<CandidateScore> topCandidates;

        public RecognizeResult(int category, int closestCategory, String hint, int voteCount, int totalVotes) {
            this(category, closestCategory, hint, voteCount, totalVotes, 0.0, null, List.of());
        }

        public RecognizeResult(int category) {
            this(category, category, "", 0, 0, 0.0, null, List.of());
        }

        public RecognizeResult(int category, int closestCategory, String hint) {
            this(category, closestCategory, hint, 0, 0, 0.0, null, List.of());
        }

        public RecognizeResult(int category, int closestCategory, String hint, int voteCount, int totalVotes,
                double similarity) {
            this(category, closestCategory, hint, voteCount, totalVotes, similarity, null, List.of());
        }

        public RecognizeResult(int category, int closestCategory, String hint, int voteCount, int totalVotes,
                double similarity, @Nullable ResourceLocation itemId, List<CandidateScore> topCandidates) {
            this.category = category;
            this.closestCategory = closestCategory;
            this.hint = hint;
            this.voteCount = voteCount;
            this.totalVotes = totalVotes;
            this.similarity = similarity;
            this.itemId = itemId;
            this.topCandidates = topCandidates == null ? List.of() : List.copyOf(topCandidates);
        }

        public RecognizeResult(int category, double similarity) {
            this(category, category, "", 0, 0, similarity, null, List.of());
        }
    }

    private static final class CategoryEntry {
        final int categoryId;
        final ResourceLocation itemId;
        final boolean builtIn;
        boolean customAdded;
        @Nullable
        Item cachedItem;
        byte[][] primaryPattern = DrawingBoardPalette.createEmptyCanvas();
        final List<PreparedTemplate> templates = new ArrayList<>();

        CategoryEntry(int categoryId, ResourceLocation itemId, boolean builtIn) {
            this.categoryId = categoryId;
            this.itemId = itemId;
            this.builtIn = builtIn;
        }
    }

    private static final Map<Integer, ResourceLocation> BUILTIN_SPECS = new LinkedHashMap<>();
    private static final Map<Integer, CategoryEntry> ENTRIES_BY_ID = new LinkedHashMap<>();
    private static final Map<ResourceLocation, Integer> ID_TO_CATEGORY = new LinkedHashMap<>();

    static {
        registerBuiltInSpec(KNIFE, "trainmurdermystery", "knife");
        registerBuiltInSpec(CROWBAR, "trainmurdermystery", "crowbar");
        registerBuiltInSpec(FIRECRACKER, "trainmurdermystery", "firecracker");
        registerBuiltInSpec(REVOLVER, "trainmurdermystery", "revolver");
        registerBuiltInSpec(NOTE, "trainmurdermystery", "note");
        registerBuiltInSpec(BODY_BAG, "trainmurdermystery", "body_bag");
        registerBuiltInSpec(DEFENSE_VIAL, "trainmurdermystery", "defense_vial");
        registerBuiltInSpec(POISON_VIAL, "trainmurdermystery", "poison_vial");

        registerBuiltInSpec(ANTIDOTE, "noellesroles", "antidote");
        registerBuiltInSpec(TOXIN, "noellesroles", "toxin");
        registerBuiltInSpec(CATALYST, "noellesroles", "catalyst");
        registerBuiltInSpec(BOTTLE_OF_WATER, "noellesroles", "a_bottle_of_water");
        registerBuiltInSpec(LINGSHI, "noellesroles", "lingshi");
        registerBuiltInSpec(KUNAI, "noellesroles", "ninja_knife");
        registerBuiltInSpec(SHURIKEN, "noellesroles", "ninja_shuriken");
        registerBuiltInSpec(HANDCUFFS, "noellesroles", "handcuffs");
        registerBuiltInSpec(NIGHT_VISION, "noellesroles", "night_vision_glasses");
        registerBuiltInSpec(DIVING_HELMET, "noellesroles", "diving_helmet");
        registerBuiltInSpec(DIVING_BOOTS, "noellesroles", "diving_boots");
        registerBuiltInSpec(MASTER_KEY_P, "noellesroles", "master_key_p");
        registerBuiltInSpec(DEFIBRILLATOR, "noellesroles", "defibrillator");
        registerBuiltInSpec(BOXING_GLOVE, "noellesroles", "boxing_glove");
        registerBuiltInSpec(ANTIDOTE_REAGENT, "noellesroles", "antidote_reagent");
        registerBuiltInSpec(SMOKE_GRENADE, "noellesroles", "smoke_grenade");
        registerBuiltInSpec(FLASH_GRENADE, "noellesroles", "flash_grenade");
        registerBuiltInSpec(REPAIR_TOOL, "noellesroles", "reinforcement");
        registerBuiltInSpec(SCREWDRIVER, "noellesroles", "screwdriver");
        registerBuiltInSpec(ALARM_TRAP, "noellesroles", "alarm_trap");
        registerBuiltInSpec(DELIVERY_BOX, "noellesroles", "delivery_box");
        registerBuiltInSpec(HALLUCINATION, "noellesroles", "hallucination_bottle");
        registerBuiltInSpec(MINT_CANDIES, "noellesroles", "mint_candies");
        registerBuiltInSpec(WHEELCHAIR, "noellesroles", "wheelchair");
        registerBuiltInSpec(SHORT_SHOTGUN, "noellesroles", "short_shotgun");
        registerBuiltInSpec(BATON, "noellesroles", "baton");
        registerBuiltInSpec(RADIO, "noellesroles", "radio");
        registerBuiltInSpec(MONITORING_TERMINAL, "noellesroles", "monitoring_terminal");
        registerBuiltInSpec(LOCK, "noellesroles", "lock");
        registerBuiltInSpec(POCKET_WATCH, "noellesroles", "pocket_watch");
        registerBuiltInSpec(VITAMIN, "noellesroles", "alchemist_buff_potion");
        registerBuiltInSpec(FIRE_AXE, "noellesroles", "fire_axe");
        registerBuiltInSpec(THROWING_KNIFE, "noellesroles", "throwing_knife");
        registerBuiltInSpec(ROPE, "noellesroles", "rope");
        registerBuiltInSpec(EXTINGUISHER, "noellesroles", "extinguisher");
        registerBuiltInSpec(PASSBOOK, "noellesroles", "passbook");
        registerBuiltInSpec(TIME_STOP_CLOCK, "noellesroles", "time_stop_clock");
        registerBuiltInSpec(SHISYE, "noellesroles", "shisiye");
        registerBuiltInSpec(PROBLEM_SET, "noellesroles", "problem_set");
        registerBuiltInSpec(PAPERCLIP, "noellesroles", "noell_paperclip");
        registerBuiltInSpec(DECOY_GRENADE, "noellesroles", "decoy_grenade");
    }

    private static void registerBuiltInSpec(int categoryId, String ns, String path) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(ns, path);
        BUILTIN_SPECS.put(categoryId, id);
    }

    private DrawingBoardTemplateExtractor.AssetStreamProvider assetProvider =
            DrawingBoardTemplateExtractor.defaultBuiltInProvider();
    private final List<DrawingBoardCustomConfig.CustomEntry> activeCustomEntries = new ArrayList<>();
    private int nextCustomCategoryId = CUSTOM_ID_BASE;

    private DrawingBoardRecognizer() {
        reloadAllTemplates(false);
    }

    public static synchronized DrawingBoardRecognizer getInstance() {
        if (instance == null) {
            instance = new DrawingBoardRecognizer();
        }
        return instance;
    }

    /**
     * 仅供单元测试/离线验证注入内置资源读取器并重建全部模版。
     */
    public synchronized void setAssetProviderForTesting(DrawingBoardTemplateExtractor.AssetStreamProvider provider) {
        this.assetProvider = provider != null ? provider : DrawingBoardTemplateExtractor.defaultBuiltInProvider();
        reloadAllTemplates(false);
    }

    public synchronized void reloadAllTemplates() {
        reloadAllTemplates(true);
    }

    private synchronized void reloadAllTemplates(boolean loadDiskConfig) {
        ENTRIES_BY_ID.clear();
        ID_TO_CATEGORY.clear();
        nextCustomCategoryId = CUSTOM_ID_BASE;

        for (Map.Entry<Integer, ResourceLocation> spec : BUILTIN_SPECS.entrySet()) {
            int id = spec.getKey();
            ResourceLocation itemId = spec.getValue();
            CategoryEntry entry = new CategoryEntry(id, itemId, true);
            entry.cachedItem = resolveRegisteredItem(itemId);
            populateDefaultTemplates(entry);
            ENTRIES_BY_ID.put(id, entry);
            ID_TO_CATEGORY.put(itemId, id);
        }

        if (loadDiskConfig) {
            applyCustomEntries(DrawingBoardCustomConfig.load(), false);
        } else if (!activeCustomEntries.isEmpty()) {
            applyCustomEntries(new ArrayList<>(activeCustomEntries), false);
        }
    }

    public synchronized void loadCustomConfig() {
        applyCustomEntries(DrawingBoardCustomConfig.load(), false);
    }

    public synchronized void applyCustomEntries(List<DrawingBoardCustomConfig.CustomEntry> entries, boolean persist) {
        // 先恢复内置条目初始状态并移除旧的纯自定义条目
        List<Integer> toRemove = new ArrayList<>();
        for (CategoryEntry entry : ENTRIES_BY_ID.values()) {
            if (!entry.builtIn) {
                toRemove.add(entry.categoryId);
            } else {
                entry.customAdded = false;
                populateDefaultTemplates(entry);
            }
        }
        for (int id : toRemove) {
            CategoryEntry removed = ENTRIES_BY_ID.remove(id);
            if (removed != null) {
                ID_TO_CATEGORY.remove(removed.itemId);
            }
        }
        nextCustomCategoryId = CUSTOM_ID_BASE;
        activeCustomEntries.clear();

        if (entries != null) {
            for (DrawingBoardCustomConfig.CustomEntry ce : entries) {
                if (ce == null || !ce.enabled || ce.itemId == null || ce.itemId.isBlank()) {
                    continue;
                }
                ResourceLocation rl = ResourceLocation.tryParse(ce.itemId.trim());
                if (rl == null) {
                    continue;
                }
                byte[][] customPattern = DrawingBoardCustomConfig.decodePattern(ce.customPatternHex);
                applySingleEntry(rl, customPattern, ce.overrideDefault);
                activeCustomEntries.add(new DrawingBoardCustomConfig.CustomEntry(
                        rl.toString(), true, ce.customPatternHex, ce.overrideDefault));
            }
        }

        if (persist) {
            DrawingBoardCustomConfig.save(activeCustomEntries);
        }
    }

    /**
     * 代码快速注册入口：只需传入物品 ID，自动程序化提取默认贴图模版。
     */
    public synchronized int registerItem(ResourceLocation itemId) {
        if (itemId == null) {
            return UNKNOWN;
        }
        return applySingleEntry(itemId, null, false);
    }

    public synchronized int registerItem(Item item) {
        if (item == null || item == Items.AIR) {
            return UNKNOWN;
        }
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(item);
        return registerItem(key);
    }

    public synchronized int registerOrUpdateCustomItem(ResourceLocation itemId, byte @Nullable [][] customPattern,
            boolean overrideDefault) {
        if (itemId == null) {
            return UNKNOWN;
        }
        int catId = applySingleEntry(itemId, customPattern, overrideDefault);
        if (catId == UNKNOWN) {
            return UNKNOWN;
        }
        String hex = customPattern != null ? DrawingBoardCustomConfig.encodePattern(customPattern) : null;
        activeCustomEntries.removeIf(e -> itemId.toString().equals(e.itemId));
        activeCustomEntries.add(new DrawingBoardCustomConfig.CustomEntry(itemId.toString(), true, hex, overrideDefault));
        return catId;
    }

    public synchronized boolean removeCustomItem(ResourceLocation itemId) {
        if (itemId == null) {
            return false;
        }
        boolean removedFromConfig = activeCustomEntries.removeIf(e -> itemId.toString().equals(e.itemId));
        Integer existingId = ID_TO_CATEGORY.get(itemId);
        if (existingId != null) {
            CategoryEntry entry = ENTRIES_BY_ID.get(existingId);
            if (entry != null) {
                if (entry.builtIn) {
                    entry.customAdded = false;
                    populateDefaultTemplates(entry);
                } else {
                    ENTRIES_BY_ID.remove(existingId);
                    ID_TO_CATEGORY.remove(itemId);
                }
                return true;
            }
        }
        return removedFromConfig;
    }

    public synchronized List<DrawingBoardCustomConfig.CustomEntry> getActiveCustomEntries() {
        List<DrawingBoardCustomConfig.CustomEntry> copy = new ArrayList<>(activeCustomEntries.size());
        for (DrawingBoardCustomConfig.CustomEntry e : activeCustomEntries) {
            copy.add(new DrawingBoardCustomConfig.CustomEntry(e.itemId, e.enabled, e.customPatternHex, e.overrideDefault));
        }
        return copy;
    }

    private int applySingleEntry(ResourceLocation itemId, byte @Nullable [][] customPattern, boolean overrideDefault) {
        Integer existingId = ID_TO_CATEGORY.get(itemId);
        CategoryEntry entry;
        if (existingId != null) {
            entry = ENTRIES_BY_ID.get(existingId);
        } else {
            int allocatedId = allocateCategoryId(itemId);
            entry = new CategoryEntry(allocatedId, itemId, false);
            entry.cachedItem = resolveRegisteredItem(itemId);
            ENTRIES_BY_ID.put(allocatedId, entry);
            ID_TO_CATEGORY.put(itemId, allocatedId);
        }

        if (overrideDefault && customPattern != null) {
            entry.templates.clear();
            entry.primaryPattern = DrawingBoardPalette.copyCanvas(customPattern);
            addPreparedTemplate(entry, customPattern);
            entry.customAdded = true;
            return entry.categoryId;
        }

        populateDefaultTemplates(entry);
        if (customPattern != null) {
            if (entry.templates.isEmpty()) {
                entry.primaryPattern = DrawingBoardPalette.copyCanvas(customPattern);
            }
            addPreparedTemplate(entry, customPattern);
            entry.customAdded = true;
        } else if (!entry.builtIn) {
            entry.customAdded = true;
        }
        return entry.categoryId;
    }

    private int allocateCategoryId(ResourceLocation itemId) {
        // 尽量保证同 ID 确定性分配，避免碰撞
        int candidate = nextCustomCategoryId;
        while (ENTRIES_BY_ID.containsKey(candidate)) {
            candidate++;
        }
        nextCustomCategoryId = candidate + 1;
        return candidate;
    }

    private void populateDefaultTemplates(CategoryEntry entry) {
        entry.templates.clear();
        Item item = entry.cachedItem != null ? entry.cachedItem : resolveRegisteredItem(entry.itemId);
        entry.cachedItem = item;
        List<byte[][]> extracted = DrawingBoardTemplateExtractor.extractTemplates(entry.itemId, item, assetProvider);
        if (!extracted.isEmpty()) {
            entry.primaryPattern = DrawingBoardPalette.copyCanvas(extracted.get(0));
            for (byte[][] pattern : extracted) {
                addPreparedTemplate(entry, pattern);
            }
        } else {
            entry.primaryPattern = DrawingBoardPalette.createEmptyCanvas();
        }
    }

    private void addPreparedTemplate(CategoryEntry entry, byte[][] pattern) {
        PreparedTemplate pt = new PreparedTemplate(entry.categoryId, entry.itemId, pattern);
        if (pt.count > 0) {
            entry.templates.add(pt);
        }
    }

    private static volatile boolean registriesUnavailable = false;

    private static @Nullable Item resolveRegisteredItem(ResourceLocation itemId) {
        if (registriesUnavailable) {
            return null;
        }
        try {
            if (BuiltInRegistries.ITEM.containsKey(itemId)) {
                Item item = BuiltInRegistries.ITEM.get(itemId);
                return item == Items.AIR ? null : item;
            }
        } catch (Throwable ignored) {
            // 离线单元测试环境 BuiltInRegistries 未引导时静默跳过
            registriesUnavailable = true;
        }
        return null;
    }

    // ==================== 预处理特征与多模态识别 ====================

    private static final class ShapeGrid {
        final boolean[][] mask = new boolean[16][16];
        final boolean[][] filledMask = new boolean[16][16];
        final int[][] color = new int[16][16];
        final double[][] edt = new double[16][16];
        final double[][] filledEdt = new double[16][16];
        final double[] hog = new double[8];
        final double[] colorHist = new double[16];
        int count;
        int filledCount;
        int holeCount;
        int x0 = 16, y0 = 16, x1 = -1, y1 = -1;
        int distinctChromaticColors;

        ShapeGrid(byte[][] raw) {
            boolean[] seenColor = new boolean[16];
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    int c = raw[y][x] & 0xFF;
                    if (c != DrawingBoardPalette.BACKGROUND_WHITE) {
                        int norm = c < 16 ? c : 0;
                        mask[y][x] = true;
                        color[y][x] = norm;
                        count++;
                        x0 = Math.min(x0, x);
                        x1 = Math.max(x1, x);
                        y0 = Math.min(y0, y);
                        y1 = Math.max(y1, y);
                        colorHist[norm] += 1.0;
                        if (!DrawingBoardPalette.isAchromatic(norm)) {
                            seenColor[norm] = true;
                        }
                    } else {
                        color[y][x] = DrawingBoardPalette.BACKGROUND_WHITE;
                    }
                }
            }
            for (int i = 0; i < 16; i++) {
                if (seenColor[i]) {
                    distinctChromaticColors++;
                }
                if (count > 0) {
                    colorHist[i] /= count;
                }
            }
            buildClosedSilhouette();
            computeEdt(mask, edt);
            computeEdt(filledMask, filledEdt);
            computeHog(mask, hog);
        }

        private void buildClosedSilhouette() {
            boolean[][] outside = new boolean[16][16];
            ArrayDeque<int[]> q = new ArrayDeque<>();
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    if ((x == 0 || x == 15 || y == 0 || y == 15) && !mask[y][x] && !outside[y][x]) {
                        outside[y][x] = true;
                        q.add(new int[] { x, y });
                    }
                }
            }
            int[] dx = { -1, 1, 0, 0 };
            int[] dy = { 0, 0, -1, 1 };
            while (!q.isEmpty()) {
                int[] p = q.removeFirst();
                for (int d = 0; d < 4; d++) {
                    int nx = p[0] + dx[d];
                    int ny = p[1] + dy[d];
                    if (nx >= 0 && nx < 16 && ny >= 0 && ny < 16 && !mask[ny][nx] && !outside[ny][nx]) {
                        outside[ny][nx] = true;
                        q.add(new int[] { nx, ny });
                    }
                }
            }

            // 统计内部闭合孔洞数量，并生成闭合剪影 filledMask
            boolean[][] visitedHole = new boolean[16][16];
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    if (!outside[y][x]) {
                        filledMask[y][x] = true;
                        filledCount++;
                        if (!mask[y][x] && !visitedHole[y][x]) {
                            holeCount++;
                            ArrayDeque<int[]> hq = new ArrayDeque<>();
                            visitedHole[y][x] = true;
                            hq.add(new int[] { x, y });
                            while (!hq.isEmpty()) {
                                int[] cur = hq.removeFirst();
                                for (int d = 0; d < 4; d++) {
                                    int nx = cur[0] + dx[d];
                                    int ny = cur[1] + dy[d];
                                    if (nx >= 0 && nx < 16 && ny >= 0 && ny < 16
                                            && !outside[ny][nx] && !mask[ny][nx] && !visitedHole[ny][nx]) {
                                        visitedHole[ny][nx] = true;
                                        hq.add(new int[] { nx, ny });
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private static final class PreparedTemplate {
        final int category;
        final ResourceLocation itemId;
        final byte[][] raw;
        final ShapeGrid grid;
        final int count;

        PreparedTemplate(int category, ResourceLocation itemId, byte[][] raw) {
            this.category = category;
            this.itemId = itemId;
            this.raw = DrawingBoardPalette.copyCanvas(raw);
            this.grid = new ShapeGrid(this.raw);
            this.count = this.grid.count;
        }
    }

    private record PoseVariant(ShapeGrid grid, double poseWeight) {
    }

    private record AlignmentScore(double shapeScore, double colorScore) {
    }

    private static void computeEdt(boolean[][] mask, double[][] outEdt) {
        List<int[]> pts = new ArrayList<>();
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                if (mask[y][x]) {
                    pts.add(new int[] { x, y });
                }
            }
        }
        if (pts.isEmpty()) {
            for (int y = 0; y < 16; y++) {
                Arrays.fill(outEdt[y], 16.0);
            }
            return;
        }
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                if (mask[y][x]) {
                    outEdt[y][x] = 0.0;
                    continue;
                }
                int minD2 = Integer.MAX_VALUE;
                for (int[] p : pts) {
                    int dx = x - p[0];
                    int dy = y - p[1];
                    int d2 = dx * dx + dy * dy;
                    if (d2 < minD2) {
                        minD2 = d2;
                    }
                }
                outEdt[y][x] = Math.sqrt(minD2);
            }
        }
    }

    private static void computeHog(boolean[][] mask, double[] hog) {
        Arrays.fill(hog, 0.0);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                double left = (x > 0 && mask[y][x - 1]) ? 1.0 : 0.0;
                double right = (x < 15 && mask[y][x + 1]) ? 1.0 : 0.0;
                double up = (y > 0 && mask[y - 1][x]) ? 1.0 : 0.0;
                double down = (y < 15 && mask[y + 1][x]) ? 1.0 : 0.0;
                double gx = right - left;
                double gy = down - up;
                double mag = Math.hypot(gx, gy);
                if (mag > 1e-4) {
                    double angle = Math.atan2(gy, gx);
                    if (angle < 0) {
                        angle += Math.PI;
                    }
                    int bin = Math.min(7, (int) Math.floor(angle / Math.PI * 8.0));
                    hog[bin] += mag;
                }
            }
        }
        double norm = 0.0;
        for (double v : hog) {
            norm += v * v;
        }
        norm = Math.sqrt(norm);
        if (norm > 1e-6) {
            for (int i = 0; i < 8; i++) {
                hog[i] /= norm;
            }
        }
    }

    private static double cosineSimilarity(double[] a, double[] b) {
        double dot = 0.0, na = 0.0, nb = 0.0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            na += a[i] * a[i];
            nb += b[i] * b[i];
        }
        if (na < 1e-8 || nb < 1e-8) {
            return 0.5;
        }
        return Math.max(0.0, Math.min(1.0, dot / (Math.sqrt(na) * Math.sqrt(nb))));
    }

    // ==================== 识别入口 ====================

    private static final double ACCEPT_SCORE = 0.57;
    private static final double ACCEPT_MARGIN = 0.035;
    private static final double SURE_SCORE = 0.74;
    private static final double HINT_SCORE = 0.34;
    private static final int MIN_PIXELS = 4;

    public int recognize(byte[][] pixels) {
        return recognizeWithHint(pixels).category;
    }

    public int getClosestCategory(byte[][] pixels) {
        return recognizeWithHint(pixels).closestCategory;
    }

    public synchronized RecognizeResult recognizeWithHint(byte[][] pixels) {
        if (pixels == null || pixels.length != 16 || pixels[0] == null || pixels[0].length != 16) {
            return new RecognizeResult(UNKNOWN);
        }

        ShapeGrid rawGrid = new ShapeGrid(pixels);
        if (rawGrid.count == 0) {
            return new RecognizeResult(UNKNOWN);
        }
        if (rawGrid.count < MIN_PIXELS) {
            return new RecognizeResult(UNKNOWN, UNKNOWN, "starrailexpress.drawing_board.hint.out_of_range",
                    0, 0, 0.0, null, List.of());
        }

        // 1. 精确匹配快速通道（<= 4 格差异直接判定 100%）
        int exactCat = checkExactMatch(pixels);
        if (exactCat != UNKNOWN) {
            ResourceLocation exactId = getItemIdForCategory(exactCat);
            return new RecognizeResult(exactCat, exactCat, "", 0, 0, 100.0, exactId,
                    List.of(new CandidateScore(exactCat, exactId, 100.0)));
        }

        // 2. 构建多姿态候选（原图、左右镜像、±90°、±45°）
        List<PoseVariant> poses = buildPoseVariants(pixels, rawGrid);

        // 3. 逐类别计算最佳形状分与色彩分
        Map<Integer, AlignmentScore> categoryBest = new LinkedHashMap<>();
        for (CategoryEntry entry : ENTRIES_BY_ID.values()) {
            if (entry.templates.isEmpty()) {
                continue;
            }
            AlignmentScore bestForCat = new AlignmentScore(0.0, 0.0);
            double bestCombinedProbe = -1.0;
            for (PreparedTemplate tpl : entry.templates) {
                for (PoseVariant pose : poses) {
                    AlignmentScore sc = scorePoseAgainstTemplate(pose, tpl);
                    double probe = sc.shapeScore * 0.82 + sc.colorScore * 0.18;
                    if (probe > bestCombinedProbe) {
                        bestCombinedProbe = probe;
                        bestForCat = sc;
                    }
                }
            }
            categoryBest.put(entry.categoryId, bestForCat);
        }

        if (categoryBest.isEmpty()) {
            return new RecognizeResult(UNKNOWN, UNKNOWN, "starrailexpress.drawing_board.hint.out_of_range",
                    0, 0, 0.0, null, List.of());
        }

        // 4. 同形簇自适应色彩消歧：形状高度相近时提高颜色权重，单色简笔画时放宽颜色权重
        double maxPureShape = 0.0;
        for (AlignmentScore sc : categoryBest.values()) {
            if (sc.shapeScore > maxPureShape) {
                maxPureShape = sc.shapeScore;
            }
        }
        int nearShapeCompetitors = 0;
        for (AlignmentScore sc : categoryBest.values()) {
            if (maxPureShape - sc.shapeScore < 0.075 && sc.shapeScore > 0.45) {
                nearShapeCompetitors++;
            }
        }

        boolean playerUsedColor = rawGrid.distinctChromaticColors > 0;
        double colorWeight;
        if (!playerUsedColor && nearShapeCompetitors <= 1) {
            colorWeight = 0.08;
        } else if (nearShapeCompetitors >= 2) {
            colorWeight = playerUsedColor ? 0.36 : 0.24;
        } else {
            colorWeight = 0.18;
        }
        double shapeWeight = 1.0 - colorWeight;

        List<CandidateScore> ranked = new ArrayList<>(categoryBest.size());
        for (Map.Entry<Integer, AlignmentScore> e : categoryBest.entrySet()) {
            AlignmentScore sc = e.getValue();
            double total = sc.shapeScore * shapeWeight + sc.colorScore * colorWeight;
            ResourceLocation itemId = getItemIdForCategory(e.getKey());
            ranked.add(new CandidateScore(e.getKey(), itemId, total));
        }
        ranked.sort(Comparator.comparingDouble(CandidateScore::similarity).reversed());

        CandidateScore top1 = ranked.get(0);
        CandidateScore top2 = ranked.size() > 1 ? ranked.get(1) : null;
        double bestScore = top1.similarity();
        double secondScore = top2 != null ? top2.similarity() : 0.0;
        double margin = bestScore - secondScore;

        List<CandidateScore> top3 = new ArrayList<>(3);
        for (int i = 0; i < Math.min(3, ranked.size()); i++) {
            CandidateScore cs = ranked.get(i);
            top3.add(new CandidateScore(cs.category(), cs.itemId(), toDisplayPercent(cs.similarity())));
        }

        double displaySim = toDisplayPercent(bestScore);
        if (bestScore < HINT_SCORE) {
            return new RecognizeResult(UNKNOWN, UNKNOWN, "starrailexpress.drawing_board.hint.out_of_range",
                    0, 0, displaySim, null, top3);
        }

        boolean accepted = bestScore >= SURE_SCORE || (bestScore >= ACCEPT_SCORE && margin >= ACCEPT_MARGIN);
        if (accepted) {
            return new RecognizeResult(top1.category(), top1.category(), "", 0, 0,
                    Math.max(85.0, displaySim), top1.itemId(), top3);
        }

        String hintKey;
        AlignmentScore top1Parts = categoryBest.get(top1.category());
        if (nearShapeCompetitors >= 2 && top1Parts != null && top1Parts.colorScore < 0.72) {
            hintKey = "starrailexpress.drawing_board.hint.need_color";
        } else if (bestScore < 0.52) {
            hintKey = "starrailexpress.drawing_board.hint.refine_shape";
        } else {
            hintKey = "starrailexpress.drawing_board.hint.closest_category";
        }
        return new RecognizeResult(UNKNOWN, top1.category(), hintKey, 0, 0, displaySim, top1.itemId(), top3);
    }

    private static double toDisplayPercent(double score) {
        return Math.max(0.0, Math.min(100.0, score * 100.0));
    }

    private static List<PoseVariant> buildPoseVariants(byte[][] pixels, ShapeGrid rawGrid) {
        List<PoseVariant> list = new ArrayList<>(6);
        list.add(new PoseVariant(rawGrid, 1.00));

        byte[][] flipped = flipHorizontal(pixels);
        if (!Arrays.deepEquals(flipped, pixels)) {
            list.add(new PoseVariant(new ShapeGrid(flipped), 0.985));
        }

        byte[][] rot90 = rotate90(pixels, true);
        list.add(new PoseVariant(new ShapeGrid(rot90), 0.94));
        byte[][] rot270 = rotate90(pixels, false);
        list.add(new PoseVariant(new ShapeGrid(rot270), 0.94));

        byte[][] rot45 = rotateByAngle(pixels, 45.0);
        if (countForeground(rot45) >= MIN_PIXELS) {
            list.add(new PoseVariant(new ShapeGrid(rot45), 0.935));
        }
        byte[][] rotNeg45 = rotateByAngle(pixels, -45.0);
        if (countForeground(rotNeg45) >= MIN_PIXELS) {
            list.add(new PoseVariant(new ShapeGrid(rotNeg45), 0.935));
        }
        return list;
    }

    private AlignmentScore scorePoseAgainstTemplate(PoseVariant pose, PreparedTemplate tpl) {
        ShapeGrid in = pose.grid;
        ShapeGrid t = tpl.grid;

        double iw = in.x1 - in.x0 + 1;
        double ih = in.y1 - in.y0 + 1;
        double tw = t.x1 - t.x0 + 1;
        double th = t.y1 - t.y0 + 1;

        double stretchX = tw / iw;
        double stretchY = th / ih;
        double uniform = Math.min(stretchX, stretchY);

        // 限制各向异性拉伸比，避免长条形和圆形互相误判
        double clampedSx = stretchX;
        double clampedSy = stretchY;
        if (clampedSx / clampedSy > 1.45) {
            clampedSx = clampedSy * 1.45;
        } else if (clampedSy / clampedSx > 1.45) {
            clampedSy = clampedSx * 1.45;
        }

        double inAspect = iw / ih;
        double tplAspect = tw / th;
        double aspectRatio = Math.max(inAspect / tplAspect, tplAspect / inAspect);
        double aspectPenalty = aspectRatio <= 1.45 ? 1.0 : Math.max(0.68, 1.0 - (aspectRatio - 1.45) * 0.16);

        double[][] scales = {
                { 1.0, 1.0 },
                { uniform, uniform },
                { clampedSx, clampedSy }
        };

        double hogSim = cosineSimilarity(in.hog, t.hog);
        double globalColorSim = globalColorSimilarity(in.colorHist, t.colorHist);

        double bestCombined = -1.0;
        AlignmentScore bestScore = new AlignmentScore(0.0, 0.0);

        for (double[] sc : scales) {
            for (int jy = -1; jy <= 1; jy++) {
                for (int jx = -1; jx <= 1; jx++) {
                    AlignmentScore cur = evaluateTransformed(
                            in, t, sc[0], sc[1], jx, jy, hogSim, globalColorSim, aspectPenalty, pose.poseWeight);
                    double probe = cur.shapeScore * 0.8 + cur.colorScore * 0.2;
                    if (probe > bestCombined) {
                        bestCombined = probe;
                        bestScore = cur;
                    }
                }
            }
        }
        return bestScore;
    }

    private static AlignmentScore evaluateTransformed(ShapeGrid in, ShapeGrid t, double sx, double sy,
            int jx, int jy, double hogSim, double globalColorSim, double aspectPenalty, double poseWeight) {
        boolean[][] m = new boolean[16][16];
        boolean[][] mf = new boolean[16][16];
        int[][] col = new int[16][16];

        double icx = (in.x0 + in.x1) * 0.5;
        double icy = (in.y0 + in.y1) * 0.5;
        double tcx = (t.x0 + t.x1) * 0.5;
        double tcy = (t.y0 + t.y1) * 0.5;

        int cnt = 0;
        int filledCnt = 0;
        for (int y = in.y0; y <= in.y1; y++) {
            for (int x = in.x0; x <= in.x1; x++) {
                if (!in.filledMask[y][x]) {
                    continue;
                }
                int nx = (int) Math.round(tcx + (x - icx) * sx) + jx;
                int ny = (int) Math.round(tcy + (y - icy) * sy) + jy;
                if (nx < 0 || nx >= 16 || ny < 0 || ny >= 16) {
                    continue;
                }
                if (!mf[ny][nx]) {
                    mf[ny][nx] = true;
                    filledCnt++;
                }
                if (in.mask[y][x]) {
                    if (!m[ny][nx]) {
                        cnt++;
                    }
                    m[ny][nx] = true;
                    col[ny][nx] = in.color[y][x];
                }
            }
        }
        if (cnt == 0) {
            return new AlignmentScore(0.0, 0.0);
        }

        double[][] mEdt = new double[16][16];
        computeEdt(m, mEdt);

        // 1. 双向高斯软距离得分（前景掩码）
        final double invTwoSigma2 = 1.0 / (2.0 * 0.98 * 0.98);
        double inSoftHit = 0.0;
        double tSoftHit = 0.0;
        double colorSum = 0.0;
        int colorN = 0;

        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                if (m[y][x]) {
                    double d = t.edt[y][x];
                    inSoftHit += Math.exp(-(d * d) * invTwoSigma2);
                    double bestCol = 0.0;
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dx = -1; dx <= 1; dx++) {
                            int yy = y + dy;
                            int xx = x + dx;
                            if (yy >= 0 && yy < 16 && xx >= 0 && xx < 16 && t.mask[yy][xx]) {
                                bestCol = Math.max(bestCol, DrawingBoardPalette.colorSimilarityLab(col[y][x], t.color[yy][xx]));
                            }
                        }
                    }
                    if (bestCol > 0.0) {
                        colorSum += bestCol;
                        colorN++;
                    }
                }
                if (t.mask[y][x]) {
                    double d = mEdt[y][x];
                    tSoftHit += Math.exp(-(d * d) * invTwoSigma2);
                }
            }
        }

        double precRaw = inSoftHit / cnt;
        double recRaw = tSoftHit / t.count;
        double fRaw = (precRaw + recRaw > 1e-8) ? (2.0 * precRaw * recRaw / (precRaw + recRaw)) : 0.0;

        // 2. 闭合轮廓剪影得分（解决玩家只画外轮廓、内部留背景白的情况）
        double fSil = 0.0;
        if (filledCnt > 0 && t.filledCount > 0) {
            double[][] mfEdt = new double[16][16];
            computeEdt(mf, mfEdt);
            double silInHit = 0.0;
            double silTHit = 0.0;
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    if (mf[y][x]) {
                        double d = t.filledEdt[y][x];
                        silInHit += Math.exp(-(d * d) * invTwoSigma2);
                    }
                    if (t.filledMask[y][x]) {
                        double d = mfEdt[y][x];
                        silTHit += Math.exp(-(d * d) * invTwoSigma2);
                    }
                }
            }
            double precSil = silInHit / filledCnt;
            double recSil = silTHit / t.filledCount;
            fSil = (precSil + recSil > 1e-8) ? (2.0 * precSil * recSil / (precSil + recSil)) : 0.0;
        }

        double baseShape = Math.max(fRaw, fSil * 0.96);

        // 3. 密度一致性：抑制用一大块全填色糊弄细线条物品
        double sizeRatio = (double) Math.min(cnt, t.count) / Math.max(cnt, t.count);
        double densityFactor = fSil > fRaw ? (0.86 + 0.14 * Math.sqrt((double) Math.min(filledCnt, t.filledCount) / Math.max(filledCnt, t.filledCount)))
                : (0.82 + 0.18 * Math.sqrt(sizeRatio));

        double structureFactor = 0.88 + 0.12 * hogSim;
        double shapeScore = baseShape * densityFactor * structureFactor * aspectPenalty * poseWeight;

        double localColor = colorN > 0 ? colorSum / colorN : 0.25;
        double colorScore = localColor * 0.70 + globalColorSim * 0.30;
        return new AlignmentScore(Math.min(1.0, shapeScore), Math.min(1.0, colorScore));
    }

    private static double globalColorSimilarity(double[] histA, double[] histB) {
        double sum = 0.0;
        for (int i = 0; i < 16; i++) {
            if (histA[i] <= 1e-6) {
                continue;
            }
            double best = 0.0;
            for (int j = 0; j < 16; j++) {
                if (histB[j] > 1e-6) {
                    double sim = DrawingBoardPalette.colorSimilarityLab(i, j);
                    best += histB[j] * sim;
                }
            }
            sum += histA[i] * best;
        }
        return Math.max(0.0, Math.min(1.0, sum));
    }

    private int checkExactMatch(byte[][] inputPixels) {
        int bestCategory = UNKNOWN;
        int bestDiff = Integer.MAX_VALUE;
        for (CategoryEntry entry : ENTRIES_BY_ID.values()) {
            for (PreparedTemplate tpl : entry.templates) {
                int diff = 0;
                byte[][] pat = tpl.raw;
                for (int y = 0; y < 16 && diff <= 4; y++) {
                    for (int x = 0; x < 16 && diff <= 4; x++) {
                        int pc = pat[y][x] & 0xFF;
                        int ic = inputPixels[y][x] & 0xFF;
                        boolean pBg = (pc == DrawingBoardPalette.BACKGROUND_WHITE);
                        boolean iBg = (ic == DrawingBoardPalette.BACKGROUND_WHITE);
                        if (pBg && iBg) {
                            continue;
                        }
                        if (pBg != iBg) {
                            diff++;
                        } else if (DrawingBoardPalette.colorSimilarityLab(pc, ic) < 0.72) {
                            diff++;
                        }
                    }
                }
                if (diff <= 4 && diff < bestDiff) {
                    bestDiff = diff;
                    bestCategory = entry.categoryId;
                }
            }
        }
        return bestCategory;
    }

    private static byte[][] flipHorizontal(byte[][] src) {
        byte[][] out = DrawingBoardPalette.createEmptyCanvas();
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                out[y][15 - x] = src[y][x];
            }
        }
        return out;
    }

    private static byte[][] rotate90(byte[][] src, boolean cw) {
        byte[][] out = DrawingBoardPalette.createEmptyCanvas();
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                if (cw) {
                    out[x][15 - y] = src[y][x];
                } else {
                    out[15 - x][y] = src[y][x];
                }
            }
        }
        return out;
    }

    private static byte[][] rotateByAngle(byte[][] src, double deg) {
        double rad = Math.toRadians(deg);
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);
        byte[][] out = DrawingBoardPalette.createEmptyCanvas();
        double cx = 7.5;
        double cy = 7.5;
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                double dx = x - cx;
                double dy = y - cy;
                int sx = (int) Math.round(cx + dx * cos + dy * sin);
                int sy = (int) Math.round(cy - dx * sin + dy * cos);
                if (sx >= 0 && sx < 16 && sy >= 0 && sy < 16) {
                    out[y][x] = src[sy][sx];
                }
            }
        }
        return out;
    }

    private static int countForeground(byte[][] pixels) {
        int cnt = 0;
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                if ((pixels[y][x] & 0xFF) != DrawingBoardPalette.BACKGROUND_WHITE) {
                    cnt++;
                }
            }
        }
        return cnt;
    }

    // ==================== 静态及实例查询 API ====================

    public static @Nullable Item getItemForCategory(int category) {
        CategoryEntry entry = ENTRIES_BY_ID.get(category);
        if (entry == null) {
            return null;
        }
        if (entry.cachedItem == null) {
            entry.cachedItem = resolveRegisteredItem(entry.itemId);
        }
        return entry.cachedItem;
    }

    public static @Nullable ResourceLocation getItemIdForCategory(int category) {
        CategoryEntry entry = ENTRIES_BY_ID.get(category);
        return entry != null ? entry.itemId : null;
    }

    public static int getCategoryForItemId(@Nullable ResourceLocation itemId) {
        if (itemId == null) {
            return UNKNOWN;
        }
        Integer id = ID_TO_CATEGORY.get(itemId);
        return id != null ? id : UNKNOWN;
    }

    public static boolean isCustomEntry(int category) {
        CategoryEntry entry = ENTRIES_BY_ID.get(category);
        return entry != null && (!entry.builtIn || entry.customAdded);
    }

    public static boolean isBuiltInCategory(int category) {
        CategoryEntry entry = ENTRIES_BY_ID.get(category);
        return entry != null && entry.builtIn;
    }

    public static Component getCategoryDisplayName(int category) {
        Item item = getItemForCategory(category);
        if (item != null) {
            return item.getDescription();
        }
        ResourceLocation id = getItemIdForCategory(category);
        if (category >= CUSTOM_ID_BASE && id != null) {
            return Component.literal(id.toString());
        }
        return Component.translatable(getClosestCategoryTranslationKey(category));
    }

    public static String getClosestCategoryTranslationKey(int closestCategory) {
        return "starrailexpress.drawing_board.hint.category_" + closestCategory;
    }

    public static String getTranslationKey(int category) {
        if (category == UNKNOWN) {
            return "starrailexpress.drawing_board.recognize.unknown";
        }
        return "starrailexpress.drawing_board.recognize.item_" + category;
    }

    public static String getCategoryName(int category) {
        return getTranslationKey(category);
    }

    public static int getCategoryCount() {
        return ENTRIES_BY_ID.size();
    }

    public synchronized byte @Nullable [][] getPatternForCategory(int category) {
        CategoryEntry entry = ENTRIES_BY_ID.get(category);
        if (entry == null) {
            return null;
        }
        return DrawingBoardPalette.copyCanvas(entry.primaryPattern);
    }

    public synchronized int[] getAvailableCategories() {
        return ENTRIES_BY_ID.keySet().stream().mapToInt(Integer::intValue).toArray();
    }
}
