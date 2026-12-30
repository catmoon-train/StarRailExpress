package io.wifi.starrailexpress.client.gui.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.Objects;
import java.util.function.Consumer;

/** 本局年兽外观选择。玉牌始终标记开屏时的外观，金框只表示尚未提交的选择。 */
public final class NianSkinScreen extends Screen {
    private static final ResourceLocation CLASSIC = ResourceLocation.fromNamespaceAndPath(
            "starrailexpress", "textures/gui/nianshou/classic.png");
    private static final ResourceLocation BACKVOICE = ResourceLocation.fromNamespaceAndPath(
            "starrailexpress", "textures/gui/nianshou/backvoice.png");
    private static final Component CURRENT = Component.translatable("screen.sre.nianskin.current");
    private static final int GOLD = 0xFFFFD37B;
    private static final int JADE = 0xFF94F3CF;
    private static final int INK = 0xFF0D1828;

    private final boolean currentBackvoice;
    private final Consumer<Boolean> onApply;
    private boolean selectedBackvoice;
    private boolean closed;
    private Layout layout;
    private Button classicCard;
    private Button backvoiceCard;

    public NianSkinScreen(boolean currentBackvoice, Consumer<Boolean> onApply) {
        super(Component.translatable("screen.sre.nianskin.title"));
        this.currentBackvoice = currentBackvoice;
        this.selectedBackvoice = currentBackvoice;
        this.onApply = Objects.requireNonNull(onApply);
    }

    @Override
    protected void init() {
        layout = Layout.compute(width, height);
        classicCard = addRenderableWidget(new SkinCard(layout.classic, false));
        backvoiceCard = addRenderableWidget(new SkinCard(layout.backvoice, true));
        addRenderableWidget(new FooterButton(layout.cancel, CommonComponents.GUI_CANCEL, false, button -> onClose()));
        addRenderableWidget(new FooterButton(layout.apply, Component.translatable("screen.sre.nianskin.apply"),
                true, button -> apply()));
        setFocused(selectedBackvoice ? backvoiceCard : classicCard);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (closed) {
            return false;
        }
        if (keyCode == InputConstants.KEY_LEFT || keyCode == InputConstants.KEY_RIGHT) {
            selectedBackvoice = keyCode == InputConstants.KEY_RIGHT;
            setFocused(selectedBackvoice ? backvoiceCard : classicCard);
            return true;
        }
        // Tab 聚焦到取消、确认或另一张卡片时，仍保留原版按钮的键盘行为。
        if ((keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER)
                && (getFocused() == null || getFocused() == (selectedBackvoice ? backvoiceCard : classicCard))) {
            apply();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void apply() {
        if (!closed) {
            onClose();
            onApply.accept(selectedBackvoice);
        }
    }

    @Override
    public void onClose() {
        closed = true;
        if (minecraft != null) {
            super.onClose();
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int u = layout.unit;
        Box panel = layout.panel;
        g.fillGradient(0, 0, width, height, 0xFF11243A, 0xFF050C16);
        g.fill(panel.x, panel.y + 3 * u, panel.right(), panel.bottom() + 3 * u, 0xAA02050B);
        g.fill(panel.x, panel.y, panel.right(), panel.bottom(), INK);
        g.renderOutline(panel.x, panel.y, panel.w, panel.h, 0xFF94744B);
        corners(g, panel, u, GOLD);

        int cy = (panel.y + layout.classic.y) / 2;
        int textWidth = Math.max(1, font.width(title));
        int scale = Math.clamp((panel.w - 48 * u) / textWidth, 1, 2 * u);
        int offset = textWidth * scale / 2 + 10 * u;
        for (int side = -1; side <= 1; side += 2) {
            int x = panel.cx() + side * offset;
            g.fill(x, cy, panel.cx() + side * (panel.w / 2 - 12 * u), cy + u, 0xFFA18357);
            g.fill(x - 2 * u, cy - u, x + 3 * u, cy + 2 * u, GOLD);
            g.fill(x - u, cy - 2 * u, x + 2 * u, cy + 3 * u, GOLD);
            g.fill(x, cy, x + u, cy + u, INK);
        }
        label(g, title, panel.cx(), cy, scale, 0xFFFFE6A7);
    }

    private void label(GuiGraphics g, Component text, int cx, int cy, int scale, int color) {
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().scale(scale, scale, 1);
        g.drawCenteredString(font, text, 0, -font.lineHeight / 2, color);
        g.pose().popPose();
    }

    private static void corners(GuiGraphics g, Box box, int u, int color) {
        for (int dx = -1; dx <= 1; dx += 2) {
            for (int dy = -1; dy <= 1; dy += 2) {
                int x = dx > 0 ? box.x : box.right();
                int y = dy > 0 ? box.y : box.bottom();
                g.fill(x, y, x + dx * 8 * u, y + dy * 2 * u, color);
                g.fill(x, y, x + dx * 2 * u, y + dy * 8 * u, color);
            }
        }
    }

    private final class SkinCard extends Button {
        private final Box bounds;
        private final Box preview;
        private final boolean backvoice;
        private final Component description;

        SkinCard(Box box, boolean backvoice) {
            super(box.x, box.y, box.w, box.h, Component.translatable(backvoice
                    ? "screen.sre.nianskin.backvoice" : "screen.sre.nianskin.classic").withStyle(ChatFormatting.BOLD),
                    button -> selectedBackvoice = backvoice, DEFAULT_NARRATION);
            this.bounds = box;
            this.preview = layout.preview(box);
            this.backvoice = backvoice;
            this.description = Component.translatable(backvoice
                    ? "screen.sre.nianskin.backvoice.desc" : "screen.sre.nianskin.classic.desc");
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int u = layout.unit;
            boolean selected = backvoice == selectedBackvoice;
            int edge = selected ? GOLD : isHoveredOrFocused() ? 0xFFD4DCEA : 0xFF526479;
            int divider = preview.bottom();
            g.fillGradient(bounds.x, bounds.y, bounds.right(), divider,
                    backvoice ? 0xFF172540 : 0xFF321C29, backvoice ? 0xFF403369 : 0xFF672C2C);
            g.fill(bounds.x, divider, bounds.right(), bounds.bottom(), backvoice ? 0xFF171E35 : 0xFF261C24);
            g.fill(bounds.x, divider, bounds.right(), divider + u, backvoice ? 0xFF7479AB : 0xFFB3684D);
            g.renderOutline(bounds.x, bounds.y, bounds.w, bounds.h, edge);
            if (selected) {
                corners(g, bounds, u, GOLD);
            }
            if (backvoice == currentBackvoice) {
                int x = bounds.x + 5 * u, y = bounds.y + 4 * u;
                int w = (font.width(CURRENT) + 10) * u;
                g.fill(x, y, x + w, y + 13 * u, 0xFF104440);
                g.renderOutline(x, y, w, 13 * u, 0xFF4FAD95);
                label(g, CURRENT, x + w / 2, y + 6 * u, u, JADE);
            }
            drawCheck(g, bounds.right() - 17 * u, bounds.y + 5 * u, u, selected, edge);

            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            g.blit(backvoice ? BACKVOICE : CLASSIC, preview.x, preview.y, preview.w, preview.h,
                    0.0F, 0.0F, 640, 480, 640, 480);
            RenderSystem.disableBlend();
            label(g, getMessage(), bounds.cx(), divider + 10 * u, u, backvoice ? 0xFFAEE7FF : 0xFFFFD68A);
            label(g, description, bounds.cx(), divider + 22 * u, u, backvoice ? 0xFFC6BCEB : 0xFFF0B09C);
        }
    }

    private static void drawCheck(GuiGraphics g, int x, int y, int u, boolean checked, int edge) {
        g.fill(x, y, x + 12 * u, y + 12 * u, checked ? GOLD : INK);
        g.renderOutline(x, y, 12 * u, 12 * u, edge);
        if (checked) {
            for (int i = 0; i < 7; i++) {
                int top = y + (7 - Math.abs(i - 2)) * u;
                g.fill(x + (i + 2) * u, top, x + (i + 4) * u, top + 2 * u, INK);
            }
        }
    }

    private final class FooterButton extends Button {
        private final Box bounds;
        private final boolean primary;

        FooterButton(Box box, Component text, boolean primary, OnPress action) {
            super(box.x, box.y, box.w, box.h, text, action, DEFAULT_NARRATION);
            this.bounds = box;
            this.primary = primary;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            boolean hover = isHoveredOrFocused();
            g.fillGradient(bounds.x, bounds.y, bounds.right(), bounds.bottom(),
                    primary ? 0xFF287B70 : 0xFF2D4056, primary ? 0xFF15504D : 0xFF18283B);
            g.renderOutline(bounds.x, bounds.y, bounds.w, bounds.h, hover ? GOLD : primary ? JADE : 0xFF62768B);
            label(g, getMessage(), bounds.cx(), bounds.cy(), layout.unit, hover ? GOLD : 0xFFF0FAFC);
        }
    }

    record Box(int x, int y, int w, int h) {
        int right() { return x + w; }
        int bottom() { return y + h; }
        int cx() { return x + w / 2; }
        int cy() { return y + h / 2; }
    }

    record Layout(Box panel, Box classic, Box backvoice, Box cancel, Box apply, int unit) {
        private static final int SIDE = 4, STATUS = 20, CAPTION = 32;

        static Layout compute(int width, int height) {
            int u = width >= 900 && height >= 600 ? 2 : 1;
            int margin = Math.min(width, height) / 30;
            int gap = Math.clamp(margin, 8 * u, 14 * u);
            int header = 32 * u, buttonH = 20 * u;
            // 两张图共享同一个整数倍率，给状态、说明、操作栏预留空间后再按 4:3 取整。
            int wide = (width - 2 * margin - 3 * gap - 4 * SIDE * u) / 8;
            int tall = (height - 2 * margin - header - (STATUS + CAPTION) * u - 2 * gap - buttonH) / 3;
            int step = Math.clamp(Math.min(wide, tall), 1, 160);
            int cardW = 4 * step + 2 * SIDE * u, cardH = 3 * step + (STATUS + CAPTION) * u;
            int w = 2 * cardW + 3 * gap, h = header + cardH + 2 * gap + buttonH;
            Box panel = new Box((width - w) / 2, (height - h) / 2, w, h);
            Box left = new Box(panel.x + gap, panel.y + header, cardW, cardH);
            Box right = new Box(left.right() + gap, left.y, cardW, cardH);
            int buttonW = Math.min(100 * u, cardW);
            int buttonY = left.bottom() + gap;
            return new Layout(panel, left, right, new Box(left.right() - buttonW, buttonY, buttonW, buttonH),
                    new Box(right.x, buttonY, buttonW, buttonH), u);
        }

        Box preview(Box card) {
            return new Box(card.x + SIDE * unit, card.y + STATUS * unit,
                    card.w - 2 * SIDE * unit, card.h - (STATUS + CAPTION) * unit);
        }
    }
}
