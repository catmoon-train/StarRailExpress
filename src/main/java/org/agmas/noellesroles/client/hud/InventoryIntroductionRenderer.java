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

package org.agmas.noellesroles.client.hud;

import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.event.client.LimitedInventoryScreenEvents;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.client.screen.RoleIntroduceScreen;
import org.agmas.noellesroles.game.modes.breach.client.BreachInventoryCard;
import org.agmas.noellesroles.client.intro.IntroMarkup;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.ArrayList;
import java.util.List;

public class InventoryIntroductionRenderer {
   /** 最近一帧绘制出的卡片命中区；每帧重算，避免窗口缩放后错位。 */
   private final List<IntroCard> hitboxes = new ArrayList<>();

   private record IntroCard(Object target, int x, int y, int w, int h) {
   }

   public static void register() {
      ResourceLocation phase = Noellesroles.id("inventory_introduction");
      LimitedInventoryScreenEvents.RENDER_TAIL.addPhaseOrdering(Event.DEFAULT_PHASE, phase);
      InventoryIntroductionRenderer renderer = new InventoryIntroductionRenderer();
      LimitedInventoryScreenEvents.RENDER_TAIL.register(phase,
            (screen, context, mouseX, mouseY, delta) -> renderer.render(context, mouseX, mouseY, delta));
      LimitedInventoryScreenEvents.MOUSE_CLICKED.register(renderer::mouseClicked);
   }

   private float getScale(int height) {
      if (height <= 300) {
         return 0.72f;
      }
      if (height <= 420) {
         return 0.82f;
      }
      return 0.92f;
   }

   public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
      hitboxes.clear();
      LocalPlayer player = Minecraft.getInstance().player;
      if (player == null) {
         return;
      }
      SREGameWorldComponent gameWorldComponent = SREClient.gameComponent;
      if (gameWorldComponent == null || !gameWorldComponent.isRunning()) {
         return;
      }

      Font font = Minecraft.getInstance().font;
      float scale = getScale(context.guiHeight());
      int maxPanelWidth = Math.min(200, Math.max(105, (int) (context.guiWidth() * 0.27f)));
      int innerMaxPx = Math.max(80, (int) ((maxPanelWidth - 16) / scale));

      // 左上角：爆破对局显示当前角色的三个技能，其余模式仍是职业信息卡片
      SRERole role = gameWorldComponent.getRole(player);
      BreachInventoryCard.Card breach = BreachInventoryCard.current();
      if (breach != null) {
         renderBreachCard(context, font, breach, scale, maxPanelWidth, innerMaxPx);
      } else if (role != null) {
         Component roleName = RoleUtils.getRoleName(role).withStyle(ChatFormatting.BOLD);
         Component roleInfo = IntroMarkup.readable(RoleUtils.getRoleSimpleDescription(role), role);
         Component moreInfo = Component.translatable("info.screen.role.see_more").withStyle(ChatFormatting.GRAY);
         List<FormattedCharSequence> infoLines = font.split(roleInfo, innerMaxPx);

         int maxCardHeight = Math.max(60, (int) (context.guiHeight() * 0.42f));
         int lineStep = Math.max(8, Math.round((font.lineHeight + 2) * scale));
         int titleStep = Math.max(10, Math.round((font.lineHeight + 4) * scale));

         int maxVisibleInfoLines = Math.max(1, (maxCardHeight - 16 - titleStep - lineStep) / lineStep);
         int shownLines = Math.min(infoLines.size(), maxVisibleInfoLines);

         int contentW = Math.round(font.width(roleName) * scale);
         for (int idx = 0; idx < shownLines; idx++) {
            contentW = Math.max(contentW, Math.round(font.width(infoLines.get(idx)) * scale));
         }
         contentW = Math.max(contentW, Math.round(font.width(moreInfo) * scale));

         int padX = 8;
         int padY = 6;
         int cardW = Math.min(maxPanelWidth, contentW + padX * 2 + 4);
         int cardH = padY * 2 + titleStep + 4 + shownLines * lineStep + lineStep;
         int cardX = 8;
         int cardY = 8;
         int accentColor = 0xFF000000 | (role.color() != 0 ? role.color() : SRETheme.BRASS);
         hitboxes.add(new IntroCard(role, cardX, cardY, cardW, cardH));

         renderUnifiedCard(context, cardX, cardY, cardW, cardH, accentColor, cardY + padY + titleStep);

         int textX = cardX + padX + 2;
         int curY = cardY + padY;
         drawScaledText(context, font, roleName, textX, curY, scale, 0xFFFFFFFF);
         curY += titleStep + 4;
         for (int idx = 0; idx < shownLines; idx++) {
            drawScaledText(context, font, infoLines.get(idx), textX, curY, scale, 0xFFD4D0C8);
            curY += lineStep;
         }
         drawScaledText(context, font, moreInfo, textX, curY, scale, 0xFF9A968E);
      }

      // 左下角：修饰符信息卡片（从底向上堆叠）
      WorldModifierComponent worldModifierComponent = WorldModifierComponent.KEY.get(player.level());
      if (worldModifierComponent != null) {
         var modifiers = worldModifierComponent.getDisplayableModifiers(player);
         if (modifiers != null && !modifiers.isEmpty()) {
            int padX = 8;
            int padY = 6;
            int lineStep = Math.max(8, Math.round((font.lineHeight + 2) * scale));
            int titleStep = Math.max(10, Math.round((font.lineHeight + 4) * scale));
            int bottomY = context.guiHeight() - 8;

            for (var modifier : modifiers) {
               Component modName = modifier.getName(false).withStyle(ChatFormatting.BOLD);
               Component modInfo = IntroMarkup.readable(RoleUtils.getModifierSimpleDescription(modifier), modifier);
               List<FormattedCharSequence> infoLines = font.split(modInfo, innerMaxPx);

               int contentW = Math.round(font.width(modName) * scale);
               for (var line : infoLines) {
                  contentW = Math.max(contentW, Math.round(font.width(line) * scale));
               }

               int cardW = Math.min(maxPanelWidth, contentW + padX * 2 + 4);
               int cardH = padY * 2 + titleStep + (infoLines.isEmpty() ? 0 : 4 + infoLines.size() * lineStep);
               int cardX = 8;
               int cardY = bottomY - cardH;
               if (cardY < context.guiHeight() / 2 + 12) {
                  break;
               }
               int accentColor = 0xFF000000 | (modifier.color() != 0 ? modifier.color() : SRETheme.AMBER);
               hitboxes.add(new IntroCard(modifier, cardX, cardY, cardW, cardH));

               renderUnifiedCard(context, cardX, cardY, cardW, cardH, accentColor,
                     infoLines.isEmpty() ? -1 : cardY + padY + titleStep);

               int textX = cardX + padX + 2;
               int curY = cardY + padY;
               drawScaledText(context, font, modName, textX, curY, scale, 0xFFFFFFFF);
               curY += titleStep + 4;
               for (var line : infoLines) {
                  drawScaledText(context, font, line, textX, curY, scale, 0xFFD4D0C8);
                  curY += lineStep;
               }
               bottomY = cardY - 6;
            }
         }
      }
   }

   /** 左键点中职业/修饰符卡片时，打开 U 键职业介绍页并定位到对应条目。 */
   public boolean mouseClicked(LimitedInventoryScreen screen, double mouseX, double mouseY, int button) {
      if (button != 0) {
         return false;
      }
      for (IntroCard card : hitboxes) {
         if (mouseX < card.x() || mouseX >= card.x() + card.w()
               || mouseY < card.y() || mouseY >= card.y() + card.h()) {
            continue;
         }
         if (card.target() instanceof SRERole role) {
            RoleIntroduceScreen.openOn(role, screen);
            return true;
         }
         if (card.target() instanceof SREModifier modifier) {
            RoleIntroduceScreen.openOn(modifier, screen);
            return true;
         }
         return false;
      }
      return false;
   }

   /** 爆破角色卡：按键与技能名在前，说明在后；超出卡片高度时截断并补一行省略号。 */
   private static void renderBreachCard(GuiGraphics context, Font font, BreachInventoryCard.Card card,
         float scale, int maxPanelWidth, int innerMaxPx) {
      int padX = 8;
      int padY = 6;
      int lineStep = Math.max(8, Math.round((font.lineHeight + 2) * scale));
      int titleStep = Math.max(10, Math.round((font.lineHeight + 4) * scale));
      List<FormattedCharSequence> body = new ArrayList<>();
      List<Integer> tints = new ArrayList<>();
      for (BreachInventoryCard.Skill skill : card.skills()) {
         Component head = Component.literal(skill.key() + "  ").withStyle(ChatFormatting.GOLD)
               .append(skill.name().copy().withStyle(ChatFormatting.BOLD))
               .append(Component.translatable("breach.skill.charges", skill.charges()).withStyle(ChatFormatting.GRAY));
         for (FormattedCharSequence line : font.split(head, innerMaxPx)) {
            body.add(line);
            tints.add(0xFFF2E9D8);
         }
         for (FormattedCharSequence line : font.split(skill.hint(), innerMaxPx)) {
            body.add(line);
            tints.add(0xFFD4D0C8);
         }
      }
      // 卡片高度上限与职业卡一致；放不下说明时保留标题与技能名，末尾用省略号收尾。
      int maxCardHeight = Math.max(60, (int) (context.guiHeight() * 0.42f));
      int fit = Math.max(1, (maxCardHeight - padY * 2 - titleStep - 4) / lineStep);
      boolean clipped = body.size() > fit;
      int shown = clipped ? Math.max(0, fit - 1) : body.size();
      int rows = shown + (clipped ? 1 : 0);

      Component title = card.title().copy().withStyle(ChatFormatting.BOLD);
      int contentW = Math.round((font.width(title) + 6 + font.width(card.role())) * scale);
      for (int i = 0; i < shown; i++) {
         contentW = Math.max(contentW, Math.round(font.width(body.get(i)) * scale));
      }
      int cardW = Math.min(maxPanelWidth, Math.max(105, contentW + padX * 2 + 4));
      int cardH = padY * 2 + titleStep + 4 + rows * lineStep;
      int cardX = 8;
      int cardY = 8;
      int accentColor = 0xFF000000 | (card.color() != 0 ? card.color() : SRETheme.BRASS);
      renderUnifiedCard(context, cardX, cardY, cardW, cardH, accentColor, cardY + padY + titleStep);

      int textX = cardX + padX + 2;
      int curY = cardY + padY;
      drawScaledText(context, font, title, textX, curY, scale, 0xFFFFFFFF);
      drawScaledText(context, font, card.role(), textX + Math.round(font.width(title) * scale) + 6, curY, scale,
            0xFF9A968E);
      curY += titleStep + 4;
      for (int i = 0; i < shown; i++) {
         drawScaledText(context, font, body.get(i), textX, curY, scale, tints.get(i));
         curY += lineStep;
      }
      if (clipped) {
         drawScaledText(context, font, Component.literal("..."), textX, curY, scale, 0xFF9A968E);
      }
   }
   private static void renderUnifiedCard(GuiGraphics context, int x, int y, int w, int h, int accentColor,
         int dividerY) {
      UiSurface.card(context, x, y, w, h, SRETheme.withAlpha(SRETheme.SURFACE_TOP, 0xD8), SRETheme.BORDER,
            UiSurface.RADIUS_CARD);
      context.fill(x + 1, y + 3, x + 3, y + h - 3, accentColor);
      if (dividerY > y && dividerY < y + h) {
         context.fill(x + 6, dividerY, x + w - 6, dividerY + 1, SRETheme.ROW_SEPARATOR);
      }
   }

   private static void drawScaledText(GuiGraphics context, Font font, Component text, int x, int y, float scale,
         int color) {
      PoseStack poseStack = context.pose();
      poseStack.pushPose();
      poseStack.translate(x, y, 0);
      poseStack.scale(scale, scale, 1.0F);
      context.drawString(font, text, 0, 0, color, true);
      poseStack.popPose();
   }

   private static void drawScaledText(GuiGraphics context, Font font, FormattedCharSequence line, int x, int y,
         float scale, int color) {
      PoseStack poseStack = context.pose();
      poseStack.pushPose();
      poseStack.translate(x, y, 0);
      poseStack.scale(scale, scale, 1.0F);
      context.drawString(font, line, 0, 0, color, true);
      poseStack.popPose();
   }
}
