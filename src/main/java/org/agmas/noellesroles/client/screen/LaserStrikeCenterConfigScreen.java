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
import org.agmas.noellesroles.content.block_entity.scene.LaserStrikeCenterBlockEntity;
import org.agmas.noellesroles.packet.LaserStrikeCenterConfigC2SPacket;
import org.jetbrains.annotations.NotNull;

/**
 * 激光轰击中心的配置界面（创造模式右键方块打开）。
 *
 * <p>可设置：轰击间隔（秒）、轰击半径（格）、轰击次数（一局几次）、是否破坏周边方块、轰击序列数。
 */
public class LaserStrikeCenterConfigScreen extends Screen {
    private final BlockPos pos;
    private final int intervalSeconds;
    private final int radius;
    private final int strikeCount;
    private final int sequence;
    private boolean breakBlocks;

    private EditBox intervalInput;
    private EditBox radiusInput;
    private EditBox countInput;
    private EditBox sequenceInput;
    private Button breakBlocksButton;

    public LaserStrikeCenterConfigScreen(BlockPos pos, int intervalSeconds, int radius, int strikeCount,
            boolean breakBlocks, int sequence) {
        super(Component.translatable("screen.noellesroles.laser_strike_center.title"));
        this.pos = pos;
        this.intervalSeconds = intervalSeconds;
        this.radius = radius;
        this.strikeCount = strikeCount;
        this.breakBlocks = breakBlocks;
        this.sequence = sequence;
    }

    @Override
    protected void init() {
        int centerX = width / 2;
        int y = height / 2 - 84;
        int fieldX = centerX - 78;
        int fieldWidth = 80;

        intervalInput = new EditBox(font, fieldX, y, fieldWidth, 20, Component.empty());
        intervalInput.setValue(String.valueOf(intervalSeconds));
        addRenderableWidget(intervalInput);

        radiusInput = new EditBox(font, fieldX, y + 32, fieldWidth, 20, Component.empty());
        radiusInput.setValue(String.valueOf(radius));
        addRenderableWidget(radiusInput);

        countInput = new EditBox(font, fieldX, y + 64, fieldWidth, 20, Component.empty());
        countInput.setValue(String.valueOf(strikeCount));
        addRenderableWidget(countInput);

        sequenceInput = new EditBox(font, fieldX, y + 96, fieldWidth, 20, Component.empty());
        sequenceInput.setValue(String.valueOf(sequence));
        addRenderableWidget(sequenceInput);

        breakBlocksButton = Button.builder(breakBlocksText(), btn -> {
            breakBlocks = !breakBlocks;
            breakBlocksButton.setMessage(breakBlocksText());
        }).bounds(fieldX, y + 128, 160, 20).build();
        addRenderableWidget(breakBlocksButton);

        addRenderableWidget(Button.builder(Component.translatable("screen.noellesroles.laser_strike_center.save"),
                btn -> save()).bounds(centerX - 40, y + 160, 80, 20).build());
    }

    private Component breakBlocksText() {
        return Component.translatable("screen.noellesroles.laser_strike_center.break_blocks."
                + (breakBlocks ? "yes" : "no"));
    }

    private void save() {
        try {
            int interval = Math.clamp(Integer.parseInt(intervalInput.getValue()), 1,
                    LaserStrikeCenterBlockEntity.MAX_INTERVAL_SECONDS);
            int r = Math.clamp(Integer.parseInt(radiusInput.getValue()), 1, LaserStrikeCenterBlockEntity.MAX_RADIUS);
            int count = Math.clamp(Integer.parseInt(countInput.getValue()), 1,
                    LaserStrikeCenterBlockEntity.MAX_STRIKE_COUNT);
            int seq = Math.clamp(Integer.parseInt(sequenceInput.getValue()), 1,
                    LaserStrikeCenterBlockEntity.MAX_SEQUENCE);
            ClientPlayNetworking.send(new LaserStrikeCenterConfigC2SPacket(pos, interval, r, count, breakBlocks, seq));
            Minecraft.getInstance().setScreen(null);
        } catch (NumberFormatException ignored) {
        }
    }

    @Override
    public void render(@NotNull GuiGraphics g, int mouseX, int mouseY, float delta) {
        renderBackground(g, mouseX, mouseY, delta);
        super.render(g, mouseX, mouseY, delta);
        int centerX = width / 2;
        int y = height / 2 - 84;
        g.drawCenteredString(font, title, centerX, y - 26, 0xFFFFFF);
        g.drawString(font, Component.translatable("screen.noellesroles.laser_strike_center.interval"),
                centerX - 78, y - 11, 0xAAAAAA);
        g.drawString(font, Component.translatable("screen.noellesroles.laser_strike_center.radius"),
                centerX - 78, y + 21, 0xAAAAAA);
        g.drawString(font, Component.translatable("screen.noellesroles.laser_strike_center.count"),
                centerX - 78, y + 53, 0xAAAAAA);
        g.drawString(font, Component.translatable("screen.noellesroles.laser_strike_center.sequence"),
                centerX - 78, y + 85, 0xAAAAAA);
    }
}
