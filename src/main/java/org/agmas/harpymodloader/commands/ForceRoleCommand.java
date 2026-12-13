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
import io.wifi.starrailexpress.api.SRERole;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.commands.argument.RoleArgumentType;

/**
 * {@code /forceRole <玩家> <职业> [safe|unsafe]}
 *
 * <p>强制职业不只是「把职业塞给玩家」，它必须和池子里自然抽出来的职业一样满足
 * 绑定生成、互斥生成与占用位置等规则，详见 {@link org.agmas.harpymodloader.modded_murder.ForcedRolePlanner}。
 *
 * <p>{@code safe} / {@code unsafe} 为可选项，缺省为 {@code unsafe}：
 * <ul>
 * <li>{@code unsafe}（默认）：管理员点名要的职业一定出现，不做前置校验；</li>
 * <li>{@code safe}：若本局地图不满足该职业的生成条件，或该职业是领袖而场上没有可被招募的中立，
 * 则该强制职业不生效（玩家按正常流程分配），且不会在职业池里留下空缺。</li>
 * </ul>
 */
public class ForceRoleCommand {
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("forceRole")
                .requires(serverCommandSource -> serverCommandSource.hasPermission(SREConfig.instance().forceRoleRequiredPermission))
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(ForceRoleCommand::query)
                        .then(Commands.literal("clear").executes(ForceRoleCommand::clear))
                        .then(Commands.argument("role", RoleArgumentType.create())
                                .executes(ForceRoleCommand::execute)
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
        if (!Harpymodloader.FORCED_MODDED_ROLE.containsKey(targetPlayer.getUUID())) {
            context.getSource().sendSuccess(() -> Component.translatable("commands.forcerole.query.none", targetPlayer.getName()), false);
            return 0;
        }
        SRERole role = Harpymodloader.FORCED_MODDED_ROLE.get(targetPlayer.getUUID());
        Component roleText = Harpymodloader.getRoleName(role).withColor(role.color()).withStyle(style ->
                style.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(role.identifier().toString())))
        );
        boolean safe = Harpymodloader.isForcedRoleSafe(targetPlayer.getUUID());
        context.getSource().sendSuccess(() -> Component.translatable(
                safe ? "commands.forcerole.query.safe" : "commands.forcerole.query",
                targetPlayer.getName(), roleText), false);
        return 1;
    }

    /** {@code /forceRole <玩家> <职业>}：默认 unsafe 模式。 */
    private static int execute(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        return execute(context, false);
    }

    private static int execute(CommandContext<CommandSourceStack> context, boolean safe) throws CommandSyntaxException {
        ServerPlayer targetPlayer = EntityArgument.getPlayer(context, "player");
        SRERole role = RoleArgumentType.getRole(context, "role");
        Harpymodloader.addToForcedRoles(role, targetPlayer, safe);
        final MutableComponent roleText = Harpymodloader.getRoleName(role).withColor(role.color()).withStyle(style ->
                style.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(role.identifier().toString()))));
        context.getSource().sendSuccess(() -> Component.translatable(
                safe ? "commands.forcerole.success.safe" : "commands.forcerole.success",
                roleText, targetPlayer.getName()), true);
        return 1;
    }

    private static int clear(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer targetPlayer = EntityArgument.getPlayer(context, "player");
        Harpymodloader.clearForcedRoles(targetPlayer);

        context.getSource().sendSuccess(() -> Component.translatable("commands.forcerole.success.clear", targetPlayer.getName()), true);
        return 1;
    }
}
