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

package org.agmas.noellesroles.client.screen;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.content.block_entity.scene.TrainDepartureBlockEntity;
import org.agmas.noellesroles.packet.TrainPackets;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/** 列车出发点配置界面：选择已保存的模型、设置发车间隔、预览实际经过效果。 */
public class TrainDepartureConfigScreen extends Screen {
    private static final int FILES_PER_PAGE = 6;
    private static TrainDepartureConfigScreen active;

    private final BlockPos pos;
    private List<String> files = List.of();
    private String selected;
    private final String currentModel;
    private final int currentInterval;
    private final boolean bound;
    private boolean reversed;
    private int page;
    private EditBox intervalInput;

    public TrainDepartureConfigScreen(BlockPos pos, String model, int intervalSeconds, boolean bound,
            boolean reversed) {
        super(Component.translatable("screen.noellesroles.train_departure.title"));
        this.pos = pos;
        this.currentModel = model == null ? "" : model;
        this.selected = this.currentModel;
        this.currentInterval = intervalSeconds;
        this.bound = bound;
        this.reversed = reversed;
        ClientPlayNetworking.send(new TrainPackets.FileListRequestC2S(pos));
    }

    /** 服务端返回模型列表时调用；只更新仍然打开着的同一个界面。 */
    public static void applyFileList(BlockPos pos, List<String> files) {
        if (active != null && active.pos.equals(pos)) {
            active.files = files;
            if (!files.contains(active.selected)) {
                active.selected = files.isEmpty() ? "" : files.get(0);
            }
            active.refreshWidgets();
        }
    }

    @Override
    protected void init() {
        active = this;
        int centerX = width / 2;
        int top = height / 2 - 96;

        intervalInput = new EditBox(font, centerX - 60, top + 150, 120, 20, Component.empty());
        intervalInput.setValue(String.valueOf(currentInterval));
        addRenderableWidget(intervalInput);

        addRenderableWidget(Button.builder(Component.translatable("screen.noellesroles.train_departure.save"),
                button -> save()).bounds(centerX - 92, top + 180, 84, 20).build());
        Button preview = Button.builder(Component.translatable("screen.noellesroles.train_departure.preview"),
                button -> ClientPlayNetworking.send(new TrainPackets.PreviewC2S(pos)))
                .bounds(centerX + 8, top + 180, 84, 20).build();
        preview.active = bound && !selected.isEmpty();
        addRenderableWidget(preview);

        // 正向 / 反向：只翻转车头朝向，行驶线路不变
        addRenderableWidget(Button.builder(Component.translatable(reversed
                                ? "screen.noellesroles.train_departure.direction.reverse"
                                : "screen.noellesroles.train_departure.direction.forward"),
                button -> {
                    reversed = !reversed;
                    refreshWidgets();
                }).bounds(centerX - 92, top + 204, 184, 20).build());

        for (int i = 0; i < FILES_PER_PAGE; i++) {
            int index = page * FILES_PER_PAGE + i;
            if (index >= files.size()) {
                break;
            }
            String file = files.get(index);
            addRenderableWidget(Button.builder(Component.literal(file),
                    button -> {
                        selected = file;
                        refreshWidgets();
                    }).bounds(centerX - 100, top + 14 + i * 21, 200, 19).build());
        }

        addRenderableWidget(Button.builder(Component.literal("<"),
                button -> {
                    if (page > 0) {
                        page--;
                        refreshWidgets();
                    }
                }).bounds(centerX - 126, top + 14, 22, 19).build());
        addRenderableWidget(Button.builder(Component.literal(">"),
                button -> {
                    if ((page + 1) * FILES_PER_PAGE < files.size()) {
                        page++;
                        refreshWidgets();
                    }
                }).bounds(centerX + 104, top + 14, 22, 19).build());
    }

    private void refreshWidgets() {
        clearWidgets();
        init();
    }

    private void save() {
        int interval;
        try {
            interval = Integer.parseInt(intervalInput.getValue().trim());
        } catch (NumberFormatException ignored) {
            return;
        }
        interval = Math.max(TrainDepartureBlockEntity.MIN_INTERVAL_SECONDS,
                Math.min(TrainDepartureBlockEntity.MAX_INTERVAL_SECONDS, interval));
        ClientPlayNetworking.send(new TrainPackets.ConfigC2S(pos, selected, interval, reversed));
        Minecraft.getInstance().setScreen(null);
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        renderBackground(graphics, mouseX, mouseY, delta);
        super.render(graphics, mouseX, mouseY, delta);
        int centerX = width / 2;
        int top = height / 2 - 96;
        graphics.drawCenteredString(font, title, centerX, top - 12, 0xFFFFFF);
        if (files.isEmpty()) {
            graphics.drawCenteredString(font,
                    Component.translatable("screen.noellesroles.train_departure.no_files"),
                    centerX, top + 60, 0xFFAA66);
        }
        graphics.drawString(font, Component.translatable("screen.noellesroles.train_departure.interval"),
                centerX - 60, top + 136, 0xAAAAAA);
        graphics.drawCenteredString(font, Component.translatable("screen.noellesroles.train_departure.selected",
                selected == null || selected.isEmpty() ? "-" : selected), centerX, top + 128, 0x7BD5FF);
        if (!bound) {
            graphics.drawCenteredString(font, Component.translatable("screen.noellesroles.train_departure.unbound"),
                    centerX, top - 2, 0xFF6666);
        }
    }

    @Override
    public void onClose() {
        active = null;
        super.onClose();
    }
}
