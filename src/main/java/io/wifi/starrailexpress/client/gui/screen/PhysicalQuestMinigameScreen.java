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

import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.client.ui.UiText;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.agmas.noellesroles.client.motion.Ease;
import org.agmas.noellesroles.client.motion.ui.UiFeedback;
import org.agmas.noellesroles.client.motion.ui.UiPanel;
import org.agmas.noellesroles.client.motion.ui.UiTransform;
import org.agmas.noellesroles.init.ModItems;

import java.util.ArrayList;
import java.util.List;

public class PhysicalQuestMinigameScreen extends Screen {
    public enum Kind {
        EXTINGUISH("extinguish_fire"),
        PACHINKO("pachinko"),
        MIX_DRINK("mix_drink"),
        BALLOON_PUMP("balloon_pump"),
        THROW_BALL("throw_ball");

        final String id;

        Kind(String id) {
            this.id = id;
        }
    }

    private static final int W = 430;
    private static final int H = 270;
    private static final int HEADER_H = 24;
    private static final int WHITE = MinigameUI.WHITE;
    private static final int YELLOW = MinigameUI.GOLD;
    private static final int GREEN = MinigameUI.GREEN;

    private final Runnable onSuccess;
    private final Kind kind;
    private final UiPanel panel = new UiPanel(.82f, .35f, .25f, Ease.OUT_CUBIC);
    private final UiFeedback tool = new UiFeedback();
    private int ticks;
    private int successTicks = -1;

    // --- 灭火 ---
    private float fireSize = 1f;
    private boolean extinguisherHeld;

    // --- 弹球 ---
    private float plunger;
    private boolean plungerHeld;
    private boolean ballActive;
    private float bx, by, bvx, bvy;
    private int score;
    // 阻碍物布局：相对于弹球区域中心的列偏移
    private static final int[][] PEGS = {
            {0, 0},
            {-1, 1}, {1, 1},
            {-2, 2}, {0, 2}, {2, 2},
            {-3, 3}, {-1, 3}, {1, 3}, {3, 3},
    };

    // --- 调酒 ---
    private final List<DragItem> ingredients = new ArrayList<>();
    private DragItem dragging;
    private boolean cupHeld;
    private float cupX, cupY;
    private boolean cupLoaded;
    private int shakeCount;
    private float lastShakeY;
    private boolean pouring;
    private float pourProgress;

    // --- 打气 ---
    private float balloon = 0.12f;
    private boolean pumpHeld;
    private float pumpHandleY;
    private static final float PUMP_TOP = 78;
    private static final float PUMP_BOT = 186;

    // --- 投球 ---
    private boolean birdHeld;
    private boolean birdFlying;
    private float birdX, birdY, birdVelX, birdVelY;
    private int stableInBucket;
    private float dragStartX, dragStartY;

    public PhysicalQuestMinigameScreen(BlockPos pos, Runnable onSuccess, Kind kind) {
        super(Component.translatable("minigame.starrailexpress." + kind.id));
        this.onSuccess = onSuccess;
        this.kind = kind;
    }

    @Override
    protected void init() {
        int l = left(), t = top();
        ingredients.clear();
        dragging = null;
        cupHeld = false;
        cupLoaded = false;
        shakeCount = 0;
        lastShakeY = 0;
        pouring = false;
        pourProgress = 0;
        fireSize = 1f;
        score = 0;
        ballActive = false;
        plunger = 0;
        balloon = 0.12f;
        pumpHandleY = t + PUMP_TOP + 10;
        birdHeld = false;
        birdFlying = false;
        stableInBucket = 0;

        ingredients.add(new DragItem(new ItemStack(Items.ICE), l + 28, t + 210));
        ingredients.add(new DragItem(new ItemStack(Items.KELP), l + 78, t + 210));
        ingredients.add(new DragItem(new ItemStack(Items.GOLDEN_APPLE), l + 128, t + 210));

        cupX = l + 260;
        cupY = t + 100;
        birdX = l + W - 80;
        birdY = t + 100;
    }

    private int left() { return (width - W) / 2; }
    private int top()  { return (height - H) / 2; }

    // ==================== tick ====================

    @Override
    public void tick() {
        ticks++;
        if (successTicks >= 0 && ++successTicks > 14) {
            minecraft.setScreen(null);
            return;
        }
        switch (kind) {
            case PACHINKO -> tickPachinko();
            case MIX_DRINK -> { if (pouring && (pourProgress += 0.04f) >= 1f) complete(); }
            case THROW_BALL -> tickThrowBall();
            default -> {}
        }
    }

    private void tickPachinko() {
        if (!ballActive) return;
        bx += bvx; by += bvy; bvy += 0.25f;
        int l = left(), t = top();
        int pegCx = l + 140;
        for (int[] peg : PEGS) {
            float px = pegCx + peg[0] * 48;
            float py = t + 72 + peg[1] * 40;
            float d = dist(bx, by, px, py);
            if (d < 16) { bvx += (bx - px) * 0.04f; bvy = -Math.abs(bvy) * 0.55f; }
        }
        if (bx < l + 15 || bx > l + W - 60) bvx *= -0.7f;
        if (bx < l + 15) bx = l + 16;
        if (by > t + 225) {
            int slot = Mth.clamp((int)((bx - (l + 40)) / 58), 0, 5);
            score += new int[]{5,10,15,15,10,5}[slot];
            tool.hit();
            ballActive = false;
            if (score >= 20) complete();
        }
    }

    private static final float BC = (float) Math.cos(Math.toRadians(45));
    private static final float BS = (float) Math.sin(Math.toRadians(45));

    private void tickThrowBall() {
        if (!birdFlying) return;
        birdX += birdVelX; birdY += birdVelY;
        birdVelY += 0.28f; birdVelX *= 0.996f; birdVelY *= 0.996f;
        int l = left(), t = top();
        float bcx = l + 70, bcy = t + 150;
        // 世界→桶局部坐标（还原 -45° 旋转 = 正向 +45° 旋转）
        float dx = birdX - bcx;
        float dy = birdY - bcy;
        float lx = dx * BC + dy * BS;
        float ly = -dx * BS + dy * BC;
        float bHalfW = 42, bTop = -30, bBot = 30;
        if (lx > -bHalfW && lx < bHalfW && ly > bTop - 8 && ly < bBot + 8) {
            float lvx = birdVelX * BC + birdVelY * BS;
            float lvy = -birdVelX * BS + birdVelY * BC;
            // 左右壁碰撞反弹
            if (lx <= -bHalfW + 8) { lx = -bHalfW + 8; lvx = Math.abs(lvx) * 0.55f; }
            if (lx >= bHalfW - 8)  { lx = bHalfW - 8;  lvx = -Math.abs(lvx) * 0.55f; }
            // 底部碰撞反弹
            if (ly >= bBot - 6)     { ly = bBot - 6;     lvy = -Math.abs(lvy) * 0.45f; }
            // 顶部开口允许进入，难逃出
            if (ly < bTop - 6 && lvy < 0) { lvy *= 0.3f; ly = bTop - 6; }
            // 桶局部→世界坐标（-45° 旋转）
            birdX = bcx + lx * BC + ly * BS;
            birdY = bcy - lx * BS + ly * BC;
            birdVelX = lvx * BC + lvy * BS;
            birdVelY = -lvx * BS + lvy * BC;
            // 稳定性检测
            boolean inside = lx > -bHalfW + 10 && lx < bHalfW - 10 && ly > bTop && ly < bBot - 4;
            if (inside) {
                stableInBucket = Math.abs(birdVelX) + Math.abs(birdVelY) < 0.6f ? stableInBucket + 1 : 0;
                if (stableInBucket > 35) complete();
            } else { stableInBucket = 0; }
        }
        if (birdY > t + H + 50 || birdX < l - 60 || birdX > l + W + 60) {
            birdFlying = false; birdX = l + W - 80; birdY = t + 100;
        }
    }

    // ==================== render ====================

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        MinigameUI.dim(g, this.width, this.height);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        // 全屏遮罩只由原来的背景绘制负责，成功提示和内容一起退场。
        if (successTicks >= 10 && !panel.reducedMotion()) panel.close();
        panel.draw(g, W, H, () -> renderContent(g, panel.local(mouseX, mouseY)));
    }

    private void renderContent(GuiGraphics g, UiTransform.Point mouse) {
        int l = left(), t = top();
        int mx = (int) Math.round(mouse.x()), my = (int) Math.round(mouse.y());
        boolean held = extinguisherHeld || plungerHeld || cupHeld || pumpHeld || birdHeld;
        boolean hover = dragging == null ? overTool(mouse) : overCupDrop(mouse);
        var state = panel.feedback(tool, successTicks < 0 && hover, held);
        MinigameUI.panel(g, l, t, l + W, t + H, HEADER_H);
        UiText.drawCentered(g, font, title, width / 2, t + 8, MinigameUI.TITLE);

        switch (kind) {
            case EXTINGUISH -> renderExtinguish(g, l, t, mx, my, state);
            case PACHINKO -> renderPachinko(g, l, t, state);
            case MIX_DRINK -> renderMixDrink(g, l, t, mouse, state);
            case BALLOON_PUMP -> renderBalloon(g, l, t, state);
            case THROW_BALL -> renderThrowBall(g, l, t, mx, my, state);
        }

        if (successTicks >= 0) {
            UiSurface.roundRect(g, l, t, l + W, t + H, UiSurface.RADIUS_CARD, 0xB8120E0B);
            UiSurface.card(g, l + 105, t + 108, W - 210, 48, SRETheme.SURFACE_TOP, GREEN);
            UiText.drawCentered(g, font, Component.translatable("minigame.starrailexpress.common.done"),
                    width / 2, t + 128, GREEN);
        }
    }

    // ==================== 灭火 ====================

    private void renderExtinguish(GuiGraphics g, int l, int t, int mx, int my, UiFeedback.State state) {
        int fcx = l + 160, fcy = t + 145;
        float flick = panel.reducedMotion() ? 1 : 1f + 0.08f * Mth.sin(ticks * 0.5f);
        float base = fireSize * flick;
        MinigameUI.filledCircle(g, fcx, fcy - (int)(6*base), (int)(52*base), 0xFFFF6020);
        MinigameUI.filledCircle(g, fcx, fcy, (int)(36*base), 0xFFFF9020);
        MinigameUI.filledCircle(g, fcx, fcy + (int)(6*base), (int)(20*base), 0xFFFFD040);
        MinigameUI.filledCircle(g, fcx, fcy + (int)(12*base), (int)(9*base), 0xFFFFF5E0);

        // 灭火器 5x 放大
        UiSurface.card(g, l + 318, t + 88, 64, 64, MinigameUI.SUB_CARD,
                state.tint(MinigameUI.CARD_BORDER, MinigameUI.GOLD));
        ItemStack ext = new ItemStack(ModItems.EXTINGUISHER);
        UiPanel.draw(g, UiTransform.around(0, 0).translate(l + 350, t + 120).scale(5), () -> g.renderItem(ext, -8, -8));
        UiText.draw(g, font, Component.translatable("item.noellesroles.extinguisher"),
                l + 322, t + 154, state.tint(MinigameUI.MUTED, MinigameUI.TITLE));

        if (extinguisherHeld) {
            UiPanel.draw(g, UiTransform.around(0, 0).translate(mx, my).scale(5), () -> g.renderItem(ext, -8, -8));
            float phase = panel.reducedMotion() ? 0 : ticks * .3f;
            for (int i = 0; i < 6; i++) {
                float pct = i / 5f;
                int sprayX = (int)(mx + (fcx - mx) * pct + Mth.sin(phase + i) * 8);
                int sprayY = (int)(my + (fcy - my) * pct + Mth.cos(phase + i) * 8);
                MinigameUI.filledCircle(g, sprayX, sprayY, 5 - (int)(pct * 3),
                        ((int)(0x60*(1f - pct*0.5f)) << 24) | 0xDDEEFF);
            }
        }
        MinigameUI.progressBar(g, l + 100, t + 232, 230, 10, fireSize, 0xFFFF6B22);
        UiText.draw(g, font, Component.translatable("minigame.starrailexpress.extinguish.hint"),
                l + 100, t + 248, MinigameUI.MUTED);
    }

    // ==================== 弹球 ====================

    private void renderPachinko(GuiGraphics g, int l, int t, UiFeedback.State state) {
        UiPanel.draw(g, UiTransform.around(l + 20, t + 42).scale(1 + .22f * state.hit()), () ->
                UiText.draw(g, font, UiText.literal(score + " / 20"), l + 20, t + 38, YELLOW));
        int pegCx = l + 140; // 阻碍物区域中心在左侧
        // 画弧线
        int arcColor = MinigameUI.withAlpha(MinigameUI.GOLD, 0.25f);
        drawArcLine(g, pegCx - 48, t + 110, pegCx + 48, t + 110, 16, arcColor);
        drawArcLine(g, pegCx - 96, t + 150, pegCx + 96, t + 150, 20, arcColor);
        drawArcLine(g, pegCx - 144, t + 190, pegCx + 144, t + 190, 24, arcColor);
        // 阻碍物（黄铜铆钉）
        for (int[] peg : PEGS) {
            int px = pegCx + peg[0] * 48;
            int py = t + 72 + peg[1] * 40;
            MinigameUI.filledCircle(g, px, py, 8, MinigameUI.CARD);
            MinigameUI.ring(g, px, py, 8, 1, MinigameUI.BORDER);
            MinigameUI.filledCircle(g, px - 2, py - 2, 2, MinigameUI.TITLE);
        }
        // 得分区
        int[] scores = {5,10,15,15,10,5};
        for (int i = 0; i < scores.length; i++) {
            int sx = l + 30 + i * 58;
            int sy = t + 238;
            boolean highScore = scores[i] >= 15;
            MinigameUI.badge(g, sx, sy, sx + 48, sy + 20,
                    MinigameUI.SUB_CARD, highScore ? MinigameUI.GOLD : MinigameUI.CARD_BORDER);
            UiText.drawCentered(g, font, Component.literal(String.valueOf(scores[i])),
                    sx + 24, sy + 6, highScore ? MinigameUI.TITLE : MinigameUI.GOLD);
        }
        // 发射管（右侧，不重叠）
        int tubeX = l + W - 68;
        UiSurface.card(g, tubeX - 6, t + 56, 12, 159, MinigameUI.SUB_CARD,
                state.tint(MinigameUI.BORDER, MinigameUI.GOLD), UiSurface.RADIUS_ROW);
        // 拉杆
        int handleTop = (int)(t + 80 + plunger * 100);
        g.fill(tubeX - 4, handleTop, tubeX + 4, handleTop + 26, MinigameUI.BORDER);
        g.fill(tubeX - 9, handleTop - 3, tubeX + 9, handleTop, state.tint(MinigameUI.GOLD, MinigameUI.TITLE));
        if (!ballActive) {
            MinigameUI.filledCircle(g, tubeX, t + 68, 10, 0xFFEDEDED);
            MinigameUI.ring(g, tubeX, t + 68, 10, 1, MinigameUI.GOLD);
        } else {
            MinigameUI.filledCircle(g, Math.round(bx), Math.round(by), 10, 0xFFEDEDED);
            MinigameUI.ring(g, Math.round(bx), Math.round(by), 10, 1, MinigameUI.GOLD);
        }
    }

    private void drawArcLine(GuiGraphics g, int x1, int y1, int x2, int y2, int sag, int color) {
        int steps = 20;
        int midX = (x1 + x2) / 2;
        int midY = y1 + sag;
        for (int i = 0; i < steps; i++) {
            float t0 = i / (float)steps;
            float t1 = (i + 1) / (float)steps;
            float t0inv = 1f - t0, t1inv = 1f - t1;
            int ax = Math.round(t0inv*t0inv*x1 + 2*t0inv*t0*midX + t0*t0*x2);
            int ay = Math.round(t0inv*t0inv*y1 + 2*t0inv*t0*midY + t0*t0*y2);
            int bx = Math.round(t1inv*t1inv*x1 + 2*t1inv*t1*midX + t1*t1*x2);
            int by = Math.round(t1inv*t1inv*y1 + 2*t1inv*t1*midY + t1*t1*y2);
            g.fill(Math.min(ax,bx), Math.min(ay,by), Math.max(ax,bx)+1, Math.max(ay,by)+1, color);
        }
    }

    // ==================== 调酒 ====================

    private void renderMixDrink(GuiGraphics g, int l, int t, UiTransform.Point mouse, UiFeedback.State state) {
        MinigameUI.subCard(g, l + 18, t + 190, l + 162, t + 242);
        UiText.draw(g, font, Component.translatable("minigame.starrailexpress.mix_drink.desk"),
                l + 28, t + 194, MinigameUI.MUTED);

        for (DragItem item : ingredients) {
            if (!item.used) {
                var itemState = panel.feedback(item.feedback, dragging == null && item.contains(mouse), dragging == item);
                if (itemState.emphasis() > 0) {
                    int x = Math.round(item.x), y = Math.round(item.y);
                    UiSurface.roundBorder(g, x - 4, y - 4, x + 20, y + 20, UiSurface.RADIUS_ROW, 1,
                            MinigameUI.withAlpha(MinigameUI.GOLD, itemState.emphasis()));
                }
                g.renderItem(item.stack, Math.round(item.x), Math.round(item.y));
                g.renderItemDecorations(font, item.stack, Math.round(item.x), Math.round(item.y));
            }
        }
        // 调酒杯（可拖拽跟随鼠标）
        int cX = (int) cupX, cY = (int) cupY;
        drawCocktailGlass(g, cX, cY, shakeCount >= 3 ? 0x88FFFF60 : 0x00000000);
        if (state.emphasis() > 0) {
            int accent = SRETheme.blendColors(MinigameUI.GOLD, GREEN, state.hit());
            UiSurface.roundBorder(g, cX - 2, cY - 2, cX + 50, cY + 60, UiSurface.RADIUS_ROW, 1,
                    MinigameUI.withAlpha(accent, state.emphasis()));
        }

        // 高脚杯
        int gX = l + 345, gY = t + 116;
        drawWineGlass(g, gX, gY);
        if (pouring) {
            float p = pourProgress;
            int streamH = Math.round(p * 36);
            g.fill(cX + 22, cY + 58, cX + 26, cY + 58 + streamH, 0xCCFFD040);
            int liquidH = Math.round(p * 22);
            g.fill(gX + 10, gY + 44 - liquidH, gX + 22, gY + 44, 0xCCFFD040);
        }
        UiText.drawCentered(g, font, UiText.literal(shakeCount + " / 3"), cX + 24, cY - 14,
                shakeCount >= 3 ? GREEN : YELLOW);

        if (dragging != null) {
            g.renderItem(dragging.stack, (int) Math.round(mouse.x()) - 8, (int) Math.round(mouse.y()) - 8);
        }
    }

    private void drawCocktailGlass(GuiGraphics g, int x, int y, int liquid) {
        g.fill(x, y, x + 48, y + 4, 0xFFE6DEC8);
        g.fill(x + 2, y + 4, x + 46, y + 8, 0xFFE6DEC8);
        for (int row = 0; row < 46; row++) {
            int inset = 2 + row * 10 / 46;
            g.fill(x + inset, y + 8 + row, x + 48 - inset, y + 8 + row + 1, 0x44E6DEC8);
        }
        g.fill(x + 18, y + 54, x + 30, y + 58, 0xFFC8BCA6);
        if (liquid != 0) {
            // 液体限制在杯壁内
            for (int row = 20; row < 40; row++) {
                int inset = 2 + row * 10 / 46 + 2;
                g.fill(x + inset, y + 8 + row, x + 48 - inset, y + 8 + row + 1, liquid);
            }
        }
    }

    private void drawWineGlass(GuiGraphics g, int x, int y) {
        g.fill(x + 10, y, x + 22, y + 3, 0xFFF0E8DA);
        g.fill(x + 12, y + 3, x + 20, y + 5, 0xFFF0E8DA);
        for (int row = 0; row < 34; row++) {
            int inset = 12 - row * 5 / 34;
            g.fill(x + inset, y + 5 + row, x + 32 - inset, y + 5 + row + 1, 0x33F0E8DA);
        }
        g.fill(x + 14, y + 39, x + 18, y + 44, 0xFFD8CEBC);
        g.fill(x + 10, y + 44, x + 22, y + 46, 0xFFD8CEBC);
    }

    // ==================== 打气 ====================

    private void renderBalloon(GuiGraphics g, int l, int t, UiFeedback.State state) {
        int bcx = l + 145, bcy = t + 140;
        // 虚线目标框
        for (int angle = 0; angle < 360; angle += 15) {
            float rad = (float) Math.toRadians(angle);
            int dx = Math.round(48 * Mth.cos(rad));
            int dy = Math.round(48 * Mth.sin(rad));
            int dx2 = Math.round(48 * Mth.cos((float) Math.toRadians(angle + 8)));
            int dy2 = Math.round(48 * Mth.sin((float) Math.toRadians(angle + 8)));
            if (angle % 30 == 0) {
                g.fill(bcx + dx - 1, bcy + dy - 1, bcx + dx2 + 1, bcy + dy2 + 1, 0x88FF8DA0);
            }
        }
        // 气球
        float r = 48 * balloon;
        float pulse = panel.reducedMotion() ? 1 : 1f + 0.03f * Mth.sin(ticks * 0.3f);
        int cr = Math.round(r * pulse);
        MinigameUI.filledCircle(g, bcx, bcy, cr, 0xFFFF5C8A);
        MinigameUI.filledCircle(g, bcx - (int)(cr*0.28f), bcy - (int)(cr*0.28f), (int)(cr*0.2f), 0x44FFFFFF);
        g.fill(bcx - 4, bcy + cr, bcx + 4, bcy + cr + 10, 0xFF9A3A5A);

        // 打气筒：正T把手 + 稍矮矩形气筒（黄铜材质）
        int pTop = (int)(t + PUMP_TOP);
        int pBot = (int)(t + PUMP_BOT);
        int pX = l + 248;
        int pW = 40;
        int pMid = pX + pW / 2;
        UiSurface.card(g, pX, pTop + 28, pW, pBot - pTop - 28, MinigameUI.CARD, MinigameUI.BORDER, UiSurface.RADIUS_ROW);
        int hY = (int) pumpHandleY;
        int barW = pW + 16;
        int handle = SRETheme.blendColors(state.tint(MinigameUI.GOLD, MinigameUI.TITLE), GREEN, state.hit());
        UiSurface.card(g, pMid - barW / 2, hY, barW, 10, handle, MinigameUI.TITLE, UiSurface.RADIUS_CHIP);
        g.fill(pMid - 3, hY + 10, pMid + 3, pTop + 28, MinigameUI.BORDER);
        g.fill(pX - 14, pTop + 44, pX, pTop + 50, MinigameUI.CARD_BORDER);

        MinigameUI.progressBar(g, l + 90, t + 232, 220, 10, balloon, 0xFFFF5C8A);
        UiText.draw(g, font, Component.translatable("minigame.starrailexpress.balloon.hint"),
                l + 90, t + 248, MinigameUI.MUTED);
    }

    // ==================== 投球 ====================

    private void renderThrowBall(GuiGraphics g, int l, int t, int mx, int my, UiFeedback.State state) {
        // 桶：-45°倾斜，开口朝右上
        UiPanel.draw(g, UiTransform.around(0, 0).translate(l + 70, t + 150).rotate(-45), () -> {
            g.fill(-45, -32, 45, -28, 0xFFB08048);
            g.fill(-45, -28, 45, 32, 0xFF8A5A32);
            g.renderOutline(-45, -28, 90, 60, 0xFFB08048);
            g.fill(-50, -36, 50, -30, 0xFFC09058);
        });

        // 球篮（加深，开口朝左）
        int basketX = l + W - 78;
        int basketY = t + 155;
        g.fill(basketX, basketY, basketX + 60, basketY + 6, 0xFFA07040);
        g.fill(basketX, basketY + 6, basketX + 4, basketY + 48, 0xFF6A4A2A);
        g.fill(basketX + 56, basketY + 6, basketX + 60, basketY + 48, 0xFF6A4A2A);
        g.fill(basketX + 4, basketY + 42, basketX + 56, basketY + 48, 0xFF6A4A2A);
        UiText.draw(g, font, Component.translatable("minigame.starrailexpress.throw_ball.basket"),
                basketX + 8, basketY - 14, MinigameUI.MUTED);

        // 鸟球
        float rx = birdHeld ? mx : birdX;
        float ry = birdHeld ? my : birdY;
        int cbr = 16;
        if (state.emphasis() > 0) {
            MinigameUI.ring(g, Math.round(rx), Math.round(ry), 22, 1, MinigameUI.withAlpha(YELLOW, state.emphasis()));
        }
        MinigameUI.filledCircle(g, Math.round(rx), Math.round(ry), cbr, 0xFFFF4E45);
        MinigameUI.filledCircle(g, Math.round(rx - 6), Math.round(ry - 5), 6, 0x44FFFFFF);
        MinigameUI.filledCircle(g, Math.round(rx + 5), Math.round(ry - 6), 5, WHITE);
        MinigameUI.filledCircle(g, Math.round(rx + 6), Math.round(ry - 6), 2, 0xFF111111);
        g.fill(Math.round(rx + cbr - 3), Math.round(ry - 2), Math.round(rx + cbr + 5), Math.round(ry + 3), 0xFFFFCC00);

        if (birdHeld) {
            float dx = mx - dragStartX, dy = my - dragStartY;
            for (int i = 0; i < 12; i++) {
                float pct = i / 12f;
                int dotX = Math.round(dragStartX + dx * pct);
                int dotY = Math.round(dragStartY + dy * pct);
                if (i % 2 == 0) g.fill(dotX - 1, dotY - 1, dotX + 1, dotY + 1, 0x88FFFFFF);
            }
            float simX = dragStartX, simY = dragStartY;
            float simVx = -dx * 0.18f, simVy = -dy * 0.18f;
            for (int i = 0; i < 30; i++) {
                simX += simVx; simY += simVy; simVy += 0.28f;
                if (i % 2 == 0) g.fill(Math.round(simX), Math.round(simY),
                        Math.round(simX)+1, Math.round(simY)+1, 0x44FFAA40);
            }
        }
    }

    // ==================== 鼠标事件 ====================

    /** 悬停和按下复用同一套判定；拖动后释放仍按落点而非按下时的位置判定。 */
    private boolean overTool(UiTransform.Point mouse) {
        int l = left(), t = top();
        return switch (kind) {
            case EXTINGUISH -> mouse.inside(l + 320, t + 90, 60, 60);
            case PACHINKO -> mouse.inside(l + W - 78, t + 56, 24, 170);
            case MIX_DRINK -> mouse.inside(cupX - 4, cupY - 4, 56, 66);
            case BALLOON_PUMP -> mouse.inside(l + 268 - 28, pumpHandleY - 4, 56, 20);
            case THROW_BALL -> !birdFlying && dist((float) mouse.x(), (float) mouse.y(), birdX, birdY) < 24;
        };
    }

    private boolean overCupDrop(UiTransform.Point mouse) {
        return mouse.inside(cupX - 8, cupY - 8, 64, 74);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0 || successTicks >= 0) return super.mouseClicked(mouseX, mouseY, button);
        var mouse = panel.local(mouseX, mouseY);
        boolean hit = overTool(mouse);
        switch (kind) {
            case EXTINGUISH -> extinguisherHeld = hit;
            case PACHINKO -> plungerHeld = hit;
            case MIX_DRINK -> {
                // 先检查是否点击调酒杯
                if (hit) {
                    cupHeld = true; return true;
                }
                for (DragItem item : ingredients) {
                    if (!item.used && item.contains(mouse)) {
                        dragging = item; break;
                    }
                }
            }
            case BALLOON_PUMP -> pumpHeld = hit;
            case THROW_BALL -> {
                if (hit) {
                    birdHeld = true; dragStartX = (float) mouse.x(); dragStartY = (float) mouse.y();
                }
            }
        }
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        var mouse = panel.local(mouseX, mouseY);
        mouseX = mouse.x();
        mouseY = mouse.y();
        int l = left(), t = top();
        switch (kind) {
            case EXTINGUISH -> {
                if (extinguisherHeld && mouseX < l + 240) {
                    fireSize = Math.max(0f, fireSize - 0.018f);
                    if (fireSize <= 0f) complete();
                }
            }
            case PACHINKO -> {
                if (plungerHeld) plunger = Mth.clamp(((float)mouseY - (t + 80)) / 100f, 0f, 1f);
            }
            case MIX_DRINK -> {
                if (cupHeld) { cupX = (float)mouseX - 24; cupY = (float)mouseY - 30; }
                if (cupHeld && cupLoaded) {
                    if (Math.abs((float)mouseY - lastShakeY) > 36) { shakeCount++; lastShakeY = (float)mouseY; }
                }
            }
            case BALLOON_PUMP -> {
                if (pumpHeld) {
                    float oldY = pumpHandleY;
                    pumpHandleY = Mth.clamp((float)mouseY, t + PUMP_TOP - 10, t + PUMP_BOT - 30);
                    if (pumpHandleY - oldY > 5) { // 向下拉→充气
                        tool.hit();
                        balloon = Math.min(1f, balloon + 0.07f);
                        if (balloon >= 0.98f) complete();
                    }
                }
            }
            default -> {}
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        var mouse = panel.local(mouseX, mouseY);
        int l = left(), t = top();
        switch (kind) {
            case PACHINKO -> {
                if (plungerHeld && !ballActive) {
                    ballActive = true; bx = l + W - 68; by = t + 68;
                    bvx = -(2.8f + plunger * 4f); bvy = -(1f + plunger * 2.5f); plunger = 0;
                }
            }
            case MIX_DRINK -> {
                if (dragging != null) {
                    if (overCupDrop(mouse)) {
                        // 必须按顺序（冰 → 海带 → 金苹果）放入调酒杯：
                        // 只有下一份应放的材料会被消耗，放错顺序的材料归回原位而不是消失
                        int expectedIndex = -1;
                        for (int i = 0; i < ingredients.size(); i++) {
                            if (!ingredients.get(i).used) {
                                expectedIndex = i;
                                break;
                            }
                        }
                        if (ingredients.indexOf(dragging) == expectedIndex) {
                            dragging.used = true;
                            tool.hit();
                            cupLoaded = ingredients.stream().allMatch(i -> i.used);
                        }
                    }
                    dragging = null;
                }
                if (cupHeld) {
                    cupHeld = false;
                    // 摇晃满3次后放到高脚杯上方→倒酒
                    if (cupLoaded && shakeCount >= 3 && mouse.inside(l + 335, t + 80, 60, 100)) {
                        pouring = true;
                    }
                }
            }
            case THROW_BALL -> {
                if (birdHeld) {
                    birdHeld = false; birdFlying = true;
                    birdVelX = (birdX - (float) mouse.x()) * 0.2f;
                    birdVelY = (birdY - (float) mouse.y()) * 0.2f;
                    tool.hit();
                }
            }
            default -> {}
        }
        extinguisherHeld = false; plungerHeld = false; pumpHeld = false;
        return true;
    }

    // ==================== 工具 ====================

    private void complete() { if (successTicks >= 0) return; successTicks = 0; onSuccess.run(); }
    private static float dist(float ax, float ay, float bx, float by) {
        float dx = ax - bx, dy = ay - by; return (float)Math.sqrt(dx*dx + dy*dy);
    }

    private static final class DragItem {
        final UiFeedback feedback = new UiFeedback();
        final ItemStack stack; final float x; final float y; boolean used;
        DragItem(ItemStack stack, float x, float y) { this.stack = stack; this.x = x; this.y = y; }
        boolean contains(UiTransform.Point mouse) { return mouse.inside(x - 4, y - 4, 28, 28); }
    }
}
