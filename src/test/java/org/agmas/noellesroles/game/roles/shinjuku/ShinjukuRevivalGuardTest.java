package org.agmas.noellesroles.game.roles.shinjuku;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 宿傩待复活期间的复活 / 交互守卫接线回归。
 *
 * <p>自身复活倒计时里，其它复活入口与「死亡后倒计时触发」的修饰符必须让位给自身复活；
 * 只有自身复活用完或取消后的真正死亡，才走难民等后续逻辑。</p>
 */
class ShinjukuRevivalGuardTest {
    private String source(String path) throws Exception {
        return Files.readString(Path.of("src/main/java", path));
    }

    @Test void ownRevivalBlocksOtherReviveEntriesOnlyWhilePending() throws Exception {
        String duel = source("org/agmas/noellesroles/game/roles/shinjuku/ShinjukuDuel.java");
        assertTrue(duel.contains("if (p.getUUID().equals(d.sukuna) && d.rules.remaining() > 0) return d.reviving;"));
        assertTrue(duel.contains("public static boolean awaitingSelfRevival(ServerPlayer p)"));
        assertTrue(duel.contains("d.rules.remaining() > 0 || d.rules.awaitingFall()"));
        // 尸体只在自身复活真的在等时锁交互：非决斗死亡与真正死亡都要能正常被交互
        assertTrue(duel.contains("if (victim.getUUID().equals(sukuna) && (rules.remaining() > 0 || rules.awaitingFall())) {"));
        String rules = source("org/agmas/noellesroles/game/roles/shinjuku/ShinjukuRoundRules.java");
        assertTrue(rules.contains("boolean awaitingFall() { return wait == -1 && loser == 1; }"));
    }

    @Test void deathCountdownModifiersAndOtherRevivesDeferToOwnRevival() throws Exception {
        String refugee = source("pro/fazeclan/river/stupid_express/modifier/refugee/cca/PlayerStatsBeforeRefugee.java");
        assertTrue(refugee.contains("ShinjukuDuel.awaitingSelfRevival(selfReviving)"));
        String defib = source("org/agmas/noellesroles/component/DefibrillatorComponent.java");
        assertTrue(defib.contains("ShinjukuDuel.awaitingSelfRevival(selfReviving)"));
        assertTrue(defib.contains("GameUtilityEvents.ALLOW_REVIVE.invoker().allow(serverPlayer, null)"));
        String traitor = source("org/agmas/noellesroles/role/TraitorAndModifiers.java");
        assertTrue(traitor.contains("ShinjukuDuel.awaitingSelfRevival(sp)"));
        String custom = source("io/wifi/starrailexpress/custommodifier/CustomModifierRuntime.java");
        assertTrue(custom.contains("ShinjukuDuel.awaitingSelfRevival(player)"));
        String spectator = source("org/agmas/noellesroles/game/penalty/SpectatorTeleportRules.java");
        assertTrue(spectator.contains("ShinjukuDuel.awaitingSelfRevival(player)"));
    }
}
