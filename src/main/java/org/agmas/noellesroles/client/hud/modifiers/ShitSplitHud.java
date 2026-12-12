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

package org.agmas.noellesroles.client.hud.modifiers;

import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.customitem.CustomItemCooldownKeys;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.client.event.CommonHudRenderCallback;
import pro.fazeclan.river.stupid_express.client.modifier.split_personality.SplitPersonalityControlClient;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;

public class ShitSplitHud {
    private static final ResourceLocation HOTBAR_SPRITE = ResourceLocation.withDefaultNamespace("hud/hotbar");
    private static final ResourceLocation HOTBAR_SELECTION_SPRITE =
            ResourceLocation.withDefaultNamespace("hud/hotbar_selection");
    private static final ResourceLocation HOTBAR_OFFHAND_LEFT_SPRITE =
            ResourceLocation.withDefaultNamespace("hud/hotbar_offhand_left");

    public static void register() {
        CommonHudRenderCallback.EVENT.register((context, deltaTracker) -> {
            var client = Minecraft.getInstance();
            var font = client.font;
            splitPersonalityHud(font, client.player, context, deltaTracker);
        });
    }

    private static void splitPersonalityHud(Font renderer, LocalPlayer player, FakeGuiGraphics context,
            DeltaTracker tickCounter) {
        Minecraft client = Minecraft.getInstance();
        var clientPlayer = client.player;
        if (clientPlayer == null) {
            return;
        }

        var component = SplitPersonalityComponent.KEY.get(clientPlayer);
        if (component == null || component.getMainPersonality() == null
                || component.getSecondPersonality() == null) {
            return;
        }

        if (SREClient.isPlayerSpectatingOrCreative() && component.isDeath()) {
            return;
        }

        context.pose().pushPose();

        int screenWidth = context.guiWidth();
        int screenHeight = context.guiHeight();
        int x = screenWidth - 200;
        int y = screenHeight - 120;

        context.drawString(renderer,
                Component.translatable("announcement.star.modifier.stupid_express.split_personality"),
                x, y, 0xFFFF55);

        renderPersonalityStatus(context, renderer, component, x, y + 12);
        renderSwitchTimer(context, renderer, component, x, y + 35);
        renderRevivalTimer(context, renderer, component, x, y + 50);
        renderOtherPersonalityInfo(context, renderer, component, clientPlayer, x, y + 65);
        renderChoiceStatus(context, renderer, component, x, y + 80);

        if (component.isMerged() && component.isSecondPersonality() && SplitPersonalityControlClient.hasHostHotbar) {
            renderSecondHotbar(context, renderer, screenWidth, screenHeight, component.isSecondControllingMain(),
                    tickCounter.getGameTimeDeltaPartialTick(true));
        }

        context.pose().popPose();
    }

    private static void renderSecondHotbar(FakeGuiGraphics context, Font renderer,
            int screenWidth, int screenHeight, boolean controlling, float partialTick) {
        int barX = screenWidth / 2 - 91;
        int barY = screenHeight - 22;
        context.blitSprite(HOTBAR_SPRITE, barX, barY, 182, 22);

        int selected = Math.max(0, Math.min(8, SplitPersonalityControlClient.hostSelectedSlot));
        context.blitSprite(HOTBAR_SELECTION_SPRITE, barX - 1 + selected * 20, barY - 1, 24, 23);

        Player mainHost = SplitPersonalityControlClient.getMainHost(Minecraft.getInstance());
        for (int i = 0; i < 9; i++) {
            ItemStack stack = SplitPersonalityControlClient.hostHotbar.get(i);
            if (!stack.isEmpty()) {
                int itemX = barX + 3 + i * 20;
                int itemY = barY + 3;
                renderHotbarSlotItem(context, renderer, mainHost, stack, itemX, itemY, partialTick);
            }
        }

        if (mainHost != null) {
            ItemStack offhand = mainHost.getOffhandItem();
            if (!offhand.isEmpty()) {
                int offX = barX - 29;
                context.blitSprite(HOTBAR_OFFHAND_LEFT_SPRITE, offX, barY - 1, 29, 24);
                renderHotbarSlotItem(context, renderer, mainHost, offhand, offX + 3, barY + 3, partialTick);
            }
        }

        ItemStack held = SplitPersonalityControlClient.hostHotbar.get(selected);
        if (!held.isEmpty()) {
            Component name = held.getHoverName();
            int nameWidth = renderer.width(name);
            int nameColor = controlling ? 0xFFFFFF : 0xAAAAAA;
            context.drawString(renderer, name, screenWidth / 2 - nameWidth / 2, barY - 14, nameColor);
        }
    }

    private static void renderHotbarSlotItem(FakeGuiGraphics context, Font renderer, Player mainHost,
            ItemStack stack, int itemX, int itemY, float partialTick) {
        context.renderItem(stack, itemX, itemY);
        context.renderItemDecorations(renderer, stack, itemX, itemY);
        if (mainHost == null) {
            return;
        }
        Item cooldownKey = CustomItemCooldownKeys.keyFor(stack);
        if (cooldownKey == null) {
            cooldownKey = stack.getItem();
        }
        float cd = mainHost.getCooldowns().getCooldownPercent(cooldownKey, partialTick);
        if (cd > 0.0F) {
            int top = itemY + Mth.floor(16.0F * (1.0F - cd));
            int bottom = top + Mth.ceil(16.0F * cd);
            context.fill(itemX, top, itemX + 16, bottom, 0x80FFFFFF);
        }
    }

    private static void renderPersonalityStatus(FakeGuiGraphics context, Font renderer,
            SplitPersonalityComponent component, int x, int y) {
        MutableComponent statusText;
        int color;

        if (component.isCurrentlyActive()) {
            statusText = Component.translatable("hud.stupid_express.split_personality.status", Component
                    .translatable("hud.stupid_express.split_personality.incontrol")
                    .withStyle(ChatFormatting.AQUA));
            color = 0xFFFF55;
        } else {
            statusText = Component.translatable("hud.stupid_express.split_personality.status", Component
                    .translatable("hud.stupid_express.split_personality.spec")
                    .withStyle(ChatFormatting.DARK_GRAY));
            color = 0x888888;
        }

        context.drawString(renderer, statusText, x, y, color);
    }

    private static void renderSwitchTimer(FakeGuiGraphics context, Font renderer,
            SplitPersonalityComponent component, int x, int y) {
        if (!component.isMerged()) {
            return;
        }
        int elapsed = component.getBaseTickCounter() - component.getLastSwitchTick();
        long remaining = Math.max(0L, (SplitPersonalityComponent.AUTO_SWITCH_TICKS - elapsed) / 20L);
        if (remaining > 0) {
            MutableComponent timerText = Component
                    .translatable("hud.stupid_express.split_personality.switch_cooldown", remaining,
                            Component.keybind("key.stupid_express.switch_personality")
                                    .withStyle(ChatFormatting.AQUA))
                    .withStyle(ChatFormatting.BLUE);
            context.drawString(renderer, timerText, x, y, 0x99BBFF);
        }
    }

    private static void renderRevivalTimer(FakeGuiGraphics context, Font renderer,
            SplitPersonalityComponent component, int x, int y) {
        if (component.getTemporaryRevivalStartTick() <= 0) {
            return;
        }
        long remaining = Math.max(0L, component.getTemporaryRevivalStartTick() / 20L);
        MutableComponent timerText = Component
                .translatable("hud.stupid_express.split_personality.death_countdown",
                        Component.literal(remaining + "").withStyle(ChatFormatting.WHITE))
                .withStyle(ChatFormatting.GREEN);
        context.drawString(renderer, timerText, x, y, 0x55FF55);
    }

    private static void renderOtherPersonalityInfo(FakeGuiGraphics context, Font renderer,
            SplitPersonalityComponent component, LocalPlayer currentPlayer, int x, int y) {
        var clientLevel = currentPlayer.level();
        Player otherPersonality = component.isMainPersonality()
                ? clientLevel.getPlayerByUUID(component.getSecondPersonality())
                : clientLevel.getPlayerByUUID(component.getMainPersonality());

        if (otherPersonality != null) {
            MutableComponent otherStatus = component.isCurrentlyActive()
                    ? Component.translatable("hud.stupid_express.split_personality.spec")
                            .withStyle(ChatFormatting.DARK_GRAY)
                    : Component.translatable("hud.stupid_express.split_personality.incontrol")
                            .withStyle(ChatFormatting.YELLOW);
            MutableComponent otherText = Component.translatable(
                    "hud.stupid_express.split_personality.partner_with_argu",
                    otherPersonality.getName(),
                    otherStatus.withStyle(ChatFormatting.GRAY));
            context.drawString(renderer, otherText, x, y, 0xAAAAAA);
        }
    }

    private static void renderChoiceStatus(FakeGuiGraphics context, Font renderer,
            SplitPersonalityComponent component, int x, int y) {
        boolean isSacrifice = component.isMainPersonality()
                ? component.getMainPersonalityChoice() == SplitPersonalityComponent.ChoiceType.SACRIFICE
                : component.getSecondPersonalityChoice() == SplitPersonalityComponent.ChoiceType.SACRIFICE;
        MutableComponent choiceText = isSacrifice
                ? Component.translatable(
                        "hud.stupid_express.split_personality.choice_now",
                        Component.translatable("hud.stupid_express.split_personality.sacrifice")
                                .withStyle(ChatFormatting.DARK_GREEN))
                        .withStyle(ChatFormatting.WHITE)
                : Component.translatable(
                        "hud.stupid_express.split_personality.choice_now",
                        Component.translatable("hud.stupid_express.split_personality.betray")
                                .withStyle(ChatFormatting.DARK_RED))
                        .withStyle(ChatFormatting.WHITE);
        int choiceColor = isSacrifice ? 0x00FF00 : 0xFF0000;
        context.drawString(renderer, choiceText, x, y, choiceColor);
    }
}
