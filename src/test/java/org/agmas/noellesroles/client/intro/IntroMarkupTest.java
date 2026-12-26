package org.agmas.noellesroles.client.intro;

import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;

class IntroMarkupTest {
    private String readable(String text) {
        return IntroMarkup.readable(Component.literal(text), null).getString();
    }

    @Test
    void listsUseOneMarkerWithoutChangingNumbers() {
        for (String marker : new String[]{"1.", "29.", "2)", "3）", "4、", "-", "*", "+", "·", "•", "●"}) {
            assertEquals("标题\n• 1.5 秒", readable("标题\n" + marker + " 1.5 秒"));
        }
        assertEquals("1.5 秒\n第 2 步", readable("1.5 秒\n第 2 步"));
        assertEquals("1. 代码\n[stat:7]", readable("```\n1. 代码\n[stat:7]\n```"));
    }

    @Test
    void calloutsKeepInlineComponentsAndCompactText() {
        String input = "> [!TIP] **技巧**\n> [!WARNING] 风险\n> [!GOAL] 达到 [stat:600 RPM]\n> 普通引用";
        var lines = new ArrayList<IntroMarkup.Line>();
        IntroMarkup.parse(Component.literal(input), null, lines::add);
        assertEquals(IntroMarkup.Kind.TIP, lines.get(0).kind());
        assertTrue(lines.get(0).spans().getFirst().style().isBold());
        assertEquals(IntroMarkup.Kind.WARNING, lines.get(1).kind());
        assertEquals(IntroMarkup.Kind.GOAL, lines.get(2).kind());
        assertTrue(lines.get(2).spans().getLast().badge());
        assertEquals(IntroMarkup.Kind.QUOTE, lines.get(3).kind());
        assertEquals("+ 技巧\n! 风险\n★ 达到 600 RPM\n普通引用", readable(input));
        assertEquals("[stat:7]", readable("`[stat:7]`"));
    }

    @Test
    void mediaTokensSplitTextKeepEscapesAndIgnoreOpusLinks() {
        String input = "前文 ![演示|240x135](https://example.com/demo.png) 中间 [视频](https://www.bilibili.com/video/BV1xx411c7mD?p=2&t=30) 后文";
        var lines = new ArrayList<IntroMarkup.Line>();
        IntroMarkup.parse(Component.literal(input), null, lines::add);
        assertEquals(5, lines.size());
        assertEquals(IntroMarkup.Kind.MEDIA, lines.get(1).kind());
        assertEquals(IntroMedia.Kind.REMOTE_IMAGE, lines.get(1).media().kind());
        assertEquals("演示", lines.get(1).media().caption());
        assertEquals(240, lines.get(1).media().requestedWidth());
        assertEquals(135, lines.get(1).media().requestedHeight());
        assertEquals(IntroMarkup.Kind.MEDIA, lines.get(3).kind());
        assertEquals(IntroMedia.Kind.BILIBILI_VIDEO, lines.get(3).media().kind());
        assertEquals("BV1xx411c7mD", lines.get(3).media().bilibili().bvid());
        assertEquals(2, lines.get(3).media().bilibili().page());
        assertEquals(30, lines.get(3).media().bilibili().startSeconds());

        assertEquals("前文\n[图片: 演示]\n中间\n[▶ B站视频: 视频]\n后文", readable(input));
        assertEquals("[图片]", readable("[img:https://example.com/a.png]"));
        assertEquals("[▶ B站视频: av170001]", readable("[bili:av170001]"));
        assertEquals("[▶ B站视频: 演示]", readable("[演示](https://b23.tv/AbCd123)"));
        assertEquals("[▶ B站视频: b23.tv]", readable("[](https://b23.tv/AbCd123)"));

        // 代码块、反引号与反斜杠转义不解析媒体
        var fenced = new ArrayList<IntroMarkup.Line>();
        IntroMarkup.parse(Component.literal("```\n![图](https://example.com/a.png)\n```"), null, fenced::add);
        assertEquals(1, fenced.size());
        assertEquals(IntroMarkup.Kind.CODE, fenced.get(0).kind());

        var inlineCode = new ArrayList<IntroMarkup.Line>();
        IntroMarkup.parse(Component.literal("`[bilibili:BV1xx411c7mD]`"), null, inlineCode::add);
        assertEquals(1, inlineCode.size());
        assertEquals(IntroMarkup.Kind.BODY, inlineCode.get(0).kind());

        var escaped = new ArrayList<IntroMarkup.Line>();
        IntroMarkup.parse(Component.literal("\\![图](https://example.com/a.png)"), null, escaped::add);
        assertEquals(1, escaped.size());
        assertEquals(IntroMarkup.Kind.BODY, escaped.get(0).kind());

        // B 站图文 opus 链接保持普通文本，不转为视频卡片
        String opus = "改编自\nhttps://www.bilibili.com/opus/1163710462466981894";
        var opusLines = new ArrayList<IntroMarkup.Line>();
        IntroMarkup.parse(Component.literal(opus), null, opusLines::add);
        assertTrue(opusLines.stream().noneMatch(l -> l.kind() == IntroMarkup.Kind.MEDIA));
        assertEquals(opus, readable(opus));

        // 内网或非 HTTP 地址不解析为媒体
        var blocked = new ArrayList<IntroMarkup.Line>();
        IntroMarkup.parse(Component.literal("![bad](http://127.0.0.1/a.png) ![bad2](file:///C:/a.png)"), null, blocked::add);
        assertTrue(blocked.stream().noneMatch(l -> l.kind() == IntroMarkup.Kind.MEDIA));
    }
}
