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

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.component.InfectedPlayerComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.role.ModRoles;

/**
 * 疫使测试指令
 * 用法: /sre:infected <player> <tick>
 * 使指定玩家进入感染状态
 */
public class InfectedCommand {
    
    public static void register() {
        CommandRegistrationCallback.EVENT.register((commandDispatcher, registryAccess, environment) -> {
            commandDispatcher.register(
                Commands.literal("sre:infected")
                    .requires(source -> source.hasPermission(2)) // 需要管理员权限
                    .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("tick", IntegerArgumentType.integer(0))
                            .executes(InfectedCommand::run)
                        )
                    )
            );
        });
    }
    
    private static int run(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        var source = context.getSource();
        var target = EntityArgument.getPlayer(context, "player");
        int tick = IntegerArgumentType.getInteger(context, "tick");
        
        if (!source.getServer().isRunning()) {
            return 0;
        }
        
        var gameWorld = io.wifi.starrailexpress.cca.SREGameWorldComponent.KEY.get(source.getLevel());
        
        // 检查游戏状态
        if (!gameWorld.gameStatus.equals(io.wifi.starrailexpress.cca.SREGameWorldComponent.GameStatus.ACTIVE)) {
            source.sendFailure(Component.literal(SreI18n.tr("sre.auto.224114b49e0e")));
            return 0;
        }
        
        // 检查玩家是否存活
        if (!io.wifi.starrailexpress.game.GameUtils.isPlayerAliveAndSurvival(target)) {
            source.sendFailure(Component.literal(SreI18n.tr("sre.auto.1ab5f959afd8")));
            return 0;
        }
        
        // 检查是否是疫使自己
        if (gameWorld.isRole(target, ModRoles.INFECTED)) {
            source.sendFailure(Component.literal(SreI18n.tr("sre.auto.2777919e0bf2")));
            return 0;
        }
        
        // 设置感染状态
        InfectedPlayerComponent infectedComponent = ModComponents.INFECTED.get(target);
        if (tick > 0) {
            infectedComponent.infectedTicks = tick;
            infectedComponent.infector = source.getPlayer() != null ? 
                source.getPlayer().getUUID() : target.getUUID();
            infectedComponent.sync_with_all();
            source.sendSuccess(() -> Component.literal(
                String.format(SreI18n.tr("sre.auto.5fbf5f908de4"), target.getName().getString(), tick)), true);
        } else {
            infectedComponent.cure();
            source.sendSuccess(() -> Component.literal(
                SreI18n.tr("sre.auto.3eb576c44436") + target.getName().getString() + SreI18n.tr("sre.auto.72be2af9fd75")), true);
        }
        
        return 1;
    }
}
