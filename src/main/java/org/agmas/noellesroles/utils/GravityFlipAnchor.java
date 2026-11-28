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

package org.agmas.noellesroles.utils;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.content.effects.GravityFlipManager;
import org.agmas.noellesroles.init.ModEffects;

/**
 * 技能标点在反重力状态下的保存 / 回传。
 *
 * <p>技能标点<b>只接受反重力方块</b>带来的反重力：药水效果给予的反重力不允许标点，
 * 因为药水会被牛奶 / 清除机制抹掉，回传后落点方向会失效，届时会提示玩家
 * 「无法在当前状态下标点」。方块反重力则记录方向，并把坐标记成
 * <b>相对当前重力方向的脚下接触点</b>：正常重力是脚底（实体 Y），
 * 反重力是碰撞箱顶端（贴着天花板的那一面，实体 Y + 身高）。
 *
 * <p>回传时用 {@link #entityY(Player, double, boolean)} 把接触点换回实体脚底 Y，
 * 这样无论回传时玩家的姿态 / 身高如何，脚都正好落回原来的支撑面。
 *
 * <p>时间回溯快照（{@code TimeRewindSnapshot}）走原版 NBT，已经包含并原样恢复药水效果，
 * 不需要在这里重复处理。
 */
public final class GravityFlipAnchor {

    /** @param y 相对当前重力方向的「脚下接触点」Y */
    public record SkillAnchor(double x, double y, double z, boolean flipped) {
    }

    private GravityFlipAnchor() {
    }

    /**
     * 记录技能标点。药水反重力时直接拒绝并提示，返回 {@code null}。
     */
    public static SkillAnchor capture(ServerPlayer player) {
        if (player == null) {
            return null;
        }
        if (player.hasEffect(ModEffects.GRAVITY_FLIP) && !player.isCreative()) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.gravity_flip.cannot_mark"),
                    true);
            return null;
        }
        boolean flipped = GravityFlipManager.isFlipped(player);
        double footY = player.getY() + (flipped ? player.getBbHeight() : 0.0D);
        return new SkillAnchor(player.getX(), footY, player.getZ(), flipped);
    }

    /** 回传时把接触点 Y 换成实体脚底 Y。 */
    public static double entityY(Player player, double contactY, boolean flipped) {
        return contactY - (flipped ? player.getBbHeight() : 0.0D);
    }

    /** 该反重力是否来自反重力方块（不含药水路径）。 */
    public static boolean isBlockFlipped(ServerPlayer player) {
        return player != null && GravityFlipManager.isFlipped(player);
    }
}
