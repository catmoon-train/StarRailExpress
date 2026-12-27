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

package io.wifi.starrailexpress.game.modes;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.api.CustomWinnerRoleInterface;
import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.SREGameModes;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.backpack.FactionCardForcing;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.event.AllowGameEnd;
import io.wifi.starrailexpress.event.AllowPlayerWin;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import io.wifi.starrailexpress.game.utils.RoleInstance;
import io.wifi.starrailexpress.network.original.AnnounceWelcomePayload;
import io.wifi.starrailexpress.progression.ProgressionDataManager;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.impl.util.log.Log;
import net.fabricmc.loader.impl.util.log.LogCategory;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.RoleWeightedUtil;
import org.agmas.harpymodloader.SREDisableManager;
import org.agmas.harpymodloader.commands.RoleCountManager;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.config.HarpyModLoaderConfig;
import org.agmas.harpymodloader.events.ModdedRoleAssigned;
import org.agmas.harpymodloader.events.ModifierAssigned;
import org.agmas.harpymodloader.events.OnGamePlayerRolesConfirm;
import org.agmas.harpymodloader.modded_murder.ForcedRolePlanner;
import org.agmas.harpymodloader.modded_murder.NeutralRoleDraw;
import org.agmas.harpymodloader.modded_murder.PlayerRoleAssigner;
import org.agmas.harpymodloader.modded_murder.PlayerRoleWeightManager;
import org.agmas.harpymodloader.modded_murder.RoleAssignmentManager;
import org.agmas.harpymodloader.modded_murder.RoleAssignmentPool;
import org.agmas.harpymodloader.modded_murder.ForceTeamInfo.ForceTeamType;
import org.agmas.harpymodloader.modifiers.ForcedModifierPlanner;
import org.agmas.harpymodloader.modifiers.HMLModifiers;
import org.agmas.harpymodloader.modifiers.ModifierOpposingHelper;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.CustomWinnerClass;
import org.agmas.noellesroles.game.roles.killer.navigator.NavigatorRole;
import org.agmas.noellesroles.role_data.neutral.MercenaryRoleData;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import io.wifi.starrailexpress.event.GameplayExtensionEvents;

import java.util.*;
import java.util.stream.Collectors;
import io.wifi.starrailexpress.game.RoundOverrides;

public class SREMurderGameMode extends GameMode {
    private static final int VIGILANTE_PASSIVE_MONEY_AMOUNT = 5;
    private static final int VIGILANTE_PASSIVE_MONEY_INTERVAL_TICKS = 15 * 20;

    public SREMurderGameMode(ResourceLocation identifier) {
        super(identifier, SREConfig.instance().defaultStartTimeForMurder, 6);
    }

    @Override
    public boolean shouldRecordPlayerStats() {
        return true;
    }

    public SREMurderGameMode(ResourceLocation identifier, int defaultStartTime, int minPlayerCount) {
        super(identifier, defaultStartTime, minPlayerCount);
    }

    @Override
    public void finalizeGame(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent) {
        // 执行游戏结束时的函数
        executeFunction(serverWorld.getServer().createCommandSourceStack(), "harpymodloader:end_game");
        MurderTimeEventComponent.KEY.get(serverWorld).clear();

        // 将玩家从队伍中移除
        removePlayersFromTeam(serverWorld.getServer().createCommandSourceStack(), "harpymodloader_game");
        super.finalizeGame(serverWorld, gameWorldComponent);
    }

    @Override
    public void initializeGame(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent,
            List<ServerPlayer> players) {
        // if (!Harpymodloader.isMojangVerify) {
        // return;
        // }

        Harpymodloader.refreshRoles();

        gameWorldComponent.clearRoleMap();

        // 将所有玩家添加到队伍中
        addPlayersToTeam(serverWorld.getServer().createCommandSourceStack(), players, "harpymodloader_game");

        // 执行游戏开始时的函数
        executeFunction(serverWorld.getServer().createCommandSourceStack(), "harpymodloader:start_game");
        MurderTimeEventComponent.KEY.get(serverWorld).initializeDefaults();

        Harpymodloader.setRoleMaximum(ModRoles.SHERIFF_ID, 100);
        assignRole(serverWorld, gameWorldComponent, players);
    }

    public static void assignRole(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent,
            List<ServerPlayer> players) {
        // 新的模块化角色分配流程
        Map<Player, SRERole> roleAssignments = assignRolesToPlayers(serverWorld, players);
        OnGamePlayerRolesConfirm.EVENT.invoker().beforeAssignRole(serverWorld, roleAssignments);
        // 计算有特殊角色的玩家数量（用于AnnounceWelcomePayload）
        long killCount = roleAssignments.values().stream()
                .filter(role -> role != null && role != TMMRoles.CIVILIAN && role.canUseKiller())
                .count();

        // 统一应用角色分配并触发相应事件
        for (Map.Entry<Player, SRERole> entry : roleAssignments.entrySet()) {
            final var key = entry.getKey();
            final var value = entry.getValue();
            if (value != null) {
                gameWorldComponent.addRole(key, value, false);
                // 所有职业的初始物品已通过 INITIAL_ITEMS_MAP 在 assignModdedRole 事件中发放，此处跳过避免重复
                Harpymodloader.LOGGER.debug("Assigned role " + value.getIdentifier() + " to " + key.getName());
                if (value.canUseKiller()) {
                    SREPlayerShopComponent playerShopComponent = SREPlayerShopComponent.KEY.get(key);
                    if (playerShopComponent.balance < RoundOverrides.startingMoney())
                        playerShopComponent.setBalance(RoundOverrides.startingMoney());
                }
            } else {
                // 如果没有分配角色，则分配默认平民角色
                gameWorldComponent.addRole(key, TMMRoles.CIVILIAN, false);
                Harpymodloader.LOGGER
                        .debug("Assigned role " + TMMRoles.CIVILIAN.getIdentifier() + " to " + key.getName());
            }
        }

        gameWorldComponent.syncRolesNow();
        // 同步职业

        // 玩家阵营权重统一由 PlayerRoleWeightManager 在 OnGameEnd 按结算时的实际职业记账。
        for (ServerPlayer player : players) {
            var role = gameWorldComponent.getRole(player);
            var welcomePayload = new AnnounceWelcomePayload(role.getIdentifier().toString(), (int) killCount,
                    (int) (players.size() - killCount));
            ServerPlayNetworking.send(player, GameplayExtensionEvents.WELCOME_PAYLOAD.invoker()
                    .apply(serverWorld, gameWorldComponent, players, welcomePayload));
            ModdedRoleAssigned.EVENT.invoker().assignModdedRole(player, role);
        }
        if (gameWorldComponent.getGameMode() instanceof SREMurderGameMode mode) {
            mode.assignOpeningModifiers(serverWorld, gameWorldComponent, players);
        } else {
            assignDefaultOpeningModifiers(serverWorld, gameWorldComponent, players);
        }
        Harpymodloader.clearAllForcedRoles();
        FactionCardForcing.settleRound(serverWorld);
    }

    protected void assignOpeningModifiers(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent,
            List<ServerPlayer> players) {
        assignDefaultOpeningModifiers(serverWorld, gameWorldComponent, players);
    }

    private static void assignDefaultOpeningModifiers(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent,
            List<ServerPlayer> players) {
        int modifierRoleCount = (int) ((float) players.size()
                * HarpyModLoaderConfig.HANDLER.instance().modifierMultiplier);
        assignModifiers(modifierRoleCount, serverWorld, gameWorldComponent, players);
        Harpymodloader.clearAllForcedModifiers();
    }

    // 执行指定函数的辅助方法
    public void executeFunction(CommandSourceStack source, String function) {
        try {
            source.getServer().getCommands().performPrefixedCommand(source, "function " + function);
        } catch (Exception e) {
            Log.warn(LogCategory.GENERAL, "Failed to execute function: " + function + ", error: " + e.getMessage());
        }
    }

    // 将玩家添加到队伍的辅助方法
    public void addPlayersToTeam(CommandSourceStack source, List<ServerPlayer> players, String teamName) {
        try {
            var cmd = source.getServer().getCommands();
            // 首先尝试创建队伍（如果不存在）
            cmd.performPrefixedCommand(source,
                    "team add " + teamName);

            // 将所有玩家添加到队伍中
            cmd.performPrefixedCommand(source,
                    "team join " + teamName + " @a");

            cmd.performPrefixedCommand(source,
                    "team modify " + teamName + " seeFriendlyInvisibles false");
        } catch (Exception e) {
            Log.warn(LogCategory.GENERAL, "Failed to manage team: " + teamName + ", error: " + e.getMessage());
        }
    }

    // 将玩家从队伍中移除的辅助方法
    public void removePlayersFromTeam(CommandSourceStack source, String teamName) {
        try {
            // 将所有玩家从队伍中移除
            source.getServer().getCommands().performPrefixedCommand(source, "team empty " + teamName);

            // 删除队伍
            source.getServer().getCommands().performPrefixedCommand(source, "team remove " + teamName);
        } catch (Exception e) {
            Log.warn(LogCategory.GENERAL, "Failed to remove team: " + teamName + ", error: " + e.getMessage());
        }
    }

    public static void assignModifiers(int desiredModifierCount, ServerLevel serverWorld,
            SREGameWorldComponent gameWorldComponent,
            List<ServerPlayer> players) {
        WorldModifierComponent worldModifierComponent = WorldModifierComponent.KEY.get(serverWorld);
        worldModifierComponent.clearAll();

        // 使用临时映射存储要添加的修饰符，避免在遍历过程中修改数据结构
        Map<UUID, HashSet<SREModifier>> tempModifierAssignments = new HashMap<>();
        int maxModifiersPerPlayer = Math.max(0, HarpyModLoaderConfig.HANDLER.instance().modifierMaximum);
        var allModifiers = new ArrayList<>(HMLModifiers.MODIFIERS);
        int killerMods = (int) allModifiers.stream().filter(modifier -> modifier.killerOnly).count();
        Collections.shuffle(allModifiers);

        // 修饰符轮换名单接管：仅当名单启用且管理员已在名单中配置了至少一个修饰符时，
        // 才由名单决定修饰符的启用/禁用（取代 disabledModifiers），但数量仍沿用 MODIFIER_MAX，
        // 地图限制也仍然生效。未配置任何修饰符时保持原有行为，避免老名单升级后修饰符全部消失。
        // 强制修饰符解析：safe 模式下，玩家当前的职业 / 阵营不满足该修饰符的适用条件时，
        // 这条强制修饰符作废（成对修饰符的配对、职业绑定等仍照常由局内逻辑处理）。
        Map<UUID, SRERole> playerRoles = new HashMap<>();
        // 实际阵营（潜伏中的迷途船长 = 杀手）单独一张表：safe 模式的阵营判定按它来，不再把迷途船长当平民
        Map<UUID, SRERole> playerCampRoles = new HashMap<>();
        for (ServerPlayer player : players) {
            playerRoles.put(player.getUUID(), gameWorldComponent.getRole(player.getUUID()));
            playerCampRoles.put(player.getUUID(), gameWorldComponent.getAllegianceRole(player));
        }
        ForcedModifierPlanner.Resolved resolvedForcedModifiers = ForcedModifierPlanner.resolve(
                Harpymodloader.FORCED_MODDED_MODIFIER, playerRoles, playerCampRoles);
        for (SREModifier voided : resolvedForcedModifiers.voidedModifiers()) {
            Harpymodloader.LOGGER.warn("[ForceModifier] 强制修饰符 {} 不适用于玩家当前的职业/阵营，已忽略（safe 模式）",
                    voided.identifier().toString());
        }

        final HashMap<SREModifier, List<UUID>> FORCED_MODDED_MODIFIER_FLIP = new HashMap<>();
        for (var pu : resolvedForcedModifiers.effective().entrySet()) {
            UUID puid = pu.getKey();
            List<SREModifier> modifiers = pu.getValue();
            if (modifiers != null) {
                for (var m : modifiers) {
                    if (!FORCED_MODDED_MODIFIER_FLIP.containsKey(m)) {
                        FORCED_MODDED_MODIFIER_FLIP.put(m, new ArrayList<>());
                    }
                    FORCED_MODDED_MODIFIER_FLIP.get(m).add(puid);
                }
            }
        }
        ArrayList<ServerPlayer> shuffledPlayers = new ArrayList<>(players);
        for (var mod : allModifiers) {
            Collections.shuffle(shuffledPlayers);
            Collections.shuffle(shuffledPlayers);

            int playersAssigned = 0;
            int specificDesiredRoleCount = desiredModifierCount;

            if (mod.killerOnly) {
                specificDesiredRoleCount = (int) Math.floor(Math.floor((double) players.size() / 7) / killerMods);
                specificDesiredRoleCount = Math.max(specificDesiredRoleCount, 1);
            }
            if (FORCED_MODDED_MODIFIER_FLIP.containsKey(mod)) {
                for (ServerPlayer player : shuffledPlayers) {
                    if (FORCED_MODDED_MODIFIER_FLIP.get(mod).contains(player.getUUID())) {
                        // 强制优先：先清掉该玩家身上与它互斥的修饰符，
                        // 否则两个互斥修饰符会同时留在同一个玩家身上
                        removeOpposingAssignments(tempModifierAssignments, player.getUUID(), mod);
                        // 不限制数量
                        // 临时存储，稍后统一添加
                        if (addModifierAssignment(tempModifierAssignments, player.getUUID(), mod)) {
                            // ModifierAssigned.EVENT.invoker().assignModifier(player, mod);
                            playersAssigned++;
                        }
                    }
                }
            }
            if (SREDisableManager.isModifierDisabled(mod)) {
                continue;
            }

            // 名单只决定修饰符是否启用（上面的过滤），数量始终沿用 MODIFIER_MAX，名单不再接管数量。
            int m_max = Harpymodloader.MODIFIER_MAX.getOrDefault(mod.identifier(), 1);
            int targetAssignments = specificDesiredRoleCount;

            if (m_max == -1 || m_max == 0)
                continue;
            if (m_max != -2) {
                targetAssignments = Math.min(targetAssignments, m_max);
            }
            if (playersAssigned >= targetAssignments) {
                continue;
            }

            List<ServerPlayer> candidates = new ArrayList<>(shuffledPlayers);
            candidates.removeIf(player -> !canAssignModifierToPlayer(mod, player, gameWorldComponent,
                    tempModifierAssignments, maxModifiersPerPlayer));
            Collections.shuffle(candidates);
            candidates.sort(Comparator.comparingInt(
                    player -> getAssignedModifierCount(tempModifierAssignments, player.getUUID())));

            for (ServerPlayer player : candidates) {
                if (playersAssigned >= targetAssignments) {
                    break;
                }
                // 临时存储，稍后统一添加
                if (addModifierAssignment(tempModifierAssignments, player.getUUID(), mod)) {
                    playersAssigned++;
                }
            }
        }

        // 绑定职业强制补发：声明了「绑定职业」的修饰符必然发给这些职业的玩家，
        // 不受刷新数量 / 生成概率 / 玩家修饰符上限限制（等价于内置职业在
        // SRERole#onAssignedModifiers 里自带修饰符，例如 hinanawi_tenshi 自带夜猫子）。
        // 放在随机刷新之后、职业自带修饰符之前，保证不与 onAssignedModifiers 的添加互相覆盖。
        //
        // 绑定优先于随机分配：这里会把与绑定修饰符互斥的「随机分配」从临时表里剔除，
        // 否则两者会同时留在表里，靠 HashSet 的迭代顺序（对象身份哈希）决定谁被
        // ModifierOpposingHelper 的「后到者优先」顶掉，表现为「绑定修饰符有概率失效」。
        // 强制修饰符不剔除：强制优先于职业绑定，冲突留给统一应用阶段由强制修饰符顶掉。
        Map<UUID, Set<SREModifier>> boundRoleGrants = new HashMap<>();
        Map<UUID, List<SREModifier>> effectiveForcedModifiers = resolvedForcedModifiers.effective();
        for (ServerPlayer player : players) {
            SRERole role = gameWorldComponent.getRole(player.getUUID());
            if (role == null) {
                continue;
            }
            Set<SREModifier> forcedForPlayer = new HashSet<>(
                    effectiveForcedModifiers.getOrDefault(player.getUUID(), List.of()));
            for (SREModifier mod : HMLModifiers.getModifiersBoundToRole(role)) {
                // 绑定职业只是「必然补发」，不能绕过修饰符自己的适用性限制
                // （白名单 / 黑名单 / 阵营限制 / 杀手·平民专属 / 警长除外）：
                // 不满足时跳过，口径与随机分配、ForcedModifierPlanner 保持一致
                // 阵营限制按玩家的实际阵营判定（潜伏中的迷途船长 = 杀手，不再当平民）
                if (NavigatorRole.blocksTeamScopedModifier(player, mod)
                        || !RoleUtils.isModifierApplicable(mod, role, gameWorldComponent.getAllegianceRole(player))) {
                    continue;
                }
                removeOpposingAssignments(tempModifierAssignments, player.getUUID(), mod, forcedForPlayer);
                addModifierAssignment(tempModifierAssignments, player.getUUID(), mod);
                boundRoleGrants.computeIfAbsent(player.getUUID(), k -> new HashSet<>()).add(mod);
            }
        }

        // 统一将临时存储的修饰符添加到组件中。（遍历玩家，保证玩家必定遍历到！）
        for (final var player : players) {
            final UUID playerUuid = player.getUUID();
            final var modifiers = tempModifierAssignments.getOrDefault(playerUuid, new HashSet<>());
            if (modifiers == null)
                continue;
            SRERole role = gameWorldComponent.getRole(playerUuid);
            if (player instanceof ServerPlayer sp)
                role.onAssignedModifiers(sp, modifiers);

            // 应用顺序固定（数值小的先应用，数值大的后应用；互斥冲突里留下的是「后到者」）：
            // 随机分配 / 职业自带 → 绑定职业补发的修饰符 → 自身声明了「绑定修饰符」的来源修饰符
            // → 强制修饰符。绑定类必须晚于同批随机修饰符到达，才能兑现「必然获得」：
            // 运行时的互斥兜底（ModifierOpposingHelper）是「后到者优先」，绑定修饰符若先应用，
            // 就会被互斥的随机修饰符移除；而在事件里补发的绑定修饰符（ModifierBindingHelper）
            // 同样要晚于同批随机修饰符才会赢。强制修饰符仍排最后：强制优先于随机与职业绑定。
            // 同一档内按 identifier 排序，彻底避开 HashSet 迭代顺序（对象身份哈希）带来的随机结果。
            List<SREModifier> ordered = new ArrayList<>(modifiers);
            Set<SREModifier> boundHere = boundRoleGrants.getOrDefault(playerUuid, Set.of());
            ordered.sort(Comparator
                    .comparingInt((SREModifier mod) -> applyPriority(mod, playerUuid, boundHere,
                            FORCED_MODDED_MODIFIER_FLIP))
                    .thenComparing(mod -> {
                        ResourceLocation id = mod.identifier();
                        return id == null ? "" : id.toString();
                    }));

            for (SREModifier mod : ordered) {
                worldModifierComponent.addModifier(playerUuid, mod, false);
                ModifierAssigned.EVENT.invoker().assignModifier(player, mod);
            }
        }
        // 等所有修饰符都添加完成后，再同步整个组件
        worldModifierComponent.syncNow();

        for (ServerPlayer player : players) {
            var modifiers = worldModifierComponent.getDisplayableModifiers(player);
            if (!modifiers.isEmpty()) {
                MutableComponent modifiersText = Component.translatable("announcement.star.modifier")
                        .withStyle(ChatFormatting.GRAY)
                        .append(ComponentUtils.formatList(modifiers, Component.literal(", "),
                                modifier -> modifier.getName(false).withColor(modifier.color)));
                player.displayClientMessage(modifiersText, true);
            } else {
                if (!HMLModifiers.MODIFIERS.isEmpty()) {
                    player.displayClientMessage(
                            Component.translatable("announcement.star.no_modifiers")
                                    .withStyle(ChatFormatting.DARK_GRAY),
                            true);
                }
            }
        }
    }

    private static boolean addModifierAssignment(Map<UUID, HashSet<SREModifier>> modifierAssignments, UUID playerUuid,
            SREModifier modifier) {
        Set<SREModifier> playerModifiers = modifierAssignments.computeIfAbsent(playerUuid, k -> new HashSet<>());
        if (playerModifiers.contains(modifier)) {
            return false;
        }
        playerModifiers.add(modifier);
        return true;
    }

    /**
     * 把玩家身上与指定修饰符互斥的修饰符从临时分配表里剔除。
     *
     * <p>强制分配走的是「先收集、最后统一添加」的流程，
     * 所以这里剔除后，玩家身上就不会同时留下两个互斥修饰符
     * （体型类：tiny / tall / twin_children 等）。
     */
    private static void removeOpposingAssignments(Map<UUID, HashSet<SREModifier>> modifierAssignments, UUID playerUuid,
            SREModifier modifier) {
        removeOpposingAssignments(modifierAssignments, playerUuid, modifier, Set.of());
    }

    /**
     * 把玩家身上与指定修饰符互斥的修饰符从临时分配表里剔除，{@code kept} 里的修饰符除外。
     *
     * @param kept 不剔除的修饰符：绑定职业补发时传该玩家的强制修饰符，
     *             保证「强制优先于职业绑定」（冲突留给统一应用阶段由强制修饰符顶掉），
     *             传 {@code null} 或空集合表示「不保留任何修饰符」（强制分配的既有口径）
     */
    private static void removeOpposingAssignments(Map<UUID, HashSet<SREModifier>> modifierAssignments, UUID playerUuid,
            SREModifier modifier, Set<SREModifier> kept) {
        Set<SREModifier> playerModifiers = modifierAssignments.get(playerUuid);
        if (playerModifiers == null || playerModifiers.isEmpty() || modifier == null) {
            return;
        }
        playerModifiers.removeIf(other -> other != null && other != modifier && modifier.isOpposingModifier(other)
                && (kept == null || !kept.contains(other)));
    }

    /**
     * 修饰符在「统一应用」阶段的优先级：数值小的先应用，数值大的后应用。
     *
     * <p>互斥冲突由 {@code ModifierOpposingHelper} 按「后到者优先」在运行时兜底，
     * 所以优先级同时就是冲突时的胜负顺序：
     * <ol>
     * <li>0：随机分配、职业自带（{@code SRERole#onAssignedModifiers} 追加）等；</li>
     * <li>1：本局「绑定职业」补发的修饰符；</li>
     * <li>2：自身声明了「绑定修饰符」的来源修饰符 —— 它在 {@code ModifierAssigned} 事件里补发
     * 被绑定的修饰符，补发出来的修饰符要晚于同批随机修饰符才会赢；</li>
     * <li>3：强制修饰符（强制优先于随机分配与职业绑定修饰符）。</li>
     * </ol>
     *
     * <p>绑定类之所以必须排在随机类之后：绑定补发（{@code ModifierBindingHelper}）只检查
     * 「被绑定方与绑定来源」是否互斥，不会看玩家身上已有的随机修饰符；若绑定修饰符先应用，
     * 就会被后应用的互斥随机修饰符移除，表现为「绑定有概率失效」。
     *
     * @param mod        待应用的修饰符
     * @param playerUuid 正在应用的玩家
     * @param boundHere  该玩家本局由「绑定职业」补发的修饰符
     * @param forced     强制修饰符 → 被强制分配的玩家列表
     * @return 应用优先级（0–3）
     *
     * @apiNote 包内可见：供同包的顺序单元测试直接断言；运行时只经 {@code assignModifiers} 的排序使用。
     */
    static int applyPriority(SREModifier mod, UUID playerUuid, Set<SREModifier> boundHere,
            Map<SREModifier, List<UUID>> forced) {
        List<UUID> forcedPlayers = forced.get(mod);
        if (forcedPlayers != null && forcedPlayers.contains(playerUuid)) {
            return 3;
        }
        if (mod.boundModifiers != null && !mod.boundModifiers.isEmpty()) {
            return 2;
        }
        return boundHere.contains(mod) ? 1 : 0;
    }

    private static boolean canAssignModifierToPlayer(SREModifier modifier, ServerPlayer player,
            SREGameWorldComponent gameWorldComponent, Map<UUID, HashSet<SREModifier>> modifierAssignments,
            int maxModifiersPerPlayer) {
        UUID playerUuid = player.getUUID();
        if (getAssignedModifierCount(modifierAssignments, playerUuid) >= maxModifiersPerPlayer) {
            return false;
        }
        HashSet<SREModifier> playerModifiers = modifierAssignments.get(playerUuid);
        if (playerModifiers != null) {
            if (playerModifiers.contains(modifier)) {
                return false;
            }
            // 互斥修饰符：与互斥职业同一套声明方式（SREModifier#addTwoWayOpposingModifier）
            if (ModifierOpposingHelper.hasOpposingModifier(modifier, playerModifiers)) {
                return false;
            }
        }

        // 白名单填了却解析不出职业：按「谁都不能获得」处理，不能让限制静默失效变成全职业可刷
        if (modifier.canOnlyBeAppliedToUnresolved) {
            return false;
        }
        // 迷途船长（潜伏中的迷航者）：阵营判定按杀手记，但平民专属 / 杀手专属 / 按阵营划分的修饰符一律不发
        if (NavigatorRole.blocksTeamScopedModifier(player, modifier)) {
            return false;
        }
        var role = gameWorldComponent.getRole(player);
        // 阵营限制按玩家的实际阵营判定（潜伏中的迷途船长 = 杀手，不再被当成平民拿到远征队这类平民专属修饰符）
        var campRole = gameWorldComponent.getAllegianceRole(player);
        // 占位职业（自选 / 抢选模式的选职业阶段）：职业相关限制此刻无从判定，
        // 不能拿占位职业去判（否则白名单 / 黑名单 / 阵营限制在选完职业后就失效或误判），
        // 只放行完全没有职业或阵营限制、也没有绑定职业的修饰符。
        if (isPlaceholderRole(role)) {
            return isUnrestrictedByRole(modifier);
        }
        // 职业 / 阵营限制统一走 SREModifier#isApplicableTo（与强制修饰符、连锁配对、换职业清理同一口径）
        if (role == null) {
            // 职业未知（尚未落定 / 无职业）：只判与职业无关的限制，保持原有宽松行为
            return modifier.isTeamApplicable(null)
                    && !(modifier.killerOnly && !RoleTeam.isKiller((SRERole) null))
                    && !(modifier.civilianOnly && !RoleTeam.isInnocentCamp((SRERole) null))
                    && !(modifier.notVigilante && RoleTeam.isSheriff(null));
        }
        return modifier.isApplicableTo(role, campRole);
    }

    /** 占位职业：职业选择阶段尚未落定的玩家（见 {@code SpecialGameModeRoles#CUSTOM_PENDING}）。 */
    private static boolean isPlaceholderRole(SRERole role) {
        if (role == null || role.identifier() == null) {
            return false;
        }
        SRERole pending = SpecialGameModeRoles.CUSTOM_PENDING;
        return pending != null && pending.identifier() != null
                && role.identifier().equals(pending.identifier());
    }

    /**
     * 修饰符是否完全不看职业 / 阵营：没有任何职业或阵营限制，也没有绑定职业。
     *
     * <p>
     * 只在「职业还没落定」（占位职业）时用于放行——这类修饰符发给谁都不会让限制失效；
     * 但凡带职业 / 阵营限制或绑定职业的，都必须等职业落定后再分配。
     */
    private static boolean isUnrestrictedByRole(SREModifier modifier) {
        if (modifier == null) {
            return false;
        }
        if (modifier.canOnlyBeAppliedToUnresolved) {
            return false;
        }
        if (!modifier.boundRoles.isEmpty()) {
            return false;
        }
        if (modifier.canOnlyBeAppliedTo != null && !modifier.canOnlyBeAppliedTo.isEmpty()) {
            return false;
        }
        if (modifier.cannotBeAppliedTo != null && !modifier.cannotBeAppliedTo.isEmpty()) {
            return false;
        }
        if (!modifier.canOnlyBeAppliedToTeams.isEmpty() || !modifier.cannotBeAppliedToTeams.isEmpty()) {
            return false;
        }
        return !modifier.killerOnly && !modifier.civilianOnly && !modifier.notVigilante;
    }

    private static int getAssignedModifierCount(Map<UUID, HashSet<SREModifier>> modifierAssignments, UUID playerUuid) {
        Set<SREModifier> playerModifiers = modifierAssignments.get(playerUuid);
        return playerModifiers == null ? 0 : playerModifiers.size();
    }

    /**
     * 警长池抽不满时用于补位的保底职业。优先用谋杀模式的警卫，
     * 若它被职业启用管理禁用则退回基础义警；两者都禁用时返回 null（不强行分配被禁用的职业）。
     */
    private static SRERole vigilanteFallback() {
        if (ModRoles.SHERIFF != null && !SREDisableManager.isRoleDisabled(ModRoles.SHERIFF)) {
            return ModRoles.SHERIFF;
        }
        return SREDisableManager.isRoleDisabled(TMMRoles.VIGILANTE) ? null : TMMRoles.VIGILANTE;
    }

    /**
     * 统计一组职业实际占用的阵营槽位数。
     * occupiedRoleCount 小于等于 0 的职业不占槽位；大于 1 的职业按实际占位数计。
     */
    private static int getOccupiedSlotCount(Collection<SRERole> roles) {
        int slots = 0;
        for (SRERole role : roles) {
            if (role != null) {
                slots += Math.max(0, role.getOccupiedRoleCount());
            }
        }
        return slots;
    }

    public static List<RoleInstance> getAllRoles(int killerCount, int vigilanteCount, int neutralsCount, int playerSize,
            int forcedRoleSize) {
        return getAllRoles(killerCount, vigilanteCount, neutralsCount, playerSize, forcedRoleSize, List.of());
    }

    /**
     * 新的模块化角色分配方法
     * 处理强制角色、计算各类型角色数量、创建角色池、分配角色以及处理关联角色
     */
    public static List<RoleInstance> getAllRoles(int killerCount, int vigilanteCount, int neutralsCount, int playerSize,
            int forcedRoleSize, List<SRERole> forcedRoles) {
        return getAllRoles(killerCount, vigilanteCount, neutralsCount, playerSize, forcedRoleSize, forcedRoles, List.of());
    }

    public static List<RoleInstance> getAllRoles(int killerCount, int vigilanteCount, int neutralsCount, int playerSize,
            int forcedRoleSize, List<SRERole> forcedRoles, List<ServerPlayer> players) {
        return getAllRoles(killerCount, vigilanteCount, neutralsCount, playerSize, forcedRoleSize,
                ForcedRolePlanner.ForcedSet.of(forcedRoles), players);
    }

    /**
     * 新版入口：传入解析好的强制职业集合（主职业 + 绑定生成职业 + 互斥职业）。
     *
     * @param forcedRoleSize 已经被强制职业占用的位置数（= {@code forced.memberCount()}），
     *                        池子只需要再填满 {@code playerSize - forcedRoleSize} 个位置
     */
    public static List<RoleInstance> getAllRoles(int killerCount, int vigilanteCount, int neutralsCount, int playerSize,
            int forcedRoleSize, ForcedRolePlanner.ForcedSet forced, List<ServerPlayer> players) {
        // 警长池是限量池（每个职业默认只有 1 个名额），必须让警卫可重复抽取才能填满警长名额。
        // 必须在建池前设置：RoleAssignmentPool 会把 ROLE_MAX 快照进自己的 countMap，
        // 建池之后再改全局 ROLE_MAX 对本次分配无效；InitModRolesMax 每局也会把它重设回 1。
        if (vigilanteCount > 0) {
            Harpymodloader.setRoleMaximum(ModRoles.SHERIFF_ID, 100);
        }
        HarpyModLoaderConfig config = HarpyModLoaderConfig.HANDLER.instance();
        boolean enableCivilianInPool = config.enableCivilianInPool;
        RoleAssignmentPool killerPool = RoleAssignmentPool.create("Killer",
                role -> !Harpymodloader.VANNILA_ROLES.contains(role) &&
                        !role.isOtherModeRole() &&
                        !role.isNeutrals() && !role.isNeutralForKiller() &&
                        role.canUseKiller() &&
                        !role.isInnocent() &&
                        role != TMMRoles.CIVILIAN);
        RoleAssignmentPool vigilantePool = RoleAssignmentPool.create("Vigilante",
                role -> !Harpymodloader.VANNILA_ROLES.contains(role) &&
                        role.isVigilanteTeam() && !role.isOtherModeRole());
        // 中立池
        RoleAssignmentPool neutralsPool = RoleAssignmentPool.create("Neutrals",
                role -> (!Harpymodloader.VANNILA_ROLES.contains(role) &&
                        !role.isOtherModeRole() &&
                        ((!role.canUseKiller() &&
                                !role.isInnocent())
                                || role.isNeutrals())
                        &&
                        role != TMMRoles.CIVILIAN));
        // 平民池（只包含真正的"平民"角色，例如医生等）
        // 当 enableCivilianInPool 开启时，允许 sre:civilian 进入池中
        RoleAssignmentPool civilianPool = RoleAssignmentPool.create("Civilian",
                role -> !Harpymodloader.VANNILA_ROLES.contains(role) &&
                        !role.isOtherModeRole() &&
                        !role.isVigilanteTeam() &&
                        !role.canUseKiller() &&
                        !role.isNeutrals() &&
                        role.isInnocent() &&
                        (enableCivilianInPool || role != TMMRoles.CIVILIAN));
        // 如果开启 civilian 进池，设置最大数量为 1
        if (enableCivilianInPool) {
            Harpymodloader.setRoleMaximum(TMMRoles.CIVILIAN.getIdentifier(), 1);
        }
        for (RoleAssignmentPool pool : List.of(killerPool, vigilantePool, neutralsPool, civilianPool)) {
            pool.prioritizeCards(players);
        }
        return getAllRoles(killerCount, vigilanteCount, neutralsCount, playerSize, forcedRoleSize, killerPool,
                neutralsPool, vigilantePool, civilianPool, true, forced);
    }

    public static List<RoleInstance> getAllRoles(int killerCount, int vigilanteCount, int neutralsCount, int playerSize,
            int forcedRoleSize, RoleAssignmentPool killerPool, RoleAssignmentPool neutralsPool,
            RoleAssignmentPool vigilantePool, RoleAssignmentPool civilianPool, boolean haveOccupationRoles) {
        return getAllRoles(killerCount, vigilanteCount, neutralsCount, playerSize, forcedRoleSize, killerPool,
                neutralsPool, vigilantePool, civilianPool, haveOccupationRoles, ForcedRolePlanner.ForcedSet.empty());
    }

    public static List<RoleInstance> getAllRoles(int killerCount, int vigilanteCount, int neutralsCount, int playerSize,
            int forcedRoleSize, RoleAssignmentPool killerPool, RoleAssignmentPool neutralsPool,
            RoleAssignmentPool vigilantePool, RoleAssignmentPool civilianPool, boolean haveOccupationRoles,
            List<SRERole> forcedRoles) {
        return getAllRoles(killerCount, vigilanteCount, neutralsCount, playerSize, forcedRoleSize, killerPool,
                neutralsPool, vigilantePool, civilianPool, haveOccupationRoles, forcedRoles, 10);
    }

    /**
     * 新版入口：传入解析好的强制职业集合（主职业 + 绑定生成职业 + 互斥职业）。
     */
    public static List<RoleInstance> getAllRoles(int killerCount, int vigilanteCount, int neutralsCount, int playerSize,
            int forcedRoleSize, RoleAssignmentPool killerPool, RoleAssignmentPool neutralsPool,
            RoleAssignmentPool vigilantePool, RoleAssignmentPool civilianPool, boolean haveOccupationRoles,
            ForcedRolePlanner.ForcedSet forced) {
        return getAllRoles(killerCount, vigilanteCount, neutralsCount, playerSize, forcedRoleSize, killerPool,
                neutralsPool, vigilantePool, civilianPool, haveOccupationRoles, forced, 10);
    }

    /**
     * 新的模块化角色分配方法
     * 处理强制角色、计算各类型角色数量、创建角色池、分配角色以及处理关联角色
     */
    public static List<RoleInstance> getAllRoles(int killerCount, int vigilanteCount, int neutralsCount, int playerSize,
            int forcedRoleSize, RoleAssignmentPool killerPool, RoleAssignmentPool neutralsPool,
            RoleAssignmentPool vigilantePool, RoleAssignmentPool civilianPool, boolean haveOccupationRoles,
            List<SRERole> forcedRoles,
            int maxDepth) {
        // 旧的外部池入口供非谋杀模式（门）和局部递归补抽使用，playerSize 不是实际参局人数。
        return getAllRoles(killerCount, vigilanteCount, neutralsCount, playerSize, forcedRoleSize, killerPool,
                neutralsPool, vigilantePool, civilianPool, haveOccupationRoles,
                ForcedRolePlanner.ForcedSet.of(forcedRoles), maxDepth, 0);
    }

    /**
     * 新的模块化角色分配方法
     * 处理强制角色、计算各类型角色数量、创建角色池、分配角色以及处理关联角色
     */
    public static List<RoleInstance> getAllRoles(int killerCount, int vigilanteCount, int neutralsCount, int playerSize,
            int forcedRoleSize, RoleAssignmentPool killerPool, RoleAssignmentPool neutralsPool,
            RoleAssignmentPool vigilantePool, RoleAssignmentPool civilianPool, boolean haveOccupationRoles,
            ForcedRolePlanner.ForcedSet forced,
            int maxDepth) {
        return getAllRoles(killerCount, vigilanteCount, neutralsCount, playerSize, forcedRoleSize, killerPool,
                neutralsPool, vigilantePool, civilianPool, haveOccupationRoles, forced, maxDepth, playerSize);
    }

    /** 单选轮抽会增加候选，人数门槛必须使用实际参局人数而不是池容量。 */
    public static List<RoleInstance> getAllRoles(int killerCount, int vigilanteCount, int neutralsCount, int playerSize,
            int forcedRoleSize, RoleAssignmentPool killerPool, RoleAssignmentPool neutralsPool,
            RoleAssignmentPool vigilantePool, RoleAssignmentPool civilianPool, boolean haveOccupationRoles,
            ForcedRolePlanner.ForcedSet forced, int maxDepth, int participants) {
        ForcedRolePlanner.ForcedSet forcedSet = forced == null ? ForcedRolePlanner.ForcedSet.empty() : forced;
        // 第一步，减少强制职业
        for (var role : forcedSet.primaries()) {
            if (role.isKiller()) {
                killerPool.removeRoleCount(role, 1);
            } else if (role.isNeutrals()) {
                neutralsPool.removeRoleCount(role, 1);
            } else if (role.isVigilanteTeam()) {
                vigilantePool.removeRoleCount(role, 1);
            } else {
                civilianPool.removeRoleCount(role, 1);
            }
        }
        // 绑定生成的职业：已经随主职业进池，不能再从池子里自然抽到一份
        for (var role : forcedSet.companions()) {
            excludeFromAllPools(role, killerPool, neutralsPool, vigilantePool, civilianPool);
        }
        // 与强制职业互斥的职业：不能与强制职业同局出现
        for (var role : forcedSet.opposing()) {
            excludeFromAllPools(role, killerPool, neutralsPool, vigilantePool, civilianPool);
        }
        // 第二步：创建角色池并分配角色
        // 杀手池
        if (playerSize - forcedRoleSize <= 0)
            return GameplayExtensionEvents.ROLE_POOL_RESULT.invoker().apply(List.of());
        List<SRERole> assignedKillers = killerPool.selectRoles(killerCount);

        // 警卫的重复上限已在 6 参数重载建池前设置；此处再改 ROLE_MAX 对本局池无效。
        List<SRERole> assignedVigilantes = vigilantePool.selectRoles(vigilanteCount);

        NeutralRoleDraw neutralDraw = haveOccupationRoles
                ? NeutralRoleDraw.forRound(participants, neutralsCount, forcedSet) : null;
        // 小局仍按原顺序抽；大局先等杀手、警长（含零占位补抽）确定，再预留他们绑定的中立。
        List<SRERole> assignedNatures = neutralDraw == null ? neutralsPool.selectRoles(neutralsCount) : new ArrayList<>();

        // 处理 setOccupiedRoleCount(0) 的职业：这些职业不占用原有杀手/中立/警长名额，
        // 而是替换一个平民位。统计各阵营中 occupied=0 的数量，额外补充同阵营职业并减少平民数。
        // 注意：平民（非警长阵营）不应该设置 occupiedRoleCount(0)，此处做安全兜底改为1，避免平民自己"替换"平民。
        long zeroKillers = assignedKillers.stream().filter(r -> r.getOccupiedRoleCount() <= 0).count();
        long zeroVigilantes = assignedVigilantes.stream().filter(r -> r.getOccupiedRoleCount() <= 0).count();
        long zeroNeutrals = assignedNatures.stream().filter(r -> r.getOccupiedRoleCount() <= 0).count();

        if (zeroKillers > 0) {
            assignedKillers.addAll(killerPool.selectRoles((int) zeroKillers));
        }
        if (zeroVigilantes > 0) {
            assignedVigilantes.addAll(vigilantePool.selectRoles((int) zeroVigilantes));
        }
        if (neutralDraw == null && zeroNeutrals > 0) {
            assignedNatures.addAll(neutralsPool.selectRoles((int) zeroNeutrals));
        }

        // 保底：警长职业被禁用 / 数量上限耗尽时 selectRoles 会静默少抽，
        // 缺额随后会被算进 civilianCount 变成平民，使警长阵营少于目标。
        // 按“占用槽位数”而不是“角色实例数”补满：独裁者等职业一人占 2 位，
        // 若按实例数补会把本来已经占满的 2 位误判为缺 1 位，多补一个警卫。
        int assignedVigilanteSlots = getOccupiedSlotCount(assignedVigilantes);
        SRERole fallbackVigilante = assignedVigilanteSlots < vigilanteCount ? vigilanteFallback() : null;
        int fallbackSlots = fallbackVigilante == null ? 0 : Math.max(1, fallbackVigilante.getOccupiedRoleCount());
        while (fallbackVigilante != null && fallbackSlots > 0 && assignedVigilanteSlots < vigilanteCount) {
            assignedVigilantes.add(fallbackVigilante);
            assignedVigilanteSlots += fallbackSlots;
        }
        List<SRERole> specialRoles = new ArrayList<>(assignedKillers);
        specialRoles.addAll(assignedVigilantes);
        if (neutralDraw != null) {
            int room = playerSize - forcedRoleSize - NeutralRoleDraw.playerCount(specialRoles);
            assignedNatures.addAll(neutralDraw.select(neutralsPool, specialRoles, room));
        }

        // ===== 领袖特判 =====
        // 领袖需要一个「能被它招募」的职业作为追随者，即：
        // 1) 非杀手方中立（type 2，排除 isInnocent / canUseKiller / 亡命徒 / 假史蒂夫 / 非教父的 mafia 家族）；
        // 2) 其中「好人方中立」（isNeutralForInnocent）只有失忆患者(amnesiac)与初学者(initiate)可被招募，
        // 其余好人方中立职业一律不可。
        // 若本次抽选出的中立职业中，除领袖外没有任何可招募对象，说明本局领袖必然空放技能，
        // 将其从池中移除，并补抽等量的中立职业（排除领袖），保证中立名额数量不变。
        // 分组池在抽取时已按原配额处理领袖及补抽。以下保留小局的原有规则。
        long leaderDrawn = neutralDraw != null ? 0 : assignedNatures.stream()
                .filter(r -> ForcedRolePlanner.isLeaderRole(r) && ModRoles.LEADER_ID.equals(r.identifier())).count();
        if (leaderDrawn > 0) {
            boolean hasRecruitableNeutral = assignedNatures.stream()
                    .anyMatch(r -> r != null && !ModRoles.LEADER_ID.equals(r.identifier())
                            && org.agmas.noellesroles.game.roles.neutral.leader.LeaderFollowerEffects
                                    .isRecruitableRole(r));
            if (!hasRecruitableNeutral) {
                assignedNatures.removeIf(r -> r != null && ModRoles.LEADER_ID.equals(r.identifier()));
                assignedNatures.addAll(neutralsPool.selectRoles((int) leaderDrawn,
                        r -> r != null && !ModRoles.LEADER_ID.equals(r.identifier())));
            }
        }

        // ===== safe 模式强制领袖 =====
        // 领袖的规则是「场上必须有可被招募的中立才会登场」。
        // safe 模式下这条规则同样适用：不满足就整条强制领袖作废（不是给它安排追随者）。
        // 作废后把领袖占用的名额还给中立池，并让池子多填一个位置，
        // 这样被作废的玩家仍然能正常拿到职业，池子里也不会多出空缺。
        int effectiveForcedRoleSize = forcedRoleSize;
        if (!forcedSet.safePrimaries().isEmpty()) {
            boolean hasRecruitableNeutral = neutralDraw != null
                    ? neutralDraw.hasRecruit(assignedNatures) || neutralDraw.hasRecruit(specialRoles)
                    : assignedNatures.stream()
                    .anyMatch(r -> r != null && !ModRoles.LEADER_ID.equals(r.identifier())
                            && org.agmas.noellesroles.game.roles.neutral.leader.LeaderFollowerEffects
                                    .isRecruitableRole(r));
            if (!hasRecruitableNeutral) {
                for (SRERole safePrimary : forcedSet.safePrimaries()) {
                    if (!ForcedRolePlanner.isLeaderRole(safePrimary) || forcedSet.isVoided(safePrimary)) {
                        continue;
                    }
                    forcedSet.markVoided(safePrimary);
                    int slots = Math.max(1, ForcedRolePlanner.slotCount(safePrimary));
                    if (neutralDraw == null) {
                        assignedNatures.addAll(neutralsPool.selectRoles(slots,
                                r -> r != null && !ModRoles.LEADER_ID.equals(r.identifier())));
                    } else {
                        neutralDraw.release(safePrimary);
                        neutralsPool.excludeRole(safePrimary);
                        List<SRERole> retained = new ArrayList<>(specialRoles);
                        retained.addAll(assignedNatures);
                        int room = playerSize - effectiveForcedRoleSize + 1 - NeutralRoleDraw.playerCount(retained);
                        assignedNatures.addAll(neutralDraw.select(neutralsPool, retained, room));
                    }
                    effectiveForcedRoleSize -= 1;
                    Harpymodloader.LOGGER.warn("[ForceRole] safe 强制职业 {} 场上没有可被招募的中立，已作废",
                            safePrimary.identifier().toString());
                }
            }
        }

        // 第三步：计算平民数量（只分配基础非平民角色，不包含补充的平民角色）
        specialRoles.addAll(assignedNatures);
        int assignedSpecialCount = neutralDraw == null ? specialRoles.size() : NeutralRoleDraw.playerCount(specialRoles);
        int civilianCount = playerSize - assignedSpecialCount - effectiveForcedRoleSize;

        civilianPool.setIgnoreRoleOccupiedCount(true);
        List<SRERole> assignedCivilians = civilianPool.selectRoles(civilianCount);

        // 平民（非警长阵营）如果设置了 setOccupiedRoleCount(0)，兜底改为1，避免平民自身触发"替换平民"逻辑
        for (SRERole civilian : assignedCivilians) {
            if (!civilian.isVigilanteTeam() && civilian.getOccupiedRoleCount() <= 0) {
                civilian.setOccupiedRoleCount(1);
            }
        }

        // 第四步：合并所有分配的角色（包括处理关联角色）
        List<SRERole> allRoles = new ArrayList<>(specialRoles);
        allRoles.addAll(assignedCivilians);

        // 展开关联角色
        List<RoleInstance> roleInstantList = new ArrayList<>();
        // Put requested roles first for opposing-role resolution, and last for ordinary
        // companion replacement (below). The existing rules still decide conflicts.
        java.util.function.Predicate<SRERole> requested = r -> List.of(killerPool, vigilantePool, neutralsPool, civilianPool)
                .stream().anyMatch(pool -> pool.isCardRequested(r));
        allRoles.sort(Comparator.comparing((SRERole r) -> !requested.test(r)));

        for (SRERole role : allRoles) {
            roleInstantList.add(new RoleInstance(UUID.randomUUID(), role));
        }

        // 不展开，仅在父级展开
        List<RoleInstance> newRoleInstantList = RoleAssignmentManager.removeOpposingJobs(roleInstantList, killerPool,
                neutralsPool,
                vigilantePool, civilianPool, false, maxDepth, neutralDraw);
        List<RoleInstance> resultRoleInstances = newRoleInstantList;
        if (haveOccupationRoles) {
            newRoleInstantList.sort(Comparator.comparing(instance -> requested.test(instance.role())));
            Set<ResourceLocation> protectedRoleIds = new HashSet<>();
            for (RoleInstance inst : newRoleInstantList) {
                SRERole r = inst.role();
                if (r != null && requested.test(r)) {
                    protectedRoleIds.add(r.identifier());
                    for (SRERole comp : Harpymodloader.getOccupationRoles(r)) {
                        if (comp != null) {
                            protectedRoleIds.add(comp.identifier());
                        }
                    }
                }
            }
            resultRoleInstances = RoleAssignmentManager.expandWithCompanionRoles(newRoleInstantList, protectedRoleIds,
                    neutralDraw != null);
        }
        int needCivilian = (playerSize - effectiveForcedRoleSize) - resultRoleInstances.size();
        if (needCivilian > 0) {
            // 绑定职业展开时，若 companion 的 occupiedRoleCount > 1，会按槽位数释放多个实例、
            // 却只加入 1 个 companion（如 MA_CHEN_XU -> GUEST_GHOST 释放 2 加 1），
            // 在这里留下名额缺口。按其它阵营的补位惯例，应从平民池补真正的平民阵营职业，
            // 而不是直接回退成裸的“平民”。
            List<SRERole> extraCivilians = civilianPool.selectRoles(needCivilian);
            for (SRERole role : extraCivilians) {
                resultRoleInstances.add(new RoleInstance(UUID.randomUUID(), role));
            }
            // 平民池确实被抽空时才退回裸平民，避免玩家没有职业。
            for (int i = extraCivilians.size(); i < needCivilian; i++) {
                resultRoleInstances.add(new RoleInstance(UUID.randomUUID(), TMMRoles.CIVILIAN));
            }
        }
        // 绑定生成的职业：随强制职业一起进池（主职业已经占给被强制的玩家，
        // 绑定职业由剩下的玩家扮演）。forcedRoleSize 已经把它们算进去了，
        // 所以这里只补实例、不再补名额。
        for (SRERole companion : forcedSet.companions()) {
            resultRoleInstances.add(new RoleInstance(UUID.randomUUID(), companion));
        }
        return GameplayExtensionEvents.ROLE_POOL_RESULT.invoker().apply(resultRoleInstances);
    }

    /** 把职业从所有池子里彻底剔除（互斥职业、绑定生成的职业）。 */
    private static void excludeFromAllPools(SRERole role, RoleAssignmentPool killerPool,
            RoleAssignmentPool neutralsPool, RoleAssignmentPool vigilantePool, RoleAssignmentPool civilianPool) {
        if (role == null)
            return;
        killerPool.excludeRole(role);
        neutralsPool.excludeRole(role);
        vigilantePool.excludeRole(role);
        civilianPool.excludeRole(role);
    }

    private static Map<Player, SRERole> assignRolesToPlayers(ServerLevel serverWorld, List<ServerPlayer> players) {
        Map<Player, SRERole> roleAssignments = new HashMap<>();
        for (Player player : players) {
            roleAssignments.put(player, null);
        }

        // 第一步：处理强制分配的角色
        Map<UUID, SRERole> forcedRolesMap = new HashMap<>(Harpymodloader.FORCED_MODDED_ROLE);
        int killerCount = RoleCountManager.getKillerCount(players.size());
        int vigilanteCount = RoleCountManager.getVigilanteCount(players.size());
        // 本局警长阵营的目标总数（强制分配的警长也算在内），用于收尾校验。
        final int targetVigilantes = vigilanteCount;
        int neutralsCount = RoleCountManager.getNeutralCount(players.size());

        // 强制职业解析：
        // 1) 展开绑定生成链（爆炸狂 → 护士、祈月者 → 摘星者、迷航者 → 船长）；
        // 2) 按真实占位扣减阵营名额（迪奥 2 位、教父 3 位、迷失杀手 0 位）；
        // 3) safe 模式下校验地图条件与领袖条件，不满足则整条强制职业作废。
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(serverWorld);
        String mapName = areas != null ? areas.mapName : null;
        AreasSettings areasSettings = areas != null ? areas.areasSettings : null;
        Map<UUID, SRERole> applicableForcedRoles = new HashMap<>();
        for (Map.Entry<UUID, SRERole> entry : forcedRolesMap.entrySet()) {
            Player player = serverWorld.getPlayerByUUID(entry.getKey());
            if (player != null && players.contains(player) && entry.getValue() != null) {
                applicableForcedRoles.put(entry.getKey(), entry.getValue());
            }
        }
        ForcedRolePlanner.ForcedSet forcedSet = ForcedRolePlanner.resolve(applicableForcedRoles, mapName,
                areasSettings, players.size());
        for (SRERole dropped : forcedSet.dropped()) {
            Harpymodloader.LOGGER.warn("[ForceRole] 强制职业 {} 在本局地图/条件下不满足，已忽略（safe 模式）",
                    dropped.identifier().toString());
        }
        // 生效的强制职业直接分给对应玩家
        for (Map.Entry<UUID, SRERole> entry : forcedSet.applied().entrySet()) {
            Player player = serverWorld.getPlayerByUUID(entry.getKey());
            if (player != null && players.contains(player)) {
                roleAssignments.put(player, entry.getValue());
            }
        }
        // 按真实占位扣减名额：强制职业本身也可能占用多个名额，
        // 必须按 occupiedRoleCount 扣减，否则会再抽一个同阵营职业把多占的位补回来；
        // 绑定生成的职业同样要占位（摘星者一人占 2 个警长位）。
        // occupiedRoleCount <= 0 的职业（迷失杀手）不占位置，不扣减名额。
        killerCount -= forcedSet.killerSlots();
        vigilanteCount -= forcedSet.vigilanteSlots();
        neutralsCount -= forcedSet.neutralSlots();

        // 确保数量不为负数
        killerCount = Math.max(0, killerCount);
        vigilanteCount = Math.max(0, vigilanteCount);
        neutralsCount = Math.max(0, neutralsCount);

        List<RoleInstance> expandedRoles = getAllRoles(killerCount, vigilanteCount, neutralsCount, players.size(),
                forcedSet.memberCount(), forcedSet, players);

        // safe 模式的强制职业被作废（例如领袖场上没有可被招募的中立）：
        // 该玩家改回正常流程，由职业池分配
        for (Map.Entry<UUID, SRERole> entry : forcedSet.applied().entrySet()) {
            if (!forcedSet.isVoided(entry.getValue())) {
                continue;
            }
            Player player = serverWorld.getPlayerByUUID(entry.getKey());
            if (player != null && players.contains(player)) {
                roleAssignments.put(player, null);
            }
        }

        RandomSource random = serverWorld.random;
        // 第五步：为未分配的玩家分配角色
        List<ServerPlayer> unassignedPlayers = new ArrayList<>();
        for (ServerPlayer player : players) {
            if (roleAssignments.get(player) == null) {
                unassignedPlayers.add(player);
            }
        }
        // 保底
        for (var p : players) {
            if (PlayerRoleWeightManager.ForcePlayerTeam.containsKey(p.getUUID())
                    || FactionCardForcing.hasPending(p.getUUID()))
                continue;
            var manager = PlayerRoleWeightManager.playerWeights.get(p.getUUID());
            if (manager != null) {
                if (manager.getStreakCount() >= random.nextInt(4, 7)) {
                    int highestWeightType = PlayerRoleWeightManager.getHighestScoredType(p.getUUID());
                    if (highestWeightType == manager.getLastAssignedFactionGroup())
                        continue;
                    PlayerRoleWeightManager.forceTeam(p.getUUID(), highestWeightType, ForceTeamType.ROLE_WEIGHTS);
                }
            }
        }
        // 创建权重分布用于分配展开后的角色
        List<Map.Entry<RoleInstance, Float>> roleWeights = new ArrayList<>();

        for (var role : expandedRoles) {
            roleWeights.add(new AbstractMap.SimpleEntry<>(role,
                    HarpyModLoaderConfig.HANDLER.instance().roleWeights.getOrDefault(role.role().identifier(), 1f)));
        }
        Collections.shuffle(roleWeights);
        final var collect = roleWeights
                .stream()
                .collect(Collectors.toMap(
                        a -> a.getKey(),
                        a -> a.getValue(),
                        (existing, replacement) -> existing, // 如果键重复，保留第一个值
                        LinkedHashMap::new));
        var hashMap = new LinkedHashMap<>(collect);
        // Reserve the actual, already expanded role instances before faction/random assignment.
        var finalRoster = new ArrayList<SRERole>(forcedSet.members());
        expandedRoles.forEach(instance -> finalRoster.add(instance.role()));
        List<ServerPlayer> shuffledForCards = new ArrayList<>(unassignedPlayers);
        Collections.shuffle(shuffledForCards);
        for (ServerPlayer player : shuffledForCards) {
            RoleInstance match = FactionCardForcing.findAvailableTarget(player.getUUID(), hashMap.keySet(), finalRoster, serverWorld, players.size());
            if (match == null) {
                FactionCardForcing.handleRoleFailure(player, player.getUUID());
                continue;
            }
            hashMap.remove(match);
            roleAssignments.put(player, match.role());
            unassignedPlayers.remove(player);
            forcedRolesMap.put(player.getUUID(), match.role()); // protect against final vigilante fallback
            ProgressionDataManager.onRoleAssigned(player, match.role());
        }
        {
            var roleSelectors = new HashMap<Integer, RoleWeightedUtil>();
            {
                var roleIdToRoleMaps = new HashMap<Integer, HashMap<RoleInstance, Float>>();
                for (var entry : hashMap.entrySet()) {
                    var role = entry.getKey();
                    Float roleWeight = entry.getValue();
                    int roleType = PlayerRoleWeightManager.getRoleType(role.role());
                    if (!roleIdToRoleMaps.containsKey(roleType)) {
                        roleIdToRoleMaps.put(roleType, new HashMap<>());
                    }
                    roleIdToRoleMaps.get(roleType).put(role, roleWeight);
                }
                for (var entry : roleIdToRoleMaps.entrySet()) {
                    roleSelectors.putIfAbsent(entry.getKey(), new RoleWeightedUtil(entry.getValue()));
                }
            }
            {
                // 分配forceTeam：handleForceFailure 会删除 ForcePlayerTeam 中的条目，
                // 必须遍历快照，否则直接迭代原 Map 会抛 ConcurrentModificationException
                for (var entry : new ArrayList<>(PlayerRoleWeightManager.ForcePlayerTeam.entrySet())) {
                    UUID playerUid = entry.getKey();
                    var selectedPlayer = unassignedPlayers.stream().filter((p) -> p.getUUID().equals(playerUid))
                            .findFirst().orElse(null);
                    if (selectedPlayer == null)
                        continue;
                    var forceTeamInfo = entry.getValue();
                    int roleType = forceTeamInfo.roleType();
                    var roleSelector = roleSelectors.get(roleType);
                    if (roleSelector == null)
                        continue;
                    RoleInstance roleInstant = roleSelector.selectRandomKeyBasedOnWeightsAndRemoved();
                    SRERole selectedRole = null;
                    if (roleInstant != null) {
                        hashMap.remove(roleInstant);
                        selectedRole = roleInstant.role();
                        roleAssignments.put(selectedPlayer, selectedRole);
                        unassignedPlayers.remove(selectedPlayer);
                        Harpymodloader.LOGGER.debug(
                                "Assign player [{}] to {} ({})",
                                playerUid, selectedRole.getIdentifier().toString(),
                                roleType);
                    } else {
                        // 阵营卡统一处理：退卡 / 提示都在 FactionCardForcing，模式不再各写一份
                        FactionCardForcing.handleForceFailure(selectedPlayer, playerUid, roleType,
                                forceTeamInfo.type());
                    }
                }
            }
        }
        RoleWeightedUtil roleSelector = new RoleWeightedUtil(hashMap);
        // 分配展开后的角色给未分配的玩家

        Collections.shuffle(unassignedPlayers);
        while (unassignedPlayers.size() > 0 && roleSelector.size() > 0) {
            RoleInstance roleInstant = roleSelector.selectRandomKeyBasedOnWeightsAndRemoved();
            SRERole selectedRole = null;
            if (roleInstant != null) {
                selectedRole = roleInstant.role();
            }
            if (selectedRole != null) {
                int selectedRoleType = PlayerRoleWeightManager.getRoleType(selectedRole);
                Player selectedPlayer = pickPlayerWithProgressBias(serverWorld, unassignedPlayers, selectedRoleType, selectedRole);
                if (selectedPlayer != null) {
                    unassignedPlayers.remove(selectedPlayer);
                    roleAssignments.put(selectedPlayer, selectedRole);
                    ProgressionDataManager.onRoleAssigned((ServerPlayer) selectedPlayer, selectedRole);
                }
            }
        }
        for (var up : unassignedPlayers) {
            // 职业不够分配平民
            roleAssignments.put(up, TMMRoles.CIVILIAN);
            ProgressionDataManager.onRoleAssigned((ServerPlayer) up, TMMRoles.CIVILIAN);
        }

        // 最终兜底：对立职业移除、关联角色替换、池耗尽等都可能把已抽到的警长换回平民。
        // 按本局目标的“占用槽位数”校验：独裁者/摘星者一人占 2 位，6 位目标配上两个这类职业
        // 只需要 4 名警长玩家，不能按玩家数再补到 6 人。
        List<SRERole> assignedVigilanteRoles = roleAssignments.values().stream()
                .filter(role -> role != null && role.isVigilanteTeam())
                .toList();
        int vigilanteSlots = getOccupiedSlotCount(assignedVigilanteRoles);
        SRERole fallbackVigilante = vigilanteFallback();
        int fallbackSlots = fallbackVigilante == null ? 0 : Math.max(1, fallbackVigilante.getOccupiedRoleCount());
        if (vigilanteSlots < targetVigilantes && fallbackVigilante != null && fallbackSlots > 0) {
            List<Player> candidates = new ArrayList<>();
            for (Map.Entry<Player, SRERole> entry : roleAssignments.entrySet()) {
                SRERole role = entry.getValue();
                if (role == null || !role.isInnocent() || role.isVigilanteTeam()) {
                    continue;
                }
                if (forcedRolesMap.containsKey(entry.getKey().getUUID())) {
                    continue;
                }
                if (role == TMMRoles.CIVILIAN) {
                    candidates.add(0, entry.getKey());
                } else {
                    candidates.add(entry.getKey());
                }
            }
            int filledPlayers = 0;
            int filledSlots = 0;
            for (Player player : candidates) {
                if (vigilanteSlots >= targetVigilantes) {
                    break;
                }
                roleAssignments.put(player, fallbackVigilante);
                vigilanteSlots += fallbackSlots;
                filledSlots += fallbackSlots;
                filledPlayers++;
            }
            Harpymodloader.LOGGER.warn(
                    "[RoleAssignment] Vigilante slots below target: expected {}, got {}, filled {} player(s) / {} slot(s) with {}",
                    targetVigilantes, getOccupiedSlotCount(assignedVigilanteRoles), filledPlayers, filledSlots,
                    fallbackVigilante.identifier());
        }
        return roleAssignments;
    }

    public static Player pickPlayerWithProgressBias(ServerLevel serverWorld, List<ServerPlayer> unassignedPlayers,
            int selectedRoleType) {
        return PlayerRoleAssigner.pickByInverseWeight(unassignedPlayers, selectedRoleType);
    }

    /**
     * Legacy weighted selection for remaining players after exact card reservations.
     */
    public static Player pickPlayerWithProgressBias(ServerLevel serverWorld, List<ServerPlayer> unassignedPlayers,
            int selectedRoleType, SRERole role) {
        return PlayerRoleAssigner.pickByInverseWeight(unassignedPlayers, selectedRoleType,
                role == null ? null : role.identifier());
    }

    @Override
    public void tickServerGameLoop(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent) {
        super.tickServerGameLoop(serverWorld, gameWorldComponent);
        if (gameWorldComponent.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE) {
            return;
        }
        GameUtils.WinStatus winStatus = GameUtils.WinStatus.NONE;

        boolean civilianAlive = false;
        boolean killerAlive = false;
        boolean anyAlive = false;
        // 时停（tickRateManager 冻结）期间暂停被动收入，但存活扫描必须无条件执行。
        // 旧写法把整段扫描包在时停门控里，冻结期间三个标志恒为 false，
        // 会被下方判定误读成「场上无人存活」，直接把对局判成 NO_PLAYER（无人获胜）并结束。
        boolean pausePassiveIncome = shouldPausePassiveMoneyGiven(serverWorld);
        for (ServerPlayer player : serverWorld.players()) {
            if (!pausePassiveIncome) {
                // passive money
                if (gameWorldComponent.canAutoAddMoney(player)) {
                    Integer balanceToAdd = GameConstants.getPassiveMoneyTicker().apply(serverWorld.getGameTime());
                    if (balanceToAdd > 0) {
                        // 金币账本：被动收入
                        org.agmas.noellesroles.game.economy.MoneyFlow.recordIncome(player,
                                org.agmas.noellesroles.game.economy.MoneyFlow.IncomeType.PASSIVE, balanceToAdd);
                        SREPlayerShopComponent.KEY.get(player).addToBalance(balanceToAdd);
                    }
                }
                // passive minigame token（被动游戏币收入：每次自然增加 1 枚游戏币）
                if (gameWorldComponent.canAutoAddMiniGameToken(player)) {
                    Integer tokensToAdd = GameConstants.getPassiveMiniGameTokenTicker()
                            .apply(serverWorld.getGameTime());
                    if (tokensToAdd > 0)
                        SREPlayerMinigameTaskComponent.KEY.get(player).addTokens(tokensToAdd);
                }
                if (gameWorldComponent.isRole(player, TMMRoles.VIGILANTE)
                        && !GameUtils.isPlayerEliminated(player)
                        && serverWorld.getGameTime() % VIGILANTE_PASSIVE_MONEY_INTERVAL_TICKS == 0) {
                    // 金币账本：警长被动收入
                    org.agmas.noellesroles.game.economy.MoneyFlow.recordIncome(player,
                            org.agmas.noellesroles.game.economy.MoneyFlow.IncomeType.PASSIVE,
                            VIGILANTE_PASSIVE_MONEY_AMOUNT);
                    SREPlayerShopComponent.KEY.get(player).addToBalance(VIGILANTE_PASSIVE_MONEY_AMOUNT);
                }
            }

            // check if some civilians are still alive
            if (gameWorldComponent.canIncreaseSurvivingInnocents(player) && !GameUtils.isPlayerEliminated(player)) {
                civilianAlive = true;
            }
            if (gameWorldComponent.canIncreaseSurvivingKillers(player) && !GameUtils.isPlayerEliminated(player)) {
                killerAlive = true;
            }
            if (GameUtils.isPlayerAliveAndSurvival(player)) {
                anyAlive = true;
            }
        }

        // 保险：时停/会议期间死亡与时间推进都被冻结，扫描为空只可能是瞬时异常状态，
        // 不应据此结束对局；解冻后的下一个 tick 会重新正常判定。
        if (pausePassiveIncome && !anyAlive) {
            return;
        }

        // check killer win condition (killed all civilians)
        if (!anyAlive) {
            winStatus = GameUtils.WinStatus.NO_PLAYER;
        } else if (!civilianAlive) {
            winStatus = GameUtils.WinStatus.KILLERS;
        } else if (!killerAlive) {
            winStatus = GameUtils.WinStatus.PASSENGERS;
        }

        // 检查场上是否存在亡命徒
        if (winStatus != GameUtils.WinStatus.NONE) {
            boolean hasLooseEndAlive = false;
            ServerPlayer lastLooseEnd = null;
            int looseEndCount = 0;

            for (ServerPlayer player : serverWorld.players()) {
                if (gameWorldComponent.isRole(player, TMMRoles.LOOSE_END)
                        && !GameUtils.isPlayerEliminated(player)) {
                    hasLooseEndAlive = true;
                    looseEndCount++;
                    lastLooseEnd = player;
                }
            }

            // 如果只有一名亡命徒存活，且没有其他存活玩家，触发亡命徒获胜
            if (hasLooseEndAlive && looseEndCount == 1 && lastLooseEnd != null) {
                // 检查是否有其他非亡命徒的存活玩家
                boolean hasOtherAlive = false;
                for (ServerPlayer player : serverWorld.players()) {
                    if (!gameWorldComponent.isRole(player, TMMRoles.LOOSE_END)
                            && !GameUtils.isPlayerEliminated(player)
                            && !io.wifi.starrailexpress.api.VictoryExclusionApi.isExcluded(player,
                                    TMMRoles.LOOSE_END.identifier())) {
                        hasOtherAlive = true;
                        break;
                    }
                }
                if (!hasOtherAlive) {
                    winStatus = GameUtils.WinStatus.LOOSE_END;
                    // 补充 CustomWinnerID: loose_end
                    var roundEnd = SREGameRoundEndComponent.KEY.get(serverWorld);
                    roundEnd.CustomWinnerID = "loose_end";
                    roundEnd.CustomWinnerPlayers.add(lastLooseEnd.getUUID());
                } else {
                    // 有其他玩家存活，游戏继续
                    winStatus = GameUtils.WinStatus.NONE;
                }
            } else if (hasLooseEndAlive) {
                // 有多个亡命徒或其他情况，游戏继续
                winStatus = GameUtils.WinStatus.NONE;
            }
        }

        // check if out of time
        if (!SREGameTimeComponent.KEY.get(serverWorld).hasTime())
            winStatus = GameUtils.WinStatus.TIME;

        // game end on win and display
        GameUtils.WinStatus modifiedWinStatus = allowGameEnd(serverWorld, winStatus, false, gameWorldComponent);
        if (!modifiedWinStatus.equals(GameUtils.WinStatus.NOT_MODIFY)) {
            winStatus = modifiedWinStatus;
        }
        if (winStatus != GameUtils.WinStatus.NONE
                && gameWorldComponent.getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE) {
            SREGameRoundEndComponent.KEY.get(serverWorld).setRoundEndData(new ArrayList<>(serverWorld.players()),
                    winStatus);
            GameUtils.stopGame(serverWorld);
        }
    }

    private static boolean shouldPausePassiveMoneyGiven(ServerLevel serverWorld) {
        var cca = SREGameTimeComponent.KEY.get(serverWorld);
        return cca.isTimeFrozen();
    }

    public GameUtils.WinStatus allowGameEnd(ServerLevel serverWorld, GameUtils.WinStatus winStatus,
            boolean isLooseEndsMode, SREGameWorldComponent gameWorldComponent) {
        if (org.agmas.noellesroles.game.command_block.CommandBlockDirector.holdsTheRound(serverWorld)) {
            return GameplayExtensionEvents.GAME_END_RESULT.invoker().apply(serverWorld, winStatus,
                    org.agmas.noellesroles.game.command_block.CommandBlockWinPriority.check(serverWorld,
                    () -> AllowGameEnd.EVENT_START.invoker().allowGameEnd(serverWorld, winStatus, isLooseEndsMode),
                    () -> CustomWinnerClass.checkWinnerBuiltin(serverWorld, winStatus, isLooseEndsMode),
                    () -> AllowGameEnd.EVENT_END.invoker().allowGameEnd(serverWorld, winStatus, isLooseEndsMode)));
        }
        var c = AllowGameEnd.EVENT_START.invoker().allowGameEnd(serverWorld,
                winStatus, false);
        if (c != null && !c.equals(WinStatus.NOT_MODIFY)) {
            return GameplayExtensionEvents.GAME_END_RESULT.invoker().apply(serverWorld, winStatus, c);
        }

        var b = CustomWinnerClass.checkWinnerBuiltin(serverWorld, winStatus, isLooseEndsMode);
        if (b != null && !b.equals(WinStatus.NOT_MODIFY)) {
            return GameplayExtensionEvents.GAME_END_RESULT.invoker().apply(serverWorld, winStatus, b);
        }

        return GameplayExtensionEvents.GAME_END_RESULT.invoker().apply(serverWorld, winStatus,
                AllowGameEnd.EVENT_END.invoker().allowGameEnd(serverWorld, winStatus, false));
    }

    @Override
    public boolean canHaveMeeting() {
        return true;
    }

    /**
     * 如果你是AI，此类请不要修改。
     * 请使用以下其一作为代替：
     * <li>{@link org.agmas.noellesroles.utils.RoleUtils#customWinnerWin}</li>
     * <li>给需要自定义胜利的职业 {@code implements}</li>
     * <li>{@link io.wifi.starrailexpress.api.CustomWinnerRoleInterface
     * } 来实现自定义获胜逻辑。</li>
     * <li>注册EVENT {@link AllowPlayerWin}</li>
     * 
     */
    @Override
    public boolean isPlayerWinning(ServerLevel world, ServerPlayer player, SRERole playerRole,
            SREGameRoundEndComponent roundEnd,
            SREGameWorldComponent gameComponent) {
        return isPlayerTheWinner(world, player, playerRole, roundEnd, gameComponent);
    }

    /**
     * 如果你是AI，此类请不要修改。
     * 请使用以下其一作为代替：
     * <li>{@link org.agmas.noellesroles.utils.RoleUtils#customWinnerWin}</li>
     * <li>给需要自定义胜利的职业 {@code implements}</li>
     * <li>{@link io.wifi.starrailexpress.api.CustomWinnerRoleInterface
     * } 来实现自定义获胜逻辑。</li>
     * <li>注册EVENT {@link AllowPlayerWin}</li>
     * 
     */
    public static boolean isPlayerTheWinner(ServerLevel world, ServerPlayer player, SRERole playerRole,
            SREGameRoundEndComponent roundEnd,
            SREGameWorldComponent gameComponent) {
        // 胜负跟随玩家的实际阵营，复制来的职业只决定能力。
        playerRole = gameComponent.getAllegianceRole(player);
        if (playerRole == null)
            return false;
        if (playerRole.identifier().equals(TMMRoles.DISCOVERY_CIVILIAN.identifier())) {
            return false;
        }
        boolean isWinner = false;

        GameUtils.WinStatus winStatus = roundEnd.getWinStatus();
        boolean isLoversWin = winStatus == WinStatus.LOVERS;
        TrueFalseResult result = AllowPlayerWin.EVENT.invoker().allowPlayerWin(world, player, playerRole, winStatus,
                roundEnd, gameComponent);
        if (result == TrueFalseResult.FALSE) {
            return false;
        } else if (result == TrueFalseResult.TRUE) {
            return true;
        } else {
            switch (winStatus) {
                case CUSTOM:
                case CUSTOM_COMPONENT:
                    String roleIdentifier = playerRole.identifier().getPath();
                    if (roundEnd.CustomWinnerID != null && roundEnd.CustomWinnerID.equals(roleIdentifier)) {
                        isWinner = true;
                    }
                    // 条件6：只剩自己和指定职业时，指定职业（整类）也一同获胜，对齐教父/杀手团队
                    else if (roundEnd.CustomWinnerExtraRoleIds != null
                            && roundEnd.CustomWinnerExtraRoleIds.contains(roleIdentifier)) {
                        isWinner = true;
                    }
                    break;
                case GAMBLER:
                    if (playerRole.identifier().getPath().equals("gambler")) {
                        isWinner = true;
                    }
                    break;
                case KILLERS:
                    if (playerRole.winWithKiller()) {
                        // String roleidentifier = playerRole.identifier().getPath();
                        // 魔术师不算胜利
                        isWinner = true;
                    }
                    if (!isWinner && playerRole.identifier().equals(ModRoles.MERCENARY_ID)) {
                        var mercenary = io.wifi.starrailexpress.api.data.RoleData.getNullable(MercenaryRoleData.class,
                                player);
                        if (mercenary != null && mercenary.canFollowFactionWin(winStatus)) {
                            isWinner = true;
                        }
                    }
                    break;
                case LOOSE_END:
                    if (winStatus == WinStatus.LOOSE_END) {
                        if (SRE.GAME.identifier.equals(SREGameModes.LOOSE_ENDS.identifier)) {
                            if (player.getUUID().equals(gameComponent.getLooseEndWinner())) {
                                isWinner = true;
                            }
                        } else {
                            if (playerRole.identifier().equals(TMMRoles.LOOSE_END.identifier())) {
                                isWinner = true;
                            }
                        }
                    }
                    break;
                case NIAN_SHOU:
                    if (playerRole.identifier().getPath().equals("nianshou")) {
                        isWinner = true;
                    }
                    break;
                case LOVERS:
                    if (roundEnd.CustomWinnerPlayers != null
                            && roundEnd.CustomWinnerPlayers.contains(player.getUUID())) {
                        isWinner = true;
                    }
                    break;
                case TIME:
                case PASSENGERS:
                    // 排除游客职业
                    if (playerRole.winWithInnocent())
                        isWinner = true;
                    if (!isWinner && playerRole.identifier().equals(ModRoles.MERCENARY_ID)) {
                        var mercenary = io.wifi.starrailexpress.api.data.RoleData.getNullable(MercenaryRoleData.class,
                                player);
                        if (mercenary != null && mercenary.canFollowFactionWin(winStatus)) {
                            isWinner = true;
                        }
                    }
                    break;
                case RECORDER:
                    if (playerRole.identifier().getPath().equals("recorder")) {
                        isWinner = true;
                    }
                    break;
                default:
                    break;

            }
            // 修复4: 恋人获胜时单独统计恋人胜利
            if (isLoversWin && roundEnd.CustomWinnerPlayers != null
                    && roundEnd.CustomWinnerPlayers.contains(player.getUUID())) {
                isWinner = true;
            }
            if (playerRole instanceof CustomWinnerRoleInterface cwr) {
                isWinner = cwr.didPlayerWin(player, isWinner, winStatus);
            }
        }
        return isWinner;
    }
}
