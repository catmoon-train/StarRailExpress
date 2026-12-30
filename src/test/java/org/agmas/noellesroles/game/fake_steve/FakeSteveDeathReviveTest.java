package org.agmas.noellesroles.game.fake_steve;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class FakeSteveDeathReviveTest {
    @Test
    void deathReviveUsesRoundDelayAndConfiguredChanceThreshold() {
        assertTrue(FakeSteveRules.DEATH_REVIVE_DELAY_TICKS > 0);
        int chance = FakeSteveRules.DEATH_REVIVE_CHANCE_PERCENT;
        assertTrue(chance >= 0 && chance <= 100);
        for (int roll = 0; roll < 100; roll++) {
            assertEquals(roll < chance, FakeSteveRules.shouldReviveAfterDeath(roll), "复活判定点数：" + roll);
        }
        assertFalse(FakeSteveRules.shouldReviveAfterDeath(-1));
        assertFalse(FakeSteveRules.shouldReviveAfterDeath(100));
    }

    @Test
    void onlyFinalDeathsAreQueuedAndRevivalRequiresValidOwnRoom() throws Exception {
        String source = director();
        assertTrue(source.contains("OnPlayerDeathWithKiller.FINAL_EVENT.register"));
        assertFalse(source.contains("OnPlayerDeath.EVENT.register"));
        assertTrue(source.contains("player.isSpectator() && !GameUtils.isPlayerAliveAndSurvival(player)"));
        assertTrue(source.contains("session.deathReviveAttempted.add(player.getUUID())"));
        String revive = source.substring(source.indexOf("private static void tryReviveDeadPlayer("),
                source.indexOf("private static void clearPlayerBodies("));
        assertTrue(revive.contains("!isReallyDead(player)"));
        assertTrue(revive.contains("session(level) != session"));
        assertTrue(revive.contains("!canGenerate(level) || !isRoundAcceptingCommands(level)"));
        assertTrue(revive.contains("GameUtils.getPlayerRoomSpawnPos(player) == null"));
        assertTrue(revive.indexOf("GameUtils.getPlayerRoomSpawnPos(player) == null")
                < revive.indexOf("GameUtils.revivePlayerToItsRoom(player)"));
        assertTrue(revive.contains("clearPlayerBodies(level, player)"));
        assertTrue(revive.contains("replace(player, ReplacementCause.DEATH_REVIVE)"));
        assertTrue(revive.indexOf("GameUtils.revivePlayerToItsRoom(player)")
                < revive.indexOf("replace(player, ReplacementCause.DEATH_REVIVE)"));
        assertTrue(revive.indexOf("clearPlayerBodies(level, player)")
                < revive.indexOf("replace(player, ReplacementCause.DEATH_REVIVE)"));
        assertTrue(revive.indexOf("replace(player, ReplacementCause.DEATH_REVIVE)")
                < revive.indexOf("SRENetworkMessageUtils.sendActionbar"));
        assertTrue(source.contains("player.getUUID().equals(body.getPlayerUuid())"));
        assertTrue(source.contains("bodies.forEach(PlayerBodyEntity::discard)"));
    }

    @Test
    void deathTimersAreRoundLocalAndCannotRunAfterResetOrGameEnd() throws Exception {
        String source = director();
        String tick = source.substring(source.indexOf("private static void tickDeathRevives("),
                source.indexOf("private static void tryReviveDeadPlayer(")).replaceAll("\\s+", " ");
        assertTrue(tick.contains("session(level) != session"));
        assertTrue(tick.contains("session.pendingDeathRevives.clear()"));
        assertTrue(tick.contains("player == null || player.serverLevel() != level || !isReallyDead(player)"));
        assertTrue(source.contains("GameUtils.getTicksFromGameStart(level) + FakeSteveRules.DEATH_REVIVE_DELAY_TICKS"));
        assertTrue(tick.contains("long now = GameUtils.getTicksFromGameStart(level);"));
        assertTrue(tick.contains("long due = session.pendingDeathRevives.get(id);"));
        int wait = tick.indexOf("if (now < due) { continue; }");
        int remove = tick.lastIndexOf("session.pendingDeathRevives.remove(id)");
        int revive = tick.indexOf("tryReviveDeadPlayer(level, session, player)");
        assertTrue(wait >= 0 && wait < remove && remove < revive, "未到期时保留任务，到期后先移除再尝试复活");
        assertTrue(source.contains("OnGameEnd.EVENT.register((level, game) -> clear(level))"));
        assertTrue(source.contains("previous.pendingDeathRevives.clear()"));
        assertTrue(source.contains("removed.pendingDeathRevives.clear()"));
        String end = source.substring(source.indexOf("public static void onEventRoundEnd("),
                source.indexOf("private static Session resetSession("));
        assertTrue(end.contains("resetSession(level)"));
    }

    private static String director() throws Exception {
        return Files.readString(Path.of(
                "src/main/java/org/agmas/noellesroles/game/fake_steve/FakeSteveDirector.java"));
    }
}
