package net.exmo.sre.npc.data;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * NPC 交易配方：支持金币兑换物品、以物换物、物品换金币与附带函数/指令。
 */
public class NpcTradeOffer {
    public String id = "";
    public List<NpcItemSpec> costItems = new ArrayList<>();
    public int costCoins = 0;
    public List<NpcItemSpec> rewardItems = new ArrayList<>();
    public int rewardCoins = 0;
    public int maxUses = -1;
    public boolean oncePerPlayer = false;
    public String function = "";
    public String command = "";
    public String description = "";

    public void normalize() {
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString().substring(0, 8);
        } else {
            id = id.trim();
        }
        costItems = normalizeList(costItems);
        rewardItems = normalizeList(rewardItems);
        if (costCoins < 0) costCoins = 0;
        if (rewardCoins < 0) rewardCoins = 0;
        if (maxUses < -1) maxUses = -1;
        function = function == null ? "" : function.trim();
        command = command == null ? "" : command.trim();
        description = description == null ? "" : description.trim();
    }

    private static List<NpcItemSpec> normalizeList(List<NpcItemSpec> list) {
        List<NpcItemSpec> out = new ArrayList<>();
        if (list == null) return out;
        for (NpcItemSpec spec : list) {
            if (spec == null) continue;
            spec.normalize();
            if (!spec.isEmpty()) out.add(spec);
        }
        return out;
    }

    public NpcTradeOffer copy() {
        NpcTradeOffer c = new NpcTradeOffer();
        c.id = id;
        for (NpcItemSpec spec : costItems) c.costItems.add(spec.copy());
        c.costCoins = costCoins;
        for (NpcItemSpec spec : rewardItems) c.rewardItems.add(spec.copy());
        c.rewardCoins = rewardCoins;
        c.maxUses = maxUses;
        c.oncePerPlayer = oncePerPlayer;
        c.function = function;
        c.command = command;
        c.description = description;
        c.normalize();
        return c;
    }
}
