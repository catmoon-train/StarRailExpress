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

package org.agmas.noellesroles.game.roles.innocence.striker;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.data.RoleData;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.innocence.StrikerRoleData;

/**
 * 前锋（Striker）- 平民阵营。
 *
 * <p>
 * 主动技能「跑位」（技能结束后开始计算 60 秒冷却，最多持续 30 秒）：
 * 开启后短暂加速 +20%、无碰撞并留下淡色传球轨迹；撞过/经过玩家（单人 5 秒冷却）自身移速 +10%、
 * 持续时间 +1.5 秒；技能期间再次按技能键可向前快速冲锋 1.5 格，若此时位于目标背后则触发一次「射门标记」。
 * 商店可购买 3D 比赛用球（基础 6 点虚拟伤害，限带 2 个，每次购买涨价 15 金币）。
 */
public class StrikerRole extends NormalRole {
    public static final ResourceLocation SKILL_ID = Noellesroles.id("striker_positioning");
    public static final ResourceLocation BALL_DEATH_REASON = Noellesroles.id("match_ball");
    public static final int COOLDOWN_TICKS = 60 * 20;

    public StrikerRole(ResourceLocation id, int color) {
        super(id, color, true, false, MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false);
    }

    /**
     * 注册前锋主动技能（冷却设为 0，由 {@link StrikerRoleData} 在跑位结束后统一施加 60 秒冷却，
     * 以支持跑位期间再次按技能键向前冲锋 1.5 格）。
     */
    public static void register() {
        RoleSkill.register(ModRoles.STRIKER,
                RoleSkill.skill(SKILL_ID, "skill.noellesroles.striker.positioning",
                        ctx -> RoleData.getOptional(StrikerRoleData.class, ctx.player())
                                .map(data -> data.onSkillPress(ctx.player()))
                                .orElse(false))
                        .cooldownTicks(0)
                        .showOnHud(true)
                        .announceToSelf(false)
                        .build());
        StrikerRoleData.register();
    }
}
