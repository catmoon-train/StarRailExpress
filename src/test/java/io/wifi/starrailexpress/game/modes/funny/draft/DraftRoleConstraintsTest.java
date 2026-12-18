package io.wifi.starrailexpress.game.modes.funny.draft;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.game.utils.RoleInstance;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link DraftRoleConstraints} 对「既互斥又绑定」职业（迷航者 → 船长）的处理。
 *
 * <p>迷航者在职业池里与船长单向互斥（不允许自然刷新的船长），同时又绑定生成一名船长。
 * 抽卡 / 轮选类的模式必须让这种组合能进池，并且展开后的船长得跟着迷航者一起留下，
 * 否则迷航者会被判成「和自己的随从互斥」而永远抽不到。
 *
 * <p>本测试只用内存里构造的假职业，不依赖服务端运行时与职业注册表。
 */
class DraftRoleConstraintsTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** 造一个测试用职业（不注册进全局职业表）。 */
    private static NormalRole role(String path, RoleTeam team) {
        return new NormalRole(ResourceLocation.fromNamespaceAndPath("sretestdraft", path), 0xFFFFFF,
                team, SRERole.MoodType.REAL, 200, false);
    }

    /** 迷航者：杀手阵营，与船长单向互斥，同时绑定生成一名船长。 */
    private static NormalRole navigatorWithBoundConductor(NormalRole conductor) {
        NormalRole navigator = role("navigator", RoleTeam.KILLER);
        navigator.addOpposingRole(conductor);
        navigator.addOccupationRole(conductor);
        return navigator;
    }

    private static List<SRERole> rolesOf(List<RoleInstance> instances) {
        return instances.stream().map(RoleInstance::role).toList();
    }

    @Test
    void boundPairIsNotTreatedAsOpposing() {
        NormalRole conductor = role("conductor", RoleTeam.CIVILIAN);
        NormalRole navigator = navigatorWithBoundConductor(conductor);

        assertTrue(DraftRoleConstraints.isLinkedRole(navigator), "迷航者应当仍是绑定职业");
        assertTrue(DraftRoleConstraints.isBoundPair(navigator, conductor));
        assertTrue(DraftRoleConstraints.isBoundPair(conductor, navigator), "绑定判定应当对称");
        assertFalse(DraftRoleConstraints.isOpposing(navigator, conductor),
                "绑定生成的一对不能算互斥，否则迷航者会被当成自相矛盾");
        assertFalse(DraftRoleConstraints.conflictsWithAny(conductor, List.of(navigator)));
    }

    @Test
    void unrelatedOpposingRolesStillConflict() {
        NormalRole a = role("killer_a", RoleTeam.KILLER);
        NormalRole b = role("killer_b", RoleTeam.KILLER);
        a.addTwoWayOpposingRole(b);

        assertTrue(DraftRoleConstraints.isOpposing(a, b));
        assertTrue(DraftRoleConstraints.conflictsWithAny(b, List.of(a)));
    }

    @Test
    void navigatorIsCompatibleOnlyWhenItsConductorCanComeAlong() {
        NormalRole conductor = role("conductor", RoleTeam.CIVILIAN);
        NormalRole navigator = navigatorWithBoundConductor(conductor);

        assertFalse(DraftRoleConstraints.hasIncompatibleCompanion(navigator, comp -> true),
                "船长可用时，迷航者应当能进抽卡池");
        assertTrue(DraftRoleConstraints.hasIncompatibleCompanion(navigator, comp -> false),
                "船长被禁用 / 被 ban 时，迷航者必须一起被排除");
    }

    @Test
    void sanitizeKeepsBoundConductorEvenWhenItFailsItsOwnSlotCheck() {
        NormalRole conductor = role("conductor", RoleTeam.CIVILIAN);
        NormalRole navigator = navigatorWithBoundConductor(conductor);
        NormalRole doctor = role("doctor", RoleTeam.CIVILIAN);
        List<RoleInstance> pool = List.of(
                new RoleInstance(UUID.randomUUID(), navigator),
                new RoleInstance(UUID.randomUUID(), conductor),
                new RoleInstance(UUID.randomUUID(), doctor));

        // 模拟「船长本局刷新名额为 0」：它自己过不了名额检查，但必须跟着迷航者留下。
        List<RoleInstance> sanitized = DraftRoleConstraints.sanitizePostExpandPool(pool, Set.of(),
                r -> !r.identifier().equals(conductor.identifier()));

        assertEquals(List.of(navigator, conductor, doctor), rolesOf(sanitized));
    }

    @Test
    void sanitizeStillRespectsBanOnBoundConductor() {
        NormalRole conductor = role("conductor", RoleTeam.CIVILIAN);
        NormalRole navigator = navigatorWithBoundConductor(conductor);
        NormalRole doctor = role("doctor", RoleTeam.CIVILIAN);
        List<RoleInstance> pool = List.of(
                new RoleInstance(UUID.randomUUID(), navigator),
                new RoleInstance(UUID.randomUUID(), conductor),
                new RoleInstance(UUID.randomUUID(), doctor));

        List<RoleInstance> sanitized = DraftRoleConstraints.sanitizePostExpandPool(pool,
                Set.of(conductor.identifier()), r -> true);

        assertEquals(List.of(navigator, doctor), rolesOf(sanitized));
    }

    @Test
    void sanitizeDropsOpposingRoleThatIsNotBound() {
        NormalRole a = role("killer_a", RoleTeam.KILLER);
        NormalRole b = role("killer_b", RoleTeam.KILLER);
        a.addTwoWayOpposingRole(b);
        NormalRole doctor = role("doctor", RoleTeam.CIVILIAN);
        List<RoleInstance> pool = List.of(
                new RoleInstance(UUID.randomUUID(), a),
                new RoleInstance(UUID.randomUUID(), b),
                new RoleInstance(UUID.randomUUID(), doctor));

        List<RoleInstance> sanitized = DraftRoleConstraints.sanitizePostExpandPool(pool, Set.of(), r -> true);

        assertEquals(List.of(a, doctor), rolesOf(sanitized));
    }
}
