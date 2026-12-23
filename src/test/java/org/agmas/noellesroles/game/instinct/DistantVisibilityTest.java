package org.agmas.noellesroles.game.instinct;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** 无游戏环境时检查两条位置通道的过滤入口，防止只修客户端而仍向观察者发送坐标。 */
class DistantVisibilityTest {
    private static final Path ROOT = Path.of("src/main/java/org/agmas/noellesroles");
    private static final Path RANGE = ROOT.resolve("game/instinct");

    @Test
    void bothChannelsRejectHiddenTargetsBeforeBuildingEntries() throws IOException {
        String sync = Files.readString(RANGE.resolve("DistantInstinctSync.java"));
        int gate = sync.indexOf("if (!InstinctAccess.isTarget(game, target)) continue;");
        assertTrue(gate >= 0 && gate < sync.indexOf("new InstinctPositions.Entry("));
        String access = Files.readString(RANGE.resolve("InstinctAccess.java"));
        String target = access.substring(access.indexOf("static boolean isTarget("), access.indexOf("static boolean canSee("));
        assertTrue(target.contains("!hiddenFromRange(game, target)"));
        String hidden = access.substring(access.indexOf("static boolean hiddenFromRange("), access.indexOf("static boolean hiddenFromViewer("));
        for (String rule : new String[]{"target.isInvisible()", "MobEffects.INVISIBILITY", "GHOST_LOOSE_END",
                "ModEffects.GHOST_STATE", "isGhostState()", "ModEffects.INSTINCT_CONCEAL"}) {
            assertTrue(hidden.contains(rule), rule);
        }
        assertTrue(access.contains("getToggledOnBeSeenInstinctType().getTrueInstinct("));
        assertTrue(access.contains("DaywalkerRoleData.XRAY_RANGE"));
    }

    @Test
    void trackedPlayersCannotReuseOldRemoteSamples() throws IOException {
        for (Path path : new Path[]{ROOT.resolve("client/DistantInstinctClient.java"), RANGE.resolve("ExtendedSightClient.java")}) {
            String client = Files.readString(path);
            assertTrue(client.contains("ClientEntityEvents.ENTITY_LOAD.register"));
            assertTrue(client.contains("distant.remove(entity.getUUID())"));
            assertTrue(client.contains("world.getEntities().get(entry.id()) != null"));
            String draw = client.substring(client.indexOf(" draw(WorldRenderContext"));
            assertTrue(draw.contains("InstinctAccess.hiddenFromRange("));
            assertTrue(draw.contains("isInvisibleTo(client.player)"));
        }
    }
}
