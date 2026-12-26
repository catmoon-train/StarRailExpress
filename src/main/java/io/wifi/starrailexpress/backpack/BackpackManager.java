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

package io.wifi.starrailexpress.backpack;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.LooseEndRole;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.event.OnGameTrueStarted;
import io.wifi.starrailexpress.network.PlayerDataPartSyncPayload;
import io.wifi.starrailexpress.progression.ProgressionDataManager;
import io.wifi.starrailexpress.progression.ProgressionState;
import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;
import net.exmo.sre.sync.MysqlPlayerDataStore;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.SREDisableManager;
import org.agmas.harpymodloader.config.HarpyModLoaderConfig;
import org.agmas.harpymodloader.modded_murder.ModdedWeights;
import org.agmas.harpymodloader.modded_murder.ForceTeamInfo;
import org.agmas.harpymodloader.modded_murder.PlayerRoleWeightManager;
import org.agmas.harpymodloader.modded_murder.ForceTeamInfo.ForceTeamType;
import org.agmas.noellesroles.game.roles.special.variant_loose_end.VariantLooseEndRole;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 场外背包数据管理器（MySQL 分区 {@code data_key="backpack"}）。
 * 结构镜像 {@link ProgressionDataManager}：内存缓存 + 入服异步加载 + 脏标记周期 flush + 断线/关服阻塞 flush。
 * 是阵营卡牌迁移后的唯一来源；{@code ProgressionDataManager.addFactionCard/activateFactionCard} 委托至此。
 */
public final class BackpackManager {
    public static final String PART = "backpack";
    public static final UUID CUSTOM_CARD_CATALOG_UUID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    public static final String CUSTOM_CARD_CATALOG_KEY = "custom_card_role_pool_catalog";
    /** 自定义卡当日按原价（1 张）计费的次数上限：当天第 1～{@value} 次各消耗 1 张，之后每次消耗翻倍。 */
    public static final int CUSTOM_CARD_DAILY_NORMAL_USES = 5;
    /** 自定义卡当日用满 {@link #CUSTOM_CARD_DAILY_NORMAL_USES} 次后每次消耗的张数。 */
    public static final int CUSTOM_CARD_DOUBLED_COST = 2;
    private static final Gson GSON = new GsonBuilder().create();
    private static final long FLUSH_INTERVAL_MS = 5_000L;
    private static final long FLUSH_TIMEOUT_MS = 4_000L;
    private static final long EXTERNAL_REFRESH_INTERVAL_MS = 15_000L;
    private static final long CATALOG_SYNC_INTERVAL_MS = 60_000L;
    private static long nextExternalRefreshAt;
    private static long nextDailyPoolSyncAt;
    private static String lastDailyPoolFingerprint = "";
    private static Entry externalRefreshEntry;
    private static volatile long nextCatalogSyncAt = 0L;
    private static volatile String lastPublishedCatalogFingerprint = "";
    private static final Map<UUID, Entry> ENTRIES = new ConcurrentHashMap<>();

    private BackpackManager() {
    }

    public static void registerEvents() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> onJoin(handler.getPlayer()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> onDisconnect(handler.getPlayer()));
        ServerLifecycleEvents.SERVER_STARTED.register(server -> publishCustomCardCatalogIfChanged(true));
        ServerTickEvents.END_SERVER_TICK.register(BackpackManager::tick);
        ServerLifecycleEvents.SERVER_STOPPING.register(BackpackManager::flushAllBlocking);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            ENTRIES.clear();
            FactionCardForcing.clearAll();
            lastPublishedCatalogFingerprint = "";
            nextCatalogSyncAt = 0L;
        });
        // 阵营卡统一结算的安全网：正式开局时职业已分完，任何模式漏掉的待生效卡都按实际职业兑现或退款
        OnGameTrueStarted.EVENT.register(FactionCardForcing::settlePending);
    }

    // ====================== 公开服务端 API ======================

    public static Map<FactionCardType, Integer> getCards(ServerPlayer player) {
        return new HashMap<>(getEntry(player.getUUID()).state.cards);
    }

    public static int getCardCount(ServerPlayer player, FactionCardType type) {
        return getEntry(player.getUUID()).state.cards.getOrDefault(type, 0);
    }

    public static void addCard(ServerPlayer player, FactionCardType type, int count) {
        if (type == FactionCardType.NONE || count == 0) {
            return;
        }
        Entry entry = getEntry(player.getUUID());
        int current = entry.state.cards.getOrDefault(type, 0);
        entry.state.cards.put(type, Math.max(0, current + count));
        markDirty(player, entry);
    }

    public enum ActivateResult {
        SUCCESS,
        INVALID,
        ALREADY_ACTIVE,
        ON_COOLDOWN,
        /** 自定义卡必须带上目标阵营（命令里漏参数或传了非法阵营）。 */
        NEEDS_TARGET,
        /** 自定义卡指定的职业不在玩家今日的个人职业池里（或已经不是合法可选职业）。 */
        ROLE_NOT_IN_DAILY_POOL,
        /** 自定义卡指定的职业仍在该玩家的成功兑现冷却中。 */
        ROLE_ON_COOLDOWN,
        /** 自定义卡当日使用已超过翻倍阈值，本次需要消耗 2 张而当前持有不足。 */
        INSUFFICIENT_CARDS
    }

    /** 固定目标阵营卡：目标就是卡自己的阵营。 */
    public static boolean activateCard(ServerPlayer player, FactionCardType type) {
        return activateCardResult(player, type, type) == ActivateResult.SUCCESS;
    }

    public static ActivateResult activateCardResult(ServerPlayer player, FactionCardType type) {
        return activateCardResult(player, type, type);
    }

    /**
     * 使用自定义卡并指定一个<b>具体职业</b>：目标必须落在该玩家今日的个人 30 职业池里。
     *
     * <p>
     * 不写管理员强制表；只优先分配本局合法的职业实例，分不到则退卡。
     */
    public static ActivateResult activateCardForRole(ServerPlayer player, FactionCardType consumed,
            ResourceLocation roleId) {
        Entry entry = getEntry(player.getUUID());
        int current = consumed == null ? 0 : entry.state.cards.getOrDefault(consumed, 0);
        if (consumed == null || consumed == FactionCardType.NONE || current < 1) {
            return ActivateResult.INVALID;
        }
        long now = System.currentTimeMillis();
        long day = CustomCardRolePool.dayIndex(now);
        int cost = cardCost(entry.state, consumed, now);
        SRERole role = roleId == null ? null : TMMRoles.getRole(roleId);
        if (!isSelectableForCustomCard(role) || !dailyRolePool(player).contains(role.identifier().toString())) {
            sendPendingCard(player);
            return ActivateResult.ROLE_NOT_IN_DAILY_POOL;
        }
        if (PlayerRoleWeightManager.ForcePlayerTeam.containsKey(player.getUUID())
                || FactionCardForcing.hasPending(player.getUUID())) {
            return ActivateResult.ALREADY_ACTIVE;
        }
        if (FactionCardCooldown.isOnCooldown(entry.state, consumed)) {
            return ActivateResult.ON_COOLDOWN;
        }
        if (consumed == FactionCardType.CUSTOM
                && FactionCardCooldown.isCustomRoleOnCooldown(entry.state, role.identifier())) {
            return ActivateResult.ROLE_ON_COOLDOWN;
        }
        if (current < cost) {
            return ActivateResult.INSUFFICIENT_CARDS;
        }
        FactionCardForcing.registerRole(player.getUUID(), consumed, role, cost);
        entry.state.cards.put(consumed, current - cost);
        entry.state.markUsed(consumed, now);
        if (consumed == FactionCardType.CUSTOM) {
            entry.state.addCustomCardDailyUse(day, 1);
        }
        markDirty(player, entry);
        sendPendingCard(player);
        Component message = Component.translatable("message.sre.progression.custom_card_role_activated",
                role.getName());
        player.sendSystemMessage(message);
        player.displayClientMessage(message, true);
        sendCustomCardCostReminder(player, entry.state, consumed, cost, day);
        return ActivateResult.SUCCESS;
    }

    /**
     * 本次使用要消耗几张卡：固定阵营卡恒为 1；自定义卡当日已用满
     * {@link #CUSTOM_CARD_DAILY_NORMAL_USES} 次后翻倍为 {@link #CUSTOM_CARD_DOUBLED_COST} 张。
     */
    public static int cardCost(BackpackState state, FactionCardType consumed, long now) {
        if (state == null || consumed != FactionCardType.CUSTOM) {
            return 1;
        }
        return state.customCardDailyUses(CustomCardRolePool.dayIndex(now)) >= CUSTOM_CARD_DAILY_NORMAL_USES
                ? CUSTOM_CARD_DOUBLED_COST : 1;
    }

    /** 玩家今日自定义卡已使用次数。 */
    public static int customCardDailyUses(ServerPlayer player, long now) {
        return getEntry(player.getUUID()).state.customCardDailyUses(CustomCardRolePool.dayIndex(now));
    }

    /** 自定义卡退还时回滚当日使用次数；只有记录还停在今天才扣减，跨天退款不误扣新一天。 */
    public static void rollbackCustomCardDailyUse(ServerPlayer player) {
        if (player == null) {
            return;
        }
        Entry entry = getEntry(player.getUUID());
        long day = CustomCardRolePool.dayIndex(System.currentTimeMillis());
        if (entry.state.customCardDailyUseDay != day) {
            return;
        }
        entry.state.addCustomCardDailyUse(day, -1);
        markDirty(player, entry);
        flushAfterMutation(player, entry);
    }

    /** 自定义卡消耗提醒：本次消耗翻倍时说明原因与张数；刚好用满当日正常次数时预告之后翻倍。 */
    static void sendCustomCardCostReminder(ServerPlayer player, BackpackState state, FactionCardType consumed,
            int cost, long day) {
        if (consumed != FactionCardType.CUSTOM) {
            return;
        }
        if (cost > 1) {
            player.sendSystemMessage(Component.translatable(
                    "message.sre.progression.custom_card_doubled_cost",
                    CUSTOM_CARD_DAILY_NORMAL_USES, CUSTOM_CARD_DOUBLED_COST));
            return;
        }
        if (state.customCardDailyUses(day) == CUSTOM_CARD_DAILY_NORMAL_USES) {
            player.sendSystemMessage(Component.translatable(
                    "message.sre.progression.custom_card_double_cost_reminder",
                    CUSTOM_CARD_DAILY_NORMAL_USES, CUSTOM_CARD_DOUBLED_COST));
        }
    }


    // ====================== 自定义卡的每日职业池 ======================

    /**
     * 玩家今日的个人职业池（职业 ID 字符串，见 {@link CustomCardRolePool}）。
     *
     * <p>
     * 候选口径与 {@code RoleAssignmentPool} 一致：排掉原版特殊职业（平民 / 杀手 / 迷失者 / 游客）
     * 与模式专属职业，再排掉被禁用 / 被职业轮换关掉的职业——这些职业本来就进不了本局职业池，
     * 让玩家选到只能白退卡。地图级限制（{@code AreasSettings}）不进这里：地图每局不同，
     * 而池子一天才刷新一次，留给分配阶段裁决。
     */
    public static List<String> dailyRolePool(ServerPlayer player) {
        return dailyRolePool(player.getUUID());
    }

    public static List<String> dailyRolePool(UUID uuid) {
        long day = CustomCardRolePool.dayIndex(System.currentTimeMillis());
        return CustomCardRolePool.build(uuid, day, selectableRoleIds(), effectiveDailyRoleCount(uuid));
    }

    /** 玩家自定义卡每日职业池的容量上限覆盖值；0 表示跟随全局配置。 */
    public static int customCardRolePoolLimit(UUID uuid) {
        return getEntry(uuid).state.customCardDailyRoleCount;
    }

    /** 玩家今日职业池实际使用的容量：个人覆盖优先，其次全局配置，最后默认值。 */
    public static int effectiveDailyRoleCount(UUID uuid) {
        int override = customCardRolePoolLimit(uuid);
        if (override > 0) {
            return override;
        }
        int configured = SREConfig.instance().customCardDailyRoleCount;
        return configured > 0 ? configured : CustomCardRolePool.DEFAULT_SIZE;
    }

    /**
     * 设置单个玩家的自定义卡每日职业池容量上限（0 = 跟随全局配置），写入其背包数据并
     * 经由背包分区持久化到数据库，同时立即向该玩家下发新的今日职业池。
     */
    public static void setCustomCardRolePoolLimit(ServerPlayer player, int limit) {
        Entry entry = getEntry(player.getUUID());
        entry.state.customCardDailyRoleCount = Math.max(0,
                Math.min(CustomCardRolePool.MAX_SIZE, limit));
        markDirty(player, entry);
        sendPendingCard(player);
        // 立即落库；若当前正有读写在进行，则交给脏标记的周期 flush 兜底
        if (isDatabaseEnabled() && entry.loaded && !entry.loadInFlight && !entry.saveInFlight) {
            flushAsync(player, entry);
        }
    }

    // ====================== 自定义卡的职业冷却 ======================

    /** 玩家自定义卡职业冷却时长的个人覆盖值（分钟）；{@code null} 表示跟随全局配置。 */
    public static Integer customCardCooldownOverrideMinutes(UUID uuid) {
        return getEntry(uuid).state.customCardCooldownMinutes;
    }

    /** 玩家当前实际生效的自定义卡职业冷却分钟数（个人覆盖优先，其次全局配置）。 */
    public static int effectiveCustomCardCooldownMinutes(UUID uuid) {
        return FactionCardCooldown.effectiveCustomRoleCooldownMinutes(getEntry(uuid).state);
    }

    public static long remainingCustomCardRoleCooldownMs(ServerPlayer player, ResourceLocation roleId) {
        return player == null || roleId == null ? 0L
                : remainingCustomCardRoleCooldownMs(player.getUUID(), roleId);
    }

    public static long remainingCustomCardRoleCooldownMs(UUID uuid, ResourceLocation roleId) {
        return FactionCardCooldown.remainingCustomRoleMs(getEntry(uuid).state, roleId);
    }

    public static boolean isCustomCardRoleOnCooldown(ServerPlayer player, ResourceLocation roleId) {
        return remainingCustomCardRoleCooldownMs(player, roleId) > 0L;
    }

    /**
     * 设置单个玩家自定义卡成功兑现后的职业冷却分钟数（0 = 关闭；限制在
     * 0..{@link FactionCardCooldown#MAX_CUSTOM_CARD_COOLDOWN_MINUTES}）。覆盖值写入背包分区并持久化。
     */
    public static void setCustomCardCooldownMinutes(ServerPlayer player, int minutes) {
        Entry entry = getEntry(player.getUUID());
        entry.state.customCardCooldownMinutes = Math.max(0,
                Math.min(FactionCardCooldown.MAX_CUSTOM_CARD_COOLDOWN_MINUTES, minutes));
        markDirty(player, entry);
        flushAfterMutation(player, entry);
    }

    /** 清除单个玩家的冷却时长覆盖，恢复为跟随全局配置（默认 35 分钟）。 */
    public static void resetCustomCardCooldownMinutes(ServerPlayer player) {
        Entry entry = getEntry(player.getUUID());
        entry.state.customCardCooldownMinutes = null;
        markDirty(player, entry);
        flushAfterMutation(player, entry);
    }

    /**
     * 重置单个玩家当前全部自定义卡职业冷却记录（同时清理旧版自定义卡种时间戳）。
     * 不改变其冷却时长覆盖；返回清除的职业记录条数。
     */
    public static int resetCustomCardCooldowns(ServerPlayer player) {
        Entry entry = getEntry(player.getUUID());
        int cleared = entry.state.clearCustomCardCooldowns();
        markDirty(player, entry);
        flushAfterMutation(player, entry);
        return cleared;
    }

    /** 记录一次自定义卡成功兑现，使该职业进入冷却。只在局末确认真正成为角色后调用。 */
    public static void recordCustomCardRoleSuccess(ServerPlayer player, ResourceLocation roleId) {
        if (player == null || roleId == null) {
            return;
        }
        Entry entry = getEntry(player.getUUID());
        entry.state.markCustomCardRoleUsed(roleId.toString(), System.currentTimeMillis());
        markDirty(player, entry);
        flushAfterMutation(player, entry);
    }

    /** 当前仍在冷却中的自定义卡职业及剩余毫秒数（供指令查看，不含已过期记录）。 */
    public static Map<ResourceLocation, Long> activeCustomCardRoleCooldowns(UUID uuid, long now) {
        Map<ResourceLocation, Long> active = new LinkedHashMap<>();
        BackpackState state = getEntry(uuid).state;
        if (state.customCardRoleLastUsedAt == null) {
            return active;
        }
        for (String roleId : state.customCardRoleLastUsedAt.keySet()) {
            ResourceLocation id = ResourceLocation.tryParse(roleId);
            if (id == null) {
                continue;
            }
            long remaining = FactionCardCooldown.remainingCustomRoleMs(state, id, now);
            if (remaining > 0L) {
                active.put(id, remaining);
            }
        }
        return active;
    }

    private static void flushAfterMutation(ServerPlayer player, Entry entry) {
        // 立即落库；若当前正有读写在进行，则交给脏标记的周期 flush 兜底
        if (isDatabaseEnabled() && entry.loaded && !entry.loadInFlight && !entry.saveInFlight) {
            flushAsync(player, entry);
        }
    }

    /** Re-evaluate the live configuration; maxSpawn and enableChance can change without registry changes. */
    private static List<String> selectableRoleIds() {
        List<String> ids = new ArrayList<>();
        for (SRERole role : TMMRoles.ROLES.values()) {
            if (isSelectableForCustomCard(role)) ids.add(role.identifier().toString());
        }
        return ids;
    }

    /** 单个职业能不能被自定义卡选中：非模式专属、非原版特殊职业、未排除且当前没被禁用 / 关掉。 */
    public static boolean isSelectableForCustomCard(SRERole role) {
        return isStructurallySelectable(role)
                && !isExcludedFromCustomCardPool(role)
                && !SREDisableManager.isRoleDisabled(role)
                && (!HarpyModLoaderConfig.HANDLER.instance().useCustomRoleWeights
                    || ModdedWeights.getRoleWeight(role) > 0)
                && Harpymodloader.getOccupationRoles(role).stream()
                    .noneMatch(SREDisableManager::isRoleDisabled);
    }

    /** 管理员在自定义卡管理页中显式排除的职业，不进入每日刷新池也不允许兑现。 */
    public static boolean isExcludedFromCustomCardPool(SRERole role) {
        if (role == null) {
            return true;
        }
        HarpyModLoaderConfig config = HarpyModLoaderConfig.HANDLER.instance();
        return config != null && config.isCustomCardRoleDisabled(role.identifier().toString());
    }

    /** 自定义卡刷新池排除列表变更后立即刷新在线玩家每日池与数据库目录。 */
    public static void refreshDailyPoolsNow(MinecraftServer server) {
        if (server == null) {
            return;
        }
        List<String> enabled = selectableRoleIds();
        enabled.sort(Comparator.naturalOrder());
        long now = System.currentTimeMillis();
        lastDailyPoolFingerprint = CustomCardRolePool.dayIndex(now) + "|"
                + SREConfig.instance().customCardDailyRoleCount + "|" + String.join(",", enabled);
        nextDailyPoolSyncAt = now + 5_000L;
        server.getPlayerList().getPlayers().forEach(BackpackManager::sendPendingCard);
        if (isDatabaseEnabled()) {
            publishCustomCardCatalogIfChanged(true);
        }
    }

    /** 与运行期启用状态无关的那部分过滤（可缓存）。 */
    public static boolean isStructurallySelectable(SRERole role) {
        if (role == null || role.isOtherModeRole()) {
            return false;
        }
        if (Harpymodloader.VANNILA_ROLES.contains(role) || Harpymodloader.SPECIAL_ROLES.contains(role)) {
            return false;
        }
        if (role instanceof LooseEndRole || VariantLooseEndRole.isVariant(role)) {
            return false;
        }
        if (role.isEventNeutral() || role.hasRoundEvent()) {
            return false;
        }
        if (role.defaultMaxCount == 0 || (role.spawnInfo != null && role.spawnInfo.maxSpawn == 0)) {
            return false;
        }
        if (role.defaultEnableChance == 0 || (role.spawnInfo != null && role.spawnInfo.enableChance == 0)) {
            return false;
        }
        return true;
    }

    /**
     * 「志愿海选」一阶段的可选职业判定。
     *
     * <p><b>与 {@link #isStructurallySelectable} 的唯一差别</b>：不排除「自然刷新上限为 0」的职业。
     *
     * <p>{@code setDefaultMax(0)} / {@code setDefaultEnableChance(0)} 表示的是
     * <b>自然刷新</b>的上限（这类职业平时只能随主职业一起出现，例如飞行员、诡客、摘星者），
     * 而不是「不可被玩家选中」。海选是玩家主动点选，候选池应当收录<b>全部职业</b>，
     * 否则这些职业在这一阶段根本搜不到、也志愿不了。
     *
     * <p>其它模式职业、原版特殊职业、亡命徒与命令方块事件职业仍然排除（它们本来就不是职业池的一员）。
     *
     * @param role 职业
     * @return 是否可以出现在海选候选池里
     */
    public static boolean isDraftSelectable(SRERole role) {
        if (role == null || role.isOtherModeRole()) {
            return false;
        }
        if (Harpymodloader.VANNILA_ROLES.contains(role) || Harpymodloader.SPECIAL_ROLES.contains(role)) {
            return false;
        }
        if (role instanceof LooseEndRole || VariantLooseEndRole.isVariant(role)) {
            return false;
        }
        if (role.isEventNeutral() || role.hasRoundEvent()) {
            return false;
        }
        return true;
    }
    /**
     * 统一的「使用一张卡」入口：{@code consumed} 是被扣掉的那张卡，{@code target} 是本局要强制的目标阵营。
     *
     * <p>
     * 固定阵营卡两者相同；自定义卡传 {@code consumed = }{@link FactionCardType#CUSTOM}、
     * {@code target} 为玩家选中的阵营。目标阵营同时决定硬强制（{@code ForcePlayerTeam}）与选人加成，
     * 而分不到时退还的始终是 {@code consumed}（见 {@link FactionCardForcing}）。
     */
    public static ActivateResult activateCardResult(ServerPlayer player, FactionCardType consumed,
            FactionCardType target) {
        Entry entry = getEntry(player.getUUID());
        int current = consumed == null ? 0 : entry.state.cards.getOrDefault(consumed, 0);
        if (consumed == null || consumed == FactionCardType.NONE || current < 1) {
            return ActivateResult.INVALID;
        }
        long now = System.currentTimeMillis();
        long day = CustomCardRolePool.dayIndex(now);
        int cost = cardCost(entry.state, consumed, now);
        if (target == null || !target.isSelectableTarget()) {
            return ActivateResult.NEEDS_TARGET;
        }
        if (PlayerRoleWeightManager.ForcePlayerTeam.containsKey(player.getUUID())
                || FactionCardForcing.hasPending(player.getUUID())) {
            return ActivateResult.ALREADY_ACTIVE;
        }
        if (FactionCardCooldown.isOnCooldown(entry.state, consumed)) {
            return ActivateResult.ON_COOLDOWN;
        }
        if (current < cost) {
            return ActivateResult.INSUFFICIENT_CARDS;
        }
        int roleType = target.getTypeRoleId();
        PlayerRoleWeightManager.ForcePlayerTeam.put(player.getUUID(), new ForceTeamInfo(roleType, ForceTeamType.CARD));
        FactionCardForcing.register(player.getUUID(), consumed, roleType, cost);
        entry.state.cards.put(consumed, current - cost);
        entry.state.markUsed(consumed, now);
        if (consumed == FactionCardType.CUSTOM) {
            entry.state.addCustomCardDailyUse(day, 1);
        }
        markDirty(player, entry);
        sendPendingCard(player);
        Component message = consumed == FactionCardType.CUSTOM
                ? Component.translatable("message.sre.progression.custom_card_activated",
                        Component.translatable(target.displayName))
                : Component.translatable("message.sre.progression.faction_card_activated",
                        Component.translatable(consumed.displayName));
        player.sendSystemMessage(message);
        player.displayClientMessage(message, true);
        sendCustomCardCostReminder(player, entry.state, consumed, cost, day);
        return ActivateResult.SUCCESS;
    }

    public static long remainingCooldownMs(ServerPlayer player, FactionCardType type) {
        return FactionCardCooldown.remainingMs(getEntry(player.getUUID()).state, type);
    }

    // ====================== 待生效卡（客户端镜像） ======================

    /** 背包分区之外的第二个分区：本局待兑现的阵营卡，只给界面显示「本局已生效」用。 */
    public static final String CARD_PART = "card_force";

    private static final AtomicLong CARD_PART_STAMP = new AtomicLong();

    /** 客户端缓存按 updatedAt 丢弃旧包，所以这里保证时间戳单调递增。 */
    private static long nextCardPartStamp() {
        return CARD_PART_STAMP.updateAndGet(previous -> Math.max(previous + 1L, System.currentTimeMillis()));
    }

    /**
     * 把「本局待兑现的卡」+「今日个人职业池」推给客户端；没有待生效卡时推空卡状态但保留池子。
     *
     * <p>
     * 池子随这个分区一起下发，客户端打开自定义卡选择界面时就不必再自己算一遍
     * （算法虽然可复现，但职业启用状态只有服务端知道）。
     */
    static void sendPendingCard(ServerPlayer player) {
        FactionCardForcing.Pending pending = FactionCardForcing.pending(player.getUUID());
        long stamp = nextCardPartStamp();
        PendingCardState state = pending == null
                ? PendingCardState.none(stamp)
                : PendingCardState.of(pending.card(), FactionCardType.fromRoleType(pending.targetRoleType()),
                        pending.targetRole() == null ? "" : pending.targetRole().toString(), stamp);
        state.dailyPool = dailyRolePool(player.getUUID());
        ServerPlayNetworking.send(player,
                new PlayerDataPartSyncPayload(player.getUUID(), CARD_PART, GSON.toJson(state), stamp));
    }

    /** 只重发「今日个人职业池」（例如刚打开选择界面）。 */
    public static void resendDailyPool(ServerPlayer player) {
        sendPendingCard(player);
    }

    /** 命令开屏前可调用以保证客户端数据新鲜。 */
    public static void resend(ServerPlayer player) {
        send(player, getEntry(player.getUUID()));
        sendPendingCard(player);
    }

    public static boolean isLoaded(UUID playerUuid) {
        Entry entry = ENTRIES.get(playerUuid);
        return entry != null && entry.loaded;
    }

    public static boolean flushBlocking(UUID playerUuid) {
        Entry entry = ENTRIES.get(playerUuid);
        if (entry == null || !entry.loaded || entry.loadInFlight || entry.saveInFlight || !isDatabaseEnabled()) {
            return false;
        }
        boolean success = MysqlPlayerDataStore.saveBatchBlocking(
                playerUuid,
                Map.of(PART, toJson(entry.state, entry.updatedAt)),
                Math.max(1L, entry.updatedAt),
                FLUSH_TIMEOUT_MS);
        if (success) {
            entry.dirty = false;
        }
        return success;
    }

    // ====================== 迁移（移动，一次性） ======================

    /**
     * 把通行证的 {@code factionCards} 计数搬入背包并清零通行证侧。须在背包与通行证两侧 DB 记录都加载完成后调用，
     * 在 {@link ProgressionDataManager#reloadFromDatabase} 与本类 {@link #reloadFromDatabase} 完成时各触发一次。
     * 严格顺序：先落背包并置 migrated，再清/落通行证 —— 任一步失败都不会丢卡或重复计数。
     */
    public static void migrateIfNeeded(ServerPlayer player) {
        UUID uuid = player.getUUID();
        Entry entry = ENTRIES.get(uuid);
        if (entry == null || !entry.loaded || !ProgressionDataManager.isLoaded(uuid)) {
            return; // 等两侧都加载完，由后完成者再触发
        }
        BackpackState bp = entry.state;
        ProgressionState pg = ProgressionDataManager.get(player);

        if (bp.migrated) {
            // 已迁移：清理可能残留的陈旧通行证卡牌（崩溃于清源持久化前的情形）
            boolean stale = false;
            for (FactionCardType type : FactionCardType.values()) {
                if (type != FactionCardType.NONE && pg.factionCards.getOrDefault(type, 0) > 0) {
                    pg.factionCards.put(type, 0);
                    stale = true;
                }
            }
            if (stale) {
                ProgressionDataManager.markFactionCardsCleared(player);
                ProgressionDataManager.flushBlocking(uuid);
            }
            return;
        }

        // 1) 加法合并通行证卡牌进背包
        for (FactionCardType type : FactionCardType.values()) {
            if (type == FactionCardType.NONE) {
                continue;
            }
            int c = pg.factionCards.getOrDefault(type, 0);
            if (c > 0) {
                bp.cards.merge(type, c, Integer::sum);
            }
        }
        // 2) 置 migrated 并先落背包（卡牌绝不会丢）
        bp.migrated = true;
        markDirty(player, entry);
        flushBlocking(uuid);
        // 3) 清空通行证侧并持久化
        for (FactionCardType type : FactionCardType.values()) {
            if (type != FactionCardType.NONE) {
                pg.factionCards.put(type, 0);
            }
        }
        ProgressionDataManager.markFactionCardsCleared(player);
        ProgressionDataManager.flushBlocking(uuid);
        SRE.LOGGER.info("Migrated faction cards from progression to backpack for {}", uuid);
    }

    // ====================== 生命周期 ======================

    private static void onJoin(ServerPlayer player) {
        Entry entry = getEntry(player.getUUID());
        entry.online = true;
        send(player, entry);
        sendPendingCard(player);
        if (!isDatabaseEnabled()) {
            entry.loaded = true;
            migrateIfNeeded(player);
            return;
        }
        reloadFromDatabase(player, entry);
    }

    private static void reloadFromDatabase(ServerPlayer player, Entry entry) {
        reloadFromDatabase(player, entry, false);
    }

    private static void reloadFromDatabase(ServerPlayer player, Entry entry, boolean externalRefresh) {
        if (!isDatabaseEnabled() || entry.loadInFlight || entry.saveInFlight) {
            return;
        }
        entry.loadInFlight = true;
        Map<FactionCardType, Integer> beforeRead = new HashMap<>(entry.state.cards);
        int beforeReadRolePoolLimit = entry.state.customCardDailyRoleCount;
        Integer beforeReadCustomCooldown = entry.state.customCardCooldownMinutes;
        Map<String, Long> beforeReadCustomRoleUsed = entry.state.customCardRoleLastUsedAt == null
                ? new LinkedHashMap<>() : new LinkedHashMap<>(entry.state.customCardRoleLastUsedAt);
        MysqlPlayerDataStore.loadBatchAsync(player.getUUID(), List.of(PART))
                .whenComplete((records, throwable) -> {
                    MinecraftServer server = player.getServer();
                    if (server == null) {
                        entry.loadInFlight = false;
                        return;
                    }
                    server.execute(() -> {
                        // Keep saves excluded until the payload AND its baseline are installed.
                        entry.loadInFlight = false;
                        if (ENTRIES.get(player.getUUID()) != entry) {
                            return;
                        }
                        if (throwable != null) {
                            SRE.LOGGER.warn("Failed to load backpack part for {}", player.getUUID(), throwable);
                            return;
                        }
                        MysqlPlayerDataStore.SyncRecord record = records.get(PART);
                        if (record != null && record.payload() != null && !record.payload().isBlank()) {
                            BackpackState loaded = fromJson(record.payload());
                            if (externalRefresh) {
                                // Only the changes made while this clean-cache read was in flight
                                // are local deltas. Never re-add the old cached balance.
                                mergeExternalRefresh(entry.state, loaded, beforeRead, beforeReadRolePoolLimit,
                                        beforeReadCustomCooldown, beforeReadCustomRoleUsed);
                            } else {
                                entry.dirty = false;
                            }
                            entry.state = loaded;
                            entry.updatedAt = Math.max(entry.updatedAt, record.updatedAt());
                        }
                        entry.loaded = true;
                        if (!entry.online) {
                            // Disconnect during a refresh must not drop its in-flight local deltas.
                            if (entry.dirty) flushAsync(player, entry);
                            else ENTRIES.remove(player.getUUID(), entry);
                            return;
                        }
                        send(player, entry);
                        sendPendingCard(player);
                        migrateIfNeeded(player);
                    });
                });
    }

    static void mergeExternalRefresh(BackpackState local, BackpackState loaded,
            Map<FactionCardType, Integer> beforeRead) {
        mergeExternalRefresh(local, loaded, beforeRead, local.customCardDailyRoleCount);
    }

    static void mergeExternalRefresh(BackpackState local, BackpackState loaded,
            Map<FactionCardType, Integer> beforeRead, int beforeReadRolePoolLimit) {
        mergeExternalRefresh(local, loaded, beforeRead, beforeReadRolePoolLimit,
                local.customCardCooldownMinutes, null);
    }

    static void mergeExternalRefresh(BackpackState local, BackpackState loaded,
            Map<FactionCardType, Integer> beforeRead, int beforeReadRolePoolLimit,
            Integer beforeReadCustomCooldown, Map<String, Long> beforeReadCustomRoleUsed) {
        for (FactionCardType type : FactionCardType.values()) {
            if (type == FactionCardType.NONE) continue;
            int delta = local.cards.getOrDefault(type, 0) - beforeRead.getOrDefault(type, 0);
            loaded.cards.put(type, Math.max(0, loaded.cards.getOrDefault(type, 0) + delta));
            long used = local.lastUsedAt(type);
            if (used > loaded.lastUsedAt(type)) loaded.markUsed(type, used);
        }
        loaded.migrated |= local.migrated;
        // 当日自定义卡使用次数：跨日取较新的一天，同一天取较大值（读库期间本地已消耗的次数不能被旧快照覆盖）
        if (local.customCardDailyUseDay > loaded.customCardDailyUseDay) {
            loaded.customCardDailyUseDay = local.customCardDailyUseDay;
            loaded.customCardDailyUseCount = local.customCardDailyUseCount;
        } else if (local.customCardDailyUseDay == loaded.customCardDailyUseDay) {
            loaded.customCardDailyUseCount = Math.max(loaded.customCardDailyUseCount, local.customCardDailyUseCount);
        }
        // 读取期间本地改过职业池上限：保留本地值；否则采用数据库里的最新值
        if (local.customCardDailyRoleCount != beforeReadRolePoolLimit) {
            loaded.customCardDailyRoleCount = local.customCardDailyRoleCount;
        }
        // 读取期间本地改过自定义卡冷却时长覆盖：保留本地值（含恢复默认的 null）
        if (!Objects.equals(local.customCardCooldownMinutes, beforeReadCustomCooldown)) {
            loaded.customCardCooldownMinutes = local.customCardCooldownMinutes;
        }
        // 职业冷却记录：本地新增/清除的键优先，其余沿用数据库里的最新记录
        Map<String, Long> loadedRoles = loaded.customCardRoleLastUsedAt == null
                ? new LinkedHashMap<>() : loaded.customCardRoleLastUsedAt;
        loaded.customCardRoleLastUsedAt = loadedRoles;
        Map<String, Long> localRoles = local.customCardRoleLastUsedAt == null
                ? Map.of() : local.customCardRoleLastUsedAt;
        Map<String, Long> beforeRoles = beforeReadCustomRoleUsed == null
                ? Map.of() : beforeReadCustomRoleUsed;
        Set<String> keys = new LinkedHashSet<>(localRoles.keySet());
        keys.addAll(beforeRoles.keySet());
        keys.addAll(loadedRoles.keySet());
        for (String key : keys) {
            long localAt = Math.max(0L, localRoles.getOrDefault(key, 0L));
            long beforeAt = Math.max(0L, beforeRoles.getOrDefault(key, 0L));
            if (localAt == beforeAt) {
                continue;
            }
            if (localAt > 0L) {
                loadedRoles.merge(key, localAt, Math::max);
            } else {
                loadedRoles.remove(key);
            }
        }
    }

    private static void onDisconnect(ServerPlayer player) {
        Entry entry = ENTRIES.get(player.getUUID());
        if (entry != null) {
            entry.online = false;
            // An in-flight read first merges local deltas, then flushes them.
            // An in-flight save's completion also retains any newer dirty state.
            if (!entry.loadInFlight && !entry.saveInFlight) {
                if (entry.dirty) flushAsync(player, entry);
                else ENTRIES.remove(player.getUUID(), entry);
            }
        }
    }

    private static void tick(MinecraftServer server) {
        long now = System.currentTimeMillis();
        if (isDatabaseEnabled() && now >= nextCatalogSyncAt) {
            publishCustomCardCatalogIfChanged(false);
        }
        if (now >= nextDailyPoolSyncAt) {
            nextDailyPoolSyncAt = now + 5_000L;
            List<String> enabled = selectableRoleIds();
            enabled.sort(Comparator.naturalOrder());
            String fingerprint = CustomCardRolePool.dayIndex(now) + "|"
                    + SREConfig.instance().customCardDailyRoleCount + "|" + String.join(",", enabled);
            if (!fingerprint.equals(lastDailyPoolFingerprint)) {
                lastDailyPoolFingerprint = fingerprint;
                server.getPlayerList().getPlayers().forEach(BackpackManager::sendPendingCard);
            }
        }
        ServerPlayer refreshPlayer = null;
        Entry refreshCandidate = null;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Entry entry = ENTRIES.get(player.getUUID());
            if (entry == null || !entry.online || entry.saveInFlight || entry.loadInFlight) continue;
            if (entry.dirty) {
                if (now - entry.lastFlushAt >= FLUSH_INTERVAL_MS) flushAsync(player, entry);
            } else if (entry.loaded && isDatabaseEnabled()
                    && now >= nextExternalRefreshAt
                    && now - entry.lastExternalRefreshAt >= EXTERNAL_REFRESH_INTERVAL_MS
                    && (externalRefreshEntry == null || !externalRefreshEntry.loadInFlight)) {
                // Oldest first: a fixed player-list order must not starve larger servers.
                if (refreshCandidate == null || entry.lastExternalRefreshAt < refreshCandidate.lastExternalRefreshAt) {
                    refreshPlayer = player;
                    refreshCandidate = entry;
                }
            }
        }
        if (refreshCandidate != null) {
            // Single server-wide lane: <=1 SELECT/second, <=1 in flight.
            nextExternalRefreshAt = now + 1_000L;
            refreshCandidate.lastExternalRefreshAt = now;
            externalRefreshEntry = refreshCandidate;
            reloadFromDatabase(refreshPlayer, refreshCandidate, true);
        }
    }

    private static void publishCustomCardCatalogIfChanged(boolean force) {
        long now = System.currentTimeMillis();
        nextCatalogSyncAt = now + CATALOG_SYNC_INTERVAL_MS;
        if (!isDatabaseEnabled()) {
            return;
        }
        List<String> ids = new ArrayList<>(selectableRoleIds());
        ids.sort(Comparator.naturalOrder());
        int configuredCount = SREConfig.instance().customCardDailyRoleCount;
        int dailyCount = configuredCount > 0 ? configuredCount : CustomCardRolePool.DEFAULT_SIZE;
        String fingerprint = dailyCount + "|" + String.join(",", ids);
        if (!force && fingerprint.equals(lastPublishedCatalogFingerprint)) {
            return;
        }
        JsonObject payload = new JsonObject();
        JsonArray array = new JsonArray();
        for (String id : ids) {
            array.add(id);
        }
        payload.add("selectableRoleIds", array);
        payload.addProperty("dailyRoleCount", dailyCount);
        payload.addProperty("updatedAt", now);
        String json = GSON.toJson(payload);
        MysqlPlayerDataStore.saveBatchAsync(CUSTOM_CARD_CATALOG_UUID, Map.of(CUSTOM_CARD_CATALOG_KEY, json), now)
                .whenComplete((success, throwable) -> {
                    if (throwable != null) {
                        SRE.LOGGER.warn("Failed to publish custom card role catalog", throwable);
                    } else if (Boolean.TRUE.equals(success)) {
                        lastPublishedCatalogFingerprint = fingerprint;
                    }
                });
    }

    private static void flushAsync(ServerPlayer player, Entry entry) {
        if (!isDatabaseEnabled() || !entry.loaded || entry.loadInFlight || entry.saveInFlight) {
            return;
        }
        entry.saveInFlight = true;
        entry.dirty = false;
        entry.lastFlushAt = System.currentTimeMillis();
        long updatedAt = Math.max(1L, entry.updatedAt);
        MysqlPlayerDataStore.saveBatchAsync(player.getUUID(), Map.of(PART, toJson(entry.state, updatedAt)), updatedAt)
                .whenComplete((success, throwable) -> {
                    MinecraftServer server = player.getServer();
                    if (server == null) { entry.saveInFlight = false; return; }
                    server.execute(() -> {
                        entry.saveInFlight = false;
                        if (ENTRIES.get(player.getUUID()) != entry) return;
                        if (throwable != null || !Boolean.TRUE.equals(success)) {
                            entry.dirty = true;
                            if (throwable != null) {
                                SRE.LOGGER.warn("Failed to save backpack part for {}", player.getUUID(), throwable);
                            } else {
                                reloadFromDatabase(player, entry);
                            }
                        } else if (!entry.online) {
                            if (entry.dirty) flushAsync(player, entry);
                            else ENTRIES.remove(player.getUUID(), entry);
                        }
                    });
                });
    }

    private static void flushAllBlocking(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            flushBlocking(player.getUUID());
        }
    }

    private static Entry getEntry(UUID uuid) {
        return ENTRIES.computeIfAbsent(uuid, ignored -> new Entry());
    }

    private static void markDirty(ServerPlayer player, Entry entry) {
        entry.updatedAt = Math.max(System.currentTimeMillis(), entry.updatedAt + 1L);
        entry.state.version = entry.updatedAt;
        entry.dirty = true;
        send(player, entry);
    }

    private static void send(ServerPlayer player, Entry entry) {
        ServerPlayNetworking.send(player,
                new PlayerDataPartSyncPayload(player.getUUID(), PART, toJson(entry.state, entry.updatedAt),
                        entry.updatedAt));
    }

    private static boolean isDatabaseEnabled() {
        return SREConfig.instance().mysqlPlayerSyncEnabled && MysqlPlayerDataStore.isAvailable();
    }

    private static BackpackState fromJson(String json) {
        try {
            BackpackState state = GSON.fromJson(json, BackpackState.class);
            return state == null ? BackpackState.createDefault() : state.normalized();
        } catch (RuntimeException exception) {
            return BackpackState.createDefault();
        }
    }

    private static String toJson(BackpackState state, long updatedAt) {
        state.version = updatedAt;
        return GSON.toJson(state.normalized());
    }

    private static final class Entry {
        private BackpackState state = BackpackState.createDefault();
        private volatile boolean online;
        private volatile boolean dirty;
        private volatile boolean loaded;
        private volatile boolean loadInFlight;
        private volatile boolean saveInFlight;
        private volatile long updatedAt;
        private volatile long lastFlushAt;
        private long lastExternalRefreshAt;
    }
}
