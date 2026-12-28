package io.wifi.starrailexpress.content.vote.client;

import com.mojang.math.Axis;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapUiGraphics;
import io.wifi.starrailexpress.content.vote.client.SpringVoteLayout.Box;
import io.wifi.starrailexpress.content.vote.client.SpringVoteLayout.Maps;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import static io.wifi.starrailexpress.content.vote.client.SpringFestival.*;

/** 逛灯市：地名册、月洞窗和朱砂投票签。 */
public final class SpringMapVote {
    private static final ResourceLocation GATE = art("moon_gate");
    private static final ResourceLocation CROSSING = art("crossing");
    private static final ResourceLocation REVEAL = art("reveal");
    private static final ResourceLocation MARKER = art("marker");
    private static final ResourceLocation LATTICE = art("lattice");
    private static final ResourceLocation SUBMIT = art("submit");

    private SpringMapVote() {}

    public static void empty(GuiGraphics g, Font font, int width, int height) {
        text(g, font, Component.translatable("gui.sre.map_vote.empty"), width / 2, height / 2, width - 32, 1.3F, CREAM, true);
    }

    static void lacquerPanel(GuiGraphics g, Box b) {
        g.fillGradient(b.x(), b.y(), b.right(), b.bottom(), 0xEA241B23, 0xEA111723);
        g.renderOutline(b.x(), b.y(), b.w(), b.h(), 0x62E8C486);
        int size = Math.clamp(b.w() / 9, 10, 25);
        for (int corner = 0; corner < 4; corner++) {
            g.pose().pushPose();
            g.pose().translate(corner == 1 || corner == 2 ? b.right() : b.x(), corner >= 2 ? b.bottom() : b.y(), 0);
            g.pose().mulPose(Axis.ZP.rotationDegrees(corner * 90F));
            sprite(g, LATTICE, 0, 0, size, size, 112, 112);
            g.pose().popPose();
        }
    }

    public static void navigation(GuiGraphics g, Font font, Maps layout, int total, int mx, int my, int w, int h) {
        Box list = layout.list();
        boolean paged = layout.slots() < total;
        int height = paged ? layout.panel().h() : layout.stride() * layout.count();
        lacquerPanel(g, new Box(list.x(), list.y(), list.w(), height));
        if (paged) {
            if (layout.first() > 0) arrow(g, layout.back(), -1, mx, my);
            if (layout.first() + layout.count() < total) arrow(g, layout.next(), 1, mx, my);
            String pages = (layout.first() / layout.slots() + 1) + " / " + ((total + layout.slots() - 1) / layout.slots());
            text(g, font, Component.literal(pages), list.cx(), layout.back().cy(), list.w() - 43, 1, GOLD, false);
        }
        Component hint = Component.translatable("gui.sre.spring.map_hint");
        if (font.width(hint) > w - 24) hint = Component.translatable("gui.sre.spring.map_hint_short");
        int hintY = (layout.panel().bottom() + h) / 2;
        text(g, font, hint, w / 2, hintY, w - 20, w >= 700 ? 1.16F : 1, MIST, true);
    }

    public static void row(GuiGraphics g, Font font, Box b, String name, int votes, boolean selectable,
                           boolean focused, boolean voted, float hover) {
        int cy = b.cy() + 1, left = b.x() + Math.clamp(b.w() / 10, 11, 18);
        if (focused) {
            g.fillGradient(b.x() + 2, b.y() + 2, b.right() - 2, b.bottom(), 0xE8374A53, 0xE4203946);
            g.fill(b.x(), b.y() + 2, b.x() + 2, b.bottom(), GOLD);
            int size = Math.min(30, b.h());
            sprite(g, MARKER, left - size * 2 / 5, cy - size / 2, size * 4 / 5, size, 80, 100);
        } else {
            if (hover > .02F) g.fill(b.x() + 2, b.y() + 2, b.right() - 2, b.bottom(),
                    MapUiGraphics.withAlpha(0xFFEAD2A6, Math.round(32 * hover)));
            diamond(g, left, cy, voted ? 3 : 2, voted ? 0xFFFF7857 : 0xFF779696);
        }
        g.fill(b.x() + 9, b.bottom() + 1, b.right() - 9, b.bottom() + 2, 0x30F6D6A9);
        Component count = selectable ? Component.translatable("gui.sre.map_vote.votes", votes)
                : Component.translatable("gui.sre.map_vote.unavailable");
        if (voted) count = Component.translatable("gui.sre.vote_flow.voted").append(" · ").append(count);
        int textColor = !selectable ? 0xFF91A4AA : focused ? GOLD : CREAM;
        int countColor = voted ? 0xFFFFA480 : focused ? CREAM : 0xFFB4CCCF;
        int x = left + Math.min(17, b.w() / 10), room = b.right() - x - 10;
        if (b.w() < 150 && b.h() >= 26) {
            text(g, font, Component.literal(name), b.cx(), cy - 6, b.w() - 36, 1, textColor, false);
            text(g, font, count, b.cx(), cy + 6, b.w() - 25, 1, countColor, false);
        } else {
            int countW = Math.min(room / 2, font.width(count) + 2);
            int nameW = room - countW - 5;
            var label = Component.literal(name);
            float scale = Math.min(b.w() >= 184 ? 1.35F : 1.04F, nameW / (float) Math.max(1, font.width(label)));
            text(g, font, label, x + Math.round(font.width(label) * scale / 2), cy, nameW, scale, textColor, false);
            text(g, font, count, b.right() - 10 - countW / 2, cy, countW, 1, countColor, false);
        }
    }

    /** 月洞窗优先使用地图资源包的显示图，连全屏背景也没有时才查找新春备用图。 */
    private static ResourceLocation destinationArt(String id) {
        ResourceLocation thumbnail = MapUiGraphics.thumbnailTexture(id);
        if (thumbnail != null) return thumbnail;
        ResourceLocation backdrop = MapUiGraphics.mapTexture("textures/gui/maps/background/%s.png", id);
        if (MapUiGraphics.textureExists(backdrop)) return backdrop;
        ResourceLocation spring = MapUiGraphics.mapTexture("textures/gui/vote/spring/maps/%s.png", id);
        return MapUiGraphics.textureExists(spring) ? spring : CROSSING;
    }

    public static void destination(GuiGraphics g, Font font, Maps layout, String id, String name, Component capacity,
                                   String mode, boolean selectable, boolean voted, int mx, int my) {
        Box panel = layout.panel(), gate = layout.gate(), caption = layout.caption(), detail = layout.detail();
        int pad = panel.right() - caption.right();
        int left = layout.wide() ? caption.x() - pad : panel.x();
        lacquerPanel(g, new Box(left, panel.y(), panel.right() - left, panel.h()));
        MapUiGraphics.drawRoundCover(g, destinationArt(id), gate.cx(), gate.cy(), gate.w() * .43F);
        sprite(g, GATE, gate.x(), gate.y(), gate.w(), gate.h(), 640, 640);

        Component modeLine = Component.translatable("gui.sre.map_vote.mode", mode);
        boolean combined = !mode.isBlank() && font.width(capacity) + font.width(modeLine) + 20 <= caption.w();
        int lines = mode.isBlank() || combined ? 2 : 3;
        int lineH = caption.h() / lines;
        text(g, font, Component.literal(name).withStyle(ChatFormatting.BOLD), caption.cx(), caption.y() + lineH / 2,
                caption.w(), Math.min(2.4F, lineH / 10F), GOLD, false);
        Component meta = combined ? capacity.copy().append("  ·  ").append(modeLine) : capacity;
        text(g, font, meta, caption.cx(), caption.y() + lineH * 3 / 2, caption.w(), 1, MIST, false);
        if (lines == 3) text(g, font, modeLine, caption.cx(), caption.y() + lineH * 5 / 2, caption.w(), 1, MIST, false);
        g.fill(detail.x(), detail.y() - 5, detail.right(), detail.y() - 4, 0x779FC7BF);
        diamond(g, detail.cx(), detail.y() - 5, 2, BRASS);
        Box button = layout.submit();
        boolean hover = selectable && !voted && button.contains(mx, my);
        int lift = hover ? 1 : 0;
        if (selectable) {
            sprite(g, SUBMIT, button.x(), button.y() - lift, button.w(), button.h(), 720, 100);
            if (voted) {
                int offset = gate.w() * 29 / 100;
                fortune(g, gate.cx() + offset, gate.cy() + offset, Math.clamp(gate.w() / 5, 16, 54));
            }
        } else {
            g.fillGradient(button.x(), button.y(), button.right(), button.bottom(), 0xFF45515B, 0xFF2C2831);
        }
        String key = voted ? "gui.sre.vote_flow.voted" : selectable ? "gui.sre.map_vote.cast_vote" : "gui.sre.map_vote.unavailable";
        text(g, font, Component.translatable(key), button.cx(), button.cy() - lift, button.w() * 48 / 100,
                button.h() >= 26 ? 1.25F : 1, hover || voted ? GOLD : CREAM, false);
    }

    public static void finale(GuiGraphics g, Font font, int width, int height, String name, String mode, Component countdown,
                              long elapsed) {
        int top = SpringVoteLayout.header(height);
        float open = MapUiGraphics.easeOutCubic(elapsed / 360F);
        int size = Math.round(Math.min(Math.min(width, height - top), 480) * (.9F + .13F * open));
        int cx = width / 2, cy = (height + top) / 2 - size / 32;
        sprite(g, REVEAL, cx - size / 2, cy - size / 2, size, size, 800, 800);
        int inner = size * 56 / 100;
        text(g, font, Component.translatable("gui.sre.map_vote.result_title"), cx, cy - size / 5, inner,
                Math.min(1.35F, size / 180F), LACQUER, false);
        text(g, font, Component.literal(name).withStyle(ChatFormatting.BOLD), cx, cy - (mode.isBlank() ? 0 : size / 14),
                inner, Math.min(3.65F, size / 96F), INK, false);
        if (!mode.isBlank()) text(g, font, Component.literal(mode), cx, cy + size / 25, inner, 1.25F, INK, false);
        g.fill(cx - inner / 5, cy + size / 10, cx + inner / 5, cy + size / 10 + 1, 0xA6823F28);
        diamond(g, cx, cy + size / 10, 2, LACQUER);
        text(g, font, countdown, cx, cy + size / 6, size / 2, 1.22F, 0xFF722718, false);
    }
}
