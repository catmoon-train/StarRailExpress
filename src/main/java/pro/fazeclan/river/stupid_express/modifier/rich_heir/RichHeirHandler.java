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
import io.wifi.starrailexpress.event.GameplayExtensionEvents;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.game.economy.MoneyFlow;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 「富二代」修饰符处理器。
 *
 * <p>拥有该修饰符的玩家在开局满 2 分钟后获得一次金币：每 10 名开局玩家 200 金币
 * （10 人 200、20 人 400、30 人 600、40 人 800、50 人 1000，不足 10 人按 10 人计）。
 * 金额只由开局人数决定，且持有该修饰符的玩家完成任务不再获得金币。</p>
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

    private RichHeirHandler() {
    }

    /**
     * 注册任务金币拦截：持有「富二代」修饰符的玩家完成任务不再获得金币。
     *
     * <p>走 {@code QUEST_REWARD} 统一口径（默认任务奖励算完之后、账本登记之前），
     * 把奖励置 0 即可，不需要改动通用的任务结算流程。</p>
     */
    public static void init() {
        GameplayExtensionEvents.QUEST_REWARD.register((player, quest, streak, parallel, reward) ->
                WorldModifierComponent.KEY.get(player.level())
                        .isModifier(player, pro.fazeclan.river.stupid_express.constants.SEModifiers.RICH_HEIR)
                        ? 0 : reward);
    }

    /**
     * 按开局人数计算一次性奖励金币数。不足 10 人按 10 人档位计算。
     */
    public static int rewardForPlayerCount(int playerCount) {
        int steps = Math.max(1, Math.max(0, playerCount) / PLAYERS_PER_STEP);
        return steps * COINS_PER_TEN_PLAYERS;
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
        shop.addToBalance(amount);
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
