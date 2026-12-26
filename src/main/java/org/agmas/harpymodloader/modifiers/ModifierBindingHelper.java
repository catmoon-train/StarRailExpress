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

package org.agmas.harpymodloader.modifiers;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.game.roles.killer.navigator.NavigatorRole;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.events.ModifierAssigned;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 「修饰符绑定」的统一处理：与互斥（{@link ModifierOpposingHelper}）方向相反。
 *
 * <p>
 * 绑定由 {@link SREModifier#addBoundModifier} / {@link SREModifier#addBothBoundModifier} 声明：
 * 玩家获得本修饰符时，被绑定的修饰符<b>必定</b>一并获得。
 *
 * <p>
 * 生效方式：{@link #init()} 监听 {@link ModifierAssigned}，对带绑定的修饰符做一次传递展开
 * （防环）并逐个补发，因此随机分配、强制分配、命令、连锁配对、自定义修饰符等所有添加路径
 * 都自动带上绑定效果，声明方无需再手写补发代码。
 *
 * <p>
 * 两条硬约束：
 * <ul>
 * <li>绑定不绕过被绑定方自己的限制：被绑定方对该玩家职业不适用（{@link SREModifier#isApplicableTo}，
 * 含阵营 / 职业黑白名单）时跳过；</li>
 * <li>绑定与本修饰符自身互斥时作废：不会出现「装上 A 又把 A 顶掉」的情况。</li>
 * </ul>
 */
public final class ModifierBindingHelper {

    /**
     * 正在进行绑定补发的「玩家 + 修饰符」标记，防止绑定环
     * （A 绑定 B、B 绑定 A）在事件重入时无限展开。
     */
    private static final Set<String> GRANTING = ConcurrentHashMap.newKeySet();

    private ModifierBindingHelper() {
    }

    /** 注册运行时绑定补发监听。由 {@link HMLModifiers#init()} 调用。 */
    public static void init() {
        ModifierAssigned.EVENT.register((player, modifier) -> {
            if (!(player instanceof ServerPlayer serverPlayer) || modifier == null) {
                return;
            }
            if (modifier.boundModifiers.isEmpty()) {
                return;
            }
            String key = serverPlayer.getUUID() + "|" + modifier.identifier();
            if (!GRANTING.add(key)) {
                return;
            }
            try {
                grantBoundModifiers(serverPlayer, modifier);
            } finally {
                GRANTING.remove(key);
            }
        });
    }

    /**
     * 展开绑定链（广度优先，防环），返回该修饰符传递绑定到的全部修饰符（不包含它自己）。
     *
     * @param modifier 起始修饰符，{@code null} 时返回空集合
     */
    public static LinkedHashSet<SREModifier> expandBoundModifiers(SREModifier modifier) {
        LinkedHashSet<SREModifier> result = new LinkedHashSet<>();
        if (modifier == null) {
            return result;
        }
        Set<SREModifier> visited = new HashSet<>();
        ArrayDeque<SREModifier> queue = new ArrayDeque<>();
        visited.add(modifier);
        queue.add(modifier);
        while (!queue.isEmpty()) {
            SREModifier current = queue.poll();
            for (SREModifier bound : current.boundModifiers) {
                if (bound == null || !visited.add(bound)) {
                    continue;
                }
                result.add(bound);
                queue.add(bound);
            }
        }
        return result;
    }

    /**
     * 为玩家补发某个修饰符绑定到的修饰符（运行时路径，覆盖随机分配 / 强制分配 / 命令 / 连锁配对）。
     *
     * <p>
     * 每个被补发的修饰符都会触发 {@link ModifierAssigned}，让它们自己的效果初始化逻辑照常执行。
     *
     * @param player   目标玩家
     * @param modifier 玩家已经获得的修饰符（绑定来源）
     * @return 实际补发的修饰符数量
     */
    public static int grantBoundModifiers(ServerPlayer player, SREModifier modifier) {
        if (player == null || modifier == null) {
            return 0;
        }
        WorldModifierComponent wmc = WorldModifierComponent.getInstance(player);
        if (wmc == null) {
            return 0;
        }
        SRERole role = roleOf(player);
        int granted = 0;
        for (SREModifier bound : expandBoundModifiers(modifier)) {
            if (wmc.isModifier(player, bound)) {
                continue;
            }
            // 绑定来源与被绑定方互斥：声明自相矛盾，跳过（不能让绑定把来源顶掉）
            if (bound.isOpposingModifier(modifier) || modifier.isOpposingModifier(bound)) {
                continue;
            }
            // 绑定不绕过被绑定方自己的阵营 / 职业限制（阵营按玩家实际阵营判定）
            SRERole campRole = role == null ? null
                    : SREGameWorldComponent.KEY.get(player.level()).getAllegianceRole(player);
            // 迷途船长：按阵营划分的修饰符（平民专属 / 杀手专属 / 阵营白黑名单）一律不发
            if (role == null || NavigatorRole.blocksTeamScopedModifier(player, bound)
                    || !bound.isApplicableTo(role, campRole)) {
                continue;
            }
            wmc.addModifier(player.getUUID(), bound, false);
            ModifierAssigned.EVENT.invoker().assignModifier(player, bound);
            granted++;
        }
        if (granted > 0) {
            wmc.sync();
        }
        return granted;
    }

    /** 玩家本局职业（取不到时返回 {@code null}）。 */
    private static SRERole roleOf(ServerPlayer player) {
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(player.level());
        return game == null ? null : game.getRole(player);
    }
}
