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
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.wifi.starrailexpress.game.data.WaypointManager;
import io.wifi.starrailexpress.game.data.WaypointVisibilityManager;
import io.wifi.starrailexpress.network.PacketTracker;
import io.wifi.starrailexpress.network.packet.SyncSpecificWaypointVisibilityPacket;
import io.wifi.starrailexpress.network.packet.SyncWaypointVisibilityPacket;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collection;

public class ToggleWaypointsCommand {
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("tmm:togglewaypoints")
            .requires(source -> source.hasPermission(2)) // 需要OP权限
            .executes(context -> toggleWaypoints(context, null, null, null, null)) // 默认为切换操作，对所有玩家
            .then(Commands.argument("target", EntityArgument.players())
                .executes(context -> toggleWaypoints(context, EntityArgument.getPlayers(context, "target"), null, null, null))
                .then(Commands.argument("visible", BoolArgumentType.bool())
                    .executes(context -> toggleWaypoints(context, EntityArgument.getPlayers(context, "target"), 
                                                       BoolArgumentType.getBool(context, "visible"), null, null))
                    .then(Commands.argument("path", StringArgumentType.string())
                        .suggests((context, builder) -> {
                            WaypointManager manager = WaypointManager.get(context.getSource().getServer());
                            return SharedSuggestionProvider.suggest(manager.getAllPaths().stream().map(String::valueOf), builder);
                        })
                        .then(Commands.argument("name", StringArgumentType.string())
                            .suggests((context, builder) -> {
                                String path = StringArgumentType.getString(context, "path");
                                WaypointManager manager = WaypointManager.get(context.getSource().getServer());
                                return SharedSuggestionProvider.suggest(manager.getWaypointsByPath(path).stream().map(wp -> wp.getName()), builder);
                            })
                            .executes(context -> toggleWaypoints(context, EntityArgument.getPlayers(context, "target"), 
                                                               BoolArgumentType.getBool(context, "visible"), 
                                                               StringArgumentType.getString(context, "path"),
                                                               StringArgumentType.getString(context, "name")))
                        )
                    )
                )
            )
            .then(Commands.argument("visible", BoolArgumentType.bool())
                .executes(context -> toggleWaypoints(context, null, BoolArgumentType.getBool(context, "visible"), null, null))
                .then(Commands.argument("target", EntityArgument.players())
                    .executes(context -> toggleWaypoints(context, EntityArgument.getPlayers(context, "target"), 
                                                       BoolArgumentType.getBool(context, "visible"), null, null))
                    .then(Commands.argument("path", StringArgumentType.string())
                        .suggests((context, builder) -> {
                            WaypointManager manager = WaypointManager.get(context.getSource().getServer());
                            return SharedSuggestionProvider.suggest(manager.getAllPaths().stream().map(String::valueOf), builder);
                        })
                        .then(Commands.argument("name", StringArgumentType.string())
                            .suggests((context, builder) -> {
                                String path = StringArgumentType.getString(context, "path");
                                WaypointManager manager = WaypointManager.get(context.getSource().getServer());
                                return SharedSuggestionProvider.suggest(manager.getWaypointsByPath(path).stream().map(wp -> wp.getName()), builder);
                            })
                            .executes(context -> toggleWaypoints(context, EntityArgument.getPlayers(context, "target"), 
                                                               BoolArgumentType.getBool(context, "visible"), 
                                                               StringArgumentType.getString(context, "path"),
                                                               StringArgumentType.getString(context, "name")))
                        )
                    )
                )
                .then(Commands.argument("path", StringArgumentType.string())
                    .suggests((context, builder) -> {
                        WaypointManager manager = WaypointManager.get(context.getSource().getServer());
                        return SharedSuggestionProvider.suggest(manager.getAllPaths().stream().map(String::valueOf), builder);
                    })
                    .then(Commands.argument("name", StringArgumentType.string())
                        .suggests((context, builder) -> {
                            String path = StringArgumentType.getString(context, "path");
                            WaypointManager manager = WaypointManager.get(context.getSource().getServer());
                            return SharedSuggestionProvider.suggest(manager.getWaypointsByPath(path).stream().map(wp -> wp.getName()), builder);
                        })
                        .executes(context -> toggleWaypoints(context, null, 
                                                           BoolArgumentType.getBool(context, "visible"), 
                                                           StringArgumentType.getString(context, "path"),
                                                           StringArgumentType.getString(context, "name")))
                    )
                )
            )
            .then(Commands.argument("path", StringArgumentType.string())
                .suggests((context, builder) -> {
                    WaypointManager manager = WaypointManager.get(context.getSource().getServer());
                    return SharedSuggestionProvider.suggest(manager.getAllPaths().stream().map(String::valueOf), builder);
                })
                .then(Commands.argument("name", StringArgumentType.string())
                    .suggests((context, builder) -> {
                        String path = StringArgumentType.getString(context, "path");
                        WaypointManager manager = WaypointManager.get(context.getSource().getServer());
                        return SharedSuggestionProvider.suggest(manager.getWaypointsByPath(path).stream().map(wp -> wp.getName()), builder);
                    })
                    .executes(context -> toggleWaypoints(context, null, null, 
                                                       StringArgumentType.getString(context, "path"),
                                                       StringArgumentType.getString(context, "name")))
                )
            )
        );
    }

    private static int toggleWaypoints(CommandContext<CommandSourceStack> context, Collection<ServerPlayer> targets, Boolean visibilityState, String path, String name) throws CommandSyntaxException {
        // CommandSourceStack source = context.getSource();
        
        if (path != null && name != null) {
            // 操作特定路径点
            return toggleSpecificWaypoint(context, targets, visibilityState, path, name);
        } else {
            // 操作所有路径点
            return toggleAllWaypoints(context, targets, visibilityState);
        }
    }

    private static int toggleSpecificWaypoint(CommandContext<CommandSourceStack> context, Collection<ServerPlayer> targets, Boolean visibilityState, String path, String name) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        
        // 确定要发送的目标玩家
        Collection<ServerPlayer> playersToSendTo;
        if (targets != null && !targets.isEmpty()) {
            playersToSendTo = targets;
        } else {
            // 如果没有指定目标，则发送给所有玩家
            playersToSendTo = source.getServer().getPlayerList().getPlayers();
        }
        
        boolean newVisibilityState;
        if (visibilityState != null) {
            // 如果提供了明确的可见性状态，则使用该状态
            newVisibilityState = visibilityState;
        } else {
            // 否则默认显示特定路径点
            newVisibilityState = true;
        }
        
        // 发送特定路径点的网络包到指定玩家
        for (ServerPlayer player : playersToSendTo) {
            PacketTracker.sendToClient(player, new SyncSpecificWaypointVisibilityPacket(newVisibilityState, path, name));
        }
        
        // 发送反馈消息
        Component targetDesc = targets != null ? Component.translatable("sre.auto.5f1a27620dff")
                : Component.translatable("sre.auto.be496820fe97");
        Component visibilityDesc = newVisibilityState ? Component.translatable("sre.auto.4d775d4cd79e")
                : Component.translatable("sre.auto.dce5379cb978");
        
        source.sendSuccess(() -> Component.translatable("sre.auto.79d255946e1d").append(String.valueOf(path)).append("/").append(String.valueOf(name)).append(Component.translatable("sre.auto.e5b784185941")).append(visibilityDesc).append(Component.translatable("sre.auto.97cf4040c4ef")).append(targetDesc), false);
        
        // 如果不是对所有玩家执行，也要通知执行者
        if (targets != null) {
            for (ServerPlayer player : targets) {
                if (player != source.getEntity()) {
                    player.sendSystemMessage(Component.translatable("sre.auto.50498ea096d2").append(String.valueOf(path)).append("/").append(String.valueOf(name)).append(Component.translatable("sre.auto.f3d3595eff6e")).append(visibilityDesc));
                }
            }
        }
        
        return 1;
    }

    private static int toggleAllWaypoints(CommandContext<CommandSourceStack> context, Collection<ServerPlayer> targets, Boolean visibilityState) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        
        // 获取可见性管理器
        WaypointVisibilityManager visibilityManager = WaypointVisibilityManager.get(source.getServer());
        
        boolean newVisibilityState;
        if (visibilityState != null) {
            // 如果提供了明确的可见性状态，则使用该状态
            newVisibilityState = visibilityState;
            visibilityManager.setWaypointsVisibility(newVisibilityState);
        } else {
            // 否则切换当前状态
            visibilityManager.toggleWaypointsVisibility();
            newVisibilityState = visibilityManager.getWaypointsVisibility();
        }
        
        // 确定要发送的目标玩家
        Collection<ServerPlayer> playersToSendTo;
        if (targets != null && !targets.isEmpty()) {
            playersToSendTo = targets;
        } else {
            // 如果没有指定目标，则发送给所有玩家
            playersToSendTo = source.getServer().getPlayerList().getPlayers();
        }
        
        // 发送网络包到指定玩家
        for (ServerPlayer player : playersToSendTo) {
            PacketTracker.sendToClient(player, new SyncWaypointVisibilityPacket(newVisibilityState));
        }
        
        // 发送反馈消息
        Component targetDesc = targets != null ? Component.translatable("sre.auto.5f1a27620dff")
                : Component.translatable("sre.auto.be496820fe97");
        Component visibilityDesc = newVisibilityState ? Component.translatable("sre.auto.4d775d4cd79e")
                : Component.translatable("sre.auto.dce5379cb978");
        
        source.sendSuccess(() -> Component.translatable("sre.auto.b3185ce01a19").append(visibilityDesc).append(Component.translatable("sre.auto.97cf4040c4ef")).append(targetDesc), false);
        
        // 如果不是对所有玩家执行，也要通知执行者
        if (targets != null) {
            for (ServerPlayer player : targets) {
                if (player != source.getEntity()) {
                    player.sendSystemMessage(Component.translatable("sre.auto.e880c870e076").append(visibilityDesc));
                }
            }
        }
        
        return 1;
    }
}