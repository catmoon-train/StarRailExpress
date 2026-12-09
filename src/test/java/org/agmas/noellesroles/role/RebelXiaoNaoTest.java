package org.agmas.noellesroles.role;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** 不启动Minecraft注册表的起义军反伤接线回归；真实联机行为另行验收。 */
class RebelXiaoNaoTest {
    @Test
    void rebelRetaliationRespectsVictimRoleXiaoNaoExemption() throws Exception {
        String source = Files.readString(Path.of("src/main/java/org/agmas/noellesroles/role/TraitorAndModifiers.java"))
                .replace("\r\n", "\n");
        int start = source.indexOf("// 起义军效果 - 当平民玩家击杀起义军玩家时");
        int end = source.indexOf("private static void registerGameEvents()");
        assertTrue(start >= 0 && end > start);
        String block = source.substring(start, end);
        assertTrue(block.contains("gameWorld.getRole(victim)"));
        assertTrue(block.contains("victimRole.canBeXiaonao(victim, killer, reason)"));
        assertTrue(block.indexOf("canBeXiaonao") < block.indexOf("GameUtils.killPlayer(killer"));
    }
}
