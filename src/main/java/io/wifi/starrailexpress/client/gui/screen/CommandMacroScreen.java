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

package io.wifi.starrailexpress.client.gui.screen;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.client.commandmacro.CommandMacroExecutor;
import io.wifi.starrailexpress.client.commandmacro.CommandMacroStorage;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.*;

public class CommandMacroScreen extends Screen {
    private List<CommandMacroStorage.MacroScript> scripts;
    private String selectedGroup = SreI18n.tr("sre.auto.a8b0c2041685");

    public CommandMacroScreen() {
        super(Component.literal(SreI18n.tr("sre.auto.480fda9614e3")));
        this.scripts = CommandMacroStorage.load();
    }

    @Override
    protected void init() {
        super.init();
        this.clearWidgets();

        Set<String> groups = new LinkedHashSet<>();
        groups.add(SreI18n.tr("sre.auto.a8b0c2041685"));
        for (CommandMacroStorage.MacroScript script : scripts) {
            groups.add(script.group == null || script.group.isBlank() ? SreI18n.tr("sre.auto.9b4019141476") : script.group);
        }

        addRenderableWidget(CycleButton.builder((String s) -> Component.literal(SreI18n.tr("sre.auto.7ab47a33c330") + s))
                .withValues(new ArrayList<>(groups))
                .withInitialValue(selectedGroup)
                .create(20, 20, 170, 20, Component.literal(SreI18n.tr("sre.auto.829abe5a8dcd")), (b, val) -> {
                    selectedGroup = val;
                    init();
                }));

        addRenderableWidget(Button.builder(Component.literal(SreI18n.tr("sre.auto.e3f1fe65d662")), b -> {
            CommandMacroStorage.MacroScript script = CommandMacroStorage.createDefaultScript();
            scripts.add(script);
            CommandMacroStorage.save(scripts);
            this.minecraft.setScreen(new CommandMacroEditorScreen(this, scripts, script));
        }).bounds(width - 110, 20, 90, 20).build());

        List<CommandMacroStorage.MacroScript> filtered = scripts.stream()
                .filter(s -> SreI18n.tr("sre.auto.a8b0c2041685").equals(selectedGroup) || selectedGroup.equals(s.group))
                .sorted(Comparator.comparing(s -> s.name))
                .toList();

        int y = 60;
        for (CommandMacroStorage.MacroScript script : filtered) {
            int rowY = y;
            addRenderableWidget(Button.builder(Component.literal(script.name + " [" + script.group + "]"),
                    b -> CommandMacroExecutor.execute(script)).bounds(20, rowY, 240, 20).build());
            addRenderableWidget(Button.builder(Component.literal(SreI18n.tr("sre.auto.95b351c86267")),
                    b -> this.minecraft.setScreen(new CommandMacroEditorScreen(this, scripts, script)))
                    .bounds(270, rowY, 50, 20).build());
            addRenderableWidget(Button.builder(Component.literal(SreI18n.tr("sre.auto.1a6aa24e762c")),
                    b -> CommandMacroExecutor.execute(script)).bounds(325, rowY, 50, 20).build());
            addRenderableWidget(Button.builder(Component.literal(SreI18n.tr("sre.auto.2f4aaddde33c")), b -> {
                scripts.remove(script);
                CommandMacroStorage.save(scripts);
                init();
            }).bounds(380, rowY, 50, 20).build());
            y += 24;
            if (y > height - 30) break;
        }
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(guiGraphics, mouseX, mouseY, partialTick);
        guiGraphics.drawCenteredString(this.font, this.title, this.width / 2, 6, 0xFFFFFF);
        super.render(guiGraphics, mouseX, mouseY, partialTick);
    }
}
