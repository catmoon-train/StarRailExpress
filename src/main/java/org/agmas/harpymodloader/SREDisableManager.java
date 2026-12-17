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

package org.agmas.harpymodloader;

import io.wifi.ConfigCompact.ui.RoleManageConfigUI;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMinigameTaskComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.data.ClientRoleRosterCache;
import io.wifi.starrailexpress.roster.RoleRosterManager;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import org.agmas.harpymodloader.config.HarpyModLoaderConfig;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.client.utils.RoleDisabledUtilsForClient;

import org.agmas.noellesroles.utils.TestRoleHelper;
import java.util.Set;

public class SREDisableManager {
    public static HarpyModLoaderConfig config = HarpyModLoaderConfig.instance();

    /** 运行期临时放行测试中职业，不写入配置文件。 */
    public static volatile boolean testRolesTemporarilyEnabled = false;

    /** 地图禁用的职业 ID；组件或设置缺失时返回空集合。 */
    private static Set<String> areaDisabledRoles(AreasWorldComponent areas) {
        if (areas == null || areas.areasSettings == null || areas.areasSettings.disabledRoles == null)
            return Set.of();
        return areas.areasSettings.disabledRoles;
    }

    /** 地图禁用的修饰符 ID；组件或设置缺失时返回空集合。 */
    private static Set<String> areaDisabledModifiers(AreasWorldComponent areas) {
        if (areas == null || areas.areasSettings == null || areas.areasSettings.disabledModifiers == null)
            return Set.of();
        return areas.areasSettings.disabledModifiers;
    }

    /**
     * 该职业是否被当前地图的 {@code AreasSettings.forcedRoles} 强制选择（每局开局时由
     * {@code InitModRolesMax} 刷新，对局结束后清空）。
     *
     * <p>地图强制职业的口径是「无视一切无法生成 / 禁用条件，本局必然入池」，
     * 因此它在所有禁用判定中都被视为可用。
     */
    public static boolean isMapForced(SRERole role) {
        return role != null && Harpymodloader.MAP_FORCED_ROLES != null
                && Harpymodloader.MAP_FORCED_ROLES.contains(role.identifier());
    }

    public static boolean isRoleDisabled(SRERole role) {
        return isRoleDisabledInternal(role, true);
    }

    /**
     * 仅用于界面展示（如 U 键职业介绍页）：不把「角色旅程未解锁」算作禁用，
     * 其余禁用来源（配置禁用 / 职业轮换名单 / 地图 disabledRoles / 小游戏 only 模式）
     * 与 {@link #isRoleDisabled(SRERole)} 完全一致。
     */
    public static boolean isRoleDisabledForDisplay(SRERole role) {
        return isRoleDisabledInternal(role, false);
    }

    private static boolean isRoleDisabledInternal(SRERole role, boolean respectJourneyLock) {
        if (role == null)
            return true;
        // 地图 forcedRoles：无视一切禁用（配置禁用 / 角色旅程锁定 / 职业轮换名单 / 地图
        // disabledRoles / 小游戏 only 模式），本局必然入池。
        if (isMapForced(role))
            return false;
        if (respectJourneyLock
                && io.wifi.starrailexpress.unlock.RoleJourney.locked(role.identifier().toString()))
            return true;
        if (testRolesTemporarilyEnabled && TestRoleHelper.isTestRole(role))
            return false;
        // 单人及局域网房主的服务端也运行在 CLIENT 环境，开局应读取本局名单而非异步同步的界面缓存。
        if (FabricLoader.getInstance().getEnvironmentType().equals(EnvType.CLIENT)
                && (SRE.SERVER == null || !SRE.SERVER.isSameThread())) {
            if (SREClient.areaComponent != null) {
                if (SREPlayerMinigameTaskComponent.isOnlyMinigameTaskModeActive(SREClient.areaComponent.areasSettings)
                        && SREPlayerMinigameTaskComponent.isRoleExcludedInMinigameOnlyMode(role.identifier())) {
                    return true;
                }
                if (areaDisabledRoles(SREClient.areaComponent).contains(role.identifier().toString()))
                    return true;
            }
            boolean onewayflag = false;
            if (!RoleManageConfigUI.RoleEnableStatus.isEmpty()) {
                if (!RoleManageConfigUI.RoleEnableStatus.getOrDefault(role.identifier().toString(), true))
                    return true;
                onewayflag = true;
            }
            if (ClientRoleRosterCache.snapshot().enabled) {
                if (ClientRoleRosterCache.snapshot().roleCounts.getOrDefault(role.identifier().toString(), 0) <= 0) {
                    return true;
                }
                onewayflag = true;
            }
            if (onewayflag) {
                return false;
            }
            
            
            if (RoleDisabledUtilsForClient.isInMultiplayerGame()) {
                return false;
            }
        }
        if (SRE.SERVER != null) {
            var cca = AreasWorldComponent.KEY.get(SRE.SERVER.overworld());
            if (SREPlayerMinigameTaskComponent.isOnlyMinigameTaskModeActive(cca.areasSettings)
                    && SREPlayerMinigameTaskComponent.isRoleExcludedInMinigameOnlyMode(role.identifier())) {
                return true;
            }
            if (areaDisabledRoles(cca).contains(role.identifier().toString())) {
                return true;
            }
        }
        // 优先采用本地 config
        if (config.disabled != null && config.disabled.contains(role.identifier().toString()))
            return true;
        if (!RoleRosterManager.isRoleEnabled(role))
            return true;
        return false;
    }

    public static boolean isModifierDisabled(SREModifier modifier) {
        if (modifier == null)
            return true;
        if (FabricLoader.getInstance().getEnvironmentType().equals(EnvType.CLIENT)) {
            if (SREClient.areaComponent != null) {
                if (SREPlayerMinigameTaskComponent.isOnlyMinigameTaskModeActive(SREClient.areaComponent.areasSettings)
                        && SREPlayerMinigameTaskComponent.isModifierExcludedInMinigameOnlyMode(modifier.identifier())) {
                    return true;
                }
                if (areaDisabledModifiers(SREClient.areaComponent).contains(modifier.identifier().toString()))
                    return true;
            }
            boolean onewayflag = false;
            if (!RoleManageConfigUI.ModifierEnableStatus.isEmpty()) {
                if (!RoleManageConfigUI.ModifierEnableStatus.getOrDefault(modifier.identifier().toString(), true))
                    return true;
                onewayflag = true;
            }
            if (ClientRoleRosterCache.snapshot().enabled) {
                if (ClientRoleRosterCache.snapshot().modifierCounts.getOrDefault(modifier.identifier().toString(),
                        0) <= 0) {
                    return true;
                }
                onewayflag = true;
            }
            if (onewayflag) {
                return false;
            }
            
            if (RoleDisabledUtilsForClient.isInMultiplayerGame()) {
                return false;
            }
        }

        if (SRE.SERVER != null) {
            var cca = AreasWorldComponent.KEY.get(SRE.SERVER.overworld());
            if (SREPlayerMinigameTaskComponent.isOnlyMinigameTaskModeActive(cca.areasSettings)
                    && SREPlayerMinigameTaskComponent.isModifierExcludedInMinigameOnlyMode(modifier.identifier())) {
                return true;
            }
            if (areaDisabledModifiers(cca).contains(modifier.identifier().toString())) {
                return true;
            }
        }
        // 优先采用本地 config
        if (config.disabledModifiers != null && config.disabledModifiers.contains(modifier.identifier().toString()))
            return true;
        if (!RoleRosterManager.isModifierEnabled(modifier))
            return true;
        return false;
    }

    public static boolean isRoleRosterDisabled(SRERole role) {
        if (FabricLoader.getInstance().getEnvironmentType().equals(EnvType.CLIENT)) {
            if (!ClientRoleRosterCache.snapshot().enabled)
                return false;

            if (ClientRoleRosterCache.snapshot().roleCounts.getOrDefault(role.identifier().toString(), 0) <= 0) {
                return true;
            }
            return false;
        }
        if (!RoleRosterManager.isRoleEnabled(role))
            return true;
        return false;
    }

    public static boolean isModifierRosterDisabled(SREModifier modifier) {
        if (FabricLoader.getInstance().getEnvironmentType().equals(EnvType.CLIENT)) {
            if (!ClientRoleRosterCache.snapshot().enabled)
                return false;

            if (ClientRoleRosterCache.snapshot().modifierCounts.getOrDefault(modifier.identifier().toString(),
                    0) <= 0) {
                return true;
            }
            return false;
        }
        if (!RoleRosterManager.isModifierEnabled(modifier))
            return true;
        return false;
    }

    public static boolean isRoleConfigDisabled(SRERole role) {
        if (role != null && io.wifi.starrailexpress.unlock.RoleJourney.locked(role.identifier().toString()))
            return true;
        if (FabricLoader.getInstance().getEnvironmentType().equals(EnvType.CLIENT)) {
            if (!RoleManageConfigUI.RoleEnableStatus.isEmpty()) {
                if (!RoleManageConfigUI.RoleEnableStatus.getOrDefault(role.identifier().toString(), true))
                    return true;
                return false;
            }
        }
        // 优先采用本地 config
        if (config.disabled != null && config.disabled.contains(role.identifier().toString()))
            return true;
        return false;
    }

    public static boolean isModifierConfigDisabled(SREModifier modifier) {
        if (FabricLoader.getInstance().getEnvironmentType().equals(EnvType.CLIENT)) {
            if (!RoleManageConfigUI.ModifierEnableStatus.isEmpty()) {
                if (!RoleManageConfigUI.ModifierEnableStatus.getOrDefault(modifier.identifier().toString(), true))
                    return true;
                return false;
            }
        }
        // 优先采用本地 config
        if (config.disabledModifiers != null && config.disabledModifiers.contains(modifier.identifier().toString()))
            return true;
        return false;
    }
}
