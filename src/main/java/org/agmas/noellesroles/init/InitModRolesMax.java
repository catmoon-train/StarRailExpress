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

package org.agmas.noellesroles.init;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.SREConfig.AutoPresetInfo;
import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.api.EggRoleInterface;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.TouhouRoleInterface;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.roster.RoleRosterManager;
import io.wifi.starrailexpress.event.OnGameEnd;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.SREDisableManager;
import org.agmas.harpymodloader.events.GameInitializeEvent;
import org.agmas.harpymodloader.modded_murder.RoleAssignmentManager;
import org.agmas.harpymodloader.modded_murder.ForcedRolePlanner;
import org.agmas.harpymodloader.modifiers.EggModifier;
import org.agmas.harpymodloader.modifiers.HMLModifiers;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.harpymodloader.modifiers.TouhouModifier;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.config.SpawnInfoConfig;
import org.agmas.noellesroles.config.SpawnInfoConfig.SpawnInfo;
import org.agmas.noellesroles.game.modifier.NRModifiers;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.TraitorAndModifiers;
import org.agmas.noellesroles.role.touhou.THRedHouseRoles;

import pro.fazeclan.river.stupid_express.StupidExpress;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

public class InitModRolesMax {
    public static Random random = new Random();
    public static boolean isEggEnabled = false;
    public static boolean isTouhouEnabled = false;

    public static void autoChangePresent() {
        // 自动切换预设：游戏结束时应用配置的预设，使其在下一局游戏中生效
        io.wifi.starrailexpress.SREConfig sreConfig = io.wifi.starrailexpress.SREConfig.instance();
        if (sreConfig.enableRoundBasedAutoPreset) {
            // 按游戏轮数自动切换预设
            sreConfig.roundBasedCurrentRound++;
            int round = sreConfig.roundBasedCurrentRound;
            int need = 0;
            AutoPresetInfo selectedInfo = null;
            for (AutoPresetInfo info : SREConfig.instance().roundBasedPreset) {
                need += info.advanceCount;
                if (round >= need) {
                    selectedInfo = info;
                    break;
                }
            }
            String nextPreset;
            if (selectedInfo != null) {
                nextPreset = selectedInfo.presetName;
            } else {
                nextPreset = sreConfig.roundBasedPresetAllRoles;
                sreConfig.enableRoundBasedAutoPreset = false;
                SREConfig.HANDLER.save();
                org.agmas.harpymodloader.config.HarpyModLoaderConfig.HANDLER.save();
            }
            org.agmas.harpymodloader.config.HarpyModLoaderConfig hml = org.agmas.harpymodloader.config.HarpyModLoaderConfig.HANDLER
                    .instance();
            if (nextPreset == null || nextPreset.isBlank()) {
                // 全部职业启用：清空禁用列表
                hml.getDisabled().clear();
                hml.disabledModifiers.clear();
                sreConfig.enableRoundBasedAutoPreset = false;
                SREConfig.HANDLER.save();
                org.agmas.harpymodloader.config.HarpyModLoaderConfig.HANDLER.save();
                SRE.LOGGER.info("[AutoPreset] 第{}局结束，已启用全部职业", round);
            } else {
                boolean applied = org.agmas.noellesroles.commands.PresetCommand.applyPresetByName(nextPreset);
                if (applied) {
                    SRE.LOGGER.info("[AutoPreset] 第{}局结束，已自动应用预设: {}", round, nextPreset);
                } else {
                    SRE.LOGGER.warn("[AutoPreset] 第{}局结束，未找到预设 '{}'，跳过自动切换", round, nextPreset);
                }
            }
            // 保存当前使用预设和已进行轮数到配置
            sreConfig.roundBasedCurrentPreset = (nextPreset != null) ? nextPreset : "";
            io.wifi.starrailexpress.SREConfig.HANDLER.save();
        }
    }

    public static int SPLIT_PERSONALITY_CHANCE = 6; // 6 in 100
    public static int REFUGEE_CHANCE = 10; // 10 in 100
    public static int EGGS_CHANCE = 10;
    public static int TOUHOU_CHANCE = 10;

    /** MODIFIER_MAX 的「无限制」约定值，见 Harpymodloader.MODIFIER_MAX 注释。 */
    private static final int MODIFIER_MAX_UNLIMITED = -2;

    public static void registerStatics() {
        // 无需注册默认为1.
        // ==================== 设置角色数量限制 ====================
        // 某些角色可能需要限制每局游戏中的数量
        // 复仇者每局只能有 1 个
        // 同时出现
        Harpymodloader.addOccupationRole(ModRoles.ENGINEER, ModRoles.LOCKSMITH);
        Harpymodloader.addOccupationRole(ModRoles.MA_CHEN_XU, ModRoles.GUEST_GHOST);
        Harpymodloader.addOccupationRole(ModRoles.GANGSTERS, ModRoles.FITTER);
        // 爆炸狂、恶龙少年均关联护士；两者同局时共用一个护士。
        Harpymodloader.addOccupationRole(ModRoles.BOOM_MANIAC, ModRoles.NURSE);
        Harpymodloader.addOccupationRole(ModRoles.DRAGON_BOY, ModRoles.NURSE);

        RoleAssignmentManager.addOccupationRole(ModRoles.POISONER, ModRoles.DOCTOR);
        RoleAssignmentManager.addOccupationRole(ModRoles.INFECTED, ModRoles.DOCTOR);
        RoleAssignmentManager.addOccupationRole(ModRoles.DIO, ModRoles.JOJO);
        RoleAssignmentManager.addOccupationRole(ModRoles.WATER_GHOST, ModRoles.DIVER);

        Harpymodloader.setRoleMaximum(ModRoles.CONDUCTOR_ID, 0);
        Harpymodloader.setRoleMaximum(THRedHouseRoles.MAID_SAKUYA, 0);
        Harpymodloader.setRoleMaximum(ModRoles.DIO, 0);
        Harpymodloader.setRoleMaximum(ModRoles.BETTER_VIGILANTE, 0);
        Harpymodloader.setRoleMaximum(THRedHouseRoles.BAKA, 0);
        Harpymodloader.setRoleMaximum(THRedHouseRoles.HOAN_MEIRIN, 0);
        Harpymodloader.setRoleMaximum(THRedHouseRoles.PACHURI, 0);
        Harpymodloader.setRoleMaximum(THRedHouseRoles.FURANDORU, 0);
        Harpymodloader.setRoleMaximum(THRedHouseRoles.REMILIA, 0);
        Harpymodloader.setRoleMaximum(ModRoles.MANIPULATOR, 0);
        Harpymodloader.setRoleMaximum(ModRoles.EXECUTIONER_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.VULTURE_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.JESTER_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.MORPHLING_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.SILENCER_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.BARTENDER_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.NOISEMAKER_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.PHANTOM_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.AWESOME_BINGLUS_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.SWAPPER_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.VOODOO_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.CORONER_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.RECALLER_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.BROADCASTER_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.GAMBLER_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.GLITCH_ROBOT_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.GHOST_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.THIEF_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.MERCENARY_ID, 0);
        Harpymodloader.setRoleMaximum(ModRoles.BANDIT_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.BOMBER_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.OLDMAN_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.JOJO_ID, 0);
        Harpymodloader.setRoleMaximum(ModRoles.CHEF_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.FORTUNETELLER_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.WIND_YAOSE_ID, 1);
        Harpymodloader.setRoleMaximum(ModRoles.RESCUER_ID, 1);
        // 消防员不单独刷新，只能随纵火犯绑定生成
        Harpymodloader.setRoleMaximum(ModRoles.FIREFIGHTER_ID, 0);

        // 叛徒设置为0
        Harpymodloader.setRoleMaximum(TraitorAndModifiers.TRAITOR_ID, 0);

        // 飞行员和影隼初始为0

        // 设置飞行员和影隼绑定生成
        RoleAssignmentManager.addOccupationRole(ModRoles.SHADOW_FALCON, ModRoles.PILOT);

        // 设置猎人和驯马师绑定生成
        RoleAssignmentManager.addOccupationRole(ModRoles.HUNTER, ModRoles.TAMER);
    }

    public static void registerDynamic() {
        // 对局结束后清掉地图强制 / 地图启用集合：它们只在本局有效，避免残留到下一局的大厅阶段
        // （尤其是被 forcedRoles 放行的禁用职业，不该在局外继续被视为启用）。
        OnGameEnd.EVENT.register((level, game) -> {
            Harpymodloader.MAP_ENABLED_ROLES.clear();
            Harpymodloader.MAP_FORCED_ROLES.clear();
        });
        GameInitializeEvent.EVENT.register((serverLevel, gameWorldComponent, players) -> {
            // 每局开局先清空，再在最后一步（applyMapForcedSettings）按当前地图重新登记。
            Harpymodloader.MAP_ENABLED_ROLES.clear();
            Harpymodloader.MAP_FORCED_ROLES.clear();
            // 从配置应用角色概率
            applyRoleChanceFromConfig();

            // 获取当前地图ID
            String currentMap = "unknown";
            AreasSettings areasSettings = new AreasSettings();
            if (serverLevel.getServer() != null) {
                var areas = io.wifi.starrailexpress.cca.AreasWorldComponent.KEY.get(serverLevel);
                if (areas != null && areas.mapName != null && areas.areasSettings != null) {
                    currentMap = areas.mapName;
                    areasSettings = areas.areasSettings;
                }
            }

            autoRoleMaxCount(serverLevel, gameWorldComponent, players, areasSettings);
            autoModifierMaxCount(serverLevel, gameWorldComponent, players, areasSettings);

            autoChangePresent();

            final int players_count = serverLevel.getServer().getPlayerCount();
            initModifiersCount(players_count);

            // 彩蛋角色/修饰符数量
            if (players_count >= NoellesRolesConfig.instance().minPlayerForEggRoles
                    && random.nextInt(0, 100) <= EGGS_CHANCE) {
                isEggEnabled = true;
                for (var a : TMMRoles.ROLES.values()) {
                    if (a instanceof EggRoleInterface) {
                        int max = a.getRoundMaxCount(serverLevel, gameWorldComponent, players, currentMap,
                                areasSettings);
                        if (max >= 0) {
                            Harpymodloader.setRoleMaximum(a, max);
                        }
                    }
                }

                for (var a : HMLModifiers.MODIFIERS) {
                    if (a instanceof EggModifier) {
                        int max = a.getRoundMaxCount(serverLevel, gameWorldComponent, players, currentMap);
                        if (max >= 0) {
                            Harpymodloader.MODIFIER_MAX.put(a.identifier(), max);
                        }
                    }
                }
            } else {
                isEggEnabled = false;

                for (var a : HMLModifiers.MODIFIERS) {
                    if (a instanceof EggModifier) {
                        Harpymodloader.MODIFIER_MAX.put(a.identifier(), 0);
                    }
                }
                for (var a : TMMRoles.ROLES.values()) {
                    if (a instanceof EggRoleInterface) {
                        Harpymodloader.setRoleMaximum(a, poolFamilyRoundMax(a, serverLevel, gameWorldComponent,
                                players, currentMap, areasSettings));
                    }
                }

            }

            {
                // 好人中立
                var neutralRoles = new ArrayList<SRERole>();
                for (var r : TMMRoles.ROLES.values()) {
                    if (SREDisableManager.isRoleDisabled(r))
                        continue;
                    if (r.isNeutrals() && r.isNeutralForInnocent()) {
                        int maxCount = Harpymodloader.ROLE_MAX.getOrDefault(r.identifier(), 0);
                        if (maxCount > 0) {
                            while (maxCount > 0) {
                                neutralRoles.add(r);
                                maxCount--;
                            }
                            Harpymodloader.setRoleMaximum(r, 0);
                        }
                    }
                }
                Collections.shuffle(neutralRoles);
                int neutralsForInnocent = 0;
                neutralsForInnocent = Math.max(0, (int) (players_count / 15f));
                for (int i = 0; i < neutralsForInnocent && i < neutralRoles.size(); i++) {
                    var r = neutralRoles.get(i);
                    Harpymodloader.setRoleMaximum(r, Harpymodloader.ROLE_MAX.getOrDefault(r.identifier(), 0) + 1);
                }
            }
            {
                // 杀手中立
                var neutralRoles = new ArrayList<SRERole>();
                for (var r : TMMRoles.ROLES.values()) {
                    if (SREDisableManager.isRoleDisabled(r))
                        continue;
                    if (r.isNeutrals() && r.isNeutralForKiller()) {
                        int maxCount = Harpymodloader.ROLE_MAX.getOrDefault(r.identifier(), 0);
                        if (maxCount > 0) {
                            while (maxCount > 0) {
                                neutralRoles.add(r);
                                maxCount--;
                            }
                            Harpymodloader.setRoleMaximum(r, 0);
                        }
                    }
                }
                Collections.shuffle(neutralRoles);
                int neutralForKillers = 0;
                neutralForKillers = Math.max(0, (int) (players_count / 6f));
                for (int i = 0; i < neutralForKillers && i < neutralRoles.size(); i++) {
                    var r = neutralRoles.get(i);
                    Harpymodloader.setRoleMaximum(r, Harpymodloader.ROLE_MAX.getOrDefault(r.identifier(), 0) + 1);
                }
            }
            // 动态大小
            Random random = new Random();

            // 获取配置
            NoellesRolesConfig config = NoellesRolesConfig.HANDLER.instance();

            // 东方角色/修饰符数量
            if (players_count >= config.minPlayerForTouhouRoles && random.nextInt(0, 100) < TOUHOU_CHANCE) {
                isTouhouEnabled = true;
                for (var a : TMMRoles.ROLES.values()) {
                    if (a instanceof TouhouRoleInterface) {
                        int max = a.getRoundMaxCount(serverLevel, gameWorldComponent, players, currentMap,
                                areasSettings);
                        if (max >= 0) {
                            Harpymodloader.setRoleMaximum(a, max);
                        }
                    }
                }
                for (var a : HMLModifiers.MODIFIERS) {
                    if (a instanceof TouhouModifier) {
                        int max = a.getRoundMaxCount(serverLevel, gameWorldComponent, players, currentMap);
                        if (max >= 0) {
                            Harpymodloader.MODIFIER_MAX.put(a.identifier(), max);
                        }
                    }
                }
            } else {
                isTouhouEnabled = false;
                for (var a : TMMRoles.ROLES.values()) {
                    if (a instanceof TouhouRoleInterface) {
                        Harpymodloader.setRoleMaximum(a, poolFamilyRoundMax(a, serverLevel, gameWorldComponent,
                                players, currentMap, areasSettings));
                    }
                }
                for (var a : HMLModifiers.MODIFIERS) {
                    if (a instanceof TouhouModifier) {
                        Harpymodloader.setModifierMaximum(a, 0);
                    }
                }
            }

            applySpecialVigilanteRoles(serverLevel, players_count, config, random, currentMap);

            // 地图强制职业/修饰符：放在最后应用，覆盖上面全部概率判定结果
            applyMapForcedSettings(areasSettings, players.size());
            // 旧配置和地图强制刷新也不得分配多个梦者，保留未抽中或禁用的结果。
            Harpymodloader.MODIFIER_MAX.computeIfPresent(org.agmas.noellesroles.game.modifier.NRModifiers.DREAMER.identifier(),
                    (id, count) -> count == MODIFIER_MAX_UNLIMITED || count > 1 ? 1 : count);

            // safe 模式强制职业校验：放在最后，此时地图信息与职业数量都已确定
            applySafeForcedRoles(currentMap, areasSettings, players.size());
        });
    }

    /**
     * safe 模式强制职业校验。
     *
     * <p>{@code /forceRole <玩家> <职业> safe} 表示「条件不满足就不要这个职业」：
     * <ul>
     * <li>职业（及其绑定生成的职业）只在这张地图上能刷新 → 地图不满足时强制职业作废；</li>
     * <li>职业是领袖 → 场上必须存在可被领袖招募的中立，否则强制职业作废。</li>
     * </ul>
     *
     * <p>作废的强制职业直接从强制表里移除：该玩家按正常流程参与分配，
     * 阵营名额也没有被提前扣掉，因此职业池不会因此出现空缺。
     */
    private static void applySafeForcedRoles(String currentMap, AreasSettings areasSettings, int playerCount) {
        if (Harpymodloader.FORCED_MODDED_ROLE.isEmpty())
            return;
        for (var entry : new ArrayList<>(Harpymodloader.FORCED_MODDED_ROLE.entrySet())) {
            UUID playerId = entry.getKey();
            if (!Harpymodloader.isForcedRoleSafe(playerId))
                continue;
            SRERole role = entry.getValue();
            if (role == null)
                continue;
            // 地图条件：绑定生成链上的任意一个职业不满足，整组强制职业都不生效
            boolean mapAllowed = true;
            for (SRERole member : ForcedRolePlanner.expandBindings(role)) {
                if (!ForcedRolePlanner.isMapAllowed(member, currentMap, areasSettings, playerCount)) {
                    mapAllowed = false;
                    break;
                }
            }
            // 领袖条件：领袖必须有可被招募的中立
            boolean leaderSatisfied = true;
            if (mapAllowed && ForcedRolePlanner.isLeaderRole(role)) {
                leaderSatisfied = ForcedRolePlanner.findLeaderFollowerCandidate() != null;
            }
            if (!ForcedRolePlanner.isSafeApplicable(role, mapAllowed, leaderSatisfied)) {
                SRE.LOGGER.warn("[ForceRole] 强制职业 {} 在本局地图/条件下不满足，已忽略（safe 模式）",
                        role.identifier().toString());
                Harpymodloader.FORCED_MODDED_ROLE.remove(playerId);
                Harpymodloader.FORCED_MODDED_ROLE_SAFE.remove(playerId);
            }
        }
    }

    /**
     * 整族随机开关（东方职业 / 彩蛋职业）判定为「本局不启用」时用的数量。
     *
     * <p>
     * 池外职业照旧清零，但<b>本局职业池显式列出的职业不能跟着清零</b>：职业池投票选中的是
     * 「本局允许出现的职业」，抽到东方池却一个东方职业都抽不出来，东方池里的警长阵营
     * （全部是东方职业）就永远是空的，只能退回警卫 / 义警甚至没有警长。
     *
     * <p>
     * 池内职业在这里只绕过整族开关，仍然走它自己注册的刷新配置
     * （{@link SRERole#getRoundMaxCount}）：人数门槛、地图限制与概率照样生效。
     *
     * @return 池外职业返回 0（保持原来的整族关闭）；池内职业返回自身配置算出的数量
     */
    private static int poolFamilyRoundMax(SRERole role, ServerLevel serverLevel,
            SREGameWorldComponent gameWorldComponent, List<ServerPlayer> players, String mapName,
            AreasSettings areasSettings) {
        // 池外职业、以及仍被禁用（本地 disabled / 地图 disabledRoles）的职业都返回 0：禁用优先，
        // 职业池只是「本局允许这些职业」，不是绕过禁用的白名单。
        if (role == null || !RoleRosterManager.isPoolEnforced(role) || SREDisableManager.isRoleDisabled(role))
            return 0;
        // -1 表示「不调整」，在整族关闭的语境下按 0 处理
        return Math.max(0, role.getRoundMaxCount(serverLevel, gameWorldComponent, players, mapName, areasSettings));
    }

    /**
     * 应用地图设置里的强制职业/修饰符（{@code AreasSettings.enabledRoles} / {@code forcedRoles} /
     * {@code enabledModifiers} / {@code forcedModifiers}）。
     *
     * <p>
     * 本方法在游戏初始化事件的最后调用：此时彩蛋/东方开关、中立职业配额、特殊义警等随机判定都已算完，
     * 这里的写入会覆盖它们，即「无视原本的概率生成条件」。
     * <ul>
     * <li>{@code enabled*}：强制进入选择池，数量取该职业/修饰符配置的最大数量（未配置则为 1）</li>
     * <li>{@code forced*}：在 enabled 的基础上，职业池内权重拉满（优先被抽中），修饰符不限制数量（尽可能多分配）</li>
     * </ul>
     * 职业：{@code forcedRoles} 优先级最高 —— 无视禁用与大部分生成限制（配置禁用 / 角色旅程锁定 /
     * 职业轮换名单 / 地图 disabledRoles / 概率 / 刷新数量上限），本局必然入池；
     * 但<b>仍受人数门槛限制</b>：本局人数不满足该职业（或它绑定生成的职业）的最低 / 最高人数时，
     * 整条 {@code forcedRoles} 不生效（见 {@link ForcedRolePlanner#isPlayerCountAllowed}）。
     * {@code enabledRoles} 仍遵守「禁用优先」，被禁用时不生效并记录警告日志。
     * 修饰符：被禁用的修饰符不会被强制（禁用优先），只记录一条警告日志。
     * 互斥（opposing）与关联职业逻辑不受影响。
     */
    private static void applyMapForcedSettings(AreasSettings areasSettings, int playerCount) {
        if (areasSettings == null)
            return;
        // MAP_ENABLED_ROLES / MAP_FORCED_ROLES 已在本监听器开头清空，这里只负责按当前地图重新登记。

        for (String id : safeSet(areasSettings.enabledRoles)) {
            applyRoleSetting(id, false, playerCount);
        }
        for (String id : safeSet(areasSettings.forcedRoles)) {
            applyRoleSetting(id, true, playerCount);
        }
        for (String id : safeSet(areasSettings.enabledModifiers)) {
            applyModifierSetting(id, false);
        }
        for (String id : safeSet(areasSettings.forcedModifiers)) {
            applyModifierSetting(id, true);
        }
    }

    private static void applyRoleSetting(String rawId, boolean forced, int playerCount) {
        String listName = forced ? "forcedRoles" : "enabledRoles";
        SRERole role = resolveRole(rawId);
        if (role == null) {
            SRE.LOGGER.warn("[MapForce] 地图 {} 里的职业 '{}' 不存在，已忽略", listName, rawId);
            return;
        }
        int maxCount = role.spawnInfo != null && role.spawnInfo.maxSpawn > 0 ? role.spawnInfo.maxSpawn : 1;
        if (forced) {
            // 地图 forcedRoles 同样受人数门槛限制：职业本体或它绑定生成的职业不满足本局人数时，
            // 整条强制职业不生效（此时不放行，职业保持原本「人数不足 → 不刷新」的结果）。
            if (!ForcedRolePlanner.isPlayerCountAllowed(role, playerCount)) {
                SRE.LOGGER.info("[MapForce] 本局 {} 人不满足职业 {}（含绑定职业）的最低 / 最高人数限制，地图 forcedRoles 不生效",
                        playerCount, role.identifier());
                return;
            }
            // 地图 forcedRoles：无视一切禁用 / 无法生成条件，本局必然入池。
            boolean wasDisabled = SREDisableManager.isRoleDisabled(role);
            // 先登记进集合：SREDisableManager#isRoleDisabled 会据此放行该职业（含后续所有选角模式）。
            Harpymodloader.MAP_FORCED_ROLES.add(role.identifier());
            Harpymodloader.MAP_ENABLED_ROLES.add(role.identifier());
            Harpymodloader.setRoleMaximum(role, Math.max(1, maxCount));
            if (wasDisabled) {
                SRE.LOGGER.info("[MapForce] 职业 {} 本处于禁用 / 无法生成状态，但已被地图 forcedRoles 覆盖：本局必然入池",
                        role.identifier());
            }
            return;
        }
        if (SREDisableManager.isRoleDisabled(role)) {
            SRE.LOGGER.warn("[MapForce] 职业 {} 已被禁用，{} 不生效", role.identifier(), listName);
            return;
        }
        Harpymodloader.setRoleMaximum(role, Math.max(1, maxCount));
        // 同时登记到池构建阶段，保证后续监听器把 ROLE_MAX 改成 0 时它依然能进池
        Harpymodloader.MAP_ENABLED_ROLES.add(role.identifier());
    }

    private static void applyModifierSetting(String rawId, boolean forced) {
        String listName = forced ? "forcedModifiers" : "enabledModifiers";
        SREModifier modifier = resolveModifier(rawId);
        if (modifier == null) {
            SRE.LOGGER.warn("[MapForce] 地图 {} 里的修饰符 '{}' 不存在，已忽略", listName, rawId);
            return;
        }
        if (SREDisableManager.isModifierDisabled(modifier)) {
            SRE.LOGGER.warn("[MapForce] 修饰符 {} 已被禁用，{} 不生效", modifier.identifier(), listName);
            return;
        }
        if (forced) {
            // -2 = 无限制：尽可能多地分配给玩家
            Harpymodloader.setModifierMaximum(modifier, MODIFIER_MAX_UNLIMITED);
            return;
        }
        int max = modifier.spawnInfo == null ? 1 : modifier.spawnInfo.maxSpawn;
        if (max <= 0 && max != MODIFIER_MAX_UNLIMITED) {
            max = 1;
        }
        Harpymodloader.setModifierMaximum(modifier, max);
    }

    /** 按完整 ID 或 path 查找职业；不区分是否带 namespace。 */
    private static SRERole resolveRole(String rawId) {
        if (rawId == null || rawId.isBlank())
            return null;
        String id = rawId.trim();
        ResourceLocation location = ResourceLocation.tryParse(id);
        if (location != null) {
            SRERole role = TMMRoles.ROLES.get(location);
            if (role != null)
                return role;
        }
        for (var entry : TMMRoles.ROLES.entrySet()) {
            if (entry.getKey().toString().equals(id) || entry.getKey().getPath().equals(id))
                return entry.getValue();
        }
        return null;
    }

    /** 按完整 ID 或 path 查找修饰符；不区分是否带 namespace。 */
    private static SREModifier resolveModifier(String rawId) {
        if (rawId == null || rawId.isBlank())
            return null;
        String id = rawId.trim();
        for (SREModifier modifier : HMLModifiers.MODIFIERS) {
            if (modifier == null || modifier.identifier() == null)
                continue;
            if (modifier.identifier().toString().equals(id) || modifier.identifier().getPath().equals(id))
                return modifier;
        }
        return null;
    }

    private static Set<String> safeSet(HashSet<String> set) {
        return set == null ? Set.of() : set;
    }

    private static void applySpecialVigilanteRoles(ServerLevel serverLevel, int playersCount,
            NoellesRolesConfig config, Random random,
            String currentMap) {
        int limit = getSpecialVigilanteLimit(playersCount, config);
        ArrayList<SRERole> specialVigilantes = new ArrayList<>();
        var roleMaxBackup = new HashMap<>(Harpymodloader.ROLE_MAX);
        for (var role : TMMRoles.ROLES.values()) {
            // 跳过禁用的
            if (SREDisableManager.isRoleDisabled(role))
                continue;
            if (role.isSpecialVigilante() && roleMaxBackup.get(role.identifier()) > 0) {
                // 仅处理启用的
                specialVigilantes.add(role);
                Harpymodloader.setRoleMaximum(role, 0);
            }
        }
        if (limit <= 0) {
            return;
        }
        Collections.shuffle(specialVigilantes);
        ArrayList<SRERole> selected = new ArrayList<>();
        for (var role : specialVigilantes) {
            // 不需要比较 chance，初始化前已经比较过一次了。
            selected.add(role);
            if (role.canRefreshableSpecialVigilante()) {
                int secondChance = role.getRefreshableSpecialVigilanteChance();
                if (secondChance >= 0 && random.nextInt(0, 10000) < secondChance) {
                    selected.add(role);
                }
            }
        }
        while (selected.size() > limit) {
            selected.remove(random.nextInt(selected.size()));
        }
        for (var role : selected) {
            Harpymodloader.setRoleMaximum(role, Harpymodloader.ROLE_MAX.getOrDefault(role.identifier(), 0) + 1);
        }
    }

    private static int getSpecialVigilanteLimit(int playersCount, NoellesRolesConfig config) {
        if (playersCount >= config.minPlayerForSpecialPolice5) {
            return 5;
        }
        if (playersCount >= config.minPlayerForSpecialPolice4) {
            return 4;
        }
        if (playersCount >= config.minPlayerForSpecialPolice3) {
            return 3;
        }
        if (playersCount >= config.minPlayerForSpecialPolice2) {
            return 2;
        }
        if (playersCount >= config.minPlayerForSpecialPolice1) {
            return 1;
        }
        return 0;
    }

    private static void autoRoleMaxCount(ServerLevel serverLevel, SREGameWorldComponent gameWorldComponent,
            List<ServerPlayer> players, AreasSettings areasSettings) {
        var areacca = AreasWorldComponent.KEY.get(serverLevel);
        var mapName = areacca.mapName;
        for (var entry : TMMRoles.ROLES.entrySet()) {
            if (entry.getValue() instanceof TouhouRoleInterface)
                continue;
            if (entry.getValue() instanceof EggRoleInterface)
                continue;
            ResourceLocation name = entry.getKey();
            SRERole role = entry.getValue();
            int count = role.getRoundMaxCount(serverLevel, gameWorldComponent, players, mapName, areasSettings);
            if (count >= 0) {
                Harpymodloader.setRoleMaximum(name, count);
            }
        }
    }

    private static void autoModifierMaxCount(ServerLevel serverLevel, SREGameWorldComponent gameWorldComponent,
            List<ServerPlayer> players, AreasSettings areasSettings) {
        var areacca = AreasWorldComponent.KEY.get(serverLevel);
        var mapName = areacca.mapName;
        for (SREModifier modifier : HMLModifiers.MODIFIERS) {
            if (modifier instanceof TouhouModifier)
                continue;
            if (modifier instanceof EggModifier)
                continue;
            int count = modifier.getRoundMaxCount(serverLevel, gameWorldComponent, players, mapName);
            if (count >= 0 || count == -2) {
                Harpymodloader.MODIFIER_MAX.put(modifier.identifier(), count);
            }
        }
    }

    /**
     * 从配置应用角色概率设置
     */
    private static void applyRoleChanceFromConfig() {
        SpawnInfoConfig config = SpawnInfoConfig.instance();
        migrateRageChanceOnce(config);

        for (var entry : HMLModifiers.MODIFIERS) {
            SpawnInfo spinfo = config.modifierDetails.getSpawnInfo(entry);
            if (spinfo != null && entry.canSetSpawnInfoInConfig())
                entry.setSpawnInfo(spinfo);
        }
        for (var entry : TMMRoles.ROLES.entrySet()) {
            SpawnInfo spinfo = config.roleDetails.getSpawnInfo(entry.getValue());
            if (spinfo != null && entry.getValue().canSetSpawnInfoInConfig())
                entry.getValue().setSpawnInfo(spinfo);
        }

        // 对没有 enableChance 的杀手方中立职业，默认 max=1、概率 75%
        for (var entry : TMMRoles.ROLES.entrySet()) {
            var role = entry.getValue();
            if (role.isNeutrals()) {
                if (role.spawnInfo.maxSpawn < 0) {
                    // 不允许设置为 -1
                    role.setDefaultMax(1);
                }
            }
            if (role.spawnInfo.enableChance < 0 && role.canSetSpawnInfoInConfig()
                    && (role.isNeutrals() && (role.isNeutralForInnocent() || role.isNeutralForKiller()))) {
                role.spawnInfo.enableChance = 7500;
            }
        }
    }

    /**
     * 暴怒出现率由 40%（4000/10000）相对下调 45% 至 22%（2200/10000）的一次性迁移。
     * 只迁移仍保存旧默认值 4000 的配置，之后写入标记，避免覆盖管理员后续手动设置的数值。
     */
    private static void migrateRageChanceOnce(SpawnInfoConfig config) {
        if (config.rageChanceReduced45PercentApplied) {
            return;
        }
        SpawnInfo rage = config.modifierDetails.getSpawnInfo(NRModifiers.RAGE);
        if (rage != null && rage.enableChance == 4000) {
            rage.enableChance = 2200;
        }
        config.rageChanceReduced45PercentApplied = true;
        SpawnInfoConfig.HANDLER.save();
    }

    public static void initModifiersCount(int players) {
        Random random = new Random();
        NoellesRolesConfig config = NoellesRolesConfig.HANDLER.instance();
        // LOVERS
        EGGS_CHANCE = config.chanceOfEggRoles;
        if (EGGS_CHANCE < 0) {
            EGGS_CHANCE = 0;
        }
        TOUHOU_CHANCE = config.chanceOfTouhouRoles;

        /// TINY
        Harpymodloader.MODIFIER_MAX.put(StupidExpress.id("tiny"), players / random.nextInt(4, 18));

        /// TALL
        Harpymodloader.MODIFIER_MAX.put(StupidExpress.id("tall"), players / random.nextInt(4, 18));

        /// FEATHER
        Harpymodloader.MODIFIER_MAX.put(StupidExpress.id("feather"), players / random.nextInt(8, 32));

        /// TASKMASTER
        if (random.nextInt(0, 100) < config.chanceOfTaskmaster) {
            Harpymodloader.MODIFIER_MAX.put(StupidExpress.id("taskmaster"), players / random.nextInt(8, 24));
        } else {
            Harpymodloader.MODIFIER_MAX.put(StupidExpress.id("taskmaster"), 0);
        }

        /// SECRETIVE
        if (players >= config.minPlayerForSecretive && random.nextInt(0, 100) < config.chanceOfSecretive) {
            Harpymodloader.MODIFIER_MAX.put(StupidExpress.id("secretive"), players / random.nextInt(8, 24));
        } else {
            Harpymodloader.MODIFIER_MAX.put(StupidExpress.id("secretive"), 0);
        }

        /// SPLIT_PERSONALITY
        if (Harpymodloader.MODIFIER_MAX.getOrDefault(SEModifiers.SPLIT_PERSONALITY.identifier(), 0) > 0) {
        } else {
            if (players >= config.minPlayerForLovers
                    && random.nextInt(0, 100) <= config.chanceOfModifierLovers) {
                StupidExpress.LOGGER.info("Modifier [Lovers] enabled in this round!");
                Harpymodloader.MODIFIER_MAX.put(StupidExpress.id("lovers"), 1);
            } else {
                Harpymodloader.MODIFIER_MAX.put(StupidExpress.id("lovers"), 0);
            }
        }
    }
}
