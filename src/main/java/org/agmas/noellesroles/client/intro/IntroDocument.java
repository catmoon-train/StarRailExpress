package org.agmas.noellesroles.client.intro;

import io.wifi.starrailexpress.client.ui.SRETheme;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import org.agmas.noellesroles.client.intro.IntroMarkup.Kind;
import org.agmas.noellesroles.client.intro.IntroMarkup.Line;
import org.agmas.noellesroles.client.intro.IntroMarkup.Span;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 一次排版，滚动、绘制与鼠标命中共用文档坐标。仅在切页或面板尺寸变化时重建。 */
public final class IntroDocument {
    private static final int ICON = 10;
    private record Run(int left, int width, FormattedCharSequence text, IntroLink link, int iconWidth,
            boolean badge, IntroKeyCap keyCap) {}
    private record Row(int top, Kind kind, List<Run> runs) {}

    private final List<Row> rows = new ArrayList<>();
    private final Map<String, Integer> anchors = new HashMap<>();
    private final Font font;
    private final int width;
    private final int step;
    private final Object owner;
    private int height;
    private int focusedTitle = -1;
    private IntroLink lastHover;
    private List<FormattedCharSequence> preview;

    public IntroDocument(Font font, int width, Object owner) {
        this.font = font;
        this.width = Math.max(32, width);
        this.step = font.lineHeight + 5;
        this.owner = owner;
    }

    public int height() {
        return height;
    }

    public void anchor(String name) {
        anchors.putIfAbsent(name, height);
    }

    public int focus(String name) {
        Integer offset = anchors.get(name);
        if (offset == null) return 0;
        // 即使内容不够长、无法把目标滚动到首行，也要能看出点到了哪个技能。
        focusedTitle = offset == 0 ? 0 : offset + 6;
        return offset;
    }

    public void markdown(Component source) {
        IntroMarkup.parse(source, owner, this::layout);
    }

    public void section(String titleKey) {
        heading(Component.translatable(titleKey).withColor(SRETheme.TITLE & 0xFFFFFF), Kind.SECTION);
    }

    public void subtitle(Component title) {
        heading(title, Kind.SUBTITLE);
    }

    private void heading(Component title, Kind kind) {
        layout(new Line(kind, "", List.of(new Span(title.getString(), title.getStyle().withBold(true), null, false, false, null))));
    }

    public void links(List<IntroLink> links) {
        if (links.isEmpty()) return;
        layout(new Line(Kind.BODY, "", links.stream().map(link -> Span.link(link, null, Style.EMPTY, false)).toList()));
    }

    public void gap() {
        height += 6;
    }

    public void rule() {
        rows.add(new Row(height, Kind.RULE, List.of()));
        height += 9;
    }

    /** 系统生成的名称、ID、数值不作为作者标记解析。 */
    public void text(Component source) {
        for (var line : font.split(source, width)) wrapped(line);
    }

    public void wrapped(FormattedCharSequence line) {
        rows.add(new Row(height, Kind.BODY, List.of(new Run(0, font.width(line), line, null, 0, false, null))));
        height += step;
    }

    private List<Run> row(Kind kind) {
        List<Run> runs = new ArrayList<>();
        rows.add(new Row(height, kind, runs));
        height += step;
        return runs;
    }

    private void layout(Line line) {
        Kind kind = line.kind();
        if (kind == Kind.RULE) {
            rule();
            return;
        }
        if (line.spans().isEmpty() && line.prefix().isEmpty() && kind == Kind.BODY) {
            gap();
            return;
        }
        boolean heading = kind == Kind.TITLE || kind == Kind.SECTION || kind == Kind.SUBTITLE;
        if (heading && height > 0) gap();
        int indent = switch (kind) {
            case TITLE, SECTION, QUOTE, CODE -> 7;
            default -> 0;
        };
        if (!line.prefix().isEmpty()) indent = Math.min(width / 2, font.width(line.prefix()) + 7);
        List<Run> runs = row(kind);
        if (!line.prefix().isEmpty()) {
            Component marker = Component.literal(line.prefix()).withColor(SRETheme.GOLD & 0xFFFFFF);
            runs.add(new Run(1, indent - 2, marker.getVisualOrderText(), null, 0, false, null));
        }
        // 没有嵌入组件时由原版完成整段折行与双向文字重排。
        if (!line.spans().isEmpty() && line.spans().stream().noneMatch(s -> s.badge() || s.keyCap() != null)) {
            var paragraph = Component.empty();
            for (Span span : line.spans()) paragraph.append(Component.literal(span.text()).setStyle(span.style()));
            boolean first = true;
            for (var seq : font.split(paragraph, Math.max(1, width - indent))) {
                if (!first) runs = row(kind);
                runs.add(new Run(indent, font.width(seq), seq, null, 0, false, null));
                first = false;
            }
        } else {
            layoutInline(line, indent, runs);
        }
        if (kind == Kind.TITLE) rule();
        else if (heading) height += 2;
    }

    private void layoutInline(Line line, int indent, List<Run> runs) {
        Kind kind = line.kind();
        int x = indent;
        for (Span span : line.spans()) {
            // 前置图形：按键图标（键帽 / 鼠标）或链接图标，宽度随内容变化。
            IntroKeyCap keyCap = span.keyCap();
            boolean keep = span.badge() || keyCap != null;
            int lead = keyCap != null ? keyCap.width(font) : span.link() != null ? ICON : 0;
            String remaining = span.iconOnly() ? "" : span.text();
            do {
                int pad = (span.badge() ? 5 : 0) + (lead > 0 ? lead + (remaining.isEmpty() ? 0 : 2) : 0);
                Component value = Component.literal(remaining).setStyle(span.style());
                // 标签能整块放在下一行就不拆开。超长标签分段后，每段仍归属于同一个链接。
                if (x > indent && keep && font.width(value) + pad > width - x) {
                    runs = row(kind);
                    x = indent;
                }
                int room = width - x - pad;
                String part = font.substrByWidth(value, Math.max(0, room)).getString();
                if (part.length() < remaining.length()) {
                    int cut = part.length();
                    if (cut > 0 && word(part.charAt(cut - 1)) && word(remaining.charAt(cut))) {
                        int boundary = cut;
                        while (boundary > 0 && word(part.charAt(boundary - 1))) boundary--;
                        if (boundary > 0 || x > indent) cut = boundary;
                    }
                    if (cut == 0 && x > indent) {
                        runs = row(kind);
                        x = indent;
                        continue;
                    }
                    if (cut == 0) cut = Character.charCount(remaining.codePointAt(0));
                    part = remaining.substring(0, cut);
                }
                FormattedCharSequence seq = Component.literal(part).setStyle(span.style()).getVisualOrderText();
                int w = font.width(seq) + pad;
                runs.add(new Run(x, w, seq, span.link(), lead, span.badge(), keyCap));
                x += w;
                lead = 0;
                keyCap = null;
                remaining = remaining.substring(part.length());
                if (kind != Kind.CODE) remaining = remaining.stripLeading();
                if (!remaining.isEmpty()) {
                    runs = row(kind);
                    x = indent;
                }
            } while (!remaining.isEmpty());
        }
    }

    private static boolean word(char ch) {
        return ch < 128 && (Character.isLetterOrDigit(ch) || ch == '_');
    }

    public IntroLink linkAt(double x, double y, int viewportHeight, int scroll) {
        if (x < 0 || x >= width || y < 0 || y >= viewportHeight) return null;
        double top = y + scroll;
        for (Row row : rows) {
            if (row.top > top) break;
            if (row.top + step <= top) continue;
            for (Run run : row.runs)
                if (run.link != null && x >= run.left && x < run.left + run.width) return run.link;
        }
        return null;
    }

    public void render(GuiGraphics g, int x, int y, int h, int scroll, int mouseX, int mouseY) {
        if (h <= 0) return;
        IntroLink hover = linkAt(mouseX - x, mouseY - y, h, scroll);
        g.enableScissor(x, y, x + width, y + h);
        drawRows(g, x, y, h, scroll, hover);
        g.disableScissor();
        showPreview(g, hover, mouseX, mouseY);
    }

    /** 缩略卡片：文字和图标随面板缩放，裁剪使用屏幕坐标，悬浮提示仍保持正常字号。 */
    public void renderScaled(GuiGraphics g, int x, int y, int h, int scroll, float scale,
            int mouseX, int mouseY) {
        if (h <= 0 || scale <= 0) return;
        int localH = Math.max(1, (int) Math.ceil(h / scale));
        IntroLink hover = linkAt((mouseX - x) / scale, (mouseY - y) / scale, localH, scroll);
        g.enableScissor(x, y, x + (int) Math.ceil(width * scale), y + h);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        drawRows(g, 0, 0, localH, scroll, hover);
        g.pose().popPose();
        g.disableScissor();
        showPreview(g, hover, mouseX, mouseY);
    }

    private void drawRows(GuiGraphics g, int x, int y, int h, int scroll, IntroLink hover) {
        for (Row row : rows) {
            int top = y + row.top - scroll;
            if (top + step <= y) continue;
            if (top >= y + h) break;
            if (row.top == focusedTitle) g.fill(x, top, x + width, top + step, 0x335EB7D8);
            switch (row.kind) {
                case RULE -> g.fill(x, top + 4, x + width, top + 5, SRETheme.BORDER);
                case QUOTE, TITLE, SECTION -> {
                    boolean quote = row.kind == Kind.QUOTE;
                    g.fill(x, top, x + width, top + step, quote ? 0x185EB7D8 : SRETheme.ROW_HOVER);
                    g.fill(x, top, x + 2, top + step, quote ? SRETheme.BLUE : SRETheme.GOLD);
                }
                case CODE -> g.fill(x, top, x + width, top + step, 0x44000000);
            }
            for (Run run : row.runs) {
                int left = x + run.left;
                if (run.badge) {
                    int color = run.link == null ? SRETheme.BRASS_BRIGHT & 0xFFFFFF : run.link.color();
                    boolean active = hover != null && hover == run.link;
                    g.fill(left, top + 1, left + run.width - 1, top + step - 1, (active ? 0x50000000 : 0x19000000) | color);
                    if (run.link != null && run.link.entry() != null)
                        g.fill(left, top + step - 2, left + run.width - 1, top + step - 1, (active ? 0xFF000000 : 0x66000000) | color);
                    left += 2;
                }
                if (run.keyCap != null) {
                    run.keyCap.render(g, font, left, top + (step - IntroKeyCap.HEIGHT) / 2,
                            SRETheme.BRASS_BRIGHT & 0xFFFFFF);
                    left += run.iconWidth + 2;
                } else if (run.iconWidth > 0) {
                    run.link.drawIcon(g, left, top + (step - ICON) / 2, ICON);
                    left += run.iconWidth + 2;
                }
                g.drawString(font, run.text, left, top + 3, row.kind == Kind.QUOTE ? 0xFFCCE5EE : 0xFFF1EDE5, false);
            }
        }
    }

    private void showPreview(GuiGraphics g, IntroLink hover, int mouseX, int mouseY) {
        if (hover == null) return;
        if (lastHover != hover) {
            lastHover = hover;
            preview = preview(hover, Math.min(236, Math.max(80, g.guiWidth() / 2 - 20)), g.guiHeight());
        }
        g.renderTooltip(font, preview, mouseX, mouseY);
    }

    private List<FormattedCharSequence> preview(IntroLink link, int w, int screenHeight) {
        List<FormattedCharSequence> result = new ArrayList<>();
        Component title = link.name().copy().withColor(link.color()).withStyle(ChatFormatting.BOLD);
        result.addAll(font.split(title, w));
        if (link.entry() == null) {
            Component detail = IntroMarkup.readable(link.description(), null);
            if (!detail.getString().isBlank()) result.addAll(font.split(detail, w));
            return result;
        }
        if (link.skill() != null && !link.skill().isEmpty())
            result.addAll(font.split(RoleUtils.getRoleOrModifierOrItemName(link.entry()).copy().withStyle(ChatFormatting.GRAY), w));
        Component body = IntroMarkup.readable(link.description(), link.entry());
        if (!body.getString().equals(title.getString())) result.addAll(font.split(body, w));
        int limit = Math.max(3, Math.min(8, (screenHeight - 54) / (font.lineHeight + 1)));
        if (result.size() > limit) {
            result.subList(limit - 1, result.size()).clear();
            result.add(Component.literal("…").withStyle(ChatFormatting.GRAY).getVisualOrderText());
        }
        result.addAll(font.split(Component.translatable("screen.roleintroduce.link.open").withStyle(ChatFormatting.GOLD), w));
        return result;
    }
}
