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
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.replay.board.ReplayBoardSavedData;
import io.wifi.starrailexpress.api.replay.board.ReplayBoardService;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

public final class ReplayScreenCommand {
    private static final String[] DIRECTIONS = { "north", "south", "east", "west" };

    private ReplayScreenCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("sre:replay_screen")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("create")
                        .then(Commands.argument("id", StringArgumentType.word())
                                .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                        .then(Commands.argument("width", IntegerArgumentType.integer(1, 64))
                                                .then(Commands.argument("height", IntegerArgumentType.integer(1, 32))
                                                        .then(Commands.argument("direction", StringArgumentType.word())
                                                                .suggests((context, builder) -> SharedSuggestionProvider
                                                                        .suggest(DIRECTIONS, builder))
                                                                .executes(ReplayScreenCommand::create)))))))
                .then(Commands.literal("remove")
                        .then(Commands.argument("id", StringArgumentType.word())
                                .executes(ReplayScreenCommand::remove)))
                .then(Commands.literal("list").executes(ReplayScreenCommand::list))
                .then(Commands.literal("set_default")
                        .then(Commands.argument("id", StringArgumentType.word())
                                .executes(ReplayScreenCommand::setDefault)))
                .then(Commands.literal("show")
                        .then(Commands.argument("id", StringArgumentType.word())
                                .executes(ReplayScreenCommand::show)))
                .then(Commands.literal("clear")
                        .executes(ReplayScreenCommand::clearAll)
                        .then(Commands.argument("id", StringArgumentType.word())
                                .executes(ReplayScreenCommand::clearOne))));
    }

    private static int create(CommandContext<CommandSourceStack> context) {
        ServerLevel level = context.getSource().getLevel();
        String id = StringArgumentType.getString(context, "id");
        BlockPos pos = BlockPosArgument.getBlockPos(context, "pos");
        int width = IntegerArgumentType.getInteger(context, "width");
        int height = IntegerArgumentType.getInteger(context, "height");
        Direction direction = parseDirection(StringArgumentType.getString(context, "direction"));
        if (direction == null) {
            context.getSource().sendFailure(Component.literal("Direction must be north, south, east, or west."));
            return 0;
        }
        ReplayBoardService.createScreen(level, id, pos, width, height, direction);
        context.getSource().sendSuccess(() -> Component.literal("Created replay screen '" + id + "'.")
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int remove(CommandContext<CommandSourceStack> context) {
        String id = StringArgumentType.getString(context, "id");
        boolean removed = ReplayBoardService.removeScreen(context.getSource().getLevel(), id);
        if (!removed) {
            context.getSource().sendFailure(Component.literal("Replay screen not found: " + id));
            return 0;
        }
        context.getSource().sendSuccess(() -> Component.literal("Removed replay screen '" + id + "'.")
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int list(CommandContext<CommandSourceStack> context) {
        ReplayBoardSavedData data = ReplayBoardSavedData.get(context.getSource().getLevel());
        if (data.screens().isEmpty()) {
            context.getSource().sendSuccess(() -> Component.literal("No replay screens configured.")
                    .withStyle(ChatFormatting.GRAY), false);
            return 1;
        }
        Component message = Component.literal("Replay screens: ").withStyle(ChatFormatting.GOLD);
        for (ReplayBoardSavedData.ReplayScreenEntry entry : data.screens().values()) {
            boolean isDefault = entry.id().equals(data.defaultScreenId());
            message = message.copy().append(Component.literal("\n- " + entry.id()
                    + " [" + entry.width() + "x" + entry.height() + " "
                    + entry.direction().getSerializedName() + "]"
                    + (isDefault ? " default" : "")).withStyle(isDefault ? ChatFormatting.GREEN : ChatFormatting.WHITE));
        }
        Component result = message;
        context.getSource().sendSuccess(() -> result, false);
        return 1;
    }

    private static int setDefault(CommandContext<CommandSourceStack> context) {
        String id = StringArgumentType.getString(context, "id");
        ReplayBoardSavedData data = ReplayBoardSavedData.get(context.getSource().getLevel());
        if (!data.setDefaultScreen(id)) {
            context.getSource().sendFailure(Component.literal("Replay screen not found: " + id));
            return 0;
        }
        context.getSource().sendSuccess(() -> Component.literal("Default replay screen set to '" + id + "'.")
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int show(CommandContext<CommandSourceStack> context) {
        String id = StringArgumentType.getString(context, "id");
        if (SRE.REPLAY_MANAGER == null || !ReplayBoardService.show(context.getSource().getLevel(), id, SRE.REPLAY_MANAGER)) {
            context.getSource().sendFailure(Component.literal("Unable to show replay on screen: " + id));
            return 0;
        }
        context.getSource().sendSuccess(() -> Component.literal("Showing replay on screen '" + id + "'.")
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int clearOne(CommandContext<CommandSourceStack> context) {
        String id = StringArgumentType.getString(context, "id");
        int count = ReplayBoardService.clearScreen(context.getSource().getLevel(), id);
        context.getSource().sendSuccess(() -> Component.literal("Cleared " + count + " replay display(s) on screen '" + id + "'.")
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int clearAll(CommandContext<CommandSourceStack> context) {
        int count = ReplayBoardService.purgeAllLegacyDisplays(context.getSource().getLevel());
        context.getSource().sendSuccess(() -> Component.literal("Cleared " + count + " replay display entity(s).")
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static Direction parseDirection(String value) {
        Direction direction = Direction.byName(value);
        if (direction == null || direction.getAxis().isVertical()) {
            return null;
        }
        return direction;
    }
}
