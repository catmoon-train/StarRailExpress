package org.agmas.noellesroles.game.roles.neutral.priest;
import io.wifi.utils.SreI18n;

/**
 * 神父咏诵台词。服务端按三种语言原文校验，避免只认翻译键。
 */
public final class PriestLyrics {

    public static final int COUNT = 15;

    public static final String[] ZH = {
            SreI18n.tr("sre.auto.9296508a5004"),
            SreI18n.tr("sre.auto.88ad774da687"),
            SreI18n.tr("sre.auto.1ddb855aa7f3"),
            SreI18n.tr("sre.auto.4ce2b74eeac4"),
            SreI18n.tr("sre.auto.88ad774da687"),
            SreI18n.tr("sre.auto.b5436424ad7f"),
            SreI18n.tr("sre.auto.88ad774da687"),
            SreI18n.tr("sre.auto.e68d08c6d0d6"),
            SreI18n.tr("sre.auto.f70dec073c9b"),
            SreI18n.tr("sre.auto.6a11de827355"),
            SreI18n.tr("sre.auto.62c8ff7d4f7d"),
            SreI18n.tr("sre.auto.88ad774da687"),
            SreI18n.tr("sre.auto.e68d08c6d0d6"),
            SreI18n.tr("sre.auto.d04367b81aaf"),
            SreI18n.tr("sre.auto.a3767a241329")
    };

    public static final String[] TW = {
            SreI18n.tr("sre.auto.38286f93a361"),
            SreI18n.tr("sre.auto.f635fac3c677"),
            SreI18n.tr("sre.auto.de6e9a257abe"),
            SreI18n.tr("sre.auto.6f41ffc1c17a"),
            SreI18n.tr("sre.auto.f635fac3c677"),
            SreI18n.tr("sre.auto.c134f4a97c6d"),
            SreI18n.tr("sre.auto.f635fac3c677"),
            SreI18n.tr("sre.auto.b76770e4409d"),
            SreI18n.tr("sre.auto.aaf090851dba"),
            SreI18n.tr("sre.auto.6a11de827355"),
            SreI18n.tr("sre.auto.cc5cca4fcf5b"),
            SreI18n.tr("sre.auto.f635fac3c677"),
            SreI18n.tr("sre.auto.b76770e4409d"),
            SreI18n.tr("sre.auto.d04367b81aaf"),
            SreI18n.tr("sre.auto.403343a53335")
    };

    public static final String[] EN = {
            "Spiral Staircase",
            "Rhinoceros Beetle",
            "Desolation Row",
            "Fig Tart",
            "Rhinoceros Beetle",
            "Via Dolorosa",
            "Rhinoceros Beetle",
            "Singularity Point",
            "Giotto",
            "Angel",
            "Hydrangea",
            "Rhinoceros Beetle",
            "Singularity Point",
            "Secret Emperor",
            "Time is about to accelerate Made in Heaven"
    };

    private PriestLyrics() {
    }

    public static String translationKey(int index) {
        return "screen.noellesroles.priest.lyric." + index;
    }

    public static boolean matches(int index, String input) {
        if (input == null || index < 0 || index >= COUNT) {
            return false;
        }
        String text = normalize(input);
        if (text.isEmpty()) {
            return false;
        }
        return text.equals(normalize(ZH[index]))
                || text.equals(normalize(TW[index]))
                || text.equalsIgnoreCase(normalize(EN[index]));
    }

    private static String normalize(String text) {
        return text.trim().replaceAll("\\s+", " ");
    }
}
