package io.wifi.starrailexpress.game.modes.funny.draft;

import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.backpack.BackpackManager;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.game.utils.RoleInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.SREDisableManager;
import org.agmas.harpymodloader.config.HarpyModLoaderConfig;
import org.agmas.harpymodloader.modifiers.SREModifier;

import java.util.*;
import java.util.function.Predicate;

public final class DraftRoleConstraints {

    private DraftRoleConstraints() {
    }

    public static boolean isOpposing(SRERole a, SRERole b) {
        if (a == null || b == null || a.equals(b))
            return false;
        return a.opposingRoles.contains(b) || b.opposingRoles.contains(a);
    }

    public static boolean conflictsWithAny(SRERole candidate, Collection<SRERole> roster) {
        if (candidate == null || roster == null || roster.isEmpty())
            return false;
        for (SRERole other : roster) {
            if (isOpposing(candidate, other))
                return true;
        }
        return false;
    }

    public static boolean isLinkedRole(SRERole role) {
        return role != null && (!role.occupationRoles.isEmpty() || !role.occupationedRoles.isEmpty());
    }

    public static List<SRERole> collectAllCompanions(SRERole role) {
        if (role == null)
            return List.of();
        List<SRERole> companions = new ArrayList<>();
        Set<SRERole> visited = new LinkedHashSet<>();
        ArrayDeque<SRERole> queue = new ArrayDeque<>();
        visited.add(role);
        queue.add(role);
        while (!queue.isEmpty()) {
            SRERole current = queue.poll();
            List<SRERole> nextList = Harpymodloader.getOccupationRoles(current);
            if (nextList == null)
                continue;
            for (SRERole comp : nextList) {
                if (comp == null)
                    continue;
                if (comp.equals(role)) {
                    if (!companions.contains(comp))
                        companions.add(comp);
                    continue;
                }
                if (visited.add(comp)) {
                    companions.add(comp);
                    queue.add(comp);
                }
            }
        }
        return companions;
    }

    public static boolean hasIncompatibleCompanion(SRERole role, Predicate<SRERole> companionAllowed) {
        if (role == null)
            return true;
        List<SRERole> companions = collectAllCompanions(role);
        if (companions.isEmpty())
            return false;
        for (int i = 0; i < companions.size(); i++) {
            SRERole comp = companions.get(i);
            if (companionAllowed != null && !companionAllowed.test(comp))
                return true;
            if (isOpposing(role, comp))
                return true;
            for (int j = i + 1; j < companions.size(); j++) {
                if (isOpposing(comp, companions.get(j)))
                    return true;
            }
        }
        return false;
    }

    public static boolean isPrimaryEligibleForDualPocket(SRERole primary) {
        return primary != null
                && !primary.isOtherModeRole()
                && primary.isAutoReset()
                && primary.canBeRandomedDefination()
                && !isLinkedRole(primary)
                && primary.getOccupiedRoleCount() <= 1;
    }

    public static int effectiveMaxCount(SRERole role, Map<ResourceLocation, Integer> roleMaxLookup,
            Set<ResourceLocation> mapEnabledRoles) {
        if (role == null)
            return 0;
        ResourceLocation id = role.identifier();
        boolean mapEnabled = mapEnabledRoles != null && mapEnabledRoles.contains(id);
        int lookup = roleMaxLookup != null ? roleMaxLookup.getOrDefault(id, 1) : 1;
        if (!mapEnabled && lookup <= 0)
            return 0;
        int base = lookup <= 0 ? 1 : lookup;
        if (role.spawnInfo != null && role.spawnInfo.maxSpawn > 0) {
            return Math.min(base, role.spawnInfo.maxSpawn);
        }
        return base;
    }

    public static boolean isBackupCandidateCompatible(SRERole candidate, SRERole primary,
            Collection<SRERole> allActiveRoles, Collection<SRERole> reservedBackups,
            Map<ResourceLocation, Integer> roleMaxLookup, Set<ResourceLocation> mapEnabledRoles) {
        if (candidate == null || primary == null || candidate.equals(primary))
            return false;
        if (RoleTeam.of(candidate) != RoleTeam.of(primary))
            return false;
        if (!candidate.isAutoReset()
                || candidate.isOtherModeRole()
                || !candidate.canBeRandomedDefination()
                || isLinkedRole(candidate)
                || candidate.getOccupiedRoleCount() > 1) {
            return false;
        }
        if (conflictsWithAny(candidate, allActiveRoles) || conflictsWithAny(candidate, reservedBackups))
            return false;
        int maxCount = effectiveMaxCount(candidate, roleMaxLookup, mapEnabledRoles);
        if (maxCount <= 0)
            return false;
        int usedCount = 0;
        if (allActiveRoles != null) {
            for (SRERole active : allActiveRoles) {
                if (candidate.equals(active))
                    usedCount++;
            }
        }
        if (reservedBackups != null) {
            for (SRERole reserved : reservedBackups) {
                if (candidate.equals(reserved))
                    usedCount++;
            }
        }
        return usedCount < maxCount;
    }

    public static List<RoleInstance> sanitizePostExpandPool(List<RoleInstance> pool,
            Set<ResourceLocation> bannedRoleIds, Predicate<SRERole> roleAllowed) {
        if (pool == null || pool.isEmpty())
            return List.of();
        List<RoleInstance> sanitized = new ArrayList<>(pool.size());
        List<SRERole> keptRoles = new ArrayList<>(pool.size());
        for (RoleInstance inst : pool) {
            if (inst == null || inst.role() == null)
                continue;
            SRERole role = inst.role();
            if (bannedRoleIds != null && bannedRoleIds.contains(role.identifier()))
                continue;
            if (roleAllowed != null && !roleAllowed.test(role))
                continue;
            if (conflictsWithAny(role, keptRoles))
                continue;
            sanitized.add(inst);
            keptRoles.add(role);
        }
        return sanitized;
    }

    public static boolean isAllowedByMapAndLobby(SRERole role, ServerLevel world, int playerCount) {
        if (role == null || Harpymodloader.VANNILA_ROLES.contains(role) || role.isOtherModeRole())
            return false;
        if (SREDisableManager.isRoleDisabled(role))
            return false;
        if (world != null) {
            AreasWorldComponent areas = AreasWorldComponent.KEY.get(world);
            if (!role.canSpawnInMap(areas.mapName, areas.areasSettings))
                return false;
            if (role.spawnInfo != null) {
                if (!role.spawnInfo.map.isEmpty() && !role.spawnInfo.map.contains(areas.mapName))
                    return false;
                if (role.spawnInfo.minEnabledPlayer >= 0 && playerCount < role.spawnInfo.minEnabledPlayer)
                    return false;
                if (role.spawnInfo.maxEnabledPlayer >= 0 && playerCount > role.spawnInfo.maxEnabledPlayer)
                    return false;
            }
        }
        boolean mapEnabled = Harpymodloader.MAP_ENABLED_ROLES != null
                && Harpymodloader.MAP_ENABLED_ROLES.contains(role.identifier());
        return mapEnabled || Harpymodloader.ROLE_MAX.getOrDefault(role.identifier(), 1) > 0;
    }

    public static boolean isAllowedInMainDraftPool(SRERole role, ServerLevel world, int playerCount,
            Set<ResourceLocation> bannedRoleIds) {
        if (role == null)
            return false;
        if (bannedRoleIds != null && bannedRoleIds.contains(role.identifier()))
            return false;
        if (!isAllowedByMapAndLobby(role, world, playerCount))
            return false;
        return !hasIncompatibleCompanion(role,
                comp -> (bannedRoleIds == null || !bannedRoleIds.contains(comp.identifier()))
                        && isAllowedByMapAndLobby(comp, world, playerCount));
    }

    public static boolean isAllowedAsRandomBackup(SRERole role, ServerLevel world, int playerCount) {
        if (!isAllowedByMapAndLobby(role, world, playerCount))
            return false;
        if (!BackpackManager.isDraftSelectable(role) || !role.canBeRandomed(world))
            return false;
        if (role == TMMRoles.CIVILIAN && !HarpyModLoaderConfig.HANDLER.instance().enableCivilianInPool)
            return false;
        return true;
    }

    public static boolean isModifierAllowedInMapAndLobby(SREModifier mod, ServerLevel world, int playerCount) {
        if (mod == null || SREDisableManager.isModifierDisabled(mod))
            return false;
        if (world != null && mod.spawnInfo != null) {
            AreasWorldComponent areas = AreasWorldComponent.KEY.get(world);
            if (!mod.spawnInfo.map.isEmpty() && !mod.spawnInfo.map.contains(areas.mapName))
                return false;
            if (mod.spawnInfo.minEnabledPlayer >= 0 && playerCount < mod.spawnInfo.minEnabledPlayer)
                return false;
            if (mod.spawnInfo.maxEnabledPlayer >= 0 && playerCount > mod.spawnInfo.maxEnabledPlayer)
                return false;
        }
        return true;
    }
}
