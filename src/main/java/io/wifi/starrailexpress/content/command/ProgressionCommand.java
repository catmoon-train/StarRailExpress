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
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.backpack.BackpackManager;
import io.wifi.starrailexpress.backpack.BackpackManager.ActivateResult;
import io.wifi.starrailexpress.backpack.FactionCardCooldown;
import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * {@code /sre:pass activate <type> [target]} —— 使用一张阵营卡（固定阵营卡与自定义卡共用这一条命令）。
 *
 * <p>
 * 固定阵营卡只需要 {@code type}；自定义卡（{@code custom}）必须再给一个 {@code target}
 * （{@code killer} / {@code civilian} / {@code neutral} / {@code neutral_for_killer}），
 * 它就是本局要强制的目标阵营。背包界面弹屏选阵营后走的也是这条命令，
 * 使用 / 兑现 / 退款的规则统一在 {@link io.wifi.starrailexpress.backpack.FactionCardForcing}。
 */
public final class ProgressionCommand {
    private ProgressionCommand() {
    }

    /** 卡类型自动补全：除 {@link FactionCardType#NONE} 外的全部（含自定义卡）。 */
    private static final SuggestionProvider<CommandSourceStack> CARD_TYPES = (context, builder) -> {
        for (FactionCardType type : FactionCardType.values()) {
            if (type != FactionCardType.NONE) {
                builder.suggest(type.questKey);
            }
        }
        return builder.buildFuture();
    };

    /**
     * 自定义卡的目标自动补全：阵营键 + 该玩家今日个人职业池里的职业 ID。
     *
     * <p>
     * 两种写法并存：{@code custom killer} 走老的「按阵营强制」，{@code custom starrailexpress:doctor}
     * 走新的「指定职业、只提高概率」。同时列出职业 ID 方便玩家直接抄。
     */
    private static final SuggestionProvider<CommandSourceStack> TARGET_TYPES = (context, builder) -> {
        for (FactionCardType type : FactionCardType.values()) {
            if (type.isSelectableTarget()) {
                builder.suggest(type.questKey);
            }
        }
        ServerPlayer player = context.getSource().getPlayer();
        if (player != null) {
            for (String role : BackpackManager.dailyRolePool(player)) {
                builder.suggest(role);
            }
        }
        return builder.buildFuture();
    };

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("sre:pass")
                .then(Commands.literal("activate")
                        .then(Commands.argument("type", StringArgumentType.word())
                                .suggests(CARD_TYPES)
                                .executes(context -> activate(
                                        context.getSource().getPlayerOrException(),
                                        StringArgumentType.getString(context, "type"),
                                        null))
                                .then(Commands.argument("target", StringArgumentType.greedyString())
                                        .suggests(TARGET_TYPES)
                                        .executes(context -> activate(
                                                context.getSource().getPlayerOrException(),
                                                StringArgumentType.getString(context, "type"),
                                                StringArgumentType.getString(context, "target")))))));
    }

    /**
     * 使用一张卡。{@code rawTarget} 对自定义卡有两种含义：
     * <ul>
     * <li>四个阵营键之一 → 老的「按阵营强制」路径（{@link BackpackManager#activateCardResult}）</li>
     * <li>职业 ID → 新的「指定角色」路径（{@link BackpackManager#activateCardForRole}），
     * 只大幅提高抽到该职业的概率，抽不到局末退卡</li>
     * </ul>
     */
    private static int activate(ServerPlayer player, String rawType, String rawTarget) {
        FactionCardType type = FactionCardType.fromString(rawType);
        ActivateResult result;
        if (type == FactionCardType.CUSTOM) {
            FactionCardType factionTarget = FactionCardType.targetFromString(rawTarget);
            if (factionTarget.isSelectableTarget()) {
                result = BackpackManager.activateCardResult(player, type, factionTarget);
            } else {
                // 不是阵营键：按职业 ID 解析（含 "doctor" 这种省略命名空间的写法）
                ResourceLocation roleId = resolveRoleId(rawTarget);
                result = roleId == null
                        ? ActivateResult.NEEDS_TARGET
                        : BackpackManager.activateCardForRole(player, type, roleId);
            }
        } else {
            result = BackpackManager.activateCardResult(player, type, type);
        }
        if (result == ActivateResult.SUCCESS) {
            return 1;
        }
        Component message = switch (result) {
            case ON_COOLDOWN -> Component.translatable("message.sre.progression.faction_card_on_cooldown",
                    Component.translatable(type.displayName),
                    FactionCardCooldown.formatRemaining(BackpackManager.remainingCooldownMs(player, type)));
            case ROLE_ON_COOLDOWN -> {
                ResourceLocation coolingRoleId = resolveRoleId(rawTarget);
                SRERole coolingRole = coolingRoleId == null ? null : TMMRoles.getRole(coolingRoleId);
                Component roleName = coolingRole == null
                        ? Component.literal(rawTarget == null ? "" : rawTarget) : coolingRole.getName();
                yield Component.translatable("message.sre.progression.custom_card_role_on_cooldown",
                        roleName,
                        FactionCardCooldown.formatRemaining(
                                BackpackManager.remainingCustomCardRoleCooldownMs(player, coolingRoleId)));
            }
            case ALREADY_ACTIVE -> Component.translatable("message.sre.progression.faction_card_already_active");
            case NEEDS_TARGET -> Component.translatable("message.sre.progression.faction_card_needs_target");
            case INSUFFICIENT_CARDS -> Component.translatable(
                    "message.sre.progression.custom_card_not_enough_for_doubled",
                    BackpackManager.CUSTOM_CARD_DAILY_NORMAL_USES, BackpackManager.CUSTOM_CARD_DOUBLED_COST);
            case ROLE_NOT_IN_DAILY_POOL -> Component.translatable(
                    "message.sre.progression.custom_card_role_not_in_pool", rawTarget == null ? "" : rawTarget);
            case INVALID, SUCCESS -> Component.translatable("message.sre.progression.faction_card_activate_failed",
                    Component.translatable(type.displayName));
        };
        player.displayClientMessage(message, true);
        return 0;
    }

    /** 把玩家写的目标解析成职业 ID：先按完整 ID，再按路径（省略命名空间）。 */
    private static ResourceLocation resolveRoleId(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String text = raw.trim();
        ResourceLocation full = ResourceLocation.tryParse(text);
        if (full != null && TMMRoles.getRole(full) != null) {
            return full;
        }
        SRERole byPath = TMMRoles.ROLES_BY_PATH.get(text);
        return byPath == null ? null : byPath.identifier();
    }
}
