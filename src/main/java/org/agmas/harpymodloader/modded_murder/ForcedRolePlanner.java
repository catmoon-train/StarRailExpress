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

package org.agmas.harpymodloader.modded_murder;

import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import net.minecraft.resources.ResourceLocation;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.SREDisableManager;
import org.agmas.harpymodloader.commands.RoleCountManager;
import org.agmas.noellesroles.game.roles.neutral.leader.LeaderFollowerEffects;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * 强制职业（{@code /forceRole}）的解析与校验。
 *
 * <p>强制职业不是「把某个职业塞给某个玩家」这么简单，它必须像池子里自然抽出来的职业一样满足：
 * <ol>
 * <li><b>绑定生成</b>：主职业带出绑定职业（爆炸狂 → 护士、祈月者 → 摘星者、迪奥 → 乔乔）；
 * 绑定职业也要进池子，由别的玩家扮演。</li>
 * <li><b>互斥生成</b>：与强制职业互斥的职业必须从池子里剔除。</li>
 * <li><b>占用位置</b>：迪奥占 2 位、教父占 3 位、迷失杀手占 0 位，
 * 强制职业必须按真实占位扣减阵营名额，否则池子会凭空多出或少掉人。</li>
 * <li><b>特殊职业</b>：迷航者与船长既互斥又绑定 —— 船长不能自然刷新，但必须随迷航者一起进池。</li>
 * <li><b>safe 模式</b>：地图条件不满足、或领袖找不到可招募的中立时，整个强制职业不生效，
 * 并且不能因此在池子里留下空缺。</li>
 * </ol>
 *
 * <p>本类只做「纯计算」，不碰 Minecraft 的世界状态，方便写单元测试。
 */
public final class ForcedRolePlanner {

    /** 池类型：杀手池。 */
    public static final int POOL_KILLER = 0;
    /** 池类型：警长池。 */
    public static final int POOL_VIGILANTE = 1;
    /** 池类型：中立池。 */
    public static final int POOL_NEUTRAL = 2;
    /** 池类型：平民池。 */
    public static final int POOL_CIVILIAN = 3;

    private ForcedRolePlanner() {
    }

    // ────────────────────────────── 强制职业集合 ──────────────────────────────

    /**
     * 一次强制职业分配解析出来的结果。
     *
     * <ul>
     * <li>{@link #primaries()}：直接分给玩家的主职业；</li>
     * <li>{@link #companions()}：绑定生成出来的职业，要额外进池、由别的玩家扮演；</li>
     * <li>{@link #opposing()}：与本组互斥的职业，必须从池子里剔除；</li>
     * <li>{@link #dropped()}：因为 safe 条件不满足而没有生效的强制职业。</li>
     * </ul>
     */
    public static final class ForcedSet {
        private final List<SRERole> primaries;
        private final List<SRERole> companions;
        private final Set<SRERole> opposing;
        private final Map<UUID, SRERole> applied;
        private final List<SRERole> dropped;
        /** safe 模式的主职业：开池后若条件不满足，这些职业会被作废。 */
        private final List<SRERole> safePrimaries;
        /** 开池后被作废的强制职业（由 {@code getAllRoles} 回填）。 */
        private final List<SRERole> voided = new ArrayList<>();

        ForcedSet(List<SRERole> primaries, List<SRERole> companions, Set<SRERole> opposing,
                Map<UUID, SRERole> applied, List<SRERole> dropped, List<SRERole> safePrimaries) {
            this.primaries = List.copyOf(primaries);
            this.companions = List.copyOf(companions);
            this.opposing = Set.copyOf(opposing);
            this.applied = Map.copyOf(applied);
            this.dropped = List.copyOf(dropped);
            this.safePrimaries = List.copyOf(safePrimaries);
        }

        /** 空集合：本局没有任何强制职业。 */
        public static ForcedSet empty() {
            return new ForcedSet(List.of(), List.of(), Set.of(), Map.of(), List.of(), List.of());
        }

        /**
         * 兼容旧调用方：只把给定职业当作主职业，<b>不</b>展开绑定生成链。
         *
         * <p>旧模式（轮抽、海选等）拿到的是「已经决定好的一组职业」，
         * 它们自行处理强制职业的落位，这里保持原样，不做绑定展开与互斥剔除。
         */
        public static ForcedSet of(List<SRERole> primaries) {
            if (primaries == null || primaries.isEmpty()) {
                return empty();
            }
            List<SRERole> list = new ArrayList<>();
            for (SRERole role : primaries) {
                if (role != null) {
                    list.add(role);
                }
            }
            return new ForcedSet(list, List.of(), Set.of(), Map.of(), List.of(), List.of());
        }

        /** 直接分给玩家的主职业。 */
        public List<SRERole> primaries() {
            return primaries;
        }

        /** 绑定生成出来的职业（需要额外进池）。 */
        public List<SRERole> companions() {
            return companions;
        }

        /** 与本组互斥、必须从池子里剔除的职业。 */
        public Set<SRERole> opposing() {
            return opposing;
        }

        /** 玩家 UUID → 生效的主职业。 */
        public Map<UUID, SRERole> applied() {
            return applied;
        }

        /** 因 safe 条件不满足而没有生效的强制职业。 */
        public List<SRERole> dropped() {
            return dropped;
        }

        /** safe 模式的主职业：这些职业开池后还要再校验一次条件。 */
        public List<SRERole> safePrimaries() {
            return safePrimaries;
        }

        /** 标记某个 safe 强制职业在开池后被作废（例如领袖场上没有可招募的中立）。 */
        public void markVoided(SRERole role) {
            if (role != null && !voided.contains(role)) {
                voided.add(role);
            }
        }

        /** 开池后被作废的强制职业。 */
        public List<SRERole> voided() {
            return List.copyOf(voided);
        }

        /** 该强制职业是否已被作废。 */
        public boolean isVoided(SRERole role) {
            return role != null && voided.contains(role);
        }

        /** 全部成员：主职业 + 绑定职业（顺序稳定，可能重复）。 */
        public List<SRERole> members() {
            List<SRERole> all = new ArrayList<>(primaries.size() + companions.size());
            all.addAll(primaries);
            all.addAll(companions);
            return all;
        }

        /** 成员总数：池子需要额外填满的「位置数」以此为准。 */
        public int memberCount() {
            return primaries.size() + companions.size();
        }

        /** 全部成员占用的杀手阵营位置数。 */
        public int killerSlots() {
            return slotsOf(members(), POOL_KILLER);
        }

        /** 全部成员占用的警长阵营位置数。 */
        public int vigilanteSlots() {
            return slotsOf(members(), POOL_VIGILANTE);
        }

        /** 全部成员占用的中立阵营位置数。 */
        public int neutralSlots() {
            return slotsOf(members(), POOL_NEUTRAL);
        }

        /** 全部成员占用的平民阵营位置数（平民阵营没有独立名额池，仅供统计）。 */
        public int civilianSlots() {
            return slotsOf(members(), POOL_CIVILIAN);
        }

        private static int slotsOf(List<SRERole> roles, int poolType) {
            int slots = 0;
            for (SRERole role : roles) {
                if (poolTypeOf(role) == poolType) {
                    slots += slotCount(role);
                }
            }
            return slots;
        }
    }

    // ────────────────────────────── 展开与判定 ──────────────────────────────

    /**
     * 展开绑定生成链：返回主职业 + 与它绑定生成的职业（递归展开）。
     *
     * <p>绑定是单向声明的（{@code A.addOccupationRole(B)} 表示「出现 A 就一定出现 B」），
     * 因此只顺着 {@code occupationRoles} 展开，不会把「被绑定者」反向拉进来：
     * 单独强制摘星者不会带出祈月者。
     *
     * <p>自绑定（对立双刃绑定自己）与环形绑定都会被去重截断，不会死循环。
     */
    public static List<SRERole> expandBindings(SRERole primary) {
        List<SRERole> result = new ArrayList<>();
        if (primary == null) {
            return result;
        }
        Set<ResourceLocation> seen = new LinkedHashSet<>();
        Deque<SRERole> queue = new ArrayDeque<>();
        queue.add(primary);
        seen.add(primary.identifier());
        while (!queue.isEmpty()) {
            SRERole current = queue.poll();
            if (current == null) {
                continue;
            }
            result.add(current);
            for (SRERole companion : Harpymodloader.getOccupationRoles(current)) {
                if (companion == null) {
                    continue;
                }
                if (seen.add(companion.identifier())) {
                    queue.add(companion);
                }
            }
        }
        return result;
    }

    /**
     * 收集与给定职业互斥的职业（双向判定）。
     *
     * <p>互斥关系可以单向声明（迷航者 → 船长），所以除了「自己声明的互斥」之外，
     * 还要反向扫描职业注册表，找出「声明了与本组互斥」的职业。
     *
     * <p>组内成员自身不会被算作互斥对象 —— 迷航者与船长正是「既互斥又绑定」的一对，
     * 船长必须随迷航者一起进池，不能因为互斥关系被踢掉。
     */
    public static Set<SRERole> collectOpposing(Collection<SRERole> group) {
        return collectOpposing(group, TMMRoles.ROLES.values());
    }

    /**
     * 收集与给定职业互斥的职业（双向判定）。
     *
     * @param group    本组职业
     * @param registry 职业注册表（用于反向扫描单向声明的互斥关系）
     */
    public static Set<SRERole> collectOpposing(Collection<SRERole> group, Collection<SRERole> registry) {
        Set<SRERole> result = new LinkedHashSet<>();
        if (group == null || group.isEmpty()) {
            return result;
        }
        Set<ResourceLocation> groupIds = new LinkedHashSet<>();
        for (SRERole role : group) {
            if (role != null) {
                groupIds.add(role.identifier());
            }
        }
        for (SRERole role : group) {
            if (role == null) {
                continue;
            }
            for (SRERole other : role.opposingRoles) {
                if (other != null && !groupIds.contains(other.identifier())) {
                    result.add(other);
                }
            }
        }
        if (registry == null) {
            return result;
        }
        for (SRERole other : registry) {
            if (other == null || groupIds.contains(other.identifier())) {
                continue;
            }
            for (SRERole role : group) {
                if (role != null && other.opposingRoles.contains(role)) {
                    result.add(other);
                    break;
                }
            }
        }
        return result;
    }

    /**
     * 职业占用的位置数。
     *
     * <p>{@code occupiedRoleCount <= 0} 表示不占位置（迷失杀手）：它照样要有人扮演，
     * 但不消耗任何阵营名额。
     */
    public static int slotCount(SRERole role) {
        if (role == null) {
            return 0;
        }
        return Math.max(0, role.getOccupiedRoleCount());
    }

    /**
     * 职业归属的池子类型：杀手 / 警长 / 中立 / 平民。
     *
     * <p>与强制职业名额扣减一直使用的判定保持一致，避免「名额从一个池扣、角色从另一个池剔除」。
     */
    public static int poolTypeOf(SRERole role) {
        if (role == null) {
            return POOL_CIVILIAN;
        }
        if (role.canUseKiller()) {
            return POOL_KILLER;
        }
        if (role.isVigilanteTeam()) {
            return POOL_VIGILANTE;
        }
        if (!role.isInnocent()) {
            return POOL_NEUTRAL;
        }
        return POOL_CIVILIAN;
    }

    /** 是否是领袖职业（领袖必须场上存在可被招募的中立才会生效）。 */
    public static boolean isLeaderRole(SRERole role) {
        if (role == null) {
            return false;
        }
        return "leader".equals(role.identifier().getPath());
    }

    /**
     * 该职业在本局地图上是否允许生成。
     *
     * <p>判定内容：地图特性（{@code canSpawnInMap}）、地图白名单（{@code spawnInfo.map}）、
     * 人数上下限（{@code spawnInfo.minEnabledPlayer / maxEnabledPlayer}）。
     *
     * <p>地图名未知时不做限制 —— 没有地图信息不等于「不满足条件」。
     */
    public static boolean isMapAllowed(SRERole role, String mapName, AreasSettings settings, int playerCount) {
        if (role == null) {
            return false;
        }
        if (mapName == null) {
            return true;
        }
        var info = role.spawnInfo;
        if (info != null) {
            if (!info.map.isEmpty() && !info.map.contains(mapName)) {
                return false;
            }
            if (info.minEnabledPlayer >= 0 && playerCount < info.minEnabledPlayer) {
                return false;
            }
            if (info.maxEnabledPlayer >= 0 && playerCount > info.maxEnabledPlayer) {
                return false;
            }
        }
        return role.canSpawnInMap(mapName, settings);
    }

    /**
     * 单个职业的人数上下限判定（{@code spawnInfo.minEnabledPlayer / maxEnabledPlayer}）。
     *
     * <p>{@code -1} 表示未设置该限制。
     */
    public static boolean isPlayerCountAllowedForRole(SRERole role, int playerCount) {
        if (role == null || role.spawnInfo == null) {
            return true;
        }
        var info = role.spawnInfo;
        if (info.minEnabledPlayer >= 0 && playerCount < info.minEnabledPlayer) {
            return false;
        }
        if (info.maxEnabledPlayer >= 0 && playerCount > info.maxEnabledPlayer) {
            return false;
        }
        return true;
    }

    /**
     * 地图 {@code forcedRoles} 的人数门槛判定：职业本体与绑定生成链上的每个职业都满足各自的人数上下限。
     *
     * <p>绑定生成的职业会和主职业一起入场，所以主职业满足人数、绑定的随从职业不满足时，
     * 整条强制职业都视为不满足（与 safe 模式「整组一致」的口径相同）。
     *
     * <p>不判定地图白名单 —— {@code forcedRoles} 本来就是「把职业塞进这张地图」的开关。
     */
    public static boolean isPlayerCountAllowed(SRERole role, int playerCount) {
        if (role == null) {
            return false;
        }
        for (SRERole member : expandBindings(role)) {
            if (!isPlayerCountAllowedForRole(member, playerCount)) {
                return false;
            }
        }
        return true;
    }

    /**
     * safe 模式的放行判定（纯逻辑，便于单测）。
     *
     * @param role                    强制职业
     * @param mapAllowed              该职业（及其绑定职业）在本局地图上是否允许生成
     * @param leaderFollowerSatisfied 领袖所需的「可被招募的中立」是否已经安排妥当
     */
    public static boolean isSafeApplicable(SRERole role, boolean mapAllowed, boolean leaderFollowerSatisfied) {
        if (role == null) {
            return false;
        }
        if (!mapAllowed) {
            return false;
        }
        if (isLeaderRole(role) && !leaderFollowerSatisfied) {
            return false;
        }
        return true;
    }

    /**
     * 找一个「可以被领袖招募」的中立职业。
     *
     * <p>要求：未被禁用、不是其它模式专属、能进中立池、并且满足领袖的招募规则。
     * 找不到时返回 {@code null}（safe 模式下强制领袖就不该生效）。
     */
    public static SRERole findLeaderFollowerCandidate() {
        for (SRERole role : TMMRoles.ROLES.values()) {
            if (role == null) {
                continue;
            }
            if (Harpymodloader.VANNILA_ROLES.contains(role) || role.isOtherModeRole()) {
                continue;
            }
            if (SREDisableManager.isRoleDisabled(role)) {
                continue;
            }
            if (role == TMMRoles.CIVILIAN) {
                continue;
            }
            // 与中立池的入池条件保持一致
            boolean inNeutralPool = (!role.canUseKiller() && !role.isInnocent()) || role.isNeutrals();
            if (!inNeutralPool) {
                continue;
            }
            if (!LeaderFollowerEffects.isRecruitableRole(role)) {
                continue;
            }
            return role;
        }
        return null;
    }

    // ────────────────────────────── 解析入口 ──────────────────────────────

    /**
     * 解析上下文。
     *
     * <p>把「地图信息」「职业注册表」「地图条件判定」打包在一起，
     * 单测可以注入替身，避免在单元测试环境里加载依赖游戏运行时的全局状态。
     *
     * @param mapName      本局地图名，{@code null} 表示不做地图限制
     * @param settings     本局地图设置
     * @param playerCount  本局玩家数，用于人数上下限判定
     * @param roleRegistry 职业注册表，用于互斥关系的反向扫描
     * @param mapCondition 地图条件判定（某个职业在本局地图上是否允许生成）
     */
    public record Context(String mapName, AreasSettings settings, int playerCount,
            Collection<SRERole> roleRegistry, Predicate<SRERole> mapCondition) {

        /** 生产环境用的上下文：真实地图条件 + 完整职业注册表。 */
        public static Context of(String mapName, AreasSettings settings, int playerCount) {
            return new Context(mapName, settings, playerCount, TMMRoles.ROLES.values(),
                    role -> isMapAllowed(role, mapName, settings, playerCount));
        }
    }

    /**
     * 解析本局的强制职业，得到可以直接喂给角色池的强制职业集合。
     *
     * @param entries 玩家 UUID → 强制职业
     */
    public static ForcedSet resolve(Map<UUID, SRERole> entries, Context context) {
        if (entries == null || entries.isEmpty()) {
            return ForcedSet.empty();
        }
        List<SRERole> primaries = new ArrayList<>();
        List<SRERole> companions = new ArrayList<>();
        List<SRERole> safePrimaries = new ArrayList<>();
        Map<UUID, SRERole> applied = new LinkedHashMap<>();
        List<SRERole> dropped = new ArrayList<>();
        Map<SRERole, UUID> shinjuku = new LinkedHashMap<>();

        for (Map.Entry<UUID, SRERole> entry : entries.entrySet()) {
            SRERole role = entry.getValue();
            if (role == null) {
                continue;
            }
            boolean safe = Harpymodloader.isForcedRoleSafe(entry.getKey());
            List<SRERole> group = expandBindings(role);

            if (safe) {
                // 地图条件：组内任意一个职业不满足，整组强制职业都不生效（保持整组一致）
                boolean mapAllowed = true;
                for (SRERole member : group) {
                    if (!isMapAllowed(member, context)) {
                        mapAllowed = false;
                        break;
                    }
                }
                // 领袖的「场上必须有可被招募的中立」由开池后的判定负责：
                // getAllRoles 抽完中立后会检查这一局到底有没有可招募的中立，
                // 不满足就把整条强制领袖作废（而不是给它安排追随者）。
                if (!mapAllowed) {
                    dropped.add(role);
                    continue;
                }
            }

            // 先结算其余强制职业。双方都被点名时各自落位，不再重复添加对方为随从。
            if (ShinjukuPair.member(role)) {
                if (shinjuku.putIfAbsent(role, entry.getKey()) != null) dropped.add(role);
                continue;
            }
            if (safe) {
                safePrimaries.add(role);
            }

            applied.put(entry.getKey(), role);
            primaries.add(role);
            for (int i = 1; i < group.size(); i++) {
                companions.add(group.get(i));
            }
            // 展开链用标识符去重来截断环；大局中立的直接自绑定还需要另一名玩家和一份名额。
            if (context != null && NeutralSlots.enabled(context.playerCount())
                    && poolTypeOf(role) == POOL_NEUTRAL && role.occupationRoles.contains(role)) {
                companions.add(role);
            }
        }

        if (!shinjuku.isEmpty()) {
            SRERole first = shinjuku.keySet().iterator().next();
            SRERole partner = ShinjukuPair.partner(first);
            int players = context == null ? Integer.MAX_VALUE : context.playerCount();
            var reserved = new ArrayList<>(primaries);
            reserved.addAll(companions);
            // 名额按实际占位而非主职业个数计算；整池全被强制占满时引擎会跳过随从的分配。
            boolean fits = partner != null && reserved.size() + 2 <= players
                    && (shinjuku.size() == 2 || reserved.size() + 2 < players)
                    && ForcedSet.slotsOf(reserved, POOL_KILLER) < RoleCountManager.getKillerCount(players)
                    && ForcedSet.slotsOf(reserved, POOL_VIGILANTE) < RoleCountManager.getVigilanteCount(players)
                    && !RoleAssignmentManager.conflictsWithExisting(first, reserved);
            if (fits) {
                shinjuku.forEach((role, player) -> {
                    primaries.add(role);
                    applied.put(player, role);
                    if (Harpymodloader.isForcedRoleSafe(player)) safePrimaries.add(role);
                });
                if (!shinjuku.containsKey(partner)) companions.add(partner);
            } else {
                dropped.addAll(shinjuku.keySet());
            }
        }

        List<SRERole> members = new ArrayList<>(primaries);
        members.addAll(companions);
        Collection<SRERole> registry = context == null ? null : context.roleRegistry();
        return new ForcedSet(primaries, companions, collectOpposing(members, registry), applied, dropped,
                safePrimaries);
    }

    /**
     * 解析本局的强制职业，得到可以直接喂给角色池的强制职业集合。
     *
     * @param entries     玩家 UUID → 强制职业
     * @param mapName     本局地图名，用于 safe 模式的地图条件判定；{@code null} 表示不做地图限制
     * @param settings    本局地图设置
     * @param playerCount 本局玩家数，用于人数上下限判定
     */
    public static ForcedSet resolve(Map<UUID, SRERole> entries, String mapName, AreasSettings settings,
            int playerCount) {
        return resolve(entries, Context.of(mapName, settings, playerCount));
    }

    /** 结合上下文判定某个职业在本局是否允许生成。 */
    private static boolean isMapAllowed(SRERole role, Context context) {
        if (role == null) {
            return false;
        }
        if (context == null) {
            return true;
        }
        Predicate<SRERole> condition = context.mapCondition();
        if (condition != null) {
            return condition.test(role);
        }
        return isMapAllowed(role, context.mapName(), context.settings(), context.playerCount());
    }
}
