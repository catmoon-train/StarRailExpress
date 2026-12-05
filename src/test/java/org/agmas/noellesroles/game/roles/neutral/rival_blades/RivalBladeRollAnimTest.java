package org.agmas.noellesroles.game.roles.neutral.rival_blades;

import org.agmas.noellesroles.game.roles.neutral.rival_blades.client.RivalBladeRollAnim;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 翻滚表现曲线的数值契约：整周前滚、两端收身归零、镜头偏移不越界。
 *
 * <p>这些数值直接决定翻滚「看起来像不像翻身」，改了手感必须有测试兜底。</p>
 */
class RivalBladeRollAnimTest {

    @Test
    void turnIsAFullForwardRevolutionBetweenZeroAnd360() {
        assertEquals(0.0F, RivalBladeRollAnim.turn(0.0F), 1e-4F);
        assertEquals(360.0F, RivalBladeRollAnim.turn(1.0F), 1e-4F);
        // smoothstep 在正中间正好走到半圈，保证动作对称
        assertEquals(180.0F, RivalBladeRollAnim.turn(0.5F), 1e-4F);
        // 单调递增：不会出现来回抖动
        float previous = -1.0F;
        for (int i = 0; i <= 20; i++) {
            float turn = RivalBladeRollAnim.turn(i / 20.0F);
            assertTrue(turn >= previous, "turn 必须单调不减，i=" + i);
            previous = turn;
        }
    }

    @Test
    void curlStartsAndEndsAtRest() {
        assertEquals(0.0F, RivalBladeRollAnim.curl(0.0F), 1e-4F);
        assertEquals(0.0F, RivalBladeRollAnim.curl(1.0F), 1e-4F);
        assertEquals(1.0F, RivalBladeRollAnim.curl(0.5F), 1e-4F);
        assertEquals(RivalBladeRollAnim.curl(0.3F), RivalBladeRollAnim.handRetract(0.3F), 1e-5F);
    }

    @Test
    void cameraOffsetsStayBoundedAndReturnToZero() {
        for (float p : new float[]{0.0F, 0.25F, 0.5F, 0.75F, 1.0F}) {
            assertEquals(0.0F, RivalBladeRollAnim.cameraDrop(p) + 0.35F * RivalBladeRollAnim.curl(p), 1e-4F);
        }
        // 翻滚全程镜头下沉不超过 0.35 格、侧倾不超过 8 度，避免眩晕与准星漂移
        assertEquals(-0.35F, RivalBladeRollAnim.cameraDrop(0.5F), 1e-4F);
        assertEquals(8.0F, RivalBladeRollAnim.cameraTilt(0.5F), 1e-4F);
    }

    @Test
    void invalidProgressFallsBackToZero() {
        assertEquals(0.0F, RivalBladeRollAnim.curl(Float.NaN), 1e-4F);
        assertEquals(0.0F, RivalBladeRollAnim.turn(Float.NaN), 1e-4F);
        assertEquals(0.0F, RivalBladeRollAnim.curl(-5.0F), 1e-4F);
        assertEquals(0.0F, RivalBladeRollAnim.curl(5.0F), 1e-4F);
    }
}
