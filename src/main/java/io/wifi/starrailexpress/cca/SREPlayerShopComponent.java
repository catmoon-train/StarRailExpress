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

package io.wifi.starrailexpress.cca;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.ShopContent;
import io.wifi.starrailexpress.game.modes.funny.SREEvilWarGameMode;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.progression.ProgressionDataManager;
import io.wifi.starrailexpress.util.ShopEntry;
import io.wifi.starrailexpress.event.ShopEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.game.motion.Gesture;
import org.agmas.noellesroles.game.motion.SkillMotion;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

import org.agmas.noellesroles.content.effects.StatusAilmentItems;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.init.NRSounds;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

import java.util.List;

public class SREPlayerShopComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final ComponentKey<SREPlayerShopComponent> KEY = ComponentRegistry.getOrCreate(SRE.id("shop"),
            SREPlayerShopComponent.class);
    private final Player player;
    public int balance = 0;
    public long grenadeLastPurchaseTime = 0;
    // 仅服务端存储：
    public int total_cost = 0;

    private int displayedBalance;
    private int actualBalance;
    private boolean hasNegativeCoins;

    public int getActualBalance() {
        return actualBalance;
    }

    public int getDisplayedBalance() {
        return displayedBalance;
    }

    public boolean hasNegativeBalanceDisplay() {
        return hasNegativeCoins;
    }

    /** 仅保存展示状态，展示策略由 BEFORE_SET_BALANCE 的监听器决定。 */
    public void setBalancePresentation(int actual, int displayed, boolean negative) {
        actualBalance = actual;
        displayedBalance = displayed;
        hasNegativeCoins = negative;
    }

    public SREPlayerShopComponent(Player player) {
        this.player = player;
    }

    @Override
    public Player getPlayer() {
        return this.player;
    }

    public void sync() {
        KEY.sync(this.player);
    }

    @Override
    public void init() {
        this.balance = 0;
        this.grenadeLastPurchaseTime = 0;
        this.total_cost = 0;
        this.sync();
    }

    @Override
    public void clear() {
        init();
    }

    /**
     * 服务端Only
     */
    public int getTotalCost() {
        return this.total_cost;
    }

    /**
     * 服务端Only
     */
    public int getTotalCostAndClear() {
        int r = this.total_cost;
        this.total_cost = 0;
        return r;
    }

    @Override
    public boolean shouldSyncWith(ServerPlayer player) {
        return this.player == player
                || pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent
                        .isMergedPartnerViewingMain(this.player, player);
    }

    private boolean suppressIncome;

    /** 执行任务能力而不叠加其金币收入；保留能力消耗，退出（含异常）后恢复正常收入。 */
    public void runWithoutIncome(Runnable action) {
        boolean previous = suppressIncome;
        suppressIncome = true;
        try {
            action.run();
        } finally {
            suppressIncome = previous;
        }
    }

    public void addToBalance(int amount) {
        // 通用收入转换先于收入抑制、余额接管与账本通知。
        amount = ShopEvents.MODIFY_INCOME.invoker().modify(this.player, amount);
        if (suppressIncome && amount > 0) {
            return;
        }
        if (ShopEvents.HANDLE_BALANCE.invoker().handle(this, amount)) {
            return;
        }
        ShopEvents.BALANCE_DELTA.invoker().onDelta(this.player, amount);
        this.setBalance(this.balance + amount);
    }

    public void setBalance(int amount) {
        ShopEvents.BEFORE_SET_BALANCE.invoker().beforeSet(this, amount);
        if (suppressIncome && amount > this.balance) {
            return;
        }
        if (ShopEvents.HANDLE_BALANCE.invoker().handle(this, amount)) {
            return;
        }
        if (this.balance != amount) {
            this.balance = amount;
            // try{
            // throw new RuntimeException("Hello!");
            // }catch(Exception e){
            // SRE.LOGGER.info("Balance {}",amount,e);
            // }
            this.sync();
        }
    }


    public void tryBuy(int index) {
        if (index < 0 || index >= getShopEntries().size())
            return;
        ShopEntry entry = getShopEntries().get(index);
        if (this.player.hasEffect(ModEffects.SAFE_TIME)) {
            // 安全时间不准买
            this.player.displayClientMessage(
                    Component
                            .translatable("message.tip.purchase_failed_with_reason",
                                    Component.translatable("message.tip.purchase_failed.safe_time"))
                            .withStyle(ChatFormatting.DARK_RED),
                    true);
            if (this.player instanceof ServerPlayer serverPlayer) {
                serverPlayer.connection.send(new ClientboundSoundPacket(
                        BuiltInRegistries.SOUND_EVENT.wrapAsHolder(TMMSounds.UI_SHOP_BUY_FAIL),
                        SoundSource.PLAYERS, serverPlayer.getX(), serverPlayer.getY(), serverPlayer.getZ(), 1.0f,
                        0.9f + this.player.getRandom().nextFloat() * 0.2f,
                        serverPlayer.getRandom().nextLong()));
            }
            return;
        }
        if (this.player.hasEffect(ModEffects.SHOP_BANNED)) {
            // 商店被禁止
            this.player.displayClientMessage(
                    Component
                            .translatable("message.tip.purchase_failed_with_reason",
                                    Component.translatable("message.tip.purchase_failed.shop_banned"))
                            .withStyle(ChatFormatting.DARK_RED),
                    true);
            if (this.player instanceof ServerPlayer serverPlayer) {
                serverPlayer.connection.send(new ClientboundSoundPacket(
                        BuiltInRegistries.SOUND_EVENT.wrapAsHolder(TMMSounds.UI_SHOP_BUY_FAIL),
                        SoundSource.PLAYERS, serverPlayer.getX(), serverPlayer.getY(), serverPlayer.getZ(), 1.0f,
                        0.9f + this.player.getRandom().nextFloat() * 0.2f,
                        serverPlayer.getRandom().nextLong()));
            }
            return;
        }
        // 手榴弹购买冷却检查（可配置，默认30秒）
        if (entry.stack().is(TMMItems.GRENADE)) {
            int purchaseCooldownTicks = SREConfig.instance().grenadePurchaseCooldown * 20;
            long timeSincePurchase = player.level().getGameTime() - this.grenadeLastPurchaseTime;
            if (timeSincePurchase < purchaseCooldownTicks) {
                this.player.displayClientMessage(
                        Component.translatable("message.tip.purchase_cooldown",
                                (purchaseCooldownTicks - timeSincePurchase) / 20).withStyle(ChatFormatting.DARK_RED),
                        true);
                if (this.player instanceof ServerPlayer serverPlayer) {
                    serverPlayer.connection.send(new ClientboundSoundPacket(
                            BuiltInRegistries.SOUND_EVENT.wrapAsHolder(TMMSounds.UI_SHOP_BUY_FAIL),
                            SoundSource.PLAYERS, serverPlayer.getX(), serverPlayer.getY(), serverPlayer.getZ(), 1.0f,
                            0.9f + this.player.getRandom().nextFloat() * 0.2f,
                            serverPlayer.getRandom().nextLong()));
                }
                return;
            }
        }
        // 动态价格：实际价格由玩家的 DynamicShopComponent 决定（折扣/减价等），默认等于基础价格。
        // Dynamic price: the effective price is resolved by the player's
        // DynamicShopComponent
        // (discounts/reductions/etc.); it defaults to the base price when no modifier
        // exists.
        final int price = DynamicShopComponent.KEY.get(this.player).effectivePrice(entry);
        // 条目货币类型：职业商店条目可指定货币（见 ShopEntry.Currency），默认金币（MONEY）。
        // 指定为游戏代币（MINIGAME_TOKEN）时，从对应组件余额校验并扣除。
        final ShopEntry.Currency currency = entry.currency() == null ? ShopEntry.Currency.MONEY : entry.currency();
        // 折扣券：仅金币商品可用。背包里有折扣券时自动使用折扣最大的一张，按券面比例降低本次价格，
        // 购买成功后消耗一张；没有券则按原价结算。
        final ItemStack coupon = currency == ShopEntry.Currency.MONEY
                ? io.wifi.starrailexpress.content.item.DiscountCouponItem.findBestCoupon(this.player)
                : null;
        final int couponRate = coupon == null ? 100
                : io.wifi.starrailexpress.content.item.DiscountCouponItem.getDiscount(coupon);
        final int payable = coupon == null ? price
                : io.wifi.starrailexpress.content.item.DiscountCouponItem.applyDiscount(price, couponRate);
        if (FabricLoader.getInstance().isDevelopmentEnvironment() && currency == ShopEntry.Currency.MONEY
                && this.balance < payable)
            this.balance = payable * 10;
        // 武器使用冷却不限制补购，也不在购买时重置。疯魔、面具和切换目标虽用武器栏图标，
        // 但购买即生效，物品计时器就是这些条目的商店冷却。独立限购仍由上方检查和 canBuy 负责。
        ItemStack goods = entry.stack();
        boolean weapon = entry.type() == ShopEntry.Type.WEAPON
                ? !goods.is(TMMItems.PSYCHO_MODE) && !goods.is(ModItems.DREAM_MASK) && !goods.is(Items.PAPER)
                : StatusAilmentItems.isWeapon(goods);
        boolean isOnCooldown = !weapon && this.player.getCooldowns().isOnCooldown(goods.getItem());
        boolean haveEnoughBalance = currency.getBalance(this.player) >= payable;
        // 重置错误信息
        entry.setFailedMessage(null);
        if (haveEnoughBalance && !isOnCooldown
                && entry.canDisplay(this.player) && entry.canBuy(this.player) && !entry.isSafeTime(this.player)
                && entry.onBuy(this.player)) {
            // 金币消费才计入 total_cost（金币消费统计）；实际扣款统一走 currency.add，避免重复扣费
            if (currency == ShopEntry.Currency.MONEY) {
                this.total_cost += payable;
            }
            ProgressionDataManager.onCurrencySpent(this.player.getUUID(), currency, payable);
            // MVP 购物评分按消耗的货币折算（金币每 175 / 游戏币每 4 记 1 分），不再看购买次数。
            io.wifi.starrailexpress.settlement.MvpScoreTracker
                    .recordSpend(this.player.getUUID(), currency, payable);
            ShopEvents.BEFORE_PAYMENT.invoker().beforePayment(this.player, entry, currency, payable);
            currency.add(this.player, -payable);
            // 消耗折扣券：直接对背包里那张券的实时引用 -1
            if (coupon != null) {
                coupon.shrink(1);
                this.player.getInventory().setChanged();
                this.player.displayClientMessage(Component
                        .translatable("message.tip.coupon_used",
                                io.wifi.starrailexpress.content.item.DiscountCouponItem.formatZhe(couponRate),
                                couponRate, price - payable)
                        .withStyle(ChatFormatting.GOLD), true);
            }
            // 手榴弹购买后记录购买时间
            if (entry.stack().is(TMMItems.GRENADE)) {
                this.grenadeLastPurchaseTime = player.level().getGameTime();
            }
            if (this.player instanceof ServerPlayer player) {
                player.connection.send(
                        new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(TMMSounds.UI_SHOP_BUY),
                                SoundSource.PLAYERS, player.getX(), player.getY(), player.getZ(), 1.0f,
                                0.9f + this.player.getRandom().nextFloat() * 0.2f, player.getRandom().nextLong()));
                // 原 INVOKE 注入在回放参数求值后触发，事件不能改变本次回放条目。
                var replay = SRE.REPLAY_MANAGER;
                var buyerId = player.getUUID();
                var itemId = BuiltInRegistries.ITEM.getKey(entry.stack().getItem());
                int count = entry.stack().getCount();
                ShopEvents.PURCHASE_SUCCESS.invoker().onSuccess(this, index);
                replay.recordStoreBuy(buyerId, itemId, count, payable);
            }
        } else {
            Component reason = null;
            if (isOnCooldown) {
                reason = Component.translatable("message.tip.purchase_failed.cooldown");
            } else if (!haveEnoughBalance) {
                reason = Component.translatable(currency == ShopEntry.Currency.MINIGAME_TOKEN
                        ? "noellesroles.not_enough_minigame_token"
                        : "message.tip.purchase_failed.not_enough_money");
            } else {
                reason = entry.getFailedMessage();
            }
            if (reason != null) {
                this.player.displayClientMessage(
                        Component.translatable("message.tip.purchase_failed_with_reason", reason)
                                .withStyle(ChatFormatting.DARK_RED),
                        true);
            } else {
                this.player.displayClientMessage(
                        Component.translatable("message.tip.purchase_failed").withStyle(ChatFormatting.DARK_RED), true);
            }
            if (this.player instanceof ServerPlayer player) {
                player.connection.send(new ClientboundSoundPacket(
                        BuiltInRegistries.SOUND_EVENT.wrapAsHolder(TMMSounds.UI_SHOP_BUY_FAIL), SoundSource.PLAYERS,
                        player.getX(), player.getY(), player.getZ(), 1.0f,
                        0.9f + this.player.getRandom().nextFloat() * 0.2f, player.getRandom().nextLong()));
            }
        }
        this.sync();
    }

    private @NotNull List<ShopEntry> getShopEntries() {
        final var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        final var role = gameWorldComponent.getRole(player);
        if (gameWorldComponent != null && role != null && GameUtils.isPlayerAliveAndSurvival(player)) {
            final var shopEntries = ShopContent.getShopEntries(
                    role.getIdentifier(), player);
            if (shopEntries != null && !shopEntries.isEmpty()) {
                return shopEntries;
            }
        }
        return List.of();
    }

    @Override
    public void clientTick() {

    }

    @Override
    public void serverTick() {

    }

    public static boolean useBlackoutWithMultiplier(@NotNull Player player, double multtiplier) {
        return useBlackout(player,
                (int) ((double) SREWorldBlackoutComponent.getMaxDuration(player.level()) * multtiplier));
    }

    public static void addGlobalBlackoutCooldown(Level world) {
        final int globalCooldown = GameConstants.getBlackoutCooldownGlobal();
        for (var p : world.players()) {
            var cooldowns = p.getCooldowns();
            if (cooldowns.isOnCooldown(TMMItems.BLACKOUT)) {
                var cooldownInstance = cooldowns.cooldowns.get(TMMItems.BLACKOUT);
                if (cooldownInstance != null) {
                    int leftTicks = cooldownInstance.endTime - cooldowns.tickCount;
                    if (leftTicks >= globalCooldown)
                        continue;
                }
            }
            cooldowns.addCooldown(TMMItems.BLACKOUT, globalCooldown);
        }
    }

    public static boolean useBlackout(@NotNull Player player, int duration) {
        SREWorldBlackoutComponent blackCCA = SREWorldBlackoutComponent.KEY.get(player.level());
        if (blackCCA.blackOutRemainingTicks > 0)
            return false;
        boolean triggered = blackCCA.triggerBlackout(true, duration);
        if (triggered) {
            // 公共 Cooldown
            addGlobalBlackoutCooldown(player.level());

            if (player instanceof ServerPlayer caster) SkillMotion.play(caster, Gesture.SIGNAL);
            SRE.REPLAY_MANAGER.recordSkillUsed(player.getUUID(), BuiltInRegistries.ITEM.getKey(TMMItems.BLACKOUT));
            player.getCooldowns().addCooldown(TMMItems.BLACKOUT,
                    GameConstants.ITEM_COOLDOWNS.getOrDefault(TMMItems.BLACKOUT, 0));
        }
        return triggered;
    }

    public static boolean useMonitorBroken(@NotNull Player player, int duration) {
        SREMonitorWorldComponent monitorCCA = SREMonitorWorldComponent.KEY.get(player.level());
        if (monitorCCA.brokenTime > 0)
            return false;
        boolean triggered = monitorCCA.triggerBroken(true, duration);
        if (triggered) {
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                    NRSounds.SHORT_CIRCUIT, SoundSource.MASTER, 5.0F, 1.0F);

            // 公共 Cooldown
            player.level().players().forEach(
                    p -> {
                        if (!p.getCooldowns().isOnCooldown(TMMItems.MONITOR_BROKEN))
                            p.getCooldowns().addCooldown(TMMItems.MONITOR_BROKEN,
                                    GameConstants.getMonitorBrokenCooldownGlobal());
                    });

            if (player instanceof ServerPlayer caster) SkillMotion.play(caster, Gesture.SLAM);
            SRE.REPLAY_MANAGER.recordSkillUsed(player.getUUID(),
                    BuiltInRegistries.ITEM.getKey(TMMItems.MONITOR_BROKEN));
            player.getCooldowns().addCooldown(TMMItems.MONITOR_BROKEN,
                    GameConstants.ITEM_COOLDOWNS.getOrDefault(TMMItems.MONITOR_BROKEN, 0));
        }
        return triggered;
    }

    public static boolean useBlackout(@NotNull Player player) {
        return useBlackout(player, SREWorldBlackoutComponent.getMaxDuration(player.level()));
    }

    public static void addGlobalPsychoCooldown(Player player) {
        var gamecca = SREGameWorldComponent.getInstance(player);
        // 邪恶战争中的狼人各自计算狂暴冷却，允许多名狼人同时进入狂暴状态
        if (gamecca.getGameMode() instanceof SREEvilWarGameMode) {
            return;
        }
        for (var p : player.level().players()) {
            if (GameUtils.isPlayerAliveAndSurvival(p) && gamecca.isKillerTeam(p)) {
                if (!p.getCooldowns().isOnCooldown(TMMItems.PSYCHO_MODE) && !p.getUUID().equals(player.getUUID())) {
                    p.getCooldowns().addCooldown(TMMItems.PSYCHO_MODE,
                            SREConfig.instance().psychoGlobalCooldown * 20);
                }
            }
        }
    }

    /**
     * 触发psycho
     * 
     * @param player
     * @param multtiplier 时间倍乘参数
     * @param armour      护盾层数
     * @return
     */
    public static boolean usePsychoMode(@NotNull Player player, double multtiplier, int armour) {
        boolean started = SREPlayerPsychoComponent.KEY.get(player).startPsycho(multtiplier, armour, false);
        if (started) {
            player.getCooldowns().addCooldown(TMMItems.PSYCHO_MODE,
                    GameConstants.ITEM_COOLDOWNS.getOrDefault(TMMItems.PSYCHO_MODE, 0));
            addGlobalPsychoCooldown(player);
            if (player instanceof ServerPlayer caster) SkillMotion.play(caster, Gesture.ROAR);
            SRE.REPLAY_MANAGER.recordSkillUsed(player.getUUID(), BuiltInRegistries.ITEM.getKey(TMMItems.PSYCHO_MODE));
        }
        return started;
    }

    /**
     * 触发psycho
     * 
     * @param player
     * @param time   时间
     * @param armour 护盾层数
     * @return
     */
    public static boolean usePsychoMode_time(@NotNull Player player, int time, int armour) {
        player.getCooldowns().addCooldown(TMMItems.PSYCHO_MODE,
                GameConstants.ITEM_COOLDOWNS.getOrDefault(TMMItems.PSYCHO_MODE, 0));
        boolean started = SREPlayerPsychoComponent.KEY.get(player).startPsycho_time(time, armour, false);
        if (started) {
            if (player instanceof ServerPlayer caster) SkillMotion.play(caster, Gesture.ROAR);
            SRE.REPLAY_MANAGER.recordSkillUsed(player.getUUID(), BuiltInRegistries.ITEM.getKey(TMMItems.PSYCHO_MODE));
        }
        return started;
    }

    /**
     * 触发psycho
     * 
     * @param player
     * @param multtiplier 时间倍乘参数
     * @return
     */
    public static boolean usePsychoMode(@NotNull Player player, double multtiplier) {
        return usePsychoMode(player, multtiplier, 1);
    }

    /**
     * 触发psycho
     * 
     * @param player
     * @return
     */
    public static boolean usePsychoMode(@NotNull Player player) {
        return usePsychoMode(player, 1d);
    }

    @Override
    public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("Balance", this.balance);
    }

    @Override
    public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.balance = tag.getInt("Balance");
    }

    @Override
    public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }

    @Override
    public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
