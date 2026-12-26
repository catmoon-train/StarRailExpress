package io.wifi.starrailexpress.client.gui;

import io.wifi.starrailexpress.api.replay.ReplayTone;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.FormattedCharSink;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

public record ReplayChatLine(FormattedCharSequence text, ReplayTone tone, int index, int count)
        implements FormattedCharSequence {
    @Override
    public boolean accept(FormattedCharSink sink) {
        return text.accept(sink);
    }

    public static List<FormattedCharSequence> wrap(FormattedText source,
            Function<FormattedText, List<FormattedCharSequence>> wrap) {
        if (!(source instanceof Component message)) return wrap.apply(source);
        ReplayTone tone = ReplayTone.fromRow(message);
        if (tone != null) {
            var lines = new ArrayList<FormattedCharSequence>();
            append(lines, tone, wrap.apply(message));
            return lines;
        }
        if (!(message.getContents() instanceof TranslatableContents key)
                || !key.getKey().equals("sre.replay.report")) return wrap.apply(source);
        var lines = new ArrayList<FormattedCharSequence>();
        for (Component row : message.getSiblings()) {
            ReplayTone rowTone = ReplayTone.fromRow(row);
            if (rowTone != null) append(lines, rowTone, wrap.apply(row));
            else if (!row.getString().equals("\n")) return wrap.apply(source);
        }
        return lines;
    }

    private static void append(List<FormattedCharSequence> output, ReplayTone tone, List<FormattedCharSequence> parts) {
        for (int i = 0; i < parts.size(); i++) output.add(new ReplayChatLine(parts.get(i), tone, i, parts.size()));
    }

    // 聊天从下往上画；滚动切掉末行时由最下方可见行接管背景。
    public int backdropRows(int fromBottom, int visibleRows) {
        if (index != count - 1 && fromBottom != 0) return 0;
        return Math.min(index + 1, visibleRows - fromBottom);
    }
}
