package org.agmas.noellesroles.role;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 延迟复活倒计时必须挂在冻结感知的局内时钟（{@code GameUtils#getTicksFromGameStart}）上。
 *
 * <p>会议只把 {@code SREGameTimeComponent.timeFrozen} 置位，世界 tick、{@code level.getGameTime()}
 * 和每 tick 自减的计数器照样推进，用它们计时的复活倒计时会在开会期间被烧掉：伪人 35 秒死亡复活
 * 甚至会在会上被提前消费掉而永远丢失。这里用源码结构断言锁住几处已修路径的写法。</p>
 */
class DelayedReviveClockTest {

    private static final String FAKE_STEVE = "src/main/java/org/agmas/noellesroles/game/fake_steve/FakeSteveDirector.java";
    private static final String DRAGON_BOND = "src/main/java/org/agmas/noellesroles/game/dragon/DragonBond.java";
    private static final String DRAGON_DATA = "src/main/java/org/agmas/noellesroles/game/dragon/DragonData.java";

    private static String read(String path) throws Exception {
        return Files.readString(Path.of(path));
    }

    /** 伪人：排定与到期判定都用冻结感知时钟，不能再拿世界时钟去比。 */
    @Test
    void fakeSteveDeathReviveUsesFrozenAwareClock() throws Exception {
        String source = read(FAKE_STEVE);
        int schedule = source.indexOf("session.pendingDeathRevives.put(player.getUUID(),");
        assertTrue(schedule > -1, "伪人死亡复活的排定不见了");
        String scheduleBody = source.substring(schedule, source.indexOf("});", schedule));
        assertTrue(scheduleBody.contains("GameUtils.getTicksFromGameStart(level)"), "排定必须用冻结感知时钟");
        assertFalse(scheduleBody.contains("level.getGameTime()"), "排定不能再挂世界时钟");

        int tick = source.indexOf("private static void tickDeathRevives(");
        assertTrue(tick > -1, "伪人死亡复活的推进逻辑不见了");
        String body = source.substring(tick, source.indexOf("/** 35 秒后仍真正死亡时", tick));
        assertTrue(body.contains("GameUtils.getTicksFromGameStart(level)"), "到期判定必须用冻结感知时钟");
        assertFalse(body.contains("level.getGameTime()"), "到期判定不能再挂世界时钟，否则会上到点会吞掉这次复活");
    }

    /** 恶龙：30 秒复活搭档的排定、到期判定与客户端 HUD 倒计时同一份时钟。 */
    @Test
    void dragonMateReviveUsesFrozenAwareClock() throws Exception {
        String bond = read(DRAGON_BOND);
        int schedule = bond.indexOf("d.reviveAt = GameUtils.getTicksFromGameStart(");
        assertTrue(schedule > -1, "恶龙复活搭档的排定必须用冻结感知时钟");
        int tickRevive = bond.indexOf("static void tickRevive(");
        assertTrue(tickRevive > -1, "恶龙复活搭档的判定不见了");
        String body = bond.substring(tickRevive);
        assertTrue(body.contains("long now = GameUtils.getTicksFromGameStart(boy.level())"),
                "到期判定必须用冻结感知时钟");
        assertFalse(body.contains("boy.level().getGameTime()"), "到期判定不能再挂世界时钟");

        String data = read(DRAGON_DATA);
        int seconds = data.indexOf("public int reviveSeconds()");
        assertTrue(seconds > -1, "恶龙复活 HUD 倒计时不见了");
        String secondsBody = data.substring(seconds, data.indexOf("\n", seconds));
        assertTrue(secondsBody.contains("GameUtils.getTicksFromGameStart(player.level())"),
                "客户端 HUD 倒计时必须读同一份冻结感知时钟，否则显示与结算会脱节");
    }
}
