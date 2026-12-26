package org.agmas.noellesroles.client.intro;

import io.wifi.starrailexpress.api.SREAbstractInfoClass;
import io.wifi.starrailexpress.client.media.BilibiliMedia;
import io.wifi.starrailexpress.client.media.MediaUrlSafety;
import io.wifi.starrailexpress.index.TermIntroEntry;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.StringDecomposer;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 介绍专用 Markdown 子集。先展开原版翻译、参数与 § 样式，再按逻辑行解析，不执行外链或指令。 */
public final class IntroMarkup {
    enum Kind {
        BODY, TITLE, SECTION, SUBTITLE, QUOTE, CODE, RULE, MEDIA,
        TIP(0x76DBAD, "+"), WARNING(0xFF927E, "!"), GOAL(0xFFD16E, "★");

        final int accent;
        final String symbol;

        Kind() { this(0, ""); }
        Kind(int accent, String symbol) {
            this.accent = accent;
            this.symbol = symbol;
        }
    }

    record Span(String text, Style style, IntroLink link, boolean iconOnly, boolean badge, IntroKeyCap keyCap) {
        static Span link(IntroLink link, String label, Style style, boolean iconOnly) {
            return new Span(label == null || label.isEmpty() ? link.name().getString() : label,
                    style.withColor(link.color()), link, iconOnly, true, null);
        }

        /** 按键引用：图形由 {@link IntroKeyCap} 画，文字是键位名称。 */
        static Span key(IntroKeyCap cap, Style style) {
            return new Span(cap.caption(), style, null, false, false, cap);
        }
    }

    record Line(Kind kind, String prefix, List<Span> spans, IntroMedia media) {
        Line(Kind kind, String prefix, List<Span> spans) {
            this(kind, prefix, spans, null);
        }
    }

    private static final String REF = "(?:role|modifier|mod|customitem|custom_item|item|block|skill|effect|buff|debuff|status|potion_item|potion_effect|effect_potion|potion|enchant|enchantment|entity|mob|attribute|attr|faction|team|term|mode|gamemode|game_mode|icon|key):[a-z0-9_./:-]{0,255}[a-z0-9_/-]";
    /** 引用目标后可附加 {@code |icon:...} 绘制参数；参数只替换显示图标，条目解析仍用冒号前的目标。 */
    private static final String REF_PARAMS = REF + "(?:\\|[a-z0-9_./:-]+){0,2}";

    private static final Pattern BLOCK = Pattern.compile(
            "^(?:(#{1,6})[ \\t]+|[ \\t]*([*+•·●○▪-]|[0-9]{1,6}[.)、）])[ \\t]+"
            + "|>(?:[ \\t]+|$)(?:\\[!(TIP|WARNING|GOAL)](?:[ \\t]+|$))?)", Pattern.MULTILINE);
    private static final Pattern RULE = Pattern.compile("(?:-{3,}|\\*{3,}|_{3,})[ \\t]*");
    private static final Pattern INLINE = Pattern.compile(
            "\\\\(?<escape>" + REF + "|[\\\\`*#_~=>!{}\\[\\]])"
            + "|`(?<code>[^`]+)`"
            + "|\\[stat:(?<stat>[^\\[\\]\\r\\n]{1,48})]"
            + "|(?<image>!)?\\[(?<label>[^\\[\\]]{0,160})]\\((?<url>" + REF_PARAMS + ")\\)"
            + "|\\[(?<square>" + REF + ")]|\\{(?<brace>" + REF + ")}"
            + "|(?<![a-zA-Z0-9_./:-])(?<bare>" + REF + ")"
            + "|(?<mark>\\*\\*\\*|\\*\\*|~~|==|\\*|(?<![a-zA-Z0-9_])__?)(?=\\S)(?<inner>.+?)(?<!\\s)\\k<mark>");
    private static final Pattern MEDIA_TOKEN = Pattern.compile(
            "\\\\."
            + "|`[^`]+`"
            + "|(?<bang>!)?\\[(?<label>[^\\[\\]\\r\\n]{0,160})]\\((?<target>(?:https?://|img:https?://|image:https?://|bilibili:|bili:|video:)[^\\s)]{1,2048})\\)"
            + "|\\[(?<shortKind>img|image|bilibili|bili|video):(?<shortTarget>[^\\[\\]\\r\\n\\s]{1,2048})]");
    private static final Style HEADING = Style.EMPTY.withBold(true).withColor(0xF0C878);
    private static final Style CODE = Style.EMPTY.withColor(0xFFE1A0);

    private final Object owner;
    private final StringBuilder text = new StringBuilder();
    private final List<Style> styles = new ArrayList<>();

    private IntroMarkup(Component source, Object owner) {
        this.owner = owner;
        // 样式与 UTF-16 偏移一一对应，标记可跨越翻译参数、彩色子组件，不能把代理对拆开。
        source.visit((style, part) -> {
            StringDecomposer.iterateFormatted(part, style, (index, current, cp) -> {
                text.appendCodePoint(cp);
                styles.add(current);
                if (Character.isSupplementaryCodePoint(cp)) styles.add(current);
                return true;
            });
            return Optional.empty();
        }, Style.EMPTY);
    }

    static void parse(Component source, Object owner, Consumer<Line> out) {
        IntroMarkup parser = new IntroMarkup(source, owner);
        int start = 0;
        boolean fenced = false;
        for (String line : parser.text.toString().split("\n", -1)) {
            String content = line.endsWith("\r") ? line.substring(0, line.length() - 1) : line;
            if (content.startsWith("```")) fenced = !fenced;
            else if (fenced) out.accept(parser.line(content, start, true));
            else parser.emitWithMedia(content, start, out);
            start += line.length() + 1;
        }
    }

    private void emitWithMedia(String content, int lineStart, Consumer<Line> out) {
        int lineEnd = lineStart + content.length();
        Matcher m = MEDIA_TOKEN.matcher(text).region(lineStart, lineEnd);
        int segStart = lineStart;
        boolean emittedMedia = false;
        while (m.find()) {
            IntroMedia media = resolveMediaToken(m);
            if (media == null) {
                continue;
            }
            if (m.start() > segStart) {
                int s = emittedMedia ? skipLeadingSpaces(segStart, m.start()) : segStart;
                int e = skipTrailingSpaces(s, m.start());
                if (e > s && !text.substring(s, e).isBlank()) {
                    out.accept(line(text.substring(s, e), s, false));
                }
            }
            out.accept(new Line(Kind.MEDIA, "", List.of(), media));
            emittedMedia = true;
            segStart = m.end();
        }
        if (!emittedMedia) {
            out.accept(line(content, lineStart, false));
        } else if (segStart < lineEnd) {
            int s = skipLeadingSpaces(segStart, lineEnd);
            int e = skipTrailingSpaces(s, lineEnd);
            if (e > s && !text.substring(s, e).isBlank()) {
                out.accept(line(text.substring(s, e), s, false));
            }
        }
    }

    private int skipLeadingSpaces(int start, int end) {
        while (start < end && Character.isWhitespace(text.charAt(start))) {
            start++;
        }
        return start;
    }

    private int skipTrailingSpaces(int start, int end) {
        while (end > start && Character.isWhitespace(text.charAt(end - 1))) {
            end--;
        }
        return end;
    }

    private static IntroMedia resolveMediaToken(Matcher m) {
        if (m.group("shortKind") != null) {
            String kind = m.group("shortKind").toLowerCase();
            String target = m.group("shortTarget");
            if ("img".equals(kind) || "image".equals(kind)) {
                return MediaUrlSafety.normalizeHttpUrl(target)
                        .map(uri -> IntroMedia.remoteImage(uri.toString(), ""))
                        .orElse(null);
            }
            return BilibiliMedia.parse(target)
                    .map(ref -> IntroMedia.bilibiliVideo(ref, ""))
                    .orElse(null);
        }
        String target = m.group("target");
        if (target == null) {
            return null;
        }
        String label = m.group("label");
        boolean isBang = m.group("bang") != null;
        String lower = target.toLowerCase();
        if (lower.startsWith("img:")) {
            return MediaUrlSafety.normalizeHttpUrl(target.substring(4))
                    .map(uri -> IntroMedia.remoteImage(uri.toString(), label))
                    .orElse(null);
        }
        if (lower.startsWith("image:")) {
            return MediaUrlSafety.normalizeHttpUrl(target.substring(6))
                    .map(uri -> IntroMedia.remoteImage(uri.toString(), label))
                    .orElse(null);
        }
        if (lower.startsWith("bilibili:")) {
            return BilibiliMedia.parse(target.substring(9))
                    .map(ref -> IntroMedia.bilibiliVideo(ref, label))
                    .orElse(null);
        }
        if (lower.startsWith("bili:")) {
            return BilibiliMedia.parse(target.substring(5))
                    .map(ref -> IntroMedia.bilibiliVideo(ref, label))
                    .orElse(null);
        }
        if (lower.startsWith("video:")) {
            return BilibiliMedia.parse(target.substring(6))
                    .map(ref -> IntroMedia.bilibiliVideo(ref, label))
                    .orElse(null);
        }
        var bili = BilibiliMedia.parse(target);
        if (bili.isPresent()) {
            return IntroMedia.bilibiliVideo(bili.get(), label);
        }
        if (isBang) {
            return MediaUrlSafety.normalizeHttpUrl(target)
                    .map(uri -> IntroMedia.remoteImage(uri.toString(), label))
                    .orElse(null);
        }
        return null;
    }

    private Line line(String line, int start, boolean fenced) {
        List<Span> parts = new ArrayList<>();
        int end = start + line.length();
        // 仅链接旧格式的独立阵营首行，不替换普通句子里的同名词，也不覆盖作者的颜色码。
        if (start == 0 && owner instanceof SREAbstractInfoClass && !line.isEmpty() && styles.getFirst().isEmpty()) {
            for (String id : List.of("civilian_faction", "sheriff_faction", "killer_faction", "neutral_faction", "modifier")) {
                TermIntroEntry term = new TermIntroEntry(id);
                if (line.equals(term.getName().getString())) {
                    parts.add(Span.link(IntroLink.of(term), line, Style.EMPTY, false));
                    return new Line(Kind.BODY, "", parts);
                }
            }
        }
        if (fenced) {
            literal(parts, start, end, CODE, false);
            return new Line(Kind.CODE, "", parts);
        }
        if (RULE.matcher(line).matches()) return new Line(Kind.RULE, "", parts);
        Kind kind = Kind.BODY;
        String prefix = "";
        Style style = Style.EMPTY;
        Matcher block = BLOCK.matcher(line);
        if (block.find()) {
            start += block.end();
            if (block.group(1) != null) {
                kind = switch (block.group(1).length()) {
                    case 1 -> Kind.TITLE;
                    case 2 -> Kind.SECTION;
                    default -> Kind.SUBTITLE;
                };
                style = HEADING;
            } else if (block.group(2) != null) {
                prefix = "•";
            } else {
                kind = block.group(3) == null ? Kind.QUOTE : Kind.valueOf(block.group(3));
                prefix = kind.symbol;
            }
        } else if (line.startsWith("【") && line.indexOf('】') > 1) {
            // 保留旧式小标题的括号和同一行内紧接的正文。
            int after = start + line.indexOf('】') + 1;
            inline(parts, start, after, HEADING, 0);
            start = after;
        }
        inline(parts, start, end, style, 0);
        return new Line(kind, prefix, parts);
    }

    private void inline(List<Span> parts, int start, int end, Style style, int depth) {
        if (depth >= 6) {
            literal(parts, start, end, style, false);
            return;
        }
        Matcher m = INLINE.matcher(text).region(start, end);
        while (m.find()) {
            literal(parts, start, m.start(), style, false);
            if (m.group("escape") != null) {
                literal(parts, m.start("escape"), m.end(), style, false);
            } else if (m.group("stat") != null) {
                Style value = style.applyTo(styles.get(m.start())).withColor(0x83E5DC).withBold(true);
                parts.add(new Span(m.group("stat"), value, null, false, true, null));
            } else if (m.group("code") != null) {
                literal(parts, m.start("code"), m.end("code"), CODE.applyTo(style), true);
            } else if (m.group("mark") != null) {
                Style nested = switch (m.group("mark")) {
                    case "***" -> style.withBold(true).withItalic(true);
                    case "**", "__" -> style.withBold(true);
                    case "~~" -> style.withStrikethrough(true);
                    case "==" -> style.withColor(0xFFDB77).withBold(true);
                    default -> style.withItalic(true);
                };
                inline(parts, m.start("inner"), m.end("inner"), nested, depth + 1);
            } else {
                String ref = m.group("url");
                if (ref == null) ref = m.group("square");
                if (ref == null) ref = m.group("brace");
                if (ref == null) ref = m.group("bare");
                // 目标后可跟绘制参数，例如 term:coins|icon:minigame_coin：只换显示图标，条目仍按冒号前的目标解析。
                String iconParam = null;
                int bar = ref.indexOf('|');
                if (bar > 0) {
                    for (String param : ref.substring(bar + 1).split("\\|")) {
                        if (param.startsWith("icon:")) {
                            iconParam = param.substring(5);
                            break;
                        }
                    }
                    ref = ref.substring(0, bar);
                }
                IntroKeyCap cap = ref.startsWith("key:") ? IntroKeyCap.resolve(ref.substring(4)) : null;
                IntroLink link = cap == null ? IntroLink.resolve(ref, owner) : null;
                if (link != null && iconParam != null) link = link.withIcon(iconParam, owner);
                Style inherited = style.applyTo(styles.get(m.start()));
                if (cap != null) {
                    parts.add(Span.key(cap, CODE.applyTo(inherited)));
                } else if (link != null) {
                    parts.add(Span.link(link, m.group("label"), inherited,
                            m.group("image") != null || ref.startsWith("icon:") && m.group("label") == null));
                } else {
                    literal(parts, m.start(), m.end(), style, false);
                }
            }
            start = m.end();
        }
        literal(parts, start, end, style, false);
    }

    private void literal(List<Span> parts, int start, int end, Style overlay, boolean badge) {
        while (start < end) {
            Style base = styles.get(start);
            int next = start + 1;
            while (next < end && styles.get(next) == base) next++;
            parts.add(new Span(text.substring(start, next), overlay.applyTo(base), null, false, badge, null));
            start = next;
        }
    }

    /** 非交互场景只显示引用名称，不展开目标的介绍，互相引用也不会递归。 */
    public static Component readable(Component source, Object owner) {
        String raw = source.getString();
        if (!raw.contains(":") && !raw.contains("*") && !raw.contains("_") && !raw.contains("`")
                && !raw.contains("#") && !raw.contains(">") && !raw.contains("~~") && !raw.contains("==")
                && !raw.contains("---") && !raw.contains("[") && !raw.contains("http")
                && !raw.contains("\\n")
                && !BLOCK.matcher(raw).find()) return source;
        MutableComponent result = Component.empty();
        parse(source, owner, line -> {
            if (!result.getSiblings().isEmpty()) result.append("\n");
            if (line.kind == Kind.MEDIA && line.media != null) {
                result.append(Component.literal(line.media.readableLabel()));
                return;
            }
            if (!line.prefix.isEmpty()) result.append(line.prefix + " ");
            if (line.kind == Kind.RULE) result.append("───");
            if (line.spans.isEmpty()) result.append(Component.empty());
            for (Span span : line.spans) {
                String value = span.keyCap == null ? span.text : span.keyCap.readable();
                result.append(Component.literal(value.replace("\\n", "\n")).setStyle(span.style));
            }
        });
        return result;
    }
}
