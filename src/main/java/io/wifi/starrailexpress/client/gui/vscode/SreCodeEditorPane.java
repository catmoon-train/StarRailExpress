package io.wifi.starrailexpress.client.gui.vscode;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.*;

/**
 * SRE 工作台内嵌的 VSCode Dark+ 多行代码编辑器：支持 JSON 高亮/校验/格式化，以及命令板 Brigadier 实时补全。
 */
@Environment(EnvType.CLIENT)
public final class SreCodeEditorPane {

    public enum Language {
        JSON,
        MCFUNCTION
    }

    private static final Gson PRETTY_GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Gson COMPACT_GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final int LINE_H = 12;

    private final Font font;
    private final SreFieldAutocompleteOverlay autocomplete = new SreFieldAutocompleteOverlay();

    private Language language = Language.JSON;
    private final List<String> lines = new ArrayList<>(List.of(""));
    private final Deque<List<String>> undoStack = new ArrayDeque<>();
    private final Deque<List<String>> redoStack = new ArrayDeque<>();

    private int cursorLine = 0;
    private int cursorCol = 0;
    private int selAnchorLine = 0;
    private int selAnchorCol = 0;
    private boolean hasSelection = false;
    private int scrollX = 0;
    private int scrollY = 0;
    private boolean dragging = false;

    private int x, y, width, height;
    private String parseError = "";
    private Runnable onModified;

    public SreCodeEditorPane(Font font) {
        this.font = font;
    }

    public void setBounds(int x, int y, int width, int height) {
        this.x = x;
        this.y = y;
        this.width = Math.max(80, width);
        this.height = Math.max(40, height);
    }

    public void setOnModified(Runnable onModified) {
        this.onModified = onModified;
    }

    public void setLanguage(Language language) {
        this.language = language;
        autocomplete.hide();
        revalidate();
    }

    public Language getLanguage() {
        return language;
    }

    public void setText(String text, boolean clearUndo) {
        lines.clear();
        String norm = (text == null ? "" : text).replace("\r\n", "\n").replace("\r", "\n");
        Collections.addAll(lines, norm.split("\n", -1));
        if (lines.isEmpty()) lines.add("");
        cursorLine = Math.min(cursorLine, lines.size() - 1);
        cursorCol = Math.min(cursorCol, lines.get(cursorLine).length());
        hasSelection = false;
        if (clearUndo) {
            undoStack.clear();
            redoStack.clear();
        }
        revalidate();
        ensureCursorVisible();
    }

    public String getText() {
        return String.join("\n", lines);
    }

    public String getParseError() {
        return parseError;
    }

    public int cursorLine() {
        return cursorLine;
    }

    public int cursorCol() {
        return cursorCol;
    }

    public boolean formatJson(boolean pretty) {
        if (language != Language.JSON) return false;
        try {
            var el = JsonParser.parseString(getText());
            pushUndo();
            setText(pretty ? PRETTY_GSON.toJson(el) : COMPACT_GSON.toJson(el), false);
            notifyModified();
            return true;
        } catch (Exception e) {
            parseError = e.getMessage();
            return false;
        }
    }

    public void revalidate() {
        parseError = "";
        if (language == Language.JSON) {
            try {
                JsonParser.parseString(getText());
            } catch (Exception e) {
                parseError = e.getMessage() == null ? "Invalid JSON" : e.getMessage();
            }
        }
    }

    public void render(GuiGraphics g, int mouseX, int mouseY, int screenW, int screenH) {
        g.fill(x, y, x + width, y + height, 0xFF1E1E1E);
        int gw = gutterWidth();
        g.fill(x + gw, y, x + gw + 1, y + height, 0xFF2D2D2D);

        int textX = textAreaX();
        int firstLine = Math.max(0, scrollY / LINE_H);
        int visLines = Math.max(1, (height - 6) / LINE_H) + 2;
        int lastLine = Math.min(lines.size() - 1, firstLine + visLines);
        int[] sStart = hasSelection() ? selectionStart() : null;
        int[] sEnd = hasSelection() ? selectionEnd() : null;

        g.enableScissor(x, y, x + width, y + height);
        for (int i = firstLine; i <= lastLine; i++) {
            int ry = y + 4 + i * LINE_H - scrollY;
            if (ry + LINE_H < y || ry > y + height) continue;
            if (i == cursorLine) {
                g.fill(x + gw + 1, ry - 1, x + width - 6, ry + LINE_H - 1, 0xFF2A2D2E);
            }
            String num = String.valueOf(i + 1);
            g.drawString(font, num, x + gw - 5 - font.width(num), ry + 1,
                    i == cursorLine ? 0xFFC6C6C6 : 0xFF858585, false);

            String line = lines.get(i);
            if (sStart != null && sEnd != null && i >= sStart[0] && i <= sEnd[0]) {
                int sc = (i == sStart[0]) ? sStart[1] : 0;
                int ec = (i == sEnd[0]) ? sEnd[1] : line.length();
                int sx = textX - scrollX + font.width(line.substring(0, Math.min(sc, line.length())));
                int ex = textX - scrollX + font.width(line.substring(0, Math.min(ec, line.length())));
                if (ex > sx) {
                    g.fill(Math.max(textX, sx), ry - 1, Math.min(x + width - 6, ex), ry + LINE_H - 1, 0x66264F78);
                }
            }

            renderHighlightedLine(g, line, textX - scrollX, ry + 1);

            if (i == cursorLine && (System.currentTimeMillis() / 530L) % 2 == 0) {
                int cx = textX - scrollX + font.width(line.substring(0, Math.min(cursorCol, line.length())));
                if (cx >= textX - 1 && cx <= x + width - 6) {
                    g.fill(cx, ry - 1, cx + 1, ry + LINE_H - 1, 0xFFFFFFFF);
                }
            }
        }
        int maxSy = maxScrollY();
        if (maxSy > 0) {
            int trackH = height - 4;
            int thumbH = Math.max(16, (int) ((float) height * height / (maxSy + height)));
            int thumbY = y + 2 + (int) ((long) (trackH - thumbH) * scrollY / maxSy);
            g.fill(x + width - 6, thumbY, x + width - 1, thumbY + thumbH, 0x66797979);
        }
        g.disableScissor();

        if (!parseError.isEmpty()) {
            g.fill(x, y + height - 15, x + width, y + height, 0xCC5A1D1D);
            g.drawString(font, font.plainSubstrByWidth(parseError, width - 10), x + 5, y + height - 12, 0xFFF14C4C, false);
        }

        if (autocomplete.isVisible()) {
            String cur = lines.get(cursorLine);
            int cx = textX - scrollX + font.width(cur.substring(0, Math.min(cursorCol, cur.length())));
            int cy = y + 4 + cursorLine * LINE_H - scrollY + LINE_H + 2;
            autocomplete.render(g, font, cx, cy, screenW, screenH);
        }
    }

    private void renderHighlightedLine(GuiGraphics g, String line, int drawX, int yPos) {
        if (line.isEmpty()) return;
        String trimmed = line.stripLeading();
        if (language == Language.MCFUNCTION && trimmed.startsWith("#")) {
            g.drawString(font, line, drawX, yPos, 0xFF6A9955, false);
            return;
        }
        if (language == Language.MCFUNCTION) {
            int lead = line.length() - trimmed.length();
            if (lead > 0) {
                drawX += font.width(line.substring(0, lead));
            }
            String[] tokens = trimmed.split("(?<= )");
            boolean first = true;
            for (String tok : tokens) {
                int color = 0xFFD4D4D4;
                String t = tok.trim();
                if (first && !t.isEmpty()) {
                    color = 0xFF569CD6;
                    first = false;
                } else if (t.startsWith("@") || t.startsWith("<")) {
                    color = 0xFF4EC9B0;
                } else if (t.contains(":") || t.startsWith("#")) {
                    color = 0xFFDCDCAA;
                } else if (t.startsWith("\"")) {
                    color = 0xFFCE9178;
                } else if (t.matches("^[~^]?[-+]?[0-9]+(\\.[0-9]+)?$")) {
                    color = 0xFFB5CEA8;
                }
                g.drawString(font, tok, drawX, yPos, color, false);
                drawX += font.width(tok);
            }
            return;
        }

        // 简易 JSON 行高亮
        int i = 0;
        while (i < line.length()) {
            char c = line.charAt(i);
            if (c == '"') {
                int end = i + 1;
                while (end < line.length()) {
                    if (line.charAt(end) == '\\' && end + 1 < line.length()) {
                        end += 2;
                    } else if (line.charAt(end) == '"') {
                        end++;
                        break;
                    } else {
                        end++;
                    }
                }
                int after = end;
                while (after < line.length() && line.charAt(after) == ' ') after++;
                boolean isKey = after < line.length() && line.charAt(after) == ':';
                String seg = line.substring(i, end);
                g.drawString(font, seg, drawX, yPos, isKey ? 0xFF9CDCFE : 0xFFCE9178, false);
                drawX += font.width(seg);
                i = end;
            } else if (Character.isDigit(c) || (c == '-' && i + 1 < line.length() && Character.isDigit(line.charAt(i + 1)))) {
                int end = i + 1;
                while (end < line.length() && (Character.isDigit(line.charAt(end)) || line.charAt(end) == '.')) end++;
                String seg = line.substring(i, end);
                g.drawString(font, seg, drawX, yPos, 0xFFB5CEA8, false);
                drawX += font.width(seg);
                i = end;
            } else {
                int end = i + 1;
                while (end < line.length() && line.charAt(end) != '"' && !Character.isDigit(line.charAt(end))) end++;
                String seg = line.substring(i, end);
                int col = (seg.contains("true") || seg.contains("false") || seg.contains("null")) ? 0xFF569CD6 : 0xFFD4D4D4;
                g.drawString(font, seg, drawX, yPos, col, false);
                drawX += font.width(seg);
                i = end;
            }
        }
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (autocomplete.isVisible() && autocomplete.mouseClicked(mouseX, myOr(mouseY), button, this::acceptCandidate)) {
            return true;
        }
        if (mouseX < x || mouseX >= x + width || mouseY < y || mouseY >= y + height) {
            autocomplete.hide();
            return false;
        }
        if (button == 0) {
            autocomplete.hide();
            int[] pos = hitTest(mouseX, mouseY);
            setCursor(pos[0], pos[1], Screen.hasShiftDown());
            dragging = true;
            ensureCursorVisible();
            return true;
        }
        return false;
    }

    private static double myOr(double v) {
        return v;
    }

    public boolean mouseDragged(double mouseX, double mouseY, int button) {
        if (dragging && button == 0) {
            int[] pos = hitTest(mouseX, mouseY);
            setCursor(pos[0], pos[1], true);
            ensureCursorVisible();
            return true;
        }
        return false;
    }

    public boolean mouseReleased(int button) {
        if (dragging && button == 0) {
            dragging = false;
            return true;
        }
        return false;
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double scrollYDelta) {
        if (mouseX < x || mouseX >= x + width || mouseY < y || mouseY >= y + height) return false;
        scrollY = Mth.clamp(scrollY - (int) (scrollYDelta * LINE_H * 3), 0, maxScrollY());
        return true;
    }

    public boolean keyPressed(int keyCode) {
        if (autocomplete.isVisible() && autocomplete.keyPressed(keyCode, this::acceptCandidate)) {
            return true;
        }
        boolean ctrl = Screen.hasControlDown();
        boolean shift = Screen.hasShiftDown();
        if (ctrl && keyCode == GLFW.GLFW_KEY_SPACE && language == Language.MCFUNCTION) {
            autocomplete.trigger(SreFieldAutocompleteOverlay.Kind.COMMAND, lines.get(cursorLine), cursorCol);
            return true;
        }
        if (ctrl && keyCode == GLFW.GLFW_KEY_A) {
            selAnchorLine = 0;
            selAnchorCol = 0;
            cursorLine = lines.size() - 1;
            cursorCol = lines.get(cursorLine).length();
            hasSelection = true;
            return true;
        }
        if (ctrl && keyCode == GLFW.GLFW_KEY_C) {
            if (hasSelection()) {
                Minecraft.getInstance().keyboardHandler.setClipboard(getSelectedText());
            }
            return true;
        }
        if (ctrl && keyCode == GLFW.GLFW_KEY_X) {
            if (hasSelection()) {
                Minecraft.getInstance().keyboardHandler.setClipboard(getSelectedText());
                pushUndo();
                deleteSelection();
                revalidate();
                notifyModified();
            }
            return true;
        }
        if (ctrl && keyCode == GLFW.GLFW_KEY_V) {
            String clip = Minecraft.getInstance().keyboardHandler.getClipboard();
            if (clip != null && !clip.isEmpty()) {
                pushUndo();
                insertText(clip);
                revalidate();
                ensureCursorVisible();
                notifyModified();
            }
            return true;
        }
        if (ctrl && keyCode == GLFW.GLFW_KEY_Z) {
            if (!undoStack.isEmpty()) {
                redoStack.push(new ArrayList<>(lines));
                lines.clear();
                lines.addAll(undoStack.pop());
                cursorLine = Math.min(cursorLine, lines.size() - 1);
                cursorCol = Math.min(cursorCol, lines.get(cursorLine).length());
                hasSelection = false;
                revalidate();
                notifyModified();
            }
            return true;
        }
        if (ctrl && keyCode == GLFW.GLFW_KEY_Y) {
            if (!redoStack.isEmpty()) {
                undoStack.push(new ArrayList<>(lines));
                lines.clear();
                lines.addAll(redoStack.pop());
                cursorLine = Math.min(cursorLine, lines.size() - 1);
                cursorCol = Math.min(cursorCol, lines.get(cursorLine).length());
                hasSelection = false;
                revalidate();
                notifyModified();
            }
            return true;
        }
        switch (keyCode) {
            case GLFW.GLFW_KEY_LEFT -> {
                if (cursorCol > 0) setCursor(cursorLine, cursorCol - 1, shift);
                else if (cursorLine > 0) setCursor(cursorLine - 1, lines.get(cursorLine - 1).length(), shift);
                ensureCursorVisible();
                return true;
            }
            case GLFW.GLFW_KEY_RIGHT -> {
                if (cursorCol < lines.get(cursorLine).length()) setCursor(cursorLine, cursorCol + 1, shift);
                else if (cursorLine < lines.size() - 1) setCursor(cursorLine + 1, 0, shift);
                ensureCursorVisible();
                return true;
            }
            case GLFW.GLFW_KEY_UP -> {
                setCursor(cursorLine - 1, cursorCol, shift);
                ensureCursorVisible();
                return true;
            }
            case GLFW.GLFW_KEY_DOWN -> {
                setCursor(cursorLine + 1, cursorCol, shift);
                ensureCursorVisible();
                return true;
            }
            case GLFW.GLFW_KEY_HOME -> {
                setCursor(ctrl ? 0 : cursorLine, 0, shift);
                ensureCursorVisible();
                return true;
            }
            case GLFW.GLFW_KEY_END -> {
                int tl = ctrl ? lines.size() - 1 : cursorLine;
                setCursor(tl, lines.get(tl).length(), shift);
                ensureCursorVisible();
                return true;
            }
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                pushUndo();
                insertText("\n");
                autocomplete.hide();
                revalidate();
                ensureCursorVisible();
                notifyModified();
                return true;
            }
            case GLFW.GLFW_KEY_BACKSPACE -> {
                pushUndo();
                backspace();
                revalidate();
                ensureCursorVisible();
                if (language == Language.MCFUNCTION) {
                    autocomplete.trigger(SreFieldAutocompleteOverlay.Kind.COMMAND, lines.get(cursorLine), cursorCol);
                }
                notifyModified();
                return true;
            }
            case GLFW.GLFW_KEY_DELETE -> {
                pushUndo();
                deleteForward();
                revalidate();
                ensureCursorVisible();
                notifyModified();
                return true;
            }
            case GLFW.GLFW_KEY_TAB -> {
                pushUndo();
                insertText("  ");
                ensureCursorVisible();
                notifyModified();
                return true;
            }
        }
        return false;
    }

    public boolean charTyped(char ch) {
        if (ch < 32 || ch == 127) return false;
        pushUndo();
        insertText(String.valueOf(ch));
        revalidate();
        ensureCursorVisible();
        if (language == Language.MCFUNCTION && (Character.isLetterOrDigit(ch) || ch == ' ' || ch == ':' || ch == '@' || ch == '<')) {
            autocomplete.trigger(SreFieldAutocompleteOverlay.Kind.COMMAND, lines.get(cursorLine), cursorCol);
        } else {
            autocomplete.hide();
        }
        notifyModified();
        return true;
    }

    private void acceptCandidate(SreFieldAutocompleteOverlay.Candidate c) {
        pushUndo();
        String cur = lines.get(cursorLine);
        int s = Mth.clamp(c.replaceStart(), 0, cur.length());
        int e = Mth.clamp(c.replaceEnd(), s, cur.length());
        lines.set(cursorLine, cur.substring(0, s) + c.insertText() + cur.substring(e));
        cursorCol = s + c.insertText().length();
        hasSelection = false;
        revalidate();
        ensureCursorVisible();
        notifyModified();
    }

    private void pushUndo() {
        undoStack.push(new ArrayList<>(lines));
        if (undoStack.size() > 100) undoStack.removeLast();
        redoStack.clear();
    }

    private void insertText(String text) {
        if (hasSelection()) deleteSelection();
        String norm = text.replace("\r\n", "\n").replace("\r", "\n");
        String cur = lines.get(cursorLine);
        String before = cur.substring(0, cursorCol);
        String after = cur.substring(cursorCol);
        String[] parts = norm.split("\n", -1);
        if (parts.length == 1) {
            lines.set(cursorLine, before + parts[0] + after);
            cursorCol += parts[0].length();
        } else {
            lines.set(cursorLine, before + parts[0]);
            for (int i = 1; i < parts.length - 1; i++) {
                lines.add(cursorLine + i, parts[i]);
            }
            lines.add(cursorLine + parts.length - 1, parts[parts.length - 1] + after);
            cursorLine += parts.length - 1;
            cursorCol = parts[parts.length - 1].length();
        }
    }

    private void backspace() {
        if (hasSelection()) {
            deleteSelection();
            return;
        }
        if (cursorCol > 0) {
            String cur = lines.get(cursorLine);
            lines.set(cursorLine, cur.substring(0, cursorCol - 1) + cur.substring(cursorCol));
            cursorCol--;
        } else if (cursorLine > 0) {
            String cur = lines.remove(cursorLine);
            cursorLine--;
            String prev = lines.get(cursorLine);
            cursorCol = prev.length();
            lines.set(cursorLine, prev + cur);
        }
    }

    private void deleteForward() {
        if (hasSelection()) {
            deleteSelection();
            return;
        }
        String cur = lines.get(cursorLine);
        if (cursorCol < cur.length()) {
            lines.set(cursorLine, cur.substring(0, cursorCol) + cur.substring(cursorCol + 1));
        } else if (cursorLine < lines.size() - 1) {
            String next = lines.remove(cursorLine + 1);
            lines.set(cursorLine, cur + next);
        }
    }

    private void setCursor(int line, int col, boolean extend) {
        int nl = Mth.clamp(line, 0, lines.size() - 1);
        int nc = Mth.clamp(col, 0, lines.get(nl).length());
        if (extend) {
            if (!hasSelection) {
                selAnchorLine = cursorLine;
                selAnchorCol = cursorCol;
                hasSelection = true;
            }
        } else {
            hasSelection = false;
            selAnchorLine = nl;
            selAnchorCol = nc;
        }
        cursorLine = nl;
        cursorCol = nc;
    }

    private boolean hasSelection() {
        return hasSelection && (selAnchorLine != cursorLine || selAnchorCol != cursorCol);
    }

    private int[] selectionStart() {
        if (selAnchorLine < cursorLine || (selAnchorLine == cursorLine && selAnchorCol <= cursorCol)) {
            return new int[]{selAnchorLine, selAnchorCol};
        }
        return new int[]{cursorLine, cursorCol};
    }

    private int[] selectionEnd() {
        if (selAnchorLine > cursorLine || (selAnchorLine == cursorLine && selAnchorCol > cursorCol)) {
            return new int[]{selAnchorLine, selAnchorCol};
        }
        return new int[]{cursorLine, cursorCol};
    }

    private String getSelectedText() {
        int[] s = selectionStart();
        int[] e = selectionEnd();
        if (s[0] == e[0]) return lines.get(s[0]).substring(s[1], e[1]);
        StringBuilder sb = new StringBuilder(lines.get(s[0]).substring(s[1]));
        for (int i = s[0] + 1; i < e[0]; i++) sb.append('\n').append(lines.get(i));
        sb.append('\n').append(lines.get(e[0]), 0, e[1]);
        return sb.toString();
    }

    private void deleteSelection() {
        int[] s = selectionStart();
        int[] e = selectionEnd();
        String head = lines.get(s[0]).substring(0, s[1]);
        String tail = lines.get(e[0]).substring(e[1]);
        for (int i = e[0]; i > s[0]; i--) lines.remove(i);
        lines.set(s[0], head + tail);
        cursorLine = s[0];
        cursorCol = s[1];
        hasSelection = false;
    }

    private int[] hitTest(double mx, double my) {
        int line = Mth.clamp((int) ((my - y - 4 + scrollY) / LINE_H), 0, lines.size() - 1);
        String text = lines.get(line);
        int targetPx = (int) (mx - textAreaX() + scrollX);
        int bestCol = 0;
        int bestDist = Math.abs(targetPx);
        int acc = 0;
        for (int c = 1; c <= text.length(); c++) {
            acc += font.width(text.substring(c - 1, c));
            int d = Math.abs(targetPx - acc);
            if (d < bestDist) {
                bestDist = d;
                bestCol = c;
            }
        }
        return new int[]{line, bestCol};
    }

    private int gutterWidth() {
        return Math.max(3, String.valueOf(Math.max(1, lines.size())).length()) * 6 + 14;
    }

    private int textAreaX() {
        return x + gutterWidth() + 4;
    }

    private int maxScrollY() {
        int vis = Math.max(1, (height - 6) / LINE_H);
        return Math.max(0, (lines.size() - vis + 2) * LINE_H);
    }

    private void ensureCursorVisible() {
        int cy = cursorLine * LINE_H;
        if (cy < scrollY) scrollY = cy;
        else if (cy + LINE_H > scrollY + height - 10) scrollY = cy + LINE_H - (height - 10);
        scrollY = Mth.clamp(scrollY, 0, maxScrollY());
    }

    private void notifyModified() {
        if (onModified != null) onModified.run();
    }
}
