package io.wifi.starrailexpress.event;

import io.wifi.starrailexpress.api.RoleTeam;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

/**
 * 存活人数结算口径覆盖（玩家维度）。
 *
 * <p>
 * 标准结算（杀手杀光好人 / 好人清空杀手）由
 * {@code SREGameWorldComponent#canIncreaseSurvivingInnocents} 与 {@code canIncreaseSurvivingKillers}
 * 汇总存活人数。若某个玩家状态（例如修饰符）需要在不改变能力职业、也不改变判定层阵营的前提下，
 * 于结算时归入指定阵营，可在此注册覆盖。
 *
 * <p>
 * 这里只影响「存活人数结算口径」，不改变 {@code getAllegianceRole} 的取值，
 * 也不要用来替代频道 / 报幕 / 本能等判定层阵营判断。
 */
public final class SurvivingCountEvents {
    private SurvivingCountEvents() {
    }

    /**
     * 存活人数结算口径覆盖。
     *
     * <p>
     * 首个非 {@code null} 结果生效；全部返回 {@code null} 时沿用职业自身的
     * {@code canIncreaseSurviving*} 口径。
     */
    @FunctionalInterface
    public interface CountOverride {
        /**
         * @param player 参与结算的玩家
         * @param team   当前被统计的一侧（结算只会询问 {@link RoleTeam.Team#INNOCENT} 与
         *               {@link RoleTeam.Team#KILLER}）
         * @return {@code true} 计入该侧存活人数，{@code false} 不计入，{@code null} 沿用职业默认口径
         */
        @Nullable
        Boolean resolve(Player player, RoleTeam.Team team);
    }

    /** 存活人数结算口径覆盖；首个非 {@code null} 结果短路。 */
    public static final Event<CountOverride> SURVIVING_COUNT = EventFactory.createArrayBacked(CountOverride.class,
            listeners -> (player, team) -> {
                for (CountOverride listener : listeners) {
                    Boolean result = listener.resolve(player, team);
                    if (result != null) {
                        return result;
                    }
                }
                return null;
            });
}
