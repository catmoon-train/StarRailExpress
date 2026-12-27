package org.agmas.noellesroles.role_data.neutral;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 幻灵飞行限制：不可跳跃地图禁止飞行，可跳跃地图中离地最高 4 格。
 */
class PhantomSpiritFlightTest {

    private static final Path DATA = Path.of(
            "src/main/java/org/agmas/noellesroles/role_data/neutral/PhantomSpiritRoleData.java");

    @Test
    void flightHeightIsCappedAtFourBlocks() throws Exception {
        String source = Files.readString(DATA);
        assertTrue(source.contains("public static final double MAX_FLIGHT_HEIGHT = 4.0;"),
                "缺少离地 4 格的飞行高度上限常量");
        assertTrue(source.contains("double maxY = groundY + MAX_FLIGHT_HEIGHT;"),
                "悬浮逻辑没有按地面高度计算飞行上限");
        assertTrue(source.contains("if (rising && y > maxY) {"), "升空越界时没有截停并转为沉回");
    }

    @Test
    void flightIsBlockedOnNonJumpableMaps() throws Exception {
        String source = Files.readString(DATA);
        assertTrue(source.contains("gameWorld.isJumpAvailable()"), "必须使用地图可跳跃标记判断是否允许飞行");
        assertTrue(source.contains("private static boolean isFlightAllowed(Player target)"),
                "缺少统一的飞行许可判断");
        assertTrue(source.contains("|| !isFlightAllowed(target))"),
                "悬浮逻辑没有按地图是否可跳跃拦截飞行");
    }

    @Test
    void worldLiftIsNotPulledBackToHoverHeight() throws Exception {
        String source = Files.readString(DATA);
        assertTrue(source.contains("private static boolean isWorldLifted(Player target)"),
                "缺少世界侧抬升（水电梯/水流/浮空）的统一判断");
        assertTrue(source.contains("target.isInWaterOrBubble()"),
                "水电梯气泡柱必须算作世界侧抬升，否则会被拉回离地 1.2 格");
        assertTrue(source.contains("if (isWorldLifted(target)) {"),
                "悬停逻辑必须在水电梯等抬升场景里整体让位给原版物理");
    }
}
