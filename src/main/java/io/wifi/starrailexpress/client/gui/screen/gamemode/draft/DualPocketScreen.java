package io.wifi.starrailexpress.client.gui.screen.gamemode.draft;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.content.vote.client.DualPocketClientCache;
import io.wifi.starrailexpress.network.packet.DualPocketLockC2SPacket;
import io.wifi.starrailexpress.network.packet.DualPocketSyncS2CPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.utils.RoleUtils;

public class DualPocketScreen extends SpecialDraftScreen {
    private boolean hoverPrimary = false;
    private boolean hoverSecondary = false;

    public DualPocketScreen() {
        super(Component.translatable("gui.sre.dual_pocket.title").withStyle(ChatFormatting.GOLD));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        DualPocketSyncS2CPacket state = DualPocketClientCache.getState();
        if (state == null || !state.active() || state.locked()) {
            if (minecraft != null) {
                minecraft.setScreen(null);
            }
            return;
        }

        int seconds = Math.max(0, state.remainingTicks() / 20);
        drawTitleBar(g, title, Component.translatable("gui.sre.dual_pocket.timer", seconds));

        int boxW = Math.min(620, width - PAD * 4);
        int boxH = Math.min(300, height - PAD * 6);
        int boxX = (width - boxW) / 2;
        int boxY = (height - boxH) / 2;
        drawPanel(g, boxX, boxY, boxW, boxH);

        g.drawCenteredString(font, Component.translatable("gui.sre.dual_pocket.hint"),
                boxX + boxW / 2, boxY + PAD, TEXT);

        int cardW = (boxW - PAD * 2 - GAP) / 2;
        int cardH = boxH - PAD * 2 - 58;
        int cardY = boxY + PAD + 20;
        int leftX = boxX + PAD;
        int rightX = leftX + cardW + GAP;

        SRERole primary = getRoleByPath(state.primaryRoleId());
        SRERole secondary = getRoleByPath(state.secondaryRoleId());

        drawRoleOptionCard(g, leftX, cardY, cardW, cardH, primary,
                Component.translatable("gui.sre.dual_pocket.primary_tag"));
        drawRoleOptionCard(g, rightX, cardY, cardW, cardH, secondary,
                Component.translatable("gui.sre.dual_pocket.secondary_tag"));

        int btnY = cardY + cardH + 8;
        int btnH = 24;
        hoverPrimary = inside(mouseX, mouseY, leftX, btnY, cardW, btnH);
        hoverSecondary = inside(mouseX, mouseY, rightX, btnY, cardW, btnH);
        drawButton(g, leftX, btnY, cardW, btnH,
                Component.translatable("gui.sre.dual_pocket.keep_primary"), hoverPrimary, true);
        drawButton(g, rightX, btnY, cardW, btnH,
                Component.translatable("gui.sre.dual_pocket.switch_secondary"), hoverSecondary, true);
    }

    private void drawRoleOptionCard(GuiGraphics g, int x, int y, int w, int h, SRERole role, Component badge) {
        drawRoleDetailBox(g, x, y, w, h, role);
        g.drawString(font, badge, x + w - font.width(badge) - PAD, y + PAD, GOLD, false);
    }

    @Override
    protected SRERole getInspectRole() {
        DualPocketSyncS2CPacket state = DualPocketClientCache.getState();
        if (state == null)
            return null;
        return hoverSecondary ? getRoleByPath(state.secondaryRoleId()) : getRoleByPath(state.primaryRoleId());
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            if (hoverPrimary) {
                playClickSound();
                ClientPlayNetworking.send(new DualPocketLockC2SPacket(0));
                if (minecraft != null)
                    minecraft.setScreen(null);
                return true;
            }
            if (hoverSecondary) {
                playClickSound();
                ClientPlayNetworking.send(new DualPocketLockC2SPacket(1));
                if (minecraft != null)
                    minecraft.setScreen(null);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256 && minecraft != null) {
            minecraft.setScreen(null);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return true;
    }
}
