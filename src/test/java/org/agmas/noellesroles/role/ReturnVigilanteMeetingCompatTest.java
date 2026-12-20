package org.agmas.noellesroles.role;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 返魂义警与会议系统的兼容回归测试。
 *
 * <p>会议系统开启时，返魂义警既不能通过「反生」复活，也不能被任何其它复活入口救活：
 * 会议期间复活者不在参会名单里（会议结束后不会被送回原位），而且 {@code GameDeath}
 * 会给会议期间的复活者塞一枚除颤器「待复活」标记，导致玩家不消耗反生次数、
 * 不进冷却就多出一次复活。这些逻辑依赖运行中的服务端，因此按项目既有做法
 * 用源码结构断言锁住关键分支与顺序。</p>
 */
class ReturnVigilanteMeetingCompatTest {

    private static final String ROLE_PATH = "src/main/java/org/agmas/noellesroles/game/roles/vigilante/returnvigilante/ReturnVigilanteRole.java";
    private static final String COMPONENT_PATH = "src/main/java/org/agmas/noellesroles/game/roles/vigilante/returnvigilante/ReturnVigilantePlayerComponent.java";

    private static String read(String path) throws Exception {
        return Files.readString(Path.of(path));
    }

    /** 会议期间任何复活入口都不得救回返魂义警。 */
    @Test
    void reviveIsDeniedDuringMeeting() throws Exception {
        String source = read(ROLE_PATH);
        int start = source.indexOf("GameUtilityEvents.ALLOW_REVIVE.register((player, destination) -> {");
        assertTrue(start > -1, "返魂义警的复活否决监听不见了");
        String body = source.substring(start, source.indexOf("});", start));
        assertTrue(body.contains("ReturnVigilantePlayerComponent.isTrulyDead(player)"),
                "复活否决丢失了真正死亡判定");
        int meeting = body.indexOf("MeetingApi.isMeetingActive()");
        assertTrue(meeting > -1, "复活否决缺少会议判定，会议期间仍能复活返魂义警");
        assertTrue(body.contains("isReturnVigilante(player)"), "复活否决缺少返魂义警身份判定，会误伤其它职业");
        assertTrue(meeting < body.indexOf("return !isReturnVigilante(player);"),
                "会议判定必须在身份判定之前");
    }

    /** 反生入口本身也要在会议期间拒绝，并给出明确提示。 */
    @Test
    void rebirthSkillIsRejectedDuringMeeting() throws Exception {
        String source = read(ROLE_PATH);
        int start = source.indexOf("public static boolean useSkill(ServerPlayer sp)");
        assertTrue(start > -1, "反生入口不见了");
        String body = source.substring(start, source.indexOf("private static boolean openPicker", start));
        int meeting = body.indexOf("MeetingApi.isMeetingActive()");
        assertTrue(meeting > -1, "反生入口没有会议判定");
        assertTrue(meeting < body.indexOf("component.canUseSkill(sp)"),
                "会议判定必须早于技能可用性检查，否则会退回模糊的「无法使用」提示");
        assertTrue(body.contains("return_vigilante.meeting_blocked"), "反生入口缺少会议拦截提示");
    }

    /** 页面在会议开始前就已打开时，确认包同样不能放行，且不得消耗次数与冷却。 */
    @Test
    void confirmPacketIsRejectedDuringMeetingWithoutConsumingCharges() throws Exception {
        String source = read(ROLE_PATH);
        int start = source.indexOf("public static void handleChoice(ServerPlayer sp, ReturnVigilanteRebirthC2SPacket payload)");
        assertTrue(start > -1, "复生确认处理不见了");
        String body = source.substring(start, source.indexOf("handlePossessChoice", start));
        int meeting = body.indexOf("MeetingApi.isMeetingActive()");
        assertTrue(meeting > -1, "复生确认没有会议判定");
        assertTrue(meeting < body.indexOf("component.consumeSkill(sp, SKILL_ID)"),
                "会议判定必须在消耗次数与冷却之前");
        assertTrue(meeting < body.indexOf("GameUtils.revivePlayer"), "会议判定必须在复活之前");
        // 页面按取消处理：清掉等待标记，会议结束后重新释放技能即可，不会白白扣次数。
        assertTrue(body.substring(meeting, body.indexOf("consumeSkill", meeting))
                .contains("component.setAwaitingPick(false)"), "会议拦截没有关掉选择页面");
    }

    /** 组件自身的可用性检查同样要挡会议，防止绕过技能入口直接调用。 */
    @Test
    void componentSkillCheckIsBlockedByMeeting() throws Exception {
        String source = read(COMPONENT_PATH);
        int start = source.indexOf("public boolean canUseSkill(ServerPlayer sp)");
        assertTrue(start > -1, "反生可用性检查不见了");
        String body = source.substring(start, source.indexOf("public boolean canUsePossessSkill", start));
        assertTrue(body.contains("MeetingApi.isMeetingActive()"), "反生可用性检查缺少会议限制");
    }

    /** 义警死亡回到返魂义警时，必须清掉其它途径遗留的待复活标记，避免免费多复活一次。 */
    @Test
    void returningToReturnVigilanteClearsForeignReviveMarker() throws Exception {
        String source = read(COMPONENT_PATH);
        int start = source.indexOf("public void onRebornDeath(ServerPlayer sp)");
        assertTrue(start > -1, "义警死亡处理不见了");
        String body = source.substring(start, source.indexOf("public void trueDeath", start));
        assertTrue(body.contains("clearForeignRevive(sp);"), "回到返魂义警时没有清理待复活标记");
        int helper = source.indexOf("private void clearForeignRevive(ServerPlayer sp)");
        assertTrue(helper > -1, "缺少清理待复活标记的实现");
        String helperBody = source.substring(helper, source.indexOf("public void trueDeath", helper));
        assertTrue(helperBody.contains("DefibrillatorComponent.KEY.get(sp)"), "清理没有走除颤器组件");
        assertTrue(helperBody.contains("defibrillator.init();"), "清理没有重置除颤器的待复活状态");
    }

    /** 会议拦截提示三语齐全。 */
    @Test
    void meetingBlockedMessageExistsInAllLanguages() throws Exception {
        for (String lang : List.of("zh_cn", "zh_tw", "en_us")) {
            String langFile = read("src/main/resources/assets/noellesroles/lang/" + lang + ".json");
            assertTrue(langFile.contains("\"message.noellesroles.return_vigilante.meeting_blocked\""),
                    lang + " 缺少会议拦截提示文案");
        }
    }
}
