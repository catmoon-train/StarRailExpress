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

package io.wifi.starrailexpress.game.modifier;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.item.DiscountCouponItem;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.events.ModifierAssigned;
import org.agmas.harpymodloader.modifiers.HMLModifiers;
import org.agmas.harpymodloader.modifiers.ModifierType;
import org.agmas.harpymodloader.modifiers.SREModifier;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 与商店/折扣券相关的修饰符。
 *
 * <ul>
 * <li><b>资深睡眠者</b>（{@code starrailexpress:veteran_sleeper}）：获得本修饰符时直接拿到一个睡袋。
 * 分配修饰符发生在开局重置玩家背包之后（{@code GameLifecycle#baseInitialize} → {@code initializeGame}），
 * 因此按 {@link ModifierAssigned} 发放不会被随后的清背包逻辑抹掉；中途通过指令/方块拿到修饰符同样会补发一次。</li>
 * <li><b>优惠大师</b>（{@code starrailexpress:discount_master}）：每 2 分钟获得一张随机折扣的折扣券
 * （支付比例 {@code 50%~150%}，即 5 折～15 折，5% 一档）。计时用墙钟，与「慷慨 / 大胃王」等定时修饰符同一套写法。</li>
 * </ul>
 *
 * <p>结算走 {@link #tick(MinecraftServer)}，由 {@code SREEventRegister} 的 {@code END_SERVER_TICK} 统一调用。</p>
 */
public final class ShopModifiers {

    /** 优惠大师发放折扣券的间隔：2 分钟。 */
    public static final long COUPON_INTERVAL_MS = 2 * 60 * 1000L;

    /** 资深睡眠者：开局获得睡袋。 */
    public static final SREModifier VETERAN_SLEEPER = HMLModifiers.registerModifier(new SREModifier(
            SRE.id("veteran_sleeper"),
            0x3E7CB1, // 钢青色：被子/夜色
            null, null, false, false).setModifierType(ModifierType.POSITIVE))
            .setDefaultEnableChance(1000)
            .setDefaultMax(1)
            .setAddedVersion("4.5");

    /** 优惠大师：每 2 分钟获得一张随机折扣券。 */
    public static final SREModifier DISCOUNT_MASTER = HMLModifiers.registerModifier(new SREModifier(
            SRE.id("discount_master"),
            0xFFC845, // 金色：折扣券的配色
            null, null, false, false).setModifierType(ModifierType.POSITIVE))
            .setDefaultEnableChance(1000)
            .setDefaultMax(1)
            .setAddedVersion("4.5");

    /** 玩家 -> 上次发放折扣券的墙钟时间。 */
    private static final Map<UUID, Long> LAST_COUPON_TIME = new ConcurrentHashMap<>();

    /** 定时检查的降频计数：间隔是 2 分钟，没必要每 tick 都遍历一遍玩家与修饰符组件。 */
    private static int tickCounter = 0;
    private static final int TICK_INTERVAL = 20;

    private ShopModifiers() {
    }

    public static void init() {
        // 资深睡眠者：拿到修饰符的同时发一个睡袋
        ModifierAssigned.EVENT.register((player, modifier) -> {
            if (modifier != VETERAN_SLEEPER || !(player instanceof ServerPlayer serverPlayer)) {
                return;
            }
            giveVeteranSleeperBag(serverPlayer);
        });
    }

    /** 发睡袋：背包里已经有一把就不重复发（防止同一局多次触发叠出复数睡袋）。 */
    private static void giveVeteranSleeperBag(ServerPlayer player) {
        if (hasItem(player, TMMItems.SLEEPING_BAG)) {
            return;
        }
        ItemStack bag = new ItemStack(TMMItems.SLEEPING_BAG);
        if (!player.addItem(bag) && !bag.isEmpty()) {
            player.drop(bag, false);
        }
        player.displayClientMessage(
                Component.translatable("message.modifier.veteran_sleeper.given").withStyle(ChatFormatting.AQUA),
                true);
    }

    /**
     * 每 tick 结算定时类修饰符（优惠大师）。
     *
     * <p>一局结束时清空计时表，下一局重新从 0 开始算：第一张券在开局 2 分钟后发放。</p>
     */
    public static void tick(MinecraftServer server) {
        if (++tickCounter % TICK_INTERVAL != 0) {
            return;
        }
        var players = server.getPlayerList().getPlayers();
        if (players.isEmpty()) {
            LAST_COUPON_TIME.clear();
            return;
        }
        long now = System.currentTimeMillis();
        boolean anyRunning = false;
        for (ServerPlayer player : players) {
            ServerLevel level = player.serverLevel();
            SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
            if (game == null || !game.isRunning()) {
                continue;
            }
            anyRunning = true;
            if (!GameUtils.isPlayerAliveAndSurvival(player)) {
                continue;
            }
            WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(level);
            UUID uuid = player.getUUID();
            if (modifiers == null || !modifiers.isModifier(uuid, DISCOUNT_MASTER)) {
                LAST_COUPON_TIME.remove(uuid);
                continue;
            }
            Long last = LAST_COUPON_TIME.get(uuid);
            if (last == null) {
                LAST_COUPON_TIME.put(uuid, now);
                continue;
            }
            if (now - last < COUPON_INTERVAL_MS) {
                continue;
            }
            LAST_COUPON_TIME.put(uuid, now);
            giveRandomCoupon(player);
        }
        if (!anyRunning) {
            // 本局已结束（或还没开始）：清空计时，下一局重新计时
            LAST_COUPON_TIME.clear();
        }
    }

    /** 发一张随机折扣券并提示玩家（折数先算好，因为 addItem 之后物品栈可能已被清空）。 */
    private static void giveRandomCoupon(ServerPlayer player) {
        ItemStack coupon = DiscountCouponItem.randomCoupon(player.getRandom());
        int rate = DiscountCouponItem.getDiscount(coupon);
        if (!player.addItem(coupon) && !coupon.isEmpty()) {
            player.drop(coupon, false);
        }
        player.displayClientMessage(Component.translatable("message.modifier.discount_master.coupon",
                DiscountCouponItem.formatZhe(rate), rate).withStyle(ChatFormatting.GOLD), true);
    }

    private static boolean hasItem(ServerPlayer player, net.minecraft.world.item.Item item) {
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (inventory.getItem(i).is(item)) {
                return true;
            }
        }
        return false;
    }
}
