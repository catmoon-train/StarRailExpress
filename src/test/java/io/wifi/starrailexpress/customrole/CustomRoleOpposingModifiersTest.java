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

package io.wifi.starrailexpress.customrole;

import com.google.gson.Gson;
import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.SRERole;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import org.agmas.harpymodloader.modifiers.ForcedModifierPlanner;
import org.agmas.harpymodloader.modifiers.HMLModifiers;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.utils.RoleUtils;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 自定义职业「与修饰符互斥」（{@link CustomRoleData#opposingModifiers}）测试。
 *
 * <p>覆盖：声明落到修饰符侧（{@code cannotBeAppliedTo}）后被共享适用性判定与强制修饰符规划器拒绝、
 * 多个修饰符 id 与只写路径简写都解析得出来、数据模型经 Gson 读写与 {@code copy()} 不丢字段。
 */
class CustomRoleOpposingModifiersTest {

    /** 测试期间登记进全局修饰符表，结束后统一注销。 */
    private static final List<SREModifier> REGISTERED = new ArrayList<>();

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @AfterAll
    static void cleanupRegistry() {
        for (SREModifier modifier : REGISTERED) {
            HMLModifiers.unregisterModifier(modifier);
        }
        REGISTERED.clear();
    }

    private static NormalRole role(String path) {
        return new NormalRole(
                ResourceLocation.fromNamespaceAndPath("sretest", path),
                0xFFFFFF, RoleTeam.CIVILIAN, SRERole.MoodType.REAL, 200, false);
    }

    private static SREModifier modifier(String path) {
        SREModifier modifier = new SREModifier(
                ResourceLocation.fromNamespaceAndPath("sretest", path),
                0xFFFFFF, null, null, false, false);
        HMLModifiers.register(modifier);
        REGISTERED.add(modifier);
        return modifier;
    }

    private static CustomRoleData dataWithOpposing(String... modifierIds) {
        CustomRoleData data = new CustomRoleData();
        data.englishId = "test_opposing_role";
        data.opposingModifiers = new ArrayList<>(List.of(modifierIds));
        return data;
    }

    @Test
    void declaredModifiersAreExcludedFromTheRole() {
        SREModifier first = modifier("role_excl_first");
        SREModifier second = modifier("role_excl_second");
        NormalRole target = role("role_excl_target");

        // 多个 id 一起填：完整 id 与只写路径都要能解析
        CustomRoleLoader.applyOpposingModifiers(dataWithOpposing(
                first.identifier().toString(), "role_excl_second"), target, false);

        assertNotNull(first.cannotBeAppliedTo, "声明后修饰符必须建出排除名单");
        assertTrue(first.cannotBeAppliedTo.contains(target), "修饰符侧必须记下本职业");
        assertTrue(second.cannotBeAppliedTo != null && second.cannotBeAppliedTo.contains(target),
                "第二个修饰符（只写路径）同样要生效");

        // 开局随机分配 / 强制修饰符 / 换职业清理共用的口径都要拒绝
        assertFalse(RoleUtils.isModifierApplicable(first, target), "共享适用性判定必须拒绝");
        assertFalse(ForcedModifierPlanner.isApplicableToRole(second, target), "强制修饰符同样不能放行");
    }

    @Test
    void unknownModifierIdIsIgnoredWithoutSideEffects() {
        SREModifier untouched = modifier("role_excl_untouched");
        NormalRole target = role("role_excl_unknown_target");

        CustomRoleLoader.applyOpposingModifiers(dataWithOpposing("sretest:no_such_modifier"), target, false);

        assertTrue(untouched.cannotBeAppliedTo == null || !untouched.cannotBeAppliedTo.contains(target),
                "解析不到修饰符时不能误写其它修饰符");
        assertTrue(RoleUtils.isModifierApplicable(untouched, target), "无关修饰符必须照常可用");
    }

    @Test
    void opposingModifiersSurviveJsonAndCopy() {
        Gson gson = new Gson();
        CustomRoleData parsed = gson.fromJson(
                "{\"englishId\":\"test_opposing_role\",\"opposingModifiers\":[\"sretest:a\",\"custommodifier:b\"]}",
                CustomRoleData.class);
        assertNotNull(parsed);
        assertEquals(List.of("sretest:a", "custommodifier:b"), parsed.opposingModifiers, "JSON 字段必须能读回来");

        parsed.sanitize();
        CustomRoleData copied = parsed.copy();
        assertEquals(List.of("sretest:a", "custommodifier:b"), copied.opposingModifiers,
                "copy()（编辑 / 单职业热更新走这条路）不能丢字段");

        // 老 JSON 没有这个键 / 显式 null 都要兜成空列表
        CustomRoleData legacy = gson.fromJson("{\"englishId\":\"legacy_role\"}", CustomRoleData.class);
        assertNotNull(legacy);
        legacy.sanitize();
        assertNotNull(legacy.opposingModifiers, "缺失字段必须兜底成空列表");
        assertTrue(legacy.opposingModifiers.isEmpty());

        CustomRoleData nulled = gson.fromJson(
                "{\"englishId\":\"legacy_role\",\"opposingModifiers\":null}", CustomRoleData.class);
        assertNotNull(nulled);
        nulled.sanitize();
        assertNotNull(nulled.opposingModifiers, "显式 null 同样要兜底成空列表");
    }
}
