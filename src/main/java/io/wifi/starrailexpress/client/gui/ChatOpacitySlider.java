package io.wifi.starrailexpress.client.gui;

import io.wifi.starrailexpress.SREClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.AbstractOptionSliderButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

public final class ChatOpacitySlider extends AbstractOptionSliderButton {
    // 原版把存档值映射到 10%～100%；单独保留 0 作为主动关闭。
    public static final double MIN = 4.0 / 9.0;
    private final Consumer<Double> changed;

    public ChatOpacitySlider(Options options, int x, int y, int width, Consumer<Double> changed) {
        super(options, x, y, width, 20, position(options.chatOpacity().get()));
        this.changed = changed;
        setTooltip(Tooltip.create(Component.translatable("sre.chat.opacity.hint")));
        updateMessage();
    }

    public static void migrate(Minecraft client) {
        var config = SREClientConfig.instance();
        var opacity = client.options.chatOpacity();
        double next = initialValue(opacity.get(), config.chatOpacityMigrated);
        if (config.chatOpacityMigrated) return;
        if (opacity.get() != next) {
            opacity.set(next);
            client.options.save();
        }
        config.chatOpacityMigrated = true;
        config.save();
    }

    static double initialValue(double stored, boolean migrated) {
        return !migrated && stored == 0.0 ? 1.0 : stored;
    }

    static double leftClick(double stored) {
        return percent(stored) == 50 ? 0.0 : MIN;
    }

    static double position(double stored) {
        return Math.clamp((stored - MIN) / (1.0 - MIN), 0.0, 1.0);
    }

    static double stored(double position) {
        return MIN + position * (1.0 - MIN);
    }

    static int percent(double stored) {
        return stored == 0.0 ? 0 : 50 + (int) Math.round(position(stored) * 50);
    }

    @Override
    public void onClick(double mouseX, double mouseY) {
        if (mouseX <= getX() + 8) {
            value = 0;
            commit(leftClick(options.chatOpacity().get()));
            updateMessage();
            return;
        }
        super.onClick(mouseX, mouseY);
    }

    @Override
    protected void applyValue() {
        commit(stored(value));
    }

    private void commit(double next) {
        if (options.chatOpacity().get() == next) return;
        options.chatOpacity().set(next);
        options.save();
        changed.accept(options.chatOpacity().get());
    }

    @Override
    protected void updateMessage() {
        setMessage(Options.genericValueLabel(Component.translatable("options.chat.opacity"),
                Component.literal(percent(options.chatOpacity().get()) + "%")));
    }
}
