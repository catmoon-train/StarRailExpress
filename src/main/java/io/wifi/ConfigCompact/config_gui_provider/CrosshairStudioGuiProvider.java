package io.wifi.ConfigCompact.config_gui_provider;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.gui.screen.crosshair.CrosshairEditorScreen;
import me.shedaniel.autoconfig.gui.registry.GuiRegistry;
import me.shedaniel.autoconfig.gui.registry.api.GuiRegistryAccess;
import me.shedaniel.clothconfig2.api.AbstractConfigListEntry;
import me.shedaniel.clothconfig2.gui.entries.TooltipListEntry;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.network.chat.Component;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * 在 AutoConfig / Cloth Config 客户端设置页内直接提供打开自由手绘准心工作台的入口按钮。
 */
@Environment(EnvType.CLIENT)
public final class CrosshairStudioGuiProvider {
    private CrosshairStudioGuiProvider() {
    }

    public static void register(GuiRegistry registry) {
        registry.registerPredicateProvider(
                CrosshairStudioGuiProvider::provide,
                field -> field.getType() == SREClientConfig.CrosshairStudioLauncher.class);
    }

    @SuppressWarnings("rawtypes")
    private static List<AbstractConfigListEntry> provide(
            String i18n, Field field, Object config, Object defaults, GuiRegistryAccess access) {
        SREClientConfig.CrosshairStudioLauncher value = new SREClientConfig.CrosshairStudioLauncher();
        return Collections.singletonList(new LauncherEntry(Component.translatable(i18n), value));
    }

    private static final class LauncherEntry extends TooltipListEntry<SREClientConfig.CrosshairStudioLauncher> {
        private final SREClientConfig.CrosshairStudioLauncher value;
        private final Button launchButton;

        private LauncherEntry(Component fieldName, SREClientConfig.CrosshairStudioLauncher value) {
            super(fieldName, Optional::empty);
            this.value = value;
            this.launchButton = Button.builder(
                    Component.translatableWithFallback(
                            "screen.starrailexpress.settings.crosshair.open",
                            "打开准心自定义与手绘画板..."),
                    btn -> {
                        Minecraft mc = Minecraft.getInstance();
                        mc.setScreen(new CrosshairEditorScreen(mc.screen));
                    }).bounds(0, 0, 156, 20).build();
        }

        @Override
        public SREClientConfig.CrosshairStudioLauncher getValue() {
            return this.value;
        }

        @Override
        public Optional<SREClientConfig.CrosshairStudioLauncher> getDefaultValue() {
            return Optional.empty();
        }

        @Override
        public boolean isEdited() {
            return false;
        }

        @Override
        public void render(GuiGraphics graphics, int index, int y, int x, int entryWidth, int entryHeight,
                int mouseX, int mouseY, boolean isHovered, float delta) {
            super.render(graphics, index, y, x, entryWidth, entryHeight, mouseX, mouseY, isHovered, delta);
            Minecraft mc = Minecraft.getInstance();
            graphics.drawString(mc.font, this.getDisplayedFieldName(), x, y + (entryHeight - 8) / 2,
                    getPreferredTextColor(), true);
            this.launchButton.setX(x + entryWidth - this.launchButton.getWidth());
            this.launchButton.setY(y + (entryHeight - this.launchButton.getHeight()) / 2);
            this.launchButton.render(graphics, mouseX, mouseY, delta);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of(this.launchButton);
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of(this.launchButton);
        }
    }
}
