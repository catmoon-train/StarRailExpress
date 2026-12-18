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

package org.agmas.noellesroles.client.widget;

import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.client.SREClient;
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
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;

import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.packet.SwapperC2SPacket;
import org.jetbrains.annotations.NotNull;

import java.awt.*;
import java.util.UUID;

/**
 * 交换者玩家选择组件
 * 
 * @author YourName
 */
public class SwapperPlayerWidget extends Button {
    public final LimitedInventoryScreen screen;
    public final PlayerInfo disguiseTarget;
    private Component displayText = Component.empty();
    private java.util.List<net.minecraft.util.FormattedCharSequence> cachedLines = new java.util.ArrayList<>();

    public static UUID playerChoiceOne = null;

    public SwapperPlayerWidget(LimitedInventoryScreen screen, int x, int y, @NotNull PlayerInfo disguiseTarget) {
        super(x, y, 16, 16, Component.nullToEmpty(disguiseTarget.getProfile().getName()), (a) -> {
            net.minecraft.client.player.AbstractClientPlayer player = Minecraft.getInstance().player;
            if (player != null && (SREAbilityPlayerComponent.KEY.get(player)).cooldown == 0) {
                // 不能按"客户端是否持有该玩家实体"静默拦截：死亡（旁观）玩家与超出客户端追踪距离的
                // 玩家在 ClientLevel 里都没有实体，在这里 return 会变成"点了头像完全没反应"。
                // 目标是否仍存活交给服务端校验并提示（message.swapper.failed.died）。
                UUID target = disguiseTarget.getProfile().getId();
                if (playerChoiceOne != null) {
                    if (playerChoiceOne.equals(target)) {
                        // 再次点击已选中的头像＝取消第一选择，避免"自己和自己交换"这种无效果的请求。
                        playerChoiceOne = null;
                    } else {
                        ClientPlayNetworking.send(new SwapperC2SPacket(playerChoiceOne, target));
                        playerChoiceOne = null;
                    }
                } else {
                    playerChoiceOne = target;
                }
            }
        }, DEFAULT_NARRATION);
        this.screen = screen;
        this.disguiseTarget = disguiseTarget;
        if (disguiseTarget.getGameMode() != GameType.ADVENTURE) {
            setDisplayText(Component.translatable("hud.general.dead").withStyle(ChatFormatting.DARK_RED));
        } else {
            if (SREClient.gameComponent != null
                    && SREClient.gameComponent.getRole(disguiseTarget.getProfile().getId()) != null
                    && org.agmas.noellesroles.role.ModRoles.isVisibleKillerTeammate(
                        SREClient.gameComponent.getRole(disguiseTarget.getProfile().getId()))) {
                setDisplayText(Component.translatable("hud.general.killer_friend").withStyle(ChatFormatting.GOLD));
            }
        }
    }

    @Override
    protected void renderWidget(GuiGraphics context, int mouseX, int mouseY, float delta) {
        net.minecraft.client.player.AbstractClientPlayer player = Minecraft.getInstance().player;
        if (player == null)
            return;

        SREAbilityPlayerComponent abilityComp = SREAbilityPlayerComponent.KEY.get(player);

        super.renderWidget(context, mouseX, mouseY, delta);
        if (abilityComp.cooldown == 0) {
            context.blitSprite(ShopEntry.Type.POISON.getTexture(), this.getX() - 7, this.getY() - 7, 30, 30);
            PlayerFaceRenderer.draw(context, disguiseTarget.getSkin().texture(), this.getX(), this.getY(), 16);
            if (this.isHovered()) {
                this.drawShopSlotHighlight(context, this.getX(), this.getY(), 0);
                context.renderTooltip(Minecraft.getInstance().font,
                        Component.nullToEmpty(disguiseTarget.getProfile().getName()),
                        this.getX() - 4 - Minecraft.getInstance().font.width(disguiseTarget.getProfile().getName()) / 2,
                        this.getY() - 9);
            }
        }

        if (abilityComp.cooldown > 0 || player.hasEffect(ModEffects.SAFE_TIME)) {
            context.setColor(0.25f, 0.25f, 0.25f, 0.5f);
            context.blitSprite(ShopEntry.Type.POISON.getTexture(), this.getX() - 7, this.getY() - 7, 30, 30);
            PlayerFaceRenderer.draw(context, disguiseTarget.getSkin().texture(), this.getX(), this.getY(), 16);
            if (this.isHovered()) {
                this.drawShopSlotHighlight(context, this.getX(), this.getY(), 0);
                context.renderTooltip(Minecraft.getInstance().font,
                        Component.nullToEmpty(disguiseTarget.getProfile().getName()),
                        this.getX() - 4 - Minecraft.getInstance().font.width(disguiseTarget.getProfile().getName()) / 2,
                        this.getY() - 9);
            }

            context.setColor(1f, 1f, 1f, 1f);
            context.drawString(Minecraft.getInstance().font, String.valueOf(abilityComp.cooldown / 20), this.getX(),
                    this.getY(), Color.RED.getRGB(), true);
        }

        // 渲染下方的文字
        renderDisplayText(context);
    }

    private void drawShopSlotHighlight(GuiGraphics context, int x, int y, int z) {
        int color = -1862287543;
        context.fillGradient(RenderType.guiOverlay(), x, y, x + 16, y + 14, color, color, 0);
        context.fillGradient(RenderType.guiOverlay(), x, y + 14, x + 15, y + 15, color, color, 0);
        context.fillGradient(RenderType.guiOverlay(), x, y + 15, x + 14, y + 16, color, color, 0);
    }

    /**
     * 设置要显示的文本
     * 
     * @param text 要显示的文本组件
     */
    public void setDisplayText(Component text) {
        this.displayText = text;
        this.cachedLines.clear();
    }

    /**
     * 渲染显示文本
     */
    private void renderDisplayText(GuiGraphics context) {
        if (displayText == null || displayText.getString().isEmpty()) {
            return;
        }

        Font font = Minecraft.getInstance().font;
        int maxWidth = 50; // 最大宽度
        int lineHeight = font.lineHeight + 1; // 行高
        int yOffset = 4; // 距离widget的垂直偏移

        // 如果缓存为空，重新计算分行
        if (cachedLines.isEmpty()) {
            cachedLines = font.split(displayText, maxWidth);
        }

        // 计算起始Y位置（widget底部 + 偏移）
        int startY = this.getY() + this.getHeight() + yOffset;

        // 居中渲染每一行
        for (int i = 0; i < cachedLines.size(); i++) {
            net.minecraft.util.FormattedCharSequence line = cachedLines.get(i);
            int lineWidth = font.width(line);
            int x = this.getX() + (this.getWidth() - lineWidth) / 2; // 水平居中
            int y = startY + (i * lineHeight);

            // 绘制背景半透明矩形
            context.fill(x - 2, y - 1, x + lineWidth + 2, y + font.lineHeight + 1, 0x80000000);

            // 绘制文字
            context.drawString(font, line, x, y, 0xFFFFFF, true);
        }
    }

    @Override
    public void renderString(GuiGraphics context, Font textRenderer, int color) {
        // 空实现，因为我们有自己的文本渲染逻辑
    }
}
