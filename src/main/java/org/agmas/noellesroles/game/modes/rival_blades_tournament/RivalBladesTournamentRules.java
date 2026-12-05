package org.agmas.noellesroles.game.modes.rival_blades_tournament;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.util.RandomSource;

/**
 * 「对立双刃锦标赛」纯规则与数值计算（零服务端依赖，便于单元测试）。
 *
 * <p>锦标赛把全场玩家两两配对成宿敌；每轮击杀自己的目标后就重新配对，直到只剩最后一人。
 * 人数为奇数时多出的那个人是「候选」：本轮不参与对决、也不会触发对立双刃的获胜结算，
 * 等下一轮有人倒下后立刻被分配新的目标。</p>
 */
public final class RivalBladesTournamentRules {
    private RivalBladesTournamentRules() {
    }

    /**
     * 每阶段击杀目标后获得的额外护盾上限（防止无限叠加）。
     *
     * <p>直接跟随全局护盾上限 {@link org.agmas.noellesroles.game.roles.neutral.rival_blades
     * .RivalBladesRules#MAX_VIRTUAL_HP_SHIELDS}：护盾总数被钳制在该值，记录的额外层数
     * 再高也没有意义，反而会让「记了多少层」和「实际多少层」长期不一致。</p>
     */
    public static final int MAX_BONUS_SHIELDS = org.agmas.noellesroles.game.roles.neutral.rival_blades
            .RivalBladesRules.MAX_VIRTUAL_HP_SHIELDS;

    /**
     * 一个配对结果。
     *
     * @param pairs    两两配对的玩家 UUID 列表，每个子列表恰好 2 个元素
     * @param candidate 人数为奇数时轮空等待的玩家 UUID；偶数时为 {@code null}
     */
    public record Pairing(List<List<java.util.UUID>> pairs, @Nullable java.util.UUID candidate) {
        /** 本轮参与对决的人数（不含候选）。 */
        public int pairedCount() {
            return pairs.size() * 2;
        }
    }

    /**
     * 把玩家随机两两配对，多出的一个作为候选轮空。
     *
     * @param ids    本次参与配对的全部玩家 UUID（至少 1 个才有意义）
     * @param random 世界随机源
     */
    public static Pairing pairUp(List<java.util.UUID> ids, RandomSource random) {
        List<java.util.UUID> shuffled = new ArrayList<>(ids);
        Collections.shuffle(shuffled, new java.util.Random(random.nextLong()));
        List<List<java.util.UUID>> pairs = new ArrayList<>();
        for (int i = 0; i + 1 < shuffled.size(); i += 2) {
            pairs.add(List.of(shuffled.get(i), shuffled.get(i + 1)));
        }
        java.util.UUID candidate = shuffled.size() % 2 == 1 ? shuffled.get(shuffled.size() - 1) : null;
        return new Pairing(pairs, candidate);
    }

    /**
     * 锦标赛每名玩家的初始护盾：以常规对立双刃曲线为基准取一半（向下取整，最低 1 层）。
     *
     * @param startingPlayerCount 开局人数
     * @param normalInitialShields 常规模式下该人数的初始护盾（{@code RivalBladesRules.initialShields}）
     */
    public static int tournamentInitialShields(int startingPlayerCount, int normalInitialShields) {
        int half = Math.max(1, normalInitialShields) / 2;
        return Math.max(1, half);
    }

    /**
     * 击杀目标后的护盾结算：先把护盾补满到「初始护盾值 + 本阶段已获得的额外层数」，
     * 再为本次击杀 +1 层额外护盾。
     *
     * <p>即：每多杀一个人，自己的护盾上限就永久 +1；本次击杀只是把护盾补回该上限。</p>
     *
     * @param currentShields 当前剩余护盾
     * @param baseShields    本模式初始护盾（开局发放的层数）
     * @param bonusShields   此前累计的额外护盾层数（每次击杀 +1）
     * @return 结算后应设置的护盾层数，以及更新后的额外层数
     */
    public record ShieldReward(int shields, int bonusShields) {
    }

    /**
     * @param currentShields 当前剩余护盾（仅用于日志/兼容，不作为上限参考）
     * @param baseShields    本模式初始护盾层数
     * @param earnedBonus    此前已累计的额外护盾层数
     */
    public static ShieldReward shieldRewardForKill(int currentShields, int baseShields, int earnedBonus) {
        int cappedBonus = Math.max(0, Math.min(earnedBonus, MAX_BONUS_SHIELDS));
        int newBonus = Math.min(MAX_BONUS_SHIELDS, cappedBonus + 1);
        int target = Math.max(1, baseShields) + newBonus;
        return new ShieldReward(target, newBonus);
    }

    /** 锦标赛是否已经分出最终胜者（存活的对决参与者不超过 1 人）。 */
    public static boolean isTournamentOver(int aliveParticipants) {
        return aliveParticipants <= 1;
    }
}
