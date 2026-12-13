package io.wifi.utils;

import net.minecraft.locale.Language;

import java.util.Locale;

/**
 * 全局翻译键解析工具。代码中只保留翻译键，文本统一由各语言 JSON 提供。
 *
 * <p>客户端由 Minecraft 语言表解析；专用服务器由 {@link ServerLanguageManager}
 * 安装合并语言表后解析。语言表不可用或键缺失时回退为键名，避免异常。
 */
public final class SreI18n {
    private SreI18n() {
    }

    /** 解析翻译键；未命中时返回键名本身。 */
    public static String tr(String key) {
        try {
            String value = Language.getInstance().getOrDefault(key, key);
            return value == null ? key : value;
        } catch (Throwable ignored) {
            return key;
        }
    }

    /** 解析带 {@code String.format} 占位符的翻译键。 */
    public static String tr(String key, Object... args) {
        String pattern = tr(key);
        return args.length == 0 ? pattern : String.format(Locale.ROOT, pattern, args);
    }
}
