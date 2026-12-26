package org.agmas.noellesroles.client.intro;

import io.wifi.starrailexpress.client.media.BilibiliMedia;

/** 介绍页可嵌入的远程图片或 B 站视频块。 */
public record IntroMedia(
        Kind kind,
        String url,
        String caption,
        BilibiliMedia.BilibiliRef bilibili,
        int requestedWidth,
        int requestedHeight) {
    public enum Kind {
        REMOTE_IMAGE,
        BILIBILI_VIDEO
    }

    public record LabelAndSize(String caption, int width, int height) {
    }

    public static IntroMedia remoteImage(String url, String rawLabel) {
        LabelAndSize parsed = parseSizeHint(rawLabel);
        return new IntroMedia(Kind.REMOTE_IMAGE, url, parsed.caption(), null, parsed.width(), parsed.height());
    }

    public static IntroMedia bilibiliVideo(BilibiliMedia.BilibiliRef ref, String rawLabel) {
        LabelAndSize parsed = parseSizeHint(rawLabel);
        return new IntroMedia(Kind.BILIBILI_VIDEO, ref.watchUrl(), parsed.caption(), ref, parsed.width(), parsed.height());
    }

    /** 支持 `说明|240x135` 或 `说明|120` 尺寸提示。 */
    public static LabelAndSize parseSizeHint(String rawLabel) {
        if (rawLabel == null || rawLabel.isEmpty()) {
            return new LabelAndSize("", 0, 0);
        }
        int bar = rawLabel.lastIndexOf('|');
        if (bar < 0) {
            return new LabelAndSize(rawLabel.trim(), 0, 0);
        }
        String hint = rawLabel.substring(bar + 1).trim().toLowerCase();
        String caption = rawLabel.substring(0, bar).trim();
        int xIdx = hint.indexOf('x');
        if (xIdx > 0) {
            int w = parsePositive(hint.substring(0, xIdx).trim());
            int h = parsePositive(hint.substring(xIdx + 1).trim());
            if (w > 0 && h > 0) {
                return new LabelAndSize(caption, w, h);
            }
            return new LabelAndSize(rawLabel.trim(), 0, 0);
        }
        int h = parsePositive(hint);
        if (h > 0) {
            return new LabelAndSize(caption, 0, h);
        }
        return new LabelAndSize(rawLabel.trim(), 0, 0);
    }

    private static int parsePositive(String value) {
        try {
            int parsed = Integer.parseInt(value);
            return parsed > 0 ? Math.min(parsed, 1024) : 0;
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    public String readableLabel() {
        if (kind == Kind.BILIBILI_VIDEO) {
            String id = bilibili == null ? "bilibili" : bilibili.displayId();
            return caption.isEmpty() ? "[▶ B站视频: " + id + "]" : "[▶ B站视频: " + caption + "]";
        }
        return caption.isEmpty() ? "[图片]" : "[图片: " + caption + "]";
    }
}
