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

import io.wifi.starrailexpress.client.commandmacro.CommandMacroStorage;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.ArrayList;
import java.util.List;

public class CommandMacroEditorScreen extends Screen {
    private final Screen parent;
    private final List<CommandMacroStorage.MacroScript> scripts;
    private final CommandMacroStorage.MacroScript script;
    private EditBox nameBox;
    private EditBox groupBox;
    private EditBox cmdBox;
    private final List<EditBox> commandBoxes = new ArrayList<>();
    private final List<EditBox> delayBoxes = new ArrayList<>();
    CommandSuggestions commandSuggestions;
    public CommandMacroEditorScreen(Screen parent, List<CommandMacroStorage.MacroScript> scripts,
                                  CommandMacroStorage.MacroScript script) {
        super(Component.literal(SreI18n.tr("sre.auto.f038f48ce5d7")));
        this.parent = parent;
        this.scripts = scripts;
        this.script = script;
    }

    @Override
    protected void init() {
        super.init();
        this.clearWidgets();
        commandBoxes.clear();
        delayBoxes.clear();

        nameBox = new EditBox(this.font, 20, 30, 180, 18, Component.literal(SreI18n.tr("sre.auto.b28cc1eb08f3")));
        nameBox.setValue(script.name == null ? "" : script.name);
        addRenderableWidget(nameBox);

        groupBox = new EditBox(this.font, 210, 30, 180, 18, Component.literal(SreI18n.tr("sre.auto.829abe5a8dcd")));
        groupBox.setValue(script.group == null ? SreI18n.tr("sre.auto.9b4019141476") : script.group);
        addRenderableWidget(groupBox);

        int y = 60;
        for (int i = 0; i < Math.max(1, script.commands.size()); i++) {
            String cmd = i < script.commands.size() ? script.commands.get(i).command : "";
            int delay = i < script.commands.size() ? script.commands.get(i).delayMs : 1000;
            cmdBox = new EditBox(this.font, 20, y, 300, 18, Component.literal(SreI18n.tr("sre.auto.ddf7d2a5ceec"))){
//                protected MutableComponent createNarrationMessage() {
//                    return super.createNarrationMessage().append(commandSuggestions.getNarrationMessage());
//                }
            };
            cmdBox.setMaxLength(20000);
            cmdBox.setValue(cmd == null ? "" : cmd);

            addRenderableWidget(cmdBox);
            commandBoxes.add(cmdBox);
//            this.commandSuggestions = new CommandSuggestions(this.minecraft, this, this.cmdBox, this.font, true, true, 0, 7, false, Integer.MIN_VALUE);
//            this.commandSuggestions.setAllowSuggestions(true);
//            this.commandSuggestions.updateCommandInfo();
            EditBox delayBox = new EditBox(this.font, 330, y, 60, 18, Component.literal(SreI18n.tr("sre.auto.8ee5f01df5b3")));
            delayBox.setMaxLength(200000);
            delayBox.setValue(String.valueOf(delay));
            addRenderableWidget(delayBox);
            delayBoxes.add(delayBox);
            y += 22;
            if (y > height - 60) break;
        }

        addRenderableWidget(Button.builder(Component.literal(SreI18n.tr("sre.auto.dd6f254a8155")), b -> {
            script.commands.add(new CommandMacroStorage.MacroCommand("", 1000));
            init();
        }).bounds(20, height - 26, 90, 20).build());

        addRenderableWidget(Button.builder(Component.literal(SreI18n.tr("sre.auto.be5fbbe34ce9")), b -> {
            applyChanges();
            CommandMacroStorage.save(scripts);
            this.minecraft.setScreen(parent);
        }).bounds(width - 180, height - 26, 70, 20).build());

        addRenderableWidget(Button.builder(Component.literal(SreI18n.tr("sre.auto.625fb26b4b33")), b -> this.minecraft.setScreen(parent))
                .bounds(width - 100, height - 26, 70, 20).build());
    }

    private void applyChanges() {
        script.name = nameBox.getValue().isBlank() ? SreI18n.tr("sre.auto.a5b01d638929") : nameBox.getValue();
        script.group = groupBox.getValue().isBlank() ? SreI18n.tr("sre.auto.9b4019141476") : groupBox.getValue();
        script.commands.clear();
        for (int i = 0; i < commandBoxes.size(); i++) {
            String cmd = commandBoxes.get(i).getValue().trim();
            if (cmd.isEmpty()) continue;
            int delay = 0;
            try {
                delay = Integer.parseInt(delayBoxes.get(i).getValue().trim());
            } catch (Exception ignored) {
            }
            script.commands.add(new CommandMacroStorage.MacroCommand(cmd, Math.max(0, delay)));
        }
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(guiGraphics, mouseX, mouseY, partialTick);
        guiGraphics.drawString(this.font, SreI18n.tr("sre.auto.50fb61ef9d2b"), 20, 20, 0xFFFFFF);
        guiGraphics.drawString(this.font, SreI18n.tr("sre.auto.829abe5a8dcd"), 210, 20, 0xFFFFFF);
        guiGraphics.drawString(this.font, SreI18n.tr("sre.auto.50745b5ee1f9"), 20, 50, 0xAAAAAA);
        guiGraphics.drawString(this.font, SreI18n.tr("sre.auto.8ee5f01df5b3"), 330, 50, 0xAAAAAA);
        super.render(guiGraphics, mouseX, mouseY, partialTick);
    }
}
