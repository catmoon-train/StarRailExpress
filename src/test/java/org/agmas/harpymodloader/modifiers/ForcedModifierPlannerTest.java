package org.agmas.harpymodloader.modifiers;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.SRERole;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import org.agmas.harpymodloader.Harpymodloader;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 强制修饰符解析（{@link ForcedModifierPlanner}）的单元测试。
 *
 * <p>覆盖：safe 模式的阵营判定、unsafe 模式不做校验、修饰符之间的互斥收集、
 * 职业与修饰符的绑定 / 互斥关系。
 */
class ForcedModifierPlannerTest {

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

    /**
     * 造一个测试用职业。
     *
     * <p>不登记进全局职业表：单元测试环境加载不了游戏运行时的配置与注册表。
     */
    private static NormalRole role(String path, RoleTeam team) {
        return new NormalRole(
                ResourceLocation.fromNamespaceAndPath("sretest", path),
                0xFFFFFF,
                team,
                SRERole.MoodType.REAL,
                200,
                false);
    }

    /** 造一个测试用修饰符并登记进修饰符表（互斥的反向扫描需要遍历修饰符表）。 */
    private static SREModifier modifier(String path) {
        SREModifier modifier = new SREModifier(
                ResourceLocation.fromNamespaceAndPath("sretest", path),
                0xFFFFFF,
                null,
                null,
                false,
                false);
        HMLModifiers.register(modifier);
        REGISTERED.add(modifier);
        return modifier;
    }

    /** 登记一条强制修饰符，并按需打上 safe 标记。 */
    private static UUID force(SREModifier modifier, boolean safe) {
        UUID playerId = UUID.randomUUID();
        Harpymodloader.FORCED_MODDED_MODIFIER.put(playerId, new ArrayList<>(List.of(modifier)));
        if (safe) {
            Harpymodloader.FORCED_MODDED_MODIFIER_SAFE.put(playerId,
                    new HashSet<>(Set.of(modifier.identifier())));
        }
        return playerId;
    }

    private static void cleanup(UUID playerId) {
        Harpymodloader.FORCED_MODDED_MODIFIER.remove(playerId);
        Harpymodloader.FORCED_MODDED_MODIFIER_SAFE.remove(playerId);
    }

    // ───────────────────────── safe 模式的阵营判定 ─────────────────────────

    @Test
    void safeModifierIsDroppedWhenThePlayerFactionDoesNotMatch() {
        NormalRole civilian = role("mod_safe_civilian", RoleTeam.CIVILIAN);
        SREModifier killerOnly = modifier("mod_killer_only");
        killerOnly.killerOnly = true;

        UUID playerId = force(killerOnly, true);
        try {
            ForcedModifierPlanner.Resolved resolved = ForcedModifierPlanner.resolve(
                    Harpymodloader.FORCED_MODDED_MODIFIER, Map.of(playerId, civilian));
            assertTrue(resolved.effective().isEmpty(), "阵营不满足时强制修饰符必须作废");
            assertEquals(List.of(killerOnly), resolved.voidedModifiers());
        } finally {
            cleanup(playerId);
        }
    }

    @Test
    void safeModifierSurvivesWhenThePlayerFactionMatches() {
        NormalRole killer = role("mod_safe_killer", RoleTeam.KILLER);
        SREModifier killerOnly = modifier("mod_killer_only_ok");
        killerOnly.killerOnly = true;

        UUID playerId = force(killerOnly, true);
        try {
            ForcedModifierPlanner.Resolved resolved = ForcedModifierPlanner.resolve(
                    Harpymodloader.FORCED_MODDED_MODIFIER, Map.of(playerId, killer));
            assertEquals(List.of(killerOnly), resolved.effective().get(playerId));
            assertTrue(resolved.voidedModifiers().isEmpty());
        } finally {
            cleanup(playerId);
        }
    }

    @Test
    void unsafeModifierIgnoresTheFactionRestriction() {
        NormalRole civilian = role("mod_unsafe_civilian", RoleTeam.CIVILIAN);
        SREModifier killerOnly = modifier("mod_killer_only_unsafe");
        killerOnly.killerOnly = true;

        UUID playerId = force(killerOnly, false);
        try {
            ForcedModifierPlanner.Resolved resolved = ForcedModifierPlanner.resolve(
                    Harpymodloader.FORCED_MODDED_MODIFIER, Map.of(playerId, civilian));
            assertEquals(List.of(killerOnly), resolved.effective().get(playerId));
            assertTrue(resolved.voidedModifiers().isEmpty(), "unsafe 模式不做前置校验");
        } finally {
            cleanup(playerId);
        }
    }

    @Test
    void safeAndUnsafeModifiersInTheSameListAreHandledSeparately() {
        NormalRole civilian = role("mod_mixed_civilian", RoleTeam.CIVILIAN);
        SREModifier killerOnly = modifier("mod_mixed_killer_only");
        killerOnly.killerOnly = true;
        SREModifier plain = modifier("mod_mixed_plain");

        UUID playerId = UUID.randomUUID();
        Harpymodloader.FORCED_MODDED_MODIFIER.put(playerId, new ArrayList<>(List.of(killerOnly, plain)));
        Harpymodloader.FORCED_MODDED_MODIFIER_SAFE.put(playerId,
                new HashSet<>(Set.of(killerOnly.identifier())));
        try {
            ForcedModifierPlanner.Resolved resolved = ForcedModifierPlanner.resolve(
                    Harpymodloader.FORCED_MODDED_MODIFIER, Map.of(playerId, civilian));
            assertEquals(List.of(plain), resolved.effective().get(playerId));
            assertEquals(List.of(killerOnly), resolved.voidedModifiers());
        } finally {
            cleanup(playerId);
        }
    }

    @Test
    void teamBlacklistAndWhitelistAreRespectedInSafeMode() {
        NormalRole civilian = role("mod_team_civilian", RoleTeam.CIVILIAN);
        NormalRole sheriff = role("mod_team_sheriff", RoleTeam.SHERIFF);

        SREModifier killerOnlyTeam = modifier("mod_team_killer_only");
        killerOnlyTeam.setCanOnlyBeAppliedToTeam(RoleTeam.KILLER);
        SREModifier noSheriff = modifier("mod_team_no_sheriff");
        noSheriff.setCannotAppliedToTeam(RoleTeam.SHERIFF);

        UUID playerId = UUID.randomUUID();
        Harpymodloader.FORCED_MODDED_MODIFIER.put(playerId, new ArrayList<>(List.of(killerOnlyTeam, noSheriff)));
        Harpymodloader.FORCED_MODDED_MODIFIER_SAFE.put(playerId,
                new HashSet<>(Set.of(killerOnlyTeam.identifier(), noSheriff.identifier())));
        try {
            ForcedModifierPlanner.Resolved resolved = ForcedModifierPlanner.resolve(
                    Harpymodloader.FORCED_MODDED_MODIFIER, Map.of(playerId, civilian));
            assertTrue(resolved.effective().isEmpty());
            assertEquals(2, resolved.voidedModifiers().size());
        } finally {
            cleanup(playerId);
        }

        UUID sheriffId = UUID.randomUUID();
        Harpymodloader.FORCED_MODDED_MODIFIER.put(sheriffId, new ArrayList<>(List.of(noSheriff)));
        Harpymodloader.FORCED_MODDED_MODIFIER_SAFE.put(sheriffId,
                new HashSet<>(Set.of(noSheriff.identifier())));
        try {
            ForcedModifierPlanner.Resolved resolved = ForcedModifierPlanner.resolve(
                    Harpymodloader.FORCED_MODDED_MODIFIER, Map.of(sheriffId, sheriff));
            assertTrue(resolved.effective().isEmpty(), "警长阵营被黑名单排除时强制修饰符作废");
        } finally {
            cleanup(sheriffId);
        }
    }

    @Test
    void roleBlacklistIsRespectedInSafeMode() {
        NormalRole civilian = role("mod_role_blacklist", RoleTeam.CIVILIAN);
        SREModifier banned = modifier("mod_role_banned");
        HashSet<SRERole> bannedRoles = new HashSet<>();
        bannedRoles.add(civilian);
        banned.setCannotBeAppliedTo(bannedRoles);

        UUID playerId = force(banned, true);
        try {
            ForcedModifierPlanner.Resolved resolved = ForcedModifierPlanner.resolve(
                    Harpymodloader.FORCED_MODDED_MODIFIER, Map.of(playerId, civilian));
            assertTrue(resolved.effective().isEmpty());
            assertEquals(List.of(banned), resolved.voidedModifiers());
        } finally {
            cleanup(playerId);
        }
    }

    // ───────────────────────── 修饰符之间的互斥 ─────────────────────────

    @Test
    void collectOpposingFindsBothDeclaredAndReverseRelations() {
        SREModifier tiny = modifier("mod_tiny");
        SREModifier tall = modifier("mod_tall");
        SREModifier dwarf = modifier("mod_dwarf");
        tiny.addTwoWayOpposingModifier(tall);
        // 单向：只有矮人声明了与tiny互斥
        dwarf.addOpposingModifier(tiny);

        Set<SREModifier> opposing = ForcedModifierPlanner.collectOpposing(List.of(tiny));
        assertTrue(opposing.contains(tall), "双向互斥必须被收集");
        assertTrue(opposing.contains(dwarf), "反向声明的互斥必须被收集");
        assertFalse(opposing.contains(tiny), "自己不能算作互斥对象");
    }

    @Test
    void collectOpposingReturnsEmptyForEmptyInput() {
        assertTrue(ForcedModifierPlanner.collectOpposing(List.of()).isEmpty());
        assertTrue(ForcedModifierPlanner.collectOpposing(null).isEmpty());
    }

    // ───────────────────────── 职业与修饰符的绑定 ─────────────────────────

    @Test
    void boundRoleRelationIsKeptAndShared() {
        NormalRole bound = role("mod_bound_role", RoleTeam.CIVILIAN);
        SREModifier boundModifier = modifier("mod_bound");
        boundModifier.addBoundRole(bound);

        assertTrue(boundModifier.isBoundToRole(bound));
        assertTrue(bound.getBoundModifiers().contains(boundModifier));
    }

    @Test
    void safeFlagIsStoredPerModifier() {
        SREModifier modifier = modifier("mod_safe_flag");
        UUID playerId = force(modifier, true);
        try {
            assertTrue(Harpymodloader.isForcedModifierSafe(playerId, modifier));
        } finally {
            cleanup(playerId);
        }
        assertFalse(Harpymodloader.isForcedModifierSafe(playerId, modifier));
    }

    @Test
    void emptyForcedModifiersResolveToNothing() {
        ForcedModifierPlanner.Resolved resolved = ForcedModifierPlanner.resolve(
                Map.of(), Map.of());
        assertTrue(resolved.effective().isEmpty());
        assertTrue(resolved.voidedModifiers().isEmpty());
    }
}
