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
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.wifi.ConfigCompact.network.RoleEnableInfoPacket;
import io.wifi.ConfigCompact.ui.RoleManageConfigUI;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.SREDisableManager;
import org.agmas.harpymodloader.commands.argument.ModifierArgumentType;
import org.agmas.harpymodloader.commands.argument.RoleArgumentType;
import org.agmas.harpymodloader.config.HarpyModLoaderConfig;
import org.agmas.harpymodloader.modifiers.HMLModifiers;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import io.wifi.starrailexpress.game.RoundOverrides;

public class ListRolesCommand {
    public static String roleDetailsCommandRoot = "roleDetails";

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("manageRolesUI")
                .requires(source -> source.hasPermission(SREConfig.instance().modifyEnableStatusRequiredPermission))
                .executes((ListRolesCommand::executeManage))
                .then(Commands.literal("silent").executes(ListRolesCommand::executeManageSilent)));
        dispatcher.register(Commands.literal(roleDetailsCommandRoot)
                .then(Commands.literal("role")
                        .then(Commands.argument("role", RoleArgumentType.create())
                                .executes((ctx) -> showRoleDetails(ctx,
                                        RoleArgumentType.getRole(ctx,
                                                "role")))))
                .then(Commands.literal("modifier")
                        .then(Commands.argument("modifier", ModifierArgumentType.create())
                                .executes((ctx) -> showModifierDetails(ctx,
                                        ModifierArgumentType.getModifier(ctx,
                                                "modifier"))))));
        dispatcher.register(Commands.literal("listRoles")
                .executes(ctx -> ListRolesCommand.showRole(ctx, 1)) // 默认第一页
                .then(Commands.argument("page", IntegerArgumentType.integer(1))
                        .executes(ctx -> ListRolesCommand.showRole(ctx,
                                IntegerArgumentType.getInteger(ctx, "page")))));
    }

    private static int showRoleDetails(CommandContext<CommandSourceStack> ctx, SRERole role) {
        if (io.wifi.starrailexpress.unlock.RoleJourney.locked(role.identifier().toString())) {
            ctx.getSource().sendFailure(Component.translatable("journey.locked"));
            return 0;
        }
        var message = Component.literal("\n");
        message.append(Component.translatable("commands.listroles.detail.name.role",
                RoleUtils.getRoleOrModifierOrItemNameWithColor(role).withStyle(ChatFormatting.BOLD))
                .withStyle(ChatFormatting.GOLD));
        message.append("\n").append(Component.translatable("commands.listroles.detail.id",
                RoleUtils.getRoleOrModifierOrItemIdentifier(role).toString())
                .withStyle(ChatFormatting.GRAY))
                .withStyle(ChatFormatting.GRAY);

        message.append("\n").append(Component.translatable("commands.listroles.detail.goal",
                getRoleGoal(role).withStyle(ChatFormatting.WHITE))
                .withStyle(ChatFormatting.YELLOW));
        ctx.getSource().sendSystemMessage(message);
        message.append("\n").append(Component.translatable("commands.listroles.detail.introduction",
                RoleUtils.plainIntroText(RoleUtils.getRoleOrModifierOrItemDescription(role))
                        .copy().withStyle(ChatFormatting.WHITE))
                .withStyle(ChatFormatting.GREEN));
        if (ctx.getSource().hasPermission(SREConfig.instance().spawnInfoConfigRequiredPermission)) {
            message.append("\n").append(Component.translatable("commands.listroles.detail.spawn_info")
                    .withStyle(ChatFormatting.GOLD).withStyle(st -> {
                        st = st.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                                "/tmm:config spawn_info role " + role.identifier().toString()));
                        return st;
                    }));
        }
        message.append("\n");
        ctx.getSource().sendSystemMessage(message);
        return 1;
    }

    private static int showModifierDetails(CommandContext<CommandSourceStack> ctx, SREModifier modifier) {
        var message = Component.literal("\n");
        message.append(Component.translatable("commands.listroles.detail.name.modifier",
                RoleUtils.getRoleOrModifierOrItemNameWithColor(modifier).withStyle(ChatFormatting.BOLD))
                .withStyle(ChatFormatting.GOLD));

        message.append("\n").append(Component.translatable("commands.listroles.detail.id",
                RoleUtils.getRoleOrModifierOrItemIdentifier(modifier).toString())
                .withStyle(ChatFormatting.GRAY))
                .withStyle(ChatFormatting.GRAY);
        message.append("\n").append(Component.translatable("commands.listroles.detail.introduction",
                RoleUtils.plainIntroText(RoleUtils.getRoleOrModifierOrItemDescription(modifier))
                        .copy().withStyle(ChatFormatting.WHITE))
                .withStyle(ChatFormatting.GREEN));
        if (ctx.getSource().hasPermission(SREConfig.instance().spawnInfoConfigRequiredPermission)) {
            message.append("\n").append(Component.translatable("commands.listroles.detail.spawn_info")
                    .withStyle(ChatFormatting.GOLD).withStyle(st -> {
                        st = st.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                                "/tmm:config spawn_info modifier "
                                        + modifier.identifier().toString()));
                        return st;
                    }));
        }
        message.append("\n");
        ctx.getSource().sendSystemMessage(message);

        return 1;
    }

    private static MutableComponent getRoleGoal(SRERole role) {
        return RoleUtils.getRoleGoal(role);
    }

    /**
     * 组装角色 / 修饰符开关快照。
     *
     * <p>
     * {@code playerCount} 只用于算「自动人数」（{@code /setRoleCount} 的默认公式）：
     * 设置页要显示「自动会是多少人」，而公式住在服务端，所以随快照一起下发。
     */
    public static RoleEnableInfoPacket getRoleAndModifierEnableInfoPacket(boolean openUI, int playerCount) {
        HashMap<ResourceLocation, Boolean> roleInfos = new HashMap<>();
        HashMap<ResourceLocation, Boolean> modifierInfos = new HashMap<>();
        for (var info : TMMRoles.ROLES.keySet()) {
            if (io.wifi.starrailexpress.unlock.RoleJourney.locked(info.toString())
                    || HarpyModLoaderConfig.HANDLER.instance().disabled.contains(info.toString())) {
                roleInfos.put(info, false);
            } else {
                roleInfos.put(info, true);
            }
        }
        for (var info : HMLModifiers.MODIFIERS) {
            if (HarpyModLoaderConfig.HANDLER.instance().disabledModifiers
                    .contains(info.identifier().toString())) {
                modifierInfos.put(info.identifier(), false);
            } else {
                modifierInfos.put(info.identifier(), true);
            }
        }
        var info = new RoleManageConfigUI.RoleAndModifierSyncInfo(roleInfos, modifierInfos);
        info.forcedKillerCount = RoleCountManager.forcedKillerCount;
        info.forcedVigilanteCount = RoleCountManager.forcedVigilanteCount;
        info.forcedNeutralCount = RoleCountManager.forcedNeutralCount;
        info.autoKillerCount = RoleCountManager.autoKillerCount(playerCount);
        info.autoVigilanteCount = RoleCountManager.autoVigilanteCount(playerCount);
        info.autoNeutralCount = RoleCountManager.autoNeutralCount(playerCount);
        // 本局覆盖（时长 / 初始金币）也一起带上：设置页本来就在等这份快照
        RoundOverrides.fill(info);
        // 职业权重与总开关也随快照下发，供设置页「职业概率」页签使用
        info.roleWeights = new HashMap<>(HarpyModLoaderConfig.HANDLER.instance().roleWeights);
        info.useCustomRoleWeights = HarpyModLoaderConfig.HANDLER.instance().useCustomRoleWeights;
        // 自定义卡刷新池排除名单
        info.customCardDisabledRoles = HarpyModLoaderConfig.HANDLER.instance().getCustomCardDisabledRoles();
        return new RoleEnableInfoPacket(info, openUI);
    }

    /** 把最新的角色 / 权重快照推给在线且有管理权限的玩家。 */
    public static void syncRoleInfoToOps(net.minecraft.server.MinecraftServer server) {
        if (server == null) {
            return;
        }
        RoleEnableInfoPacket packet;
        try {
            packet = getRoleAndModifierEnableInfoPacket(false, server.getPlayerList().getPlayerCount());
        } catch (Throwable error) {
            Harpymodloader.LOGGER.warn("Failed to build role info snapshot for sync", error);
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!player.hasPermissions(2)) {
                continue;
            }
            try {
                ServerPlayNetworking.send(player, packet);
            } catch (Throwable error) {
                Harpymodloader.LOGGER.warn("Failed to sync role info to {}", player.getName().getString(), error);
            }
        }
    }

    /** 把一个玩家的开关快照发过去（{@code openUI=true} 时客户端会顺带打开原版配置界面）。 */
    public static void sendRoleDisableInfoToPlayer(ServerPlayer player, boolean openUI) {
        var packet = getRoleAndModifierEnableInfoPacket(openUI, player.server.getPlayerList().getPlayerCount());
        ServerPlayNetworking.send(player, packet);
    }

    private static int executeManage(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        var player = context.getSource().getPlayerOrException();

        context.getSource().sendSuccess(
                () -> Component.translatable("Try to open Role Manage UI for %s", player.getName()),
                true);
        sendRoleDisableInfoToPlayer(player, true);
        return 1;
    }

    /**
     * {@code /manageRolesUI silent}：只把快照发回去，<b>不</b>打开原版配置界面。
     *
     * <p>
     * 给游戏设置中心用：职业 / 修饰符开关的状态只有服务端知道，界面每次切进去都要问一次；
     * 用原版指令会把子界面直接顶到玩家脸上，所以另开一个静默入口。
     */
    private static int executeManageSilent(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        var player = context.getSource().getPlayerOrException();
        sendRoleDisableInfoToPlayer(player, false);
        context.getSource().sendSuccess(() -> Component.translatable("commands.managerolesui.synced"), false);
        return 1;
    }

    private static final int PAGE_SIZE = 10;

    public static int showRole(CommandContext<CommandSourceStack> context, int page) {
        if (!Harpymodloader.officialVerify) {
            context.getSource().sendFailure(Component.translatable("game.start_error.credit"));
            return 1;
        }

        CommandSourceStack source = context.getSource();

        // 准备角色列表
        ArrayList<SRERole> roleList = new ArrayList<>(TMMRoles.ROLES.values());
        if (!source.hasPermission(SREConfig.instance().modifyEnableStatusRequiredPermission)) {
            Noellesroles.sortRoles(roleList, false, true);
        } else {
            Noellesroles.sortRoles(roleList, false, false);
        }
        roleList.sort(java.util.Comparator.comparing(role ->
                io.wifi.starrailexpress.unlock.RoleJourney.locked(role.identifier().toString())));
        // 准备修饰符列表
        List<SREModifier> modifierList = new ArrayList<>(HMLModifiers.MODIFIERS);
        // 构建消息
        MutableComponent message = Component.literal("\n\n\n");

        // 准备总列表：先角色后修饰符
        List<Object> allEntries = new ArrayList<>();
        allEntries.addAll(roleList);
        allEntries.addAll(modifierList);

        int totalPages = (int) Math.ceil((double) allEntries.size() / PAGE_SIZE);
        int start = (page - 1) * PAGE_SIZE;
        int end = Math.min(start + PAGE_SIZE, allEntries.size());
        List<Object> subList = start < allEntries.size() ? allEntries.subList(start, end)
                : Collections.emptyList();

        if (!subList.isEmpty()) {
            // 显示总标题 + 页码
            message.append(Component.translatable("commands.listroles.all.title")
                    .append(Component.literal(" (")
                            .append(Component.literal(String.valueOf(page)))
                            .append(Component.literal("/"))
                            .append(Component.literal(String.valueOf(totalPages)))
                            .append(Component.literal(")")).withStyle(ChatFormatting.BOLD))
                    .append("\n\n"));

            // 遍历合并后的列表
            final var CONFIG = HarpyModLoaderConfig.HANDLER.instance();
            for (Object entry : subList) {
                if (entry instanceof SRERole role) {
                    if (io.wifi.starrailexpress.unlock.RoleJourney.locked(role.identifier().toString())) {
                        message.append(Component.translatable("journey.locked").withStyle(ChatFormatting.DARK_GRAY))
                                .append(" ").append(role.getName().copy().withStyle(ChatFormatting.GRAY,
                                        ChatFormatting.STRIKETHROUGH)).append("\n");
                        continue;
                    }
                    boolean configDisabled = CONFIG.getDisabled()
                            .contains(role.identifier().toString());
                    // 除 harpymodloader.json 的配置禁用外，把「职业轮换名单」的禁用也算进去：
                    // 否则名单把职业 ban 掉时这里仍显示“已启用”，与 U 键 / 实际选角不一致。
                    boolean rosterDisabled =
                            !io.wifi.starrailexpress.roster.RoleRosterManager.isRoleEnabled(role);
                    boolean disabled = configDisabled || rosterDisabled;
                    String toggleCmd = "/setEnabledRole " + role.identifier() + " " + configDisabled
                            + " show " + page;
                    // 仅被轮换名单禁用时，点击改为打开职业轮换名单（改配置禁用对它没有意义）
                    String statusCmd = (!configDisabled && rosterDisabled) ? "/sre:roster" : toggleCmd;
                    MutableComponent status = createStatus(source, configDisabled, disabled, rosterDisabled,
                            statusCmd);
                    message.append(buildElementText("role", RoleUtils.getRoleOrModifierNameWithColor(role),
                            role.identifier(),
                            status, true));
                } else if (entry instanceof SREModifier modifier) {
                    boolean disabled = SREDisableManager.isModifierDisabled(modifier);
                    boolean configDisabled = CONFIG.disabledModifiers
                            .contains(modifier.identifier().toString());
                    MutableComponent status = createStatus(source, configDisabled, disabled,
                            "/setEnabledModifier " + modifier.identifier() + " "
                                    + disabled + " show " + page);
                    message.append(
                            buildElementText("modifier",
                                    RoleUtils.getRoleOrModifierNameWithColor(
                                            modifier),
                                    modifier.identifier(),
                                    status,
                                    false));
                }
                message.append("\n");
            }
        } else {
            // 没有任何可用条目
            message.append(Component.translatable("commands.listroles.no.entries"));
        }

        // 翻页按钮（使用 totalPages）
        int maxTotalPages = totalPages; // 沿用变量名，兼容后面的翻页按钮代码
        if (maxTotalPages > 0) {
            message.append("\n"); // 与前面内容隔开

            MutableComponent buttons = Component.empty();

            // 首页
            buttons.append(Component.literal("[")
                    .append(Component.translatable("commands.listroles.button.first_page")
                            .withStyle(ChatFormatting.DARK_GREEN))
                    .append(Component.literal("]"))
                    .withStyle(
                            style -> style.withClickEvent(new ClickEvent(
                                    ClickEvent.Action.RUN_COMMAND, "/listRoles 1"))
                                    .withHoverEvent(new HoverEvent(
                                            HoverEvent.Action.SHOW_TEXT,
                                            Component.translatable(
                                                    "commands.listroles.button.hover",
                                                    1)))));

            buttons.append(Component.literal(" "));

            // 上一页
            if (page > 1) {
                buttons.append(Component.literal("[")
                        .append(Component.translatable("commands.listroles.button.prev_page")
                                .withStyle(ChatFormatting.GREEN))
                        .append(Component.literal("]"))
                        .withStyle(style -> style
                                .withClickEvent(
                                        new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                                                "/listRoles " + (page
                                                        - 1)))
                                .withHoverEvent(new HoverEvent(
                                        HoverEvent.Action.SHOW_TEXT,
                                        Component.translatable(
                                                "commands.listroles.button.hover",
                                                page - 1)))));
            } else {
                buttons.append(Component.literal("[")
                        .append(Component.translatable("commands.listroles.button.prev_page")
                                .withStyle(ChatFormatting.GRAY))
                        .append(Component.literal("]"))
                        .withStyle(style -> style.withClickEvent(null)));
            }

            buttons.append(Component.literal(" "));

            // 下一页
            if (page < maxTotalPages) {
                buttons.append(Component.literal("[")
                        .append(Component.translatable("commands.listroles.button.next_page")
                                .withStyle(ChatFormatting.GREEN))
                        .append(Component.literal("]"))
                        .withStyle(style -> style
                                .withClickEvent(
                                        new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                                                "/listRoles " + (page
                                                        + 1)))
                                .withHoverEvent(new HoverEvent(
                                        HoverEvent.Action.SHOW_TEXT,
                                        Component.translatable(
                                                "commands.listroles.button.hover",
                                                page + 1)))));
            } else {
                buttons.append(Component.literal("[")
                        .append(Component.translatable("commands.listroles.button.next_page")
                                .withStyle(ChatFormatting.GRAY))
                        .append(Component.literal("]"))
                        .withStyle(style -> style.withClickEvent(null)));
            }

            buttons.append(Component.literal(" "));

            // 尾页
            buttons.append(Component.literal("[")
                    .append(Component.translatable("commands.listroles.button.last_page")
                            .withStyle(ChatFormatting.DARK_GREEN))
                    .append(Component.literal("]"))
                    .withStyle(style -> style
                            .withClickEvent(
                                    new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                                            "/listRoles " + maxTotalPages))
                            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                    Component.translatable(
                                            "commands.listroles.button.hover",
                                            maxTotalPages)))));
            if (source.hasPermission(SREConfig.instance().modifyEnableStatusRequiredPermission)) {
                buttons.append(Component.literal(" [")
                        .append(Component.translatable("commands.listroles.button.manage_all")
                                .withStyle(ChatFormatting.AQUA))
                        .append(Component.literal("]"))
                        .withStyle(style -> style
                                .withClickEvent(
                                        new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                                                "/manageRolesUI"))
                                .withHoverEvent(new HoverEvent(
                                        HoverEvent.Action.SHOW_TEXT,
                                        Component.translatable(
                                                "commands.listroles.detail.click_to_show")))));
            }
            message.append(buttons);
        }

        context.getSource().sendSystemMessage(message);
        return 1;
    }

    private static MutableComponent buildElementText(String type, Component name, ResourceLocation identifier,
            Component status,
            boolean isRole) {
        return Component.translatable("commands.listroles.type." + type).append(" ").append(name)
                .append(" ")
                .append(Component.literal("(" + identifier + ")").withStyle(ChatFormatting.GRAY))
                .append(" ")
                .append(status).withStyle(style -> style
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                Component.translatable(
                                        "commands.listroles.detail.click_to_show")
                                        .withStyle(ChatFormatting.AQUA)))
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                                "/" + roleDetailsCommandRoot + " "
                                        + (isRole ? "role" : "modifier") + " "
                                        + identifier)));
    }

    private static MutableComponent createStatus(CommandSourceStack source, boolean configDisabled, boolean disabled,
            String cmd) {
        return createStatus(source, configDisabled, disabled, false, cmd);
    }

    private static MutableComponent createStatus(CommandSourceStack source, boolean configDisabled, boolean disabled,
            boolean rosterDisabled, String cmd) {
        String keyForName = "unknown";
        if (configDisabled) {
            if (rosterDisabled) {
                keyForName = "all_disabled";
            } else {
                keyForName = disabled ? "disabled" : "config_disabled";
            }
        } else if (rosterDisabled) {
            keyForName = "roster_disabled";
        } else {
            keyForName = disabled ? "other_disabled" : "enabled";
        }
        final String key = keyForName;
        return Component.translatable("commands.listroles.status." + key + ".text").withStyle(style -> {
            if (source.hasPermission(SREConfig.instance().modifyEnableStatusRequiredPermission)) {
                return style
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                Component.translatable("commands.listroles.status."
                                        + key + ".hover", cmd)))
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, cmd));
            } else {
                return style;
            }
        });
    }
}
