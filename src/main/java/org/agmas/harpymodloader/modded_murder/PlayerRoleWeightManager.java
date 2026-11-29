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
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.agmas.harpymodloader.modded_murder.ForceTeamInfo.ForceTeamType;

public class PlayerRoleWeightManager {
    public static HashMap<UUID, ForceTeamInfo> ForcePlayerTeam = new HashMap<>();
    public static HashMap<UUID, WeightInfo> playerWeights = new HashMap<>();

    /**
     * 将角色类型归并为阵营组：
     * - 无辜阵营 (0/1) → 1
     * - 中立阵营 (2) → 2
     * - 亲杀中立 (3) → 3
     * - 杀手阵营 (4) → 4
     * - 警卫阵营 (5) → 5
     */
    private static int getFactionGroup(int type) {
        if (type <= 1)
            return 1;
        if (type == 5)
            return 1;
        if (type == 3)
            return 2;
        return type;
    }

    private static boolean isKillerSideType(int type) {
        return type == 3 || type == 4;
    }

    public static double getRoleWeightPercent(UUID player, int type) {
        var weightManager = PlayerRoleWeightManager.playerWeights.get(player);
        if (weightManager == null) {
            weightManager = new PlayerRoleWeightManager.WeightInfo();
            PlayerRoleWeightManager.playerWeights.putIfAbsent(player, weightManager);
        }
        int typeWeight = weightManager.getWeight(type);
        int total = weightManager.getWeightSum();
        if (total <= 0)
            total = 1;
        double basePercent = 1.0 - (double) typeWeight / (double) total;

        // 连续相同阵营惩罚：streak>=3时每多一局概率减半，防止一直游玩同一阵营
        int streak = weightManager.getStreakCount();
        if (streak >= 3) {
            if (getFactionGroup(type) == weightManager.getLastAssignedFactionGroup()) {
                double streakPenalty = Math.pow(0.5, streak - 1);
                basePercent *= streakPenalty;
            } else {
                double streakPenalty = Math.pow(1.5, streak - 1);
                basePercent *= streakPenalty;
            }
        }

        return Math.max(0.0, basePercent);
    }

    public static int getHighestScoredType(UUID player) {
        int bestType = 1;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (int type = 1; type <= 5; type++) {
            double score = getRoleWeightPercent(player, type);
            if (score > bestScore) {
                bestScore = score;
                bestType = type;
                continue;
            }
            if (Double.compare(score, bestScore) == 0 && isKillerSideType(type) && !isKillerSideType(bestType)) {
                bestType = type;
            }
        }
        return bestType;
    }

    public static double getRoleWeightPercent(Player playerEntity, int roleType) {
        return getRoleWeightPercent(playerEntity.getUUID(), roleType);
    }

    public static int getWeight(Player player, int type) {
        return getWeight(player.getUUID(), type);
    }

    public static void resetWeight(Player player) {
        resetWeight(player.getUUID());
    }

    public static void clearWeight(UUID player) {
        if (playerWeights.containsKey(player))
            playerWeights.remove(player);
    }

    public static void resetWeight(UUID player) {
        var weightManager = new PlayerRoleWeightManager.WeightInfo();
        PlayerRoleWeightManager.playerWeights.put(player, weightManager);
    }

    public static int getWeight(UUID player, int type) {
        var weightManager = PlayerRoleWeightManager.playerWeights.get(player);
        if (weightManager == null) {
            weightManager = new PlayerRoleWeightManager.WeightInfo();
            PlayerRoleWeightManager.playerWeights.putIfAbsent(player, weightManager);
        }
        return weightManager.getWeight(type);
    }

    /**
     * 注册统一的权重记账钩子。
     * <p>
     * 旧实现由各模式在「分配完职业」时各自调用 {@link #addWeight}：轮选 / 海选模式开局先给全员
     * 挂 CUSTOM_PENDING 占位职业，直到 completeRoleSelection / completeDraft 才按最终职业记账；
     * 超时强制结算、玩家离线、漏分配、职业中途转换都会造成漏记、记到占位职业（type 2 中立）
     * 或重复记账，导致玩家实际游玩职业对应的权重不能正确升降。
     * <p>
     * 这里统一在 {@link OnGameEnd}（所有模式都会经过，且此时角色表尚未被清空）按结算时的
     * 实际职业为每位本局玩家记录一次，与各模式的分配流程解耦。
     */
    public static void registerEvents() {
        OnGameEnd.EVENT.register((world, gameComponent) -> recordRoundRoles(gameComponent));
    }

    /** 按本局结算时的实际职业记账；角色表按 UUID 保存，离线玩家同样会被覆盖。 */
    private static void recordRoundRoles(SREGameWorldComponent gameComponent) {
        if (gameComponent == null) {
            return;
        }
        Map<UUID, SRERole> roles = gameComponent.getRoles();
        if (roles == null) {
            return;
        }
        for (Map.Entry<UUID, SRERole> entry : roles.entrySet()) {
            recordPlayedRole(entry.getKey(), entry.getValue());
        }
    }

    /**
     * 只排除轮选 / 海选 / 自定义职业模式在玩家选完职业前挂在全员身上的待选占位职业，
     * 躲猫猫寻找者等其它模式专属职业是真实游玩职业，仍需正常记账。
     */
    private static boolean shouldRecordRole(SRERole role) {
        return role != null
                && !role.identifier().equals(SpecialGameModeRoles.CUSTOM_PENDING.identifier());
    }

    /** 记录一名玩家本局实际游玩职业对应的阵营权重；未知阵营直接跳过。 */
    public static void recordPlayedRole(UUID player, SRERole role) {
        if (player == null || !shouldRecordRole(role)) {
            return;
        }
        int type = getRoleType(role);
        if (type < 1 || type > 5) {
            return;
        }
        addWeight(player, type, 1);
    }

    public static void addWeight(Player player, int type, int weightPlus) {
        addWeight(player.getUUID(), type, weightPlus);
    }

    public static void addWeight(UUID player, int type, int weightPlus) {
        // 未知阵营（例如 getRoleType 返回 -1）不再落到 type<=1 分支被误记成平民。
        if (type < 1 || type > 5) {
            return;
        }
        var weightManager = PlayerRoleWeightManager.playerWeights.get(player);
        if (weightManager == null) {
            weightManager = new PlayerRoleWeightManager.WeightInfo();
            PlayerRoleWeightManager.playerWeights.putIfAbsent(player, weightManager);
        }
        // 记录本局阵营，更新连续计数
        weightManager.updateStreak(type);
        // 比例缩放：当总权重过大时等比缩小，保留历史比例且避免极端权重堆积
        if (weightManager.getWeightSum() >= 25) {
            weightManager.scaleDown();
        }
        weightManager.addWeight(type, weightPlus);
    }

    /**
     * Get Role type(int) for a role
     * 
     * @param role
     * @return - -1: Unknown
     *         - 1: Innocent
     *         - 2: Neturals but not for killer
     *         - 3: Neturals for killer
     *         - 4: Killer
     *         - 5: Vigilante
     */
    public static int getRoleType(SRERole role, int nullRoleNumber) {
        if (role == null)
            return nullRoleNumber;

        if (role.isVigilanteTeam()) {
            return 5;
        }
        if (role.isInnocent()) {
            return 1;
        }

        if (role.isNeutrals() && !role.isNeutralForKiller()) {
            return 2;
        }
        if (role.isNeutrals() && role.isNeutralForKiller()) {
            return 3;
        }
        if (!role.isInnocent() && !role.canUseKiller() && !role.isNeutralForKiller()) {
            return 2;
        }
        if (!role.isInnocent() && !role.canUseKiller() && role.isNeutralForKiller()) {
            return 3;
        }
        if (role.canUseKiller()) {
            return 4;
        }
        return nullRoleNumber; // Unknown
    }

    public static int getRoleType(SRERole role) {
        return getRoleType(role, -1);
    }

    public static int getRoleType_OnlyDistinctKiller(SRERole r) {
        int rt = getRoleType(r);
        if (rt == -1)
            return -1;
        if (rt <= 3 || rt == 5) {
            return 1;
        }
        return rt;
    }

    public static int getRoleType_IgnoreNeutralType(SRERole r) {
        int rt = getRoleType(r);
        if (rt == -1)
            return -1;
        if (rt <= 1) {
            return 1;
        } else if (rt <= 3) {
            return 2;
        }
        return rt;
    }

    public static class WeightInfo {
        public int innocentWeight = 1;
        public int killerWeight = 1;
        public int neutralsWeight = 1;
        public int neutralsForKillerWeight = 1;
        public int vigilanteWeight = 1;
        private int killerSideFailureBoost = 0;

        // 连续阵营追踪：记录上一局所属阵营组及连续次数
        private int lastAssignedFactionGroup = -1;
        private int streakCount = 0;

        public WeightInfo() {
        }

        /**
         * 在记录本局权重前调用，更新连续阵营计数。
         * 阵营组与 getFactionGroup 保持一致：无辜=1, 中立=2, 亲杀中立=3, 杀手=4, 警卫=5。
         */
        public void updateStreak(int type) {
            int fg = getFactionGroup(type);
            if (fg == lastAssignedFactionGroup) {
                streakCount++;
            } else {
                streakCount = 1;
                lastAssignedFactionGroup = fg;
            }
            if (isKillerSideType(type)) {
                killerSideFailureBoost = 0;
            }
        }

        public int getStreakCount() {
            return streakCount;
        }

        public int getLastAssignedFactionGroup() {
            return lastAssignedFactionGroup;
        }

        public int getKillerSideFailureBoost() {
            return killerSideFailureBoost;
        }

        public void incrementKillerSideFailureBoost() {
            killerSideFailureBoost++;
        }

        /**
         * 等比缩小所有权重（各取最大值与1的较大值），保持相对比例、防止权重无限堆积。
         */
        public void scaleDown() {
            innocentWeight = Math.max(1, innocentWeight / 2);
            killerWeight = Math.max(1, killerWeight / 2);
            neutralsWeight = Math.max(1, neutralsWeight / 2);
            neutralsForKillerWeight = Math.max(1, neutralsForKillerWeight / 2);
            vigilanteWeight = Math.max(1, vigilanteWeight / 2);
        }

        public int getWeightSum() {
            return this.innocentWeight + this.killerWeight + this.neutralsForKillerWeight + this.neutralsWeight
                    + this.vigilanteWeight;
        }

        public void putInnocentWeight(int weight) {
            innocentWeight = weight;
        }

        public void putVigilanteWeight(int weight) {
            vigilanteWeight = weight;
        }

        public void putKillerWeight(int weight) {
            killerWeight = weight;
        }

        public void putNeutralsWeight(int weight) {
            neutralsWeight = weight;
        }

        public void putNeutralsForKillerWeight(int weight) {
            neutralsForKillerWeight = weight;
        }

        /**
         * 
         * @param type
         *               - 1: Innocent but can Use Killer
         *               - 2: Neturals but not for killer
         *               - 3: Neturals for killer
         *               - 4: Killer
         * @param weight
         */
        public void addWeight(int type, int weight) {
            if (type <= 1) {
                this.innocentWeight += weight;
                return;
            }
            if (type == 2) {
                this.neutralsWeight += (weight);
                return;
            }
            if (type == 3) {
                this.neutralsForKillerWeight += (weight);
                return;
            }
            if (type == 4) {
                this.killerWeight += (weight);
                return;
            }
            if (type == 5) {
                this.vigilanteWeight += (weight);
                return;
            }
        }

        /**
         * 
         * @param type
         *               - 1: Innocent but can Use Killer
         *               - 2: Neturals but not for killer
         *               - 3: Neturals for killer
         *               - 4: Killer
         * @param weight
         */
        public void putWeight(int type, int weight) {
            if (type <= 1) {
                putInnocentWeight(weight);
                return;
            }
            if (type == 2) {
                putNeutralsWeight(weight);
                return;
            }
            if (type == 3) {
                putNeutralsForKillerWeight(weight);
                return;
            }
            if (type == 4) {
                putKillerWeight(weight);
                return;
            }

            if (type == 5) {
                putVigilanteWeight(weight);
                return;
            }
        }

        /**
         * 
         * @param type
         *             - 1: Innocent but can Use Killer
         *             - 2: Neturals but not for killer
         *             - 3: Neturals for killer
         *             - 4: Killer
         */
        public int getWeight(int type) {
            if (type <= 1)
                return innocentWeight;
            if (type == 2) {
                return this.neutralsWeight;
            }
            if (type == 3) {
                return this.neutralsForKillerWeight;
            }
            if (type == 4) {
                return this.killerWeight;
            }
            if (type == 5) {
                return this.vigilanteWeight;
            }
            return -1;
        }

        public int getHighestWeightType() {
            int minType = 1;
            double minCount = 1f;
            for (int i = 1; i <= 5; i++) {
                int tmp = this.getWeight(i);
                if (tmp <= minCount) {
                    minCount = tmp;
                    minType = i;
                }
            }
            return minType;
        }
    }

    public static void forceTeam(UUID player, int roleType, ForceTeamType from) {
        if (roleType == -1) {
            ForcePlayerTeam.remove(player);
        } else {
            ForcePlayerTeam.put(player, new ForceTeamInfo(roleType, from));
        }
    }

    public static void boostKillerSideAfterForceFailure(UUID player) {
        var weightManager = PlayerRoleWeightManager.playerWeights.get(player);
        if (weightManager == null) {
            weightManager = new PlayerRoleWeightManager.WeightInfo();
            PlayerRoleWeightManager.playerWeights.put(player, weightManager);
        }
        weightManager.incrementKillerSideFailureBoost();
    }

    // ==================== 阵营卡「选人」加成 ====================

    /**
     * 阵营卡在本局「选人」阶段的加成：UUID → 目标扮演类型与倍率。
     *
     * <p>
     * 只参与 {@link PlayerRoleAssigner} 的加权抽取（决定谁被抽中去扮演该阵营的角色），
     * <b>不写进</b> {@link WeightInfo}，因此既不会污染历史权重记账，也不会改变指令里显示的百分比。
     * 登记与清除都由 {@code io.wifi.starrailexpress.backpack.FactionCardForcing} 统一负责：
     * 使用卡时登记、局末结算（兑现或退款）时清除。
     */
    private static final HashMap<UUID, CardFactionBoost> CARD_FACTION_BOOSTS = new HashMap<>();

    /** 阵营卡加成：目标扮演类型 + 抽取倍率。 */
    public record CardFactionBoost(int roleType, float multiplier) {
    }

    /** 登记阵营卡加成；倍率不大于 1 视为「没有加成」。 */
    public static void setCardFactionBoost(UUID player, int roleType, float multiplier) {
        if (player == null || roleType <= 0 || multiplier <= 1F) {
            return;
        }
        CARD_FACTION_BOOSTS.put(player, new CardFactionBoost(roleType, multiplier));
    }

    public static void clearCardFactionBoost(UUID player) {
        if (player != null) {
            CARD_FACTION_BOOSTS.remove(player);
        }
    }

    public static void clearAllCardFactionBoosts() {
        CARD_FACTION_BOOSTS.clear();
    }

    /** 该玩家抽取 {@code roleType} 类型角色时的加成倍率；没有阵营卡时为 1（乘上去等于没变）。 */
    public static float getCardFactionBoost(UUID player, int roleType) {
        if (player == null) {
            return 1F;
        }
        CardFactionBoost boost = CARD_FACTION_BOOSTS.get(player);
        if (boost == null || boost.roleType() != roleType) {
            return 1F;
        }
        return boost.multiplier();
    }

    // ==================== 自定义卡「指定角色」加成 ====================

    /**
     * 指定角色卡在本局的加成：UUID → 目标职业 + 倍率。
     *
     * <p>
     * 与阵营加成同样是<b>纯抽取期状态</b>，不写进 {@link WeightInfo}：它只影响
     * {@code RoleAssignmentPool} 里该职业实例的抽取权重（谁被抽中去扮演它），
     * 既不会污染历史权重记账，也不会改变权重指令里显示的百分比。
     * 登记 / 清除统一由 {@code io.wifi.starrailexpress.backpack.FactionCardForcing} 负责。
     */
    private static final HashMap<UUID, CardRoleBoost> CARD_ROLE_BOOSTS = new HashMap<>();

    /** 指定角色卡加成：目标职业 ID + 抽取倍率。 */
    public record CardRoleBoost(ResourceLocation role, float multiplier) {
    }

    /** 登记指定角色卡加成；倍率不大于 1 视为「没有加成」。 */
    public static void setCardRoleBoost(UUID player, ResourceLocation role, float multiplier) {
        if (player == null || role == null || multiplier <= 1F) {
            return;
        }
        CARD_ROLE_BOOSTS.put(player, new CardRoleBoost(role, multiplier));
    }

    public static void clearCardRoleBoost(UUID player) {
        if (player != null) {
            CARD_ROLE_BOOSTS.remove(player);
        }
    }

    public static void clearAllCardRoleBoosts() {
        CARD_ROLE_BOOSTS.clear();
    }

    /** 该玩家「被抽中去扮演 {@code role}」的加成倍率；没有指定角色卡或职业不匹配时为 1。 */
    public static float getCardRoleBoost(UUID player, ResourceLocation role) {
        if (player == null || role == null) {
            return 1F;
        }
        CardRoleBoost boost = CARD_ROLE_BOOSTS.get(player);
        if (boost == null || !role.equals(boost.role())) {
            return 1F;
        }
        return boost.multiplier();
    }

    /**
     * 本局所有「指定角色卡」请求的目标职业 → 倍率。
     *
     * <p>
     * 供 {@code RoleAssignmentPool} 在建池时把这些职业的权重抬高：卡片只提高倾向，
     * 是否真的进池仍由职业池的过滤（地图禁用 / 职业启用 / 模式专属）与数量上限决定。
     */
    public static Map<ResourceLocation, Float> cardRoleBoosts() {
        Map<ResourceLocation, Float> merged = new HashMap<>();
        for (CardRoleBoost boost : CARD_ROLE_BOOSTS.values()) {
            merged.merge(boost.role(), boost.multiplier(), Math::max);
        }
        return merged;
    }

    public static double getMaxWeight(ServerPlayer player) {
        double weight = 0;
        for (int i = 1; i <= 5; i++) {
            weight = Math.max(weight, getRoleWeightPercent(player, i));
        }
        return weight;
    }

    /**
     * 排序比较大小用
     * 好人数字小，坏人数字大
     * @param role
     * @return
     */
    public static int getRoleTypeForSorting(SRERole role) {
        if (role == null)
            return -1;

        if (role.isVigilanteTeam()) {
            return 2;
        }
        if (role.isInnocent()) {
            return 1;
        }
        if (role.isNeutrals() && role.isNeutralForInnocent()) {
            return 3;
        }
        if (role.isNeutrals() && !role.isNeutralForKiller()) {
            return 4;
        }
        if (role.isNeutrals() && role.isNeutralForKiller()) {
            return 5;
        }
        if (role.canUseKiller()) {
            return 6;
        }
        return -1; // Unknown
    }

}
