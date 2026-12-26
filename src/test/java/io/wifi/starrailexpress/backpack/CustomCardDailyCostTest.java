/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.wifi.starrailexpress.backpack;

import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** 自定义卡当日使用次数超过 5 次后消耗翻倍。 */
class CustomCardDailyCostTest {
    private static final long NOW = 1_800_000_000_000L;
    private static final long TODAY = CustomCardRolePool.dayIndex(NOW);

    @Test
    void firstFiveUsesPerDayCostOneThenEveryUseCostsTwo() {
        BackpackState state = BackpackState.createDefault().normalized();
        for (int used = 1; used <= BackpackManager.CUSTOM_CARD_DAILY_NORMAL_USES; used++) {
            assertEquals(1, BackpackManager.cardCost(state, FactionCardType.CUSTOM, NOW), "第 " + used + " 次仍为原价");
            assertEquals(used, state.addCustomCardDailyUse(TODAY, 1));
        }
        assertEquals(BackpackManager.CUSTOM_CARD_DOUBLED_COST, BackpackManager.cardCost(state, FactionCardType.CUSTOM, NOW));
        assertEquals(BackpackManager.CUSTOM_CARD_DOUBLED_COST, BackpackManager.cardCost(state, FactionCardType.CUSTOM, NOW + 60_000L));
        // 固定阵营卡不受自定义卡次数影响
        assertEquals(1, BackpackManager.cardCost(state, FactionCardType.KILLER, NOW));
        assertEquals(1, BackpackManager.cardCost(null, FactionCardType.CUSTOM, NOW));
    }

    @Test
    void refundRollsBackTheCountAndNextDayResets() {
        BackpackState state = BackpackState.createDefault().normalized();
        for (int i = 0; i < BackpackManager.CUSTOM_CARD_DAILY_NORMAL_USES; i++) {
            state.addCustomCardDailyUse(TODAY, 1);
        }
        assertEquals(BackpackManager.CUSTOM_CARD_DOUBLED_COST, BackpackManager.cardCost(state, FactionCardType.CUSTOM, NOW));

        // 退卡回滚一次后回到原价
        assertEquals(4, state.addCustomCardDailyUse(TODAY, -1));
        assertEquals(1, BackpackManager.cardCost(state, FactionCardType.CUSTOM, NOW));

        // 跨日后重新从 0 计，翻倍解除
        for (int i = 0; i < BackpackManager.CUSTOM_CARD_DAILY_NORMAL_USES; i++) {
            state.addCustomCardDailyUse(TODAY, 1);
        }
        long tomorrow = NOW + CustomCardRolePool.DAY_MS;
        assertEquals(0, state.customCardDailyUses(CustomCardRolePool.dayIndex(tomorrow)));
        assertEquals(1, BackpackManager.cardCost(state, FactionCardType.CUSTOM, tomorrow));
        assertEquals(1, state.addCustomCardDailyUse(CustomCardRolePool.dayIndex(tomorrow), 1));
        assertEquals(0, state.customCardDailyUses(TODAY));
    }

    @Test
    void countIsClampedAndCopied() {
        BackpackState state = BackpackState.createDefault().normalized();
        state.addCustomCardDailyUse(TODAY, -1);
        assertEquals(0, state.customCardDailyUses(TODAY));

        state.addCustomCardDailyUse(TODAY, 6);
        BackpackState copy = BackpackState.createDefault().normalized();
        copy.copyFrom(state);
        assertEquals(6, copy.customCardDailyUses(TODAY));
    }

    @Test
    void externalRefreshKeepsTheHigherCountOfTheSameDay() {
        BackpackState local = BackpackState.createDefault().normalized();
        BackpackState loaded = BackpackState.createDefault().normalized();
        local.addCustomCardDailyUse(TODAY, 5);
        loaded.addCustomCardDailyUse(TODAY, 3);

        BackpackManager.mergeExternalRefresh(local, loaded, Map.of(), 0, null, Map.of());

        assertEquals(5, loaded.customCardDailyUses(TODAY));

        // 数据库已进入新一天时，不把旧一天的次数带过去
        BackpackState nextDayLoaded = BackpackState.createDefault().normalized();
        nextDayLoaded.addCustomCardDailyUse(TODAY + 1, 1);
        BackpackManager.mergeExternalRefresh(local, nextDayLoaded, Map.of(), 0, null, Map.of());
        assertEquals(1, nextDayLoaded.customCardDailyUses(TODAY + 1));
        assertEquals(0, nextDayLoaded.customCardDailyUses(TODAY));
    }
}
