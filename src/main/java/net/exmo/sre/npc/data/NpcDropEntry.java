package net.exmo.sre.npc.data;

/**
 * NPC 死亡掉落条目。
 */
public class NpcDropEntry {
    public NpcItemSpec item = new NpcItemSpec();
    public double chance = 1.0;
    public int minCount = 1;
    public int maxCount = 1;

    public NpcDropEntry() {
    }

    public void normalize() {
        if (item == null) item = new NpcItemSpec();
        item.normalize();
        if (Double.isNaN(chance) || chance < 0.0) chance = 0.0;
        if (chance > 1.0) chance = 1.0;
        if (minCount < 1) minCount = 1;
        if (maxCount < minCount) maxCount = minCount;
        if (maxCount > 64) maxCount = 64;
    }

    public NpcDropEntry copy() {
        NpcDropEntry c = new NpcDropEntry();
        c.item = item == null ? new NpcItemSpec() : item.copy();
        c.chance = chance;
        c.minCount = minCount;
        c.maxCount = maxCount;
        c.normalize();
        return c;
    }
}
