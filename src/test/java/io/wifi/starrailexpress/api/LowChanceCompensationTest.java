package io.wifi.starrailexpress.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * 低概率补偿自检：倍率随概率单调、冷却至少隔一局、同局复用一次发放、每职业独立、清空后旧记录失效。
 */
class LowChanceCompensationTest {

    private static final int NEVER = LowChanceCompensation.NEVER_GRANTED;

    @BeforeEach
    void reset() {
        LowChanceCompensation.resetAll();
    }

    @Test
    void multiplierGrowsAsChanceShrinksAndIsCapped() {
        // 概率越小 → 倍率越高
        assertTrue(LowChanceCompensation.multiplierOf(5000) < LowChanceCompensation.multiplierOf(2000));
        assertTrue(LowChanceCompensation.multiplierOf(2000) < LowChanceCompensation.multiplierOf(1000));
        assertTrue(LowChanceCompensation.multiplierOf(1000) < LowChanceCompensation.multiplierOf(500));
        // 20% → 5 倍
        assertEquals(5.0F, LowChanceCompensation.multiplierOf(2000), 1.0e-6F);
        // 封顶档 = 启用概率 1%（万分比 100）对应的 100 倍；低于 1% 的倍率与 1% 完全一致
        assertEquals(100.0F, LowChanceCompensation.multiplierOf(LowChanceCompensation.CAP_CHANCE), 1.0e-6F);
        assertEquals(LowChanceCompensation.multiplierOf(LowChanceCompensation.CAP_CHANCE),
                LowChanceCompensation.multiplierOf(10), 1.0e-6F);
        assertEquals(LowChanceCompensation.multiplierOf(LowChanceCompensation.CAP_CHANCE),
                LowChanceCompensation.multiplierOf(1), 1.0e-6F);
        assertTrue(LowChanceCompensation.multiplierOf(500) < LowChanceCompensation.multiplierOf(100));
        assertEquals(1.0F, LowChanceCompensation.multiplierOf(10000), 1.0e-6F);
        assertEquals(1.0F, LowChanceCompensation.multiplierOf(0), 1.0e-6F);
        assertEquals(1.0F, LowChanceCompensation.multiplierOf(-1), 1.0e-6F);
    }

    @Test
    void cooldownGrowsAsChanceShrinksAndNeverAllowsBackToBackGrants() {
        for (int chance = 1; chance < LowChanceCompensation.FULL_CHANCE; chance += 137) {
            assertTrue(LowChanceCompensation.cooldownOf(chance) >= 6,
                    "任何有概率门槛的职业，补偿后至少隔 6 局，chance=" + chance);
        }
        // 50% / 20% 这类中等概率同样被拉到 6 局下限，避免补偿把出现频次拉高
        assertEquals(6, LowChanceCompensation.cooldownOf(5000));
        assertEquals(6, LowChanceCompensation.cooldownOf(2000));
        assertTrue(LowChanceCompensation.cooldownOf(2000) < LowChanceCompensation.cooldownOf(1000));
        assertEquals(9, LowChanceCompensation.cooldownOf(1000));
        assertTrue(LowChanceCompensation.cooldownOf(1000) < LowChanceCompensation.cooldownOf(500));
        assertEquals(19, LowChanceCompensation.cooldownOf(500));
        // 冷却同样封顶在 1% 那一档（99 局）：低于 1% 的概率与 1% 完全等价
        assertEquals(99, LowChanceCompensation.cooldownOf(LowChanceCompensation.CAP_CHANCE));
        assertEquals(99, LowChanceCompensation.cooldownOf(50));
        assertEquals(99, LowChanceCompensation.cooldownOf(1));
    }

    @Test
    void grantOncePerRoundThenLockedOutDuringCooldown() {
        int chance = 2000; // 20% → 5 倍；冷却 4 局但受 6 局下限约束 → 实际 6 局

        assertTrue(LowChanceCompensation.shouldGrant(NEVER, chance, 1));
        // 同一局再次查询（多个阵营池 / 多次建池）：复用同一次发放，不重复计数
        assertTrue(LowChanceCompensation.shouldGrant(1, chance, 1));
        // 冷却期内（第 2~7 局）不再补偿
        for (int round = 2; round <= 7; round++) {
            assertFalse(LowChanceCompensation.shouldGrant(1, chance, round), "第 " + round + " 局应仍在冷却");
        }
        // 第 8 局（1 + 1 + 冷却 6）才恢复发放
        assertTrue(LowChanceCompensation.shouldGrant(1, chance, 8));
    }

    @Test
    void grantsAreIndependentPerRole() {
        // 职业 A 在第 1 局发放 → 第 2 局仍在冷却
        assertTrue(LowChanceCompensation.shouldGrant(NEVER, 2000, 1));
        assertFalse(LowChanceCompensation.shouldGrant(1, 2000, 2));
        // 职业 B 从未发放、概率更低 → 同一局依然可以发放（每职业独立）
        assertTrue(LowChanceCompensation.shouldGrant(NEVER, 500, 2));
        assertEquals(20.0F, LowChanceCompensation.multiplierOf(500), 1.0e-6F);
    }

    @Test
    void resetAllInvalidatesOldGrantsWithoutTouchingRoles() {
        // 清空（服务器重启 / 停服）只是把局序号整体跳过最长冷却窗口 + 1
        int gap = LowChanceCompensation.cooldownOf(1) + 1;

        LowChanceCompensation.resetAll();
        int round = LowChanceCompensation.currentRound();
        // 清空前刚发放过的记录（旧局号 = round - gap）必须已经落在冷却窗口之外
        int staleGrant = round - gap;
        for (int chance : new int[] { 2000, 1000, 500, 1 }) {
            assertTrue(LowChanceCompensation.shouldGrant(staleGrant, chance, round),
                    "清空后旧记录必须自动失效，chance=" + chance);
        }
        // 对照：紧邻的上一局（差值 1）对极低概率职业仍然在冷却内
        assertFalse(LowChanceCompensation.shouldGrant(round - 1, 1, round));
    }

    @Test
    void belowOnePercentBehavesExactlyLikeOnePercent() {
        int onePercent = LowChanceCompensation.CAP_CHANCE;
        int belowOnePercent = 1;
        // 权重倍率与冷却都只封顶到 1% 那一档，低于 1% 不再有额外收益
        assertEquals(LowChanceCompensation.multiplierOf(onePercent),
                LowChanceCompensation.multiplierOf(belowOnePercent), 1.0e-6F);
        assertEquals(LowChanceCompensation.cooldownOf(onePercent),
                LowChanceCompensation.cooldownOf(belowOnePercent));
        // 第 1 局拿到补偿后：第 2~100 局即使又摇中启用概率也不再补偿，第 101 局才重新提升权重
        for (int round = 2; round <= 100; round++) {
            assertFalse(LowChanceCompensation.shouldGrant(1, onePercent, round), "第 " + round + " 局应仍在冷却");
        }
        assertTrue(LowChanceCompensation.shouldGrant(1, onePercent, 101));
    }

    @Test
    void advanceRoundIsOneStepPerGame() {
        int before = LowChanceCompensation.currentRound();
        LowChanceCompensation.advanceRound();
        assertEquals(before + 1, LowChanceCompensation.currentRound());
        LowChanceCompensation.advanceRound();
        assertEquals(before + 2, LowChanceCompensation.currentRound());
    }
}
