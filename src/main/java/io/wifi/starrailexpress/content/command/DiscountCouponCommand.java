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

package io.wifi.starrailexpress.content.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.wifi.starrailexpress.content.item.DiscountCouponItem;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.Collection;
import java.util.List;

/**
 * 折扣券发放指令（OP，权限等级 2）。
 * <ul>
 * <li>{@code /sre:coupon give} —— 给自己一张默认 5 折的折扣券。</li>
 * <li>{@code /sre:coupon give <percent>} —— 给自己一张指定折扣的券；{@code percent} 是购买时需要支付的
 * 价格百分比（1~200），例如 50 = 5 折、95 = 95 折、80 = 8 折、150 = 15 折（溢价券，商店不会自动使用）。</li>
 * <li>{@code /sre:coupon give <percent> <target>} —— 发给指定玩家（可多个）。</li>
 * </ul>
 */
public final class DiscountCouponCommand {
    private DiscountCouponCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("sre:coupon")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("give")
                        .executes(ctx -> give(ctx, DiscountCouponItem.DEFAULT_DISCOUNT, null))
                        .then(Commands.argument("percent", IntegerArgumentType.integer(1, 200))
                                .executes(ctx -> give(ctx, IntegerArgumentType.getInteger(ctx, "percent"), null))
                                .then(Commands.argument("target", EntityArgument.players())
                                        .executes(ctx -> give(ctx, IntegerArgumentType.getInteger(ctx, "percent"),
                                                "target"))))));
    }

    private static int give(CommandContext<CommandSourceStack> ctx, int percent, String targetArg)
            throws CommandSyntaxException {
        Collection<ServerPlayer> targets;
        if (targetArg == null) {
            targets = List.of(ctx.getSource().getPlayerOrException());
        } else {
            targets = EntityArgument.getPlayers(ctx, targetArg);
        }
        ItemStack prototype = DiscountCouponItem.create(percent);
        for (ServerPlayer target : targets) {
            // 每个目标发一张新的券（背包放不下时掉到脚下，避免静默丢失）
            ItemStack stack = prototype.copy();
            if (!target.addItem(stack) && !stack.isEmpty()) {
                target.drop(stack, false);
            }
        }
        String zhe = DiscountCouponItem.formatZhe(percent);
        if (targets.size() == 1) {
            ServerPlayer only = targets.iterator().next();
            ctx.getSource().sendSuccess(() -> Component.translatable("commands.sre.coupon.given",
                    zhe, percent, only.getDisplayName()), true);
        } else {
            ctx.getSource().sendSuccess(() -> Component.translatable("commands.sre.coupon.given_multiple",
                    zhe, percent, targets.size()), true);
        }
        return targets.size();
    }
}
