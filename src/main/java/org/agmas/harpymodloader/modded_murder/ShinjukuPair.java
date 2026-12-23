package org.agmas.harpymodloader.modded_murder;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.game.utils.RoleInstance;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.resources.ResourceLocation;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.events.OnGamePlayerRolesConfirm;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.roles.shinjuku.GojoRole;
import org.agmas.noellesroles.game.roles.shinjuku.SukunaRole;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** 新宿是跨阵营的一对一绑定，不使用普通绑定的跨阵营腾位或重复补人。 */
public final class ShinjukuPair {
    private ShinjukuPair() {}

    static boolean member(SRERole role) {
        return role instanceof SukunaRole || role instanceof GojoRole;
    }

    static SRERole partner(SRERole role) {
        for (SRERole other : role.occupationRoles) {
            if (member(other) && other.getClass() != role.getClass() && other.occupationRoles.contains(role)) return other;
        }
        return null;
    }

    /** 超额截断、开局事件改派后只撤回孤立或重复的身份，不再挤占其他玩家。 */
    public static void register() {
        var phase = Noellesroles.id("shinjuku_pair_check");
        OnGamePlayerRolesConfirm.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, phase);
        OnGamePlayerRolesConfirm.EVENT.register(phase, (level, assignments) -> {
            if (assignments.values().stream().noneMatch(ShinjukuPair::member)) return;
            var entries = new ArrayList<>(assignments.entrySet());
            var roles = entries.stream().map(e -> new RoleInstance(e.getKey().getUUID(), e.getValue())).toList();
            var checked = complete(roles, null, null, null);
            for (int i = 0; i < entries.size(); i++) {
                if (checked.get(i) != roles.get(i)) entries.get(i).setValue(checked.get(i).role());
            }
        });
    }

    /** 例如祈月者已预订两个警长位，这两个位置不能再给五条悟，逼得摘星者向平民借位。 */
    private static boolean seatsAvailable(List<SRERole> roles) {
        int killers = 0, sheriffs = 0;
        for (SRERole role : roles) {
            if (role == null) continue;
            if (member(role) || !role.hasOccupationRoleRelation()) {
                if (role.isKiller()) killers += ForcedRolePlanner.slotCount(role);
                if (role.isVigilanteTeam()) sheriffs += ForcedRolePlanner.slotCount(role);
            }
            if (member(role)) continue;
            for (SRERole companion : role.occupationRoles) {
                if (companion == null) continue;
                if (companion.isKiller()) killers -= ForcedRolePlanner.slotCount(companion);
                if (companion.isVigilanteTeam()) sheriffs -= ForcedRolePlanner.slotCount(companion);
            }
        }
        return killers > 0 && sheriffs > 0;
    }

    /**
     * 两边都抽中时沿用原实例。只抽中一边时，另一边必须仍能从自己的池中抽到，
     * 且只能原位置换一个未受保护的同阵营单槽职业。无合法搭档就同阵营补抽。
     * 直接调用绑定展开时没有抽签池；最终确认时 protectedIds 为 null，禁止再置换。
     */
    static List<RoleInstance> complete(List<RoleInstance> roles, RoleAssignmentPool killers,
            RoleAssignmentPool sheriffs, Set<ResourceLocation> protectedIds) {
        int first = -1;
        for (int i = 0; i < roles.size(); i++) {
            if (member(roles.get(i).role())) {
                first = i;
                break;
            }
        }
        if (first < 0) return roles;
        var result = new ArrayList<>(roles);
        var existing = new ArrayList<>(roles.stream().map(RoleInstance::role).toList());
        SRERole primary = existing.get(first);
        SRERole partner = partner(primary);
        int second = -1;
        if (partner != null && !RoleAssignmentManager.conflictsWithExisting(primary, existing)
                && (protectedIds == null || seatsAvailable(existing))) {
            second = existing.indexOf(partner);
            if (second < 0 && protectedIds != null) {
                RoleAssignmentPool pool = partner.isVigilanteTeam() ? sheriffs : killers;
                for (int i = 0; i < existing.size(); i++) {
                    SRERole slot = existing.get(i);
                    if (slot == null || slot.getOccupiedRoleCount() != 1 || slot.isNeutrals()
                            || ForcedRolePlanner.poolTypeOf(slot) != ForcedRolePlanner.poolTypeOf(partner)
                            || slot.hasOccupationRoleRelation() || protectedIds.contains(slot.identifier())
                            || Harpymodloader.MAP_FORCED_ROLES.contains(slot.identifier())
                            || (pool != null && pool.isCardRequested(slot))) continue;
                    if (pool != null && pool.selectRole(r -> r == partner) == null) break;
                    second = i;
                    result.set(i, new RoleInstance(roles.get(i).uuid(), partner));
                    existing.set(i, partner);
                    break;
                }
            }
        }
        for (int i = first; i < roles.size(); i++) {
            SRERole role = existing.get(i);
            if (!member(role) || (second >= 0 && (i == first || i == second))) continue;
            RoleAssignmentPool pool = role.isVigilanteTeam() ? sheriffs : killers;
            SRERole replacement = pool == null ? null : pool.selectRole(r -> !member(r)
                    && ForcedRolePlanner.poolTypeOf(r) == ForcedRolePlanner.poolTypeOf(role)
                    && r.getOccupiedRoleCount() == 1 && !r.hasOccupationRoleRelation()
                    && !RoleAssignmentManager.conflictsWithExisting(r, existing));
            if (replacement == null) replacement = role.isVigilanteTeam() ? TMMRoles.VIGILANTE : TMMRoles.KILLER;
            result.set(i, new RoleInstance(roles.get(i).uuid(), replacement));
            existing.set(i, replacement);
        }
        return result;
    }
}
