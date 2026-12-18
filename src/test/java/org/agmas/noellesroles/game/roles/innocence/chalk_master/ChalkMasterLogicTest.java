package org.agmas.noellesroles.game.roles.innocence.chalk_master;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import org.agmas.noellesroles.role_data.innocence.ChalkMasterRoleData;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ChalkMasterLogicTest {

    @Test
    void colorUnlockIsUniqueAndCoversAllEightColors() {
        ChalkMasterRoleData data = new ChalkMasterRoleData(new RoleDataContext(null, null, null, null));
        assertEquals(1, data.unlockedCount());
        assertTrue(data.hasColor(ChalkColor.WHITE));
        assertEquals(ChalkColor.WHITE, data.getSelectedColor());
        assertFalse(data.isAllUnlocked());

        Set<ChalkColor> seen = EnumSet.of(ChalkColor.WHITE);
        Random rng = new Random(42L);
        for (int i = 0; i < 7; i++) {
            ChalkColor unlocked = data.unlockRandomNewColor(rng::nextInt);
            assertNotNull(unlocked);
            assertTrue(seen.add(unlocked), "解锁颜色重复: " + unlocked);
            assertEquals(unlocked, data.getSelectedColor());
        }

        assertEquals(8, seen.size());
        assertTrue(seen.contains(ChalkColor.BLACK));
        assertTrue(data.isAllUnlocked());
        assertNull(data.unlockRandomNewColor(rng::nextInt));

        // 验证循环切换全部 8 种已解锁颜色
        ChalkColor first = data.getSelectedColor();
        Set<ChalkColor> cycled = EnumSet.noneOf(ChalkColor.class);
        for (int i = 0; i < 8; i++) {
            cycled.add(data.cycleNextUnlockedColor());
        }
        assertEquals(8, cycled.size());
        assertEquals(first, data.getSelectedColor());
    }

    @Test
    void chalkTypesMatchSpecification() {
        assertEquals(50, ChalkType.NORMAL.price());
        assertEquals(130, ChalkType.NORMAL.maxDurability());
        assertEquals(120 * 20, ChalkType.NORMAL.durationTicks());
        assertNull(ChalkType.NORMAL.requiredColor());
        assertTrue(ChalkType.NORMAL.canDrawOnEntity());
        assertFalse(ChalkType.NORMAL.isSpecialGlowing());

        assertEquals(150, ChalkType.FORBID.price());
        assertEquals(20, ChalkType.FORBID.maxDurability());
        assertEquals(70, ChalkType.FORBID.durationTicks());
        assertEquals(ChalkColor.RED, ChalkType.FORBID.requiredColor());
        assertTrue(ChalkType.FORBID.isSpecialGlowing());

        assertEquals(125, ChalkType.SPEED.price());
        assertEquals(25, ChalkType.SPEED.maxDurability());
        assertEquals(45 * 20, ChalkType.SPEED.durationTicks());
        assertEquals(ChalkColor.BLUE, ChalkType.SPEED.requiredColor());
        assertTrue(ChalkType.SPEED.isSpecialGlowing());

        assertEquals(125, ChalkType.DARKNESS.price());
        assertEquals(25, ChalkType.DARKNESS.maxDurability());
        assertEquals(45 * 20, ChalkType.DARKNESS.durationTicks());
        assertEquals(ChalkColor.PURPLE, ChalkType.DARKNESS.requiredColor());
        assertTrue(ChalkType.DARKNESS.isSpecialGlowing());

        assertEquals(125, ChalkType.NIGHT_VISION.price());
        assertEquals(25, ChalkType.NIGHT_VISION.maxDurability());
        assertEquals(45 * 20, ChalkType.NIGHT_VISION.durationTicks());
        assertEquals(ChalkColor.GREEN, ChalkType.NIGHT_VISION.requiredColor());
        assertTrue(ChalkType.NIGHT_VISION.isSpecialGlowing());

        assertEquals(140, ChalkType.DASH.price());
        assertEquals(10, ChalkType.DASH.maxDurability());
        assertEquals(25 * 20, ChalkType.DASH.durationTicks());
        assertEquals(ChalkColor.BLACK, ChalkType.DASH.requiredColor());
        assertTrue(ChalkType.DASH.isSpecialGlowing());
    }

    @Test
    void forbidSlideAndEntityTransformPhysics() {
        // 外部试图直接穿过原点处的禁止粉笔点：应被挡在推回半径外侧
        ChalkPhysics.XZPos blocked = ChalkPhysics.resolveForbidSlide(
                -1.0, 0.0, 0.2, 0.05,
                0.0, 0.0,
                ChalkPhysics.FORBID_CLIENT_BLOCK_RADIUS,
                ChalkPhysics.FORBID_CLIENT_PUSH_RADIUS);
        assertNotNull(blocked);
        double distFromMark = Math.hypot(blocked.x(), blocked.z());
        assertEquals(ChalkPhysics.FORBID_CLIENT_PUSH_RADIUS, distFromMark, 1.0E-5);

        // 已经在禁区内且向外走出时不应阻挡
        ChalkPhysics.XZPos escape = ChalkPhysics.resolveForbidSlide(
                0.1, 0.0, 0.3, 0.0,
                0.0, 0.0,
                ChalkPhysics.FORBID_CLIENT_BLOCK_RADIUS,
                ChalkPhysics.FORBID_CLIENT_PUSH_RADIUS);
        assertNull(escape);

        // 实体局部坐标往返变换一致性
        float yaw = 73.5F;
        ChalkPhysics.Vec3f local = ChalkPhysics.worldToEntityLocalOffset(12.3, 65.4, -4.2, 12.0, 64.0, -4.5, yaw);
        ChalkPhysics.Vec3f restored = ChalkPhysics.entityLocalToWorldDelta(local.x(), local.y(), local.z(), yaw);
        assertEquals(0.3F, restored.x(), 1.0E-4F);
        assertEquals(1.4F, restored.y(), 1.0E-4F);
        assertEquals(0.3F, restored.z(), 1.0E-4F);

        // 射线瞄准检测
        double missDist = ChalkPhysics.rayDistanceToPoint(0, 1, 0, 1, 0, 0, 6.0, 2.0, 2.0, 0.0);
        assertEquals(1.0D, missDist, 1.0E-5D);
        double hitDist = ChalkPhysics.rayDistanceToPoint(0, 1, 0, 1, 0, 0, 6.0, 2.5, 1.1, 0.0);
        assertTrue(hitDist <= ChalkPhysics.AIM_HIT_RADIUS);

        // 地面朝向判定（特殊粉笔只能画在地上）
        assertTrue(ChalkPhysics.isGroundNormal(0.0F, 1.0F, 0.0F));
        assertFalse(ChalkPhysics.isGroundNormal(1.0F, 0.0F, 0.0F));
        assertFalse(ChalkPhysics.isGroundNormal(0.0F, -1.0F, 0.0F));

        // 连笔线段最近点与整条线阻挡判定
        ChalkPhysics.XZPos closest = ChalkPhysics.closestPointOnSegment2D(-1.0, 0.0, 1.0, 0.0, 0.25, 0.3);
        assertEquals(0.25, closest.x(), 1.0E-5);
        assertEquals(0.0, closest.z(), 1.0E-5);
        ChalkPhysics.XZPos segAnchor = ChalkPhysics.closestPointOnSegment2D(-1.0, 0.0, 1.0, 0.0, 0.0, 0.1);
        ChalkPhysics.XZPos lineBlocked = ChalkPhysics.resolveForbidSlide(
                0.0, -0.8, 0.0, 0.1,
                segAnchor.x(), segAnchor.z(),
                ChalkPhysics.FORBID_CLIENT_BLOCK_RADIUS,
                ChalkPhysics.FORBID_CLIENT_PUSH_RADIUS);
        assertNotNull(lineBlocked);
        assertEquals(ChalkPhysics.FORBID_CLIENT_PUSH_RADIUS, Math.abs(lineBlocked.z()), 1.0E-5);
    }

    @Test
    void effectTriggerRequiresActuallySteppingOnTheMark() {
        // 站在痕迹这一层（脚底与痕迹齐平）才算踩中
        assertTrue(ChalkPhysics.standsOnMark(64.0D, 64.0D));
        assertTrue(ChalkPhysics.standsOnMark(64.2D, 64.0D));
        // 站到上一层地板（痕迹在脚底下方 1 格）不该白拿药水效果
        assertFalse(ChalkPhysics.standsOnMark(65.0D, 64.0D));
        assertFalse(ChalkPhysics.standsOnMark(64.5D, 64.0D));
        assertFalse(ChalkPhysics.standsOnMark(63.0D, 64.0D));

        // 禁止粉笔的滑动屏障口径不变：身体与痕迹有交叠就算撞到红线（含上下层）
        assertTrue(ChalkPhysics.verticalOverlapsMark(65.0D, 66.8D, 64.0D));

        // 触发半径不能大于「玩家碰撞箱半宽 0.3 + 痕迹渲染半径 0.105」，否则站在痕迹旁边也算踩中
        assertTrue(ChalkPhysics.EFFECT_TRIGGER_RADIUS <= 0.45F);
        assertTrue(ChalkPhysics.EFFECT_TRIGGER_RADIUS > 0.3F);
    }
}
