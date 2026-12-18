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

package io.wifi.starrailexpress.api;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.events.GameInitializeEvent;

/**
 * 低概率补偿（职业刷新概率的补偿抽签）。
 *
 * <p>
 * 背景：{@link SRERole#spawnInfo}{@code .enableChance} 是「本局这个职业允不允许出现」的硬门槛
 * （万分比，每局摇一次）。概率压到 20% 意味着十局里有八局该职业根本不在池子里；剩下两局还要
 * 和同阵营几十个职业抢 1~6 个位置，实际几十局才见一次。本模块负责「被摇中之后」那一层补偿：
 *
 * <ul>
 * <li><b>概率越小，权重越高</b>：倍率 = {@code 10000 / enableChance}，封顶档定在「启用概率 1%」
 * （{@link #CAP_CHANCE} → {@link #MAX_MULTIPLIER} = 100 倍）：20% → 5 倍、5% → 20 倍、1% → 100 倍，
 * 低于 1% 一律等同 1%（100 倍）。只作用于本阵营池内的加权抽签，不改变启用概率本身。</li>
 * <li><b>不连续补偿</b>：每次发放后进入冷却，冷却局数 = {@code ceil(10000 / enableChance) - 1}，
 * 夹在 [ {@link #MIN_COOLDOWN_ROUNDS} = 6, {@link #MAX_COOLDOWN_ROUNDS} = 99 ] 之间：下限 6 局避免
 * 50%/20% 这类中等概率被权重补偿把出现频次拉高，上限是 1% 档（低于 1% 的冷却与 1% 完全一致）。
 * 下一局即使再次摇中概率、只要还在冷却内就不会再给权重补偿，必须等冷却走完才会重新提升 ——
 * 杜绝「伪概率连续几局都摇中」时连续多局拿到高倍率补偿、表现与配置概率严重不符。</li>
 * <li><b>只在实际能抽到的那一局发放</b>：启用概率摇中（{@code Harpymodloader.ROLE_MAX > 0}）才消耗
 * 一次补偿机会，没摇中的局不浪费冷却。</li>
 * <li><b>每职业独立、只占 4 字节</b>：状态就是每个 {@link SRERole} 上的一个 {@code int}（最近一次发放的
 * 局序号），不建任何集合与包装对象 —— 职业再多也只是每个职业对象多 4 字节，不会新增任何堆分配。</li>
 * <li><b>清空不遍历</b>：服务器重启 / 停服时只把局序号整体跳过 {@link #CLEAR_GAP} 局，
 * 旧记录自动全部失效，无需遍历全部职业。</li>
 * <li><b>开销</b>：建池时（每局每阵营一次）每个职业一次整数比较 + 一次 int 写，零分配；
 * 逐次抽签循环里没有任何额外计算。</li>
 * </ul>
 *
 * <p>
 * 是否参与由职业自己决定：{@link SRERole#isLowChanceCompensationEnabled()}，默认全部职业开启。
 */
public final class LowChanceCompensation {
    /** 启用概率满值（万分比）：等于它视为「没有概率门槛」，不补偿。 */
    public static final int FULL_CHANCE = 10000;

    /** 「从未发放过补偿」的哨兵值，与 {@link SRERole#lowChanceGrantedRound()} 的初值一致。 */
    static final int NEVER_GRANTED = Integer.MIN_VALUE;

    /** 封顶档：启用概率 1%（万分比 100）。比它更低的概率在权重倍率与冷却间隔上都与 1% 完全等价。 */
    public static final int CAP_CHANCE = 100;

    /** 权重倍率上限 = 1% 档对应的 {@code 10000 / 100} = 100 倍。 */
    private static final float MAX_MULTIPLIER = (float) FULL_CHANCE / (float) CAP_CHANCE;

    /** 冷却上限（局）= 1% 档对应的 {@code ceil(10000 / 100) - 1} = 99 局。 */
    private static final int MAX_COOLDOWN_ROUNDS = FULL_CHANCE / CAP_CHANCE - 1;

    /** 冷却下限（局）：中等概率（如 50%、20%）也至少隔 6 局才可能再次拿到补偿，避免频次被加成拉高。 */
    private static final int MIN_COOLDOWN_ROUNDS = 6;

    /** 服务器重启 / 停服「清空」时局序号跳过的步长：大于最长冷却窗口即可让所有旧记录失效。 */
    private static final int CLEAR_GAP = MAX_COOLDOWN_ROUNDS + 1;

    /** 本局序号：每局开局 +1。只有一个 int，不随对局数量增长任何内存。 */
    private static int roundSerial = 0;

    private LowChanceCompensation() {
    }

    /** 注册钩子：每局推进局序号；服务器重启 / 停服清空全部记录。只在服务端初始化时调用一次。 */
    public static void register() {
        GameInitializeEvent.EVENT.register((serverLevel, gameComponent, players) -> advanceRound());
        ServerLifecycleEvents.SERVER_STARTED.register(server -> resetAll());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> resetAll());
    }

    /** 进入下一局：上一局已发放的补偿在下一局需要重新判定（是否在冷却内）。 */
    public static void advanceRound() {
        roundSerial++;
    }

    /**
     * 清空全部记录（服务器重启 / 停服时调用）。
     *
     * <p>
     * 不做任何遍历，也不清任何集合：只把局序号整体跳过 {@link #CLEAR_GAP} 局。所有职业身上记着的旧局号
     * 都因此落在最长冷却窗口之外，效果等同于「全部重置」；每职业的那一个 int 仍留在自己对象里（本来也
     * 不额外占用堆对象），不需要也不可能漏清。
     */
    public static void resetAll() {
        roundSerial += CLEAR_GAP;
    }

    /** 当前局序号（调试用）。 */
    public static int currentRound() {
        return roundSerial;
    }

    /**
     * 计算某职业本局参与抽签时的权重倍率（发放后会在该职业上记下本局序号）。
     *
     * @param role             目标职业
     * @param ignoreRoundCount 本池是否忽略 {@code ROLE_MAX}（无限重复池，如邪恶战争）
     * @return {@code 1.0} 表示不补偿
     */
    public static float multiplierFor(SRERole role, boolean ignoreRoundCount) {
        if (role == null) {
            return 1F;
        }
        if (!role.isLowChanceCompensationEnabled()) {
            return 1F;
        }
        int chance = role.spawnInfo == null ? -1 : role.spawnInfo.enableChance;
        // -1 = 不设门槛（必过）、0 = 永不刷新（摇不中）、10000 = 必定启用：都不需要补偿
        if (chance <= 0 || chance >= FULL_CHANCE) {
            return 1F;
        }
        // 本局启用概率没摇中 → 名额为 0、根本抽不到，不要白白消耗补偿冷却
        if (!ignoreRoundCount && Harpymodloader.ROLE_MAX.getOrDefault(role.identifier(), 1) <= 0) {
            return 1F;
        }
        return grant(role, chance, roundSerial);
    }

    /** {@link #multiplierFor(SRERole, boolean)} 的简写：按 {@code ROLE_MAX} 判断本局是否启用。 */
    public static float multiplierFor(SRERole role) {
        return multiplierFor(role, false);
    }

    /**
     * 发放判定（纯数值，便于测试）：同局复用同一倍率、冷却期内不发放、否则发放。
     *
     * @param grantedRound 该职业最近一次发放补偿的局序号（{@link #NEVER_GRANTED} 表示从未发放）
     * @param chance       该职业的启用概率（万分比）
     * @param round        当前局序号
     * @return 本局是否发放补偿
     */
    static boolean shouldGrant(int grantedRound, int chance, int round) {
        if (grantedRound == NEVER_GRANTED) {
            return true;
        }
        // 用「差值」而不是「直接比大小」：局序号跨越 int 上限回绕时判定依然正确
        int delta = round - grantedRound;
        // 同一局里多个阵营池 / 多次建池都读同一次发放结果，不重复计数
        if (delta == 0) {
            return true;
        }
        return delta >= 1 + cooldownOf(chance);
    }

    /** 发放：判定通过就在职业上记下本局序号并返回倍率，否则返回 1.0。 */
    static float grant(SRERole role, int chance, int round) {
        if (!shouldGrant(role.lowChanceGrantedRound(), chance, round)) {
            return 1F;
        }
        role.setLowChanceGrantedRound(round);
        return multiplierOf(chance);
    }

    /**
     * 只读查询：本局该职业是否已经拿到了低概率补偿（<b>不消耗、不新发放</b>）。
     *
     * <p>建池时（{@link #multiplierFor(SRERole, boolean)}）已经把倍率算进权重并记下了发放的局序号；
     * 这个方法只把同一份结果读出来，方便以后其它环节（例如自定义的选职 / 抽取逻辑）按需查询，
     * 不需要重复发放、也不影响冷却。只有「本局已经发放过补偿」的职业返回大于 1 的倍率，其余恒为 {@code 1.0}。
     */
    public static float activeMultiplierFor(SRERole role) {
        if (role == null || !role.isLowChanceCompensationEnabled()) {
            return 1F;
        }
        int chance = role.spawnInfo == null ? -1 : role.spawnInfo.enableChance;
        if (chance <= 0 || chance >= FULL_CHANCE) {
            return 1F;
        }
        return role.lowChanceGrantedRound() == roundSerial ? multiplierOf(chance) : 1F;
    }

    /**
     * 概率越小倍率越高：{@code 10000 / enableChance}。
     *
     * <p>封顶档是「启用概率 1%」：1% → 100 倍，低于 1% 的倍数与 1% 完全一致（{@link #MAX_MULTIPLIER}）。
     * 倍率上限只用来把低于 1% 的概率压回 1% 那一档，不再额外限制 1%~100% 之间的线性关系。
     */
    public static float multiplierOf(int chance) {
        if (chance <= 0 || chance >= FULL_CHANCE) {
            return 1F;
        }
        if (chance <= CAP_CHANCE) {
            return MAX_MULTIPLIER;
        }
        return (float) FULL_CHANCE / (float) chance;
    }

    /**
     * 概率越小冷却越长：{@code ceil(10000 / enableChance) - 1} 局。
     *
     * <p>夹在 [ {@link #MIN_COOLDOWN_ROUNDS}, {@link #MAX_COOLDOWN_ROUNDS} ] 之间：
     * 下限 6 局防止 50%/20% 这类「不上不下」的概率被补偿加成后出现频次暴涨；
     * 上限是 1% 档（99 局），低于 1% 的冷却与 1% 完全一致。
     */
    public static int cooldownOf(int chance) {
        if (chance <= 0 || chance >= FULL_CHANCE) {
            // 不参与补偿的档位（无门槛 / 永不刷新）：冷却取最小值即可
            return MIN_COOLDOWN_ROUNDS;
        }
        if (chance <= CAP_CHANCE) {
            return MAX_COOLDOWN_ROUNDS;
        }
        int gap = (FULL_CHANCE + chance - 1) / chance;
        return Math.min(Math.max(gap - 1, MIN_COOLDOWN_ROUNDS), MAX_COOLDOWN_ROUNDS);
    }
}
