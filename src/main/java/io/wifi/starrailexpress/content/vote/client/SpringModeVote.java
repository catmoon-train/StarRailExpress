package io.wifi.starrailexpress.content.vote.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics;
import io.wifi.starrailexpress.content.vote.VoteOption;
import io.wifi.starrailexpress.content.vote.client.SpringVoteLayout.Box;
import io.wifi.starrailexpress.content.vote.client.SpringVoteLayout.Modes;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import static io.wifi.starrailexpress.content.vote.client.InkMount.*;
import static io.wifi.starrailexpress.content.vote.client.SpringFestival.*;

/** 新春模式名册。左栏按显示序号导航，右侧画卷和已投标记始终取原始选项。 */
final class SpringModeVote {
    private static final ResourceLocation LAMP = art("marker");
    private static final ResourceLocation TITLES = art("ink_titles");
    private static final ResourceLocation NAMES = art("ink_names");
    private static final ResourceLocation BINDING = art("ink_binding");
    private static final Map<String, ResourceLocation> SCROLLS = ModePainting.NAMES.stream()
            .collect(Collectors.toUnmodifiableMap(Function.identity(), name -> art("ink/" + name)));
    private static final ResourceLocation PAPER = art("ink_paper");
    private static final int CHARCOAL = 0xFF24262A;
    private int firstVisible;
    private int lastFocus = -1;
    private int mouseX, mouseY, preview = -1;
    private long hoveredAt, changedAt;
    private String paintingKey;
    private ResourceLocation painting, previous;
    private double grabOffset;
    private boolean dragging;

    Modes layout(int width, int height, int total, int focus) {
        Modes layout = SpringVoteLayout.modes(width, height, total, firstVisible);
        int first = layout.reveal(focus);
        if (first != layout.first()) layout = SpringVoteLayout.modes(width, height, total, first);
        firstVisible = first;
        return layout;
    }

    void clearPointer() {
        preview = -1;
        dragging = false;
        lastFocus = -1;
    }

    /** 在轨道空白处点击直接定位；拖拽已有滑块时保留鼠标相对滑块的位置。 */
    int beginDrag(Modes layout, double mx, double my, int focus) {
        if (layout.count() >= layout.total() || !layout.track().contains(mx, my)) return -1;
        dragging = true;
        var thumb = layout.thumb();
        grabOffset = thumb.contains(mx, my) ? my - thumb.cy() : 0;
        return drag(layout, my, focus);
    }

    int drag(Modes layout, double my, int focus) {
        if (!dragging || layout.count() == 0) return -1;
        int slot = focus - layout.first();
        firstVisible = layout.scrollTo(my - grabOffset);
        preview = -1;
        return firstVisible + slot;
    }

    void endDrag() { dragging = false; }

    int scroll(Modes layout, int step) {
        preview = -1;
        if (layout.count() == layout.total()) return step;
        int next = Math.clamp(layout.first() + step * 3, 0, layout.total() - layout.count());
        if (next == layout.first()) return step;
        firstVisible = next;
        return next - layout.first();
    }

    void render(GuiGraphics g, Font font, int w, int h, int mx, int my, long now, int focus) {
        header(g, font, w, h, "mode", ClientVoteCache.getRemainingSeconds());
        int size = ClientVoteCache.getOptions().size();
        if (size == 0) return;
        var layout = layout(w, h, size, focus);
        var selected = ClientVoteCache.getSelectedIndices();
        int vote = selected.isEmpty() ? -1 : selected.iterator().next();
        int hit = layout.rowAt(mx, my);
        if (lastFocus != focus || dragging || vote >= 0) {
            preview = -1;
        } else if (mx != mouseX || my != mouseY) {
            if (hit != preview) hoveredAt = now;
            preview = hit;
        }
        if (hit != preview) preview = -1;
        lastFocus = focus;
        mouseX = mx;
        mouseY = my;
        // 快速划过时不连续加载整列贴图。鼠标预览不改变键盘焦点，选票优先于两者。
        int hover = now - hoveredAt >= 90 ? preview : -1;
        int shownOption = ModePainting.displayed(size, vote, focus, hover);
        drawList(g, font, layout, focus, vote, hit, mx, my);
        drawScroll(g, font, layout, ClientVoteCache.getOptions().get(shownOption), shownOption == vote, now);
        Component hint = Component.translatable("gui.sre.spring.mode_hint");
        int cy = (h + Math.max(layout.list().bottom(), layout.caption().bottom())) / 2;
        if (layout.total() > layout.count()) {
            var range = Component.translatable("gui.sre.spring.mode_range", layout.first() + 1,
                    layout.first() + layout.count(), layout.total());
            text(g, font, range, layout.list().cx(), cy, layout.list().w(), 1, GOLD, true);
            text(g, font, hint, layout.caption().cx(), cy, layout.caption().w(), 1, MIST, true);
        } else {
            text(g, font, hint, w / 2, cy, w - 24, w > 680 ? 1.16F : 1, MIST, true);
        }
    }

    private void drawList(GuiGraphics g, Font font, Modes layout, int focus, int vote,
                          int hovered, int mx, int my) {
        Box list = layout.list();
        g.fill(list.x() - 2, list.y() - 1, list.right() + 2, list.bottom() + 2, 0x87070810);
        int crop = Math.min(LEDGER.h, list.h() * LEDGER.w / list.w());
        g.blit(BINDING, list.x(), list.y(), list.w(), list.h(), LEDGER.u, LEDGER.v + LEDGER.h - crop,
                LEDGER.w, crop, InkMount.WIDTH, InkMount.HEIGHT);
        int pad = Math.clamp(list.w() / 27, 4, 12);
        var options = ClientVoteCache.getOptions();
        var results = ClientVoteCache.getResults();
        boolean showResults = ClientVoteCache.isShowResults();
        for (int i = 0; i < layout.count(); i++) {
            int index = layout.first() + i;
            boolean voted = vote == index, focused = index == focus;
            Box b = layout.row(i);
            int cy = b.cy();
            if (i > 0) g.fill(b.x() + pad, b.y(), b.right() - pad, b.y() + 1, 0x34D9AE7A);
            if (voted || focused || index == hovered) {
                trim(g, voted ? VOTED : focused ? FOCUS : HOVER, b.x(), b.y(), b.w(), b.h());
            }
            int mark = Math.clamp(b.h() - 2, 10, 26), markX = b.x() + pad + mark / 2;
            if (voted) fortune(g, markX, cy, mark);
            else if (focused || index == hovered) sprite(g, LAMP, markX - mark * 2 / 5, cy - mark / 2,
                    mark * 4 / 5, mark, 80, 100);
            else if (b.h() >= 18) trim(g, PLUM, markX - 4, cy - 4, 8, 8);
            else diamond(g, markX, cy, 1, 0xFFC9A575);

            int votes = showResults ? results.getOrDefault(index, 0) : 0;
            Component count = showResults ? Component.translatable("gui.sre.map_vote.votes", votes) : Component.empty();
            int left = markX + mark / 2 + pad, right = b.right() - pad;
            boolean subdued = votes == 0 && !focused && index != hovered;
            int countColor = voted ? LACQUER : subdued ? 0xFFBDAF98 : GOLD;
            int countW = showResults ? tally(g, font, count, votes, b, right, countColor) : 0;
            int nameW = right - left - (countW > 0 ? countW + pad : 0);
            var name = VoteModePresentation.name(options.get(index));
            int color = voted ? CHARCOAL : focused ? 0xFFFFEDBA : CREAM;
            int slot = InkInscription.index(name.getString());
            if (slot >= 0) {
                int height = Math.clamp(Math.round(b.h() * .60F), 10, 18);
                label(g, slot, left, cy, nameW, height, false, color);
            } else {
                float scale = Math.min(Math.clamp(b.h() / 18F, 1, 1.68F), nameW / (float) Math.max(1, font.width(name)));
                text(g, font, name, left + Math.round(font.width(name) * scale / 2), cy, nameW, scale, color, false);
            }
        }
        ledgerFrame(g, list);
        if (layout.total() > layout.count()) {
            Box track = layout.track(), thumb = layout.thumb();
            g.fill(track.x(), track.y(), track.right(), track.bottom(), 0xCD1D1621);
            g.fill(thumb.x() + 1, thumb.y(), thumb.right() - 1, thumb.bottom(),
                    dragging || track.contains(mx, my) ? CREAM : GOLD);
        }
    }

    /** 票数仍取实时结果。图集只提供十个数字和量词，翻译不同或超出列宽时走原生文本。 */
    private static int tally(GuiGraphics g, Font font, Component count, int votes, Box b, int right, int color) {
        String digits = Integer.toString(votes);
        int size = Math.clamp(Math.round(b.h() * .46F), 9, 14);
        int step = Math.round(size * .60F);
        int width = step * digits.length() + 2 + size;
        if (width > b.w() / 3 || !InkInscription.hasTallyGlyphs(digits, count.getString())) {
            float scale = Math.clamp(b.h() / 23F, 1, 1.36F);
            width = Math.min(b.w() / 3, Math.round(font.width(count) * scale));
            if (width > 0) text(g, font, count, right - width / 2, b.cy(), width, scale, color, false);
            return width;
        }
        int y = b.cy() - size / 2;
        int sourceWidth = DIGITS.w / 10;
        tint(color);
        try {
            for (int i = 0; i < digits.length(); i++) {
                int u = DIGITS.u + (digits.charAt(i) - '0') * sourceWidth;
                g.blit(BINDING, right - width + i * step, y, step, size, u, DIGITS.v, sourceWidth, DIGITS.h,
                        InkMount.WIDTH, InkMount.HEIGHT);
            }
            g.blit(BINDING, right - size, y, size, size, UNIT.u, UNIT.v, UNIT.w, UNIT.h, InkMount.WIDTH, InkMount.HEIGHT);
        } finally {
            clearTint();
        }
        return width;
    }

    private static void tint(int color) {
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F, 1);
    }

    private static void clearTint() {
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.disableBlend();
    }

    private static void trim(GuiGraphics g, InkMount piece, int x, int y, int w, int h) {
        RenderSystem.enableBlend();
        g.blit(BINDING, x, y, w, h, piece.u, piece.v, piece.w, piece.h, InkMount.WIDTH, InkMount.HEIGHT);
        RenderSystem.disableBlend();
    }

    private static void ledgerFrame(GuiGraphics g, Box b) {
        int size = Math.min(Math.clamp(b.w() / 11, 12, 24), b.h() / 2);
        int rule = Math.clamp(b.w() / 34, 4, 9);
        g.fill(b.x() - 1, b.y(), b.x(), b.bottom(), 0xC5987046);
        g.fill(b.right(), b.y(), b.right() + 1, b.bottom(), 0xC5987046);
        trim(g, RULE, b.x(), b.y() - rule / 2, b.w(), rule);
        trim(g, RULE, b.x(), b.bottom() - rule / 2, b.w(), rule);
        trim(g, TOP_LEFT, b.x() - 2, b.y() - 2, size, size);
        trim(g, TOP_RIGHT, b.right() + 2 - size, b.y() - 2, size, size);
        trim(g, BOTTOM_LEFT, b.x() - 2, b.bottom() + 2 - size, size, size);
        trim(g, BOTTOM_RIGHT, b.right() + 2 - size, b.bottom() + 2 - size, size, size);
    }

    /** 只在全名命中时使用横题。名册左齐，画下居中，并返回实际占宽以避开两端花枝。 */
    private static int label(GuiGraphics g, int slot, int x, int cy, int maxWidth, int height, boolean caption, int color) {
        String title = InkInscription.TITLES.get(slot);
        int chars = title.codePointCount(0, title.length());
        int h = Math.min(height, Math.ceilDiv(maxWidth, chars));
        int w = Math.min(maxWidth, chars * h);
        int em = caption ? InkInscription.CAPTION_EM : InkInscription.LIST_EM;
        int u = slot % 2 * InkInscription.LABEL_WIDTH;
        int v = slot / 2 * InkInscription.LABEL_HEIGHT + (caption ? InkInscription.LIST_EM : 0);
        tint(color);
        try {
            g.blit(NAMES, caption ? x - w / 2 : x, cy - h / 2, w, h, u, v, chars * em, em,
                    InkInscription.LABEL_WIDTH * 2, InkInscription.LABEL_HEIGHT * InkInscription.LABEL_ROWS);
        } finally {
            clearTint();
        }
        return w;
    }

    static ResourceLocation resolvePainting(String key, Predicate<ResourceLocation> exists) {
        var texture = SCROLLS.get(key);
        if (texture != null && !ModePainting.DEFAULT.equals(key) && exists.test(texture)) return texture;
        return SCROLLS.get(ModePainting.DEFAULT);
    }

    private void drawScroll(GuiGraphics g, Font font, Modes layout, VoteOption option, boolean voted, long now) {
        Box picture = layout.picture(), caption = layout.caption();
        var key = ModePainting.forMode(option.resultId());
        // 仅在换图时查询资源。缺图只替换画心，题签和简介仍按原玩法显示。
        if (!key.equals(paintingKey)) {
            paintingKey = key;
            var texture = resolvePainting(key, MapUiGraphics::textureExists);
            if (painting != texture) {
                previous = painting;
                painting = texture;
                changedAt = now;
            }
        }
        g.fill(picture.x() + 3, picture.y() + 4, picture.right() + 3, caption.bottom() + 4, 0x77070508);
        float opacity = MapUiGraphics.easeOutCubic((now - changedAt) / 210F);
        if (previous != null && opacity < 1) {
            paint(g, picture, previous);
            RenderSystem.setShaderColor(1, 1, 1, opacity);
            try {
                paint(g, picture, painting);
            } finally {
                RenderSystem.setShaderColor(1, 1, 1, 1);
            }
        } else {
            paint(g, picture, painting);
        }
        Component displayName = VoteModePresentation.name(option);
        inscription(g, font, picture, displayName.getString());
        sprite(g, PAPER, caption.x(), caption.y(), caption.w(), caption.h(), 960, 180);
        int rim = Math.clamp(picture.w() / 65, 3, 9);
        mount(g, picture, caption, rim);
        heading(g, font, displayName, caption, rim, voted);
        Component full = VoteModePresentation.description(option);
        if (key.equals("echo_freight") && option.description() == null) {
            full = Component.translatable("gui.sre.spring.brief.echo_freight");
        } else if (key.equals("lovers") && option.description() == null) {
            full = Component.translatable("gui.sre.vote_flow.mode_description.lovers");
        }
        float scale = Math.clamp(caption.w() / 430F, 1, 1.33F);
        int wrap = (int) ((caption.w() - 4 * rim) / scale);
        var lines = font.split(full, wrap);
        boolean more = lines.size() > (caption.h() >= 78 ? 3 : 2);
        Component shown = full;
        if (more) {
            shown = key.equals("biohazard") || key.equals("mob_riot")
                    ? Component.translatable("gui.sre.spring.brief." + key)
                    : Component.literal(MapUiGraphics.clip(font, full.getString().replace('\n', ' '), wrap));
            lines = font.split(shown, wrap);
        }
        // 末行只剩一两个字时重新均分。保留原有换行、样式与可见行数。
        if (lines.size() == 2 && font.width(lines.get(1)) * 2 < font.width(lines.getFirst())) {
            int balanced = (font.width(lines.getFirst()) + font.width(lines.get(1))) / 2 + 8;
            String raw = shown.getString();
            int cut = font.plainSubstrByWidth(raw, balanced).length();
            if (cut < raw.length() && "，。；：！？、）》,.;:!?".indexOf(raw.charAt(cut)) >= 0) {
                // 避免后半句从标点开始；只调整折行宽度，仍由游戏按原组件绘制。
                balanced = font.width(raw.substring(0, cut + 1));
            }
            var pair = font.split(shown, Math.min(wrap, balanced));
            if (pair.size() == 2) lines = pair;
        }
        int count = Math.min(more ? 2 : 3, lines.size());
        int centerY = caption.y() + Math.round(caption.h() * (more ? .51F : .60F));
        g.pose().pushPose();
        g.pose().translate(caption.cx(), centerY - count * 5.7F * scale, 0);
        g.pose().scale(scale, scale, 1);
        for (int i = 0; i < count; i++) {
            var line = lines.get(i);
            g.drawString(font, line, -font.width(line) / 2, i * 12, 0xFF4A3932, false);
        }
        g.pose().popPose();
        if (more) {
            text(g, font, Component.translatable("gui.sre.spring.full_description"), caption.cx(),
                    caption.bottom() - rim - 7, caption.w() - 12, 1, LACQUER, false);
            if (caption.contains(mouseX, mouseY)) {
                g.renderTooltip(font, font.split(full, Math.min(320, g.guiWidth() - 32)), mouseX, mouseY);
            }
        }
    }

    /** 先混合无字画心，最后单独题字，换画过程中也不会叠出上一种玩法的名字。 */
    private static void inscription(GuiGraphics g, Font font, Box b, String name) {
        if (name.isBlank()) return;
        int slot = InkInscription.index(name);
        int x = b.x() + b.w() / 12;
        if (slot >= 0) {
            int w = InkInscription.WIDTH, h = InkInscription.HEIGHT;
            int width = Math.round(b.h() * (float) w / h);
            RenderSystem.enableBlend();
            g.blit(TITLES, x - width / 2, b.y(), width, b.h(), slot % InkInscription.COLS * w,
                    slot / InkInscription.COLS * h, w, h, w * InkInscription.COLS, h * InkInscription.ROWS);
            RenderSystem.disableBlend();
            return;
        }
        int rows = InkInscription.rows(name, b.h());
        int span = b.h() * 85 / 100;
        if (rows > 0) {
            // 按码点自上而下，窄屏长题签从右列读到左列。
            boolean paired = name.codePointCount(0, name.length()) > rows;
            int stride = Math.max(1, Math.min(b.h() / (paired ? 9 : 6), span / rows));
            int top = b.y() + b.h() / 10 + stride / 2;
            int column = paired ? x + stride / 2 : x;
            for (int i = 0, j = 0; i < name.length(); j++) {
                int next = i + Character.charCount(name.codePointAt(i));
                text(g, font, Component.literal(name.substring(i, next)), column - j / rows * stride,
                        top + j % rows * stride, stride, stride / 10F, CHARCOAL, false);
                i = next;
            }
        } else {
            g.pose().pushPose();
            g.pose().translate(x, b.cy(), 0);
            g.pose().mulPose(Axis.ZP.rotationDegrees(-90));
            int split = font.width(name) > span * 1.25F ? InkInscription.wordBreak(name) : -1;
            if (split > 0) {
                var first = Component.literal(name.substring(0, split));
                var second = Component.literal(name.substring(split + 1));
                float scale = Math.min(b.h() / 95F, span / (float) Math.max(1, Math.max(font.width(first), font.width(second))));
                int dy = Math.round(5 * scale);
                text(g, font, first, 0, -dy, span, scale, CHARCOAL, false);
                text(g, font, second, 0, dy, span, scale, CHARCOAL, false);
            } else {
                text(g, font, Component.literal(name), 0, 0, span, Math.max(1, b.h() / 120F), CHARCOAL, false);
            }
            g.pose().popPose();
        }
    }

    private static void paint(GuiGraphics g, Box b, ResourceLocation texture) {
        sprite(g, texture, b.x(), b.y(), b.w(), b.h(), 960, 480);
    }

    private static void heading(GuiGraphics g, Font font, Component displayName, Box b, int rim, boolean voted) {
        int y = b.y() + b.h() / 5;
        var seal = Component.translatable("gui.sre.vote_flow.voted");
        int sw = voted ? Math.min(b.w() / 4, font.width(seal) + 10) : 0;
        int room = b.w() - 2 * (rim + sw + 5);
        int slot = InkInscription.index(displayName.getString());
        int width;
        if (slot >= 0) {
            int size = Math.clamp(Math.round(b.h() * .23F), 13, 25);
            width = label(g, slot, b.cx(), y, room, size, true, CHARCOAL);
        } else {
            var name = displayName.copy().withStyle(ChatFormatting.BOLD);
            float scale = Math.clamp(b.h() / 47F, 1.25F, 2.25F);
            width = Math.min(room, Math.round(font.width(name) * scale));
            text(g, font, name, b.cx(), y, room, scale, CHARCOAL, false);
        }
        int span = (width + 1) / 2 + 6;
        int length = Math.min(b.w() / 8, room / 2 - span);
        if (length >= 18) {
            int h = Math.clamp(length / 4, 5, 14);
            trim(g, LEFT_SPRIG, b.cx() - span - length, y - h / 2, length, h);
            trim(g, RIGHT_SPRIG, b.cx() + span, y - h / 2, length, h);
        }
        if (voted) {
            int x = b.right() - rim - sw;
            trim(g, SEAL, x - 2, y - 8, sw + 4, 16);
            if (InkInscription.VOTED_LABEL.equals(seal.getString())) {
                trim(g, STAMP, x + 2, y - 5, sw - 4, 10);
            } else {
                text(g, font, seal, x + sw / 2, y, sw - 5, 1, CREAM, false);
            }
        }
    }

    /** 锦边向外装裱，轴头由杆径决定，不遮住画心题签或底部悬停提示。 */
    private static void mount(GuiGraphics g, Box picture, Box caption, int rim) {
        int edge = Math.clamp(rim / 2, 2, 4), w = picture.w() + 2 * edge;
        int x = picture.x() - edge, top = picture.y(), bottom = caption.bottom();
        trim(g, SILK, x, top, edge, bottom - top);
        trim(g, SILK, picture.right(), top, edge, bottom - top);
        int hem = Math.max(1, rim / 3);
        trim(g, HEM, x, top + rim, w, hem);
        trim(g, HEM, x, bottom - rim - hem, w, hem);
        rod(g, x, top - 1, w, rim + 1);
        rod(g, x, bottom - rim, w, rim + 1);
    }

    private static void rod(GuiGraphics g, int x, int y, int w, int h) {
        int cap = (h + 2) * 2;
        trim(g, ROD, x, y, w, h);
        trim(g, LEFT_CAP, x - 2, y - 1, cap, h + 2);
        trim(g, RIGHT_CAP, x + w + 2 - cap, y - 1, cap, h + 2);
    }
}
