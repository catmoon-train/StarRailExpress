package org.agmas.noellesroles.role;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

/**
 * 依赖运行中服务端的接线回归（按项目既有做法用源码结构断言锁住关键分支）：
 * 起义军判定必须按「实际阵营」而不是能力职业；远征队必须与藤原妹红互斥。
 */
class RebelAllegianceAndExpeditionTest {

    private static String read(String path) throws Exception {
        return Files.readString(Path.of(path)).replace("\r\n", "\n");
    }

    /** 克隆博士复制平民职业 / 迷途船长的能力职业是平民，实际阵营是杀手，不能被当成平民误杀。 */
    @Test
    void rebelCivilianCheckUsesAllegianceNotAbilityRole() throws Exception {
        String source = read("src/main/java/org/agmas/noellesroles/role/TraitorAndModifiers.java");
        int start = source.indexOf("private static boolean isCivilianTeam(");
        assertTrue(start > -1, "起义军的平民阵营判定不见了");
        int end = source.indexOf("\n    }", start);
        assertTrue(end > start);
        String body = source.substring(start, end);
        assertTrue(body.contains("gameWorld.getAllegianceRole(player)"),
                "起义军阵营判定必须走实际阵营 getAllegianceRole，否则杀手（复制平民的克隆博士 / 迷途船长）会被当成平民误杀");
        assertFalse(body.contains("gameWorld.getRole(player)"),
                "起义军阵营判定不能再用能力职业 getRole");
    }

    /** 远征队与藤原妹红互斥：生成阶段排除 + 被强行授符时立即剥掉。 */
    @Test
    void expeditionExcludesMokou() throws Exception {
        String source = read("src/main/java/org/agmas/noellesroles/game/modifier/NRModifiers.java");
        int start = source.indexOf("EXPEDITION.cannotBeAppliedTo = ");
        assertTrue(start > -1, "远征队职业互斥名单不见了");
        int end = source.indexOf(';', start);
        assertTrue(end > start);
        String exclusion = source.substring(start, end);
        assertTrue(exclusion.contains("THLostForestRoles.MOKOU"), "远征队互斥名单缺少藤原妹红");

        int handler = source.indexOf("ModifierAssigned.EVENT.register((player, modifier) -> {");
        assertTrue(handler > -1, "远征队修饰符分配监听不见了");
        String handlerBody = source.substring(handler, source.indexOf("// 远征队修饰符移除事件", handler));
        assertTrue(handlerBody.contains("EXPEDITION.isApplicableTo(role)"),
                "远征队分配监听必须校验适用性");
        assertTrue(handlerBody.contains("removeModifier(player.getUUID(), EXPEDITION)"),
                "互斥职业被强行授符时没有剥掉远征队修饰符");
    }

    /** 职业互斥必须排在平民专属 / 杀手专属 / 阵营筛选之前，否则「判定平民」的互斥职业会被放进来。 */
    @Test
    void roleExclusionBeatsCivilianOnlyFilter() throws Exception {
        String source = read("src/main/java/org/agmas/harpymodloader/modifiers/SREModifier.java");
        int start = source.indexOf("public boolean isApplicableTo(SRERole role, SRERole campRole) {");
        assertTrue(start > -1, "SREModifier#isApplicableTo 不见了");
        String body = source.substring(start, source.indexOf("\n    }", start));
        int exclusion = body.indexOf("cannotBeAppliedTo.contains(role)");
        int campFilter = body.indexOf("isCampApplicable(");
        assertTrue(exclusion > -1, "isApplicableTo 缺少职业互斥判定");
        assertTrue(campFilter > exclusion, "职业互斥判定必须排在平民专属 / 阵营筛选之前");
    }

    /** 仅限平民阵营的修饰符（civilianOnly / 阵营白名单 CIVILIAN）必须跳过「结算中立」职业（藤原妹红）。 */
    @Test
    void civilianOnlyModifiersSkipSettlementNeutrals() throws Exception {
        String team = read("src/main/java/io/wifi/starrailexpress/api/RoleTeam.java");
        int helper = team.indexOf("public static boolean isCivilianOnlyEligible(SRERole role) {");
        assertTrue(helper > -1, "RoleTeam#isCivilianOnlyEligible 不见了");
        String helperBody = team.substring(helper, team.indexOf("\n    }", helper));
        assertTrue(helperBody.contains("isInnocentCamp(role)"), "平民专属资格必须以好人阵营本体为前提");
        assertTrue(helperBody.contains("!role.isNeutrals()"), "平民专属资格必须排除结算中立（isNeutrals）职业");

        String modifier = read("src/main/java/org/agmas/harpymodloader/modifiers/SREModifier.java");
        int camp = modifier.indexOf("public boolean isCampApplicable(SRERole campRole) {");
        assertTrue(camp > -1, "SREModifier#isCampApplicable 不见了");
        String campBody = modifier.substring(camp, modifier.indexOf("\n    }", camp));
        assertTrue(campBody.contains("this.civilianOnly && !RoleTeam.isCivilianOnlyEligible(campRole)"),
                "civilianOnly 必须走通用平民专属资格");

        int teamApplicable = modifier.indexOf("public boolean isTeamApplicable(SRERole role) {");
        assertTrue(teamApplicable > -1, "SREModifier#isTeamApplicable 不见了");
        String teamBody = modifier.substring(teamApplicable, modifier.indexOf("\n    }", teamApplicable));
        assertTrue(teamBody.contains("team == RoleTeam.CIVILIAN && !RoleTeam.isCivilianOnlyEligible(role)"),
                "阵营白名单含 CIVILIAN 时必须走同一套平民专属资格");
    }
}
