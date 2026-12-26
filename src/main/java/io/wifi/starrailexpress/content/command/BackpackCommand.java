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
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.backpack.BackpackManager;
import io.wifi.starrailexpress.backpack.CustomCardRolePool;
import io.wifi.starrailexpress.backpack.FactionCardCooldown;
import io.wifi.starrailexpress.network.OpenBackpackScreenPayload;
import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.commands.ListRolesCommand;
import org.agmas.harpymodloader.commands.argument.RoleArgumentType;
import org.agmas.harpymodloader.config.HarpyModLoaderConfig;
import org.agmas.noellesroles.init.ModEffects;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Map;

/**
 * {@code /sre:backpack} —— 打开场外背包 GUI。沿用代码库冒号字面量命令约定（同 {@code sre:pass}）。
 * <p>
 * {@code /sre:backpack card <add|set|remove|get> <targets> <type> [count]} —— 管理场外背包阵营卡（OP）。
 * {@code /sre:backpack pool <set|reset|get> <targets> [limit]} —— 管理自定义卡每日个人职业池（OP）。
 * {@code /sre:backpack cooldown <set|reset|default|get> <targets> [minutes]} —— 管理自定义卡成功后的职业冷却（OP）。
 * 全部走 {@link BackpackManager} 公开 API；其中卡牌 {@code set} 通过差值调用 {@code addCard} 实现。
 */
public final class BackpackCommand {
    private BackpackCommand() {
    }

    /** 卡牌类型自动补全：列出除 {@link FactionCardType#NONE} 外的所有类型键。 */
    private static final SuggestionProvider<CommandSourceStack> CARD_TYPES = (context, builder) -> {
        for (FactionCardType type : FactionCardType.values()) {
            if (type != FactionCardType.NONE) {
                builder.suggest(type.questKey);
            }
        }
        return builder.buildFuture();
    };

    private enum Op { ADD, SET, REMOVE }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("sre:backpack")
                .executes(context -> open(context.getSource()))
                .then(Commands.literal("card")
                        .requires(source -> source.hasPermission(2))
                        .then(countBranch("add", 1, Op.ADD))
                        .then(countBranch("remove", 1, Op.REMOVE))
                        .then(countBranch("set", 0, Op.SET))
                        .then(Commands.literal("get")
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .then(Commands.argument("type", StringArgumentType.word())
                                                .suggests(CARD_TYPES)
                                                .executes(BackpackCommand::get)))))
                .then(Commands.literal("pool")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("set")
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .then(Commands.argument("limit",
                                                IntegerArgumentType.integer(0, CustomCardRolePool.MAX_SIZE))
                                                .executes(BackpackCommand::setPool))))
                        .then(Commands.literal("reset")
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(BackpackCommand::resetPool)))
                        .then(Commands.literal("get")
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(BackpackCommand::getPool)))
                        .then(Commands.literal("role")
                                .then(Commands.argument("role", RoleArgumentType.create())
                                        .then(Commands.argument("enabled", BoolArgumentType.bool())
                                                .executes(BackpackCommand::setPoolRole))))
                        .then(Commands.literal("allowAll")
                                .executes(BackpackCommand::allowAllPoolRoles))
                        .then(Commands.literal("excludeAll")
                                .executes(BackpackCommand::excludeAllPoolRoles)))
                .then(Commands.literal("cooldown")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("set")
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .then(Commands.argument("minutes",
                                                IntegerArgumentType.integer(0,
                                                        FactionCardCooldown.MAX_CUSTOM_CARD_COOLDOWN_MINUTES))
                                                .executes(BackpackCommand::setCooldown))))
                        .then(Commands.literal("reset")
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(BackpackCommand::resetCooldown)))
                        .then(Commands.literal("default")
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(BackpackCommand::defaultCooldown)))
                        .then(Commands.literal("get")
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(BackpackCommand::getCooldown)))));
    }

    /** 构造 {@code <literal> <targets> <type> <count>} 这一支子命令。 */
    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> countBranch(
            String literal, int minCount, Op op) {
        return Commands.literal(literal)
                .then(Commands.argument("targets", EntityArgument.players())
                        .then(Commands.argument("type", StringArgumentType.word())
                                .suggests(CARD_TYPES)
                                .then(Commands.argument("count", IntegerArgumentType.integer(minCount))
                                        .executes(context -> apply(context, op)))));
    }

    private static int open(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (!player.isCreative() && player.hasEffect(ModEffects.INVENTORY_BANED)) {
            source.sendFailure(Component.translatable("effect.noellesroles.inventory_baned.desc"));
            return 0;
        }
        // 开屏前重发一次背包分区，保证客户端展示的是最新计数
        BackpackManager.resend(player);
        ServerPlayNetworking.send(player, new OpenBackpackScreenPayload());
        return 1;
    }

    private static int apply(CommandContext<CommandSourceStack> context, Op op) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        FactionCardType type = parseType(context, source);
        if (type == null) {
            return 0;
        }
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(context, "targets");
        int count = IntegerArgumentType.getInteger(context, "count");

        int affected = 0;
        ServerPlayer last = null;
        for (ServerPlayer player : targets) {
            if (!ensureLoaded(source, player)) {
                continue;
            }
            switch (op) {
                case ADD -> BackpackManager.addCard(player, type, count);
                case REMOVE -> BackpackManager.addCard(player, type, -count);
                case SET -> BackpackManager.addCard(player, type, count - BackpackManager.getCardCount(player, type));
            }
            affected++;
            last = player;
        }
        if (affected == 0) {
            return 0;
        }

        Component cardName = Component.translatable(type.displayName);
        String base = "commands.sre.backpack.card." + op.name().toLowerCase(java.util.Locale.ROOT);
        if (affected == 1) {
            ServerPlayer only = last;
            int now = BackpackManager.getCardCount(only, type);
            source.sendSuccess(() -> Component.translatable(base,
                    only.getName().getString(), count, cardName, now)
                    .withStyle(style -> style.withColor(0x00FF00)), true);
        } else {
            int total = affected;
            source.sendSuccess(() -> Component.translatable(base + ".multiple", total, count, cardName)
                    .withStyle(style -> style.withColor(0x00FF00)), true);
        }
        return affected;
    }

    private static int get(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        FactionCardType type = parseType(context, source);
        if (type == null) {
            return 0;
        }
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(context, "targets");
        Component cardName = Component.translatable(type.displayName);

        if (targets.size() == 1) {
            ServerPlayer only = targets.iterator().next();
            int count = BackpackManager.getCardCount(only, type);
            source.sendSuccess(() -> Component.translatable("commands.sre.backpack.card.get",
                    only.getName().getString(), count, cardName)
                    .withStyle(style -> style.withColor(0x00FF00)), false);
            return count;
        }

        int total = 0;
        for (ServerPlayer player : targets) {
            total += BackpackManager.getCardCount(player, type);
        }
        int sum = total;
        source.sendSuccess(() -> Component.translatable("commands.sre.backpack.card.get.multiple",
                targets.size(), sum, cardName)
                .withStyle(style -> style.withColor(0x00FF00)), false);
        return total;
    }

    private static int setPool(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        return applyPool(context, IntegerArgumentType.getInteger(context, "limit"));
    }

    private static int resetPool(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        return applyPool(context, 0);
    }

    /** 调整目标玩家自定义卡每日随机职业池的容量上限并落库；0 表示跟随全局配置。 */
    private static int applyPool(CommandContext<CommandSourceStack> context, int limit)
            throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(context, "targets");
        int affected = 0;
        ServerPlayer last = null;
        for (ServerPlayer player : targets) {
            if (!ensureLoaded(source, player)) {
                continue;
            }
            BackpackManager.setCustomCardRolePoolLimit(player, limit);
            affected++;
            last = player;
        }
        if (affected == 0) {
            return 0;
        }
        int finalAffected = affected;
        if (limit <= 0) {
            if (affected == 1) {
                ServerPlayer only = last;
                int poolSize = BackpackManager.dailyRolePool(only).size();
                source.sendSuccess(() -> Component.translatable("commands.sre.backpack.pool.reset",
                        only.getName().getString(), poolSize)
                        .withStyle(style -> style.withColor(0x00FF00)), true);
            } else {
                source.sendSuccess(() -> Component.translatable("commands.sre.backpack.pool.reset.multiple",
                        finalAffected)
                        .withStyle(style -> style.withColor(0x00FF00)), true);
            }
        } else if (affected == 1) {
            ServerPlayer only = last;
            int poolSize = BackpackManager.dailyRolePool(only).size();
            source.sendSuccess(() -> Component.translatable("commands.sre.backpack.pool.set",
                    only.getName().getString(), limit, poolSize)
                    .withStyle(style -> style.withColor(0x00FF00)), true);
        } else {
            source.sendSuccess(() -> Component.translatable("commands.sre.backpack.pool.set.multiple",
                    finalAffected, limit)
                    .withStyle(style -> style.withColor(0x00FF00)), true);
        }
        return affected;
    }

    /** 查看目标玩家自定义卡每日随机职业池的容量上限（覆盖值 / 跟随全局）与今日池大小。 */
    private static int getPool(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(context, "targets");
        int shown = 0;
        for (ServerPlayer player : targets) {
            int override = BackpackManager.customCardRolePoolLimit(player.getUUID());
            int effective = BackpackManager.effectiveDailyRoleCount(player.getUUID());
            int poolSize = BackpackManager.dailyRolePool(player).size();
            String name = player.getName().getString();
            if (override > 0) {
                source.sendSuccess(() -> Component.translatable("commands.sre.backpack.pool.get.custom",
                        name, override, poolSize)
                        .withStyle(style -> style.withColor(0x00FF00)), false);
            } else {
                source.sendSuccess(() -> Component.translatable("commands.sre.backpack.pool.get.global",
                        name, effective, poolSize)
                        .withStyle(style -> style.withColor(0x00FF00)), false);
            }
            shown++;
        }
        return shown;
    }

    /** 设置某个职业是否允许刷新在自定义卡每日随机池中（true = 允许，false = 排除）。 */
    private static int setPoolRole(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        SRERole role = RoleArgumentType.getRole(context, "role");
        boolean enabled = BoolArgumentType.getBool(context, "enabled");
        String roleId = role.identifier().toString();
        HarpyModLoaderConfig config = HarpyModLoaderConfig.HANDLER.instance();
        config.setCustomCardRoleDisabled(roleId, !enabled);
        HarpyModLoaderConfig.HANDLER.save();
        ListRolesCommand.syncRoleInfoToOps(source.getServer());
        BackpackManager.refreshDailyPoolsNow(source.getServer());
        Component roleName = role.getName().copy().withColor(role.color());
        String key = enabled ? "commands.sre.backpack.pool.role.allow" : "commands.sre.backpack.pool.role.exclude";
        source.sendSuccess(() -> Component.translatable(key, roleName)
                .withStyle(style -> style.withColor(enabled ? 0x00FF00 : 0xFFD966)), true);
        return 1;
    }

    /** 清空自定义卡刷新池排除列表，恢复所有符合条件的职业。 */
    private static int allowAllPoolRoles(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        HarpyModLoaderConfig config = HarpyModLoaderConfig.HANDLER.instance();
        config.customCardDisabledRoles = new ArrayList<>();
        HarpyModLoaderConfig.HANDLER.save();
        ListRolesCommand.syncRoleInfoToOps(source.getServer());
        BackpackManager.refreshDailyPoolsNow(source.getServer());
        source.sendSuccess(() -> Component.translatable("commands.sre.backpack.pool.allow_all")
                .withStyle(style -> style.withColor(0x00FF00)), true);
        return 1;
    }

    /** 将当前结构可选的所有职业全部从自定义卡刷新池中排除。 */
    private static int excludeAllPoolRoles(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        HarpyModLoaderConfig config = HarpyModLoaderConfig.HANDLER.instance();
        ArrayList<String> excluded = new ArrayList<>();
        for (SRERole role : TMMRoles.ROLES.values()) {
            if (BackpackManager.isStructurallySelectable(role)) {
                excluded.add(role.identifier().toString());
            }
        }
        config.customCardDisabledRoles = excluded;
        HarpyModLoaderConfig.HANDLER.save();
        ListRolesCommand.syncRoleInfoToOps(source.getServer());
        BackpackManager.refreshDailyPoolsNow(source.getServer());
        int count = excluded.size();
        source.sendSuccess(() -> Component.translatable("commands.sre.backpack.pool.exclude_all", count)
                .withStyle(style -> style.withColor(0xFFD966)), true);
        return count;
    }

    /** 修改目标玩家自定义卡成功兑现后的职业冷却分钟数（0 = 关闭该玩家冷却）。 */
    private static int setCooldown(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(context, "targets");
        int minutes = IntegerArgumentType.getInteger(context, "minutes");
        int affected = 0;
        ServerPlayer last = null;
        for (ServerPlayer player : targets) {
            if (!ensureLoaded(source, player)) {
                continue;
            }
            BackpackManager.setCustomCardCooldownMinutes(player, minutes);
            affected++;
            last = player;
        }
        if (affected == 0) {
            return 0;
        }
        int finalAffected = affected;
        if (minutes == 0) {
            if (affected == 1) {
                ServerPlayer only = last;
                source.sendSuccess(() -> Component.translatable(
                        "commands.sre.backpack.cooldown.set.disabled", only.getName().getString())
                        .withStyle(style -> style.withColor(0x00FF00)), true);
            } else {
                source.sendSuccess(() -> Component.translatable(
                        "commands.sre.backpack.cooldown.set.disabled.multiple", finalAffected)
                        .withStyle(style -> style.withColor(0x00FF00)), true);
            }
        } else if (affected == 1) {
            ServerPlayer only = last;
            source.sendSuccess(() -> Component.translatable(
                    "commands.sre.backpack.cooldown.set", only.getName().getString(), minutes)
                    .withStyle(style -> style.withColor(0x00FF00)), true);
        } else {
            source.sendSuccess(() -> Component.translatable(
                    "commands.sre.backpack.cooldown.set.multiple", finalAffected, minutes)
                    .withStyle(style -> style.withColor(0x00FF00)), true);
        }
        return affected;
    }

    /** 重置目标玩家当前全部自定义卡职业冷却记录，不改变其冷却时长设置。 */
    private static int resetCooldown(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(context, "targets");
        int affected = 0;
        int totalCleared = 0;
        ServerPlayer last = null;
        for (ServerPlayer player : targets) {
            if (!ensureLoaded(source, player)) {
                continue;
            }
            totalCleared += BackpackManager.resetCustomCardCooldowns(player);
            affected++;
            last = player;
        }
        if (affected == 0) {
            return 0;
        }
        int finalAffected = affected;
        int finalCleared = totalCleared;
        if (affected == 1) {
            ServerPlayer only = last;
            source.sendSuccess(() -> Component.translatable(
                    "commands.sre.backpack.cooldown.reset", only.getName().getString(), finalCleared)
                    .withStyle(style -> style.withColor(0x00FF00)), true);
        } else {
            source.sendSuccess(() -> Component.translatable(
                    "commands.sre.backpack.cooldown.reset.multiple", finalAffected, finalCleared)
                    .withStyle(style -> style.withColor(0x00FF00)), true);
        }
        return finalCleared;
    }

    /** 清除目标玩家的冷却时长覆盖，恢复为跟随全局配置（默认 35 分钟）。 */
    private static int defaultCooldown(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(context, "targets");
        int affected = 0;
        ServerPlayer last = null;
        for (ServerPlayer player : targets) {
            if (!ensureLoaded(source, player)) {
                continue;
            }
            BackpackManager.resetCustomCardCooldownMinutes(player);
            affected++;
            last = player;
        }
        if (affected == 0) {
            return 0;
        }
        int finalAffected = affected;
        int effective = BackpackManager.effectiveCustomCardCooldownMinutes(last.getUUID());
        if (affected == 1) {
            ServerPlayer only = last;
            source.sendSuccess(() -> Component.translatable(
                    "commands.sre.backpack.cooldown.default", only.getName().getString(), effective)
                    .withStyle(style -> style.withColor(0x00FF00)), true);
        } else {
            source.sendSuccess(() -> Component.translatable(
                    "commands.sre.backpack.cooldown.default.multiple", finalAffected, effective)
                    .withStyle(style -> style.withColor(0x00FF00)), true);
        }
        return finalAffected;
    }

    /** 查看目标玩家自定义卡职业冷却的生效时长来源与当前仍在冷却中的职业。 */
    private static int getCooldown(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(context, "targets");
        long now = System.currentTimeMillis();
        int shown = 0;
        for (ServerPlayer player : targets) {
            if (!ensureLoaded(source, player)) {
                continue;
            }
            String name = player.getName().getString();
            Integer override = BackpackManager.customCardCooldownOverrideMinutes(player.getUUID());
            int effective = BackpackManager.effectiveCustomCardCooldownMinutes(player.getUUID());
            Map<ResourceLocation, Long> active = BackpackManager.activeCustomCardRoleCooldowns(player.getUUID(), now);
            int activeCount = active.size();
            if (override != null) {
                source.sendSuccess(() -> Component.translatable(
                        "commands.sre.backpack.cooldown.get.custom", name, effective, activeCount)
                        .withStyle(style -> style.withColor(0x00FF00)), false);
            } else {
                source.sendSuccess(() -> Component.translatable(
                        "commands.sre.backpack.cooldown.get.global", name, effective, activeCount)
                        .withStyle(style -> style.withColor(0x00FF00)), false);
            }
            for (Map.Entry<ResourceLocation, Long> entry : active.entrySet()) {
                SRERole role = TMMRoles.getRole(entry.getKey());
                String roleName = role == null ? entry.getKey().toString() : role.getName().getString();
                String remaining = FactionCardCooldown.formatRemaining(entry.getValue()).getString();
                source.sendSuccess(() -> Component.translatable(
                        "commands.sre.backpack.cooldown.get.role", name, roleName, remaining)
                        .withStyle(style -> style.withColor(0xFFD966)), false);
            }
            shown++;
        }
        return shown;
    }

    private static FactionCardType parseType(CommandContext<CommandSourceStack> context, CommandSourceStack source) {
        String raw = StringArgumentType.getString(context, "type");
        FactionCardType type = FactionCardType.fromString(raw);
        if (type == FactionCardType.NONE) {
            source.sendFailure(Component.translatable("commands.sre.backpack.card.invalid_type", raw));
            return null;
        }
        return type;
    }

    /** DB 同步开启时，玩家背包分区尚未加载完就写入会被随后完成的异步加载覆盖，故先拦下。 */
    private static boolean ensureLoaded(CommandSourceStack source, ServerPlayer player) {
        if (BackpackManager.isLoaded(player.getUUID())) {
            return true;
        }
        source.sendFailure(Component.translatable("commands.sre.backpack.card.not_loaded",
                player.getName().getString()));
        return false;
    }
}
