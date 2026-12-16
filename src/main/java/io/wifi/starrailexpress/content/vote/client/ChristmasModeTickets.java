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

import com.mojang.math.Axis;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics;
import io.wifi.starrailexpress.content.vote.VoteOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Ticket geometry and visual effects only. All indices follow the server's option order. */
final class ChristmasModeTickets {
    private final Font font;
    private final int width;
    private final int height;
    private static final int CREAM = 0xFFFFF1D3;
    private static final int GOLD = 0xFFFFCE76;
    private static final int BRASS = 0xFFBC945B;
    private static final int MINT = 0xFFC5DFD1;
    private static final int INK = 0xFF0C2228;
    private static final int BERRY = 0xFFA52D39;
    private final ChristmasVoteBackdrop backdrop = new ChristmasVoteBackdrop();
    private static final ResourceLocation PAPER = art("ticket");
    private static final ResourceLocation CHECKED = art("checked");
    private static final ResourceLocation STAMP = art("seal");
    private static final float[] ANGLES = {-1.65F, 0.9F, -1.1F, 1.3F, -0.75F, 1.6F};
    private static final int TYPE = 0xFF123D37;
    private static final int RED_INK = 0xFFA02426;
    private final List<Ticket> tickets = new ArrayList<>(6);
    private int columns = 1;
    private int pageSize = 1;
    private int firstVisible;
    private int arrowX;
    private int arrowY;
    private int hovered = -1;
    private static final int SEAM = 466;
    private static final int CURL_FRAMES = 32;
    private static final ResourceLocation STUB_CURL = art("stub_curl");
    private final Map<Integer, Float> folds = new HashMap<>();
    private int previousVote = -1;
    private float initialFold;
    private long lastFrame;
    private long stampedAt;
    private int stampedIndex = -1;

    private static float smooth(float progress) {
        float t = Mth.clamp(progress, 0F, 1F);
        return t * t * (3 - 2 * t);
    }

    private static ResourceLocation art(String name) {
        return ResourceLocation.fromNamespaceAndPath("starrailexpress", "textures/gui/vote/christmas/" + name + ".png");
    }

    /** 渲染和鼠标坐标使用同一份票面变换。局部坐标与 TicketArt 的 600 × 250 原画一致。 */
    private record Ticket(int index, float x, float y, float scale, float angle, boolean checked, float fold, float tear) {
        float offset() {
            return 0.5F * (600 - SEAM) * smooth((tear - 0.48F) / 0.52F);
        }

        boolean contains(double mx, double my) {
            double dx = (mx - x) / scale, dy = (my - y) / scale;
            double radians = Math.toRadians(angle);
            double u = dx * Math.cos(radians) + dy * Math.sin(radians) + 300;
            double v = dy * Math.cos(radians) - dx * Math.sin(radians) + 125;
            // 保持悬停范围稳定，不随翻起的纸角逐帧缩小。
            u -= offset();
            if (v < 0 || v >= 250 || u < 0 || u >= (checked ? SEAM : 600)) return false;
            double edge = Math.min(v, 250 - v);
            if (Math.hypot(Math.max(0, 12 - Math.min(u, 600 - u)), Math.max(0, 12 - edge)) > 12) return false;
            if (Math.hypot(u - 466, edge) < 12 || Math.hypot(u - 466, v - Math.rint(v / 10) * 10) < 3) return false;
            return true;
        }
    }

    ChristmasModeTickets(Font font, int width, int height) {
        this.font = font;
        this.width = width;
        this.height = height;
        previousVote = ClientVoteCache.getSelectedIndices().stream().findFirst().orElse(-1);
    }

    void renderBackground(GuiGraphics g, float elapsed) {
        backdrop.render(g, width, height, elapsed);
    }

    void render(GuiGraphics g, int mouseX, int mouseY, int focusIndex) {
        var b = VoteFlowFrame.layout(width, height);
        long now = System.currentTimeMillis();
        int header = Mth.clamp(height / 5, 58, 112);
        int footerH = height < 300 ? 40 : 52;
        int footerY = height - footerH - Mth.clamp(height / 28, 6, 24);
        int bodyH = footerY - header - 9;
        ChristmasVoteBackdrop.renderHeader(g, font, width, header, VoteFlowFrame.STEP_MODE);
        renderTickets(g, mouseX, mouseY, b.w(), header, bodyH, now, focusIndex);
        int detailW = Math.min(columns > 1 ? 600 : 402, b.w() - 10);
        renderDetailStrip(g, (width - detailW) / 2, footerY, detailW, footerH, focusIndex);
    }

    private void renderTickets(GuiGraphics g, int mouseX, int mouseY, int available, int top, int height, long now, int focusIndex) {
        List<VoteOption> options = ClientVoteCache.getOptions();
        tickets.clear();
        if (options.isEmpty()) return;
        int gap = Mth.clamp(available / 48, 12, 21);
        columns = available >= 740 ? 3 : available >= 500 ? 2 : 1;
        int rows = height >= 166 ? 2 : 1;
        pageSize = columns * rows;
        int first = focusIndex / pageSize * pageSize;
        if (firstVisible != first) {
            firstVisible = first;
            hovered = -1;
            folds.clear();
        }
        int count = Math.min(options.size() - firstVisible, pageSize);
        int rowCount = (count + columns - 1) / columns;
        int rowGap = Math.min(20, gap + 2);
        int ticketW = Math.min(300, (available - 54 - gap * (columns - 1)) / columns);
        ticketW = Math.min(ticketW, (height - 16 - (rows - 1) * rowGap) * 12 / (5 * rows));
        float scale = ticketW / 600F;
        float ticketH = 250 * scale;
        float stride = ticketH + rowGap;
        // 留出暖窗车厢，不让两排票一直压到站台下方。
        arrowY = top + Math.round((height - rowCount * stride + rowGap) * 0.28F + (rowCount * stride - rowGap) / 2);
        arrowX = (width + columns * (ticketW + gap) - gap) / 2 + 17;
        float dt = Mth.clamp((now - lastFrame) / 1000F, 0, 0.05F);
        lastFrame = now;

        var selected = ClientVoteCache.getSelectedIndices();
        int vote = selected.isEmpty() ? -1 : selected.iterator().next();
        // 仅选票变化时播放一次；票数更新、切页和窗口重建不会重复撕票。
        if (vote != previousVote) {
            stampedIndex = previousVote = vote;
            stampedAt = now;
            initialFold = folds.getOrDefault(vote, 0F);
        }
        for (int i = 0; i < count; i++) {
            int index = firstVisible + i;
            int row = i / columns;
            int inRow = Math.min(columns, count - row * columns);
            float cx = width / 2F + (i % columns - (inRow - 1) / 2F) * (ticketW + gap);
            float cy = arrowY + (row - (rowCount - 1) / 2F) * stride;
            boolean checked = selected.contains(index);
            float tear = !checked ? 0 : index == stampedIndex ? Mth.clamp((now - stampedAt) / 620F, 0, 1) : 1;
            // 用连续进度驱动开合，来回划过同一张票时从当前帧反向走，不从头重播。
            float step = index == hovered && !checked ? dt / 0.32F : -dt / 0.24F;
            float fold = Mth.clamp(folds.getOrDefault(index, 0F) + step, 0F, 1F);
            if (checked) fold = Mth.lerp(VoteFlowFrame.ease(tear / 0.28F), initialFold, 1F);
            if (checked || fold == 0) folds.remove(index);
            else folds.put(index, fold);
            if (index == focusIndex) cy -= 2;
            Ticket ticket = new Ticket(index, cx, cy, scale, ANGLES[index % ANGLES.length], checked, fold, tear);
            tickets.add(ticket);
            drawTicket(g, ticket, options.get(index), index == focusIndex);
        }
        hovered = ticketAt(mouseX, mouseY);
        if (firstVisible > 0) arrow(g, -1, mouseX, mouseY);
        if (firstVisible + pageSize < options.size()) arrow(g, 1, mouseX, mouseY);
    }

    private void drawTicket(GuiGraphics g, Ticket ticket, VoteOption option, boolean focused) {
        int index = ticket.index;
        var pose = g.pose();
        pose.pushPose();
        pose.translate(ticket.x, ticket.y, 0);
        pose.mulPose(Axis.ZP.rotationDegrees(ticket.angle));
        pose.scale(ticket.scale, ticket.scale, 1);
        pose.translate(-300, -125, 0);
        pose.translate(ticket.offset(), 0, 0);
        g.fillGradient(8, 245, SEAM - 3, 260, 0x9C020D1A, 0x00020D1A);
        g.blit(ticket.checked ? CHECKED : PAPER, 0, 0, 0, 0, SEAM, 250, 600, 250);
        if (focused) {
            g.fill(104, -5, 358, 1, GOLD);
            g.fill(115, -8, 347, -5, CREAM);
            g.fill(104, 247, 358, 252, GOLD);
        }
        String serial = "K-" + number(index);
        print(g, text("christmas"), 193, 21, 21, 210, CREAM);
        int votes = ClientVoteCache.getResults().getOrDefault(index, 0);
        if (ticket.checked && ClientVoteCache.isShowResults()) {
            print(g, Component.literal(serial), 303, 21, 19, 65, CREAM);
            print(g, text("votes").copy().append(" " + votes), 397, 21, 21, 105, CREAM);
        } else {
            print(g, Component.literal(serial), 388, 21, 20, 112, CREAM);
        }
        ChristmasVoteBackdrop.globe(g, index, 346, 55, 102);
        Component name = VoteModePresentation.name(option);
        print(g, name, 179, 84, 34, 313, TYPE);
        int lineWidth = 146;
        var lines = font.split(VoteModePresentation.description(option), lineWidth);
        pose.pushPose();
        pose.translate(24, 117, 0);
        pose.scale(2.06F, 2.06F, 1);
        for (int i = 0; i < Math.min(2, lines.size()); i++)
            g.drawString(font, lines.get(i), 0, i * 12, 0xFF384A40, false);
        pose.popPose();
        if (ticket.tear < 1) drawStub(g, ticket, serial, votes);
        if (ticket.tear >= 0.33F) {
            float progress = VoteFlowFrame.ease((ticket.tear - 0.33F) / 0.27F);
            float size = 0.74F + 0.22F * (1 - progress);
            pose.pushPose();
            pose.translate(383, 190, 0);
            pose.mulPose(Axis.ZP.rotationDegrees(-11F));
            pose.scale(size, size, 1);
            g.blit(STAMP, -90, -42, 0, 0, 180, 84, 180, 84);
            print(g, text("voted").copy().withStyle(ChatFormatting.BOLD), 0, 1, 33, 113, RED_INK);
            pose.popPose();
        }
        pose.popPose();
    }

    /** 悬停只卷起齿线旁的内角，撕断时纸角舒展，整张副券飘落。 */
    private void drawStub(GuiGraphics g, Ticket ticket, String serial, int votes) {
        var pose = g.pose();
        float release = smooth((ticket.tear - 0.12F) / 0.30F);
        float fall = Mth.clamp((ticket.tear - 0.3F) / 0.7F, 0, 1);
        int frame = Math.round((CURL_FRAMES - 1) * smooth(ticket.fold) * (1 - release));
        pose.pushPose();
        // 先绕底部最后一处连接点转开，脱离后才下落，避免主券回中时与副券交叠。
        pose.translate(SEAM - ticket.offset() + fall * 60, 245 + 112 * fall * fall, 0);
        pose.mulPose(Axis.ZP.rotationDegrees(9 * release + 13 * fall));
        pose.translate(67, -120, 0);
        float shrink = 1 - smooth((fall - 0.17F) / 0.83F);
        pose.scale(shrink, shrink, 1);
        pose.translate(-SEAM - 67, -125, 0);
        g.fillGradient(SEAM, 245, 596, 260, 0x9C020D1A, 0x00020D1A);
        if (frame == 0) {
            g.blit(PAPER, SEAM, 0, SEAM, 0, 134, 250, 600, 250);
        } else {
            g.blit(STUB_CURL, SEAM, 0, frame % 4 * 134, frame / 4 * 150, 134, 150, 536, 150 * (CURL_FRAMES / 4));
            g.blit(PAPER, SEAM, 150, SEAM, 150, 134, 100, 600, 250);
        }
        print(g, Component.literal(serial), 550, 25, 19, 78, RED_INK);
        if (ClientVoteCache.isShowResults()) {
            print(g, text("votes"), 533, 79, 19, 100, TYPE);
            print(g, Component.literal(Integer.toString(votes)).withStyle(ChatFormatting.BOLD), 533, 122, 39, 100, TYPE);
        } else {
            print(g, text("departures"), 533, 107, 21, 112, TYPE);
        }
        pose.popPose();
    }

    private void print(GuiGraphics g, Component value, int x, int centerY, int size, int maxWidth, int color) {
        float scale = Math.min(size / (float) font.lineHeight, maxWidth / (float) Math.max(1, font.width(value)));
        centered(g, value, x, centerY - Math.round(font.lineHeight * scale / 2) + 1, scale, color, false);
    }

    int ticketAt(double mouseX, double mouseY) {
        for (Ticket ticket : tickets) if (ticket.contains(mouseX, mouseY)) return ticket.index;
        return -1;
    }

    private int arrowAt(double mouseX, double mouseY) {
        if (tickets.isEmpty() || Math.abs(mouseY - arrowY) > 14) return 0;
        if (firstVisible > 0 && Math.abs(mouseX - (width - arrowX)) <= 9) return -1;
        if (firstVisible + pageSize < ClientVoteCache.getOptions().size() && Math.abs(mouseX - arrowX) <= 9) return 1;
        return 0;
    }

    int pageStep(double mouseX, double mouseY) {
        return arrowAt(mouseX, mouseY) * pageSize;
    }

    int columns() {
        return columns;
    }

    private void renderDetailStrip(GuiGraphics g, int x, int y, int w, int h, int focusIndex) {
        var options = ClientVoteCache.getOptions();
        if (options.isEmpty()) return;
        var option = options.get(focusIndex);
        int seconds = ClientVoteCache.getRemainingSeconds();
        Component timer = seconds < 0 ? Component.empty() : Component.translatable("gui.sre.vote_flow.time", seconds);
        boolean voted = ClientVoteCache.getSelectedIndices().contains(focusIndex);
        Component hint = voted ? text("voted") : text("select_hint");
        int right = x + w - Math.min(w / 2, Math.max(font.width(timer), font.width(hint)) + 24);
        g.fill(x, y, x + w, y + h, 0xF40B2428);
        g.renderOutline(x, y, w, h, BRASS);
        g.fill(x + 3, y + 3, x + 5, y + h - 3, BERRY);
        g.fill(right, y + 6, right + 1, y + h - 6, 0x867D985F);
        int space = right - x - 21;
        g.drawString(font, MapUiGraphics.clip(font, VoteModePresentation.name(option).getString(), space), x + 12, y + 7, GOLD, false);
        var lines = font.split(VoteModePresentation.description(option), space);
        for (int i = 0; i < Math.min(h < 50 ? 1 : 2, lines.size()); i++)
            g.drawString(font, lines.get(i), x + 12, y + 21 + i * 11, MINT, false);
        int cx = (right + x + w) / 2;
        int textW = x + w - right - 12;
        if (seconds >= 0) centered(g, timer, cx, y + h / 2 - 11, Math.min(1.1F, textW / (float) Math.max(1, font.width(timer))),
                seconds <= 10 ? 0xFFFF8372 : GOLD, false);
        centered(g, hint, cx, y + h / 2 + (seconds < 0 ? -4 : 3), Math.min(1F, textW / (float) Math.max(1, font.width(hint))), CREAM, false);
    }

    private void centered(GuiGraphics g, Component value, int x, int y, float scale, int color, boolean shadow) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, value, -font.width(value) / 2, 0, color, shadow);
        g.pose().popPose();
    }

    private static Component text(String key) {
        return Component.translatable("gui.sre.vote_flow." + key);
    }

    private static String number(int index) {
        return (index < 9 ? "0" : "") + (index + 1);
    }

    private void arrow(GuiGraphics g, int dir, int mouseX, int mouseY) {
        int x = dir < 0 ? width - arrowX : arrowX;
        int y = arrowY;
        boolean hover = arrowAt(mouseX, mouseY) == dir;
        g.fill(x - 8, y - 13, x + 9, y + 14, hover ? BERRY : INK);
        g.renderOutline(x - 8, y - 13, 17, 27, hover ? GOLD : BRASS);
        for (int i = -4; i <= 4; i++) {
            int dx = (2 - Math.abs(i)) * dir;
            g.fill(x + dx - 1, y + i, x + dx + 2, y + i + 1, CREAM);
        }
    }
}
