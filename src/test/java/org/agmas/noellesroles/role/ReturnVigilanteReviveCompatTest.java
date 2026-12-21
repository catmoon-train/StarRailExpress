package org.agmas.noellesroles.role;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 返魂义警与「普通复活行为」的兼容回归测试。
 *
 * <p>返魂义警被心脏起搏器 / 除颤器倒计时、蕾米莉亚血仆等走 {@code DefibrillatorComponent}
 * 的复活入口救回时，必须做到：待复活期间不施加旁观限制、不使用技能、不被开局限时判死；
 * 复活完成后恢复义警身份并摘掉旁观阶段的 debuff 药水；其它复活入口（含蕾米莉亚改职业）
 * 也走同一套状态判定。这些逻辑依赖运行中的服务端，按项目既有做法用源码结构断言锁住。</p>
 */
class ReturnVigilanteReviveCompatTest {

    private static final String ROLE_PATH = "src/main/java/org/agmas/noellesroles/game/roles/vigilante/returnvigilante/ReturnVigilanteRole.java";
    private static final String COMPONENT_PATH = "src/main/java/org/agmas/noellesroles/game/roles/vigilante/returnvigilante/ReturnVigilantePlayerComponent.java";

    private static String read(String path) throws Exception {
        return Files.readString(Path.of(path));
    }

    /** 待普通复活期间的判定：读除颤器组件的待复活状态，且律令禁止复活时不算待复活。 */
    @Test
    void pendingReviveHelperReadsDefibrillatorState() throws Exception {
        String source = read(COMPONENT_PATH);
        int start = source.indexOf("public static boolean isPendingNormalRevive(Player player)");
        assertTrue(start > -1, "缺少「等待普通复活」判定");
        String body = source.substring(start, source.indexOf("\n    }", start));
        assertTrue(body.contains("DefibrillatorComponent.KEY.get(player)"), "待复活判定没有读取除颤器组件");
        assertTrue(body.contains("defibrillator.isDead && defibrillator.isReviving()"),
                "待复活判定必须同时要求已排程死亡与复活倒计时");
        assertTrue(body.contains("DecreeService.isRestricted(player, Decree.REVIVAL)"),
                "律令禁止复活时必须不算待复活，否则会卡在既不能复活又不受限制的状态");
    }

    /** 待复活期间不施加旁观限制、不随机附魂，也不再清掉别人的待复活标记。 */
    @Test
    void pendingReviveSkipsSpectatorRestrictions() throws Exception {
        String source = read(COMPONENT_PATH);
        int start = source.indexOf("public void onRebornDeath(ServerPlayer sp)");
        assertTrue(start > -1, "义警死亡处理不见了");
        String body = source.substring(start, source.indexOf("public void trueDeath", start));
        assertTrue(body.contains("boolean pendingRevive = isPendingNormalRevive(sp);"),
                "义警死亡处理没有识别待普通复活状态");
        int branch = body.indexOf("if (!trulyDead && usesLeft > 0 && sp.isSpectator() && !pendingRevive)");
        assertTrue(branch > -1, "待普通复活时仍会施加旁观限制 / 随机附魂");
        assertTrue(branch < body.indexOf("applyRestrictions(sp);"), "限制施加必须在判定之后");
        assertTrue(branch < body.indexOf("possessRandom(sp);"), "随机附魂必须在判定之后");
        assertFalse(source.contains("clearForeignRevive"), "待复活标记不能再被清掉，否则普通复活会失效");
    }

    /** 待复活期间禁止使用反生与附魂。 */
    @Test
    void pendingReviveBlocksSkills() throws Exception {
        String source = read(COMPONENT_PATH);
        int rebirth = source.indexOf("public boolean canUseSkill(ServerPlayer sp)");
        assertTrue(rebirth > -1);
        String rebirthBody = source.substring(rebirth, source.indexOf("public boolean canUsePossessSkill", rebirth));
        assertTrue(rebirthBody.contains("if (isPendingNormalRevive(sp)) return false;"),
                "待复活期间仍能使用反生");
        int possess = source.indexOf("public boolean canUsePossessSkill(ServerPlayer sp)");
        String possessBody = source.substring(possess, source.indexOf("public void consumeSkill", possess));
        assertTrue(possessBody.contains("if (isPendingNormalRevive(sp)) return false;"),
                "待复活期间仍能使用附魂");
    }

    /** 待复活期间重新施加限制的入口同样要挡住，整局死亡惩罚也不持有。 */
    @Test
    void applyRestrictionsAndStickyPenaltySkipPendingRevive() throws Exception {
        String source = read(COMPONENT_PATH);
        int apply = source.indexOf("private void applyRestrictions(ServerPlayer sp)");
        assertTrue(apply > -1);
        String applyBody = source.substring(apply, source.indexOf("public void syncSkillState", apply));
        int guard = applyBody.indexOf("if (isPendingNormalRevive(sp))");
        assertTrue(guard > -1, "applyRestrictions 没有待复活判定");
        assertTrue(guard < applyBody.indexOf("PLAYER_VOICE_ISOLATION"), "待复活判定必须先于 debuff 施加");
        assertTrue(applyBody.substring(guard, applyBody.indexOf("PLAYER_VOICE_ISOLATION"))
                .contains("clearRestrictions();"), "待复活时应清掉已施加的限制");

        int sticky = source.indexOf("public boolean shouldHoldStickyPenalty()");
        String stickyBody = source.substring(sticky, source.indexOf("public boolean canUseSkill", sticky));
        assertTrue(stickyBody.contains("!isPendingNormalRevive(sp)"), "待复活期间仍持有整局死亡惩罚");
    }

    /** serverTick：先按「已不是旁观者」还原成义警，再处理待复活期间的解限与不判超时。 */
    @Test
    void serverTickRestoresVigilanteAfterNormalRevive() throws Exception {
        String source = read(COMPONENT_PATH);
        int start = source.indexOf("public void serverTick()");
        assertTrue(start > -1);
        String body = source.substring(start);
        int normalRevive = body.indexOf(
                "if (!trulyDead && awaitingRebirth && !reborn && !sp.isSpectator() && sp.isAlive())");
        assertTrue(normalRevive > -1, "serverTick 没有识别普通复活后的玩家");
        assertTrue(body.substring(normalRevive, normalRevive + 260)
                .contains("ReturnVigilanteRole.completeNormalRevive(sp);"), "普通复活后没有还原成义警");
        int pending = body.indexOf("isPendingNormalRevive(sp)) {");
        assertTrue(pending > -1, "serverTick 没有处理待复活期间的状态");
        assertTrue(normalRevive < pending, "普通复活还原必须早于待复活分支，否则会被早退吞掉");
        assertTrue(pending < body.indexOf("trueDeath(sp);"), "待复活分支必须在超时判死之前");
        assertTrue(body.substring(pending, body.indexOf("trueDeath(sp);", pending))
                .contains("clearRestrictions();"), "待复活分支没有解除旁观限制");
    }

    /** 普通复活完成后变回义警，并彻底清掉旁观阶段的 debuff 药水与惩罚限制。 */
    @Test
    void normalReviveRestoresVigilanteAndClearsSpectatorDebuffs() throws Exception {
        String role = read(ROLE_PATH);
        int start = role.indexOf("public static void completeNormalRevive(ServerPlayer sp)");
        assertTrue(start > -1, "缺少普通复活收尾");
        String body = role.substring(start, role.indexOf("private static void onGameStarted", start));
        int transition = body.indexOf("component.setRebornTransition(true);");
        assertTrue(transition > -1, "普通复活转职没有开 rebornTransition 保护，跨职业数据会被当成新一局重置");
        assertTrue(transition < body.indexOf("RoleUtils.changeRole(sp, TMMRoles.VIGILANTE"),
                "rebornTransition 必须在转职之前打开");
        assertTrue(body.indexOf("component.setRebornTransition(false);")
                > body.indexOf("RoleUtils.changeRole(sp, TMMRoles.VIGILANTE"), "转职后没有关上 rebornTransition");
        assertTrue(body.contains("component.markReborn(sp);"), "普通复活后没有进入复生状态");
        assertTrue(body.contains("component.clearRestrictions();"), "普通复活后没有清理旁观阶段的限制");

        String component = read(COMPONENT_PATH);
        int clear = component.indexOf("public void clearRestrictions()");
        assertTrue(clear > -1, "缺少旁观限制清理实现");
        String clearBody = component.substring(clear, component.indexOf("shouldHoldStickyPenalty", clear));
        for (String effect : new String[] { "PLAYER_VOICE_ISOLATION", "CHAT_BAN", "VOICE_SILENCE" }) {
            assertTrue(clearBody.contains(effect), "普通复活后没有移除旁观阶段的 debuff 药水：" + effect);
        }
        assertTrue(clearBody.contains("setChatHidden(false)"), "普通复活后没有恢复聊天栏显示");
        assertTrue(clearBody.contains("setStickyPenalty(false)"), "普通复活后没有解除整局死亡惩罚");
    }
}
