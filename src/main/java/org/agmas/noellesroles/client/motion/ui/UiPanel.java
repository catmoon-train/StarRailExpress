package org.agmas.noellesroles.client.motion.ui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.SREClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.agmas.noellesroles.client.motion.Ease;

/**
 * 每个界面持有一个实例。先画全屏背景，再用 {@code panel.draw(g, W, H, () -> drawContent(g))}
 * 包住居中内容；所有鼠标事件用 {@code panel.local(x, y)}。默认自动入场。
 * {@link #close()} 只改视觉目标；普通菜单可在 {@link #isClosed()} 后退出，限时任务仍按原时刻退出。
 */
public final class UiPanel {
    private long started;
    private final UiTransition visibility;
    private final float initialScale;
    private UiTransform frame = UiTransform.around(0, 0).fade(0);
    private boolean open = true, reduced;
    private float seconds;

    public UiPanel() { this(.86f, .35f, .25f, Ease.OUT_CUBIC); }

    public UiPanel(float initialScale, float enterSeconds, float exitSeconds, Ease ease) {
        if (!Float.isFinite(initialScale) || initialScale < 0) throw new IllegalArgumentException("无效的初始缩放");
        this.initialScale = initialScale;
        visibility = new UiTransition(enterSeconds, exitSeconds, ease);
        visibility.sample(0, true, false);
    }

    /** 复用同一个 Screen 时重新入场，窗口 resize 不应触发。 */
    public void restart() {
        started = 0;
        seconds = 0;
        open = true;
        frame = UiTransform.around(0, 0).fade(0);
        visibility.sample(0, false, true);
        visibility.sample(0, true, false);
    }

    public void open() { open = true; }
    public void close() { open = false; }
    public boolean isClosed() { return !open && !frame.visible(); }
    public boolean reducedMotion() { return reduced; }
    public float seconds() { return seconds; }

    /** 输入沿用最后一次实际绘制的变换，事件到来时不再推进时钟。 */
    public UiTransform.Point local(double x, double y) { return frame.local(x, y); }
    public UiTransform.Point delta(double x, double y) { return frame.delta(x, y); }

    public UiFeedback.State feedback(UiFeedback control, boolean hovered, boolean pressed) {
        return control.sample(seconds, hovered, pressed, reduced);
    }

    /** 居中面板自动适配小窗口，四周至少留出 10 像素。 */
    public void draw(GuiGraphics g, int width, int height, Runnable content) {
        float fit = Math.min((g.guiWidth() - 20f) / width, (g.guiHeight() - 20f) / height);
        draw(g, g.guiWidth() / 2f, g.guiHeight() / 2f, Math.clamp(fit, 0f, 1f), content);
    }

    public void draw(GuiGraphics g, float cx, float cy, float fit, Runnable content) {
        long now = System.nanoTime();
        if (started == 0) started = now;
        seconds = (now - started) * 1e-9f;
        var options = Minecraft.getInstance().options;
        reduced = SREClientConfig.screenShakeDisabled() || options.screenEffectScale().get() < .5
                || options.hideLightningFlash().get();
        float amount = visibility.sample(seconds, open, reduced);
        frame = UiTransform.around(cx, cy).translate(0, 6 * (1 - amount))
                .scale(fit * (initialScale + (1 - initialScale) * amount)).fade(amount);
        draw(g, frame, content);
    }

    /** 可嵌套的局部绘制。只在改变透明度时切断批次，避免相邻内容被染色。 */
    public static void draw(GuiGraphics g, UiTransform frame, Runnable content) {
        if (!frame.visible()) return;
        var pose = g.pose();
        var shader = RenderSystem.getShader();
        float[] color = RenderSystem.getShaderColor();
        float r = color[0], green = color[1], b = color[2], a = color[3];
        boolean fade = frame.opacity() < 1;
        pose.pushPose();
        try {
            pose.translate(frame.pivotX() + frame.dx(), frame.pivotY() + frame.dy(), 0);
            if (frame.degrees() != 0) pose.mulPose(Axis.ZP.rotationDegrees(frame.degrees()));
            pose.scale(frame.scaleX(), frame.scaleY(), 1);
            pose.translate(-frame.pivotX(), -frame.pivotY(), 0);
            if (fade) {
                g.flush();
                RenderSystem.setShaderColor(r, green, b, a * frame.opacity());
            }
            content.run();
        } finally {
            try {
                if (fade) g.flush();
            } finally {
                pose.popPose();
                RenderSystem.setShaderColor(r, green, b, a);
                if (shader != RenderSystem.getShader()) RenderSystem.setShader(() -> shader);
            }
        }
    }
}
