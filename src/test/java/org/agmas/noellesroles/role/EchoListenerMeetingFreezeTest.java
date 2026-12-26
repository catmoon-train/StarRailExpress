package org.agmas.noellesroles.role;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 循声者自动复活与会议（时间冻结）的兼容回归测试。
 *
 * <p>会议冻结期间局内时钟不递增，若复活倒计时用每 tick 自减的计数器推进，
 * 循声者就会在开会期间原地复活（尸体复活倒计时停不下来）。倒计时必须挂在
 * {@code GameUtils.getTicksFromGameStart}（冻结感知时钟）上，按「结束时刻」比较。
 * 该逻辑依赖运行中的服务端，因此按项目既有做法用源码结构断言锁住关键写法。</p>
 */
class EchoListenerMeetingFreezeTest {

    private static final String ROLE_DATA_PATH = "src/main/java/org/agmas/noellesroles/role_data/neutral/EchoListenerRoleData.java";

    private static String read(String path) throws Exception {
        return Files.readString(Path.of(path));
    }

    /** 复活倒计时必须用冻结感知的局内时钟，不能用每 tick 自减的计数器。 */
    @Test
    void respawnCountdownUsesFrozenAwareClock() throws Exception {
        String source = read(ROLE_DATA_PATH);
        int start = source.indexOf("public void serverTick()");
        assertTrue(start > -1, "循声者的 serverTick 不见了");
        String body = source.substring(start);
        assertFalse(body.contains("--respawnTicks") || body.contains("respawnTicks--"),
                "复活倒计时仍在每 tick 自减，会议/时停冻结期间会照样推进");
        assertTrue(body.contains("GameUtils.getTicksFromGameStart("),
                "复活倒计时必须挂在冻结感知的局内时钟上");
        assertTrue(body.contains("now >= respawnAtTick"),
                "复活必须以「到达结束时刻」判定，这样时钟冻结期间不会触发");
    }

    /** 复活必须排在死亡判定分支内，且交给 getTicksFromGameStart 的同一份时钟判定。 */
    @Test
    void reviveHappensInsideDeadBranch() throws Exception {
        String source = read(ROLE_DATA_PATH);
        int start = source.indexOf("public void serverTick()");
        String body = source.substring(start, source.indexOf("if (++incomeTicks", start));
        int deadBranch = body.indexOf("if (!GameUtils.isPlayerAliveAndSurvival(listener))");
        assertTrue(deadBranch > -1, "缺少死亡分支");
        int revive = body.indexOf("GameUtils.revivePlayerToItsRoom(listener)");
        assertTrue(revive > deadBranch, "复活必须发生在死亡分支内");
        int clock = body.indexOf("GameUtils.getTicksFromGameStart(listener.level())");
        assertTrue(clock > deadBranch && clock < revive, "复活判定必须先取局内时钟再比较");
    }
}
