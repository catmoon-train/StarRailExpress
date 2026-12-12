package net.exmo.sre.npc.runtime;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import net.exmo.sre.npc.data.NpcItemSpec;
import net.exmo.sre.npc.data.NpcTradeOffer;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 原子化 NPC 交易与对话兑换引擎（先完整校验条件、金币与背包，再统一变更）。
 */
public final class NpcTransactionEngine {

    public static final int INVENTORY_SLOTS = 36;

    /** 纯数据结构：槽位快照 */
    public static final class SlotView {
        public final String key;
        public final int count;
        public final int maxStack;

        public SlotView(String key, int count, int maxStack) {
            this.key = key == null ? "" : key;
            this.count = Math.max(0, count);
            this.maxStack = Math.max(1, maxStack);
        }
    }

    /** 抽象物品输入/输出需求（纯测试与服务端共用） */
    public static final class ResolvedSpec {
        public final String key;
        public final int count;
        public final int maxStack;
        public final NpcItemSpec source;

        public ResolvedSpec(String key, int count, int maxStack, NpcItemSpec source) {
            this.key = key == null ? "" : key;
            this.count = Math.max(0, count);
            this.maxStack = Math.max(1, maxStack);
            this.source = source;
        }
    }

    public record PlanResult(
            boolean success,
            String failReasonKey,
            int newCoins,
            int[] afterCounts,
            String[] afterKeys,
            List<ResolvedSpec> overflowItems
    ) {
    }

    /** 记录每次对局/常驻 NPC 的限购与一次性选项状态 */
    private static final Map<String, Integer> offerGlobalUses = new HashMap<>();
    private static final Map<String, Set<UUID>> offerPlayerUses = new HashMap<>();

    private NpcTransactionEngine() {
    }

    public static void clearAllUsageLedgers() {
        offerGlobalUses.clear();
        offerPlayerUses.clear();
    }

    public static void clearScopeLedger(String scopeKey) {
        if (scopeKey == null || scopeKey.isEmpty()) return;
        String prefix = scopeKey + "|";
        offerGlobalUses.keySet().removeIf(k -> k.startsWith(prefix));
        offerPlayerUses.keySet().removeIf(k -> k.startsWith(prefix));
    }

    public static String ledgerKey(String scopeKey, String entryId) {
        return (scopeKey == null ? "" : scopeKey) + "|" + (entryId == null ? "" : entryId);
    }

    public static int getGlobalUses(String key) {
        return offerGlobalUses.getOrDefault(key, 0);
    }

    public static boolean hasPlayerUsed(String key, UUID playerUuid) {
        Set<UUID> set = offerPlayerUses.get(key);
        return set != null && set.contains(playerUuid);
    }

    public static void recordUse(String key, UUID playerUuid) {
        offerGlobalUses.merge(key, 1, Integer::sum);
        if (playerUuid != null) {
            offerPlayerUses.computeIfAbsent(key, k -> new HashSet<>()).add(playerUuid);
        }
    }

    /**
     * 纯逻辑原子事务规划器（不依赖 Minecraft 运行时，可直接用 JUnit 覆盖）。
     */
    public static PlanResult plan(
            List<SlotView> slots,
            int playerCoins,
            boolean hasNoCoinSystem,
            int costCoins,
            int rewardCoins,
            List<ResolvedSpec> requiredItems,
            List<ResolvedSpec> costItems,
            List<ResolvedSpec> rewardItems,
            int usedCount,
            int maxUses,
            boolean playerAlreadyUsed,
            boolean oncePerPlayer,
            boolean dropOverflow
    ) {
        if (maxUses >= 0 && usedCount >= maxUses) {
            return fail("npc.sre.trade.out_of_stock", playerCoins, slots);
        }
        if (oncePerPlayer && playerAlreadyUsed) {
            return fail("npc.sre.trade.already_used", playerCoins, slots);
        }
        if (hasNoCoinSystem && (costCoins > 0 || rewardCoins > 0)) {
            return fail("npc.sre.trade.no_coin_system", playerCoins, slots);
        }
        if (costCoins > 0 && playerCoins < costCoins) {
            return fail("npc.sre.trade.not_enough_coins", playerCoins, slots);
        }

        int slotCount = slots.size();
        String[] keys = new String[slotCount];
        int[] counts = new int[slotCount];
        int[] maxStacks = new int[slotCount];
        for (int i = 0; i < slotCount; i++) {
            SlotView sv = slots.get(i);
            keys[i] = sv.key;
            counts[i] = sv.count;
            maxStacks[i] = sv.maxStack;
        }

        // 1. 仅校验（不消耗）的物品
        if (requiredItems != null) {
            Map<String, Integer> reqTotals = aggregateCounts(requiredItems);
            for (var e : reqTotals.entrySet()) {
                if (countMatching(keys, counts, e.getKey()) < e.getValue()) {
                    return fail("npc.sre.trade.missing_items", playerCoins, slots);
                }
            }
        }

        // 2. 校验并模拟扣除消耗物品
        if (costItems != null) {
            Map<String, Integer> costTotals = aggregateCounts(costItems);
            for (var e : costTotals.entrySet()) {
                if (countMatching(keys, counts, e.getKey()) < e.getValue()) {
                    return fail("npc.sre.trade.missing_items", playerCoins, slots);
                }
            }
            for (ResolvedSpec spec : costItems) {
                if (spec.key.isEmpty() || spec.count <= 0) continue;
                int remaining = spec.count;
                for (int i = 0; i < slotCount && remaining > 0; i++) {
                    if (spec.key.equals(keys[i]) && counts[i] > 0) {
                        int take = Math.min(remaining, counts[i]);
                        counts[i] -= take;
                        remaining -= take;
                        if (counts[i] == 0) {
                            keys[i] = "";
                            maxStacks[i] = 64;
                        }
                    }
                }
            }
        }

        // 3. 模拟放入奖励物品（优先堆叠现有格子，再占用空格）
        List<ResolvedSpec> overflow = new ArrayList<>();
        if (rewardItems != null) {
            for (ResolvedSpec reward : rewardItems) {
                if (reward.key.isEmpty() || reward.count <= 0) continue;
                int remaining = reward.count;
                int stackCap = Math.max(1, reward.maxStack);
                for (int i = 0; i < slotCount && remaining > 0; i++) {
                    if (reward.key.equals(keys[i]) && counts[i] > 0 && counts[i] < stackCap) {
                        int add = Math.min(remaining, stackCap - counts[i]);
                        counts[i] += add;
                        remaining -= add;
                    }
                }
                for (int i = 0; i < slotCount && remaining > 0; i++) {
                    if (keys[i].isEmpty() || counts[i] <= 0) {
                        int add = Math.min(remaining, stackCap);
                        keys[i] = reward.key;
                        counts[i] = add;
                        maxStacks[i] = stackCap;
                        remaining -= add;
                    }
                }
                if (remaining > 0) {
                    if (!dropOverflow) {
                        return fail("npc.sre.trade.inventory_full", playerCoins, slots);
                    }
                    overflow.add(new ResolvedSpec(reward.key, remaining, stackCap, reward.source));
                }
            }
        }

        long newBalanceLong = (long) playerCoins - Math.max(0, costCoins) + Math.max(0, rewardCoins);
        int newBalance = (int) Math.max(0L, Math.min(Integer.MAX_VALUE, newBalanceLong));
        return new PlanResult(true, "", newBalance, counts, keys, overflow);
    }

    private static PlanResult fail(String reasonKey, int coins, List<SlotView> slots) {
        return new PlanResult(false, reasonKey, coins, new int[0], new String[0], List.of());
    }

    private static Map<String, Integer> aggregateCounts(List<ResolvedSpec> specs) {
        Map<String, Integer> totals = new LinkedHashMap<>();
        for (ResolvedSpec spec : specs) {
            if (spec == null || spec.key.isEmpty() || spec.count <= 0) continue;
            totals.merge(spec.key, spec.count, Integer::sum);
        }
        return totals;
    }

    private static int countMatching(String[] keys, int[] counts, String targetKey) {
        int sum = 0;
        for (int i = 0; i < keys.length; i++) {
            if (targetKey.equals(keys[i])) {
                sum += counts[i];
            }
        }
        return sum;
    }

    public static boolean hasNoCoinSystem(ServerPlayer player) {
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(player.level());
        SRERole role = game.getRole(player);
        return role != null && role.hasNoCoinSystem();
    }

    public static int getPlayerCoins(ServerPlayer player) {
        return SREPlayerShopComponent.KEY.get(player).balance;
    }

    public static PlanResult checkTradeEligibility(ServerPlayer player, String scopeKey, NpcTradeOffer offer, boolean dropOverflow) {
        String key = ledgerKey(scopeKey, offer.id);
        return checkSpecs(
                player,
                offer.costCoins,
                offer.rewardCoins,
                List.of(),
                offer.costItems,
                offer.rewardItems,
                getGlobalUses(key),
                offer.maxUses,
                hasPlayerUsed(key, player.getUUID()),
                offer.oncePerPlayer,
                dropOverflow
        );
    }

    public static PlanResult checkSpecs(
            ServerPlayer player,
            int costCoins,
            int rewardCoins,
            List<NpcItemSpec> requiredItems,
            List<NpcItemSpec> costItems,
            List<NpcItemSpec> rewardItems,
            int usedCount,
            int maxUses,
            boolean playerAlreadyUsed,
            boolean oncePerPlayer,
            boolean dropOverflow
    ) {
        HolderLookup.Provider registries = player.registryAccess();
        Inventory inv = player.getInventory();
        List<SlotView> views = new ArrayList<>(INVENTORY_SLOTS);
        for (int i = 0; i < INVENTORY_SLOTS; i++) {
            ItemStack st = inv.items.get(i);
            views.add(new SlotView(
                    NpcItemStackHelper.inventoryKey(st, registries),
                    st.isEmpty() ? 0 : st.getCount(),
                    st.isEmpty() ? 64 : st.getMaxStackSize()
            ));
        }

        return plan(
                views,
                getPlayerCoins(player),
                hasNoCoinSystem(player),
                costCoins,
                rewardCoins,
                resolveSpecs(requiredItems, registries),
                resolveSpecs(costItems, registries),
                resolveSpecs(rewardItems, registries),
                usedCount,
                maxUses,
                playerAlreadyUsed,
                oncePerPlayer,
                dropOverflow
        );
    }

    public static PlanResult executeForPlayer(
            ServerPlayer player,
            String ledgerKey,
            int costCoins,
            int rewardCoins,
            List<NpcItemSpec> requiredItems,
            List<NpcItemSpec> costItems,
            List<NpcItemSpec> rewardItems,
            int maxUses,
            boolean oncePerPlayer,
            boolean dropOverflow
    ) {
        int used = ledgerKey == null ? 0 : getGlobalUses(ledgerKey);
        boolean alreadyUsed = ledgerKey != null && hasPlayerUsed(ledgerKey, player.getUUID());
        PlanResult result = checkSpecs(
                player, costCoins, rewardCoins,
                requiredItems, costItems, rewardItems,
                used, maxUses, alreadyUsed, oncePerPlayer, dropOverflow
        );
        if (!result.success()) {
            return result;
        }

        HolderLookup.Provider registries = player.registryAccess();
        Inventory inv = player.getInventory();

        // 1. 扣除消耗物品
        if (costItems != null) {
            for (NpcItemSpec spec : costItems) {
                if (spec == null || spec.isEmpty()) continue;
                int remaining = spec.count;
                for (int i = 0; i < INVENTORY_SLOTS && remaining > 0; i++) {
                    ItemStack st = inv.items.get(i);
                    if (NpcItemStackHelper.matches(st, spec, registries)) {
                        int take = Math.min(remaining, st.getCount());
                        st.shrink(take);
                        remaining -= take;
                    }
                }
            }
        }

        // 2. 发放奖励物品（溢出且允许时安全掉落在玩家脚边）
        if (rewardItems != null) {
            for (NpcItemSpec spec : rewardItems) {
                if (spec == null || spec.isEmpty()) continue;
                ItemStack toGive = NpcItemStackHelper.toItemStack(spec, registries);
                if (toGive.isEmpty()) continue;
                if (!inv.add(toGive) && !toGive.isEmpty()) {
                    ItemEntity drop = player.drop(toGive, false);
                    if (drop != null) {
                        drop.setNoPickUpDelay();
                    }
                }
            }
        }

        // 3. 结算金币
        if (costCoins > 0 || rewardCoins > 0) {
            SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
            if (costCoins > 0) {
                shop.setBalance(Math.max(0, shop.balance - costCoins));
            }
            if (rewardCoins > 0) {
                shop.addToBalance(rewardCoins);
            }
        }

        inv.setChanged();
        player.inventoryMenu.broadcastChanges();

        if (ledgerKey != null && !ledgerKey.isEmpty()) {
            recordUse(ledgerKey, player.getUUID());
        }
        return result;
    }

    public static void notifyFailure(ServerPlayer player, String reasonKey) {
        if (player == null || reasonKey == null || reasonKey.isEmpty()) return;
        player.displayClientMessage(Component.translatable(reasonKey).withStyle(net.minecraft.ChatFormatting.RED), true);
    }

    private static List<ResolvedSpec> resolveSpecs(List<NpcItemSpec> specs, HolderLookup.Provider registries) {
        List<ResolvedSpec> out = new ArrayList<>();
        if (specs == null) return out;
        for (NpcItemSpec spec : specs) {
            if (spec == null || spec.isEmpty()) continue;
            spec.normalize();
            ItemStack sample = NpcItemStackHelper.toItemStack(spec, registries);
            int maxStack = sample.isEmpty() ? 64 : sample.getMaxStackSize();
            out.add(new ResolvedSpec(NpcItemStackHelper.specKey(spec, registries), spec.count, maxStack, spec));
        }
        return out;
    }
}
