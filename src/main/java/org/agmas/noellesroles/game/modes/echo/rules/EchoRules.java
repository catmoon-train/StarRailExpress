package org.agmas.noellesroles.game.modes.echo.rules;
import io.wifi.utils.SreI18n;

/** 不可热改的模式基线；服务器时间统一以暂停感知的逻辑 tick 表示。 */
public final class EchoRules {
    public static final int TICKS_PER_SECOND = 20;
    public static final int SAFE_TICKS = 400;
    private EchoRules() { }

    public static int secondsToTicks(int seconds) {
        if (seconds < 0) throw new IllegalArgumentException(SreI18n.tr("sre.auto.fe8a7c088f0e"));
        return Math.multiplyExact(seconds, TICKS_PER_SECOND);
    }
}
