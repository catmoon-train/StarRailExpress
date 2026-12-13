package io.wifi.starrailexpress.client.gui.crosshair;

import io.wifi.utils.SreI18n;

/** 准星模块翻译键解析：复用全局 {@link SreI18n}，未命中时回退为键名本身。 */
public final class CrosshairI18n {
    private CrosshairI18n() {
    }

    /** 解析单个翻译键。 */
    public static String get(String key) {
        return SreI18n.tr(key);
    }

    /** 解析带 String.format 参数的翻译键。 */
    public static String get(String key, Object... args) {
        return SreI18n.tr(key, args);
    }
}
