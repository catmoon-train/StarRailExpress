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

import io.wifi.starrailexpress.content.vote.client.VoteFlowFrame;

/** 明信片、站点与鼠标命中共用同一套坐标。 */
record ChristmasMapVoteLayout(int header, int contentX, int contentY, int contentWidth, int contentHeight,
        int infoWidth, int routeY, int routeHeight, int footerY, int stationWidth, int stationCount) {
    public static ChristmasMapVoteLayout of(int width, int height) {
        int header = Math.clamp(height / 5, 58, 112);
        int routeHeight = height < 300 ? 43 : 56;
        int gap = Math.clamp(height / 35, 5, 16);
        int footer = height < 300 ? 20 : 26;
        int available = height - header - routeHeight - footer - 4 * gap;
        int w = Math.min(732, Math.min(VoteFlowFrame.layout(width, height).w(), Math.max(310, available * 4)));
        int h = Math.max(72, Math.min(available, Math.min(232, w * 2 / 5)));
        int y = header + gap + (available - h) / 2;
        int routeY = y + h + gap;
        int count = w >= 500 ? 5 : 3;
        int stationWidth = (w - 44 - (count - 1) * 6) / count;
        return new ChristmasMapVoteLayout(header, (width - w) / 2, y, w, h, w - Math.min(w * 47 / 100, h * 8 / 5),
                routeY, routeHeight, routeY + routeHeight + gap, stationWidth, count);
    }

    public int routeLeft() { return contentX + 22; }
    public int routeRight() { return contentX + contentWidth - 22; }
    public boolean compact() { return contentHeight < 150; }
}
