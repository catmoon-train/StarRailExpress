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

package io.wifi.starrailexpress.client.gui;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMinigameTaskComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.NotNull;
import pro.fazeclan.river.stupid_express.client.modifier.split_personality.SplitPersonalityControlClient;

import java.util.ArrayList;
import java.util.List;

public class StoreRenderer {
    public static MoneyNumberRenderer view = new MoneyNumberRenderer();
    public static float offsetDelta = 0f;

    public static void renderHud(Font renderer, @NotNull LocalPlayer player, @NotNull GuiGraphics context,
            float delta) {
        renderAligned(renderer, player, context, delta, context.guiWidth() - 4, 6, true);
    }

    /** 在指定右边界与顶部 Y 坐标处渲染金币与代币，供卡片内对齐使用。 */
    public static void renderInCard(Font renderer, @NotNull LocalPlayer player, @NotNull GuiGraphics context,
            float delta, int rightEdgeX, int y) {
        renderAligned(renderer, player, context, delta, rightEdgeX, y, false);
    }

    private static void renderAligned(Font renderer, @NotNull LocalPlayer player, @NotNull GuiGraphics context,
            float delta, int rightEdgeX, int y, boolean legacyHudOffset) {
        Player body = SplitPersonalityControlClient.resolveBodyPlayer(player);
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(body.level());
        SRERole role = gameWorldComponent.getRole(body);
        if (role == null) {
            return;
        }
        if (role.canSeeCoin()) {
            int balance = SREPlayerShopComponent.KEY.get(body).balance;
            if (view.getTarget() != balance) {
                offsetDelta = balance > view.getTarget() ? .6f : -.6f;
                view.setTarget(balance);
            }
            int colour = Mth.color(1f, 1f, 1f) | 0xFF000000;
            int iconWidth = renderer.width(ShopEntry.Currency.MONEY.iconText());
            int coinX = legacyHudOffset ? context.guiWidth() - 12 : rightEdgeX - iconWidth;
            context.pose().pushPose();
            context.pose().translate(coinX, y, 0);
            view.render(renderer, context, 0, 0, colour, delta);
            context.pose().popPose();
            offsetDelta = Mth.lerp(delta / 16, offsetDelta, 0f);

            // 小游戏代币（货币）：显示在金币左边同一水平线
            SREPlayerMinigameTaskComponent minigameTask = SREPlayerMinigameTaskComponent.KEY.get(body);
            if (minigameTask != null && minigameTask.getTokens() > 0) {
                Component tokenText = Component.translatable("hud.sre.game_token",
                        ShopEntry.Currency.MINIGAME_TOKEN.amountText(minigameTask.getTokens()));
                int spacing = 8;
                int coinWidth = view.getWidth(renderer);
                int tokenX = coinX - coinWidth - spacing - renderer.width(tokenText) + 8;
                context.drawString(renderer, tokenText, tokenX, y, 0xFFFFD700, false);
            }
        } else {
            // 小游戏代币（货币）：无金币时右对齐显示
            SREPlayerMinigameTaskComponent minigameTask = SREPlayerMinigameTaskComponent.KEY.get(body);
            if (minigameTask != null && minigameTask.getTokens() > 0) {
                Component tokenText = Component.translatable("hud.sre.game_token",
                        ShopEntry.Currency.MINIGAME_TOKEN.amountText(minigameTask.getTokens()));
                int tokenX = rightEdgeX - renderer.width(tokenText);
                context.drawString(renderer, tokenText, tokenX, y, 0xFFFFD700, false);
            }
        }
    }

    public static void tick() {
        view.update();
    }

    public static class MoneyNumberRenderer {
        private final List<ScrollingDigit> digits = new ArrayList<>();
        private float target;

        public void setTarget(float target) {
            this.target = target;
            int length = String.valueOf(target).length();
            while (this.digits.size() < length)
                this.digits.add(new ScrollingDigit(this.digits.isEmpty()));
            for (int i = 0; i < this.digits.size(); i++) {
                if (i == 0) {
                    this.digits.get(i).setTarget((float) (target / Math.pow(10, i)));
                } else {
                    this.digits.get(i).setTarget((int) (target / Math.pow(10, i)));
                }
            }
        }

        public void update() {
            for (ScrollingDigit digit : this.digits)
                digit.update();
        }

        public void render(Font renderer, @NotNull GuiGraphics context, int x, int y, int colour, float delta) {
            context.pose().pushPose();
            context.pose().translate(x, y, 0);
            context.drawString(renderer, ShopEntry.Currency.MONEY.iconText(), 0, 0, colour);
            int offset = -8;
            for (ScrollingDigit digit : this.digits) {
                context.pose().pushPose();
                context.pose().translate(offset, 0, 0);
                digit.render(renderer, context, colour, delta);
                offset -= 8;
                context.pose().popPose();
            }
            context.pose().popPose();
        }

        public float getTarget() {
            return this.target;
        }

        public int getWidth(Font renderer) {
            int iconWidth = renderer.width(ShopEntry.Currency.MONEY.iconText());
            int digitWidth = this.digits.size() * 8;
            return iconWidth + digitWidth;
        }
    }

    public static class ScrollingDigit {
        private final boolean force;
        private float target;
        private float value;
        private float lastValue;

        public ScrollingDigit(boolean force) {
            this.force = force;
        }

        public void update() {
            this.lastValue = this.value;
            this.value = Mth.lerp(0.15f, this.value, this.target);
            if (Math.abs(this.value - this.target) < 0.01f)
                this.value = this.target;
        }

        public void render(@NotNull Font renderer, @NotNull GuiGraphics context, int colour, float delta) {
            // if (Mth.floor(this.lastValue) != Mth.floor(this.value)) {
            //     LocalPlayer player = Minecraft.getInstance().player;
            //     // if (player != null)player.getWorld().playSound(player, player.getX(),
            //     // player.getY(), player.getZ(), TMMSounds.BALANCE_CLICK, SoundCategory.PLAYERS,
            //     // 0.1f, 1 + this.lastValue - this.value, player.getRandom().nextLong());
            // }
            float value = Mth.lerp(delta, this.lastValue, this.value);
            int digit = Mth.floor(value) % 10;
            int digitNext = Mth.floor(value + 1) % 10;
            float offset = value % 1;
            colour &= 0xFFFFFF;
            context.pose().pushPose();
            context.pose().translate(0, -offset * (renderer.lineHeight + 2), 0);
            float alpha = (1.0f - Math.abs(offset)) * 255.0f;
            if (value < 1 && !this.force)
                alpha *= value;
            int baseColour = colour | (int) alpha << 24;
            int nextColour = colour | (int) (Math.abs(offset) * 255.0f) << 24;
            if ((baseColour & -67108864) != 0)
                context.drawString(renderer, String.valueOf(digit), 0, 0, baseColour);
            if ((nextColour & -67108864) != 0)
                context.drawString(renderer, String.valueOf(digitNext), 0, renderer.lineHeight + 2, nextColour);
            context.pose().popPose();
        }

        public void setTarget(float target) {
            this.target = target;
        }
    }
}