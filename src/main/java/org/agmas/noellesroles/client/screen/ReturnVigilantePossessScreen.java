package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.client.gui.SREPanelStyle;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.client.widget.MercenaryContractPlayerWidget;
import org.agmas.noellesroles.packet.ReturnVigilantePossessC2SPacket;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 返魂义警「附魂」：以玩家头像列表选择要跟随的视角。 */
public class ReturnVigilantePossessScreen extends Screen {
    private static final String KEY = "screen.noellesroles.return_vigilante.possess.";
    private static final int COLUMNS = 8;
    private static final int CELL_SIZE = 40;
    private static final int SPACING = 10;

    private final List<UUID> candidates;
    private boolean submitted;
    private int panelX, panelY, panelWidth, panelHeight;

    public ReturnVigilantePossessScreen(List<UUID> candidates) {
        super(Component.translatable(KEY + "title"));
        this.candidates = List.copyOf(candidates);
    }

    @Override
    protected void init() {
        clearWidgets();
        panelWidth = Math.min(520, width - 16);
        panelHeight = Math.min(330, height - 16);
        panelX = (width - panelWidth) / 2;
        panelY = (height - panelHeight) / 2;

        List<PlayerInfo> playerInfos = new ArrayList<>();
        if (minecraft != null && minecraft.getConnection() != null) {
            for (PlayerInfo info : minecraft.getConnection().getOnlinePlayers()) {
                if (candidates.contains(info.getProfile().getId())) {
                    playerInfos.add(info);
                }
            }
        }
        if (playerInfos.isEmpty()) {
            return;
        }

        int rows = (playerInfos.size() + COLUMNS - 1) / COLUMNS;
        int columns = Math.min(COLUMNS, playerInfos.size());
        int gridWidth = columns * (CELL_SIZE + SPACING) - SPACING;
        int startX = panelX + (panelWidth - gridWidth) / 2;
        int startY = panelY + 52;

        for (int i = 0; i < playerInfos.size(); i++) {
            PlayerInfo info = playerInfos.get(i);
            UUID uuid = info.getProfile().getId();
            String name = info.getProfile().getName();
            ResourceLocation skin = DefaultPlayerSkin.get(uuid).texture();
            if (info.getSkin() != null) {
                skin = info.getSkin().texture();
            }
            int x = startX + (i % COLUMNS) * (CELL_SIZE + SPACING);
            int y = startY + (i / COLUMNS) * (CELL_SIZE + SPACING);
            addRenderableWidget(new MercenaryContractPlayerWidget(
                    x, y, CELL_SIZE, uuid, name, skin, (targetUuid, ignored) -> submit(targetUuid)));
        }
    }

    private void submit(UUID targetUuid) {
        if (submitted) return;
        submitted = true;
        ClientPlayNetworking.send(new ReturnVigilantePossessC2SPacket(targetUuid, false));
        onClose();
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0x66000000);
        SREPanelStyle.drawPanel(graphics, panelX, panelY, panelWidth, panelHeight);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, panelY + 12, SREPanelStyle.GOLD);
        Component hint = candidates.isEmpty()
                ? Component.translatable(KEY + "empty")
                : Component.translatable(KEY + "hint");
        graphics.drawCenteredString(font, hint, width / 2, panelY + 32,
                candidates.isEmpty() ? SREPanelStyle.MUTED : SREPanelStyle.TEXT);
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            if (!submitted) {
                ClientPlayNetworking.send(new ReturnVigilantePossessC2SPacket(null, true));
            }
            minecraft.setScreen(null);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
