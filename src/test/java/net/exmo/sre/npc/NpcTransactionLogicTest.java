package net.exmo.sre.npc;

import net.exmo.sre.npc.runtime.NpcTransactionEngine;
import net.exmo.sre.npc.runtime.NpcTransactionEngine.PlanResult;
import net.exmo.sre.npc.runtime.NpcTransactionEngine.ResolvedSpec;
import net.exmo.sre.npc.runtime.NpcTransactionEngine.SlotView;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NpcTransactionLogicTest {

    private static List<SlotView> emptyInventory() {
        List<SlotView> slots = new ArrayList<>();
        for (int i = 0; i < 36; i++) {
            slots.add(new SlotView("", 0, 64));
        }
        return slots;
    }

    @Test
    void atomicBarterWithCoinsSucceedsAndUpdatesCounts() {
        List<SlotView> inv = emptyInventory();
        inv.set(0, new SlotView("minecraft:emerald", 5, 64));

        PlanResult res = NpcTransactionEngine.plan(
                inv,
                100,
                false,
                25,
                0,
                List.of(),
                List.of(new ResolvedSpec("minecraft:emerald", 3, 64, null)),
                List.of(new ResolvedSpec("minecraft:golden_apple", 2, 64, null)),
                0, -1, false, false, false
        );

        assertTrue(res.success());
        assertEquals(75, res.newCoins());
        assertEquals(2, res.afterCounts()[0]);
        assertEquals("minecraft:golden_apple", res.afterKeys()[1]);
        assertEquals(2, res.afterCounts()[1]);
    }

    @Test
    void rejectsWhenInventoryFullWithoutPartialMutation() {
        List<SlotView> inv = new ArrayList<>();
        for (int i = 0; i < 36; i++) {
            inv.add(new SlotView("minecraft:stone", 64, 64));
        }

        PlanResult res = NpcTransactionEngine.plan(
                inv,
                200,
                false,
                50,
                0,
                List.of(),
                List.of(),
                List.of(new ResolvedSpec("minecraft:diamond", 1, 64, null)),
                0, -1, false, false, false
        );

        assertFalse(res.success());
        assertEquals("npc.sre.trade.inventory_full", res.failReasonKey());
        assertEquals(200, res.newCoins());
    }

    @Test
    void enforcesNoCoinSystemMaxUsesAndOncePerPlayer() {
        List<SlotView> inv = emptyInventory();

        PlanResult noCoins = NpcTransactionEngine.plan(
                inv, 100, true, 10, 0,
                List.of(), List.of(), List.of(),
                0, -1, false, false, true);
        assertFalse(noCoins.success());
        assertEquals("npc.sre.trade.no_coin_system", noCoins.failReasonKey());

        PlanResult outOfStock = NpcTransactionEngine.plan(
                inv, 100, false, 10, 0,
                List.of(), List.of(), List.of(),
                3, 3, false, false, true);
        assertFalse(outOfStock.success());
        assertEquals("npc.sre.trade.out_of_stock", outOfStock.failReasonKey());

        PlanResult alreadyUsed = NpcTransactionEngine.plan(
                inv, 100, false, 10, 0,
                List.of(), List.of(), List.of(),
                1, -1, true, true, true);
        assertFalse(alreadyUsed.success());
        assertEquals("npc.sre.trade.already_used", alreadyUsed.failReasonKey());
    }
}
