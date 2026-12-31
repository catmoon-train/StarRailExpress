package org.agmas.noellesroles.role_data.innocence;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 建筑师客户端墙「到点必须能清掉」的回归约束。
 *
 * <p>
 * 墙不是真实方块，而是客户端画上去的假砖块/蜘蛛网，靠每 tick 的
 * {@code restoreIfNeeded} 顶住玩家破坏。也就是说：只要一条墙记录还留在
 * {@code ClientWallManager.activeWalls} 里，它就会被一直画回来。
 * </p>
 *
 * <p>
 * 以前出问题的地方有三处，都会让记录活得比持续时间更久：
 * </p>
 * <ul>
 *   <li>{@code ClientWallManager.tick()} 被挂在 {@code SREClient.gameComponent != null} 之后，
 *       gameComponent 未同步 / 已清空时整段跳过，倒计时被冻结；</li>
 *   <li>断线时不清理 {@code activeWalls}，旧坐标带进下一个世界后被重新画成砖块；</li>
 *   <li>服务端 {@code BuilderRoleData.init()} 只清 {@code builtWalls}，既不通知客户端拆墙，
 *       也不把位置从 {@code BuilderWallPositions} 摘掉，留下看不见但挡弹射物的墙。</li>
 * </ul>
 */
class BuilderWallLifecycleTest {

    private static final Path CLIENT_MANAGER = Path.of(
            "src/main/java/org/agmas/noellesroles/client/ClientWallManager.java");
    private static final Path CLIENT_INIT = Path.of(
            "src/main/java/org/agmas/noellesroles/client/NoellesrolesClient.java");
    private static final Path ROLE_DATA = Path.of(
            "src/main/java/org/agmas/noellesroles/role_data/innocence/BuilderRoleData.java");
    private static final Path POSITIONS = Path.of(
            "src/main/java/org/agmas/noellesroles/game/roles/innocence/builder/BuilderWallPositions.java");

    @Test
    void wallExpiryUsesWorldTimeDeadline() throws Exception {
        String source = Files.readString(CLIENT_MANAGER);
        assertTrue(source.contains("level.getGameTime() + Math.max(0, durationTicks)"),
                "墙必须记录世界时间截止点，不能只靠逐 tick 自减的计数器");
        assertTrue(source.contains("currentLevel.getGameTime() >= this.expiresAtGameTime"),
                "到期判定必须按世界时间比较");
        assertFalse(source.contains("remainingTicks--"),
                "不能再用逐 tick 自减的计数器：被跳过的 tick 会让墙永远不到期");
    }

    @Test
    void wallIsDroppedWhenClientChangesLevel() throws Exception {
        String source = Files.readString(CLIENT_MANAGER);
        assertTrue(source.contains("if (wall.level != level) {"),
                "换世界/换维度后必须丢弃旧世界的墙记录，否则旧坐标会在新世界被重新画成砖块");
    }

    @Test
    void wallTickRunsEvenWithoutGameComponent() throws Exception {
        String source = Files.readString(CLIENT_INIT);
        int register = source.indexOf("ClientTickEvents.END_WORLD_TICK.register((level) -> {");
        assertTrue(register >= 0, "找不到客户端世界 tick 注册");
        int tick = source.indexOf("ClientWallManager.tick();", register);
        int guard = source.indexOf("if (SREClient.gameComponent == null)", register);
        assertTrue(tick >= 0 && guard >= 0, "END_WORLD_TICK 里缺少墙 tick 或 gameComponent 守卫");
        assertTrue(tick < guard,
                "ClientWallManager.tick() 必须排在 gameComponent 守卫之前，否则墙的到期会被整段跳过");
    }

    @Test
    void disconnectClearsClientWalls() throws Exception {
        String source = Files.readString(CLIENT_INIT);
        int disconnect = source.indexOf("ClientPlayConnectionEvents.DISCONNECT.register(");
        int clear = source.indexOf("ClientWallManager::clearAll");
        assertTrue(disconnect >= 0 && clear >= 0, "断线时必须清理客户端墙记录");
        assertTrue(source.contains("client.execute(ClientWallManager::clearAll)"),
                "断线清理要切回客户端主线程执行");
    }

    @Test
    void serverInitReleasesWallPositionsAndNotifiesClients() throws Exception {
        String source = Files.readString(ROLE_DATA);
        String body = methodBody(source, "public void init() {", "public void clear() {");
        assertTrue(body.contains("clearAllWalls();"),
                "init() 必须走 clearAllWalls()：摘掉 BuilderWallPositions 里的位置并通知客户端拆墙");
        assertFalse(body.contains("this.builtWalls.clear();"),
                "init() 不能只 builtWalls.clear()，那样墙位置会永久留在全局表里");
    }

    @Test
    void wallPositionsAreRefCounted() throws Exception {
        String source = Files.readString(POSITIONS);
        assertTrue(source.contains("activePositions.merge(pos, 1, Integer::sum)"),
                "墙位置必须按引用计数登记，重叠的墙才能各清各的");
        assertTrue(source.contains("count <= 1 ? null : count - 1"),
                "释放墙位置必须按引用计数递减，不能直接 removeAll 把别的墙的位置也删掉");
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
