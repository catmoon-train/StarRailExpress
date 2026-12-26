package org.agmas.noellesroles.role;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 亡命徒时刻期间死亡 / 转职相关行为，以及红尘客第三阶段房间钥匙的回归测试。
 *
 * <p>这些逻辑都依赖运行中的服务端（世界组件、玩家实体、门方块实体），无法在纯 JVM 单测里
 * 构造出真实场景，因此按项目既有做法用源码结构断言锁住关键分支与顺序。</p>
 */
class DesperadoDeathInteractionTest {

    private static String read(String path) throws Exception {
        return Files.readString(Path.of(path));
    }

    /** 红尘客第三阶段钥匙必须带「Room N」LORE：门的解锁判定就是钥匙 LORE 首行与门 keyName 全等。 */
    @Test
    void wayfarerThirdPhaseKeyCarriesRoomLore() throws Exception {
        String source = read("src/main/java/org/agmas/noellesroles/role_data/neutral/WayfarerRoleData.java");
        int start = source.indexOf("public void startFindKiller(");
        assertTrue(start > -1, "startFindKiller 不见了");
        String body = source.substring(start, source.indexOf("private static ItemStack createRoomKey(", start));
        // 必须发放带 LORE 的钥匙，不能再发默认实例（LORE 为空，任何有锁的门都开不了）。
        assertTrue(body.contains("createRoomKey(be.getPlayerUuid())"), "第三阶段没有走带 LORE 的钥匙构造");
        assertFalse(body.contains("KEY.getDefaultInstance()"), "第三阶段又发回了没有 LORE 的默认钥匙");

        String helper = source.substring(source.indexOf("private static ItemStack createRoomKey("));
        // LORE 首行格式必须与开局发钥匙时一致（GameLifecycle 写的是 "Room " + 房间号）。
        assertTrue(helper.contains("\"Room \" + roomNumber"), "钥匙 LORE 与开局钥匙格式不一致");
        assertTrue(helper.contains("DataComponents.LORE"), "钥匙没有写入 LORE");
    }

    /** 亡命徒时刻期间义警死亡不得立刻转职，否则回溯后的职业与快照不一致。 */
    @Test
    void rebornVigilanteDeathDoesNotConvertDuringDesperado() throws Exception {
        String source = read(
                "src/main/java/org/agmas/noellesroles/game/roles/vigilante/returnvigilante/ReturnVigilanteRole.java");
        int start = source.indexOf("OnPlayerDeath.EVENT.register");
        assertTrue(start > -1, "返魂义警的死亡监听不见了");
        String body = source.substring(start, source.indexOf("ServerPlayConnectionEvents.DISCONNECT", start));
        int guard = body.indexOf("MomentManager.isDesperadoActive");
        assertTrue(guard > -1, "死亡转职前没有亡命徒时刻判定");
        assertTrue(guard < body.indexOf("completeSuspendedDeath(sp);"), "亡命徒时刻判定必须在转职之前");
        assertFalse(body.contains("RoleUtils.changeRole(sp, ModRoles.RETURN_VIGILANTE"),
                "死亡监听里仍在直接转职，绕过了亡命徒时刻判定");
    }

    /** 时刻结束后若回溯没把玩家救回来，必须补做义警死亡转职，不能永久卡在死亡的义警状态。 */
    @Test
    void suspendedVigilanteDeathIsCompletedAfterTheMoment() throws Exception {
        String source = read(
                "src/main/java/org/agmas/noellesroles/game/roles/vigilante/returnvigilante/ReturnVigilantePlayerComponent.java");
        int start = source.indexOf("public void serverTick()");
        assertTrue(start > -1);
        String body = source.substring(start);
        assertTrue(body.contains("!MomentManager.isDesperadoActive(sp.serverLevel())"),
                "serverTick 兜底没有等亡命徒时刻结束");
        int fallback = body.indexOf("ReturnVigilanteRole.completeSuspendedDeath(sp);");
        assertTrue(fallback > -1, "serverTick 缺少补做死亡转职的兜底");
        assertTrue(fallback < body.indexOf("if (trulyDead || !awaitingRebirth || reborn) return;"),
                "兜底必须在 reborn 提前返回之前");
    }

    /** 神的使命不能在亡命徒时刻里用「只剩一名平民」触发。 */
    @Test
    void godsMissionCannotTransformDuringDesperado() throws Exception {
        String source = read(
                "src/main/java/org/agmas/noellesroles/game/roles/neutral/priest/PriestHeavenManager.java");
        int start = source.indexOf("public static boolean tryTransform(");
        assertTrue(start > -1);
        String body = source.substring(start, source.indexOf("public static void transform(", start));
        int guard = body.indexOf("MomentManager.isDesperadoActive(level)");
        assertTrue(guard > -1, "tryTransform 没有亡命徒时刻判定");
        assertTrue(guard < body.indexOf("civilians++"), "亡命徒时刻判定必须在存活平民统计之前");
        assertTrue(guard < body.indexOf("transform(level, clockmaker)"), "亡命徒时刻判定必须在转职之前");
    }

    /** 起义军不能在亡命徒时刻里触发转职。 */
    @Test
    void rebelCannotTriggerDuringDesperado() throws Exception {
        String source = read("src/main/java/org/agmas/noellesroles/role/TraitorAndModifiers.java");
        int start = source.indexOf("AllowPlayerDeathWithKiller.EVENT.register((player, killer, deathReason) -> {");
        assertTrue(start > -1, "起义军的死亡判定监听不见了");
        String body = source.substring(start, source.indexOf("// 敛财", start));
        int guard = body.indexOf("MomentManager.isDesperadoActive(rebelLevel)");
        assertTrue(guard > -1, "起义军触发前没有亡命徒时刻判定");
        // 判定必须早于转职：否则时刻期间照样会变成叛徒。
        assertTrue(guard < body.indexOf("RoleUtils.changeRole(player, TraitorAndModifiers.TRAITOR)"),
                "亡命徒时刻判定之前就转职成了叛徒");
    }

    /** 神父在亡命徒时刻中死亡时保留咏诵序列，等回溯复活且仍为神父后继续；否则正常取消。 */
    @Test
    void priestChantSequenceSurvivesDesperadoRevival() throws Exception {
        String source = read(
                "src/main/java/org/agmas/noellesroles/game/roles/neutral/priest/PriestHeavenManager.java");
        int start = source.indexOf("public static void tick(ServerLevel level)");
        assertTrue(start > -1, "神父 tick 不见了");
        String body = source.substring(start, source.indexOf("private static void accelerateTime", start));
        int deadBranch = body.indexOf("if (!priestAlive && chantPhase)");
        assertTrue(deadBranch > -1, "缺少神父死亡判定");
        int guard = body.indexOf("MomentManager.isDesperadoActive(level)", deadBranch);
        assertTrue(guard > deadBranch, "死亡判定没有亡命徒时刻豁免");
        int paused = body.indexOf("return;", guard);
        assertTrue(paused > guard, "亡命徒时刻中死亡没有暂停返回");
        assertTrue(paused < body.indexOf("cancel(level);", guard),
                "亡命徒时刻中死亡仍会先取消序列，回溯复活后无法再吟诵");
        assertTrue(guard < body.indexOf("switch (session.phase)"),
                "亡命徒时刻暂停必须早于咏诵 / 加速计时");
        int roleCheck = body.indexOf("isRole(priest, ModRoles.PRIEST)");
        assertTrue(roleCheck > guard, "复活后没有校验仍是神父，条件不符时不应继续序列");
        assertTrue(roleCheck < body.indexOf("switch (session.phase)"),
                "职业条件校验必须早于序列推进");
    }
}
