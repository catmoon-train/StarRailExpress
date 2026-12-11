package org.agmas.noellesroles.component;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 死亡惩罚的「整局惩罚叠加在常规惩罚之上」契约。
 *
 * <p>未参与本局游戏的玩家会被施加整局死亡惩罚；旁观者（已死亡）本身带有一条死亡惩罚
 * （镜头 / 位置 / 禁言限制）。整局惩罚只能叠加，不能把常规惩罚清掉：
 * 否则玩家在旁观者形态下用 {@code /tmm:participate} 切换参与 / 不参与状态时，
 * 死亡惩罚会被直接「结束」。
 */
class DeathPenaltyLayeringTest {

    private static final Path JAVA = Path.of("src/main/java");

    @Test
    void nonParticipantPenaltyUsesThePreservingStickySetter() throws Exception {
        String manager = read("org/agmas/noellesroles/game/penalty/NonParticipantPenaltyManager.java");
        assertTrue(manager.contains("setStickyPenaltyKeepingRegular(shouldPunish)"),
                "未参与者惩罚必须走「保留常规惩罚」的入口");
        assertFalse(manager.contains("setStickyPenalty(shouldPunish)"),
                "未参与者惩罚不能使用会清空镜头 / 位置限制的旧入口");
    }

    @Test
    void preservingStickySetterKeepsAndRestoresTheRegularPenalty() throws Exception {
        String component = read("org/agmas/noellesroles/component/DeathPenaltyComponent.java");
        String body = methodBody(component, "public void setStickyPenaltyKeepingRegular(boolean sticky)");

        assertFalse(body.contains("this.limitCameraUUID = null;"),
                "施加整局惩罚时不能清空镜头限制，否则旁观者的死亡惩罚被抹掉");
        assertFalse(body.contains("this.limitPos = null;"),
                "施加整局惩罚时不能清空位置限制，否则旁观者的死亡惩罚被抹掉");
        assertTrue(body.contains("refreshRegularSnapshot("), "施加整局惩罚时必须快照常规惩罚");
        assertTrue(body.contains("this.penaltyExpiry = this.regularExpiry;"), "解除整局惩罚时必须还原常规惩罚期限");
        assertTrue(body.contains("this.limitCameraUUID = this.regularCamera;"), "解除整局惩罚时必须还原镜头限制");
        assertTrue(body.contains("this.limitPos = this.regularPos;"), "解除整局惩罚时必须还原位置限制");
    }

    @Test
    void clearingThePenaltyInvalidatesTheSnapshot() throws Exception {
        String component = read("org/agmas/noellesroles/component/DeathPenaltyComponent.java");
        String body = methodBody(component, "public void init()");
        assertTrue(body.contains("this.regularSnapshotValid = false;"),
                "惩罚被清空时快照必须作废，否则之后解除整局惩罚会还原出一条早就该消失的旧惩罚");
    }

    private static String methodBody(String source, String signature) {
        int start = source.indexOf(signature);
        assertTrue(start >= 0, "找不到方法：" + signature);
        int end = source.indexOf("\n    public ", start + signature.length());
        if (end < 0) {
            end = source.indexOf("\n    private ", start + signature.length());
        }
        if (end < 0) {
            end = source.length();
        }
        return source.substring(start, end);
    }

    private static String read(String path) throws Exception {
        return Files.readString(JAVA.resolve(path));
    }
}
