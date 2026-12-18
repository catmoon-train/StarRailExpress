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

package io.wifi.starrailexpress.game.modes.funny.volunteer;

import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.backpack.FactionCardForcing;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.game.utils.RoleInstance;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.commands.RoleCountManager;
import org.agmas.harpymodloader.config.HarpyModLoaderConfig;
import org.agmas.harpymodloader.modded_murder.PlayerRoleWeightManager;
import org.agmas.harpymodloader.modded_murder.RoleAssignmentPool;
import org.agmas.harpymodloader.modded_murder.ForcedRolePlanner;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.*;
import java.util.stream.Collectors;

public class VolunteerDraftState {

    private final List<ServerPlayer> players;
    private final Set<UUID> participantIds = new HashSet<>();
    private final int volunteerCount;
    private final Map<UUID, List<SRERole>> candidatePool = new HashMap<>();
    private final Map<UUID, SRERole> reservedCustomRoles = new LinkedHashMap<>();
    private final Map<UUID, SRERole> forcedAssignments = new LinkedHashMap<>();
    public final Map<UUID, List<Integer>> submittedPreferences = new HashMap<>();
    private final Map<UUID, SRERole> finalAssignment = new LinkedHashMap<>();
    public final Set<UUID> submittedPlayers = new HashSet<>();
    private final List<SRERole> globalRolePool = new ArrayList<>();
    // 记录哪些玩家是手动提交的（通过客户端提交）
    public final Set<UUID> manuallySubmitted = new HashSet<>();
    public Phase phase = Phase.WAITING;
    public long phaseStartTime;
    private int commitTimeLimit = 60 * 20;
    // 新增字段
    private int resultTimeLimit = 5 * 20; // 结果展示 10 秒
    private int adjustTimeLimit = 5; // 5tick
    private final Random random;
    private final ServerLevel world;

    public void startCommitPhase(long gameTime) {
        this.commitTimeLimit = SREConfig.instance().volunteerModeSelectionTime * 20;
        this.phase = Phase.COMMIT;
        this.phaseStartTime = gameTime;
    }

    public VolunteerDraftState(List<ServerPlayer> players, ServerLevel world) {
        this.players = new ArrayList<>(players);
        for (ServerPlayer p : players) {
            this.participantIds.add(p.getUUID());
        }
        this.world = world;
        this.random = new Random(world.getGameTime());
        this.volunteerCount = SREConfig.instance().volunteerModeVolunteerCount;
        if (volunteerCount < 2)
            throw new IllegalStateException("volunteerModeVolunteerCount must be at least 2");
        initializePools(world);
        generateCandidates();
        phaseStartTime = world.getGameTime();
    }

    /** 纯状态单元测试构造函数：直接传入玩家、职业池与自定义卡预留结果。 */
    public static VolunteerDraftState createForTest(List<UUID> playerIds, List<SRERole> pool,
            Map<UUID, SRERole> reserved, int volunteerCount) {
        return new VolunteerDraftState(playerIds, pool, reserved, volunteerCount);
    }

    private VolunteerDraftState(List<UUID> playerIds, List<SRERole> pool,
            Map<UUID, SRERole> reserved, int volunteerCount) {
        this.players = new ArrayList<>();
        this.participantIds.addAll(playerIds);
        this.world = null;
        this.random = new Random(0L);
        this.volunteerCount = Math.max(2, volunteerCount);
        this.globalRolePool.addAll(pool);
        if (reserved != null) {
            this.reservedCustomRoles.putAll(reserved);
        }
        for (UUID pid : playerIds) {
            this.candidatePool.put(pid, new ArrayList<>(pool));
        }
    }

    private void initializePools(ServerLevel world) {
        int total = players.size();
        int killerCount = Math.max(1, RoleCountManager.getKillerCount(total));
        int vigilanteCount = Math.max(0, RoleCountManager.getVigilanteCount(total));
        int neutralsCount = Math.max(0, RoleCountManager.getNeutralCount(total));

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
                        role.isVigilanteTeam() &&
                        !role.isOtherModeRole());
        RoleAssignmentPool neutralsPool = RoleAssignmentPool.create("Neutrals",
                role -> !Harpymodloader.VANNILA_ROLES.contains(role) &&
                        !role.isOtherModeRole() &&
                        ((!role.canUseKiller() && !role.isInnocent()) || role.isNeutrals()) &&
                        role != TMMRoles.CIVILIAN);
        RoleAssignmentPool civilianPool = RoleAssignmentPool.create("Civilian",
                role -> !Harpymodloader.VANNILA_ROLES.contains(role) &&
                        !role.isOtherModeRole() &&
                        !role.isVigilanteTeam() &&
                        !role.canUseKiller() &&
                        !role.isNeutrals() &&
                        role.isInnocent() &&
                        (enableCivilianInPool || role != TMMRoles.CIVILIAN));

        if (enableCivilianInPool) {
            Harpymodloader.setRoleMaximum(TMMRoles.CIVILIAN.getIdentifier(), 1);
        }

        for (RoleAssignmentPool pool : List.of(killerPool, vigilantePool, neutralsPool, civilianPool)) {
            pool.prioritizeCards(players);
        }

        // 强制职业解析：与谋杀模式一致（展开绑定生成链、按 occupiedRoleCount 扣减阵营名额、
        // 剔除互斥职业、safe 校验），志愿模式不再忽略 /forceRole。
        Map<UUID, SRERole> applicableForcedRoles = new LinkedHashMap<>();
        for (var entry : Harpymodloader.FORCED_MODDED_ROLE.entrySet()) {
            if (players.stream().noneMatch(p -> p.getUUID().equals(entry.getKey())))
                continue;
            SRERole role = entry.getValue();
            if (role != null)
                applicableForcedRoles.put(entry.getKey(), role);
        }
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(world);
        ForcedRolePlanner.ForcedSet forcedSet = ForcedRolePlanner.resolve(applicableForcedRoles,
                areas != null ? areas.mapName : null,
                areas != null ? areas.areasSettings : null,
                total);
        for (SRERole dropped : forcedSet.dropped()) {
            SRE.LOGGER.warn("[ForceRole] 强制职业 {} 在本局地图/条件下不满足，已忽略（safe 模式）",
                    dropped.identifier().toString());
        }
        killerCount = Math.max(0, killerCount - forcedSet.killerSlots());
        vigilanteCount = Math.max(0, vigilanteCount - forcedSet.vigilanteSlots());
        neutralsCount = Math.max(0, neutralsCount - forcedSet.neutralSlots());

        List<RoleInstance> baseRoles = SREMurderGameMode.getAllRoles(
                killerCount, vigilanteCount, neutralsCount,
                total, forcedSet.memberCount(),
                killerPool, neutralsPool, vigilantePool, civilianPool, true, forcedSet);
        // 强制主职业直接兑现给对应玩家（safe 作废的除外）；其余名额与绑定随从由池子匹配
        forcedAssignments.clear();
        for (var entry : forcedSet.applied().entrySet()) {
            SRERole role = entry.getValue();
            if (role == null || forcedSet.isVoided(role))
                continue;
            if (participantIds.contains(entry.getKey()))
                forcedAssignments.put(entry.getKey(), role);
        }
        globalRolePool.clear();
        for (RoleInstance inst : baseRoles) {
            if (inst.role() != null && !forcedSet.isVoided(inst.role()))
                globalRolePool.add(inst.role());
        }
        int slotsToFill = Math.max(0, total - forcedAssignments.size());
        while (globalRolePool.size() < slotsToFill) {
            globalRolePool.add(TMMRoles.CIVILIAN);
        }
        sortNeutralsByFaction(globalRolePool);

        List<RoleInstance> available = new ArrayList<>(baseRoles);
        available.removeIf(inst -> inst == null || (inst.role() != null && forcedSet.isVoided(inst.role())));
        List<ServerPlayer> shuffledForCards = new ArrayList<>(players);
        Collections.shuffle(shuffledForCards, random);
        for (ServerPlayer player : shuffledForCards) {
            UUID pid = player.getUUID();
            if (Harpymodloader.FORCED_MODDED_ROLE.containsKey(pid) || !FactionCardForcing.hasRoleTarget(pid)) {
                continue;
            }
            RoleInstance match = FactionCardForcing.findAvailableTarget(pid, available, globalRolePool, world, total);
            if (match == null) {
                FactionCardForcing.handleRoleFailure(player, pid);
                continue;
            }
            reservedCustomRoles.put(pid, match.role());
            available.remove(match);
        }
    }

    /**
     * 把池中的中立职业按「偏好中立 → 杀手方中立 → 事件中立 → 特殊中立 → 独立胜利中立」排列。
     * 只重排中立原本所占的位置，其它阵营的相对顺序保持不变。
     */
    private static void sortNeutralsByFaction(List<SRERole> pool) {
        List<Integer> slots = new ArrayList<>();
        List<SRERole> neutrals = new ArrayList<>();
        for (int i = 0; i < pool.size(); i++) {
            SRERole role = pool.get(i);
            if (role != null && io.wifi.starrailexpress.api.RoleTeam.NEUTRAL.matches(role)) {
                slots.add(i);
                neutrals.add(role);
            }
        }
        if (neutrals.size() < 2) {
            return;
        }
        neutrals.sort(java.util.Comparator.comparingInt(VolunteerDraftState::neutralFactionOrder));
        for (int k = 0; k < slots.size(); k++) {
            pool.set(slots.get(k), neutrals.get(k));
        }
    }

    /** 中立细分在候选池中的展示次序（数值越小越靠前）。 */
    private static int neutralFactionOrder(SRERole role) {
        io.wifi.starrailexpress.api.RoleTeam sub = io.wifi.starrailexpress.api.RoleTeam.getNeutralSubTeam(role);
        if (sub == null) {
            return 5;
        }
        return switch (sub) {
            case NEUTRAL_INNOCENT -> 0; // 偏好中立
            case NEUTRAL_KILLER -> 1; // 杀手方中立
            case NEUTRAL_EVENT -> 2; // 事件中立
            case NEUTRAL_SPECIAL -> 3; // 特殊中立
            case NEUTRAL_INDEPENDENT_WIN -> 4; // 独立胜利中立
            default -> 5;
        };
    }

    private void generateCandidates() {
        int maxPerRole = volunteerCount; // 每个角色最多出现在候选列表中的次数
        Map<String, Integer> roleUsage = new HashMap<>(); // 记录角色已被选入候选的次数

        // 玩家处理顺序随机化
        List<ServerPlayer> shuffledPlayers = new ArrayList<>(players);
        Collections.shuffle(shuffledPlayers, random);

        for (ServerPlayer player : shuffledPlayers) {
            UUID pid = player.getUUID();
            List<SRERole> factionPool = getFactionPool(player); // 该玩家可选的阵营池

            // 分离：未达上限的角色 vs 已达上限的角色
            List<SRERole> underLimit = new ArrayList<>();
            List<SRERole> overLimit = new ArrayList<>();
            for (SRERole role : factionPool) {
                String id = role.identifier().toString();
                int used = roleUsage.getOrDefault(id, 0);
                if (used < maxPerRole) {
                    underLimit.add(role);
                } else {
                    overLimit.add(role);
                }
            }

            List<SRERole> chosen = new ArrayList<>();
            SRERole reserved = reservedCustomRoles.get(pid);
            if (reserved != null) {
                chosen.add(reserved);
                roleUsage.merge(reserved.identifier().toString(), 1, Integer::sum);
                underLimit.remove(reserved);
                overLimit.remove(reserved);
            }
            // 先从 underLimit 中随机选择，补足至多 volunteerCount 个
            Collections.shuffle(underLimit, random);
            int takeFromUnder = Math.min(volunteerCount - chosen.size(), underLimit.size());
            for (int i = 0; i < takeFromUnder; i++) {
                SRERole r = underLimit.get(i);
                chosen.add(r);
                roleUsage.merge(r.identifier().toString(), 1, Integer::sum);
            }

            // 如果还不够 volunteerCount，从 overLimit（已达上限）中补足
            int remaining = volunteerCount - chosen.size();
            if (remaining > 0) {
                Collections.shuffle(overLimit, random);
                for (int i = 0; i < remaining && i < overLimit.size(); i++) {
                    SRERole r = overLimit.get(i);
                    chosen.add(r);
                    roleUsage.merge(r.identifier().toString(), 1, Integer::sum); // 允许超出上限
                }
            }

            // 极端情况：阵营池本身不足 volunteerCount，用全局池补足（保留原 fallback 逻辑）
            if (chosen.size() < volunteerCount) {
                List<SRERole> globalPool = new ArrayList<>(globalRolePool);
                globalPool.removeAll(chosen);
                Collections.shuffle(globalPool, random);
                while (chosen.size() < volunteerCount && !globalPool.isEmpty()) {
                    SRERole r = globalPool.remove(0);
                    chosen.add(r);
                    roleUsage.merge(r.identifier().toString(), 1, Integer::sum);
                }
            }

            candidatePool.put(pid, chosen);
        }
        // 地图 forcedRoles：无视禁用与候选抽样，保证至少出现在一名玩家的候选列表里（必然入池）
        if (Harpymodloader.MAP_FORCED_ROLES != null && !Harpymodloader.MAP_FORCED_ROLES.isEmpty()) {
            for (var forcedId : Harpymodloader.MAP_FORCED_ROLES) {
                SRERole forcedRole = null;
                for (SRERole r : globalRolePool) {
                    if (r != null && forcedId.equals(r.identifier())) {
                        forcedRole = r;
                        break;
                    }
                }
                if (forcedRole == null)
                    continue;
                boolean alreadyOffered = false;
                for (List<SRERole> list : candidatePool.values()) {
                    if (list != null && list.contains(forcedRole)) {
                        alreadyOffered = true;
                        break;
                    }
                }
                if (alreadyOffered)
                    continue;
                ServerPlayer target = null;
                int roleType = PlayerRoleWeightManager.getRoleType(forcedRole);
                for (ServerPlayer p : shuffledPlayers) {
                    var info = PlayerRoleWeightManager.ForcePlayerTeam.get(p.getUUID());
                    if (info != null && normalizeCardType(info.roleType()) == roleType) {
                        target = p;
                        break;
                    }
                }
                if (target == null && !shuffledPlayers.isEmpty())
                    target = shuffledPlayers.get(0);
                if (target == null)
                    continue;
                List<SRERole> targetList = candidatePool.get(target.getUUID());
                if (targetList != null)
                    targetList.add(forcedRole);
            }
        }
    }

    private List<SRERole> getFactionPool(ServerPlayer player) {
       var forced = PlayerRoleWeightManager.ForcePlayerTeam.get(player.getUUID());
        if (forced != null) {
            int type = normalizeCardType(forced.roleType());
            return globalRolePool.stream()
                    .filter(r -> PlayerRoleWeightManager.getRoleType(r) == type)
                    .collect(Collectors.toList());
        }
        return globalRolePool.stream()
                .filter(r -> r.isInnocent() && !r.canUseKiller())
                .collect(Collectors.toList());
    }

    private int normalizeCardType(int raw) {
        return switch (raw) {
            case 5 -> 1;
            case 3 -> 2;
            default -> raw;
        };
    }

    public boolean submitPreference(UUID playerId, List<Integer> orderedPreferences) {
        if (submittedPlayers.contains(playerId))
            return false;
        List<SRERole> candidates = candidatePool.get(playerId);
        if (candidates == null)
            return false;
        for (int pref : orderedPreferences) {
            if (pref != -1 && (pref < 0 || pref >= candidates.size()))
                return false;
        }
        submittedPreferences.put(playerId, new ArrayList<>(orderedPreferences));
        submittedPlayers.add(playerId);
        manuallySubmitted.add(playerId); // 标记手动提交
        if (submittedPlayers.size() >= participantIds.size()) {
            phase = Phase.ADJUST;
            phaseStartTime = world == null ? 0L : world.getGameTime();
            return true;
        }
        return false;
    }

    public void runAssignment() {
        // 初始化容量
        Map<String, Integer> capacity = new HashMap<>();
        for (SRERole role : globalRolePool) {
            capacity.merge(role.identifier().toString(), 1, Integer::sum);
        }

        // 强制职业（/forceRole）：已由 ForcedRolePlanner 解析，直接兑现给被强制玩家，
        // 不再参与志愿匹配（其绑定随从与互斥剔除由 getAllRoles 阶段处理）。
        for (Map.Entry<UUID, SRERole> entry : forcedAssignments.entrySet()) {
            UUID pid = entry.getKey();
            SRERole role = entry.getValue();
            if (role != null && participantIds.contains(pid)) {
                finalAssignment.put(pid, role);
            }
        }
        // 先兑现自定义指定角色卡预留，避免在志愿匹配中被高权重玩家抢走
        for (Map.Entry<UUID, SRERole> entry : reservedCustomRoles.entrySet()) {
            UUID pid = entry.getKey();
            SRERole role = entry.getValue();
            if (role == null || !participantIds.contains(pid)) {
                continue;
            }
            String rid = role.identifier().toString();
            if (capacity.getOrDefault(rid, 0) > 0) {
                finalAssignment.put(pid, role);
                capacity.merge(rid, -1, Integer::sum);
            }
        }

        // 分阶段：手动提交玩家优先匹配
        List<UUID> manualPlayers = new ArrayList<>(manuallySubmitted);
        manualPlayers.retainAll(submittedPlayers); // 确保只包含已提交者
        manualPlayers.removeAll(finalAssignment.keySet());
        matchPhase(manualPlayers, capacity);

        // 剩余名额用于自动提交玩家
        List<UUID> autoPlayers = new ArrayList<>(submittedPlayers);
        autoPlayers.removeAll(manuallySubmitted);
        autoPlayers.removeAll(finalAssignment.keySet());
        matchPhase(autoPlayers, capacity);

        phase = Phase.RESULT;
        phaseStartTime = world == null ? 0L : world.getGameTime();
    }

    /**
     * 为一个阶段的玩家集合执行多轮志愿匹配
     */
    private void matchPhase(List<UUID> players, Map<String, Integer> capacity) {
        if (players.isEmpty())
            return;

        // 记录每个玩家当前志愿索引
        Map<UUID, Integer> currentRound = new HashMap<>();
        for (UUID pid : players)
            currentRound.put(pid, 0);

        List<UUID> unassigned = new ArrayList<>(players);
        Set<UUID> willingToRandom = new HashSet<>(); // 有 -1 意愿的玩家
        for (UUID pid : players) {
            List<Integer> prefs = submittedPreferences.get(pid);
            if (prefs != null && prefs.contains(-1))
                willingToRandom.add(pid);
        }

        int maxRounds = submittedPreferences.values().stream()
                .mapToInt(List::size).max().orElse(0);

        // 逐轮进行
        for (int round = 0; round < maxRounds; round++) {
            if (unassigned.isEmpty())
                break;

            // 收集本轮每个职业的申请者
            Map<String, List<UUID>> roleApplicants = new LinkedHashMap<>();
            for (UUID pid : new ArrayList<>(unassigned)) {
                List<Integer> prefs = submittedPreferences.get(pid);
                if (prefs == null || round >= prefs.size())
                    continue;
                int choice = prefs.get(round);
                if (choice == -1)
                    continue; // 随机志愿留到最后处理
                List<SRERole> candidates = candidatePool.get(pid);
                if (candidates == null || choice < 0 || choice >= candidates.size())
                    continue;
                SRERole target = candidates.get(choice);
                String rid = target.identifier().toString();
                roleApplicants.computeIfAbsent(rid, k -> new ArrayList<>()).add(pid);
            }

            // 每个职业处理本轮申请
            for (Map.Entry<String, List<UUID>> entry : roleApplicants.entrySet()) {
                String rid = entry.getKey();
                List<UUID> applicants = entry.getValue();
                // 按该职业对申请者的权重排序（高权重优先）
                applicants.sort((a, b) -> {
                    int w1 = getWeight(a, getRoleById(rid));
                    int w2 = getWeight(b, getRoleById(rid));
                    if (w1 != w2)
                        return Integer.compare(w2, w1);
                    return Integer.compare(Objects.hash(a, random.nextInt()), Objects.hash(b, random.nextInt()));
                });

                int slots = capacity.getOrDefault(rid, 0);
                Iterator<UUID> iter = applicants.iterator();
                while (slots > 0 && iter.hasNext()) {
                    UUID winner = iter.next();
                    finalAssignment.put(winner, getRoleById(rid));
                    capacity.merge(rid, -1, Integer::sum);
                    unassigned.remove(winner);
                    slots--;
                }
            }
        }

        // 处理有随机志愿 -1 且未分配的玩家
        List<UUID> stillUnassigned = new ArrayList<>(unassigned);
        for (UUID pid : stillUnassigned) {
            if (willingToRandom.contains(pid)) {
                List<SRERole> available = getAvailableRolesForPlayer(pid, capacity);
                if (!available.isEmpty()) {
                    available.sort(Comparator.comparingInt(r -> -getWeight(pid, r)));
                    SRERole chosen = available.get(0);
                    finalAssignment.put(pid, chosen);
                    capacity.merge(chosen.identifier().toString(), -1, Integer::sum);
                    unassigned.remove(pid);
                }
            }
        }

        // 兜底分配
        for (UUID pid : new ArrayList<>(unassigned)) {
            List<SRERole> available = getAvailableRolesForPlayer(pid, capacity);
            if (!available.isEmpty()) {
                available.sort(Comparator.comparingInt(r -> -getWeight(pid, r)));
                finalAssignment.put(pid, available.get(0));
                capacity.merge(available.get(0).identifier().toString(), -1, Integer::sum);
            } else {
                finalAssignment.put(pid, TMMRoles.CIVILIAN);
            }
            unassigned.remove(pid);
        }
    }

    // 辅助：根据职业ID获取角色对象
    private SRERole getRoleById(String rid) {
        return globalRolePool.stream()
                .filter(r -> r.identifier().toString().equals(rid))
                .findFirst().orElse(null);
    }

    public int getResultTimeLimit() {
        return resultTimeLimit;
    }

    private List<SRERole> getAvailableRolesForPlayer(UUID playerId, Map<String, Integer> capacity) {
        ServerPlayer player = players.stream().filter(p -> p.getUUID().equals(playerId)).findFirst().orElse(null);
        if (player == null)
            return List.of();
        List<SRERole> factionPool = getFactionPool(player);
        List<SRERole> available = new ArrayList<>();
        for (SRERole role : factionPool) {
            if (capacity.getOrDefault(role.identifier().toString(), 0) > 0) {
                available.add(role);
            }
        }
        if (available.isEmpty()) {
            // 回退到全池剩余
            for (SRERole role : globalRolePool) {
                if (capacity.getOrDefault(role.identifier().toString(), 0) > 0) {
                    available.add(role);
                }
            }
        }
        return available;
    }

    private int getWeight(UUID playerId, SRERole role) {
        int type = PlayerRoleWeightManager.getRoleType(role);
        return (int) (PlayerRoleWeightManager.getRoleWeightPercent(playerId, type) * 100);
    }

    // Getters
    public Phase getPhase() {
        return phase;
    }

    public long getPhaseStartTime() {
        return phaseStartTime;
    }

    public int getCommitTimeLimit() {
        return commitTimeLimit;
    }

    public int getVolunteerCount() {
        return volunteerCount;
    }

    public List<String> getMyCandidateIds(UUID uuid) {
        return candidatePool.getOrDefault(uuid, List.of()).stream()
                .map(r -> r.identifier().toString()).toList();
    }

    public Map<UUID, String> getFinalRolesAsStrings() {
        return finalAssignment.entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, e -> e.getValue().identifier().toString()));
    }

    public String getMyFinalRoleId(UUID uuid) {
        SRERole role = finalAssignment.get(uuid);
        return role != null ? role.identifier().toString() : "";
    }

    public Map<UUID, SRERole> getFinalAssignment() {
        return finalAssignment;
    }

    public enum Phase {
        WAITING, COMMIT, ADJUST, RESULT
    }

    // 提供 getter
    public int getAdjustTimeLimit() {
        return adjustTimeLimit;
    }

    // 玩家退出处理：移除该玩家所有数据，若剩余玩家均已提交则直接进入 ADJUST
    public boolean removePlayer(UUID playerId) {
        participantIds.remove(playerId);
        reservedCustomRoles.remove(playerId);
        candidatePool.remove(playerId);

        manuallySubmitted.remove(playerId);
        submittedPreferences.remove(playerId);
        submittedPlayers.remove(playerId);
        players.removeIf(p -> p.getUUID().equals(playerId));
        if (phase == Phase.COMMIT && !participantIds.isEmpty() && submittedPlayers.size() == participantIds.size()) {
            phase = Phase.ADJUST;
            phaseStartTime = world == null ? 0L : world.getGameTime();
            return true;
        }
        return false;
    }

    public void setPhase(Phase adjust) {
        this.phase = adjust;
    }

    public void setPhaseStartTime(long gameTime) {
        this.phaseStartTime = gameTime;
    }
}