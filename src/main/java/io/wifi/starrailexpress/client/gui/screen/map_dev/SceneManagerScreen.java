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

package io.wifi.starrailexpress.client.gui.screen.map_dev;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.scenery.client.SceneAssetClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.util.List;

public final class SceneManagerScreen extends Screen {
    private static final int PAGE_SIZE = 5;
    private static final int PANEL_WIDTH = 380;
    private static final int PANEL_HEIGHT = 424;

    private final List<String> sceneIds;
    private final String currentSceneId;
    private EditBox sceneIdBox;
    private EditBox remoteUrlBox;
    private EditBox offsetXBox;
    private EditBox offsetYBox;
    private EditBox offsetZBox;
    private int page;

    public SceneManagerScreen(List<String> sceneIds, String currentSceneId) {
        super(Component.literal(SreI18n.tr("sre.auto.ae0016e31dc4")));
        this.sceneIds = List.copyOf(sceneIds);
        this.currentSceneId = currentSceneId == null ? "" : currentSceneId;
        int currentIndex = this.sceneIds.indexOf(this.currentSceneId);
        this.page = currentIndex < 0 ? 0 : currentIndex / PAGE_SIZE;
    }

    @Override
    protected void init() {
        clearWidgets();
        int left = left();
        int top = top();
        int bw = 116;
        int gap = 8;
        int full = PANEL_WIDTH - 20;

        sceneIdBox = new EditBox(font, left + 10, top + 35, 224, 20, Component.literal(SreI18n.tr("sre.auto.941f6a8a084f")));
        sceneIdBox.setMaxLength(128);
        sceneIdBox.setValue(currentSceneId);
        addRenderableWidget(sceneIdBox);

        addRenderableWidget(Button.builder(Component.literal(SreI18n.tr("sre.auto.fe92550161e3")),
                button -> runAndRefresh("sre:scene library assign " + quotedId()))
                .bounds(left + 242, top + 35, 128, 20).build());

        int listY = top + 66;
        int start = page * PAGE_SIZE;
        for (int row = 0; row < PAGE_SIZE; row++) {
            int index = start + row;
            if (index >= sceneIds.size()) {
                break;
            }
            String id = sceneIds.get(index);
            String label = id.equals(currentSceneId) ? "> " + id : id;
            addRenderableWidget(Button.builder(Component.literal(label), button -> sceneIdBox.setValue(id))
                    .bounds(left + 10, listY + row * 22, full, 18).build());
        }

        int navY = top + 180;
        Button previous = Button.builder(Component.literal(SreI18n.tr("sre.auto.f4f8531699ba")), button -> {
            page--;
            init(minecraft, width, height);
        }).bounds(left + 10, navY, 72, 20).build();
        previous.active = page > 0;
        addRenderableWidget(previous);

        Button next = Button.builder(Component.literal(SreI18n.tr("sre.auto.b4e1b508d0e2")), button -> {
            page++;
            init(minecraft, width, height);
        }).bounds(left + 88, navY, 72, 20).build();
        next.active = (page + 1) * PAGE_SIZE < sceneIds.size();
        addRenderableWidget(next);

        addRenderableWidget(Button.builder(
                Component.literal(SceneAssetClient.isMovingSceneEnabled() ? SreI18n.tr("sre.auto.1dbc80fcb783") : SreI18n.tr("sre.auto.e3acb8db33da")),
                button -> {
                    SceneAssetClient.setMovingSceneEnabled(!SceneAssetClient.isMovingSceneEnabled());
                    init(minecraft, width, height);
                }).bounds(left + 170, navY, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal(SreI18n.tr("sre.auto.93bc1f09e0fd")),
                button -> sendCommand("sre:scene manager"))
                .bounds(left + 278, navY, 92, 20).build());

        int selectY = top + 210;
        addRenderableWidget(Button.builder(Component.literal(SreI18n.tr("sre.auto.02742d2c3c2a")),
                button -> sendCommandAtToolPos("sre:scene select source min"))
                .bounds(left + 10, selectY, bw, 20).build());
        addRenderableWidget(Button.builder(Component.literal(SreI18n.tr("sre.auto.06d440de1786")),
                button -> sendCommandAtToolPos("sre:scene select source max"))
                .bounds(left + 10 + bw + gap, selectY, bw, 20).build());
        addRenderableWidget(Button.builder(Component.literal(SreI18n.tr("sre.auto.d3e6c72f76d2")),
                button -> sendCommand("sre:scene select source from-play-area"))
                .bounds(left + 10 + (bw + gap) * 2, selectY, bw, 20).build());

        int axisY = selectY + 26;
        int axisW = (full - gap * 4) / 5;
        String[] axisNames = { "X", "Y", "Z", "NONE", "AUTO" };
        String[] axisCommands = { "x", "y", "z", "none", "auto" };
        for (int i = 0; i < axisNames.length; i++) {
            final String axisCommand = axisCommands[i];
            addRenderableWidget(Button.builder(Component.literal(axisNames[i]),
                    button -> sendCommand("sre:scene axis " + axisCommand))
                    .bounds(left + 10 + i * (axisW + gap), axisY, axisW, 20).build());
        }

        int offsetY = axisY + 26;
        AreasWorldComponent areas = SREClient.areaComponent;
        offsetXBox = new EditBox(font, left + 10, offsetY, 54, 20, Component.literal("X"));
        offsetYBox = new EditBox(font, left + 70, offsetY, 54, 20, Component.literal("Y"));
        offsetZBox = new EditBox(font, left + 130, offsetY, 54, 20, Component.literal("Z"));
        offsetXBox.setValue(areas == null ? "0" : fmtDouble(areas.getSceneDisplayOffset().x));
        offsetYBox.setValue(areas == null ? "0" : fmtDouble(areas.getSceneDisplayOffset().y));
        offsetZBox.setValue(areas == null ? "0" : fmtDouble(areas.getSceneDisplayOffset().z));
        addRenderableWidget(offsetXBox);
        addRenderableWidget(offsetYBox);
        addRenderableWidget(offsetZBox);
        addRenderableWidget(Button.builder(Component.literal(SreI18n.tr("sre.auto.86015fdb4e11")), button -> applySceneOffset())
                .bounds(left + 192, offsetY, 86, 20).build());
        addRenderableWidget(Button.builder(Component.literal(SreI18n.tr("sre.auto.8093ec9cb947")), button -> {
            offsetXBox.setValue("0");
            offsetYBox.setValue("0");
            offsetZBox.setValue("0");
            sendCommand("sre:scene offset reset");
        }).bounds(left + 284, offsetY, 86, 20).build());

        int actionY = offsetY + 30;
        addRenderableWidget(Button.builder(Component.literal(SreI18n.tr("sre.auto.8c831e156aab")),
                button -> runAndRefresh("sre:scene library save " + quotedId()))
                .bounds(left + 10, actionY, bw, 20).build());
        addRenderableWidget(Button.builder(Component.literal(SreI18n.tr("sre.auto.ae950b6da03f")),
                button -> runAndRefresh("sre:scene library save " + quotedId() + " force"))
                .bounds(left + 10 + bw + gap, actionY, bw, 20).build());
        addRenderableWidget(Button.builder(Component.literal(SreI18n.tr("sre.auto.f141ac85df56")),
                button -> runAndRefresh("sre:scene library delete " + quotedId()))
                .bounds(left + 10 + (bw + gap) * 2, actionY, bw, 20).build());

        int publishY = actionY + 26;
        addRenderableWidget(Button.builder(Component.literal(SreI18n.tr("sre.auto.e20ebe6e61a8")),
                button -> SceneAssetClient.refreshPreview())
                .bounds(left + 10, publishY, bw, 20).build());
        addRenderableWidget(Button.builder(Component.literal(SreI18n.tr("sre.auto.83628bc6c5c6")),
                button -> sendCommand("sre:scene publish force"))
                .bounds(left + 10 + bw + gap, publishY, bw, 20).build());
        addRenderableWidget(Button.builder(Component.literal(SreI18n.tr("sre.auto.14b0ced8b769")),
                button -> publishSave())
                .bounds(left + 10 + (bw + gap) * 2, publishY, bw, 20).build());

        int remoteY = publishY + 30;
        remoteUrlBox = new EditBox(font, left + 10, remoteY, 244, 20, Component.literal(SreI18n.tr("sre.auto.00bd802efb9c")));
        remoteUrlBox.setMaxLength(4096);
        remoteUrlBox.setValue(areas == null ? "" : areas.getSceneAssetRemoteUrl());
        addRenderableWidget(remoteUrlBox);
        addRenderableWidget(Button.builder(Component.literal(SreI18n.tr("sre.auto.626cae5df64f")), button -> {
            String url = remoteUrlBox.getValue().trim();
            sendCommand(url.isEmpty() ? "sre:scene remote off" : "sre:scene remote " + url);
        }).bounds(left + 262, remoteY, 108, 20).build());

        boolean trusted = areas != null && areas.isSceneAssetTrusted();
        addRenderableWidget(Button.builder(
                Component.literal(trusted ? SreI18n.tr("sre.auto.9f10b72b3faf") : SreI18n.tr("sre.auto.00a75818f86d")),
                button -> {
                    sendCommand("sre:scene trust " + (trusted ? "off" : "on"));
                    sendCommand("sre:scene manager");
                }).bounds(left + 10, top + 386, 176, 20).build());
        addRenderableWidget(Button.builder(Component.literal(SreI18n.tr("sre.auto.b15d91274e9f")),
                button -> onClose())
                .bounds(left + 194, top + 386, 176, 20).build());
    }

    private void publishSave() {
        String id = sceneIdBox.getValue().trim();
        if (id.isEmpty()) {
            if (minecraft != null && minecraft.player != null) {
                minecraft.player.displayClientMessage(
                        Component.translatable("sre.scene.publish.missing_id"), false);
            }
            return;
        }
        sendCommand("sre:scene publish-save " + quotedId() + " force");
    }

    private void applySceneOffset() {
        try {
            double x = Double.parseDouble(offsetXBox.getValue().trim());
            double y = Double.parseDouble(offsetYBox.getValue().trim());
            double z = Double.parseDouble(offsetZBox.getValue().trim());
            sendCommand(String.format(java.util.Locale.ROOT, "sre:scene offset %.6f %.6f %.6f", x, y, z));
        } catch (NumberFormatException ignored) {
        }
    }

    private void sendCommandAtToolPos(String prefix) {
        BlockPos pos = toolPos();
        sendCommand(prefix + " " + pos.getX() + " " + pos.getY() + " " + pos.getZ());
    }

    private BlockPos toolPos() {
        Minecraft client = Minecraft.getInstance();
        return client.player == null ? BlockPos.ZERO : client.player.blockPosition().below();
    }

    private void runAndRefresh(String command) {
        if (sceneIdBox.getValue().trim().isEmpty()) {
            return;
        }
        sendCommand(command);
        sendCommand("sre:scene manager");
    }

    private String quotedId() {
        String value = sceneIdBox.getValue().trim();
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private void sendCommand(String command) {
        if (Minecraft.getInstance().player != null) {
            Minecraft.getInstance().player.connection.sendCommand(command);
        }
    }

    private static String fmtDouble(double v) {
        if (v == Math.floor(v) && !Double.isInfinite(v) && Math.abs(v) < 1e9) {
            return String.valueOf((long) v);
        }
        String s = String.format(java.util.Locale.ROOT, "%.4f", v);
        s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
        return s;
    }

    private int left() {
        return (width - PANEL_WIDTH) / 2;
    }

    private int top() {
        return Math.max(12, (height - PANEL_HEIGHT) / 2);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int left = left();
        int top = top();
        graphics.fill(left, top, left + PANEL_WIDTH, top + PANEL_HEIGHT, 0xE0101524);
        graphics.fill(left, top, left + PANEL_WIDTH, top + 1, 0xFF55AADD);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        int left = left();
        int top = top();
        AreasWorldComponent areas = SREClient.areaComponent;
        BlockPos pos = toolPos();
        graphics.drawCenteredString(font, title, width / 2, top + 10, 0xFFFFFF);
        graphics.drawString(font,
                Component.literal(SreI18n.tr("sre.auto.0268561e343a") + (currentSceneId.isBlank() ? SreI18n.tr("sre.auto.7598f152981c") : currentSceneId)),
                left + 10, top + 23, 0x88DDFF, false);
        int pages = Math.max(1, (sceneIds.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        graphics.drawString(font,
                Component.literal(SreI18n.tr("sre.auto.b3156a9c6290") + sceneIds.size() + SreI18n.tr("sre.auto.54b1fdb748b5") + (page + 1) + "/" + pages + SreI18n.tr("sre.auto.409f2af40298")),
                left + 214, top + 57, 0x99AACC, false);
        graphics.drawString(font,
                Component.literal(SreI18n.tr("sre.auto.4f6291cbfdc9") + pos.toShortString()),
                left + 10, top + 57, 0x99AACC, false);
        if (areas != null) {
            graphics.drawString(font,
                    Component.literal(SreI18n.tr("sre.auto.f2e476abe2fc") + areas.getSceneScroll()
                            + SreI18n.tr("sre.auto.b87986b039af") + (areas.isSceneAreaConfigured() ? SreI18n.tr("sre.auto.769d88e425e0") : SreI18n.tr("sre.auto.cf0a3e55eb84"))
                            + SreI18n.tr("sre.auto.3a37df6d04b1") + (areas.getSceneAssetHash().isBlank() ? SreI18n.tr("sre.auto.637e8ba48891") : SreI18n.tr("sre.auto.dca0c13b8326"))),
                    left + 10, top + PANEL_HEIGHT - 12, 0x88CC99, false);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
