package io.wifi.starrailexpress.settlement;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static io.wifi.starrailexpress.settlement.MvpScoreTracker.Camp.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** MVP 评分口径回归：击杀按真实阵营分档，购物分按消耗的货币折算。 */
class MvpScoreTrackerTest {
    @Test
    void civilianSideKillsAreClassifiedByRealFaction() {
        assertEquals(MvpScoreTracker.KillKind.FRIENDLY, MvpScoreTracker.classify(CIVILIAN, CIVILIAN));
        assertEquals(MvpScoreTracker.KillKind.FRIENDLY, MvpScoreTracker.classify(CIVILIAN, SHERIFF));
        assertEquals(MvpScoreTracker.KillKind.FRIENDLY, MvpScoreTracker.classify(SHERIFF, CIVILIAN));
        assertEquals(MvpScoreTracker.KillKind.FRIENDLY, MvpScoreTracker.classify(SHERIFF, SHERIFF));
        assertEquals(MvpScoreTracker.KillKind.NORMAL, MvpScoreTracker.classify(CIVILIAN, INNOCENT_NEUTRAL));
        assertEquals(MvpScoreTracker.KillKind.ELITE, MvpScoreTracker.classify(CIVILIAN, KILLER));
        assertEquals(MvpScoreTracker.KillKind.ELITE, MvpScoreTracker.classify(SHERIFF, KILLER_NEUTRAL));
        assertEquals(MvpScoreTracker.KillKind.ELITE, MvpScoreTracker.classify(CIVILIAN, NEUTRAL_OTHER));
    }

    @Test
    void killerSideKillsAreClassifiedByRealFaction() {
        assertEquals(MvpScoreTracker.KillKind.FRIENDLY, MvpScoreTracker.classify(KILLER, KILLER));
        assertEquals(MvpScoreTracker.KillKind.NORMAL, MvpScoreTracker.classify(KILLER, KILLER_NEUTRAL));
        assertEquals(MvpScoreTracker.KillKind.ELITE, MvpScoreTracker.classify(KILLER, CIVILIAN));
        assertEquals(MvpScoreTracker.KillKind.ELITE, MvpScoreTracker.classify(KILLER, SHERIFF));
        assertEquals(MvpScoreTracker.KillKind.ELITE, MvpScoreTracker.classify(KILLER, INNOCENT_NEUTRAL));
        assertEquals(MvpScoreTracker.KillKind.ELITE, MvpScoreTracker.classify(KILLER, NEUTRAL_OTHER));
    }

    @Test
    void neutralKillsNeverBonusOrPenalise() {
        for (var killer : new MvpScoreTracker.Camp[]{INNOCENT_NEUTRAL, KILLER_NEUTRAL, NEUTRAL_OTHER}) {
            for (var victim : MvpScoreTracker.Camp.values()) {
                assertEquals(MvpScoreTracker.KillKind.NORMAL, MvpScoreTracker.classify(killer, victim));
            }
        }
    }

    @Test
    void purchasePointsFollowCurrencyThresholds() {
        assertEquals(0, MvpScoreTracker.purchasePoints(174, 3));
        assertEquals(2, MvpScoreTracker.purchasePoints(175, 4));
        assertEquals(4, MvpScoreTracker.purchasePoints(500, 9));
        assertEquals(0, MvpScoreTracker.purchasePoints(-100, -1));
    }

    @Test
    void scoreAddsKillTiersAndPurchasePoints() {
        UUID id = new UUID(0, 1);
        var actor = new SettlementSnapshot.Actor(id, "a", "wathe:killer", 0, true, false, true,
                2, 1, 1, 99, 4, 3, true);
        // 高价值 2×5 + 普通 1×3 + 误杀 1×(-5) = 8；杀手不计任务；技能 4/2=2；购物 3；存活 2。
        assertEquals(8, actor.killPoints());
        assertEquals(15, actor.score());
        assertEquals(3, actor.creditedKills());
    }

    @Test
    void killCountersAreRecordedPerKind() {
        UUID killer = UUID.randomUUID();
        // 职业为 null 时按未归类中立处理：只算普通击杀，不会被误判成误杀或高价值。
        MvpScoreTracker.recordKill(killer, null, null);
        assertEquals(1, MvpScoreTracker.killsOf(killer).normal());
        MvpScoreTracker.clear();
        assertEquals(0, MvpScoreTracker.killsOf(killer).normal());
    }
}
