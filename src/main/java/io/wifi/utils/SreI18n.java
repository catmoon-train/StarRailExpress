package io.wifi.utils;

import net.minecraft.locale.Language;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 全局翻译键解析工具。代码中只保留翻译键，文本统一由各语言 JSON 提供。
 *
 * <p>解析优先级：
 * <ol>
 * <li>当前语言表（客户端由 Minecraft 加载；专用服务器由 {@link ServerLanguageManager}
 * 安装合并语言表后提供）命中该键时，直接使用对应语言的文本。</li>
 * <li>当前语言表未命中时，回退到本模组的源语言 {@code zh_cn} 文本，
 * 保证专用服务器未配置 {@code loadServerLanguageId} 时仍能显示中文，
 * 而不是把 "sre.auto.xxxx" 这样的键名暴露给玩家。</li>
 * <li>源语言也没有时返回键名本身。</li>
 * </ol>
 */
public final class SreI18n {
    private static final String SOURCE_LANG = "/assets/starrailexpress/lang/zh_cn.json";
    private static final Map<String, String> SOURCE_FALLBACK = new HashMap<>();

    static {
        try (InputStream in = SreI18n.class.getResourceAsStream(SOURCE_LANG)) {
            if (in != null) {
                Language.loadFromJson(in, SOURCE_FALLBACK::put);
            }
        } catch (Exception ignored) {
            // 源语言文件不可用时保持空表，解析将退化为返回键名
        }
    }

    private SreI18n() {
    }

    /** 解析翻译键；未命中时回退到源语言文本，再退回键名。 */
    public static String tr(String key) {
        try {
            Language language = Language.getInstance();
            if (language.has(key)) {
                String value = language.getOrDefault(key, key);
                if (value != null && !value.isEmpty()) {
                    return value;
                }
            }
        } catch (Throwable ignored) {
            // 语言表不可用时走源语言回退
        }
        String fallback = SOURCE_FALLBACK.get(key);
        return fallback == null ? key : fallback;
    }

    /** 解析带 {@code String.format} 占位符的翻译键。 */
    public static String tr(String key, Object... args) {
        String pattern = tr(key);
        return args.length == 0 ? pattern : String.format(Locale.ROOT, pattern, args);
    }

    /**
     * 解析翻译键；未命中时返回调用方给定的默认值。
     * <p>
     * 用于「键由玩家自定义」的场景（例如自定义物品 id）：有翻译键就用译文，
     * 没有就退回配置里玩家自己填的名字，而不是把键名暴露给玩家。
     */
    public static String trOrDefault(String key, String fallback) {
        if (key != null && !key.isEmpty()) {
            try {
                Language language = Language.getInstance();
                if (language.has(key)) {
                    String value = language.getOrDefault(key, "");
                    if (value != null && !value.isEmpty()) {
                        return value;
                    }
                }
            } catch (Throwable ignored) {
                // 语言表不可用时走源语言回退
            }
            String source = SOURCE_FALLBACK.get(key);
            if (source != null && !source.isEmpty()) {
                return source;
            }
        }
        return fallback;
    }
}
