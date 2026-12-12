package io.wifi.starrailexpress.game.modes.funny.wheelchair_war;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.*;

/**
 * 矩形战备网格（用于战备仓库与战备背包）。
 * <p>
 * 配重到占格的映射规则：奇数重量向下取整为偶数（1 保留为 1），再分解为最接近正方形的 m * n 矩形。
 */
public final class StashGrid {
    public static final int WAREHOUSE_COLS = 10;
    public static final int WAREHOUSE_ROWS = 12;
    public static final int BACKPACK_COLS = 8;
    public static final int BACKPACK_ROWS = 6;

    private final int cols;
    private final int rows;
    private final List<StashGridItem> items = new ArrayList<>();

    public StashGrid(int cols, int rows) {
        if (cols < 1 || rows < 1) {
            throw new IllegalArgumentException("Grid size must be positive");
        }
        this.cols = cols;
        this.rows = rows;
    }

    public int cols() {
        return cols;
    }

    public int rows() {
        return rows;
    }

    public List<StashGridItem> items() {
        return Collections.unmodifiableList(items);
    }

    public void clear() {
        items.clear();
    }

    /**
     * 根据配重计算占用矩形 (m, n)。奇数重量向下取整（1 保持 1x1）。
     */
    public static int[] dimensionsForWeight(int weight) {
        int area = weight <= 1 ? 1 : (weight / 2) * 2;
        int n = (int) Math.sqrt(area);
        while (n > 1 && area % n != 0) {
            n--;
        }
        int m = area / n;
        return new int[]{m, n};
    }

    public boolean canPlace(int x, int y, int w, int h, String ignoreEntryId) {
        if (w < 1 || h < 1 || x < 0 || y < 0 || x + w > cols || y + h > rows) {
            return false;
        }
        for (StashGridItem other : items) {
            if (ignoreEntryId != null && ignoreEntryId.equals(other.entryId())) {
                continue;
            }
            boolean overlapX = x < other.x() + other.width() && x + w > other.x();
            boolean overlapY = y < other.y() + other.height() && y + h > other.y();
            if (overlapX && overlapY) {
                return false;
            }
        }
        return true;
    }

    /**
     * 查找首个可放入的位置（若原方向放不下，且 m != n，自动尝试旋转 90 度）。
     */
    public int[] findFirstFit(int w, int h) {
        for (int y = 0; y <= rows - h; y++) {
            for (int x = 0; x <= cols - w; x++) {
                if (canPlace(x, y, w, h, null)) {
                    return new int[]{x, y, w, h};
                }
            }
        }
        if (w != h) {
            for (int y = 0; y <= rows - w; y++) {
                for (int x = 0; x <= cols - h; x++) {
                    if (canPlace(x, y, h, w, null)) {
                        return new int[]{x, y, h, w};
                    }
                }
            }
        }
        return null;
    }

    public StashGridItem placeAuto(String itemId, int count, String stackJson, int weight) {
        int[] dims = dimensionsForWeight(weight);
        int[] fit = findFirstFit(dims[0], dims[1]);
        if (fit == null) {
            return null;
        }
        StashGridItem item = new StashGridItem(
                UUID.randomUUID().toString(),
                itemId,
                Math.max(1, count),
                stackJson == null ? "" : stackJson,
                fit[0], fit[1], fit[2], fit[3]
        );
        items.add(item);
        return item;
    }

    public StashGridItem placeExisting(StashGridItem item) {
        if (item == null) return null;
        int[] fit = findFirstFit(item.width(), item.height());
        if (fit == null) {
            return null;
        }
        StashGridItem placed = item.withPosition(fit[0], fit[1], fit[2], fit[3]);
        items.add(placed);
        return placed;
    }

    public StashGridItem find(String entryId) {
        for (StashGridItem item : items) {
            if (item.entryId().equals(entryId)) {
                return item;
            }
        }
        return null;
    }

    public StashGridItem remove(String entryId) {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).entryId().equals(entryId)) {
                return items.remove(i);
            }
        }
        return null;
    }

    /**
     * 将当前网格内的物品迁移到目标网格，若目标已满则原子回滚。
     */
    public boolean moveItemTo(String entryId, StashGrid target) {
        StashGridItem removed = remove(entryId);
        if (removed == null) {
            return false;
        }
        if (target.placeExisting(removed) != null) {
            return true;
        }
        items.add(removed);
        return false;
    }

    public JsonObject toJson() {
        JsonObject root = new JsonObject();
        root.addProperty("cols", cols);
        root.addProperty("rows", rows);
        JsonArray arr = new JsonArray();
        for (StashGridItem item : items) {
            JsonObject obj = new JsonObject();
            obj.addProperty("entryId", item.entryId());
            obj.addProperty("itemId", item.itemId());
            obj.addProperty("count", item.count());
            obj.addProperty("stackJson", item.stackJson());
            obj.addProperty("x", item.x());
            obj.addProperty("y", item.y());
            obj.addProperty("width", item.width());
            obj.addProperty("height", item.height());
            arr.add(obj);
        }
        root.add("items", arr);
        return root;
    }

    public static StashGrid fromJson(JsonObject root, int defaultCols, int defaultRows) {
        int c = root != null && root.has("cols") ? Math.max(1, root.get("cols").getAsInt()) : defaultCols;
        int r = root != null && root.has("rows") ? Math.max(1, root.get("rows").getAsInt()) : defaultRows;
        StashGrid grid = new StashGrid(c, r);
        if (root != null && root.has("items") && root.get("items").isJsonArray()) {
            for (JsonElement el : root.getAsJsonArray("items")) {
                if (!el.isJsonObject()) continue;
                JsonObject obj = el.getAsJsonObject();
                String entryId = obj.has("entryId") ? obj.get("entryId").getAsString() : UUID.randomUUID().toString();
                String itemId = obj.has("itemId") ? obj.get("itemId").getAsString() : "";
                int count = obj.has("count") ? Math.max(1, obj.get("count").getAsInt()) : 1;
                String stackJson = obj.has("stackJson") ? obj.get("stackJson").getAsString() : "";
                int x = obj.has("x") ? obj.get("x").getAsInt() : 0;
                int y = obj.has("y") ? obj.get("y").getAsInt() : 0;
                int w = obj.has("width") ? Math.max(1, obj.get("width").getAsInt()) : 1;
                int h = obj.has("height") ? Math.max(1, obj.get("height").getAsInt()) : 1;
                if (itemId.isEmpty()) continue;
                StashGridItem item = new StashGridItem(entryId, itemId, count, stackJson, x, y, w, h);
                if (grid.canPlace(x, y, w, h, null)) {
                    grid.items.add(item);
                } else {
                    grid.placeExisting(item);
                }
            }
        }
        return grid;
    }
}
