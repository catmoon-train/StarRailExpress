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

package org.agmas.noellesroles.content.item;

import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.init.ModEffects;

import java.util.List;

/**
 * 休止符：任意玩家右键即可使用，使自身半径 5 格内的其他玩家失明并失去透视，持续 10 秒。
 */
public class RestItem extends Item {

    /** 作用半径（格） */
    private static final int RADIUS = 5;
    /** 效果持续时间：10 秒（Minecraft 每秒 20 tick） */
    private static final int DURATION = 10 * 20;

    public RestItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            return InteractionResultHolder.success(stack);
        }

        double radiusSqr = RADIUS * RADIUS;
        for (ServerPlayer target : ((ServerLevel) level).players()) {
            if (target.equals(player)) {
                continue;
            }
            if (!GameUtils.isPlayerAliveAndSurvival(target)) {
                continue;
            }
            if (target.distanceToSqr(player) > radiusSqr) {
                continue;
            }

            target.addEffect(ModEffects.of(ModEffects.NO_INSTINCT, DURATION, 1, false, false, true));
            target.addEffect(ModEffects.of(MobEffects.BLINDNESS, DURATION, 1, false, false, true));
            target.addEffect(ModEffects.of(MobEffects.DARKNESS, DURATION, 1, false, false, true));
            target.displayClientMessage(
                    Component.translatable("skill.noellesroles.mystia.blindness").withStyle(ChatFormatting.RED), true);
        }

        player.displayClientMessage(
                Component.translatable("item.noellesroles.rest.use").withStyle(ChatFormatting.AQUA), true);
        if (!player.isCreative()) {
            stack.shrink(1);
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.noellesroles.rest.tooltip").withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
