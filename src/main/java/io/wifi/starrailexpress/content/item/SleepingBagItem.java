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

package io.wifi.starrailexpress.content.item;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * 睡袋：右键（对着方块或对着空气都可以）直接躺在地上睡觉，使用后冷却 {@link SleepingBagManager#COOLDOWN_TICKS}。
 *
 * <p>躺卧的会话逻辑（原地固定、受击 / 潜行惊醒、地上铺开的睡袋模型、客户端姿态同步）全部在
 * {@link SleepingBagManager} 里；本类只负责右键入口与冷却。睡袋本身不消耗，可重复使用。</p>
 */
public class SleepingBagItem extends Item {

    public SleepingBagItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (stack.getItem() != this) {
            return InteractionResultHolder.pass(stack);
        }
        if (player.getCooldowns().isOnCooldown(this)) {
            // 冷却中：物品栏上的冷却遮罩已经在提示，这里不再额外提示
            return InteractionResultHolder.pass(stack);
        }
        if (level.isClientSide) {
            return InteractionResultHolder.success(stack);
        }
        if (player instanceof ServerPlayer serverPlayer
                && SleepingBagManager.startSleeping(serverPlayer)) {
            player.getCooldowns().addCooldown(this, SleepingBagManager.COOLDOWN_TICKS);
            if (SRE.REPLAY_MANAGER != null) {
                SRE.REPLAY_MANAGER.recordSkillUsed(player.getUUID(),
                        BuiltInRegistries.ITEM.getKey(TMMItems.SLEEPING_BAG));
            }
            return InteractionResultHolder.success(stack);
        }
        return InteractionResultHolder.pass(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.starrailexpress.sleeping_bag",
                SleepingBagManager.SLEEP_DURATION_TICKS / 20).withStyle(net.minecraft.ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.starrailexpress.sleeping_bag.cooldown",
                SleepingBagManager.COOLDOWN_TICKS / 20).withStyle(net.minecraft.ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.starrailexpress.sleeping_bag.wake")
                .withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
    }
}
