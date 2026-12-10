package io.wifi.starrailexpress.network.traffic;

/**
 * 高频粒子的频率门控工具。
 *
 * <p><b>为什么需要它</b>：粒子包是原版包（{@code ClientboundLevelParticlesPacket}），
 * 服务端无法像自定义载荷那样「少发一点字节」——包一旦产生就必然发给每位 32 格内的玩家。
 * 所以对粒子唯一有效的省带宽手段是<b>降低发送频率</b>（合并次数），而不是削减 count
 * （count 塞在同一个包里，缩放它只影响客户端渲染，一点带宽都不省）。
 *
 * <p><b>语义</b>：调用方传入自己原本的发送间隔（{@code baseInterval}，单位 tick）
 * 与本地计数器，本方法按配置项 {@code trafficParticleFrequencyDivisor} 决定本次是否发送：
 * <ul>
 *   <li>除数 = 1（默认）：一律放行，行为与优化前完全一致；</li>
 *   <li>除数 = 2：原本每 tick 发的改成每 2 tick，原本每 2 tick 发的改成每 4 tick；</li>
 *   <li>除数 = N：间隔整体乘以 N。</li>
 * </ul>
 *
 * <p>总开关关闭时 {@link TrafficOptimization#particleFrequencyDivisor()} 返回 1，
 * 因此本类在未启用优化时是「一次 volatile 读 + 一次取模」的代价，不改变任何行为。
 */
public final class TrafficFx {

    private TrafficFx() {
    }

    /**
     * 判断本次持续特效是否应当发送。
     *
     * @param localCounter 调用方的本地计数器（每次调用自增即可）
     * @param baseInterval 调用方原本的发送间隔（tick）；1 表示「每 tick 发」
     * @return true 表示本次应当应当发送
     */
    public static boolean allowContinuousFx(long localCounter, int baseInterval) {
        int divisor = TrafficOptimization.particleFrequencyDivisor();
        if (divisor <= 1) {
            return true;
        }
        int effective = Math.max(1, baseInterval) * divisor;
        return localCounter % effective == 0L;
    }

    /**
     * 带宽超预算时是否应当暂停持续特效（粒子属于装饰性消息，优先暂停）。
     */
    public static boolean pausedByBudget() {
        return TrafficOptimization.guard().shouldDrop(TrafficPriority.P2_DECORATIVE);
    }
}
