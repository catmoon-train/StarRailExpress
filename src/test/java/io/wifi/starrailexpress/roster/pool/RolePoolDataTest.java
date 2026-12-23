package io.wifi.starrailexpress.roster.pool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

/**
 * 职业池 JSON 配置与注册表自检。
 *
 * <p>池子数据来自 {@code data/starrailexpress/role_pools.json}，不依赖服务端 / 客户端运行时。
 */
class RolePoolDataTest {

    private static RolePool pool(String id) {
        RolePool pool = RolePoolRegistry.byId(id);
        assertNotNull(pool, "默认配置里找不到池子：" + id);
        return pool;
    }

    @Test
    void poolIdsAreUniqueAndNotBlank() {
        Set<String> ids = new HashSet<>();
        for (RolePool pool : RolePoolRegistry.all()) {
            assertFalse(pool.id().isBlank(), "池子 id 不能为空");
            assertTrue(ids.add(pool.id()), "池子 id 重复：" + pool.id());
            assertFalse(pool.fallbackName().isBlank(), "池子展示名不能为空：" + pool.id());
        }
        assertEquals(ids.size(), RolePoolRegistry.all().size());
    }

    @Test
    void everyPoolKeepsItsRoleCount() {
        // 新宿决战的杀手、警长必须一起进入两个主题池，常驻和东方不受影响。
        assertEquals(83, pool("resident").rolePaths().size());
        assertEquals(81, pool("blast_carnival").rolePaths().size());
        assertEquals(41, pool("touhou_night").rolePaths().size());
        assertEquals(88, pool("dark_hours").rolePaths().size());
        for (String id : List.of("blast_carnival", "dark_hours")) {
            assertTrue(pool(id).rolePaths().containsAll(List.of("dragon_boy", "evil_dragon", "sukuna", "gojo")));
        }
        assertTrue(pool("touhou").rolePaths().size() > pool("touhou_night").rolePaths().size());
    }

    @Test
    void residentPoolMustIncludeSheriffFactionRoles() {
        assertTrue(pool("resident").rolePaths().contains("sheriff"));
        assertTrue(pool("resident").rolePaths().contains("guard"));
    }

    @Test
    void noDuplicateOrBlankRolePathsInsideAPool() {
        for (RolePool pool : RolePoolRegistry.all()) {
            Set<String> seen = new HashSet<>();
            for (String path : pool.rolePaths()) {
                assertFalse(path.isBlank(), pool.id() + " 里有空职业 path");
                assertTrue(seen.add(path), pool.id() + " 里职业 path 重复：" + path);
            }
        }
    }

    @Test
    void onlyTheAllRolesPoolIsEmptyAndEveryPoolUsesAllModifiers() {
        for (RolePool pool : RolePoolRegistry.all()) {
            assertEquals(pool.id().equals("all_roles"), pool.allRoles(),
                    pool.id() + " 的 allRoles 判定不符预期");
            assertTrue(pool.allModifiers(), pool.id() + " 目前应使用全部修饰符");
        }
    }

    @Test
    void touhouPoolContainsEverythingFromTouhouNight() {
        List<String> night = pool("touhou_night").rolePaths();
        List<String> touhou = new ArrayList<>(pool("touhou").rolePaths());
        assertTrue(touhou.containsAll(night), "东方池应包含东方之夜的全部职业");
    }

    @Test
    void voteResultIdRoundTripsAndIgnoresForeignIds() {
        assertEquals("blast_carnival", RolePool.idOfResult(pool("blast_carnival").voteResultId()));
        assertEquals("role_pool:resident", pool("resident").voteResultId());
        assertNull(RolePool.idOfResult("mode:murder"));
        assertNull(RolePool.idOfResult("role_pool:"));
        assertNull(RolePool.idOfResult(null));
    }

    @Test
    void nameKeyFollowsTheTranslationConvention() {
        assertEquals("gui.sre.role_pool.name.dark_hours", pool("dark_hours").nameKey());
    }

    @Test
    void basePoolIsResidentAndNeverVotedOn() {
        assertEquals("resident", RolePoolRegistry.BASE_POOL_ID);
        assertEquals(pool("resident"), RolePoolRegistry.basePool());
        for (RolePool votable : RolePoolRegistry.votablePools()) {
            assertFalse(RolePoolRegistry.BASE_POOL_ID.equals(votable.id()),
                    "基础池固定生效，不该出现在投票候选里");
        }
        // 基础池只是不参与投票，仍然存在于全部池子里（管理员 / 展示要用）
        assertTrue(RolePoolRegistry.all().contains(RolePoolRegistry.basePool()));
    }

    @Test
    void withBasePoolPutsBaseFirstWithoutDuplicates() {
        RolePool base = RolePoolRegistry.basePool();
        RolePool dark = pool("dark_hours");
        RolePool touhou = pool("touhou");

        // 基础池在前，其余保持传入顺序
        assertEquals(List.of(base, dark, touhou), RolePoolRegistry.withBasePool(List.of(dark, touhou)));
        // 传入里已经有基础池时不重复
        assertEquals(List.of(base, dark), RolePoolRegistry.withBasePool(List.of(base, dark)));
        // 空结果也只留基础池
        assertEquals(List.of(base), RolePoolRegistry.withBasePool(List.of()));
        assertEquals(List.of(base), RolePoolRegistry.withBasePool(null));
    }

    @Test
    void registryLooksUpEveryPoolByIdAndResultId() {
        for (RolePool expected : RolePoolRegistry.all()) {
            assertEquals(expected, RolePoolRegistry.byId(expected.id()));
            assertEquals(expected.id(), RolePoolRegistry.byResultId(expected.voteResultId()).id());
        }
        assertNull(RolePoolRegistry.byId("nope"));
        assertNull(RolePoolRegistry.byResultId("pool:resident"));
    }

    @Test
    void customRoleIdsMatchRegisteredPathsAcrossPatches() {
        var base = RolePoolLoader.applyPatch("""
                {"id":"demo","roles":["customrole:ticket_agent","ticket_agent","old_role"]}
                """, RolePoolLoader.loadFromClasspath());
        var snapshot = RolePoolLoader.applyPatch("""
                {"id":"demo","addRoles":["customrole:new_role"],"removeRoles":["customrole:old_role"]}
                """, base);
        assertEquals(List.of("ticket_agent", "new_role"), snapshot.pools().stream()
                .filter(p -> p.id().equals("demo")).findFirst().orElseThrow().rolePaths());
    }

    @Test
    void jsonPatchCanModifyAddAndRemovePools() {
        String patch = """
                {"pools":[
                  {"id":"resident","name":"测试常驻池","removeRoles":["sheriff"],"addRoles":["custom_role"]},
                  {"id":"extra_pool","name":"额外池","order":5,"roles":["telegrapher"]},
                  {"id":"dark_hours","enabled":false}
                ]}
                """;
        RolePoolLoader.Snapshot snapshot = RolePoolLoader.applyPatch(patch, RolePoolLoader.loadFromClasspath());
        RolePool resident = snapshot.pools().stream().filter(p -> p.id().equals("resident")).findFirst().orElseThrow();
        assertEquals("测试常驻池", resident.fallbackName());
        assertFalse(resident.rolePaths().contains("sheriff"));
        assertTrue(resident.rolePaths().contains("custom_role"));
        // 常驻池原始 83，补丁移除 sheriff(-1) 并加入 custom_role(+1)
        assertEquals(83, resident.rolePaths().size());
        assertNull(snapshot.pools().stream().filter(p -> p.id().equals("dark_hours")).findFirst().orElse(null));
        RolePool extra = snapshot.pools().stream().filter(p -> p.id().equals("extra_pool")).findFirst().orElseThrow();
        assertEquals(5, snapshot.orders().get("extra_pool"));
        assertEquals(List.of("telegrapher"), extra.rolePaths());
    }
}
