package org.agmas.noellesroles.client.widget;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import io.wifi.starrailexpress.util.ShopEntry;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;
import org.agmas.noellesroles.packet.DirectorSelectActorC2SPacket;
import org.agmas.noellesroles.role_data.neutral.DirectorRoleData;
import org.jetbrains.annotations.NotNull;

/**
 * 导演背包选人头像按钮：选择或更改“主演”。
 */
public class DirectorPlayerWidget extends Button {

    public final LimitedInventoryScreen screen;
    public final PlayerInfo targetInfo;
    private final boolean dead;

    public DirectorPlayerWidget(LimitedInventoryScreen screen, int x, int y, @NotNull PlayerInfo targetInfo) {
        super(x, y, 16, 16, Component.nullToEmpty(targetInfo.getProfile().getName()), button -> {
            LocalPlayer player = Minecraft.getInstance().player;
            if (player == null) {
                return;
            }
            DirectorRoleData data = RoleData.getNullable(DirectorRoleData.class, player);
            if (data != null && !data.openingUsed && targetInfo.getGameMode() == GameType.ADVENTURE) {
                ClientPlayNetworking.send(new DirectorSelectActorC2SPacket(targetInfo.getProfile().getId()));
            }
        }, DEFAULT_NARRATION);
        this.screen = screen;
        this.targetInfo = targetInfo;
        this.dead = targetInfo.getGameMode() != GameType.ADVENTURE;
    }

    @Override
    protected void renderWidget(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.renderWidget(context, mouseX, mouseY, delta);
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        DirectorRoleData data = RoleData.getNullable(DirectorRoleData.class, player);
        boolean selected = data != null && targetInfo.getProfile().getId().equals(data.selectedActorUuid);
        boolean locked = data != null && data.openingUsed;

        if (dead || locked) {
            context.setColor(0.35F, 0.35F, 0.35F, 0.75F);
        }
        context.blitSprite(ShopEntry.Type.TOOL.getTexture(), this.getX() - 7, this.getY() - 7, 30, 30);
        PlayerFaceRenderer.draw(context, targetInfo.getSkin().texture(), this.getX(), this.getY(), 16);
        context.setColor(1.0F, 1.0F, 1.0F, 1.0F);

        if (selected) {
            int x1 = this.getX() - 2;
            int y1 = this.getY() - 2;
            int x2 = this.getX() + 18;
            int y2 = this.getY() + 18;
            int gold = 0xFFFFD15C;
            context.fill(x1, y1, x2, y1 + 1, gold);
            context.fill(x1, y2 - 1, x2, y2, gold);
            context.fill(x1, y1, x1 + 1, y2, gold);
            context.fill(x2 - 1, y1, x2, y2, gold);
            Font font = Minecraft.getInstance().font;
            Component badge = Component.translatable("hud.noellesroles.director.selected_badge")
                    .withStyle(ChatFormatting.GOLD);
            int bw = font.width(badge);
            int bx = this.getX() + (16 - bw) / 2;
            int by = this.getY() + 19;
            context.fill(bx - 2, by - 1, bx + bw + 2, by + font.lineHeight + 1, 0x90000000);
            context.drawString(font, badge, bx, by, 0xFFFFFFFF, true);
        } else if (dead) {
            Font font = Minecraft.getInstance().font;
            Component deadText = Component.translatable("hud.general.dead").withStyle(ChatFormatting.DARK_RED);
            int dw = font.width(deadText);
            int dx = this.getX() + (16 - dw) / 2;
            int dy = this.getY() + 19;
            context.fill(dx - 2, dy - 1, dx + dw + 2, dy + font.lineHeight + 1, 0x80000000);
            context.drawString(font, deadText, dx, dy, 0xFFFFFFFF, true);
        }

        if (this.isHovered()) {
            drawHoverHighlight(context, this.getX(), this.getY());
            context.renderTooltip(Minecraft.getInstance().font,
                    Component.nullToEmpty(targetInfo.getProfile().getName()),
                    this.getX() - 4 - Minecraft.getInstance().font.width(targetInfo.getProfile().getName()) / 2,
                    this.getY() - 9);
        }
    }

    private void drawHoverHighlight(GuiGraphics context, int x, int y) {
        int color = -1862287543;
        context.fillGradient(RenderType.guiOverlay(), x, y, x + 16, y + 14, color, color, 0);
        context.fillGradient(RenderType.guiOverlay(), x, y + 14, x + 15, y + 15, color, color, 0);
        context.fillGradient(RenderType.guiOverlay(), x, y + 15, x + 14, y + 16, color, color, 0);
    }

    @Override
    public void renderString(GuiGraphics context, Font textRenderer, int color) {
    }
}
