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

package pro.fazeclan.river.stupid_express.modifier.rich_heir;

import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.event.ShopEvents;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.game.economy.MoneyFlow;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 「富二代」修饰符处理器。
 *
 * <p>拥有该修饰符的玩家在开局满 2 分钟后获得一次金币：每 10 名开局玩家 200 金币
 * （10 人 200、20 人 400、30 人 600、40 人 800、50 人 1000，不足 10 人按 10 人计）。
 * 金额只由开局人数决定，完成任务不会使奖励增长。</p>
 *
 * <p>除这次自身发放的奖励外，拥有该修饰符的玩家不会通过任何渠道获得正向金币增长，
 * 包括任务、被动收入、击杀、技能、礼物、转账与存折取款等；支出与扣款不受影响。</p>
 */
public final class RichHeirHandler {
    /** 开局 2 分钟后发放（120 秒 = 2400 tick）。 */
    public static final long GRANT_DELAY_TICKS = 2 * 60 * 20L;
    /** 每满 10 名开局玩家增加的金币数。 */
    public static final int COINS_PER_TEN_PLAYERS = 200;
    /** 每 10 名玩家结算一档。 */
    public static final int PLAYERS_PER_STEP = 10;

    /** 玩家 UUID -> 已发钱那一局的开局世界刻，避免同一局重复发放、跨局可再次发放。 */
    private static final Map<UUID, Long> GRANTED_ROUND_START = new ConcurrentHashMap<>();
    /** 仅本次修饰符奖励发放期间为 true，避免被自身的“禁止金币增长”规则拦截。 */
    private static final ThreadLocal<Boolean> GRANTING_PAYOUT = ThreadLocal.withInitial(() -> false);
    private static boolean eventsRegistered = false;

    private RichHeirHandler() {
    }

    /**
     * 按开局人数计算一次性奖励金币数。不足 10 人按 10 人档位计算。
     */
    public static int rewardForPlayerCount(int playerCount) {
        int steps = Math.max(1, Math.max(0, playerCount) / PLAYERS_PER_STEP);
        return steps * COINS_PER_TEN_PLAYERS;
    }

    /** 注册统一的金币收入拦截：仅允许本修饰符自身发放的一次性奖励入账。 */
    public static void registerEvents() {
        if (eventsRegistered) {
            return;
        }
        eventsRegistered = true;
        ShopEvents.MODIFY_INCOME.register((player, amount) ->
                amount > 0 && blocksCoinGain(player) ? 0 : amount);
        ShopEvents.HANDLE_BALANCE.register((shop, amount) -> {
            if (amount > shop.balance && amount > 0 && blocksCoinGain(shop.getPlayer())) {
                // BEFORE_SET_BALANCE 已先执行，拦截后把展示值恢复为实际余额。
                shop.setBalancePresentation(shop.balance, shop.balance, false);
                return true;
            }
            return false;
        });
    }

    /**
     * 该玩家当前是否禁止正向金币增长。自身一次性奖励发放期间返回 false。
     */
    public static boolean blocksCoinGain(Player player) {
        if (player == null || player.level().isClientSide) {
            return false;
        }
        if (GRANTING_PAYOUT.get()) {
            return false;
        }
        WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(player.level());
        return modifiers != null && modifiers.isModifier(player, SEModifiers.RICH_HEIR);
    }

    public static void serverTick(ServerPlayer player) {
        if (player == null || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        if (game == null || !game.isRunning()) {
            return;
        }
        long roundStart = SREGameTimeComponent.KEY.get(level).getStartWorldTick();
        Long grantedRound = GRANTED_ROUND_START.get(player.getUUID());
        if (grantedRound != null && grantedRound == roundStart) {
            return;
        }
        if (GameUtils.getTicksFromGameStart(level) < GRANT_DELAY_TICKS) {
            return;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(player)) {
            return;
        }

        int amount = rewardForPlayerCount(game.getPlayerCount());
        GRANTED_ROUND_START.put(player.getUUID(), roundStart);

        SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
        MoneyFlow.recordIncome(player, MoneyFlow.IncomeType.PASSIVE, amount);
        GRANTING_PAYOUT.set(true);
        try {
            shop.setBalance(shop.balance + amount);
        } finally {
            GRANTING_PAYOUT.set(false);
        }
        shop.sync();

        player.displayClientMessage(
                Component.translatable("message.noellesroles.rich_heir.granted", amount)
                        .withStyle(ChatFormatting.GOLD),
                true);
    }

    public static void resetPlayer(UUID uuid) {
        if (uuid != null) {
            GRANTED_ROUND_START.remove(uuid);
        }
    }
}
