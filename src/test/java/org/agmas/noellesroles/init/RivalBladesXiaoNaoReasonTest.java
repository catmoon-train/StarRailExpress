package org.agmas.noellesroles.init;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 对立双刃「抉择平民阵营」后小脑（误杀）判定回归。
 *
 * <p>白板长刀的死因是 {@code noellesroles:rival_longblade}。若它不在
 * {@code XiaoNaoHandler#isXiaoNaoReason} 的武器死因白名单里，
 * {@code isPunishableWeapon} 会直接返回 false，小脑惩罚整段被跳过，
 * 表现为「选了平民阵营，击杀平民却不会小脑」。这里用源码断言守住这条接线，
 * 真实联机行为另行验收。</p>
 */
class RivalBladesXiaoNaoReasonTest {

    private static String source(String path) throws Exception {
        return Files.readString(Path.of("src/main/java", path)).replace("\r\n", "\n");
    }

    private static int count(String source, String token) {
        return (source.length() - source.replace(token, "").length()) / token.length();
    }

    @Test
    void blankLongbladeDeathReasonIsInXiaoNaoWhitelist() throws Exception {
        String handler = source("org/agmas/noellesroles/init/XiaoNaoHandler.java");
        int start = handler.indexOf("public static boolean isXiaoNaoReason(");
        assertTrue(start >= 0, "必须保留小脑死因白名单入口");
        assertTrue(handler.substring(start).contains("DeathReasons.RIVAL_LONGBLADE"),
                "白板长刀（rival_longblade）死因必须登记进小脑死因白名单，"
                        + "否则抉择平民阵营后击杀平民不会触发小脑惩罚");
        assertTrue(source("io/wifi/starrailexpress/game/GameConstants.java")
                        .contains("RIVAL_LONGBLADE = Noellesroles.id(\"rival_longblade\")"),
                "白板长刀死因常量必须仍然是 noellesroles:rival_longblade");
    }

    @Test
    void rivalBladesOverridesBothXiaoNaoExemptionsForCivilianChoice() throws Exception {
        String role = source("org/agmas/noellesroles/game/roles/neutral/rival_blades/RivalBladesRole.java");
        assertTrue(role.contains("public boolean canXiaonao("), "必须覆写击杀者侧豁免（canXiaonao）");
        assertTrue(role.contains("public boolean canBeXiaonao("), "必须覆写受害者侧豁免（canBeXiaonao）");
        // 两个方向的豁免都只在「已抉择平民」时关闭：既要小脑别人，也要被别人小脑
        assertEquals(2, count(role, "data.chosenFaction != RivalBladesRoleData.ChosenFaction.CIVILIAN"),
                "两个方向的豁免方法都必须以「未抉择平民」作为豁免条件");
        // 特殊中立不走 GameMode 的平民误杀分支，两个方向都要自己补发小脑事件
        assertEquals(2, count(role, "OnTeammateKilledTeammate.EVENT.invoker()"),
                "击杀方向与受害者方向的误杀事件都必须补发");
    }
}
