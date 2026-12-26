package org.agmas.noellesroles.role_data.innocence;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 灵魂离体回归后「飞行必须被清掉」的包序约束。
 *
 * <p>
 * 客户端在灵魂态期间每 tick 都把 {@code mayfly} / {@code flying} 强行置 true（见
 * {@code SpiritWalkerPhysicsMixin}），依据的是客户端自己同步到的 {@code soulOut}。
 * 因此回归本体时「{@code soulOut=false} 的同步包」必须排在「恢复后的 abilities 包」之前，
 * 否则两个包落在不同客户端 tick 时，客户端会在收到 {@code flying=false} 之后又把飞行打开，
 * 并且此后没有任何东西会清掉它 —— 表现就是回到本体后依然能飞。
 * </p>
 */
class SpiritWalkerFlightRestoreTest {

    private static final Path DATA = Path.of(
            "src/main/java/org/agmas/noellesroles/role_data/innocence/SpiritWalkerRoleData.java");
    private static final Path COMPONENT = Path.of(
            "src/main/java/io/wifi/starrailexpress/cca/SRERoleDataPlayerComponent.java");

    @Test
    void returnToBodySyncsSoulStateBeforeRestoringAbilities() throws Exception {
        String body = methodBody(Files.readString(DATA), "public boolean returnToBody(",
                "public void onBodyDeath(");
        int syncIndex = body.indexOf("sync();");
        int restoreIndex = body.indexOf("restoreAbilities(serverPlayer);");
        assertTrue(syncIndex >= 0, "returnToBody 缺少 soulOut 同步");
        assertTrue(restoreIndex >= 0, "returnToBody 缺少 abilities 恢复");
        assertTrue(syncIndex < restoreIndex, "returnToBody 必须先同步 soulOut=false 再发 abilities 恢复包");
    }

    @Test
    void cleanupSyncsSoulStateBeforeRestoringAbilities() throws Exception {
        String body = methodBody(Files.readString(DATA),
                "public void cleanup(ServerPlayer serverPlayer, boolean syncNow)", "@Override");
        int syncIndex = body.indexOf("sync();");
        int restoreIndex = body.indexOf("restoreAbilities(serverPlayer);");
        assertTrue(syncIndex >= 0, "cleanup 缺少 soulOut 同步");
        assertTrue(restoreIndex >= 0, "cleanup 缺少 abilities 恢复");
        assertTrue(syncIndex < restoreIndex, "cleanup 必须先同步 soulOut=false 再发 abilities 恢复包");
    }

    @Test
    void restoredAbilitiesAreResentForAShortSelfHealingWindow() throws Exception {
        String source = Files.readString(DATA);
        assertTrue(source.contains("private static final int POST_RETURN_RESYNC_TICKS = 5;"),
                "缺少回归后的 abilities 重发窗口常驻量");
        assertTrue(source.contains("resyncRestoredAbilities(serverPlayer);"),
                "serverTick 没有在非灵魂态时补发恢复后的 abilities");
        assertTrue(source.contains("if (!unchanged) {"),
                "重发窗口必须能被别的系统改动 abilities 时立即让出控制权");
        assertTrue(source.contains("postReturnResyncTicks = 0;"),
                "开始新的离体或退出重发窗口时必须清掉剩余的补发次数");
    }

    @Test
    void componentClearSyncsDiscardBeforeRoleDataClear() throws Exception {
        String body = methodBody(Files.readString(COMPONENT), "public void clear() {",
                "public void syncTo(");
        int syncIndex = body.indexOf("sync();");
        int clearIndex = body.indexOf("roleData.clear();");
        assertTrue(syncIndex >= 0 && clearIndex >= 0, "clear() 缺少丢弃同步或数据清理");
        assertTrue(syncIndex < clearIndex,
                "clear() 必须先发「请丢弃」同步包，再调用 roleData.clear()（内部可能补发 abilities 包）");
    }

    /** 截取从 {@code startMarker} 开始、到 {@code endMarker} 之前的方法正文。 */
    private static String methodBody(String source, String startMarker, String endMarker) {
        int start = source.indexOf(startMarker);
        assertTrue(start >= 0, "找不到方法入口：" + startMarker);
        int end = source.indexOf(endMarker, start + startMarker.length());
        assertTrue(end > start, "找不到方法结束标记：" + endMarker);
        return source.substring(start, end);
    }
}
