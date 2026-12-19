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

package io.wifi.starrailexpress.custommodifier;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.SRERole;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import org.agmas.harpymodloader.modifiers.ForcedModifierPlanner;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.utils.RoleUtils;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 自定义修饰符「仅作用于特定职业」的解析与兜底测试。
 *
 * <p>
 * 覆盖三个曾经让限制「看起来填了却不生效」的点：
 * <ul>
 * <li>职业显示名的解析不能依赖服务器当前语言表（专用服务器默认只装原版 en_us）；</li>
 * <li>白名单填了内容却解析不出任何职业时，不能静默退化成「不限制」，必须谁都不适用；</li>
 * <li>「绑定职业」补发不能让白名单失效（绑定与白名单冲突时白名单优先）。</li>
 * </ul>
 */
class CustomModifierRoleResolutionTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static NormalRole role(String path) {
        return new NormalRole(
                ResourceLocation.fromNamespaceAndPath("sretest", path),
                0xFFFFFF, RoleTeam.CIVILIAN, SRERole.MoodType.REAL, 200, false);
    }

    @Test
    void roleDisplayNamesComeFromModLangFiles() {
        assertTrue(CustomModifierLoader.localizedRoleNames("clockmaker").contains("钟表匠"),
                "职业显示名必须能从模组语言文件读到，与服务器当前语言表无关");
    }

    @Test
    void chineseRoleNameMatchesThroughModLangFiles() {
        // findRoleFlexible 用这个判定来比对「作者直接填的中文职业名」；
        // 它在任何服务器语言配置下都必须成立（不依赖运行时 Language 表）
        assertTrue(CustomModifierLoader.matchesLocalizedRoleName("clockmaker", "钟表匠"),
                "填中文职业名必须能匹配到对应职业");
        assertTrue(CustomModifierLoader.matchesLocalizedRoleName("clockmaker", " 钟表匠 "),
                "首尾空白不应影响匹配");
        assertFalse(CustomModifierLoader.matchesLocalizedRoleName("clockmaker", "猎人"),
                "别的职业名不能张冠李戴");
    }

    @Test
    void unresolvedWhitelistBlocksEveryRole() {
        NormalRole civilian = role("mod_unresolved_whitelist_role");
        SREModifier modifier = new SREModifier(
                ResourceLocation.fromNamespaceAndPath("sretest", "mod_unresolved_whitelist"),
                0xFFFFFF, null, null, false, false);
        // 模拟「配置里填了白名单，但一条都解析不成职业」后的状态
        modifier.canOnlyBeAppliedToUnresolved = true;

        assertFalse(RoleUtils.isModifierApplicable(modifier, civilian),
                "白名单解析失败时必须谁都不适用，不能退化成全职业可刷");
        assertFalse(ForcedModifierPlanner.isBoundRoleSatisfied(modifier, civilian),
                "强制修饰符 safe 模式同样不能放行");
    }

    @Test
    void explicitWhitelistAlsoGovernsBoundRoleGrant() {
        NormalRole allowed = role("mod_whitelist_allowed");
        NormalRole other = role("mod_whitelist_other");
        SREModifier modifier = new SREModifier(
                ResourceLocation.fromNamespaceAndPath("sretest", "mod_whitelist_logic"),
                0xFFFFFF, null, null, false, false);

        assertTrue(modifier.allowsRoleByExplicitWhitelist(other), "没填白名单 = 不限制");

        modifier.setCanOnlyBeAppliedTo(new HashSet<>(Set.of(allowed)));
        assertTrue(modifier.allowsRoleByExplicitWhitelist(allowed), "白名单内的职业允许");
        assertFalse(modifier.allowsRoleByExplicitWhitelist(other),
                "白名单外的职业不能靠「绑定职业」绕过");

        modifier.canOnlyBeAppliedToUnresolved = true;
        assertFalse(modifier.allowsRoleByExplicitWhitelist(allowed), "白名单解析失败时谁都不允许");
    }
    @Test
    void unresolvedTeamWhitelistBlocksEveryRole() {
        NormalRole civilian = role("mod_unresolved_team_role");
        SREModifier modifier = new SREModifier(
                ResourceLocation.fromNamespaceAndPath("sretest", "mod_unresolved_team_whitelist"),
                0xFFFFFF, null, null, false, false);
        // 模拟「阵营白名单填了阵营名，但一条都解析不出来」后的状态
        modifier.canOnlyBeAppliedToTeamUnresolved = true;

        assertFalse(modifier.isTeamApplicable(civilian),
                "阵营白名单解析失败时必须谁都不适用，不能退化成「不限制」");
        assertFalse(RoleUtils.isModifierApplicable(modifier, civilian),
                "共享适用性判定同样不能放行");
    }

    @Test
    void notVigilanteIsEnforcedBySharedApplicabilityCheck() {
        NormalRole sheriff = role("mod_not_vigilante_sheriff");
        sheriff.setVigilanteTeam(true);
        SREModifier modifier = new SREModifier(
                ResourceLocation.fromNamespaceAndPath("sretest", "mod_not_vigilante"),
                0xFFFFFF, null, null, false, false);
        modifier.notVigilante = true;

        assertFalse(RoleUtils.isModifierApplicable(modifier, sheriff),
                "「警长除外」必须在共享判定里生效，换职业后的清理才不会把它留在警长身上");
    }
}
