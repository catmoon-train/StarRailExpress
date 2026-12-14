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
import net.minecraft.resources.ResourceLocation;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 强制修饰符（{@code /forceModifier}）的解析与校验。
 *
 * <p>强制修饰符不是「把某个修饰符塞给某个玩家」这么简单，它必须和局内自然分配的修饰符一样满足：
 * <ol>
 * <li><b>成对 / 绑定逻辑</b>：恋人、双生之子、双重人格这类修饰符必须成对出现。
 * 配对由各自的处理器在 {@code ModifierAssigned} 事件里完成，
 * 强制分配同样走这条事件链，所以强制出来的修饰符也会自动补齐另一半。</li>
 * <li><b>修饰符之间互斥</b>：与强制修饰符互斥的修饰符不能留在同一个玩家身上
 * （体型类：tiny / tall / twin_children 等）。</li>
 * <li><b>职业与修饰符的绑定</b>：声明了「绑定职业」的修饰符必然发给这些职业的玩家，
 * 这条由职业侧的绑定补发保证。</li>
 * <li><b>职业与修饰符的互斥</b>：修饰符的职业 / 阵营黑白名单
 * （{@code cannotBeAppliedTo} / {@code canOnlyBeAppliedTo} /
 * {@code cannotBeAppliedToTeams} / {@code canOnlyBeAppliedToTeams} /
 * {@code killerOnly} / {@code civilianOnly} / {@code notVigilante}）。</li>
 * <li><b>safe 模式</b>：玩家的阵营不满足该修饰符的适用条件时，这条强制修饰符作废。</li>
 * </ol>
 *
 * <p>本类只做「纯计算」，方便写单元测试。
 */
public final class ForcedModifierPlanner {

    private ForcedModifierPlanner() {
    }

    /**
     * 强制修饰符的解析结果。
     */
    public static final class Resolved {
        private final Map<UUID, List<SREModifier>> effective;
        private final Map<UUID, List<SREModifier>> voided;

        Resolved(Map<UUID, List<SREModifier>> effective, Map<UUID, List<SREModifier>> voided) {
            this.effective = Map.copyOf(effective);
            this.voided = Map.copyOf(voided);
        }

        /** 生效的强制修饰符：玩家 UUID → 修饰符列表。 */
        public Map<UUID, List<SREModifier>> effective() {
            return effective;
        }

        /** 被作废的强制修饰符：玩家 UUID → 修饰符列表。 */
        public Map<UUID, List<SREModifier>> voided() {
            return voided;
        }

        /** 被作废的强制修饰符（扁平列表），用于日志输出。 */
        public List<SREModifier> voidedModifiers() {
            List<SREModifier> all = new ArrayList<>();
            for (List<SREModifier> list : voided.values()) {
                all.addAll(list);
            }
            return all;
        }
    }

    /**
     * 修饰符是否适用于该玩家的职业。
     *
     * <p>统一走 {@link RoleUtils#isModifierApplicable}：平民专属 / 杀手专属、
     * 职业黑白名单、阵营黑白名单都在这里判定。
     */
    public static boolean isApplicableToRole(SREModifier modifier, SRERole role) {
        if (modifier == null || role == null) {
            return false;
        }
        return RoleUtils.isModifierApplicable(modifier, role);
    }

    /**
     * 解析强制修饰符。
     *
     * @param forced 玩家 UUID → 强制修饰符列表
     * @param roles  玩家 UUID → 本局职业（用于 safe 模式的适用性判定）
     */
    public static Resolved resolve(Map<UUID, List<SREModifier>> forced, Map<UUID, SRERole> roles) {
        Map<UUID, List<SREModifier>> effective = new LinkedHashMap<>();
        Map<UUID, List<SREModifier>> voided = new LinkedHashMap<>();
        if (forced == null || forced.isEmpty()) {
            return new Resolved(effective, voided);
        }
        for (Map.Entry<UUID, List<SREModifier>> entry : forced.entrySet()) {
            UUID playerId = entry.getKey();
            List<SREModifier> modifiers = entry.getValue();
            if (modifiers == null || modifiers.isEmpty()) {
                continue;
            }
            List<SREModifier> alive = new ArrayList<>();
            List<SREModifier> dead = new ArrayList<>();
            SRERole role = roles == null ? null : roles.get(playerId);
            for (SREModifier modifier : modifiers) {
                if (modifier == null) {
                    continue;
                }
                // safe 模式：玩家的阵营 / 职业不满足该修饰符的适用条件时，这条强制修饰符作废
                if (Harpymodloader.isForcedModifierSafe(playerId, modifier)
                        && !isApplicableToRole(modifier, role)) {
                    dead.add(modifier);
                    continue;
                }
                alive.add(modifier);
            }
            if (!alive.isEmpty()) {
                effective.put(playerId, alive);
            }
            if (!dead.isEmpty()) {
                voided.put(playerId, dead);
            }
        }
        return new Resolved(effective, voided);
    }

    /**
     * 收集与给定修饰符互斥的修饰符（双向判定）。
     *
     * <p>互斥关系可以单向声明，所以除了「自己声明的互斥」之外，
     * 还要反向扫描全部修饰符，找出「声明了与它们互斥」的修饰符。
     */
    public static Set<SREModifier> collectOpposing(Collection<SREModifier> modifiers) {
        Set<SREModifier> result = new LinkedHashSet<>();
        if (modifiers == null || modifiers.isEmpty()) {
            return result;
        }
        Set<ResourceLocation> own = new LinkedHashSet<>();
        for (SREModifier modifier : modifiers) {
            if (modifier == null) {
                continue;
            }
            own.add(modifier.identifier());
            for (SREModifier other : modifier.getOpposingModifiers()) {
                if (other != null && !own.contains(other.identifier())) {
                    result.add(other);
                }
            }
        }
        for (SREModifier other : HMLModifiers.MODIFIERS) {
            if (other == null || own.contains(other.identifier())) {
                continue;
            }
            for (SREModifier modifier : modifiers) {
                if (modifier != null && other.isOpposingModifier(modifier)) {
                    result.add(other);
                    break;
                }
            }
        }
        return result;
    }
}
