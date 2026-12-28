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

package io.wifi.starrailexpress.content.vote.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** Cross-screen rail sweep joining the mode, pool and map stages. */
public final class VoteFlowTransition {
    private static boolean armed;
    /** 过场文案翻译键（随「下一站」变化）。 */
    private static String labelKey = "gui.sre.vote_flow.next_stop";
    private static long startedAt;

    private VoteFlowTransition() {}

    /** 过场文案：模式投票 → 职业池投票。 */
    public static void armModeToPool() {
        arm("gui.sre.vote_flow.next_stop_pool");
    }

    /** 过场文案：职业池投票 → 地图投票。 */
    public static void armPoolToMap() {
        arm("gui.sre.vote_flow.next_stop");
    }

    private static void arm(String nextStopKey) {
        armed = true;
        labelKey = nextStopKey;
    }

    public static void beginIfArmed() {
        if (armed) {
            armed = false;
            startedAt = System.currentTimeMillis();
        }
    }

    public static void render(GuiGraphics g, int width, int height) {
        if (startedAt == 0L) return;
        float t = (System.currentTimeMillis() - startedAt) / 920.0F;
        if (t >= 1.0F) {
            startedAt = 0L;
            return;
        }
        if (VoteStyle.isSpring()) {
            float fade = 1 - VoteFlowFrame.ease(t * 2.5F);
            if (fade > 0) g.fill(0, 0, width, height, VoteFlowFrame.withAlpha(0xFF3B0B20, (int) (180 * fade)));
            return;
        }
        float eased = VoteFlowFrame.ease(t);
        int veil = (int) ((1.0F - eased) * 220.0F);
        g.fill(0, 0, width, height, VoteFlowFrame.withAlpha(0xFF080604, veil));
        int lineX = Math.round(Mth.lerp(eased, -32.0F, width + 32.0F));
        g.fill(lineX - 14, 0, lineX + 15, height,
                VoteFlowFrame.withAlpha(0xFF241A0A, (int) (82 * (1.0F - t))));
        g.fill(lineX - 2, 0, lineX + 3, height,
                VoteFlowFrame.withAlpha(VoteFlowFrame.GOLD, (int) (230 * (1.0F - t))));
        int echoX = lineX - 54;
        g.fill(echoX, 0, echoX + 1, height,
                VoteFlowFrame.withAlpha(VoteFlowFrame.GOLD_DIM, (int) (100 * (1.0F - t))));
        if (t < 0.58F) {
            Component next = Component.translatable(labelKey);
            int textY = height / 2 - 4 + Math.round((1.0F - VoteFlowFrame.ease(t / 0.58F)) * 10.0F);
            g.drawCenteredString(Minecraft.getInstance().font, next, width / 2, textY,
                    VoteFlowFrame.withAlpha(VoteFlowFrame.TEXT, (int) (255 * (1.0F - t / 0.58F))));
        }
    }
}
