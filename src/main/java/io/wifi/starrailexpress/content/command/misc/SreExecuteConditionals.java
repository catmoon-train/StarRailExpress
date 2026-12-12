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

package io.wifi.starrailexpress.content.command.misc;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.brigadier.tree.CommandNode;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.ParticipationComponent;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREMonitorWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerPoisonComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.cca.SRERoleWorldComponent;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import io.wifi.starrailexpress.content.command.misc.SreExecuteConditionEval.RoleFlags;
import io.wifi.starrailexpress.content.command.misc.SreExecuteConditionEval.TeamFilter;
import io.wifi.starrailexpress.customitem.CustomItemData;
import io.wifi.starrailexpress.customitem.CustomItemLoader;
import io.wifi.starrailexpress.customitem.CustomItemRuntime;
import io.wifi.starrailexpress.customrole.CustomRoleData;
import io.wifi.starrailexpress.customrole.CustomRoleLoader;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.advancements.critereon.MinMaxBounds;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.RangeArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.agmas.harpymodloader.commands.argument.RoleArgumentType;
import org.agmas.noellesroles.content.item.HandCuffsItem;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/**
 * 集中注册 SRE 相关的 {@code execute if/unless sre:*} 条件分支。
 */
public final class SreExecuteConditionals {

    @FunctionalInterface
    public interface ConditionalAdder {
        ArgumentBuilder<CommandSourceStack, ?> add(
                CommandNode<CommandSourceStack> commandNode,
                ArgumentBuilder<CommandSourceStack, ?> argumentBuilder,
                boolean isIf,
                CommandPredicate predicate);
    }

    private SreExecuteConditionals() {
    }

    public static void register(
            CommandNode<CommandSourceStack> commandNode,
            LiteralArgumentBuilder<CommandSourceStack> root,
            boolean isIf,
            CommandBuildContext buildContext,
            ConditionalAdder addConditional) {

        registerPlayerCountConditionals(commandNode, root, isIf, addConditional);
        registerWorldStateConditionals(commandNode, root, isIf, addConditional);
        registerPlayerStateConditionals(commandNode, root, isIf, addConditional);
    }

    private static void registerPlayerCountConditionals(
            CommandNode<CommandSourceStack> commandNode,
            LiteralArgumentBuilder<CommandSourceStack> root,
            boolean isIf,
            ConditionalAdder addConditional) {

        root.then(
                Commands.literal("sre:alive_players")
                        .then(addConditional.add(
                                commandNode,
                                Commands.argument("range", RangeArgument.intRange()),
                                isIf,
                                ctx -> intRange(ctx).matches(countAlivePlayers(ctx.getSource().getLevel()))))
                        .then(Commands.literal("team")
                                .then(Commands.argument("team", StringArgumentType.word())
                                        .suggests((ctx, b) -> suggestStrings(TeamFilter.allNames(), b))
                                        .then(addConditional.add(
                                                commandNode,
                                                Commands.argument("range", RangeArgument.intRange()),
                                                isIf,
                                                ctx -> {
                                                    TeamFilter filter = TeamFilter.fromName(
                                                            StringArgumentType.getString(ctx, "team"));
                                                    if (filter == null) {
                                                        return false;
                                                    }
                                                    return intRange(ctx).matches(
                                                            countAliveByTeam(ctx.getSource().getLevel(), filter));
                                                }))))
                        .then(Commands.literal("role")
                                .then(Commands.argument("role_id", RoleArgumentType.create(false))
                                        .then(addConditional.add(
                                                commandNode,
                                                Commands.argument("range", RangeArgument.intRange()),
                                                isIf,
                                                ctx -> {
                                                    SRERole target = RoleArgumentType.getRole(ctx, "role_id");
                                                    return intRange(ctx).matches(
                                                            countByRole(ctx.getSource().getLevel(), target, true));
                                                })))));

        root.then(
                Commands.literal("sre:total_players")
                        .then(addConditional.add(
                                commandNode,
                                Commands.argument("range", RangeArgument.intRange()),
                                isIf,
                                ctx -> intRange(ctx).matches(countTotalMatchPlayers(ctx.getSource().getLevel()))))
                        .then(Commands.literal("online")
                                .then(addConditional.add(
                                        commandNode,
                                        Commands.argument("range", RangeArgument.intRange()),
                                        isIf,
                                        ctx -> intRange(ctx).matches(ctx.getSource().getLevel().players().size()))))
                        .then(Commands.literal("participating")
                                .then(addConditional.add(
                                        commandNode,
                                        Commands.argument("range", RangeArgument.intRange()),
                                        isIf,
                                        ctx -> intRange(ctx).matches(
                                                countParticipatingPlayers(ctx.getSource().getLevel())))))
                        .then(Commands.literal("dead")
                                .then(addConditional.add(
                                        commandNode,
                                        Commands.argument("range", RangeArgument.intRange()),
                                        isIf,
                                        ctx -> {
                                            ServerLevel level = ctx.getSource().getLevel();
                                            int alive = countAlivePlayers(level);
                                            int total = countTotalMatchPlayers(level);
                                            return intRange(ctx).matches(SreExecuteConditionEval.deadCount(alive, total));
                                        })))
                        .then(Commands.literal("role")
                                .then(Commands.argument("role_id", RoleArgumentType.create(false))
                                        .then(addConditional.add(
                                                commandNode,
                                                Commands.argument("range", RangeArgument.intRange()),
                                                isIf,
                                                ctx -> {
                                                    SRERole target = RoleArgumentType.getRole(ctx, "role_id");
                                                    return intRange(ctx).matches(
                                                            countByRole(ctx.getSource().getLevel(), target, false));
                                                })))));

        root.then(
                Commands.literal("sre:alive_ratio")
                        .then(addConditional.add(
                                commandNode,
                                Commands.argument("range", RangeArgument.floatRange()),
                                isIf,
                                ctx -> {
                                    ServerLevel level = ctx.getSource().getLevel();
                                    int alive = countAlivePlayers(level);
                                    int total = countTotalMatchPlayers(level);
                                    return floatRange(ctx).matches(SreExecuteConditionEval.aliveRatio(alive, total));
                                })));
    }

    private static void registerWorldStateConditionals(
            CommandNode<CommandSourceStack> commandNode,
            LiteralArgumentBuilder<CommandSourceStack> root,
            boolean isIf,
            ConditionalAdder addConditional) {

        root.then(addConditional.add(
                commandNode,
                Commands.literal("sre:game_running"),
                isIf,
                ctx -> SREGameWorldComponent.KEY.get(ctx.getSource().getLevel()).isRunning()));

        root.then(
                Commands.literal("sre:game_time")
                        .then(addConditional.add(
                                commandNode,
                                Commands.argument("range", RangeArgument.intRange()),
                                isIf,
                                ctx -> {
                                    SREGameTimeComponent time = SREGameTimeComponent.KEY.get(ctx.getSource().getLevel());
                                    return intRange(ctx).matches(SreExecuteConditionEval.ticksToSeconds(time.getTime()));
                                }))
                        .then(Commands.literal("ticks")
                                .then(addConditional.add(
                                        commandNode,
                                        Commands.argument("range", RangeArgument.intRange()),
                                        isIf,
                                        ctx -> intRange(ctx).matches(
                                                SREGameTimeComponent.KEY.get(ctx.getSource().getLevel()).getTime()))))
                        .then(Commands.literal("elapsed")
                                .then(addConditional.add(
                                        commandNode,
                                        Commands.argument("range", RangeArgument.intRange()),
                                        isIf,
                                        ctx -> {
                                            SREGameTimeComponent time = SREGameTimeComponent.KEY.get(
                                                    ctx.getSource().getLevel());
                                            return intRange(ctx).matches(
                                                    SreExecuteConditionEval.elapsedSeconds(
                                                            time.getResetTime(), time.getTime()));
                                        })))
                        .then(addConditional.add(
                                commandNode,
                                Commands.literal("frozen"),
                                isIf,
                                ctx -> SREGameTimeComponent.KEY.get(ctx.getSource().getLevel()).isTimeFrozen())));

        root.then(addConditional.add(
                commandNode,
                Commands.literal("sre:blackout")
                        .then(addConditional.add(
                                commandNode,
                                Commands.literal("night"),
                                isIf,
                                ctx -> SREWorldBlackoutComponent.KEY.get(ctx.getSource().getLevel())
                                        .isNightEventActive()))
                        .then(Commands.literal("remaining")
                                .then(addConditional.add(
                                        commandNode,
                                        Commands.argument("range", RangeArgument.intRange()),
                                        isIf,
                                        ctx -> {
                                            SREWorldBlackoutComponent blackout = SREWorldBlackoutComponent.KEY.get(
                                                    ctx.getSource().getLevel());
                                            return intRange(ctx).matches(
                                                    SreExecuteConditionEval.ticksToSeconds(
                                                            blackout.blackOutRemainingTicks));
                                        }))),
                isIf,
                ctx -> {
                    SREWorldBlackoutComponent blackout = SREWorldBlackoutComponent.KEY.get(ctx.getSource().getLevel());
                    return blackout.isBlackoutActive() || blackout.isNightEventActive();
                }));

        root.then(addConditional.add(
                commandNode,
                Commands.literal("sre:monitor_broken"),
                isIf,
                ctx -> SREMonitorWorldComponent.KEY.get(ctx.getSource().getLevel()).isBroken()));
    }

    private static void registerPlayerStateConditionals(
            CommandNode<CommandSourceStack> commandNode,
            LiteralArgumentBuilder<CommandSourceStack> root,
            boolean isIf,
            ConditionalAdder addConditional) {

        root.then(
                Commands.literal("sre:alive")
                        .then(addConditional.add(
                                commandNode,
                                Commands.argument("target_player", EntityArgument.player()),
                                isIf,
                                ctx -> GameUtils.isPlayerAliveAndSurvival(
                                        EntityArgument.getPlayer(ctx, "target_player")))));

        root.then(
                Commands.literal("sre:team")
                        .then(Commands.argument("target_player", EntityArgument.player())
                                .then(addConditional.add(
                                        commandNode,
                                        Commands.argument("team", StringArgumentType.word())
                                                .suggests((ctx, b) -> suggestStrings(TeamFilter.allNames(), b)),
                                        isIf,
                                        ctx -> {
                                            ServerPlayer player = EntityArgument.getPlayer(ctx, "target_player");
                                            TeamFilter filter = TeamFilter.fromName(
                                                    StringArgumentType.getString(ctx, "team"));
                                            if (filter == null) {
                                                return false;
                                            }
                                            SREGameWorldComponent game = SREGameWorldComponent.KEY.get(player.level());
                                            SRERole role = game.getAllegianceRole(player);
                                            return SreExecuteConditionEval.matchesTeam(toRoleFlags(game, role), filter);
                                        }))));

        root.then(
                Commands.literal("sre:coins")
                        .then(Commands.argument("target_player", EntityArgument.player())
                                .then(addConditional.add(
                                        commandNode,
                                        Commands.argument("range", RangeArgument.intRange()),
                                        isIf,
                                        ctx -> {
                                            ServerPlayer player = EntityArgument.getPlayer(ctx, "target_player");
                                            return intRange(ctx).matches(
                                                    SREPlayerShopComponent.KEY.get(player).balance);
                                        }))));

        root.then(
                Commands.literal("sre:mood")
                        .then(Commands.argument("target_player", EntityArgument.player())
                                .then(addConditional.add(
                                        commandNode,
                                        Commands.argument("range", RangeArgument.floatRange()),
                                        isIf,
                                        ctx -> {
                                            ServerPlayer player = EntityArgument.getPlayer(ctx, "target_player");
                                            return floatRange(ctx).matches(
                                                    SREPlayerMoodComponent.KEY.get(player).getMood());
                                        }))
                                .then(addConditional.add(
                                        commandNode,
                                        Commands.literal("depressed"),
                                        isIf,
                                        ctx -> SREPlayerMoodComponent.KEY.get(
                                                EntityArgument.getPlayer(ctx, "target_player"))
                                                .isLowerThanDepressed()))
                                .then(addConditional.add(
                                        commandNode,
                                        Commands.literal("low"),
                                        isIf,
                                        ctx -> SREPlayerMoodComponent.KEY.get(
                                                EntityArgument.getPlayer(ctx, "target_player"))
                                                .isLowerThanMid()))));

        root.then(
                Commands.literal("sre:armor")
                        .then(Commands.argument("target_player", EntityArgument.player())
                                .then(addConditional.add(
                                        commandNode,
                                        Commands.argument("range", RangeArgument.intRange()),
                                        isIf,
                                        ctx -> {
                                            ServerPlayer player = EntityArgument.getPlayer(ctx, "target_player");
                                            return intRange(ctx).matches(
                                                    SREArmorPlayerComponent.KEY.get(player).getArmor());
                                        }))
                                .then(Commands.literal("normal")
                                        .then(addConditional.add(
                                                commandNode,
                                                Commands.argument("range", RangeArgument.intRange()),
                                                isIf,
                                                ctx -> {
                                                    ServerPlayer player = EntityArgument.getPlayer(
                                                            ctx, "target_player");
                                                    return intRange(ctx).matches(
                                                            SREArmorPlayerComponent.KEY.get(player).getNormalArmor());
                                                })))));

        root.then(
                Commands.literal("sre:psycho")
                        .then(addConditional.add(
                                commandNode,
                                Commands.argument("target_player", EntityArgument.player())
                                        .then(Commands.literal("ticks")
                                                .then(addConditional.add(
                                                        commandNode,
                                                        Commands.argument("range", RangeArgument.intRange()),
                                                        isIf,
                                                        ctx -> {
                                                            ServerPlayer player = EntityArgument.getPlayer(
                                                                    ctx, "target_player");
                                                            int ticks = Math.max(0,
                                                                    SREPlayerPsychoComponent.KEY.get(player)
                                                                            .getPsychoTicks());
                                                            return intRange(ctx).matches(ticks);
                                                        }))),
                                isIf,
                                ctx -> SREPlayerPsychoComponent.KEY.get(
                                        EntityArgument.getPlayer(ctx, "target_player")).getPsychoTicks() > 0)));

        root.then(
                Commands.literal("sre:poisoned")
                        .then(addConditional.add(
                                commandNode,
                                Commands.argument("target_player", EntityArgument.player())
                                        .then(addConditional.add(
                                                commandNode,
                                                Commands.literal("real"),
                                                isIf,
                                                ctx -> {
                                                    SREPlayerPoisonComponent poison = SREPlayerPoisonComponent.KEY.get(
                                                            EntityArgument.getPlayer(ctx, "target_player"));
                                                    return poison.getPoisonTicks() > 0 && !poison.fakePoison;
                                                })),
                                isIf,
                                ctx -> SREPlayerPoisonComponent.KEY.get(
                                        EntityArgument.getPlayer(ctx, "target_player")).getPoisonTicks() > 0)));

        root.then(
                Commands.literal("sre:cuffed")
                        .then(addConditional.add(
                                commandNode,
                                Commands.argument("target_player", EntityArgument.player()),
                                isIf,
                                ctx -> {
                                    ServerPlayer player = EntityArgument.getPlayer(ctx, "target_player");
                                    return CustomItemRuntime.isCuffed(player) || HandCuffsItem.hasHandCuff(player);
                                })));

        root.then(
                Commands.literal("sre:virtual_health")
                        .then(Commands.argument("target_player", EntityArgument.player())
                                .then(addConditional.add(
                                        commandNode,
                                        Commands.argument("range", RangeArgument.intRange()),
                                        isIf,
                                        ctx -> {
                                            ServerPlayer player = EntityArgument.getPlayer(ctx, "target_player");
                                            int hp = DreamHealthComponent.KEY.get(player)
                                                    .getEffectiveHealth(player.level().getGameTime());
                                            return intRange(ctx).matches(hp);
                                        }))));

        // 独立技能参数挂在 "skill" 字面量下，避免 <skill_id> 吞掉后续的 execute run/if 等关键字。
        root.then(
                Commands.literal("sre:skill_ready")
                        .then(addConditional.add(
                                commandNode,
                                Commands.argument("target_player", EntityArgument.player())
                                        .then(Commands.literal("skill")
                                                .then(addConditional.add(
                                                        commandNode,
                                                        Commands.argument("skill_id", ResourceLocationArgument.id()),
                                                        isIf,
                                                        ctx -> SREAbilityPlayerComponent.KEY.get(
                                                                EntityArgument.getPlayer(ctx, "target_player"))
                                                                .canUseSkill(ResourceLocationArgument.getId(
                                                                        ctx, "skill_id"))))),
                                isIf,
                                ctx -> SREAbilityPlayerComponent.KEY.get(
                                        EntityArgument.getPlayer(ctx, "target_player")).canUseAbility())));

        root.then(
                Commands.literal("sre:skill_cooldown")
                        .then(Commands.argument("target_player", EntityArgument.player())
                                .then(addConditional.add(
                                        commandNode,
                                        Commands.argument("range", RangeArgument.intRange()),
                                        isIf,
                                        ctx -> {
                                            ServerPlayer player = EntityArgument.getPlayer(ctx, "target_player");
                                            int cdSec = SreExecuteConditionEval.ticksToSeconds(
                                                    SREAbilityPlayerComponent.KEY.get(player).getCooldown());
                                            return intRange(ctx).matches(cdSec);
                                        }))));

        root.then(
                Commands.literal("sre:custom_item")
                        .then(Commands.argument("target_player", EntityArgument.player())
                                .then(addConditional.add(
                                        commandNode,
                                        Commands.argument("item_id", StringArgumentType.word())
                                                .suggests((ctx, b) -> suggestCustomItems(b)),
                                        isIf,
                                        ctx -> hasCustomItemInHands(
                                                EntityArgument.getPlayer(ctx, "target_player"),
                                                StringArgumentType.getString(ctx, "item_id"))))
                                .then(Commands.literal("holding")
                                        .then(addConditional.add(
                                                commandNode,
                                                Commands.argument("item_id", StringArgumentType.word())
                                                        .suggests((ctx, b) -> suggestCustomItems(b)),
                                                isIf,
                                                ctx -> hasCustomItemInHands(
                                                        EntityArgument.getPlayer(ctx, "target_player"),
                                                        StringArgumentType.getString(ctx, "item_id")))))
                                .then(Commands.literal("inventory")
                                        .then(addConditional.add(
                                                commandNode,
                                                Commands.argument("item_id", StringArgumentType.word())
                                                        .suggests((ctx, b) -> suggestCustomItems(b)),
                                                isIf,
                                                ctx -> hasCustomItemInInventory(
                                                        EntityArgument.getPlayer(ctx, "target_player"),
                                                        StringArgumentType.getString(ctx, "item_id")))))));

        root.then(
                Commands.literal("sre:role_tag")
                        .then(Commands.argument("target_player", EntityArgument.player())
                                .then(addConditional.add(
                                        commandNode,
                                        Commands.argument("tag", StringArgumentType.word()),
                                        isIf,
                                        ctx -> {
                                            ServerPlayer player = EntityArgument.getPlayer(ctx, "target_player");
                                            String tag = StringArgumentType.getString(ctx, "tag");
                                            SRERole role = SRERoleWorldComponent.KEY.get(player.level()).getRole(player);
                                            if (role == null) {
                                                return false;
                                            }
                                            CustomRoleData data = CustomRoleLoader.getCustomRoleData(
                                                    role.identifier().getPath());
                                            return data != null && SreExecuteConditionEval.hasTagIgnoreCase(data.tags, tag);
                                        }))));
    }

    private static MinMaxBounds.Ints intRange(CommandContext<CommandSourceStack> ctx) {
        return RangeArgument.Ints.getRange(ctx, "range");
    }

    private static MinMaxBounds.Doubles floatRange(CommandContext<CommandSourceStack> ctx) {
        return RangeArgument.Floats.getRange(ctx, "range");
    }

    private static int countAlivePlayers(ServerLevel level) {
        int count = 0;
        for (ServerPlayer player : level.players()) {
            if (GameUtils.isPlayerAliveAndSurvival(player)) {
                count++;
            }
        }
        return count;
    }

    private static int countTotalMatchPlayers(ServerLevel level) {
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        if (!game.getRoles().isEmpty()) {
            int count = 0;
            for (ServerPlayer player : level.players()) {
                if (game.getRoles().containsKey(player.getUUID())) {
                    count++;
                }
            }
            return count;
        }
        ParticipationComponent part = ParticipationComponent.KEY.getNullable(level);
        int count = 0;
        for (ServerPlayer player : level.players()) {
            if (player.isCreative()) {
                continue;
            }
            if (part == null || part.isParticipating(player.getUUID())) {
                count++;
            }
        }
        return count;
    }

    private static int countParticipatingPlayers(ServerLevel level) {
        ParticipationComponent part = ParticipationComponent.KEY.getNullable(level);
        if (part == null) {
            return 0;
        }
        int count = 0;
        for (ServerPlayer player : level.players()) {
            if (part.isParticipating(player.getUUID())) {
                count++;
            }
        }
        return count;
    }

    private static int countAliveByTeam(ServerLevel level, TeamFilter filter) {
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        int count = 0;
        for (ServerPlayer player : level.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(player)) {
                continue;
            }
            SRERole role = game.getAllegianceRole(player);
            if (SreExecuteConditionEval.matchesTeam(toRoleFlags(game, role), filter)) {
                count++;
            }
        }
        return count;
    }

    private static int countByRole(ServerLevel level, SRERole target, boolean aliveOnly) {
        if (target == null) {
            return 0;
        }
        SRERoleWorldComponent roles = SRERoleWorldComponent.KEY.get(level);
        int count = 0;
        for (ServerPlayer player : level.players()) {
            if (aliveOnly && !GameUtils.isPlayerAliveAndSurvival(player)) {
                continue;
            }
            SRERole role = roles.getRole(player);
            if (role != null && RoleUtils.compareRole(target, role)) {
                count++;
            }
        }
        return count;
    }

    private static RoleFlags toRoleFlags(SREGameWorldComponent game, SRERole role) {
        if (role == null) {
            return null;
        }
        return new RoleFlags(
                role.isInnocent(),
                role.isVigilanteTeam(),
                role.isNeutrals(),
                role.isNeutralForKiller(),
                role.canUseKiller(),
                game.isKillerTeamRole(role));
    }

    private static boolean hasCustomItemInHands(ServerPlayer player, String itemId) {
        if (itemId == null || itemId.isBlank()) {
            return false;
        }
        String normalized = itemId.trim();
        return normalized.equalsIgnoreCase(CustomItemLoader.getCustomItemId(player.getMainHandItem()))
                || normalized.equalsIgnoreCase(CustomItemLoader.getCustomItemId(player.getOffhandItem()));
    }

    private static boolean hasCustomItemInInventory(ServerPlayer player, String itemId) {
        if (itemId == null || itemId.isBlank()) {
            return false;
        }
        String normalized = itemId.trim();
        Inventory inv = player.getInventory();
        for (ItemStack stack : inv.items) {
            if (normalized.equalsIgnoreCase(CustomItemLoader.getCustomItemId(stack))) {
                return true;
            }
        }
        for (ItemStack stack : inv.offhand) {
            if (normalized.equalsIgnoreCase(CustomItemLoader.getCustomItemId(stack))) {
                return true;
            }
        }
        for (ItemStack stack : inv.armor) {
            if (normalized.equalsIgnoreCase(CustomItemLoader.getCustomItemId(stack))) {
                return true;
            }
        }
        return false;
    }

    private static CompletableFuture<Suggestions> suggestCustomItems(SuggestionsBuilder builder) {
        List<String> ids = new ArrayList<>();
        for (CustomItemData data : CustomItemLoader.getAllData()) {
            if (data != null && data.id != null && !data.id.isBlank()) {
                ids.add(data.id);
            }
        }
        return suggestStrings(ids, builder);
    }

    private static CompletableFuture<Suggestions> suggestStrings(Iterable<String> options, SuggestionsBuilder builder) {
        String remaining = builder.getRemainingLowerCase();
        for (String option : options) {
            if (option != null && option.toLowerCase(Locale.ROOT).startsWith(remaining)) {
                builder.suggest(option);
            }
        }
        return builder.buildFuture();
    }
}
