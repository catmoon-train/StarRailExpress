package net.exmo.sre.npc.data;

import java.util.Objects;

/**
 * 纯数据的 NPC 物品描述（不依赖 Minecraft 注册表初始化，便于序列化与单测）。
 */
public class NpcItemSpec {
    public String itemId = "";
    public int count = 1;
    public String customItemId = "";
    public String stackJson = "";

    public NpcItemSpec() {
    }

    public NpcItemSpec(String itemId, int count) {
        this.itemId = itemId;
        this.count = count;
        normalize();
    }

    public static NpcItemSpec custom(String customItemId, int count) {
        NpcItemSpec spec = new NpcItemSpec();
        spec.customItemId = customItemId;
        spec.count = count;
        spec.normalize();
        return spec;
    }

    public void normalize() {
        itemId = itemId == null ? "" : itemId.trim();
        customItemId = customItemId == null ? "" : customItemId.trim().toLowerCase(java.util.Locale.ROOT);
        stackJson = stackJson == null ? "" : stackJson.trim();
        if (count < 1) count = 1;
        if (count > 64) count = 64;
    }

    public boolean isEmpty() {
        return (itemId == null || itemId.isBlank())
                && (customItemId == null || customItemId.isBlank())
                && (stackJson == null || stackJson.isBlank());
    }

    public NpcItemSpec copy() {
        NpcItemSpec c = new NpcItemSpec();
        c.itemId = this.itemId;
        c.count = this.count;
        c.customItemId = this.customItemId;
        c.stackJson = this.stackJson;
        c.normalize();
        return c;
    }

    public String displayKey() {
        if (customItemId != null && !customItemId.isBlank()) {
            return "custom:" + customItemId;
        }
        return itemId == null ? "" : itemId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof NpcItemSpec that)) return false;
        return count == that.count
                && Objects.equals(itemId, that.itemId)
                && Objects.equals(customItemId, that.customItemId)
                && Objects.equals(stackJson, that.stackJson);
    }

    @Override
    public int hashCode() {
        return Objects.hash(itemId, count, customItemId, stackJson);
    }
}
