package org.agmas.noellesroles.role_data.killer;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.content.item.KnifeItem;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.agmas.noellesroles.content.item.ThrowingKnife;
import org.agmas.noellesroles.game.roles.killer.serial_killer.SerialKillerRole;
import org.agmas.noellesroles.game.economy.MoneyFlow;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.MoneyUtils;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 连环杀手职业数据：本能透视目标、击杀奖励与武器冷却减半。
 *
 * <p>
 * 开局随机锁定一名非杀手阵营的玩家作为目标（{@link #BONUS_COINS} 枚额外金币的来源），
 * 目标优先排除拥有无敌 / 隐身效果的玩家；目标中途获得无敌或隐身时自动更换目标。
 * 亲手击杀目标时额外获得 50 金币；若本次是用刀 / 左轮手枪完成击杀，
 * 对应武器的冷却减少 50%。目标死亡或失效后立刻重新锁定。
 * </p>
 *
 * <p>
 * 只同步 {@code target} 给本人（HUD 与蓝色本能框使用），其余都是服务端私有状态。
 * </p>
 */
public class SerialKillerRoleData extends SimpleRoleData {

    /** 击杀目标额外获得的金币。 */
    public static final int BONUS_COINS = 50;
    /** 用刀 / 左轮手枪击杀目标时，武器冷却变为原来的 1/2。 */
    public static final int COOLDOWN_DIVISOR = 2;
    /** 目标有效性复查间隔（tick）。 */
    private static final int TARGET_CHECK_INTERVAL = 10;
    /** 冷却减半的等待窗口（tick）：等待武器冷却真正写入后再改短。 */
    private static final long HALVE_WINDOW_TICKS = 20L;

    /** 当前本能透视目标的 UUID（同步给本人；为空表示尚未锁定）。 */
    public UUID target;

    /** 服务端私有的检查计时器。 */
    private int checkTimer;

    /** 等待冷却减半的武器（服务端私有）。 */
    private Item pendingCooldownItem;
    private long pendingCooldownUntil;

    private static boolean eventsRegistered;

    public SerialKillerRoleData(RoleDataContext context) {
        super(context);
    }

    @Override
    public boolean shouldSyncWith(ServerPlayer player) {
        return player == this.player;
    }

    // ------------------------------------------------------------------
    // 目标锁定
    // ------------------------------------------------------------------

    /** 目标是否仍然有效：存活、非杀手阵营、且没有无敌 / 隐身效果。 */
    private boolean isValidTarget(ServerPlayer owner, SREGameWorldComponent gameWorld, UUID uuid) {
        if (uuid == null || uuid.equals(owner.getUUID())) {
            return false;
        }
        Player candidate = owner.level().getPlayerByUUID(uuid);
        if (candidate == null || !GameUtils.isPlayerAliveAndSurvival(candidate)) {
            return false;
        }
        SRERole role = gameWorld.getRole(candidate);
        if (role == null) {
            return false;
        }
        // 判定层杀手团队（杀手阵营 + 杀手方中立 + 隐藏为杀手阵营的职业，如魔术师）都不能成为目标。
        if (gameWorld.isKillerTeam(candidate)) {
            return false;
        }
        if (candidate.hasEffect(ModEffects.INVINCIBLE)) {
            return false;
        }
        return !candidate.hasEffect(MobEffects.INVISIBILITY) && !candidate.isInvisible();
    }

    /** 从场上重新随机锁定一名目标（无可用目标时清空）。 */
    private void chooseTarget(ServerPlayer owner, SREGameWorldComponent gameWorld) {
        List<UUID> candidates = new ArrayList<>();
        for (Player candidate : owner.level().players()) {
            UUID uuid = candidate.getUUID();
            if (uuid.equals(target)) {
                continue;
            }
            if (isValidTarget(owner, gameWorld, uuid)) {
                candidates.add(uuid);
            }
        }
        UUID previous = target;
        target = candidates.isEmpty() ? null : candidates.get(owner.getRandom().nextInt(candidates.size()));
        if (!java.util.Objects.equals(previous, target)) {
            sync();
        }
    }

    // ------------------------------------------------------------------
    // 击杀奖励
    // ------------------------------------------------------------------

    /**
     * 「刀 / 左轮手枪」对应的原版冷却键；不属于该范围返回 {@code null}。
     *
     * <p>
     * 刀刺结算（{@code KnifeStabPayload}）把冷却统一写在主模组的刀 {@code TMMItems.KNIFE} 上
     * （即便手持的是别的刀类物品），所以刀类一律取 {@code TMMItems.KNIFE}；
     * 左轮 / 其它枪械的冷却键就是手持的枪本身。
     * </p>
     */
    private static @Nullable Item cooldownKeyOf(Item item) {
        if (item == null || item == Items.AIR) {
            return null;
        }
        if (item instanceof KnifeItem || item instanceof ThrowingKnife) {
            return TMMItems.KNIFE;
        }
        if (item.builtInRegistryHolder().is(TMMItemTags.GUNS)) {
            return item;
        }
        return null;
    }

    /** 记录「下一次该武器的冷却按 50% 计算」，实际改短在 {@link #tickPendingCooldownHalve} 中完成。 */
    private void markCooldownHalve(ServerPlayer owner, Item item) {
        pendingCooldownItem = item;
        pendingCooldownUntil = owner.level().getGameTime() + HALVE_WINDOW_TICKS;
    }

    /**
     * 等待武器冷却写入原版冷却表后把它减半。
     *
     * <p>
     * 击杀与武器冷却写入在同一个网络处理里完成（先结算死亡、再写入冷却），
     * 而 {@code addCooldown} 会以「当前 tick + 时长」覆盖原条目并同步客户端，
     * 因此这里用 {@code remaining / 2} 直接重写即可同时改短服务端与客户端的冷却。
     * </p>
     */
    private void tickPendingCooldownHalve(ServerPlayer owner) {
        if (pendingCooldownItem == null) {
            return;
        }
        if (owner.level().getGameTime() > pendingCooldownUntil) {
            pendingCooldownItem = null;
            return;
        }
        ItemCooldowns cooldowns = owner.getCooldowns();
        ItemCooldowns.CooldownInstance instance = cooldowns.cooldowns.get(pendingCooldownItem);
        if (instance == null) {
            // 冷却还没写入，下一 tick 再看。
            return;
        }
        int remaining = instance.endTime - cooldowns.tickCount;
        if (remaining <= 0) {
            pendingCooldownItem = null;
            return;
        }
        cooldowns.addCooldown(pendingCooldownItem, remaining / COOLDOWN_DIVISOR);
        pendingCooldownItem = null;
    }

    /**
     * 玩家（可能带凶手）死亡时调用：目标被击杀时发奖励并立刻更换目标。
     */
    private static void onPlayerDeath(Player victim, @Nullable Player killer) {
        if (!(victim.level() instanceof net.minecraft.server.level.ServerLevel)) {
            return;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(victim.level());
        if (gameWorld == null || !gameWorld.isRunning()) {
            return;
        }
        for (Player candidate : victim.level().players()) {
            if (candidate == victim || !(candidate instanceof ServerPlayer serialKiller)) {
                continue;
            }
            if (!gameWorld.isRole(serialKiller, ModRoles.SERIAL_KILLER)) {
                continue;
            }
            SerialKillerRoleData data = RoleData.getNullable(SerialKillerRoleData.class, serialKiller);
            if (data == null || data.target == null || !data.target.equals(victim.getUUID())) {
                continue;
            }
            // 亲手击杀目标：额外金币 + 刀 / 左轮冷却减半。
            if (killer != null && killer.getUUID().equals(serialKiller.getUUID())) {
                MoneyFlow.recordIncome(serialKiller, MoneyFlow.IncomeType.KILL, BONUS_COINS);
                MoneyUtils.addToBalance(serialKiller, BONUS_COINS);
                ItemStack weaponStack = serialKiller.getMainHandItem();
                Item cooldownKey = cooldownKeyOf(weaponStack.getItem());
                if (cooldownKey != null) {
                    data.markCooldownHalve(serialKiller, cooldownKey);
                }
            }
            // 目标已经死亡：立刻更换新目标。
            data.chooseTarget(serialKiller, gameWorld);
        }
    }

    /** 注册本职业的事件监听（连环杀手切换目标与击杀奖励）。 */
    public static void registerEvents() {
        if (eventsRegistered) {
            return;
        }
        eventsRegistered = true;
        // 只监听带凶手版本：同一次死亡里「无凶手版本」会先触发、且凶手同样可能是 null
        // （毒死、环境死亡等仍会走带凶手版本），两个都监听会导致先被无凶手版本重选掉目标，
        // 带凶手版本就匹配不到目标，从而漏发金币与冷却减半。
        io.wifi.starrailexpress.event.OnPlayerDeathWithKiller.EVENT
                .register((victim, killer, deathReason) -> onPlayerDeath(victim, killer));
    }

    // ------------------------------------------------------------------
    // tick 与同步
    // ------------------------------------------------------------------

    @Override
    public void serverTick() {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (gameWorld == null || !gameWorld.isRunning()
                || !gameWorld.isRole(serverPlayer, ModRoles.SERIAL_KILLER)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            return;
        }

        tickPendingCooldownHalve(serverPlayer);

        if (++checkTimer < TARGET_CHECK_INTERVAL) {
            return;
        }
        checkTimer = 0;

        // 目标为空、已死亡，或中途获得了无敌 / 隐身效果：立刻更换。
        if (target == null || !isValidTarget(serverPlayer, gameWorld, target)) {
            chooseTarget(serverPlayer, gameWorld);
        }
    }

    @Override
    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (target != null) {
            tag.putUUID("target", target);
        }
    }

    @Override
    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        target = tag.hasUUID("target") ? tag.getUUID("target") : null;
    }

    /** 供客户端本能高亮 / HUD 读取：当前目标是否为该玩家。 */
    public boolean isTarget(UUID uuid) {
        return target != null && target.equals(uuid);
    }

    /** 额外金币数值（供外部展示）。 */
    public static int bonusCoins() {
        return BONUS_COINS;
    }

    /** 标记常量：{@link SerialKillerRole#TARGET_COLOR} 的颜色即可用于 HUD 与本能框。 */
    public static int targetColor() {
        return SerialKillerRole.TARGET_COLOR;
    }
}
