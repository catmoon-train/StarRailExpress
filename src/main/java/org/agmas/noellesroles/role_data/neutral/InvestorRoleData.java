package org.agmas.noellesroles.role_data.neutral;

import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.utils.MoneyUtils;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

import java.util.Arrays;

/**
 * 股票行情与持仓：所有玩家都持有该数据，服务端权威，按需同步给本人。
 * 价格与买入上限仍由服务端判定，客户端只能展示快照。
 */
public class InvestorRoleData implements RoleComponent, ServerTickingComponent {
    public static final int HISTORY_LENGTH = 32;
    private static final int MARKET_TICKS = 200;

    public static final ComponentKey<InvestorRoleData> KEY = ModComponents.STOCK;

    /** 0 普通 / 1 利好 / 2 利空 / 3 震荡 / 4 横盘，两个市场独立抽取。 */
    public int goldEvent = 0;
    public int tokenEvent = 0;

    public final int[] goldHistory = new int[HISTORY_LENGTH];
    public final int[] tokenHistory = new int[HISTORY_LENGTH];

    public int goldBuy = 120;
    public int goldSell = 110;
    public int tokenBuy = 12;
    public int tokenSell = 10;

    public int goldOwned = 0;
    public int tokenOwned = 0;
    public int goldBought = 0;
    public int tokenBought = 0;

    public int buyLimit = 2;
    public int goldSellCap = 350;
    public int tokenSellCap = 30;
    public boolean leaderBoosted = false;
    public boolean tokenMarketAvailable = false;

    private int goldMid = 115;
    private int tokenMid = 11;

    private final Player player;

    public InvestorRoleData(Player player) {
        this.player = player;
    }

    public static InvestorRoleData get(Player player) {
        return player == null ? null : KEY.get(player);
    }

    @Override
    public Player getPlayer() {
        return player;
    }

    @Override
    public void init() {
        goldEvent = 0;
        tokenEvent = 0;
        Arrays.fill(goldHistory, 110);
        Arrays.fill(tokenHistory, 10);
        goldBuy = 120;
        goldSell = 110;
        tokenBuy = 12;
        tokenSell = 10;
        goldOwned = 0;
        tokenOwned = 0;
        goldBought = 0;
        tokenBought = 0;
        buyLimit = 2;
        goldSellCap = 350;
        tokenSellCap = 30;
        leaderBoosted = false;
        tokenMarketAvailable = false;
        goldMid = 115;
        tokenMid = 11;
        sync();
    }

    @Override
    public void clear() {
        init();
    }

    public void sync() {
        if (player instanceof ServerPlayer) {
            KEY.sync(player);
        }
    }

    public void syncTo(ServerPlayer target) {
        if (player instanceof ServerPlayer serverPlayer) {
            KEY.syncWith(target, serverPlayer.asComponentProvider());
        }
    }

    @Override
    public void serverTick() {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        var gameWorld = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (gameWorld == null || !gameWorld.isRunning()) {
            return;
        }
        var areas = AreasWorldComponent.KEY.get(serverPlayer.level());
        boolean previousAvailability = tokenMarketAvailable;
        tokenMarketAvailable = areas.areasSettings.minigameQuestEnabled && !areas.availableMinigameIds.isEmpty();
        if (serverPlayer.tickCount % MARKET_TICKS != 0) {
            if (previousAvailability != tokenMarketAvailable) {
                sync();
            }
            return;
        }
        advanceMarket(serverPlayer.getRandom());
        sync();
    }

    /** 每 10 秒抽取一次事件并按事件幅度更新买卖价；保留至少 1 的买卖价差。 */
    public void advanceMarket(RandomSource random) {
        goldEvent = pickEvent(random);
        tokenEvent = pickEvent(random);

        int goldMax = leaderBoosted ? 390 : 340;
        goldMid = applyEvent(goldMid, goldEvent, 60, goldMax, random, false);
        int goldAskCap = leaderBoosted ? 400 : 350;
        goldBuy = clamp(goldMid + 5, 50, goldAskCap);
        goldSell = clamp(goldMid - 5, 50, Math.min(goldSellCap, goldBuy - 1));

        int tokenMax = leaderBoosted ? 39 : 29;
        tokenMid = applyEvent(tokenMid, tokenEvent, 2, tokenMax, random, true);
        tokenBuy = clamp(tokenMid + 1, 1, leaderBoosted ? 40 : 30);
        tokenSell = clamp(tokenMid - 1, 1, Math.min(tokenSellCap, tokenBuy - 1));

        shiftAndPush(goldHistory, goldSell);
        shiftAndPush(tokenHistory, tokenSell);
    }

    /** 55% 普通、15% 利好、15% 利空、10% 震荡、5% 横盘。 */
    private static int pickEvent(RandomSource random) {
        int roll = random.nextInt(100);
        if (roll < 55) return 0;
        if (roll < 70) return 1;
        if (roll < 85) return 2;
        if (roll < 95) return 3;
        return 4;
    }

    private static int applyEvent(int current, int event, int min, int max, RandomSource random, boolean token) {
        int delta = switch (event) {
            case 1 -> (token ? 3 : 12) + random.nextInt(token ? 5 : 14);
            case 2 -> -((token ? 3 : 12) + random.nextInt(token ? 5 : 14));
            case 3 -> random.nextInt(token ? 21 : 81) - (token ? 10 : 40);
            case 4 -> 0;
            default -> token ? random.nextInt(3) - 1 : random.nextInt(7) - 3;
        };
        return clamp(current + delta, min, max);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static void shiftAndPush(int[] history, int value) {
        System.arraycopy(history, 1, history, 0, history.length - 1);
        history[history.length - 1] = value;
    }

    /** 领袖技能：放宽上限，行情随后按新上限运行。 */
    public void applyLeaderBoost() {
        if (leaderBoosted) {
            return;
        }
        leaderBoosted = true;
        buyLimit = 3;
        goldSellCap = 400;
        tokenSellCap = 40;
    }

    public boolean buy(ServerPlayer buyer, int market) {
        if (market == 0) {
            if (goldBought >= buyLimit || !MoneyUtils.cost(buyer, goldBuy)) {
                return false;
            }
            goldBought++;
            goldOwned++;
        } else if (market == 1) {
            int tokens = MoneyUtils.getMinigamesTokens(buyer);
            if (tokenBought >= buyLimit || tokens < tokenBuy) {
                return false;
            }
            MoneyUtils.setMinigamesTokens(buyer, tokens - tokenBuy);
            tokenBought++;
            tokenOwned++;
        } else {
            return false;
        }
        sync();
        return true;
    }

    public boolean sell(ServerPlayer seller, int market) {
        if (market == 0) {
            if (goldOwned <= 0) {
                return false;
            }
            MoneyUtils.addToBalance(seller, goldSell);
            goldOwned--;
        } else if (market == 1) {
            if (tokenOwned <= 0) {
                return false;
            }
            MoneyUtils.addToMinigamesTokens(seller, tokenSell);
            tokenOwned--;
        } else {
            return false;
        }
        sync();
        return true;
    }

    public int price(int market, boolean buy) {
        if (market == 0) {
            return buy ? goldBuy : goldSell;
        }
        return buy ? tokenBuy : tokenSell;
    }

    public int owned(int market) {
        return market == 0 ? goldOwned : tokenOwned;
    }

    public int bought(int market) {
        return market == 0 ? goldBought : tokenBought;
    }

    public int[] history(int market) {
        return market == 0 ? goldHistory : tokenHistory;
    }

    public int event(int market) {
        return market == 0 ? goldEvent : tokenEvent;
    }

    @Override
    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider provider) {
        tag.putIntArray("goldHistory", goldHistory);
        tag.putIntArray("tokenHistory", tokenHistory);
        tag.putInt("goldBuy", goldBuy);
        tag.putInt("goldSell", goldSell);
        tag.putInt("tokenBuy", tokenBuy);
        tag.putInt("tokenSell", tokenSell);
        tag.putInt("goldOwned", goldOwned);
        tag.putInt("tokenOwned", tokenOwned);
        tag.putInt("goldBought", goldBought);
        tag.putInt("tokenBought", tokenBought);
        tag.putInt("buyLimit", buyLimit);
        tag.putInt("goldSellCap", goldSellCap);
        tag.putInt("tokenSellCap", tokenSellCap);
        tag.putBoolean("leaderBoosted", leaderBoosted);
        tag.putBoolean("tokenMarketAvailable", tokenMarketAvailable);
        tag.putInt("goldEvent", goldEvent);
        tag.putInt("tokenEvent", tokenEvent);
        tag.putInt("goldMid", goldMid);
        tag.putInt("tokenMid", tokenMid);
    }

    @Override
    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider provider) {
        int[] gold = tag.getIntArray("goldHistory");
        int[] token = tag.getIntArray("tokenHistory");
        if (gold.length == HISTORY_LENGTH) {
            System.arraycopy(gold, 0, goldHistory, 0, HISTORY_LENGTH);
        }
        if (token.length == HISTORY_LENGTH) {
            System.arraycopy(token, 0, tokenHistory, 0, HISTORY_LENGTH);
        }
        goldBuy = tag.getInt("goldBuy");
        goldSell = tag.getInt("goldSell");
        tokenBuy = tag.getInt("tokenBuy");
        tokenSell = tag.getInt("tokenSell");
        goldOwned = tag.getInt("goldOwned");
        tokenOwned = tag.getInt("tokenOwned");
        goldBought = tag.getInt("goldBought");
        tokenBought = tag.getInt("tokenBought");
        buyLimit = tag.getInt("buyLimit");
        goldSellCap = tag.getInt("goldSellCap");
        tokenSellCap = tag.getInt("tokenSellCap");
        leaderBoosted = tag.getBoolean("leaderBoosted");
        tokenMarketAvailable = tag.getBoolean("tokenMarketAvailable");
        goldEvent = tag.getInt("goldEvent");
        tokenEvent = tag.getInt("tokenEvent");
        goldMid = tag.getInt("goldMid");
        tokenMid = tag.getInt("tokenMid");
    }
}
