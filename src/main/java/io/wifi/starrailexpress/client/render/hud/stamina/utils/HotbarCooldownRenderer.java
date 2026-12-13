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

package io.wifi.starrailexpress.client.render.hud.stamina.utils;

import io.wifi.starrailexpress.event.client.ClientGameplayEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;

/**
 * 在快捷栏上方显示物品冷却时间
 * &lt;10s 显示1位小数，&gt;=10s 不显示小数
 *
 * <p>
 * 冷却数据只认原版 {@link ItemCooldowns}：自定义列车物品的冷却也已经统一写进原版冷却，
 * 这里不存在第二份冷却状态。
 */
public class HotbarCooldownRenderer {

    /**
     * 主手冷却
     */
    private static float lastCooldown = 0f;
    private static boolean playedCooldownSound = false;
    private static ItemStack lastMainHandStack = ItemStack.EMPTY; // 用于跟踪上一次的主手物品

    private static final int SLOT_WIDTH = 20; // 每个快捷栏槽位宽度

    /** 本帧是否会画出主手冷却百分比（排版据此多留一行）。 */
    public static boolean isMainHandCooldownTextVisible() {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft == null ? null : minecraft.player;
        if (player == null) {
            return false;
        }
        return player.getCooldowns().getCooldownPercent(cooldownKeyOf(player.getMainHandItem()), 0f) > 0;
    }

    /** 快捷栏各槽位冷却秒数：固定画在快捷栏正上方，属于最下面一行，不参与竖列排版。 */
    public static void render(GuiGraphics context, float delta) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) return;

        Font font = mc.font;
        ItemCooldowns cooldowns = player.getCooldowns();

        int screenWidth = context.guiWidth();
        int screenHeight = context.guiHeight();

        // 快捷栏中心 X 坐标，槽位从 -4 到 +4
        int centerX = screenWidth / 2;
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.isEmpty()) continue;

            // 原版冷却（自定义列车物品的冷却条目也在原版表里，只是键是它专属的那一把）
            int remainingTicks = 0;
            Item item = cooldownKeyOf(stack);
            if (cooldowns.isOnCooldown(item)) {
                ItemCooldowns.CooldownInstance instance = cooldowns.cooldowns.get(item);
                if (instance != null) {
                    remainingTicks = instance.endTime - cooldowns.tickCount;
                }
            }
            if (remainingTicks <= 0) continue;

            String cooldownText = formatSeconds(remainingTicks);

            // 该槽位中心 X
            int slotCenterX = centerX + (slot - 4) * SLOT_WIDTH;
            // 快捷栏槽位顶部约在 screenHeight - 22，文字放在槽位上方
            int textY = screenHeight - 32;

            // 文字宽度用于居中
            int textWidth = font.width(cooldownText);
            int textX = slotCenterX - textWidth / 2;

            context.pose().pushPose();
            context.pose().translate(0, 0, 200);

            // 阴影
            context.drawString(font, cooldownText, textX + 1, textY + 1, 0x80000000, false);
            // 主文字（金色）
            context.drawString(font, cooldownText, textX, textY, 0xFFFFD700, false);

            context.pose().popPose();
        }
    }

    /**
     * 渲染主手物品冷却提示
     */
    public static void renderMainHandCooldown(GuiGraphics context, LocalPlayer player, float delta) {
        ItemStack mainHandStack = player.getMainHandItem();
        ItemCooldowns cooldowns = player.getCooldowns();
        float cooldown = cooldowns.getCooldownPercent(cooldownKeyOf(mainHandStack), delta);

        // 外部玩法可抑制本次冷却结束音效（自带音效的物品不要再叠一层）
        if (ClientGameplayEvents.SUPPRESS_COOLDOWN_END_SOUND.invoker()
                .suppress(player, mainHandStack, lastMainHandStack)) {
            playedCooldownSound = true;
        }

        // 检查是否是同一个物品且冷却刚刚结束
        if (lastCooldown > 0 && cooldown == 0 && !playedCooldownSound
                && ItemStack.isSameItemSameComponents(lastMainHandStack, mainHandStack)) {
            // 播放冷却结束音效
            Minecraft.getInstance().getSoundManager().play(
                    SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.7f, 1.0f));
            playedCooldownSound = true;
        } else if (cooldown > 0 || !ItemStack.isSameItemSameComponents(lastMainHandStack, mainHandStack)) {
            // 如果物品已切换，则重置冷却音效标志
            if (!ItemStack.isSameItemSameComponents(lastMainHandStack, mainHandStack)) {
                // 如果切换到刀，则播放切刀音效
                // if (mainHandStack.getItem() instanceof KnifeItem
                //         && !(lastMainHandStack.getItem() instanceof KnifeItem)) {
                //     Minecraft.getInstance().getSoundManager().play(
                //             SimpleSoundInstance.forUI(SoundEvents.IRON_GOLEM_REPAIR, 0.4f, 2.1f));
                // }
                playedCooldownSound = false;
            }
            // 如果物品仍在冷却中，重置音效标志
            if (cooldown > 0) {
                playedCooldownSound = false;
            }
        }

        // 更新上一次冷却值和物品
        lastCooldown = cooldown;
        lastMainHandStack = mainHandStack.copy();

        // 如果物品在冷却中，显示冷却百分比
        if (cooldown > 0) {
            int screenWidth = context.guiWidth();

            // 在屏幕中心，排在状态条竖列之下、快捷栏冷却秒数之上，避免和体力 / 污染值条叠字
            int x = screenWidth / 2;
            int y = io.wifi.starrailexpress.client.hud.TrainBottomHudLayout.mainHandCooldownTextY(context);

            String cooldownText = String.format("%d%%", (int) (cooldown * 100));

            // 根据冷却百分比改变颜色：红色->橙色->绿色
            int textColor;
            if (cooldown > 0.7f) {
                textColor = 0xFFFF0000; // 红色
            } else if (cooldown > 0.3f) {
                textColor = 0xFFFFA500; // 橙色
            } else {
                textColor = 0xFF00FF00; // 绿色
            }

            // 绘制冷却文字
            context.drawCenteredString(
                    Minecraft.getInstance().font,
                    cooldownText,
                    x,
                    y,
                    textColor);

        }
    }

    // ==================== 冷却键 ====================

    /**
     * 这件物品在原版 {@link ItemCooldowns} 里的冷却键。
     *
     * <p>
     * 自定义列车物品全都共用同一个注册物品，若直接用 {@code stack.getItem()} 当键，
     * A 枪的冷却会把 B 刀、绷带、手铐一起顶掉。所以它们各自有一把专属的键
     * （见 {@code CustomItemCooldownKeys}），冷却条目本身仍然写在原版那张表里。
     */
    private static Item cooldownKeyOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return net.minecraft.world.item.Items.AIR;
        }
        Item key = io.wifi.starrailexpress.customitem.CustomItemCooldownKeys.keyFor(stack);
        return key != null ? key : stack.getItem();
    }

    /** 冷却秒数文本：<10s 一位小数，否则取整。 */
    private static String formatSeconds(int remainingTicks) {
        float remainingSeconds = remainingTicks / 20.0f;
        return remainingSeconds < 10.0f ? String.format("%.1f", remainingSeconds)
                : String.format("%.0f", remainingSeconds);
    }
}
