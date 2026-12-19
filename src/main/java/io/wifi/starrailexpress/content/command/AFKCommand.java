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
import io.wifi.utils.SreI18n;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import io.wifi.starrailexpress.cca.SREPlayerAFKComponent;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public class AFKCommand {

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("tmm:afk").requires(source -> source.hasPermission(2))
            .then(Commands.literal("reset")
                .executes(AFKCommand::resetAFK))
            .then(Commands.literal("status")
                .executes(AFKCommand::checkAFKStatus))
            .then(Commands.literal("setTime")
                .then(Commands.argument("seconds", IntegerArgumentType.integer(0))
                    .executes(AFKCommand::setAFKTime))
                .then(Commands.argument("targets", EntityArgument.players())
                    .then(Commands.argument("seconds", IntegerArgumentType.integer(0))
                        .executes(AFKCommand::setAFKTimeForPlayers)))));
    }

    private static int resetAFK(CommandContext<CommandSourceStack> context) {
        ServerPlayer player = context.getSource().getPlayer();
        if (player == null) {
            context.getSource().sendFailure(Component.translatable("sre.auto.8b015d650a76"));
            return 0;
        }

        SREPlayerAFKComponent afkComponent = SREPlayerAFKComponent.KEY.maybeGet(player).orElse(null);
        if (afkComponent != null) {
            afkComponent.resetAFKTimer();
            context.getSource().sendSuccess(() -> Component.translatable("sre.auto.48dcd6006701"), false);
        } else {
            context.getSource().sendFailure(Component.translatable("sre.auto.136bebbd45e4"));
        }

        return 1;
    }

    private static int checkAFKStatus(CommandContext<CommandSourceStack> context) {
        ServerPlayer player = context.getSource().getPlayer();
        if (player == null) {
            context.getSource().sendFailure(Component.translatable("sre.auto.8b015d650a76"));
            return 0;
        }

        SREPlayerAFKComponent afkComponent = SREPlayerAFKComponent.KEY.maybeGet(player).orElse(null);
        if (afkComponent != null) {
            float afkProgress = afkComponent.getAFKProgress();
            int afkTime = afkComponent.getAFKTime();
            boolean isAFK = afkComponent.isAFK();
            boolean isSleepy = afkComponent.isSleepy();
            boolean isWarning = afkComponent.isWarning();

            context.getSource().sendSuccess(() -> Component.translatable("sre.auto.a7e2b349b210")
                    .append(Component.translatable("sre.auto.b6a55d693aa2", afkProgress * 100))
                    .append(Component.translatable("sre.auto.5c52112cec6a", afkTime, afkTime / 20.0))
                    .append(Component.translatable("sre.auto.dfdb5406670b",
                            isAFK ? Component.translatable("sre.auto.0a60ac8f02cc") : Component.translatable("sre.auto.c9744f45e76d")))
                    .append(Component.translatable("sre.auto.efe927abc051",
                            isSleepy ? Component.translatable("sre.auto.0a60ac8f02cc") : Component.translatable("sre.auto.c9744f45e76d")))
                    .append(Component.translatable("sre.auto.8927da4491cf",
                            isWarning ? Component.translatable("sre.auto.0a60ac8f02cc") : Component.translatable("sre.auto.c9744f45e76d"))),
                    false);
        } else {
            context.getSource().sendFailure(Component.translatable("sre.auto.136bebbd45e4"));
        }

        return 1;
    }

    private static int setAFKTime(CommandContext<CommandSourceStack> context) {
        ServerPlayer player = context.getSource().getPlayer();
        if (player == null) {
            context.getSource().sendFailure(Component.translatable("sre.auto.8b015d650a76"));
            return 0;
        }

        int seconds = IntegerArgumentType.getInteger(context, "seconds");
        int ticks = seconds * 20; // 转换为游戏刻度

        SREPlayerAFKComponent afkComponent = SREPlayerAFKComponent.KEY.maybeGet(player).orElse(null);
        if (afkComponent != null) {
            afkComponent.setAFKTime(ticks);
            context.getSource().sendSuccess(() -> Component.translatable("sre.auto.4fd0cf2a19b4").append(String.valueOf(seconds)).append(Component.translatable("sre.auto.45f6bd051c8e")).append(String.valueOf(ticks)).append(" ticks)"), false);
        } else {
            context.getSource().sendFailure(Component.translatable("sre.auto.136bebbd45e4"));
        }

        return 1;
    }

    private static int setAFKTimeForPlayers(CommandContext<CommandSourceStack> context) {
        try {
            var targets = EntityArgument.getPlayers(context, "targets");
            int seconds = IntegerArgumentType.getInteger(context, "seconds");
            int ticks = seconds * 20; // 转换为游戏刻度

            for (ServerPlayer target : targets) {
                SREPlayerAFKComponent afkComponent = SREPlayerAFKComponent.KEY.maybeGet(target).orElse(null);
                if (afkComponent != null) {
                    afkComponent.setAFKTime(ticks);
                }
            }

            if (targets.size() == 1) {
                context.getSource().sendSuccess(() -> Component.translatable("sre.auto.17320611bfdd").append(String.valueOf(targets.iterator().next().getName().getString())).append(Component.translatable("sre.auto.030289c54c23")).append(String.valueOf(seconds)).append(Component.translatable("sre.auto.45f6bd051c8e")).append(String.valueOf(ticks)).append(" ticks)"), false);
            } else {
                context.getSource().sendSuccess(() -> Component.translatable("sre.auto.17320611bfdd").append(String.valueOf(targets.size())).append(Component.translatable("sre.auto.8dacc5095e30")).append(String.valueOf(seconds)).append(Component.translatable("sre.auto.45f6bd051c8e")).append(String.valueOf(ticks)).append(" ticks)"), false);
            }
        } catch (Exception e) {
            context.getSource().sendFailure(Component.translatable("sre.auto.cd739f148aaa").append(String.valueOf(e.getMessage())));
        }

        return 1;
    }
}