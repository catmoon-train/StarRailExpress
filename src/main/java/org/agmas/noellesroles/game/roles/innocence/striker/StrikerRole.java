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
 * 主动技能「跑位」（冷却 60 秒）：短暂加速、无碰撞、留下淡色传球轨迹；
 * 从视野盲区接近玩家身后时触发「射门标记」，推倒目标并施加手疾 V / 真容 / 瘸腿 / 无法使用物品 5 秒，
 * 同时自身提速与延长技能持续时间。商店可购买比赛用球（限带 2 个，每次购买涨价 15 金币）。
 */
public class StrikerRole extends NormalRole {
    public static final ResourceLocation SKILL_ID = Noellesroles.id("striker_positioning");
    public static final ResourceLocation BALL_DEATH_REASON = Noellesroles.id("match_ball");

    public StrikerRole(ResourceLocation id, int color) {
        super(id, color, true, false, MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false);
    }

    /** 注册前锋主动技能，由 {@link ModRoles#init()} 调用。 */
    public static void register() {
        RoleSkill.register(ModRoles.STRIKER,
                RoleSkill.skill(SKILL_ID, "skill.noellesroles.striker.positioning",
                        ctx -> RoleData.getOptional(StrikerRoleData.class, ctx.player())
                                .map(data -> data.activatePositioning(ctx.player()))
                                .orElse(false))
                        .cooldownSeconds(60)
                        .showOnHud(true)
                        .announceToSelf(false)
                        .build());
    }
}
