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

package io.wifi.starrailexpress.client.gui.screen;

/**
 * 统计信息界面的纯几何布局计算器（4px 栅格，无渲染依赖，供 Screen 与布局单元测试共用）。
 */
public final class PlayerStatsLayout {

    public static final int PAD = 10;
    public static final int GAP = 8;
    public static final int CARD_GAP = 6;
    public static final int ROLE_ROW_H = 30;
    public static final int ROLE_ROW_GAP = 4;

    public record Rect(int x, int y, int w, int h) {
        public int right() {
            return x + w;
        }

        public int bottom() {
            return y + h;
        }

        public boolean contains(double px, double py) {
            return w > 0 && h > 0 && px >= x && px < x + w && py >= y && py < y + h;
        }

        public boolean intersects(Rect other) {
            if (other == null || w <= 0 || h <= 0 || other.w <= 0 || other.h <= 0) {
                return false;
            }
            return x < other.right() && right() > other.x && y < other.bottom() && bottom() > other.y;
        }
    }

    public final boolean compactMode;
    public final Rect outerPanel;
    public final Rect topBarRect;
    public final Rect refreshBtnRect;
    public final Rect closeBtnRect;
    public final Rect heroRect;
    public final Rect identityRect;
    public final Rect[] kpiCards;
    public final Rect compactTabBarRect;
    public final Rect[] compactTabButtons;
    public final Rect leftColumn;
    public final Rect[] factionCards;
    public final Rect combatSummaryRect;
    public final Rect rightColumn;
    public final Rect searchBoxRect;
    public final Rect factionFilterBtnRect;
    public final Rect sortBtnRect;
    public final Rect roleSpotlightRect;
    public final Rect roleListRect;
    public final Rect footerRect;

    private PlayerStatsLayout(
            boolean compactMode,
            Rect outerPanel,
            Rect topBarRect,
            Rect refreshBtnRect,
            Rect closeBtnRect,
            Rect heroRect,
            Rect identityRect,
            Rect[] kpiCards,
            Rect compactTabBarRect,
            Rect[] compactTabButtons,
            Rect leftColumn,
            Rect[] factionCards,
            Rect combatSummaryRect,
            Rect rightColumn,
            Rect searchBoxRect,
            Rect factionFilterBtnRect,
            Rect sortBtnRect,
            Rect roleSpotlightRect,
            Rect roleListRect,
            Rect footerRect) {
        this.compactMode = compactMode;
        this.outerPanel = outerPanel;
        this.topBarRect = topBarRect;
        this.refreshBtnRect = refreshBtnRect;
        this.closeBtnRect = closeBtnRect;
        this.heroRect = heroRect;
        this.identityRect = identityRect;
        this.kpiCards = kpiCards;
        this.compactTabBarRect = compactTabBarRect;
        this.compactTabButtons = compactTabButtons;
        this.leftColumn = leftColumn;
        this.factionCards = factionCards;
        this.combatSummaryRect = combatSummaryRect;
        this.rightColumn = rightColumn;
        this.searchBoxRect = searchBoxRect;
        this.factionFilterBtnRect = factionFilterBtnRect;
        this.sortBtnRect = sortBtnRect;
        this.roleSpotlightRect = roleSpotlightRect;
        this.roleListRect = roleListRect;
        this.footerRect = footerRect;
    }

    public static PlayerStatsLayout compute(int screenW, int screenH) {
        int minW = Math.min(320, Math.max(200, screenW - 8));
        int maxW = Math.max(minW, Math.min(780, screenW - 8));
        int panelW = clamp(Math.round(screenW * 0.90f), minW, maxW);

        int minH = Math.min(200, Math.max(160, screenH - 8));
        int maxH = Math.max(minH, Math.min(440, screenH - 8));
        int panelH = clamp(Math.round(screenH * 0.86f), minH, maxH);

        int panelX = (screenW - panelW) / 2;
        int panelY = (screenH - panelH) / 2;
        Rect outerPanel = new Rect(panelX, panelY, panelW, panelH);

        boolean compactMode = panelW < 500;
        int innerX = panelX + PAD;
        int innerW = panelW - PAD * 2;
        int curY = panelY + PAD;

        // 1. 顶部标题与操作栏
        int topBarH = 20;
        Rect topBarRect = new Rect(innerX, curY, innerW, topBarH);
        int closeW = 46;
        int refreshW = 20;
        Rect closeBtnRect = new Rect(topBarRect.right() - closeW, curY + 1, closeW, 18);
        Rect refreshBtnRect = new Rect(closeBtnRect.x - 4 - refreshW, curY + 1, refreshW, 18);
        curY += topBarH + 6;

        // 2. 第一层级：玩家名片 + 4 个主 KPI 指标卡
        int heroH = panelH < 250 ? 44 : 52;
        Rect heroRect = new Rect(innerX, curY, innerW, heroH);
        int identityW = compactMode
                ? clamp(innerW * 30 / 100, 96, 136)
                : clamp(innerW * 27 / 100, 148, 200);
        Rect identityRect = new Rect(innerX, curY, identityW, heroH);

        int kpiStartX = identityRect.right() + CARD_GAP;
        int kpiAreaW = heroRect.right() - kpiStartX;
        int singleKpiW = (kpiAreaW - CARD_GAP * 3) / 4;
        Rect[] kpiCards = new Rect[4];
        for (int i = 0; i < 4; i++) {
            int kx = kpiStartX + i * (singleKpiW + CARD_GAP);
            int kw = (i == 3) ? (heroRect.right() - kx) : singleKpiW;
            kpiCards[i] = new Rect(kx, curY, kw, heroH);
        }
        curY += heroH + GAP;

        // 紧凑模式：双视图切换胶囊栏
        Rect compactTabBarRect = null;
        Rect[] compactTabButtons = new Rect[0];
        if (compactMode) {
            int tabH = 18;
            compactTabBarRect = new Rect(innerX, curY, innerW, tabH);
            int tabW = (innerW - 6) / 2;
            compactTabButtons = new Rect[] {
                    new Rect(innerX, curY, tabW, tabH),
                    new Rect(innerX + tabW + 6, curY, innerW - tabW - 6, tabH)
            };
            curY += tabH + 6;
        }

        // 底部页脚固定在面板下沿
        int footerH = 14;
        Rect footerRect = new Rect(innerX, panelY + panelH - PAD - footerH, innerW, footerH);
        int bodyBottom = footerRect.y - 6;
        int bodyH = Math.max(48, bodyBottom - curY);

        // 3. 第二 & 三层级：复合双栏主体
        Rect leftColumn;
        Rect rightColumn;
        if (compactMode) {
            leftColumn = new Rect(innerX, curY, innerW, bodyH);
            rightColumn = new Rect(innerX, curY, innerW, bodyH);
        } else {
            int leftW = clamp(Math.round((innerW - GAP) * 0.39f), 196, 290);
            int rightW = innerW - GAP - leftW;
            leftColumn = new Rect(innerX, curY, leftW, bodyH);
            rightColumn = new Rect(innerX + leftW + GAP, curY, rightW, bodyH);
        }

        // 左栏：2x2（或 1x4）阵营对比卡 + 下方生涯明细
        Rect[] factionCards = new Rect[4];
        boolean twoByTwo = leftColumn.w >= 200;
        int factionBottomY;
        if (twoByTwo) {
            int maxSummaryMin = leftColumn.h >= 120
                    ? Math.min(82, leftColumn.h / 3)
                    : Math.max(16, leftColumn.h * 30 / 100);
            int availForFactions = Math.max(34, leftColumn.h - maxSummaryMin - CARD_GAP);
            int fRowH = clamp((availForFactions - CARD_GAP) / 2, 14, 56);
            int fColW = (leftColumn.w - CARD_GAP) / 2;
            for (int i = 0; i < 4; i++) {
                int row = i / 2;
                int col = i % 2;
                int fx = leftColumn.x + col * (fColW + CARD_GAP);
                int fw = (col == 1) ? (leftColumn.right() - fx) : fColW;
                int fy = leftColumn.y + row * (fRowH + CARD_GAP);
                factionCards[i] = new Rect(fx, fy, fw, fRowH);
            }
            factionBottomY = factionCards[3].bottom();
        } else {
            int maxSummaryMin = leftColumn.h >= 160
                    ? Math.min(82, leftColumn.h / 4)
                    : Math.max(16, leftColumn.h * 25 / 100);
            int availForFactions = Math.max(54, leftColumn.h - maxSummaryMin - CARD_GAP);
            int fRowH = clamp((availForFactions - CARD_GAP * 3) / 4, 12, 38);
            for (int i = 0; i < 4; i++) {
                int fy = leftColumn.y + i * (fRowH + CARD_GAP);
                factionCards[i] = new Rect(leftColumn.x, fy, leftColumn.w, fRowH);
            }
            factionBottomY = factionCards[3].bottom();
        }
        int summaryY = factionBottomY + CARD_GAP;
        int summaryH = Math.max(12, leftColumn.bottom() - summaryY);
        Rect combatSummaryRect = new Rect(leftColumn.x, summaryY, leftColumn.w, summaryH);

        // 右栏：工具条 + 选中职业聚焦卡 + 可滚动职业总表
        int rCurY = rightColumn.y;
        int filterW = 62;
        int sortW = 74;
        Rect searchBoxRect;
        Rect factionFilterBtnRect;
        Rect sortBtnRect;
        if (rightColumn.w >= 250) {
            int barH = 18;
            int searchW = Math.max(80, rightColumn.w - filterW - sortW - 8);
            searchBoxRect = new Rect(rightColumn.x, rCurY, searchW, barH);
            factionFilterBtnRect = new Rect(searchBoxRect.right() + 4, rCurY, filterW, barH);
            sortBtnRect = new Rect(factionFilterBtnRect.right() + 4, rCurY, rightColumn.right() - (factionFilterBtnRect.right() + 4), barH);
            rCurY += barH + CARD_GAP;
        } else {
            int rowH = 18;
            searchBoxRect = new Rect(rightColumn.x, rCurY, rightColumn.w, rowH);
            rCurY += rowH + 4;
            int halfW = (rightColumn.w - 4) / 2;
            factionFilterBtnRect = new Rect(rightColumn.x, rCurY, halfW, rowH);
            sortBtnRect = new Rect(factionFilterBtnRect.right() + 4, rCurY, rightColumn.right() - (factionFilterBtnRect.right() + 4), rowH);
            rCurY += rowH + CARD_GAP;
        }

        int remainRightH = Math.max(48, rightColumn.bottom() - rCurY);
        int spotlightH = remainRightH >= 150 ? 70 : Math.max(28, remainRightH * 36 / 100);
        Rect roleSpotlightRect = new Rect(rightColumn.x, rCurY, rightColumn.w, spotlightH);
        int listY = roleSpotlightRect.bottom() + CARD_GAP;
        int listH = Math.max(16, rightColumn.bottom() - listY);
        Rect roleListRect = new Rect(rightColumn.x, listY, rightColumn.w, listH);

        return new PlayerStatsLayout(
                compactMode,
                outerPanel,
                topBarRect,
                refreshBtnRect,
                closeBtnRect,
                heroRect,
                identityRect,
                kpiCards,
                compactTabBarRect,
                compactTabButtons,
                leftColumn,
                factionCards,
                combatSummaryRect,
                rightColumn,
                searchBoxRect,
                factionFilterBtnRect,
                sortBtnRect,
                roleSpotlightRect,
                roleListRect,
                footerRect);
    }

    private static int clamp(int value, int min, int max) {
        if (max < min) {
            return min;
        }
        return Math.max(min, Math.min(max, value));
    }
}
