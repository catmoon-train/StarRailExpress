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

package org.agmas.noellesroles.commands;
import io.wifi.utils.SreI18n;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import io.wifi.starrailexpress.cca.DynamicShopComponent;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;

import java.util.Collection;

/**
 * 动态商店指令 / Dynamic shop command.
 *
 * <p>用于在运行时为玩家设置局内商店商品的动态价格（折扣 / 固定减价 / 乘数），底层写入每位玩家的
 * {@link DynamicShopComponent}。 / Configures the dynamic price (percentage discount / flat reduction /
 * multiplier) of in-game shop items per player at runtime, backed by each player's
 * {@link DynamicShopComponent}.
 *
 * <pre>
 * /dynamicshop discount   &lt;players&gt; &lt;item&gt; &lt;percent 0-100&gt;
 * /dynamicshop flat       &lt;players&gt; &lt;item&gt; &lt;amount&gt;
 * /dynamicshop multiplier &lt;players&gt; &lt;item&gt; &lt;multiplier&gt;
 * /dynamicshop clear      &lt;players&gt; &lt;item&gt;
 * /dynamicshop clearall   &lt;players&gt;
 * /dynamicshop query      &lt;players&gt; &lt;item&gt;
 * </pre>
 */
public final class DynamicShopCommand {
    private DynamicShopCommand() {
    }

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("dynamicshop")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("discount")
                                .then(Commands.argument("players", EntityArgument.players())
                                        .then(Commands.argument("item", ItemArgument.item(registryAccess))
                                                .then(Commands.argument("percent", IntegerArgumentType.integer(0, 100))
                                                        .executes(DynamicShopCommand::executeDiscount)))))
                        .then(Commands.literal("flat")
                                .then(Commands.argument("players", EntityArgument.players())
                                        .then(Commands.argument("item", ItemArgument.item(registryAccess))
                                                .then(Commands.argument("amount", IntegerArgumentType.integer(0))
                                                        .executes(DynamicShopCommand::executeFlat)))))
                        .then(Commands.literal("multiplier")
                                .then(Commands.argument("players", EntityArgument.players())
                                        .then(Commands.argument("item", ItemArgument.item(registryAccess))
                                                .then(Commands.argument("multiplier", DoubleArgumentType.doubleArg(0.0))
                                                        .executes(DynamicShopCommand::executeMultiplier)))))
                        .then(Commands.literal("clear")
                                .then(Commands.argument("players", EntityArgument.players())
                                        .then(Commands.argument("item", ItemArgument.item(registryAccess))
                                                .executes(DynamicShopCommand::executeClear))))
                        .then(Commands.literal("clearall")
                                .then(Commands.argument("players", EntityArgument.players())
                                        .executes(DynamicShopCommand::executeClearAll)))
                        .then(Commands.literal("query")
                                .then(Commands.argument("players", EntityArgument.players())
                                        .then(Commands.argument("item", ItemArgument.item(registryAccess))
                                                .executes(DynamicShopCommand::executeQuery))))));
    }

    private static ResourceLocation getItemId(CommandContext<CommandSourceStack> context)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        Item item = ItemArgument.getItem(context, "item").getItem();
        return BuiltInRegistries.ITEM.getKey(item);
    }

    private static int executeDiscount(CommandContext<CommandSourceStack> context)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        Collection<ServerPlayer> players = EntityArgument.getPlayers(context, "players");
        ResourceLocation itemId = getItemId(context);
        int percent = IntegerArgumentType.getInteger(context, "percent");
        for (ServerPlayer player : players) {
            DynamicShopComponent.KEY.get(player).setPercentDiscount(itemId.toString(), percent);
        }
        context.getSource().sendSuccess(() -> Component.translatable("sre.auto.17320611bfdd").append(String.valueOf(players.size())).append(Component.translatable("sre.auto.fc782cf73e44")).append(String.valueOf(itemId)).append(Component.translatable("sre.auto.e57f9a954c99")).append(String.valueOf(percent)).append("%")
                .withStyle(ChatFormatting.GREEN), true);
        return players.size();
    }

    private static int executeFlat(CommandContext<CommandSourceStack> context)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        Collection<ServerPlayer> players = EntityArgument.getPlayers(context, "players");
        ResourceLocation itemId = getItemId(context);
        int amount = IntegerArgumentType.getInteger(context, "amount");
        for (ServerPlayer player : players) {
            DynamicShopComponent.KEY.get(player).setFlatReduction(itemId.toString(), amount);
        }
        context.getSource().sendSuccess(() -> Component.translatable("sre.auto.17320611bfdd").append(String.valueOf(players.size())).append(Component.translatable("sre.auto.fc782cf73e44")).append(String.valueOf(itemId)).append(Component.translatable("sre.auto.95f864dc2564")).append(String.valueOf(amount))
                .withStyle(ChatFormatting.GREEN), true);
        return players.size();
    }

    private static int executeMultiplier(CommandContext<CommandSourceStack> context)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        Collection<ServerPlayer> players = EntityArgument.getPlayers(context, "players");
        ResourceLocation itemId = getItemId(context);
        double multiplier = DoubleArgumentType.getDouble(context, "multiplier");
        for (ServerPlayer player : players) {
            DynamicShopComponent.KEY.get(player).setMultiplier(itemId.toString(), multiplier);
        }
        context.getSource().sendSuccess(() -> Component.translatable("sre.auto.17320611bfdd").append(String.valueOf(players.size())).append(Component.translatable("sre.auto.fc782cf73e44")).append(String.valueOf(itemId)).append(Component.translatable("sre.auto.aa8e49593e57")).append(String.valueOf(multiplier))
                .withStyle(ChatFormatting.GREEN), true);
        return players.size();
    }

    private static int executeClear(CommandContext<CommandSourceStack> context)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        Collection<ServerPlayer> players = EntityArgument.getPlayers(context, "players");
        ResourceLocation itemId = getItemId(context);
        for (ServerPlayer player : players) {
            DynamicShopComponent.KEY.get(player).clearModifier(itemId.toString());
        }
        context.getSource().sendSuccess(() -> Component.translatable("sre.auto.77f774702a34").append(String.valueOf(players.size())).append(Component.translatable("sre.auto.649e872fccdd")).append(String.valueOf(itemId)).append(Component.translatable("sre.auto.e1e0834bc912"))
                .withStyle(ChatFormatting.YELLOW), true);
        return players.size();
    }

    private static int executeClearAll(CommandContext<CommandSourceStack> context)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        Collection<ServerPlayer> players = EntityArgument.getPlayers(context, "players");
        for (ServerPlayer player : players) {
            DynamicShopComponent.KEY.get(player).clearAllModifiers();
        }
        context.getSource().sendSuccess(() -> Component.translatable("sre.auto.77f774702a34").append(String.valueOf(players.size())).append(Component.translatable("sre.auto.fe67b70f8860"))
                .withStyle(ChatFormatting.YELLOW), true);
        return players.size();
    }

    private static int executeQuery(CommandContext<CommandSourceStack> context)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        Collection<ServerPlayer> players = EntityArgument.getPlayers(context, "players");
        ResourceLocation itemId = getItemId(context);
        for (ServerPlayer player : players) {
            DynamicShopComponent component = DynamicShopComponent.KEY.get(player);
            boolean hasModifier = component.hasModifier(itemId.toString());
            int sample = component.effectivePrice(itemId.toString(), 100);
            int purchases = component.getPurchaseCount(itemId.toString());
            context.getSource().sendSuccess(() -> Component.literal(player.getName().getString() + " · " + itemId)
                    .append(Component.translatable("sre.auto.26b926aa140a"))
                    .append(hasModifier ? Component.translatable("sre.auto.cc4ad2fd27e2")
                            : Component.translatable("sre.auto.d81bb206a889"))
                    .append(Component.translatable("sre.auto.fb8ae96f654c"))
                    .append(String.valueOf(sample))
                    .append(Component.translatable("sre.auto.9fc8510fd0fd"))
                    .append(String.valueOf(purchases))
                    .withStyle(ChatFormatting.AQUA), false);
        }
        return players.size();
    }
}
