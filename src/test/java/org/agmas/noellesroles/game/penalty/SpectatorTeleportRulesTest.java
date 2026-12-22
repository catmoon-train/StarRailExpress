package org.agmas.noellesroles.game.penalty;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** 无客户端环境下，检查旁观传送的两端入口和复活状态接线。 */
class SpectatorTeleportRulesTest {
    private static final Path JAVA = Path.of("src/main/java");
    private static final Path NR = JAVA.resolve("org/agmas/noellesroles");

    @Test
    void hotbarAndMiddleClickUseTheSyncedFlagButServerRechecks() throws IOException {
        String gui = Files.readString(JAVA.resolve("pro/fazeclan/river/stupid_express/mixin/client/modifier/"
                + "split_personality/BanSpectatorGuiMove.java"));
        int middle = gui.indexOf("onMouseMiddleClick");
        assertTrue(gui.substring(gui.indexOf("onHotbarSelected"), middle).contains(".spectatorTeleportBlocked"));
        assertTrue(gui.substring(middle).contains(".spectatorTeleportBlocked"));
        String server = Files.readString(NR.resolve("mixin/roles/manipulator/ServerGamePacketListenerRemoteControlMixin.java"));
        String teleport = server.substring(server.indexOf("handleTeleportToEntityPacket"));
        assertTrue(teleport.contains("SpectatorTeleportRules.blocked(player)"));
        assertTrue(teleport.contains("ci.cancel()"));
        assertFalse(teleport.contains(".spectatorTeleportBlocked"));
    }

    @Test
    void temporarySpectatorsAreCheckedWithoutDisablingRoleActions() throws IOException {
        String rules = Files.readString(NR.resolve("game/penalty/SpectatorTeleportRules.java"));
        assertTrue(rules.contains("PelicanManager.isStashed(player)"));
        assertTrue(rules.contains("refugee.isPendingRestore"));
        assertTrue(rules.contains("refugee.players_stats.containsKey(player.getUUID())"));
        assertTrue(rules.contains("shouldHoldStickyPenalty()"));
        assertTrue(rules.contains("isPendingNormalRevive(player)"));
        String role = Files.readString(NR.resolve("game/roles/vigilante/returnvigilante/ReturnVigilanteRole.java"));
        assertFalse(role.contains("SpectatorTeleportRules"));
        assertTrue(role.contains("GameUtils.revivePlayer(sp,"));
    }
}
