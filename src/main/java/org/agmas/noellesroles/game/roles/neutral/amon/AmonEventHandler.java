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

package org.agmas.noellesroles.game.roles.neutral.amon;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.AfterShieldAllowPlayerDeath;
import io.wifi.starrailexpress.event.AfterShieldAllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.event.AllowShootRevolverDrop;
import io.wifi.starrailexpress.event.GameplayExtensionEvents;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.neutral.AmonRoleData;

/**
 * 阿蒙死亡转移事件：受致命伤（护盾后）时，若存在成熟宿主则夺舍续命并取消死亡。
 *
 * <p>在 {@code killPlayer} 的护盾后判定点拦截（{@link AfterShieldAllowPlayerDeath} 总是先于
 * 带击杀者变体触发，故两者注册同一逻辑不会重复夺舍——首个取消即短路）。
 */
public final class AmonEventHandler {

    private AmonEventHandler() {}

    public static void register() {
        AfterShieldAllowPlayerDeath.EVENT.register((player, deathReason) -> allowDeath(player, deathReason));
        AfterShieldAllowPlayerDeathWithKiller.EVENT.register((player, killer, deathReason) -> allowDeath(player, deathReason));
        // 阿蒙时刻锁局（与老鹰 / 纵火犯同一层）：时刻进行中否决普通阵营结算。
        // 好人死绝（杀手胜）、杀手全灭（平民胜）、时间耗尽都不得抢在阿蒙时刻结束前结算；
        // 时刻结束（撑满时间宣布阿蒙独立胜利，或阿蒙真正死亡）后统一时刻管理不再记着本时刻，
        // 本监听器随之失效，后续结算照常进行。其它独立胜利职业已执行的结算不撤销。
        GameplayExtensionEvents.GAME_END_RESULT.register((level, proposed, result) -> {
            if (!AmonRoleData.isMomentActive(level)) {
                return result;
            }
            GameUtils.WinStatus effective = result == null || result == GameUtils.WinStatus.NOT_MODIFY
                    ? proposed : result;
            if (AmonRoleData.isOrdinaryEnding(proposed) || AmonRoleData.isOrdinaryEnding(effective)) {
                return GameUtils.WinStatus.NONE;
            }
            return result;
        });
        // 阿蒙开枪击中时不让枪掉落（其枪为窃取的复制品，保留在手）。
        AllowShootRevolverDrop.EVENT.register((shooter, target) -> {
            if (!(shooter instanceof ServerPlayer amon)) return TrueFalseResult.PASS;
            SREGameWorldComponent game = SREGameWorldComponent.KEY.get(amon.level());
            if (game.isRunning() && game.isRole(amon, ModRoles.AMON)) {
                return TrueFalseResult.FALSE;
            }
            return TrueFalseResult.PASS;
        });
    }

    /** @return true 允许死亡；false 取消死亡（已夺舍续命）。 */
    private static boolean allowDeath(Player player, ResourceLocation deathReason) {
        // 越界/掉线等死因不允许逃死。
        if (deathReason.equals(GameConstants.DeathReasons.FELL_OUT_OF_TRAIN)
                || deathReason.equals(GameConstants.DeathReasons.DISCONNECT)) {
            return true;
        }
        if (!(player instanceof ServerPlayer amon)) return true;
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(amon.level());
        if (!game.isRunning() || !game.isRole(amon, ModRoles.AMON)) return true;

        AmonRoleData comp = RoleData.getNullable(AmonRoleData.class, amon);
        if (comp == null) {
            return true;
        }
        // 终幕：消耗备用能力逃脱续命；否则中途夺舍续命。两者均无可用资源时真正死亡。
        if (comp.finalePhase) {
            if (comp.tryFinaleEscape()) {
                return false;
            }
            // 无备用能力，阿蒙真正死亡：关闭全服终幕表现（状态栏/音乐/滤镜）。
            comp.endFinaleOnDeath();
            return true;
        }
        return !comp.tryDeathTransfer();
    }
}
