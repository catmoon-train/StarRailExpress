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

package io.wifi.starrailexpress.cca.network;
import io.wifi.utils.SreI18n;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.cca.SREPlayerSkinsComponent;
import net.exmo.sre.sync.MysqlPlayerDataStore;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * 皮肤网络同步命令
 * 用于管理和调试皮肤网络同步
 */
public class SkinsNetworkSyncCommand {

    /**
     * 注册命令
     */
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("tmm:skinsync")
                .requires((p) -> p.hasPermission(2))
                .then(Commands.literal("config")
                        .then(Commands.literal("stop").executes((ctx) -> {
                            SkinsNetworkSyncInitializer.isEnabled = false;
                            SREPlayerSkinsComponent.disableGlobalNetworkSync();
                            return 1;
                        }))
                        .then(Commands.argument("host", StringArgumentType.word())
                                .then(Commands.argument("port", IntegerArgumentType.integer(1, 65535))
                                        .then(Commands.argument("database", StringArgumentType.word())
                                                .executes(ctx -> {
                                                    String host = StringArgumentType.getString(ctx, "host");
                                                    int port = IntegerArgumentType.getInteger(ctx, "port");
                                                    String database = StringArgumentType.getString(ctx, "database");
                                                    return configureServer(ctx.getSource(), host, port, database);
                                                })))
                                .executes(ctx -> {
                                    return showCurrentConfig(ctx.getSource());
                                })))
                .then(Commands.literal("sync")
                        .executes(ctx -> {
                            return syncNow(ctx.getSource());
                        }))
                .then(Commands.literal("pull")
                        .executes(ctx -> {
                            return pullNow(ctx.getSource());
                        }))
                .then(Commands.literal("status")
                        .executes(ctx -> {
                            return showStatus(ctx.getSource());
                        }))
                .then(Commands.literal("enable")
                        .executes(ctx -> {
                            return enableSync(ctx.getSource());
                        }))
                .then(Commands.literal("disable")
                        .executes(ctx -> {
                            return disableSync(ctx.getSource());
                        })));
    }

    /**
     * 配置 MySQL 地址
     */
    private static int configureServer(CommandSourceStack source, String host, int port, String database) {
        try {
            SREConfig.instance().mysqlPlayerSyncEnabled = true;
            SREConfig.instance().mysqlSyncHost = host;
            SREConfig.instance().mysqlSyncPort = port;
            SREConfig.instance().mysqlSyncDatabase = database;
            SkinsNetworkSyncInitializer.isEnabled = true;
            SkinsNetworkSyncInitializer.setNetworkServer(host, port, database);
            MysqlPlayerDataStore.initializeFromConfig();
            source.sendSuccess(() -> Component.translatable("sre.auto.7e7be3d52356").append(String.valueOf(host)).append(":").append(String.valueOf(port)).append("/").append(String.valueOf(database)), true);
            return 1;
        } catch (Exception e) {
            source.sendFailure(Component.translatable("sre.auto.92eec7140f0e").append(String.valueOf(e.getMessage())));
            return 0;
        }
    }

    /**
     * 显示当前配置
     */
    private static int showCurrentConfig(CommandSourceStack source) {
        String host = SkinsNetworkSyncInitializer.getNetworkHost();
        int port = SkinsNetworkSyncInitializer.getNetworkPort();
        String database = SkinsNetworkSyncInitializer.getNetworkKey();
        source.sendSuccess(() -> Component.translatable("sre.auto.73a2edb182fe").append(String.valueOf(host)).append(":").append(String.valueOf(port)).append("/").append(String.valueOf(database)), false);
        return 1;
    }

    /**
     * 立即同步
     */
    private static int syncNow(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.translatable("sre.auto.3892311ad36e"));
            return 0;
        }

        try {
            SREPlayerSkinsComponent component = SREPlayerSkinsComponent.KEY.get(player);
            if (component == null) {
                source.sendFailure(Component.translatable("sre.auto.f76337918ecb"));
                return 0;
            }

            if (!component.isNetworkSyncEnabled()) {
                source.sendFailure(Component.translatable("sre.auto.38c051c4cda0"));
                return 0;
            }
            component.syncSkinsToNetwork();
            component.sync();

            source.sendSuccess(() -> Component.translatable("sre.auto.28b03d1e0825"), true);
            return 1;
        } catch (Exception e) {
            source.sendFailure(Component.translatable("sre.auto.76b58dfce256").append(String.valueOf(e.getMessage())));
            return 0;
        }
    }

    /**
     * 立即拉取
     */
    private static int pullNow(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.translatable("sre.auto.3892311ad36e"));
            return 0;
        }

        try {
            SREPlayerSkinsComponent component = SREPlayerSkinsComponent.KEY.get(player);
            if (component == null) {
                source.sendFailure(Component.translatable("sre.auto.f76337918ecb"));
                return 0;
            }

            if (!component.isNetworkSyncEnabled()) {
                source.sendFailure(Component.translatable("sre.auto.38c051c4cda0"));
                return 0;
            }

            component.pullSkinsFromNetwork();
            source.sendSuccess(() -> Component.translatable("sre.auto.0e79f0880c7c"), true);
            return 1;
        } catch (Exception e) {
            source.sendFailure(Component.translatable("sre.auto.965f96199bab").append(String.valueOf(e.getMessage())));
            return 0;
        }
    }

    /**
     * 显示同步状态
     */
    private static int showStatus(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.translatable("sre.auto.3892311ad36e"));
            return 0;
        }

        try {
            SREPlayerSkinsComponent component = SREPlayerSkinsComponent.KEY.get(player);
            if (component == null) {
                source.sendFailure(Component.translatable("sre.auto.f76337918ecb"));
                return 0;
            }

            boolean enabled = component.isNetworkSyncEnabled();
            Component status = enabled ? Component.translatable("sre.auto.8bd741f1435c")
                    : Component.translatable("sre.auto.fc72873699d3");

            String host = SkinsNetworkSyncInitializer.getNetworkHost();
            int port = SkinsNetworkSyncInitializer.getNetworkPort();
                String database = SkinsNetworkSyncInitializer.getNetworkKey();
                Component backend = MysqlPlayerDataStore.isAvailable() ? Component.translatable("sre.auto.9ebe47e5ca6d")
                        : Component.translatable("sre.auto.9e2ead182bbd");

            source.sendSuccess(() -> Component.translatable("sre.auto.0f2404328458").append(status).append("\n").append(Component.translatable("sre.auto.764401cdc2db")).append(backend).append("\n").append(Component.translatable("sre.auto.afe9072bcf6e")).append(String.valueOf(host)).append(":").append(String.valueOf(port)).append("/").append(String.valueOf(database)),
                    false);
            return 1;
        } catch (Exception e) {
            source.sendFailure(Component.translatable("sre.auto.7c21ef8259f7").append(String.valueOf(e.getMessage())));
            return 0;
        }
    }

    /**
     * 启用同步
     */
    private static int enableSync(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.translatable("sre.auto.3892311ad36e"));
            return 0;
        }

        try {
            SREPlayerSkinsComponent component = SREPlayerSkinsComponent.KEY.get(player);
            if (component == null) {
                source.sendFailure(Component.translatable("sre.auto.f76337918ecb"));
                return 0;
            }

            component.initializeNetworkSync(
                    SkinsNetworkSyncInitializer.getNetworkHost(),
                    SkinsNetworkSyncInitializer.getNetworkPort(),
                    SkinsNetworkSyncInitializer.getNetworkKey());
            component.sync();

            source.sendSuccess(() -> Component.translatable("sre.auto.0e4e2064ba0b"), true);
            return 1;
        } catch (Exception e) {
            source.sendFailure(Component.translatable("sre.auto.7e54f211e1ea").append(String.valueOf(e.getMessage())));
            return 0;
        }
    }

    /**
     * 禁用同步
     */
    private static int disableSync(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.translatable("sre.auto.3892311ad36e"));
            return 0;
        }

        try {
            SREPlayerSkinsComponent component = SREPlayerSkinsComponent.KEY.get(player);
            if (component == null) {
                source.sendFailure(Component.translatable("sre.auto.f76337918ecb"));
                return 0;
            }

            component.disableNetworkSync();
            source.sendSuccess(() -> Component.translatable("sre.auto.ffe44a756677"), true);
            return 1;
        } catch (Exception e) {
            source.sendFailure(Component.translatable("sre.auto.4d64fd238f8f").append(String.valueOf(e.getMessage())));
            return 0;
        }
    }
}
