package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.client.gui.SREPanelStyle;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.packet.ReturnVigilanteRebirthC2SPacket;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/** 返魂义警「反生」：选择出生房间与阵营后确认复生。 */
public class ReturnVigilanteRebirthScreen extends Screen {
    private static final String KEY = "screen.noellesroles.return_vigilante.";
    private static final int COLUMNS = 4;
    private static final int ROWS = 3;
    private static final int CELL_WIDTH = 92;
    private static final int CELL_HEIGHT = 24;

    private final List<Integer> rooms;
    private final List<Button> roomButtons = new ArrayList<>();
    private Integer selectedRoom;
    private boolean submitted;
    private int firstRoom;
    private Button confirmButton;
    private int x, y, panelWidth, panelHeight;

    public ReturnVigilanteRebirthScreen(List<Integer> rooms) {
        super(Component.translatable(KEY + "title"));
        this.rooms = List.copyOf(rooms);
    }

    @Override
    protected void init() {
        clearWidgets();
        roomButtons.clear();
        panelWidth = Math.min(520, width - 16);
        panelHeight = Math.min(330, height - 16);
        x = (width - panelWidth) / 2;
        y = (height - panelHeight) / 2;

        int gridX = x + 16;
        int gridY = y + 52;
        for (int i = 0; i < COLUMNS * ROWS; i++) {
            int index = firstRoom + i;
            if (index >= rooms.size()) break;
            int room = rooms.get(index);
            int col = i % COLUMNS;
            int row = i / COLUMNS;
            roomButtons.add(addRenderableWidget(Button.builder(
                    Component.translatable(KEY + "room", room),
                    button -> {
                        selectedRoom = room;
                        updateButtons();
                    })
                    .bounds(gridX + col * (CELL_WIDTH + 6), gridY + row * (CELL_HEIGHT + 6),
                            CELL_WIDTH, CELL_HEIGHT)
                    .build()));
        }

        int bottomY = y + panelHeight - 56;
        confirmButton = addRenderableWidget(Button.builder(
                Component.translatable(KEY + "confirm"),
                button -> submit())
                .bounds(x + (panelWidth - 160) / 2, bottomY, 160, 22)
                .build());
        updateButtons();
    }

    private void updateButtons() {
        for (int i = 0; i < roomButtons.size(); i++) {
            int room = rooms.get(firstRoom + i);
            roomButtons.get(i).setMessage(Component.translatable(
                    selectedRoom != null && selectedRoom == room ? KEY + "room_selected" : KEY + "room", room));
        }
        confirmButton.active = selectedRoom != null;
    }

    private void submit() {
        if (submitted || selectedRoom == null) return;
        submitted = true;
        ClientPlayNetworking.send(new ReturnVigilanteRebirthC2SPacket(selectedRoom, false));
        onClose();
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0x66000000);
        SREPanelStyle.drawPanel(graphics, x, y, panelWidth, panelHeight);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, y + 12, SREPanelStyle.GOLD);
        graphics.drawString(font, Component.translatable(KEY + "room_hint"), x + 16, y + 34, SREPanelStyle.TEXT, false);
        String status = confirmButton.active
                ? Component.translatable(KEY + "ready", selectedRoom).getString()
                : Component.translatable(KEY + "hint").getString();
        graphics.drawCenteredString(font, Component.literal(status), width / 2, y + panelHeight - 24,
                confirmButton.active ? SREPanelStyle.GOLD : SREPanelStyle.MUTED);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        int maxFirst = Math.max(0, rooms.size() - COLUMNS * ROWS);
        if (maxFirst > 0 && mouseX >= x && mouseX <= x + panelWidth && mouseY >= y && mouseY <= y + panelHeight) {
            int next = Math.max(0, Math.min(maxFirst, firstRoom - (int) Math.signum(vertical)));
            if (next != firstRoom) {
                firstRoom = next;
                rebuildRoomButtons();
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    private void rebuildRoomButtons() {
        init();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            submit();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            if (!submitted) {
                ClientPlayNetworking.send(new ReturnVigilanteRebirthC2SPacket(-1, true));
            }
            minecraft.setScreen(null);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
