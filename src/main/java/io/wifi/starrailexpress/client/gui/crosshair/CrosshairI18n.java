package io.wifi.starrailexpress.client.gui.crosshair;

import net.minecraft.locale.Language;

/** 准星模块翻译键解析：未初始化 Minecraft 语言表时回退为键名本身。 */
public final class CrosshairI18n {
    private CrosshairI18n() {
    }

    /** 解析单个翻译键。 */
    public static String get(String key) {
        try {
            return Language.getInstance().getOrDefault(key, key);
        } catch (Throwable ignored) {
            return key;
        }
    }

    /** 解析带 String.format 参数的翻译键。 */
    public static String get(String key, Object... args) {
        String value = get(key);
        return args.length == 0 ? value : String.format(value, args);
    }
}
