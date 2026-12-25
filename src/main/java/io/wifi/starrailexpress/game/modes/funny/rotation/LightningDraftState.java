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

package io.wifi.starrailexpress.game.modes.funny.rotation;

import io.wifi.starrailexpress.api.RoleDisplayDisguise;
import java.util.*;
import java.util.Map.Entry;
import java.util.stream.Collectors;

import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.commands.RoleCountManager;
import org.agmas.harpymodloader.config.HarpyModLoaderConfig;
import org.agmas.harpymodloader.modded_murder.ForceTeamInfo;
import org.agmas.harpymodloader.modded_murder.PlayerRoleWeightManager;
import org.agmas.harpymodloader.modded_murder.RoleAssignmentPool;
import org.agmas.harpymodloader.modded_murder.ForceTeamInfo.ForceTeamType;
import org.agmas.harpymodloader.modded_murder.ForcedRolePlanner;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.backpack.FactionCardForcing;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.game.modes.funny.draft.DraftRoleConstraints;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import io.wifi.starrailexpress.game.utils.RoleInstance;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

public class LightningDraftState {
    public static HashMap<UUID, Integer> PLAYER_SORT_WEIGHT = new HashMap<>();
    public static final Random random = new Random();
    public static final int PLAYER_SELECT_COUNT = 3;
    public static final int MAX_REROLLS = 4;
    /** 第一轮（首次见到候选职业）的固定选择时限，单位 tick */
    public static final int FIRST_ROUND_TIME_LIMIT = 10 * 20;
    public final List<ServerPlayer> allPlayers;
    public final int totalPlayers;
    // 锁定本轮已展示给玩家的具体角色实例（按UUID），防止随机选择时抢走
    private final Set<UUID> lockedInstanceIds = new HashSet<>();

    // ===== 职业池与结果 =====
    public final Set<SRERole> canReplaceRole = new LinkedHashSet<>(); // 可替换职业类型集合（去重）
    public final ArrayList<RoleInstance> rolePool = new ArrayList<>(); // 当前未被选走的角色实例池
    public final Map<UUID, SRERole> selectedRoles = new LinkedHashMap<>();
    public final Set<UUID> randomChoosers = new HashSet<>();

    // ===== 玩家顺序（按阵营权重降序，同权重随机）=====
    public final List<UUID> playerOrder = new ArrayList<>();

    // ===== 轮次控制 =====
    public int remainingPlayerCount;
    public int currentRoundIndex = 0;
    public int playersInThisRound = 0;
    public Map<UUID, List<RoleInstance>> roundCandidates = new HashMap<>();
    public long roundStartTime;
    public int perPlayerTimeLimit;
    public boolean isSelecting = false;
    public int confirmCountdown = -1;

    // ===== 最终确认阶段 =====
    public boolean confirmRequired = false; // 是否要求每位玩家手动点击确认
    public final Set<UUID> confirmedPlayers = new HashSet<>(); // 已手动确认的玩家
    public final Map<UUID, Integer> rerollCounts = new HashMap<>(); // 代价重随已使用次数

    // ===== 卡片追踪 =====
    private final Map<Integer, Integer> cardUsedCount = new HashMap<>();
    private final Map<Integer, Integer> cardMaxPerType = new HashMap<>();
    private final Set<UUID> cardReturnedPlayers = new HashSet<>();

    public LightningDraftState(List<ServerPlayer> players) {
        this.allPlayers = new ArrayList<>(players);
        this.totalPlayers = players.size();
        this.remainingPlayerCount = totalPlayers;
    }

    /**
     * 处理已离线的、尚未选择职业的玩家。
     */
    public boolean handleOfflinePlayers(ServerLevel world) {
        List<UUID> offlineUnselected = new ArrayList<>();
        for (UUID uuid : playerOrder) {
            if (!selectedRoles.containsKey(uuid)) {
                ServerPlayer player = world.getServer().getPlayerList().getPlayer(uuid);
                if (player == null || player.isRemoved()) {
                    offlineUnselected.add(uuid);
                }
            }
        }
        if (offlineUnselected.isEmpty())
            return false;

        for (UUID uuid : offlineUnselected) {
            List<RoleInstance> oldCandidates = roundCandidates.remove(uuid);
            if (oldCandidates != null) {
                oldCandidates.forEach(ri -> lockedInstanceIds.remove(ri.uuid()));
            }
            RoleInstance randomInstance = selectRandomRole(world);
            selectedRoles.put(uuid, randomInstance.role());
            rolePool.remove(randomInstance);
            remainingPlayerCount--;
            randomChoosers.add(uuid);
        }

        if (isSelecting && roundCandidates.isEmpty()) {
            finishRound(world);
        }
        return true;
    }

    // ---------- 初始化角色池 ----------
    public void initializeRolePool(ServerLevel world) {
        initializeRolePool(world, true);
    }

    /**
     * 初始化角色池。
     *
     * @param addReplaceableCivilians 是否额外往池子里塞「可替换的平民职业」（轮选模式需要，
     *                                 志愿海选模式不需要：海选池的大小应当正好等于玩家人数）。
     */
    public void initializeRolePool(ServerLevel world, boolean addReplaceableCivilians) {
        initializeRolePool(world, addReplaceableCivilians, Set.of());
    }

    public void initializeRolePool(ServerLevel world, boolean addReplaceableCivilians,
            Set<ResourceLocation> bannedRoleIds) {
        rolePool.clear();
        canReplaceRole.clear();
        Set<ResourceLocation> banned = bannedRoleIds == null ? Set.of() : bannedRoleIds;

        int killerCount = Math.max(1, RoleCountManager.getKillerCount(totalPlayers));
        int vigilanteCount = Math.max(0, RoleCountManager.getVigilanteCount(totalPlayers));
        int neutralsCount = Math.max(0, RoleCountManager.getNeutralCount(totalPlayers));

        if (vigilanteCount > 0) {
            Harpymodloader.setRoleMaximum(ModRoles.SHERIFF_ID, 100);
        }
        HarpyModLoaderConfig config = HarpyModLoaderConfig.HANDLER.instance();
        boolean enableCivilianInPool = config.enableCivilianInPool;
        if (enableCivilianInPool) {
            Harpymodloader.setRoleMaximum(TMMRoles.CIVILIAN.getIdentifier(), 1);
        }

        RoleAssignmentPool killerPool = RoleAssignmentPool.create("Killer",
                role -> DraftRoleConstraints.isAllowedInMainDraftPool(role, world, totalPlayers, banned) &&
                        role.canUseKiller() && !role.isNeutrals() && !role.isNeutralForKiller() &&
                        !role.isInnocent() &&
                        role != TMMRoles.CIVILIAN);
        RoleAssignmentPool vigilantePool = RoleAssignmentPool.create("Vigilante",
                role -> DraftRoleConstraints.isAllowedInMainDraftPool(role, world, totalPlayers, banned) &&
                        role.isVigilanteTeam());
        RoleAssignmentPool neutralsPool = RoleAssignmentPool.create("Neutrals",
                role -> DraftRoleConstraints.isAllowedInMainDraftPool(role, world, totalPlayers, banned) &&
                        ((!role.canUseKiller() && !role.isInnocent()) || role.isNeutrals()) &&
                        role != TMMRoles.CIVILIAN);
        RoleAssignmentPool civilianPool = RoleAssignmentPool.create("Civilian",
                role -> DraftRoleConstraints.isAllowedInMainDraftPool(role, world, totalPlayers, banned) &&
                        !role.isVigilanteTeam() &&
                        !role.canUseKiller() &&
                        !role.isNeutrals() &&
                        role.isInnocent() &&
                        (enableCivilianInPool || role != TMMRoles.CIVILIAN));
        civilianPool.ignoreeRoleOccupiedCount = true;

        for (RoleAssignmentPool pool : List.of(killerPool, vigilantePool, neutralsPool, civilianPool)) {
            pool.prioritizeCards(allPlayers);
        }
        // 强制职业解析：复用谋杀模式同一套 ForcedRolePlanner.resolve（展开绑定生成链、按 occupiedRoleCount
        // 扣减阵营名额、剔除互斥职业、safe 校验），不再走“每职业只扣 1 槽、不展开绑定、不剔互斥”的简化路径。
        Map<UUID, SRERole> applicableForcedRoles = new LinkedHashMap<>();
        for (var entry : Harpymodloader.FORCED_MODDED_ROLE.entrySet()) {
            if (allPlayers.stream().noneMatch(p -> p.getUUID().equals(entry.getKey())))
                continue;
            SRERole role = entry.getValue();
            if (role != null)
                applicableForcedRoles.put(entry.getKey(), role);
        }
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(world);
        ForcedRolePlanner.ForcedSet forcedSet = ForcedRolePlanner.resolve(applicableForcedRoles,
                areas != null ? areas.mapName : null,
                areas != null ? areas.areasSettings : null,
                totalPlayers);
        for (SRERole dropped : forcedSet.dropped()) {
            SRE.LOGGER.warn("[ForceRole] 强制职业 {} 在本局地图/条件下不满足，已忽略（safe 模式）",
                    dropped.identifier().toString());
        }
        // 强制主职业实例：先加入池子，轮次开始时由强制玩家对应候选锁定
        for (var entry : forcedSet.applied().entrySet()) {
            rolePool.add(new RoleInstance(UUID.randomUUID(), entry.getValue()));
        }
        int forceRoleCount = forcedSet.memberCount();
        killerCount -= forcedSet.killerSlots();
        vigilanteCount -= forcedSet.vigilanteSlots();
        neutralsCount -= forcedSet.neutralSlots();
        killerCount = Math.max(0, killerCount);
        vigilanteCount = Math.max(0, vigilanteCount);
        neutralsCount = Math.max(0, neutralsCount);

        List<RoleInstance> baseRoles = DraftRoleConstraints.sanitizePostExpandPool(
                SREMurderGameMode.getAllRoles(
                        killerCount, vigilanteCount, neutralsCount,
                        totalPlayers, forceRoleCount,
                        killerPool, neutralsPool, vigilantePool, civilianPool, true, forcedSet),
                banned,
                r -> DraftRoleConstraints.isAllowedByMapAndLobby(r, world, totalPlayers)
                        || forcedSet.members().contains(r));

        for (RoleInstance inst : baseRoles) {
            if (inst.role() != null) {
                rolePool.add(inst); // 保留原有UUID
            }
        }
        // safe 模式被作废的强制职业（如领袖场上没有可被招募的中立）：把预加实例移出池子，
        // 该玩家改由正常轮抽决定（与 AbstractInteractiveDraftGameMode 一致）。
        if (!forcedSet.voided().isEmpty()) {
            rolePool.removeIf(inst -> inst != null && inst.role() != null && forcedSet.isVoided(inst.role()));
        }

        if (addReplaceableCivilians) {
            List<SRERole> roster = rolePool.stream().map(RoleInstance::role).toList();
            // Keep administrator instances reserved ahead of card instances.
            List<RoleInstance> available = new ArrayList<>(baseRoles);
            List<ServerPlayer> shuffledForCards = new ArrayList<>(allPlayers);
            Collections.shuffle(shuffledForCards, random);
            for (ServerPlayer player : shuffledForCards) {
                UUID id = player.getUUID();
                if (Harpymodloader.FORCED_MODDED_ROLE.containsKey(id) || !FactionCardForcing.hasRoleTarget(id)) continue;
                RoleInstance match = FactionCardForcing.findAvailableTarget(id, available, roster, world, totalPlayers);
                if (match == null) {
                    FactionCardForcing.handleRoleFailure(player, id);
                    continue;
                }
                selectedRoles.put(id, match.role());
                // 预留锁定的自定义卡玩家在左侧列表中保持暗显示，避免开局剧透
                randomChoosers.add(id);
                available.remove(match);
                rolePool.remove(match);
                remainingPlayerCount--;
            }
        }
        // 生成可替换职业列表（志愿海选模式不往池子里额外添加平民职业）
        if (addReplaceableCivilians) {
            List<SRERole> baseRoleList = rolePool.stream().map(RoleInstance::role).toList();
            List<SRERole> replaceableTypes = new ArrayList<>(civilianPool.selectRoles(PLAYER_SELECT_COUNT - 1,
                    role -> DraftRoleConstraints.isAllowedAsRandomBackup(role, world, totalPlayers)
                            && !DraftRoleConstraints.isLinkedRole(role)
                            && !DraftRoleConstraints.conflictsWithAny(role, baseRoleList)
                            && !isSpecialInnocent(role)
                            && !banned.contains(role.identifier())));
            int size = replaceableTypes.size();
            for (int i = 0; i < PLAYER_SELECT_COUNT - 1 - size; i++) {
                replaceableTypes.add(TMMRoles.CIVILIAN);
            }
            for (SRERole r : replaceableTypes) {
                canReplaceRole.add(r); // 记录可替换的类型
                rolePool.add(new RoleInstance(UUID.randomUUID(), r)); // 为每个类型创建一个实例
            }

            SRE.LOGGER.info("Replaceable role size {}", replaceableTypes.size());
            for (var r : replaceableTypes) {
                SRE.LOGGER.info("Replaceable Role {}", r.getName().getString());
            }
        }

        initializeCardTracking();
    }

    private void initializeCardTracking() {
        cardUsedCount.clear();
        cardMaxPerType.clear();
        cardReturnedPlayers.clear();
        int limit = Math.max(1, totalPlayers / 10);
        cardMaxPerType.put(4, limit);
        cardMaxPerType.put(2, limit);

        Map<Integer, List<UUID>> byType = new HashMap<>();
        final var ppps = new ArrayList<>(allPlayers);
        Collections.shuffle(ppps);
        for (ServerPlayer p : ppps) {
            var t = PlayerRoleWeightManager.ForcePlayerTeam.get(p.getUUID());
            if (t == null || t.type() != ForceTeamType.CARD) {
                continue;
            }
            Integer forcedType = t.roleType();
            if (forcedType != null) {
                int normalized = normalizeCardType(forcedType);
                byType.computeIfAbsent(normalized, k -> new ArrayList<>()).add(p.getUUID());
            }
        }
        for (Map.Entry<Integer, List<UUID>> entry : byType.entrySet()) {
            int type = entry.getKey();
            List<UUID> uuids = entry.getValue();
            int max = cardMaxPerType.getOrDefault(type, uuids.size());
            cardUsedCount.put(type, Math.min(uuids.size(), max));
            for (int i = max; i < uuids.size(); i++) {
                UUID uid = uuids.get(i);
                ForceTeamInfo info = PlayerRoleWeightManager.ForcePlayerTeam.remove(uid);
                if (info == null)
                    continue;
                cardReturnedPlayers.add(uid);
                ServerPlayer sp = allPlayers.stream().filter(p -> p.getUUID().equals(uid)).findFirst().orElse(null);
                if (sp != null) {
                    if (info.type() == ForceTeamType.CARD) {
                        FactionCardForcing.refund(uid, info.roleType(), sp, "message.sre.role_rotation.card_limit");
                    } else {
                        sp.displayClientMessage(Component.translatable("message.sre.role_rotation.no_force_team")
                                .withStyle(ChatFormatting.RED), true);
                    }
                }
            }
        }
    }

    private boolean roleMatchesFaction(SRERole role, int type) {
        return role != null && normalizeCardType(role.getRoleType()) == type;
    }

    private static int normalizeCardType(int rawType) {
        return switch (rawType) {
            case 5 -> 1;
            default -> rawType;
        };
    }

    // ---------- 玩家顺序 ----------
    public void assignRotationOrder() {
        List<ServerPlayer> sorted = new ArrayList<>(allPlayers);
        Collections.shuffle(sorted);
        sorted.sort((a, b) -> {
            int aW = PLAYER_SORT_WEIGHT.getOrDefault(a.getUUID(), 0);
            int bW = PLAYER_SORT_WEIGHT.getOrDefault(b.getUUID(), 0);
            if (aW != bW)
                return -Integer.compare(aW, bW);

            boolean a_force = Harpymodloader.FORCED_MODDED_ROLE.containsKey(a.getUUID());
            boolean b_force = Harpymodloader.FORCED_MODDED_ROLE.containsKey(b.getUUID());
            int a_team = normalizeForceRoleSortType(
                    roleType(PlayerRoleWeightManager.ForcePlayerTeam.getOrDefault(a.getUUID(), null)));
            int b_team = normalizeForceRoleSortType(
                    roleType(PlayerRoleWeightManager.ForcePlayerTeam.getOrDefault(b.getUUID(), null)));
            if (a_force && b_force)
                return 0;
            if (a_force)
                return -1;
            if (b_force)
                return 1;
            boolean a_customRole = FactionCardForcing.hasRoleTarget(a.getUUID());
            boolean b_customRole = FactionCardForcing.hasRoleTarget(b.getUUID());
            if (a_customRole != b_customRole)
                return a_customRole ? -1 : 1;
            return -Integer.compare(a_team, b_team);
        });
        playerOrder.clear();
        for (ServerPlayer p : sorted) {
            playerOrder.add(p.getUUID());
        }
        // 指令前置位：把 /sre:draft_priority 标记的玩家移到序号最前（一次性消费，
        // 志愿海选复用本方法生成顺序，因此同样生效）
        List<UUID> front = DraftOrderPriority.takePending(playerOrder);
        if (!front.isEmpty()) {
            playerOrder.removeAll(front);
            playerOrder.addAll(0, front);
        }
        PLAYER_SORT_WEIGHT.clear();
    }

    private int roleType(ForceTeamInfo a) {
        if (a == null)
            return 0;
        return a.roleType();
    }

    private static int normalizeForceRoleSortType(int type) {
        if (type == 1)
            type = -2;
        if (type == 5)
            type = 0;
        return type;
    }

    // ---------- 轮次计算 ----------
    public void startNextRound(ServerLevel world) {
        if (remainingPlayerCount <= 0) {
            adjustRoles(world);
            startConfirmCountdown();
            return;
        }
        if (rolePool.isEmpty()) {
            for (UUID uuid : playerOrder) {
                if (!selectedRoles.containsKey(uuid)) {
                    selectedRoles.put(uuid, TMMRoles.CIVILIAN);
                    remainingPlayerCount--;
                }
            }
            adjustRoles(world);
            startConfirmCountdown();
            return;
        }
        roundCandidates.clear();
        lockedInstanceIds.clear();

        int b = Math.max(1, rolePool.size() / PLAYER_SELECT_COUNT);
        playersInThisRound = b;

        // 本轮参选玩家
        List<UUID> roundPlayers = new ArrayList<>();
        for (UUID uuid : playerOrder) {
            if (!selectedRoles.containsKey(uuid)) {
                roundPlayers.add(uuid);
                if (roundPlayers.size() >= playersInThisRound)
                    break;
            }
        }

        int need = Math.min(rolePool.size(), playersInThisRound * PLAYER_SELECT_COUNT);
        List<RoleInstance> drawn = new ArrayList<>(rolePool);
        Collections.shuffle(drawn, random);
        drawn = new ArrayList<>(drawn.subList(0, need));

        List<RoleInstance> remainingDrawn = new ArrayList<>(drawn); // 可分配池
        Map<UUID, List<RoleInstance>> candidateMap = new LinkedHashMap<>();
        for (UUID id : roundPlayers) {
            candidateMap.put(id, new ArrayList<>());
        }

        // 1. 强制职业预分配
        for (UUID playerId : roundPlayers) {
            SRERole forcedRole = Harpymodloader.FORCED_MODDED_ROLE.get(playerId);
            if (forcedRole != null) {
                Optional<RoleInstance> match = remainingDrawn.stream()
                        .filter(ri -> ri.role() == forcedRole).findFirst();
                if (match.isPresent()) {
                    candidateMap.get(playerId).add(match.get());
                    remainingDrawn.remove(match.get());
                } else {
                    rolePool.stream()
                            .filter(ri -> ri.role() == forcedRole && !lockedInstanceIds.contains(ri.uuid()))
                            .findFirst()
                            .ifPresent(ri -> candidateMap.get(playerId).add(ri));
                }
            }
        }

        // 2. 强制阵营预分配
        for (UUID playerId : roundPlayers) {
            var t = PlayerRoleWeightManager.ForcePlayerTeam.get(playerId);
            if (t == null)
                continue;
            Integer forcedType = t.roleType();
            if (forcedType == null || forcedType < 1 || forcedType > 5)
                continue;
            int type = normalizeCardType(forcedType);
            if (candidateMap.get(playerId).size() >= PLAYER_SELECT_COUNT)
                continue;

            Optional<RoleInstance> match = remainingDrawn.stream()
                    .filter(ri -> roleMatchesFaction(ri.role(), type)).findFirst();
            if (match.isPresent()) {
                RoleInstance ri = match.get();
                candidateMap.get(playerId).add(ri);
                remainingDrawn.remove(ri);
            } else {
                // 无法提供匹配职业，移除强制要求，退还卡片
                PlayerRoleWeightManager.ForcePlayerTeam.remove(playerId);
                ServerPlayer sp = world.getServer().getPlayerList().getPlayer(playerId);
                if (sp != null) {
                    if (t.type() == ForceTeamType.CARD) {
                        FactionCardForcing.refund(playerId, t.roleType(), sp, "message.sre.role_rotation.card_limit");
                    } else {
                        sp.displayClientMessage(Component.translatable("message.sre.role_rotation.no_force_team")
                                .withStyle(ChatFormatting.RED), true);
                    }
                }
            }
        }

        // 3. 剩余实例依次分配给玩家，每人最多 PLAYER_SELECT_COUNT 个
        Iterator<RoleInstance> iter = remainingDrawn.iterator();
        for (UUID playerId : roundPlayers) {
            List<RoleInstance> candidates = candidateMap.get(playerId);
            while (candidates.size() < PLAYER_SELECT_COUNT && iter.hasNext()) {
                candidates.add(iter.next());
                iter.remove();
            }
        }

        // 过滤出非空候选列表，并记录锁定实例
        for (Map.Entry<UUID, List<RoleInstance>> entry : candidateMap.entrySet()) {
            if (!entry.getValue().isEmpty()) {
                roundCandidates.put(entry.getKey(), entry.getValue());
                entry.getValue().forEach(ri -> lockedInstanceIds.add(ri.uuid()));
            }
        }

        currentRoundIndex++;
        roundStartTime = world.getGameTime();

        int maxCandidates = roundCandidates.values().stream().mapToInt(List::size).max().orElse(0);
        int baseTime = (int) (maxCandidates * SREConfig.instance().roleRotationPerPlayerPerRoleTime * 20);
        // 第一轮固定 10 秒（留给玩家看清候选职业），之后各轮仍按「候选数量 × 配置乘数」
        perPlayerTimeLimit = currentRoundIndex == 1 ? FIRST_ROUND_TIME_LIMIT : baseTime;

        isSelecting = true;
        confirmCountdown = -1;
    }

    // ---------- 处理玩家选择 ----------
    public boolean processSelection(ServerLevel world, UUID playerUuid, int choiceIndex) {
        if (!isSelecting || !roundCandidates.containsKey(playerUuid))
            return false;

        List<RoleInstance> candidates = roundCandidates.remove(playerUuid);
        candidates.forEach(ri -> lockedInstanceIds.remove(ri.uuid()));

        RoleInstance chosen = null;
        if (choiceIndex >= 0 && choiceIndex < candidates.size()) {
            chosen = candidates.get(choiceIndex);
        }
        if (chosen == null || choiceIndex == PLAYER_SELECT_COUNT) { // 随机
            chosen = selectRandomRole(world);
            randomChoosers.add(playerUuid);
        }

        if (chosen == null)
            return false;

        selectedRoles.put(playerUuid, chosen.role());
        rolePool.remove(chosen);
        remainingPlayerCount--;

        ServerPlayer player = world.getServer().getPlayerList().getPlayer(playerUuid);
        if (player != null) {
            // 提示语按展示替身显示：候选卡片显示为船长时，选到迷航者的人看到的也是「船长」
            SRERole shownRole = RoleDisplayDisguise.display(chosen.role());
            if (canReplaceRole.contains(chosen.role())) {
                player.displayClientMessage(
                        Component.translatable("gui.sre.role_rotation.selected_adjust",
                                RoleUtils.getRoleName(shownRole).withColor(shownRole.getColor()))
                                .withStyle(ChatFormatting.GREEN),
                        true);
            } else {
                player.displayClientMessage(
                        Component.translatable("gui.sre.role_rotation.selected",
                                RoleUtils.getRoleName(shownRole).withColor(shownRole.getColor()))
                                .withStyle(ChatFormatting.GREEN),
                        true);
            }
        }
        RoleUtils.playSound(player, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.MASTER, 1.0f, 1.2f);

        if (roundCandidates.isEmpty()) {
            finishRound(world);
        }
        return true;
    }

    public boolean rerollCandidates(ServerLevel world, UUID playerUuid) {
        boolean ok = rerollCandidatesCore(playerUuid);
        if (ok && world != null) {
            ServerPlayer player = world.getServer().getPlayerList().getPlayer(playerUuid);
            if (player != null) {
                RoleUtils.playSound(player, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.MASTER, 1.0f, 1.25f);
            }
        }
        return ok;
    }

    public boolean rerollCandidatesCore(UUID playerUuid) {
        if (!isSelecting || !roundCandidates.containsKey(playerUuid))
            return false;
        int used = rerollCounts.getOrDefault(playerUuid, 0);
        if (used >= MAX_REROLLS)
            return false;
        List<RoleInstance> oldCandidates = roundCandidates.get(playerUuid);
        if (oldCandidates == null)
            return false;
        Set<UUID> oldIds = new HashSet<>();
        for (RoleInstance ri : oldCandidates) {
            lockedInstanceIds.remove(ri.uuid());
            oldIds.add(ri.uuid());
        }
        List<RoleInstance> unlocked = new ArrayList<>();
        for (RoleInstance ri : rolePool) {
            if (!lockedInstanceIds.contains(ri.uuid()) && !oldIds.contains(ri.uuid())) {
                unlocked.add(ri);
            }
        }
        if (unlocked.isEmpty()) {
            // 池中已无其它可换候选时恢复旧锁且不扣除重随次数
            for (RoleInstance ri : oldCandidates) {
                lockedInstanceIds.add(ri.uuid());
            }
            return false;
        }
        Collections.shuffle(unlocked, random);
        int targetSize = Math.min(PLAYER_SELECT_COUNT, unlocked.size());
        List<RoleInstance> nextCandidates = new ArrayList<>(unlocked.subList(0, targetSize));
        for (RoleInstance ri : nextCandidates) {
            lockedInstanceIds.add(ri.uuid());
        }
        roundCandidates.put(playerUuid, nextCandidates);
        rerollCounts.put(playerUuid, used + 1);
        return true;
    }

    public Map<UUID, Integer> getRemainingRerollsMap() {
        Map<UUID, Integer> map = new LinkedHashMap<>();
        for (UUID id : playerOrder) {
            int used = rerollCounts.getOrDefault(id, 0);
            map.put(id, Math.max(0, MAX_REROLLS - used));
        }
        return map;
    }

    public Map<UUID, Integer> getUsedRerollsMap() {
        return new LinkedHashMap<>(rerollCounts);
    }

    private void finishRound(ServerLevel world) {
        isSelecting = false;
        lockedInstanceIds.clear();
        if (remainingPlayerCount > 0) {
            for (ServerPlayer p : world.players()) {
                RoleUtils.playSound(p, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.MASTER, 1.0f, 1.5f);
            }
            startNextRound(world);
        } else {
            for (ServerPlayer p : world.players()) {
                RoleUtils.playSound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.MASTER, 1f, 1f);
            }
            adjustRoles(world);
            startConfirmCountdown();
        }
    }

    private void startConfirmCountdown() {
        isSelecting = false;
        confirmRequired = SREConfig.instance().roleRotationPreparingConfirmRequire;
        confirmedPlayers.clear();
        confirmCountdown = (confirmRequired
                ? Math.max(1, SREConfig.instance().roleRotationPreparingConfirmTimeout) * 20
                : 6 * 20);
    }

    /**
     * 记录玩家在最终确认阶段的手动确认。
     *
     * @return 是否为新确认（已确认过则返回 false）
     */
    public boolean confirm(UUID playerUuid) {
        if (!confirmRequired)
            return false;
        return confirmedPlayers.add(playerUuid);
    }

    private RoleInstance selectRandomRole(ServerLevel world) {
        List<RoleInstance> available = rolePool.stream()
                .filter(ri -> !lockedInstanceIds.contains(ri.uuid()))
                .collect(Collectors.toList());
        if (available.isEmpty()) {
            // 极端情况：从整个池子随机，若池子为空则生成一个平民实例
            RoleInstance civilian = new RoleInstance(UUID.randomUUID(), TMMRoles.CIVILIAN);
            rolePool.add(civilian);
            SRE.LOGGER.warn("No available role for random selection, assigning civilian.");
            return civilian;
        }
        return available.get(random.nextInt(available.size()));
    }

    public void timeoutUnfinishedPlayers(ServerLevel world) {
        if (!isSelecting)
            return;
        List<UUID> unfinished = new ArrayList<>(roundCandidates.keySet());
        for (UUID uuid : unfinished) {
            List<RoleInstance> oldCandidates = roundCandidates.remove(uuid);
            if (oldCandidates != null) {
                oldCandidates.forEach(ri -> lockedInstanceIds.remove(ri.uuid()));
            }
            ServerPlayer player = world.getServer().getPlayerList().getPlayer(uuid);
            RoleInstance randomInstance = selectRandomRole(world);
            selectedRoles.put(uuid, randomInstance.role());
            rolePool.remove(randomInstance);
            remainingPlayerCount--;
            randomChoosers.add(uuid);
            if (player != null) {
                player.displayClientMessage(
                        Component.translatable("gui.sre.role_rotation.selection_timeout_noargs")
                                .withStyle(ChatFormatting.RED),
                        true);
            }
        }
        finishRound(world);
    }

    public void adjustRoles(ServerLevel serverWorld) {
        var canReplacePlayers = new ArrayList<UUID>();
        for (Entry<UUID, SRERole> entrySet : selectedRoles.entrySet()) {
            var pending = FactionCardForcing.pending(entrySet.getKey());
            if (pending != null && pending.roleTargeted() && FactionCardForcing.matchesDelivered(pending, entrySet.getValue())) continue;
            if (canReplaceRole.contains(entrySet.getValue()) || entrySet.getValue().equals(TMMRoles.CIVILIAN)) {
                canReplacePlayers.addFirst(entrySet.getKey());
            }
        }
        var needToReplaceRole = new ArrayList<SRERole>();
        boolean roleRotationForceRoleSettings = SREConfig.instance().roleRotationForceRoleSettings;
        for (RoleInstance ri : rolePool) {
            SRERole role = ri.role();
            if (canReplaceRole.contains(role) || role.equals(TMMRoles.CIVILIAN)) {
                continue;
            }
            if (role.isInnocent() && !isSpecialInnocent(role) && !roleRotationForceRoleSettings) {
                continue;
            }
            needToReplaceRole.add(role);
        }
        if (needToReplaceRole.isEmpty())
            return;

        Collections.shuffle(needToReplaceRole);
        int t = 0;
        for (SRERole r : needToReplaceRole) {
            if (canReplacePlayers.isEmpty()) {
                SRE.LOGGER.error("Need {} more innocent player.", needToReplaceRole.size() - t);
                break;
            }
            var p = canReplacePlayers.getFirst();
            canReplacePlayers.removeFirst();
            var old = selectedRoles.getOrDefault(p, SpecialGameModeRoles.CUSTOM_PENDING);
            selectedRoles.put(p, r);
            var pp = serverWorld.getPlayerByUUID(p);
            SRE.LOGGER.info("Replace {}'s old role {} with new role {}",
                    pp == null ? "null" : pp.getName().getString(), old.getName().getString(),
                    r.getName().getString());
            t++;
        }
    }

    private static boolean isSpecialInnocent(SRERole role) {
        if (!role.occupationRoles.isEmpty())
            return true;
        if (!role.occupationedRoles.isEmpty())
            return true;
        return false;
    }

    public Map<UUID, List<String>> getRoundCandidatesAsStrings() {
        return roundCandidates.entrySet().stream()
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        e -> e.getValue().stream().map(ri -> ri.role().identifier().toString()).toList()));
    }

    public Map<UUID, String> getSelectedRolesAsStrings() {
        return selectedRoles.entrySet().stream()
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        e -> e.getValue().identifier().toString()));
    }
}