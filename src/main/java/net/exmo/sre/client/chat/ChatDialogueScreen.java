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

package net.exmo.sre.client.chat;

import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.utils.SreI18n;
import net.exmo.sre.client.chat.ChatDialogueData.DialogueChoice;
import net.exmo.sre.client.chat.ChatDialogueData.DialogueLine;
import net.exmo.sre.client.chat.ChatDialogueData.DialogueStyle;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** NPC 对话。分页只影响显示，服务端仍按原始对话行与可见选项下标结算。 */
@Environment(EnvType.CLIENT)
public class ChatDialogueScreen extends Screen {
    private static final long CHAR_INTERVAL_MS = 32;
    private static final long SLIDE_DURATION_MS = 350;
    private static final long SLIDE_OUT_DURATION_MS = 280;

    private ChatDialogueData dialogue;
    private final int focusEntityId;
    private Screen previewParent;
    private int currentLine;
    private long lineStartTime;
    private long screenOpenTime = -1;
    private boolean closingAnim;
    private long closeStartTime;
    private float origYaw, origPitch;
    private float cameraProgress;

    private DialogueLayout layout;
    private final List<TextRow> rows = new ArrayList<>();
    private int firstRow;
    private boolean pageRevealed;
    private int selectedChoiceIndex;
    private int firstChoice;
    private final List<ChoiceBounds> renderedChoiceBounds = new ArrayList<>();

    private record TextRow(int start, int end, int width) {}

    private record ChoiceBounds(int index, int x, int y, int width, int height) {
        boolean contains(double mouseX, double mouseY) {
            return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
        }
    }

    public ChatDialogueScreen(ChatDialogueData dialogue, int focusEntityId) {
        super(Component.literal(dialogue.title));
        this.dialogue = dialogue;
        this.focusEntityId = focusEntityId;
        this.currentLine = startLine(dialogue);
    }

    /** 本地预览不保存、不发送推进包，也不执行客户端命令。 */
    public static ChatDialogueScreen preview(ChatDialogueData dialogue, int line, Screen parent) {
        ChatDialogueScreen screen = new ChatDialogueScreen(dialogue, -1);
        screen.previewParent = Objects.requireNonNull(parent);
        screen.currentLine = Math.clamp(line, 0, Math.max(0, dialogue.lines.size() - 1));
        return screen;
    }

    private static int startLine(ChatDialogueData data) {
        return data.clientStartLine != null && data.clientStartLine >= 0 && data.clientStartLine < data.lines.size()
                ? data.clientStartLine : 0;
    }

    public String getDialogueId() {
        return dialogue.id;
    }

    /** 刷新锁定状态与布局，不重播入场动画。 */
    public void applyServerUpdate(ChatDialogueData updated) {
        if (updated == null || previewParent != null) return;
        dialogue = updated;
        closingAnim = false;
        beginLine(startLine(updated), Util.getMillis());
    }

    @Override
    protected void init() {
        if (screenOpenTime < 0) {
            screenOpenTime = Util.getMillis();
            if (minecraft != null && minecraft.player != null) {
                origYaw = minecraft.player.getYRot();
                origPitch = minecraft.player.getXRot();
            }
            beginLine(currentLine, screenOpenTime + SLIDE_DURATION_MS);
        } else {
            // 调整窗口后保持原页的阅读位置和镜头起点。
            int anchor = rows.isEmpty() ? 0 : rows.get(firstRow).start();
            wrapText();
            while (hasNextPage() && rows.get(pageLimit()).start() <= anchor) firstRow = pageLimit();
        }
    }

    private void beginLine(int index, long now) {
        currentLine = index;
        selectedChoiceIndex = firstChoice = 0;
        lineStartTime = now;
        pageRevealed = false;
        wrapText();
    }

    private void wrapText() {
        layout = DialogueLayout.of(dialogue.style == null ? DialogueStyle.BRASS : dialogue.style, width, height);
        rows.clear();
        renderedChoiceBounds.clear();
        firstRow = 0;
        DialogueLine line = getCurrentLineData();
        if (line == null) {
            startClosing();
            return;
        }
        // 用整句的最终行宽定位，逐字显示时居中点和断行位置不会左右跳动。
        font.getSplitter().splitLines(line.text, layout.textWidth(), Style.EMPTY, false,
                (style, from, to) -> rows.add(new TextRow(from, to, font.width(line.text.substring(from, to)))));
        if (rows.isEmpty()) rows.add(new TextRow(0, 0, 0));
    }

    private int pageLimit() {
        return Math.min(rows.size(), firstRow + layout.rowsPerPage());
    }

    private boolean hasNextPage() {
        return pageLimit() < rows.size();
    }

    private int visibleEnd(String text, long now) {
        int end = rows.get(pageLimit() - 1).end();
        if (pageRevealed) return end;
        int start = rows.get(firstRow).start();
        long count = Math.max(0, (now - lineStartTime) / CHAR_INTERVAL_MS);
        if (count >= end - start) return end;
        // 不把增补平面字符从代理对中间截断。
        return text.offsetByCodePoints(start, Math.min((int) count, text.codePointCount(start, end)));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public void tick() {
        if (minecraft == null || minecraft.player == null) return;
        if (closingAnim) {
            cameraProgress = Math.max(cameraProgress - 0.06F, 0.0F);
            applyCameraFocus();
            if (Util.getMillis() - closeStartTime > SLIDE_OUT_DURATION_MS) {
                minecraft.setScreen(previewParent);
            }
        } else if (focusEntityId >= 0) {
            cameraProgress = Math.min(cameraProgress + 0.04F, 1.0F);
            applyCameraFocus();
        }
    }

    private void applyCameraFocus() {
        if (minecraft == null || minecraft.player == null || minecraft.level == null || focusEntityId < 0) return;
        Entity target = minecraft.level.getEntity(focusEntityId);
        if (target == null) return;
        double dx = target.getX() - minecraft.player.getX();
        double dy = target.getEyeY() - minecraft.player.getEyeY();
        double dz = target.getZ() - minecraft.player.getZ();
        double dist = Math.sqrt(dx * dx + dz * dz);
        float targetYaw = (float) (Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F;
        float targetPitch = (float) -(Mth.atan2(dy, dist) * (180.0 / Math.PI));
        float t = cameraProgress;
        float eased = t < 0.5F ? 4.0F * t * t * t : 1.0F - (float) Math.pow(-2.0 * t + 2.0, 3) / 2.0F;
        float yaw = origYaw + Mth.wrapDegrees(targetYaw - origYaw) * eased;
        float pitch = Mth.lerp(eased, origPitch, targetPitch);
        minecraft.player.setYRot(yaw);
        minecraft.player.setXRot(pitch);
        minecraft.player.yRotO = yaw;
        minecraft.player.xRotO = pitch;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        renderedChoiceBounds.clear();
        DialogueLine line = getCurrentLineData();
        if (line == null || rows.isEmpty()) return;
        long now = Util.getMillis();
        float t = closingAnim ? (now - closeStartTime) / (float) SLIDE_OUT_DURATION_MS
                : 1.0F - (now - screenOpenTime) / (float) SLIDE_DURATION_MS;
        t = Mth.clamp(t, 0, 1);
        float visibility = 1 - t * t * t;
        if (visibility < 0.05F) return;
        int panelH = layout.panelHeight(rows.size());
        int y = layout.bottom() - panelH + Math.round((1 - visibility) * 24);
        int end = visibleEnd(line.text, now);
        boolean finished = end >= rows.get(pageLimit() - 1).end();
        drawFrame(g, y, panelH, visibility, now, finished);
        drawSpeech(g, line, y, end, visibility, now, finished);
        if (finished && !closingAnim) {
            boolean choosing = !hasNextPage() && line.hasChoices();
            boolean last = !hasNextPage() && line.nextLine < 0 && currentLine == dialogue.lines.size() - 1;
            String hint = SreI18n.tr(choosing ? "sre.auto.42d6f1a0cadc" : last ? "sre.auto.426857ddb7d3" : "sre.auto.89e5e44cda6a");
            int hintX = layout.centered() ? (width - font.width(hint)) / 2
                    : layout.x() + layout.width() - DialogueLayout.PAD - font.width(hint);
            int alpha = (int) ((218 + 35 * Math.sin(now / 320.0)) * visibility);
            g.drawString(font, hint, hintX, y + panelH - 15, SRETheme.withAlpha(SRETheme.TITLE, alpha), transparent());
            if (choosing) drawChoices(g, line.choices, y, mouseX, mouseY, visibility);
        }
    }

    private boolean transparent() {
        return layout.style() == DialogueStyle.SUBTITLE;
    }

    private static int fade(int color, float visibility) {
        return SRETheme.withAlpha(color, Math.round((color >>> 24) * visibility));
    }

    private String fit(String text, int available) {
        if (font.width(text) <= available) return text;
        return font.plainSubstrByWidth(text, Math.max(0, available - font.width("…"))) + "…";
    }

    private void drawFrame(GuiGraphics g, int y, int h, float visibility, long now, boolean finished) {
        int x = layout.x(), w = layout.width();
        int left = x + DialogueLayout.PAD;
        int titleY = y + 8;
        int brass = fade(SRETheme.BRASS, visibility);
        int border = fade(SRETheme.BORDER, visibility);
        switch (layout.style()) {
            case BRASS -> {
                UiSurface.panel(g, x, y, w, h, fade(SRETheme.SURFACE_TOP_SOFT, visibility), border);
                g.fill(left, y + 20, x + w - DialogueLayout.PAD, y + 21, fade(SRETheme.CARD_BORDER, visibility));
                int meterW = Math.min(88, w / 4);
                g.fill(left, y + h - 12, left + meterW, y + h - 10, border);
                g.fill(left, y + h - 12, left + meterW * (currentLine + 1) / dialogue.lines.size(), y + h - 10, brass);
            }
            case SUBTITLE -> {
                // 无面板、无全屏遮罩；把标题和进度让到画面边缘。
                titleY = 10;
            }
            case CINEMA -> {
                titleY = 8;
                g.fill(0, 0, width, 24, fade(SRETheme.SCREEN_BOTTOM, visibility));
                g.fill(0, y, width, y + h, fade(SRETheme.SCREEN_BOTTOM, visibility));
                g.fill(0, y, width, y + 1, border);
            }
            case RADIO -> {
                UiSurface.panel(g, x, y, w, h, fade(SRETheme.CARD_BG, visibility), border);
                UiSurface.roundRect(g, x + 1, y + 1, x + w - 1, y + 21, UiSurface.RADIUS_ROW,
                        fade(SRETheme.SURFACE_TOP, visibility));
                for (int i = 0; i < 5; i++) {
                    int bar = finished ? i + 2 : 2 + (int) (4 * Math.abs(Math.sin(now / 125.0 + i * 0.8)));
                    g.fill(left + 3 * i, y + 11 - bar, left + 3 * i + 2, y + 11 + bar, brass);
                }
                left += 22;
            }
        }
        String progress = (currentLine + 1) + " / " + dialogue.lines.size();
        if (rows.size() > layout.rowsPerPage()) {
            progress += "   ·   " + (1 + firstRow / layout.rowsPerPage()) + "/" + Math.ceilDiv(rows.size(), layout.rowsPerPage());
        }
        int right = x + w - DialogueLayout.PAD - font.width(progress);
        g.drawString(font, fit(dialogue.title, right - left - 8), left, titleY, brass, transparent());
        g.drawString(font, progress, right, titleY, fade(SRETheme.TITLE, visibility), transparent());
    }

    private void drawSpeech(GuiGraphics g, DialogueLine line, int y, int end, float visibility, long now, boolean finished) {
        boolean center = layout.centered();
        int left = layout.x() + DialogueLayout.PAD;
        int nameY = y + (center ? 14 : 26);
        int accent = fade(SRETheme.BRASS, visibility);
        int speakerColor = line.color.isBlank() ? SRETheme.TITLE : SRETheme.withAlpha(line.parseColor(), 255);
        String name = fit(line.speaker, layout.textWidth() - (center ? 64 : 0));
        int nameX = center ? (width - font.width(name)) / 2 : left;
        if (!name.isEmpty()) {
            if (center) {
                int right = nameX + font.width(name);
                g.fill(nameX - 28, nameY + 4, nameX - 6, nameY + 5, accent);
                g.fill(right + 6, nameY + 4, right + 28, nameY + 5, accent);
            } else {
                g.fill(left - 6, nameY - 1, left - 4, nameY + 9, accent);
            }
            g.drawString(font, name, nameX, nameY, fade(speakerColor, visibility), transparent());
        }
        int textY = nameY + (name.isEmpty() ? 4 : 16);
        int body = fade(SRETheme.BODY, visibility);
        for (int i = firstRow; i < pageLimit(); i++) {
            TextRow row = rows.get(i);
            if (row.start() > end) break;
            String text = line.text.substring(row.start(), Math.min(row.end(), end));
            int tx = center ? (width - row.width()) / 2 : left;
            int ty = textY + (i - firstRow) * DialogueLayout.ROW;
            g.drawString(font, text, tx, ty, body, transparent());
            if (!finished && end < row.end() && now / 380 % 2 == 0) {
                int cx = tx + font.width(text) + 1;
                g.fill(cx, ty, cx + 1, ty + 9, accent);
            }
        }
    }

    private void drawChoices(GuiGraphics g, List<DialogueChoice> choices, int panelY, int mouseX, int mouseY, float visibility) {
        int count = layout.choicesShown(rows.size(), choices.size());
        firstChoice = Math.clamp(firstChoice, selectedChoiceIndex - count + 1, selectedChoiceIndex);
        firstChoice = Math.clamp(firstChoice, 0, choices.size() - count);
        int x = layout.choiceX(), w = layout.choiceWidth();
        int listH = count * DialogueLayout.CHOICE;
        int top = panelY - listH - 6;
        String tooltip = null;
        for (int i = firstChoice; i < firstChoice + count; i++) {
            DialogueChoice choice = choices.get(i);
            int y = top + (i - firstChoice) * DialogueLayout.CHOICE;
            ChoiceBounds bounds = new ChoiceBounds(i, x, y, w, DialogueLayout.CHOICE - 3);
            renderedChoiceBounds.add(bounds);
            boolean locked = Boolean.TRUE.equals(choice.clientLocked);
            boolean hover = bounds.contains(mouseX, mouseY);
            boolean selected = selectedChoiceIndex == i;
            if (!transparent()) {
                int fill = locked ? SRETheme.SURFACE_TOP : selected ? SRETheme.SELECTED_TOP
                        : hover ? SRETheme.CARD_BG_HOVER : SRETheme.CARD_BG;
                int edge = !locked && (hover || selected) ? SRETheme.BRASS : SRETheme.CARD_BORDER;
                UiSurface.card(g, x, y, w, bounds.height(), fade(fill, visibility), fade(edge, visibility), UiSurface.RADIUS_ROW);
            }
            String label = formatChoiceLabel(i, choice);
            String visible = fit(label, w - 32);
            int tx = layout.centered() ? x + (w - font.width(visible)) / 2 : x + 16;
            int color = locked ? SRETheme.MUTED : selected || hover ? SRETheme.TITLE : SRETheme.BODY;
            if (selected) g.drawString(font, "▶", tx - 11, y + 5, fade(color, visibility), transparent());
            g.drawString(font, visible, tx, y + 5, fade(color, visibility), transparent());
            if (hover && !visible.equals(label)) tooltip = label;
        }
        if (choices.size() > count) {
            int h = listH - 3;
            int thumbH = Math.max(10, h * count / choices.size());
            int thumbY = top + firstChoice * (h - thumbH) / (choices.size() - count);
            UiSurface.scrollbar(g, x + w + 3, top, h, thumbY, thumbH, false);
        }
        if (tooltip != null) {
            g.renderTooltip(font, font.split(Component.literal(tooltip), Math.min(280, width - 36)), mouseX, mouseY);
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (closingAnim) return true;
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            startClosing();
            return true;
        }
        if (isSelectingChoice()) {
            if (keyCode == GLFW.GLFW_KEY_UP || keyCode == GLFW.GLFW_KEY_W) {
                moveChoiceSelection(-1);
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_DOWN || keyCode == GLFW.GLFW_KEY_S) {
                moveChoiceSelection(1);
                return true;
            }
            if (keyCode >= GLFW.GLFW_KEY_1 && keyCode <= GLFW.GLFW_KEY_9) {
                int index = keyCode - GLFW.GLFW_KEY_1;
                if (renderedChoiceBounds.stream().anyMatch(bounds -> bounds.index() == index)) {
                    selectedChoiceIndex = index;
                    advanceDialogue();
                }
                return true;
            }
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_SPACE || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            advanceDialogue();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!closingAnim && isSelectingChoice() && scrollY != 0) {
            moveChoiceSelection(scrollY > 0 ? -1 : 1);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (closingAnim) return true;
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);
        if (isSelectingChoice()) {
            for (ChoiceBounds bounds : renderedChoiceBounds) {
                if (bounds.contains(mouseX, mouseY)) {
                    selectedChoiceIndex = bounds.index();
                    advanceDialogue();
                    break;
                }
            }
            // 点空白不能默认选中第一项（可能是付费交易）。
            return true;
        }
        advanceDialogue();
        return true;
    }

    private void advanceDialogue() {
        long now = Util.getMillis();
        DialogueLine line = getCurrentLineData();
        if (line == null) {
            startClosing();
            return;
        }
        if (visibleEnd(line.text, now) < rows.get(pageLimit() - 1).end()) {
            pageRevealed = true;
            return;
        }
        if (hasNextPage()) {
            firstRow = pageLimit();
            pageRevealed = false;
            lineStartTime = now;
            return;
        }
        int next;
        if (line.hasChoices()) {
            DialogueChoice choice = line.choices.get(selectedChoiceIndex);
            if (Boolean.TRUE.equals(choice.clientLocked)) return;
            submit(selectedChoiceIndex, choice.runsOnServer() ? "" : choice.command);
            next = choice.opensDialogue() || opensOtherScreen(choice.actionType) ? -1 : choice.nextLine;
        } else {
            submit(-1, line.runsOnServer() ? "" : line.command);
            next = line.nextLine >= 0 && line.nextLine < dialogue.lines.size() ? line.nextLine : currentLine + 1;
            if (opensOtherScreen(line.actionType)) next = -1;
        }
        if (next >= 0 && next < dialogue.lines.size()) beginLine(next, now);
        else startClosing();
    }

    private void submit(int choice, String command) {
        if (previewParent != null) return;
        runClientCommand(command);
        ClientPlayNetworking.send(ChatDialogueAdvancePayload.select(dialogue.id, currentLine, choice, focusEntityId));
    }

    private static boolean opensOtherScreen(String action) {
        return "OPEN_TRADE".equals(action) || "BRIBE_WITNESS".equals(action);
    }

    private static String formatChoiceLabel(int index, DialogueChoice choice) {
        StringBuilder sb = new StringBuilder();
        sb.append(index + 1).append(". ").append(choice.text);
        if (choice.costCoins > 0) sb.append(" [-").append(choice.costCoins).append(SreI18n.tr("sre.auto.e773dd8624a4"));
        if (choice.rewardCoins > 0) sb.append(" [+").append(choice.rewardCoins).append(SreI18n.tr("sre.auto.e773dd8624a4"));
        if (choice.costItems != null && !choice.costItems.isEmpty()) sb.append(SreI18n.tr("sre.auto.190db4215ed1"));
        if (choice.rewardItems != null && !choice.rewardItems.isEmpty()) sb.append(SreI18n.tr("sre.auto.d8cb8f5f1f0e"));
        if ("OPEN_TRADE".equals(choice.actionType)) sb.append(SreI18n.tr("sre.auto.508927edc1b5"));
        if (Boolean.TRUE.equals(choice.clientLocked)) {
            String reason = choice.clientLockReason != null && !choice.clientLockReason.isEmpty()
                    ? choice.clientLockReason : SreI18n.tr("sre.auto.32b074e1aa23");
            sb.append(" [").append(reason).append("]");
        }
        return sb.toString();
    }

    private void startClosing() {
        if (!closingAnim) {
            closingAnim = true;
            closeStartTime = Util.getMillis();
        }
    }

    private void runClientCommand(String command) {
        if (command == null || command.isBlank() || minecraft == null || minecraft.player == null
                || minecraft.player.connection == null) return;
        String normalized = command.trim();
        if (normalized.startsWith("/")) normalized = normalized.substring(1).trim();
        if (!normalized.isEmpty()) minecraft.player.connection.sendCommand(normalized);
    }

    private DialogueLine getCurrentLineData() {
        if (currentLine < 0 || currentLine >= dialogue.lines.size()) return null;
        return dialogue.lines.get(currentLine);
    }

    private boolean isSelectingChoice() {
        DialogueLine line = getCurrentLineData();
        return line != null && line.hasChoices() && !hasNextPage()
                && visibleEnd(line.text, Util.getMillis()) >= rows.getLast().end();
    }

    private void moveChoiceSelection(int delta) {
        DialogueLine line = getCurrentLineData();
        if (line == null || !line.hasChoices()) return;
        selectedChoiceIndex = Math.floorMod(selectedChoiceIndex + delta, line.choices.size());
    }
}
