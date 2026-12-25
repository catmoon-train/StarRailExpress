package org.agmas.noellesroles.client.motion.ui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 居中小游戏和菜单的可选基类。init 中照常放置原版控件；drawPanel 画底板和游戏内容。
 * 不接管关闭协议，菜单按需调用 panel.close() 并在 tick 中检查 panel.isClosed()。
 */
public abstract class AnimatedScreen extends Screen {
    private final int panelWidth, panelHeight;
    protected final UiPanel panel;

    protected AnimatedScreen(Component title, int width, int height) {
        this(title, width, height, new UiPanel());
    }

    protected AnimatedScreen(Component title, int width, int height, UiPanel panel) {
        super(title);
        if (width <= 0 || height <= 0) throw new IllegalArgumentException("面板尺寸必须为正");
        panelWidth = width;
        panelHeight = height;
        this.panel = panel;
    }

    @Override public void added() {
        super.added();
        panel.restart();
    }

    protected void drawBackdrop(GuiGraphics g, int x, int y, float partial) {
        super.renderBackground(g, x, y, partial);
    }

    protected abstract void drawPanel(GuiGraphics g, UiTransform.Point mouse, float partial);

    // Screen.render 会再次调用背景。全屏绘制只能发生在面板变换之前。
    @Override public final void renderBackground(GuiGraphics g, int x, int y, float partial) {}

    @Override public final void render(GuiGraphics g, int x, int y, float partial) {
        drawBackdrop(g, x, y, partial);
        panel.draw(g, panelWidth, panelHeight, () -> {
            var mouse = panel.local(x, y);
            drawPanel(g, mouse, partial);
            super.render(g, (int)Math.floor(mouse.x()), (int)Math.floor(mouse.y()), partial);
        });
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        var p = panel.local(x, y);
        return Double.isFinite(p.x()) && super.mouseClicked(p.x(), p.y(), button);
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        var p = panel.local(x, y);
        if (!Double.isFinite(p.x())) { setDragging(false); return false; }
        return super.mouseReleased(p.x(), p.y(), button);
    }

    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        var p = panel.local(x, y);
        var delta = panel.delta(dx, dy);
        return Double.isFinite(p.x()) && super.mouseDragged(p.x(), p.y(), button, delta.x(), delta.y());
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        var p = panel.local(x, y);
        return Double.isFinite(p.x()) && super.mouseScrolled(p.x(), p.y(), horizontal, vertical);
    }
}
