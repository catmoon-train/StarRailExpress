package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.game.modes.funny.nianshou.NianGunDamage;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianSettings;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianSettings.Band;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianSettings.Invalid;

import java.util.ArrayList;
import java.util.List;

/** 编辑中的空值不能提前转成 0；只有分段的三个可选字段允许留空继承。 */
final class NianConfigDraft {
    final List<Row> rows = new ArrayList<>();
    final String[] damage = new String[3];
    boolean dynamic;
    String beastHealth, hunterHealth, minutes;

    static final class Row {
        String min = "", max = "", beasts = "", beastHp = "", hunterHp = "";

        Row() {}

        Row(Band b) {
            min = Integer.toString(b.min());
            max = Integer.toString(b.max());
            beasts = optional(b.beasts());
            beastHp = optional(b.beastHealth());
            hunterHp = optional(b.hunterHealth());
        }

        private static String optional(int n) { return n == 0 ? "" : Integer.toString(n); }

        Band parse(int row) {
            return new Band(number(min, "range", row), number(max, "range", row),
                    beasts.isEmpty() ? 0 : number(beasts, "count", row),
                    beastHp.isEmpty() ? 0 : number(beastHp, "health", row),
                    hunterHp.isEmpty() ? 0 : number(hunterHp, "health", row));
        }
    }

    NianConfigDraft(NianSettings settings) {
        dynamic = settings.fixedBeastHealth() == 0;
        beastHealth = dynamic ? "" : Integer.toString(settings.fixedBeastHealth());
        hunterHealth = Integer.toString(settings.hunterHealth());
        minutes = Integer.toString(settings.minutes());
        for (int i = 0; i < damage.length; i++) damage[i] = Integer.toString(settings.damage().atLevel(i));
        for (Band b : settings.bands()) rows.add(new Row(b));
    }

    private static int number(String value, String error, int row) {
        try {
            int n = Integer.parseInt(value);
            if (n > 0) return n;
        } catch (NumberFormatException ignored) {
            // 尚未输入完整的数字或溢出时，保留原输入并指出对应的字段。
        }
        throw new Invalid(error, row);
    }

    NianSettings settings(int safeSeconds) {
        var bands = new ArrayList<Band>(rows.size());
        for (int i = 0; i < rows.size(); i++) bands.add(rows.get(i).parse(i + 1));
        NianGunDamage gun;
        try {
            gun = new NianGunDamage(number(damage[0], "damage", 0), number(damage[1], "damage", 0),
                    number(damage[2], "damage", 0));
        } catch (IllegalArgumentException ex) {
            throw new Invalid("damage", 0);
        }
        var settings = new NianSettings(dynamic ? 0 : number(beastHealth, "health", 0),
                number(hunterHealth, "health", 0), gun, number(minutes, "minutes", 0), bands);
        if (!settings.longerThanSafety(safeSeconds)) throw new Invalid("safety", 0);
        return settings;
    }
}
