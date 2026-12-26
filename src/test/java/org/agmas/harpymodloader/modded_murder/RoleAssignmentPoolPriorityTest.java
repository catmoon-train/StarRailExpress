package org.agmas.harpymodloader.modded_murder;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.SRERole;
import net.minecraft.resources.ResourceLocation;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.WeightedUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 地图 {@code forcedRoles} 与自定义卡（指定角色卡）请求的优先级回归测试。
 *
 * <p>地图强制职业优先级最高：池内还有可用名额时必须先抽它，任何卡请求都不能把它顶掉，
 * 也不能因为卡的职业本期没刷出（剩余数量 0）就把强制职业洗掉。
 */
class RoleAssignmentPoolPriorityTest {

    @AfterEach
    void cleanup() {
        Harpymodloader.MAP_FORCED_ROLES.clear();
    }

    private static NormalRole makeRole(String path) {
        return new NormalRole(ResourceLocation.fromNamespaceAndPath("test", path), 0xFFFFFF, true, false,
                SRERole.MoodType.REAL, 200, false);
    }

    private static RoleAssignmentPool pool(Map<SRERole, Float> weights, Map<ResourceLocation, Integer> counts) {
        return new RoleAssignmentPool("Neutrals", new WeightedUtil<>(new HashMap<>(weights)),
                new HashMap<>(counts), false);
    }

    @SuppressWarnings("unchecked")
    private static Map<ResourceLocation, Integer> cardRequests(RoleAssignmentPool pool) throws Exception {
        var field = RoleAssignmentPool.class.getDeclaredField("cardRequests");
        field.setAccessible(true);
        return (Map<ResourceLocation, Integer>) field.get(pool);
    }

    @Test
    void mapForcedRoleIsNotReplacedByCardRequest() throws Exception {
        NormalRole eagle = makeRole("eagle_forced");
        NormalRole card = makeRole("card_target");
        Harpymodloader.MAP_FORCED_ROLES.add(eagle.identifier());
        var pool = pool(Map.of(eagle, 1f, card, 1f),
                Map.of(eagle.identifier(), 1, card.identifier(), 1));
        var requests = cardRequests(pool);
        requests.put(card.identifier(), 1);

        assertEquals(List.of(eagle), pool.selectRoles(1), "地图强制职业必须先于自定义卡被抽出");
        assertEquals(1, requests.get(card.identifier()), "强制职业占用的那次选角不该消耗卡请求");
        assertEquals(List.of(card), pool.selectRoles(1), "强制职业兑现后卡请求照常兑现");
        assertEquals(0, requests.get(card.identifier()));
    }

    @Test
    void mapForcedRoleSurvivesCardTargetWithoutRemainingCount() throws Exception {
        NormalRole eagle = makeRole("eagle_forced");
        NormalRole exhausted = makeRole("card_target_exhausted");
        Harpymodloader.MAP_FORCED_ROLES.add(eagle.identifier());
        // 卡的职业在池权重表里但剩余数量为 0（本期没刷出）：旧实现会把强制职业直接洗成 null。
        var pool = pool(Map.of(eagle, 1f, exhausted, 1f),
                Map.of(eagle.identifier(), 1, exhausted.identifier(), 0));
        cardRequests(pool).put(exhausted.identifier(), 1);

        assertEquals(List.of(eagle), pool.selectRoles(1));
    }

    @Test
    void mapForcedRoleStillWinsWhenAnAvailableCardRequestExistsToo() throws Exception {
        NormalRole eagle = makeRole("eagle_forced");
        NormalRole exhausted = makeRole("card_target_exhausted");
        NormalRole available = makeRole("card_target_available");
        Harpymodloader.MAP_FORCED_ROLES.add(eagle.identifier());
        var pool = pool(Map.of(eagle, 1f, exhausted, 1f, available, 1f),
                Map.of(eagle.identifier(), 1, exhausted.identifier(), 0, available.identifier(), 1));
        var requests = cardRequests(pool);
        requests.put(exhausted.identifier(), 1);
        requests.put(available.identifier(), 1);

        // 先兑现强制职业，其次是可用的卡请求（不可用的卡目标不占用任何名额）。
        assertEquals(eagle, pool.selectRoles(1).get(0));
        assertEquals(available, pool.selectRoles(1).get(0));
    }
}
