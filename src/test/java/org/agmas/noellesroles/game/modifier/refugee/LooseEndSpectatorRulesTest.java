package org.agmas.noellesroles.game.modifier.refugee;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 亡命徒时刻（难民修饰符触发）会把阿蒙 / 轮盘恶魔 / 对立双刃 / 南方大蟑螂直接切到旁观，
 * 它们必须和真正的死者旁观者一样拿到死亡惩罚、玩家语音隔离、禁止聊天与语音禁言。
 */
class LooseEndSpectatorRulesTest {

    private static final Path RULES = Path.of(
            "src/main/java/org/agmas/noellesroles/game/modifier/refugee/LooseEndSpectatorRules.java");
    private static final Path REFUGEE = Path.of(
            "src/main/java/pro/fazeclan/river/stupid_express/modifier/refugee/cca/RefugeeComponent.java");

    @Test
    void suspendedSpectatorGetsDeathPenaltyAndEffects() throws Exception {
        String rules = Files.readString(RULES);
        assertTrue(rules.contains("NRDeathEvents.handleDeathPenalty(player)"),
                "临时旁观必须复用统一的死亡惩罚判定入口");
        assertTrue(rules.contains("ModEffects.PLAYER_VOICE_ISOLATION"), "缺少玩家语音隔离效果");
        assertTrue(rules.contains("ModEffects.CHAT_BAN"), "缺少禁止聊天效果");
        assertTrue(rules.contains("ModEffects.VOICE_SILENCE"), "缺少语音禁言效果");
        assertTrue(rules.contains("public static void markSuspended"), "缺少临时旁观登记入口");
        assertTrue(rules.contains("public static void clear(ServerPlayer player)"), "缺少恢复存活时的清理入口");
    }

    @Test
    void refugeeComponentMarksAllSuspendedRolesAndMaintainsThem() throws Exception {
        String refugee = Files.readString(REFUGEE);
        int mark = refugee.indexOf("LooseEndSpectatorRules.markSuspended(player);");
        assertTrue(mark > 0, "难民组件没有登记被切到旁观的职业");
        int rouletteDevil = refugee.indexOf("roulette_devil.RouletteDevilRole");
        int rivalBlades = refugee.indexOf("rival_blades.RivalBladesRole");
        int cockroach = refugee.indexOf("cockroach.suspendForRefugee(player);");
        assertTrue(rouletteDevil > 0 && rivalBlades > 0 && cockroach > 0, "缺少四职业之一的压制调用");
        assertTrue(rouletteDevil < mark && rivalBlades < mark && cockroach < mark,
                "必须在世界角色都切完旁观之后再登记，否则拿不到存活时的旁观身份");
        assertTrue(refugee.contains("LooseEndSpectatorRules.tick(serverLevel, isAnyRevivals);"),
                "缺少每 tick 维护与清理临时旁观限制的调用");
    }
}
