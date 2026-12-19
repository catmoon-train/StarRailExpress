package io.wifi.starrailexpress.settlement;

import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.util.ShopEntry;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 本局 MVP 评分用的分类击杀与购物消耗统计。
 *
 * <p>
 * 记分口径（分值常量见 {@link SettlementSnapshot}）：
 * <ul>
 * <li><b>高价值击杀</b>（{@code +5}）：平民阵营（平民 + 警长 + 好人方中立）击杀敌对阵营玩家；
 * 杀手阵营（杀手 + 杀手方中立）击杀敌对阵营玩家。</li>
 * <li><b>误杀</b>（{@code -5}）：平民 / 警长击杀平民或警长；杀手击杀杀手。中立职业不判误杀。</li>
 * <li><b>普通击杀</b>（{@code +3}）：其余击杀，含中立职业击杀任何目标、
 * 以及同阵营但不构成误杀的击杀（如警长击杀好人方中立、杀手击杀杀手方中立）。</li>
 * <li><b>购物得分</b>：按实际消耗的货币折算，金币 {@code /175}、游戏币 {@code /4}，各自向下取整后相加。</li>
 * </ul>
 *
 * <p>
 * 阵营判定一律走<b>真实阵营</b>（剥掉隐藏身份）：伪装成杀手的平民（魔术师）真实仍是平民，
 * 伪装成平民的杀手真实仍是杀手，因此都不会因为伪装改变评分。
 * <p>
 * 统计只按本局存在内存里，开局 / 终局由 {@code GameLifecycle} 调用 {@link #clear()} 清空。
 */
public final class MvpScoreTracker {
    /** 击杀者 / 受害者的真实阵营细分，只保留评分需要的粒度。 */
    public enum Camp {
        /** 平民（乘客）。 */ CIVILIAN,
        /** 警长。 */ SHERIFF,
        /** 好人方中立。 */ INNOCENT_NEUTRAL,
        /** 杀手（真正的杀手阵营）。 */ KILLER,
        /** 杀手方中立。 */ KILLER_NEUTRAL,
        /** 其它中立（特殊 / 事件 / 独立胜利中立）与未归类职业。 */ NEUTRAL_OTHER
    }

    /** 一次击杀的评分评定。 */
    public enum KillKind {
        /** 高价值击杀：击杀了敌对阵营玩家。 */ ELITE,
        /** 普通击杀：不计加分、也不扣分。 */ NORMAL,
        /** 误杀：击杀了己方阵营玩家。 */ FRIENDLY
    }

    /** 一名玩家本局的分类击杀计数。 */
    public record Kills(int elite, int normal, int friendly) {
        public static final Kills EMPTY = new Kills(0, 0, 0);

        /** 计入评分的有效击杀（高价值 + 普通），误杀不计入。 */
        public int effective() {
            return elite + normal;
        }
    }

    /** {@code 击杀者 UUID -> [高价值, 普通, 误杀]}。 */
    private static final Map<UUID, int[]> KILLS = new ConcurrentHashMap<>();
    /** {@code 玩家 UUID -> [金币消耗, 游戏币消耗]}。 */
    private static final Map<UUID, int[]> SPEND = new ConcurrentHashMap<>();

    private MvpScoreTracker() {
    }

    /** 取职业的真实阵营细分；{@code null} 视为未归类中立。 */
    public static Camp campOf(@Nullable SRERole role) {
        if (role == null) {
            return Camp.NEUTRAL_OTHER;
        }
        // 中立必须最先判定：拥有杀手能力的中立职业属于杀手方 / 其它中立，而不是杀手阵营。
        if (role.isNeutralTeamBase()) {
            if (role.isNeutralForKiller()) {
                return Camp.KILLER_NEUTRAL;
            }
            if (role.isNeutralForInnocent()) {
                return Camp.INNOCENT_NEUTRAL;
            }
            return Camp.NEUTRAL_OTHER;
        }
        if (RoleTeam.SHERIFF.matches(role)) {
            return Camp.SHERIFF;
        }
        if (RoleTeam.KILLER.matches(role)) {
            return Camp.KILLER;
        }
        if (RoleTeam.CIVILIAN.matches(role)) {
            return Camp.CIVILIAN;
        }
        return Camp.NEUTRAL_OTHER;
    }

    /** 按击杀者 / 受害者阵营评定一次击杀。纯函数，便于离线校验。 */
    public static KillKind classify(Camp killer, Camp victim) {
        if (killer == null || victim == null || isNeutralSide(killer)) {
            // 中立职业击杀任何目标都只算普通击杀，不做限制。
            return KillKind.NORMAL;
        }
        return switch (killer) {
            case CIVILIAN, SHERIFF -> {
                // 平民 / 警长打自己人（平民、警长）算误杀；好人方中立同属好人阵营，不算误杀也不算敌对。
                if (victim == Camp.CIVILIAN || victim == Camp.SHERIFF) {
                    yield KillKind.FRIENDLY;
                }
                yield victim == Camp.INNOCENT_NEUTRAL ? KillKind.NORMAL : KillKind.ELITE;
            }
            case KILLER -> {
                // 杀手打杀手（仅限真正的杀手）算误杀；杀手方中立同属杀手阵营，不算误杀也不算敌对。
                if (victim == Camp.KILLER) {
                    yield KillKind.FRIENDLY;
                }
                yield victim == Camp.KILLER_NEUTRAL ? KillKind.NORMAL : KillKind.ELITE;
            }
            default -> KillKind.NORMAL;
        };
    }

    private static boolean isNeutralSide(Camp camp) {
        return camp == Camp.INNOCENT_NEUTRAL || camp == Camp.KILLER_NEUTRAL || camp == Camp.NEUTRAL_OTHER;
    }

    /**
     * 记录一次击杀。击杀者与受害者的职业都应传<b>实际阵营职业</b>
     * （{@code SREGameWorldComponent#getAllegianceRole}）。
     */
    public static void recordKill(UUID killerId, @Nullable SRERole killerAllegiance,
                                  @Nullable SRERole victimAllegiance) {
        if (killerId == null) {
            return;
        }
        int index = switch (classify(campOf(killerAllegiance), campOf(victimAllegiance))) {
            case ELITE -> 0;
            case NORMAL -> 1;
            case FRIENDLY -> 2;
        };
        KILLS.computeIfAbsent(killerId, ignored -> new int[3])[index]++;
    }

    /** 取玩家本局的分类击杀计数。 */
    public static Kills killsOf(@Nullable UUID playerId) {
        if (playerId == null) {
            return Kills.EMPTY;
        }
        int[] counts = KILLS.get(playerId);
        return counts == null ? Kills.EMPTY : new Kills(counts[0], counts[1], counts[2]);
    }

    /** 记录一次购物消耗；{@code currency} 为空时忽略。 */
    public static void recordSpend(@Nullable UUID playerId, @Nullable ShopEntry.Currency currency, int amount) {
        if (playerId == null || currency == null || amount <= 0) {
            return;
        }
        int index = currency == ShopEntry.Currency.MINIGAME_TOKEN ? 1 : 0;
        SPEND.computeIfAbsent(playerId, ignored -> new int[2])[index] += amount;
    }

    /** 只消耗金币的商店（例如车门模式商店）直接走这里。 */
    public static void recordGoldSpend(@Nullable UUID playerId, int amount) {
        recordSpend(playerId, ShopEntry.Currency.MONEY, amount);
    }

    public static int goldSpent(@Nullable UUID playerId) {
        int[] spend = playerId == null ? null : SPEND.get(playerId);
        return spend == null ? 0 : spend[0];
    }

    public static int tokenSpent(@Nullable UUID playerId) {
        int[] spend = playerId == null ? null : SPEND.get(playerId);
        return spend == null ? 0 : spend[1];
    }

    /** 购物得分：金币 {@code /175} + 游戏币 {@code /4}，各自向下取整。纯函数，便于离线校验。 */
    public static int purchasePoints(int goldSpent, int tokenSpent) {
        return Math.max(0, goldSpent) / SettlementSnapshot.GOLD_PER_POINT
                + Math.max(0, tokenSpent) / SettlementSnapshot.TOKEN_PER_POINT;
    }

    /** 取玩家本局的购物得分。 */
    public static int purchasePointsOf(@Nullable UUID playerId) {
        return purchasePoints(goldSpent(playerId), tokenSpent(playerId));
    }

    /** 新的一局开始 / 终局结算完成后清空全部记录。 */
    public static void clear() {
        KILLS.clear();
        SPEND.clear();
    }
}
