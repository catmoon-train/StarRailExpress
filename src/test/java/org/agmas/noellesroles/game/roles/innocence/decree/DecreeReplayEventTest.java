package org.agmas.noellesroles.game.roles.innocence.decree;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** 律令法师颁布律令时必须写入事件回放，且三种语言都有对应文案。 */
class DecreeReplayEventTest {

    private static final Path SERVICE = Path.of(
            "src/main/java/org/agmas/noellesroles/game/roles/innocence/decree/DecreeService.java");
    private static final Path LANG_DIR = Path.of("src/main/resources/assets/starrailexpress/lang");
    private static final String KEY = "replay.event.decree.cast";

    @Test void castingRecordsReplayEventWithCasterAndDecreeName() throws Exception {
        String source = Files.readString(SERVICE);
        assertTrue(source.contains("ReplayEventLog.record(\"" + KEY + "\""), "缺少回放记录入口");
        assertTrue(source.contains("ReplayEventLog.player(caster)"), "玩家占位符应带职业着色");
        assertTrue(source.contains("Component.translatable(decree.translationKey())"), "律令名称应使用词库翻译键");

        int cast = source.indexOf("public static void cast(ServerPlayer caster, Decree decree)");
        int record = source.indexOf("recordCast(caster, decree);", cast);
        int viewers = source.indexOf("updateViewers(domain, true);", cast);
        assertTrue(cast >= 0, "找不到颁布入口");
        assertTrue(record > cast && viewers > record, "回放记录应发生在领域建立之后、观众同步之前");
    }

    @Test void replayEventKeyExistsInEveryLanguage() throws Exception {
        for (String language : new String[]{"zh_cn", "zh_tw", "en_us"}) {
            var json = JsonParser.parseString(Files.readString(LANG_DIR.resolve(language + ".json"))).getAsJsonObject();
            assertTrue(json.has(KEY), language);
            String text = json.get(KEY).getAsString();
            assertEquals(2L, text.chars().filter(c -> c == '%').count(), language + " 应有两个占位符");
            assertFalse(text.isBlank(), language);
        }
    }
}
