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

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import io.wifi.starrailexpress.game.utils.RoleInstance;
import net.minecraft.resources.ResourceLocation;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.noellesroles.game.dragon.link.DragonDraw;
import org.agmas.noellesroles.game.roles.innocence.nurse.NurseRole;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 管理角色对应关系和配对分配
 * 支持同时分配两个关联角色（例如医生和毒师）
 */
public class RoleAssignmentManager {

    /**
     * 根据 Occupations_Roles 映射获取关联角色
     * 
     * @param role 主角色
     * @return 关联的角色，如果没有则返回null
     */
    public static ArrayList<SRERole> getCompanionRoles(SRERole role) {
        return Harpymodloader.getOccupationRoles(role);
    }

    /**
     * 检查一个角色是否有关联角色
     */
    public static boolean hasCompanionRole(SRERole role) {
        return Harpymodloader.hasOccupationRole(role);
    }

    /**
     * 尝试从 expandedRoles 中移除一个符合条件的角色实例。
     *
     * @param companion      当前被关联角色
     * @param expandedRoles  被展开的职业（可变的实例列表）
     * @param companionRoles 所有关联的职业（不可作为移除目标）
     * @param companedRoles  所有被关联的职业（不可作为移除目标）
     * @param tryLevel       匹配等级：
     *                       0 - 完全相同阵营，
     *                       1 - 忽略中立阵营，
     *                       2 - 仅区分杀手，
     *                       其他 - 匹配任意
     * @return 是否成功移除一个实例
     */
    public static boolean tryRemoveARole(SRERole companion,
            List<RoleInstance> expandedRoles,
            List<SRERole> companionRoles,
            List<SRERole> companedRoles,
            int tryLevel) {
        return tryRemoveRoleAndGet(companion, expandedRoles, companionRoles, companedRoles, tryLevel, Set.of()) != null;
    }

    /** 与 {@link #tryRemoveARole} 相同的匹配规则，但返回被移除的职业，便于统计释放的槽位数。 */
    private static SRERole tryRemoveRoleAndGet(SRERole companion,
            List<RoleInstance> expandedRoles,
            List<SRERole> companionRoles,
            List<SRERole> companedRoles,
            int tryLevel,
            Set<ResourceLocation> protectedRoleIds) {
        if (expandedRoles == null || expandedRoles.isEmpty()) {
            return null;
        }

        // 预先计算 companion 的阵营类型，避免循环内重复计算
        final int companionNormalType = PlayerRoleWeightManager.getRoleType(companion);
        final int companionIgnoreNeutralType = PlayerRoleWeightManager.getRoleType_IgnoreNeutralType(companion);
        final int companionOnlyDistinctKillerType = PlayerRoleWeightManager.getRoleType_OnlyDistinctKiller(companion);
        // 收集所有不可移除的角色标识符，用 Set 加速查找
        final Set<Object> excludedIdentifiers = new HashSet<>();
        for (SRERole r : companionRoles) {
            excludedIdentifiers.add(r.getIdentifier());
        }
        for (SRERole r : companedRoles) {
            excludedIdentifiers.add(r.getIdentifier());
        }
        if (protectedRoleIds != null && !protectedRoleIds.isEmpty()) {
            excludedIdentifiers.addAll(protectedRoleIds);
        }

        // 使用迭代器显式遍历，找到第一个匹配项后立即移除并返回
        final Iterator<RoleInstance> iterator = expandedRoles.iterator();
        while (iterator.hasNext()) {
            final RoleInstance instance = iterator.next();
            final SRERole role = instance.role();
            if (role == null) {
                iterator.remove();
                continue;
            }

            // 若角色已在排除列表中，跳过
            if (ShinjukuPair.member(role) || excludedIdentifiers.contains(role.getIdentifier())) {
                continue;
            }

            // 根据 tryLevel 判断阵营匹配条件
            final boolean conditionMet = switch (tryLevel) {
                case 0 -> PlayerRoleWeightManager.getRoleType(role) == companionNormalType;
                case 1 -> PlayerRoleWeightManager.getRoleType_IgnoreNeutralType(role) == companionIgnoreNeutralType;
                case 2 ->
                    PlayerRoleWeightManager.getRoleType_OnlyDistinctKiller(role) == companionOnlyDistinctKillerType;
                default -> true; // tryLevel >= 3 匹配任意
            };

            if (conditionMet) {
                iterator.remove();
                return role;
            }
        }

        return null;
    }

    /**
     * 为关联职业释放足够的槽位。摘星者等职业一人占 2 位，
     * 只移除 1 个角色会让该阵营凭空多出 1 个名额，最终被兜底再补一个警卫。
     */
    private static int removeRolesForCompanion(SRERole companion,
            List<RoleInstance> expandedRoles,
            List<SRERole> companionRoles,
            List<SRERole> companedRoles,
            Set<ResourceLocation> protectedRoleIds) {
        int slotsToFree = Math.max(1, companion.getOccupiedRoleCount());
        int freed = 0;
        while (freed < slotsToFree) {
            boolean removed = false;
            for (int tryLevel = 0; tryLevel <= 3 && !removed; tryLevel++) {
                SRERole removedRole = tryRemoveRoleAndGet(companion, expandedRoles, companionRoles, companedRoles,
                        tryLevel, protectedRoleIds);
                if (removedRole != null) {
                    freed += Math.max(0, removedRole.getOccupiedRoleCount());
                    removed = true;
                }
            }
            if (!removed) {
                break;
            }
        }
        // 全池只剩受保护职业时放开保护重试，保证总槽位数守恒
        if (freed < slotsToFree && protectedRoleIds != null && !protectedRoleIds.isEmpty()) {
            while (freed < slotsToFree) {
                boolean removed = false;
                for (int tryLevel = 0; tryLevel <= 3 && !removed; tryLevel++) {
                    SRERole removedRole = tryRemoveRoleAndGet(companion, expandedRoles, companionRoles, companedRoles,
                            tryLevel, Set.of());
                    if (removedRole != null) {
                        freed += Math.max(0, removedRole.getOccupiedRoleCount());
                        removed = true;
                    }
                }
                if (!removed) {
                    break;
                }
            }
        }
        return freed;
    }

    /**
     * 展开角色列表：如果角色有关联角色，添加关联角色
     * 例如：[医生] -> [医生, 毒师]
     * 注意：允许结果列表中包含重复的角色
     * 
     * @param roles 原始角色列表
     * @return 展开后的角色列表（包含所有关联角色，允许重复）
     */
    public static List<RoleInstance> expandWithCompanionRoles(
            List<RoleInstance> roles) {
        return expandWithCompanionRoles(roles, Set.of());
    }

    public static List<RoleInstance> expandWithCompanionRoles(
            List<RoleInstance> roles, Set<ResourceLocation> protectedRoleIds) {
        return expandWithCompanionRoles(roles, protectedRoleIds, false);
    }

    public static List<RoleInstance> expandWithCompanionRoles(List<RoleInstance> roles,
            Set<ResourceLocation> protectedRoleIds, boolean reservedNeutrals) {
        Set<ResourceLocation> safeProtected = protectedRoleIds == null ? Set.of() : protectedRoleIds;
        List<RoleInstance> oldRoles = ShinjukuPair.complete(roles, null, null, safeProtected);
        List<RoleInstance> expandedRoles = new ArrayList<>(oldRoles);
        List<SRERole> companionRoles = new ArrayList<>();
        List<SRERole> companedRoles = new ArrayList<>();
        for (var role : oldRoles) {
            // 新宿两席已在原阵营内落实，不能再由双向绑定各扣一次位置。
            if (ShinjukuPair.member(role.role())) continue;
            ArrayList<SRERole> companions = getCompanionRoles(role.role());
            if (!expandedRoles.contains(role)) {
                // 已被删除
                continue;
            }
            if (!companions.isEmpty()) {
                companedRoles.add(role.role());
            }
            for (var companion : companions) {
                if (companion == null) {
                    continue;
                }
                // 大局中立搭档已在主职业入池时扣位，这里只落实例，不再挤掉另一个职业。
                if (reservedNeutrals && NeutralRoleDraw.reservesPartners(role.role())
                        && NeutralRoleDraw.isNeutral(companion)) {
                    companionRoles.add(companion);
                    continue;
                }
                // 爆炸狂与恶龙少年都需要护士；已有护士时不要再挤掉一名平民。
                if (companion instanceof NurseRole && (companionRoles.contains(companion)
                        || expandedRoles.stream().anyMatch(instance -> instance.role() == companion))) continue;
                int slotsToFree = Math.max(1, companion.getOccupiedRoleCount());
                int freed = removeRolesForCompanion(companion, expandedRoles, companionRoles, companedRoles,
                        safeProtected);
                if (freed < slotsToFree) {
                    Harpymodloader.LOGGER.error(
                            "Unable to remove enough roles for linked role {} (freed {} / need {})!",
                            role.role().identifier().toString(), freed, slotsToFree);
                    Harpymodloader.LOGGER.info("{} {} {} {}", companion.toString(),
                            logArray(expandedRoles), logArray(companionRoles), logArray(companedRoles));
                }
                companionRoles.add(companion);
            }
        }

        expandedRoles.addAll(
                companionRoles.stream().map(r -> new RoleInstance(UUID.randomUUID(), r))
                        .toList());
        return expandedRoles;
    }

    private static <T> String logArray(List<T> arr) {
        return "[" + arr.stream().map(t -> t.toString()).collect(Collectors.joining(", ")) + "]";
    }

    /**
     * 添加角色对应关系
     */
    public static void addOccupationRole(SRERole mainRole, SRERole companionRole) {
        Harpymodloader.addOccupationRole(mainRole, companionRole);
    }

    public static List<RoleInstance> removeOpposingJobs(List<RoleInstance> roles, RoleAssignmentPool killerPool,
            RoleAssignmentPool neutralsPool,
            RoleAssignmentPool vigilantePool, RoleAssignmentPool civilianPool, boolean haveOccupationRoles,
            int maxDepth) {
        return removeOpposingJobs(roles, killerPool, neutralsPool, vigilantePool, civilianPool,
                haveOccupationRoles, maxDepth, null);
    }

    public static List<RoleInstance> removeOpposingJobs(List<RoleInstance> roles, RoleAssignmentPool killerPool,
            RoleAssignmentPool neutralsPool, RoleAssignmentPool vigilantePool, RoleAssignmentPool civilianPool,
            boolean haveOccupationRoles, int maxDepth, NeutralRoleDraw neutralDraw) {
        int neutralVacancies = 0;
        int neutrals = 0, civilian = 0, killer = 0, neturals_for_killer = 0, vigilante = 0;
        List<SRERole> all_roles = new ArrayList<>();
        for (var rolei : roles) {
            all_roles.add(rolei.role());
        }
        List<SRERole> new_all_roles = new ArrayList<>(all_roles);

        for (int i = 0; i < all_roles.size(); i++) {
            SRERole role = all_roles.get(i);
            if (role == null || !new_all_roles.contains(role))
                continue;
            // 双向对立检测：靠前职业（含自定义卡请求）保留，移除其后的冲突职业
            for (int j = i + 1; j < all_roles.size(); j++) {
                SRERole other = all_roles.get(j);
                if (other == null || other.equals(role) || !new_all_roles.contains(other)) {
                    continue;
                }
                if (role.opposingRoles.contains(other) || other.opposingRoles.contains(role)) {
                    int roleType = other.getRoleType();
                    while (new_all_roles.remove(other)) {
                        if (neutralDraw != null && NeutralRoleDraw.isNeutral(other)) {
                            neutralVacancies += 1 + (int) NeutralRoleDraw.companions(other).count();
                            continue;
                        }
                        // -1: Unknown - 1: Innocent - 2: Neturals but not for killer - 3: Neturals for
                        // killer - 4: Killer - 5: Vigilante
                        switch (roleType) {
                            case 1: {
                                civilian++;
                                break;
                            }
                            case 2: {
                                neutrals++;
                                break;
                            }
                            case 3: {
                                neturals_for_killer++;
                                break;
                            }
                            case 4: {
                                killer++;
                                break;
                            }
                            case 5: {
                                vigilante++;
                                break;
                            }
                            default:
                                civilian++;
                        }
                    }
                }
            }
        }
        // 缺额人数不是本局人数。沿用原配额和仍在场的主职业，避免补抽退回小局逻辑。
        if (neutralVacancies > 0 && maxDepth > 0) {
            // 教父等多占位职业被移除时，空出的玩家数少于归还的名额数。
            // 需要更多玩家时，从末尾回收多出来的普通平民，保留卡牌、地图强制及绑定职业。
            List<Integer> fillers = new ArrayList<>();
            for (int i = new_all_roles.size() - 1; i >= 0; i--) {
                SRERole candidate = new_all_roles.get(i);
                if (candidate != null && candidate.isInnocent() && !candidate.isVigilanteTeam()
                        && !candidate.isNeutrals() && !candidate.hasOccupationRoleRelation()
                        && !civilianPool.isCardRequested(candidate)
                        && !Harpymodloader.MAP_FORCED_ROLES.contains(candidate.identifier())) {
                    fillers.add(i);
                }
            }
            List<SRERole> replacements = neutralDraw.select(neutralsPool, new_all_roles,
                    neutralVacancies + fillers.size());
            int extra = NeutralRoleDraw.playerCount(replacements) - neutralVacancies;
            for (int i = 0; i < extra; i++) new_all_roles.remove((int) fillers.get(i));
            new_all_roles.addAll(replacements);
        }
        List<RoleInstance> all_role_instances = new ArrayList<>();
        for (var r : new_all_roles) {
            all_role_instances.add(new RoleInstance(UUID.randomUUID(), r));
        }
        int all = killer + civilian + neutrals + neturals_for_killer + vigilante;
        if (maxDepth <= 0 || all == 0) {
            return balancePairs(all_role_instances, killerPool, neutralsPool, vigilantePool, neutralDraw != null);
        }
        List<RoleInstance> redrawn = SREMurderGameMode.getAllRoles(killer, vigilante, neutrals + neturals_for_killer, all,
                0, killerPool, neutralsPool, vigilantePool, civilianPool, haveOccupationRoles, List.of(),
                maxDepth - 1);
        for (RoleInstance ri : redrawn) {
            SRERole r = ri.role();
            if (r == null) {
                continue;
            }
            if (!conflictsWithExisting(r, new_all_roles)) {
                all_role_instances.add(ri);
                new_all_roles.add(r);
            } else {
                SRERole replacement = drawNonConflicting(r, new_all_roles,
                        killerPool, neutralsPool, vigilantePool, civilianPool);
                all_role_instances.add(new RoleInstance(UUID.randomUUID(), replacement));
                new_all_roles.add(replacement);
            }
        }
        return balancePairs(all_role_instances, killerPool, neutralsPool, vigilantePool, neutralDraw != null);
    }

    // 在所有互斥补抽、恶龙配对完成后，再用本局尚未耗尽的两池校验新宿名额。
    private static List<RoleInstance> balancePairs(List<RoleInstance> roles, RoleAssignmentPool killers,
            RoleAssignmentPool neutrals, RoleAssignmentPool sheriffs, boolean splitNeutrals) {
        var balanced = DragonDraw.balance(roles, killers, neutrals, splitNeutrals);
        return ShinjukuPair.complete(balanced, killers, sheriffs, Set.of());
    }

    public static boolean conflictsWithExisting(SRERole candidate, Collection<SRERole> existing) {
        if (candidate == null || existing == null || existing.isEmpty()) {
            return false;
        }
        List<SRERole> candidateGroup = new ArrayList<>();
        candidateGroup.add(candidate);
        candidateGroup.addAll(Harpymodloader.getOccupationRoles(candidate));
        for (SRERole base : existing) {
            if (base == null) {
                continue;
            }
            List<SRERole> existingGroup = new ArrayList<>();
            existingGroup.add(base);
            existingGroup.addAll(Harpymodloader.getOccupationRoles(base));
            for (SRERole c : candidateGroup) {
                if (c == null) continue;
                for (SRERole x : existingGroup) {
                    if (x == null) continue;
                    if (c.opposingRoles.contains(x) || x.opposingRoles.contains(c)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static SRERole drawNonConflicting(SRERole original, Collection<SRERole> existing,
            RoleAssignmentPool killerPool, RoleAssignmentPool neutralsPool,
            RoleAssignmentPool vigilantePool, RoleAssignmentPool civilianPool) {
        int roleType = original.getRoleType();
        RoleAssignmentPool primary = switch (roleType) {
            case 4 -> killerPool;
            case 5 -> vigilantePool;
            case 2, 3 -> neutralsPool;
            default -> civilianPool;
        };
        SRERole drawn = primary == null ? null
                : primary.selectRole(r -> !ShinjukuPair.member(r) && !conflictsWithExisting(r, existing));
        if (drawn == null && primary != civilianPool && civilianPool != null) {
            drawn = civilianPool.selectRole(r -> !conflictsWithExisting(r, existing));
        }
        return drawn != null ? drawn : TMMRoles.CIVILIAN;
    }
}
