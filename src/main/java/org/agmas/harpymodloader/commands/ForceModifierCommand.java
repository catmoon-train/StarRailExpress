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

package org.agmas.harpymodloader.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import io.wifi.starrailexpress.SREConfig;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;

import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.commands.argument.ModifierArgumentType;
import org.agmas.harpymodloader.modifiers.SREModifier;

/**
 * {@code /forceModifier <玩家> <修饰符> [safe|unsafe]}
 *
 * <p>强制修饰符除了「把修饰符塞给玩家」，还必须满足局内的成对 / 绑定逻辑、
 * 修饰符之间的互斥逻辑以及职业与修饰符之间的互斥逻辑，
 * 详见 {@link org.agmas.harpymodloader.modifiers.ForcedModifierPlanner}。
 *
 * <p>{@code safe} / {@code unsafe} 为可选项，缺省为 {@code unsafe}：
 * <ul>
 * <li>{@code unsafe}（默认）：管理员点名要的修饰符一定给到；</li>
 * <li>{@code safe}：若玩家的阵营 / 职业不满足该修饰符的适用条件，或该修饰符声明了绑定职业
 * 而玩家的职业不在其中，该条强制修饰符不生效。</li>
 * </ul>
 */
public class ForceModifierCommand {
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("forceModifier")
                .requires(serverCommandSource -> serverCommandSource
                        .hasPermission(SREConfig.instance().forceModifierRequiredPermission))
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(ForceModifierCommand::query)
                        .then(Commands.literal("clear")
                                .executes(ForceModifierCommand::clear))
                        .then(Commands.argument("modifier", ModifierArgumentType.create())
                                .executes(ForceModifierCommand::execute)
                                .then(Commands.literal("remove")
                                        .executes(ForceModifierCommand::remove))
                                .then(Commands.literal("safe")
                                        .executes(context -> execute(context, true)))
                                .then(Commands.literal("unsafe")
                                        .executes(context -> execute(context, false))))));
    }

    private static int query(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        if (!Harpymodloader.officialVerify) {
            return 1;
        }
        ServerPlayer targetPlayer = EntityArgument.getPlayer(context, "player");
        if (!Harpymodloader.FORCED_MODDED_MODIFIER.containsKey(targetPlayer.getUUID())) {
            context.getSource().sendSuccess(
                    () -> Component.translatable("commands.forcemodifier.query.none", targetPlayer.getName()), false);
            return 0;
        }
        ArrayList<SREModifier> modifiers = new ArrayList<>(
                Harpymodloader.FORCED_MODDED_MODIFIER.get(targetPlayer.getUUID()));
        if (modifiers.isEmpty()) {

            context.getSource().sendSuccess(
                    () -> Component.translatable("commands.forcemodifier.query.none", targetPlayer.getName()), false);
            return 0;
        }

        Component modifierTexts = ComponentUtils.formatList(modifiers,
                modifier -> {
                    Component text = Component.translatable("[%s]", modifier.getName(false))
                            .withStyle(style -> style.withHoverEvent(
                                    new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                            Component.literal(modifier.identifier().toString()))))
                            .withColor(modifier.color);
                    if (Harpymodloader.isForcedModifierSafe(targetPlayer.getUUID(), modifier)) {
                        text = text.copy().append(Component.translatable("commands.forcemodifier.safe_tag")
                                .withStyle(style -> style.withColor(net.minecraft.ChatFormatting.GREEN)));
                    }
                    return text;
                })
                .copy();
        context.getSource().sendSuccess(
                () -> Component.translatable("commands.forcemodifier.query", targetPlayer.getName(), modifierTexts),
                false);
        return 1;
    }

    /** {@code /forceModifier <玩家> <修饰符>}：默认 unsafe 模式。 */
    private static int execute(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        return execute(context, false);
    }

    private static int execute(CommandContext<CommandSourceStack> context, boolean safe) throws CommandSyntaxException {
        if (!Harpymodloader.officialVerify) {
            return 1;
        }
        ServerPlayer targetPlayer = EntityArgument.getPlayer(context, "player");
        SREModifier modifier = ModifierArgumentType.getModifier(context, "modifier");
        Harpymodloader.addToForcedModifiers(modifier, targetPlayer, safe);
        final MutableComponent modifierName = modifier.getName(true).withStyle(style -> style.withHoverEvent(
                new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(modifier.identifier().toString()))));
        context.getSource().sendSuccess(
                () -> Component.translatable(safe ? "commands.forcemodifier.success.safe"
                        : "commands.forcemodifier.success", modifierName, targetPlayer.getName()),
                true);
        return 1;
    }

    private static int remove(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        if (!Harpymodloader.officialVerify) {
            return 1;
        }
        ServerPlayer targetPlayer = EntityArgument.getPlayer(context, "player");
        SREModifier modifier = ModifierArgumentType.getModifier(context, "modifier");

        if (!Harpymodloader.FORCED_MODDED_MODIFIER.containsKey(targetPlayer.getUUID())) {
            context.getSource().sendSuccess(
                    () -> Component.translatable("commands.forcemodifier.query.none", targetPlayer.getName()), false);
            return 0;
        }

        Harpymodloader.removeForcedModifier(modifier, targetPlayer);
        final MutableComponent modifierName = modifier.getName(true).withStyle(style -> style.withHoverEvent(
                new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(modifier.identifier().toString()))));
        context.getSource().sendSuccess(
                () -> Component.translatable("commands.forcemodifier.remove", targetPlayer.getName(), modifierName),
                true);
        return 1;
    }

    private static int clear(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer targetPlayer = EntityArgument.getPlayer(context, "player");
        Harpymodloader.clearForcedModifiers(targetPlayer);

        context.getSource().sendSuccess(
                () -> Component.translatable("commands.forcemodifier.success.clear", targetPlayer.getName()), true);
        return 1;
    }
}
