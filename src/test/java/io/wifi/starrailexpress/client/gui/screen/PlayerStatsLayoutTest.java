package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.client.gui.screen.PlayerStatsLayout.Rect;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PlayerStatsLayoutTest {

    @Test
    void layoutFitsInsideScreenAndDoesNotOverlapAcrossCommonResolutions() {
        int[][] sizes = {
                { 427, 240 },
                { 480, 270 },
                { 640, 360 },
                { 854, 480 },
                { 1280, 720 }
        };

        for (int[] size : sizes) {
            int sw = size[0];
            int sh = size[1];
            PlayerStatsLayout l = PlayerStatsLayout.compute(sw, sh);

            assertInsideScreen(l.outerPanel, sw, sh, "outerPanel@" + sw + "x" + sh);
            assertInsideOuter(l.topBarRect, l.outerPanel, "topBar@" + sw + "x" + sh);
            assertInsideOuter(l.refreshBtnRect, l.outerPanel, "refreshBtn@" + sw + "x" + sh);
            assertInsideOuter(l.closeBtnRect, l.outerPanel, "closeBtn@" + sw + "x" + sh);
            assertFalse(l.refreshBtnRect.intersects(l.closeBtnRect), "refresh and close overlap");

            assertInsideOuter(l.heroRect, l.outerPanel, "heroRect@" + sw + "x" + sh);
            assertInsideOuter(l.identityRect, l.outerPanel, "identity@" + sw + "x" + sh);
            assertFalse(l.topBarRect.intersects(l.heroRect), "topBar and hero overlap");

            for (int i = 0; i < l.kpiCards.length; i++) {
                assertInsideOuter(l.kpiCards[i], l.outerPanel, "kpi[" + i + "]@" + sw + "x" + sh);
                assertFalse(l.identityRect.intersects(l.kpiCards[i]), "identity overlaps kpi " + i);
                for (int j = i + 1; j < l.kpiCards.length; j++) {
                    assertFalse(l.kpiCards[i].intersects(l.kpiCards[j]), "kpi overlap " + i + "," + j);
                }
            }

            if (l.compactMode) {
                assertNotNull(l.compactTabBarRect);
                assertEquals(2, l.compactTabButtons.length);
                assertFalse(l.compactTabButtons[0].intersects(l.compactTabButtons[1]));
            } else {
                assertFalse(l.leftColumn.intersects(l.rightColumn), "columns overlap@" + sw + "x" + sh);
            }

            for (int i = 0; i < l.factionCards.length; i++) {
                assertInsideOuter(l.factionCards[i], l.outerPanel, "faction[" + i + "]@" + sw + "x" + sh);
                assertFalse(l.factionCards[i].intersects(l.combatSummaryRect), "faction overlaps summary " + i);
                for (int j = i + 1; j < l.factionCards.length; j++) {
                    assertFalse(l.factionCards[i].intersects(l.factionCards[j]), "faction overlap " + i + "," + j);
                }
            }
            assertInsideOuter(l.combatSummaryRect, l.outerPanel, "summary@" + sw + "x" + sh);

            assertInsideOuter(l.searchBoxRect, l.outerPanel, "search@" + sw + "x" + sh);
            assertInsideOuter(l.factionFilterBtnRect, l.outerPanel, "filter@" + sw + "x" + sh);
            assertInsideOuter(l.sortBtnRect, l.outerPanel, "sort@" + sw + "x" + sh);
            assertFalse(l.searchBoxRect.intersects(l.factionFilterBtnRect));
            assertFalse(l.factionFilterBtnRect.intersects(l.sortBtnRect));

            assertInsideOuter(l.roleSpotlightRect, l.outerPanel, "spotlight@" + sw + "x" + sh);
            assertInsideOuter(l.roleListRect, l.outerPanel, "roleList@" + sw + "x" + sh);
            assertFalse(l.roleSpotlightRect.intersects(l.roleListRect));

            assertInsideOuter(l.footerRect, l.outerPanel, "footer@" + sw + "x" + sh);
            assertFalse(l.leftColumn.intersects(l.footerRect));
            assertFalse(l.rightColumn.intersects(l.footerRect));
        }
    }

    private static void assertInsideScreen(Rect r, int sw, int sh, String label) {
        assertTrue(r.w() > 0 && r.h() > 0, label + " positive size");
        assertTrue(r.x() >= 0 && r.y() >= 0 && r.right() <= sw && r.bottom() <= sh,
                label + " must stay inside screen " + sw + "x" + sh + " got " + r);
    }

    private static void assertInsideOuter(Rect r, Rect outer, String label) {
        assertTrue(r.w() > 0 && r.h() > 0, label + " positive size");
        assertTrue(r.x() >= outer.x() && r.y() >= outer.y()
                        && r.right() <= outer.right() && r.bottom() <= outer.bottom(),
                label + " must stay inside outerPanel " + outer + " got " + r);
    }
}
