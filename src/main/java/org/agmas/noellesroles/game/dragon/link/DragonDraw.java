package org.agmas.noellesroles.game.dragon.link;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.event.GameplayExtensionEvents;
import io.wifi.starrailexpress.game.utils.RoleInstance;
import net.fabricmc.fabric.api.event.Event;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.events.OnGamePlayerRolesConfirm;
import org.agmas.harpymodloader.modded_murder.RoleAssignmentManager;
import org.agmas.harpymodloader.modded_murder.RoleAssignmentPool;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.roles.neutral.leader.LeaderFollowerEffects;
import org.agmas.noellesroles.role.ModRoles;

import java.util.ArrayList;
import java.util.List;

/** 少年和恶龙各占原阵营一位，不使用会额外生成实例的双向关联职业。 */
public final class DragonDraw {
    private DragonDraw() {}

    static void register() {
        var phase = Noellesroles.id("dragon_pair_check");
        var result = GameplayExtensionEvents.ROLE_POOL_RESULT;
        result.addPhaseOrdering(Event.DEFAULT_PHASE, phase);
        // 其他关联职业展开、模式替换仍可能拆散一对。此时已无原池，不能凭空补出搭档。
        result.register(phase, roles -> balance(roles, null, null));

        // 超额池截断、开局事件改派后再检查实际领取者，不改管理员指定的身份。
        OnGamePlayerRolesConfirm.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, phase);
        OnGamePlayerRolesConfirm.EVENT.register(phase, (level, assignments) -> {
            var entries = assignments.entrySet().stream()
                    .filter(e -> e.getValue() == ModRoles.DRAGON_BOY || e.getValue() == ModRoles.EVIL_DRAGON)
                    .filter(e -> Harpymodloader.FORCED_MODDED_ROLE.get(e.getKey().getUUID()) != e.getValue())
                    .toList();
            if (entries.isEmpty()) return;
            var assigned = entries.stream().map(e -> new RoleInstance(e.getKey().getUUID(), e.getValue())).toList();
            var checked = balance(assigned, null, null);
            for (int i = 0; i < entries.size(); i++) {
                if (checked.get(i) != assigned.get(i)) entries.get(i).setValue(checked.get(i).role());
            }
        });
    }

    /** 在互斥补抽之后、关联职业展开之前调用；两边任意一方先抽到都可以触发。 */
    public static List<RoleInstance> balance(List<RoleInstance> roles, RoleAssignmentPool killers,
            RoleAssignmentPool neutrals) {
        return balance(roles, killers, neutrals, false);
    }

    public static List<RoleInstance> balance(List<RoleInstance> roles, RoleAssignmentPool killers,
            RoleAssignmentPool neutrals, boolean splitNeutrals) {
        int difference = 0;
        for (RoleInstance instance : roles) {
            if (instance.role() instanceof org.agmas.noellesroles.game.dragon.DragonRole role) {
                difference += role.isKiller() ? 1 : -1;
            }
        }
        if (difference == 0) return roles;

        boolean extraBoy = difference > 0;
        SRERole excess = extraBoy ? ModRoles.DRAGON_BOY : ModRoles.EVIL_DRAGON;
        SRERole missing = extraBoy ? ModRoles.EVIL_DRAGON : ModRoles.DRAGON_BOY;
        RoleAssignmentPool source = extraBoy ? killers : neutrals;
        RoleAssignmentPool destination = extraBoy ? neutrals : killers;
        List<RoleInstance> result = new ArrayList<>(roles);
        int remaining = Math.abs(difference);
        for (int i = result.size() - 1; i >= 0 && remaining > 0; i--) {
            if (result.get(i).role() != excess) continue;
            remaining--;
            int slot = destination == null ? -1 : findSlot(result, destination, missing, splitNeutrals);
            // 必须从本局实际池中扣掉另一方，不能绕过禁用、权重、强制互斥和数量上限。
            if (slot >= 0 && destination.selectRole(role -> role == missing) != null) {
                result.set(slot, new RoleInstance(result.get(slot).uuid(), missing));
                continue;
            }

            // 无合法搭档时撤回单边，在原阵营补抽一个单槽职业；不改变总人数。
            List<SRERole> others = new ArrayList<>(result.stream().map(RoleInstance::role).toList());
            others.remove(i);
            SRERole replacement = source == null ? null : source.selectRole(role ->
                    role != excess && role != missing && role != ModRoles.LEADER && role.getOccupiedRoleCount() == 1
                            && (extraBoy || !splitNeutrals || (role.isNeutralForKiller()
                                    && !RoleAssignmentManager.hasCompanionRole(role)))
                            && !RoleAssignmentManager.conflictsWithExisting(role, others));
            if (replacement == null) replacement = extraBoy ? TMMRoles.KILLER : TMMRoles.CIVILIAN;
            result.set(i, new RoleInstance(result.get(i).uuid(), replacement));
        }
        return result;
    }

    private static int findSlot(List<RoleInstance> roles, RoleAssignmentPool pool, SRERole missing,
            boolean splitNeutrals) {
        List<SRERole> existing = roles.stream().map(RoleInstance::role).toList();
        boolean protectRecruit = existing.contains(ModRoles.LEADER)
                && existing.stream().filter(LeaderFollowerEffects::isRecruitableRole).count() <= 1;
        for (int i = roles.size() - 1; i >= 0; i--) {
            SRERole role = existing.get(i);
            // 恶龙是杀手方中立，配对时不应把其他两类的名额改成杀手方。
            if (splitNeutrals && missing == ModRoles.EVIL_DRAGON && !role.isNeutralForKiller()) continue;
            if (role == ModRoles.DRAGON_BOY || role == ModRoles.EVIL_DRAGON || role.getOccupiedRoleCount() != 1
                    || (missing == ModRoles.DRAGON_BOY ? !role.isKiller() : !role.isNeutrals())
                    || pool.isCardRequested(role) || RoleAssignmentManager.hasCompanionRole(role)
                    || (Harpymodloader.MAP_FORCED_ROLES != null && Harpymodloader.MAP_FORCED_ROLES.contains(role.identifier()))
                    || (protectRecruit && LeaderFollowerEffects.isRecruitableRole(role))) continue;
            List<SRERole> others = new ArrayList<>(existing);
            others.remove(i);
            if (!RoleAssignmentManager.conflictsWithExisting(missing, others)) return i;
        }
        return -1;
    }
}
