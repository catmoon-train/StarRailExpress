package io.wifi.starrailexpress.game.modes.funny.nianshou;

import java.util.List;
import java.util.Objects;

/** 只读的围猎开局规则。固定血量为 0 表示动态计算，分段中的 0 表示继承。 */
public record NianSettings(int fixedBeastHealth, int hunterHealth, NianGunDamage damage, int minutes, List<Band> bands) {
    public static final int MAX_BANDS = 64, MAX_PLAYERS = 9999, MAX_HEALTH = 99999, MAX_MINUTES = 99;
    public static final NianSettings DEFAULT = new NianSettings(0, NianShouRules.HUNTER_HEALTH, NianGunDamage.DEFAULT, 5, List.of());

    public record Band(int min, int max, int beasts, int beastHealth, int hunterHealth) {}
    public record Teams(int beasts, int beastHealth, int hunters, int hunterHealth, int bandNumber) {}

    /** 行号按面板顺序从 1 开始，0 表示通用设置。 */
    public static final class Invalid extends IllegalArgumentException {
        public final int row;

        public Invalid(String reason, int row) {
            super(reason);
            this.row = row;
        }
    }

    public NianSettings {
        Objects.requireNonNull(damage);
        if (minutes < 1 || minutes > MAX_MINUTES) throw new Invalid("minutes", 0);
        if (fixedBeastHealth < 0 || fixedBeastHealth > MAX_HEALTH || hunterHealth < 1 || hunterHealth > MAX_HEALTH)
            throw new Invalid("health", 0);
        if (bands.size() > MAX_BANDS) throw new Invalid("limit", 0);
        bands = List.copyOf(bands);
        for (int i = 0; i < bands.size(); i++) {
            Band b = bands.get(i);
            if (b.min < 2 || b.max < b.min || b.max > MAX_PLAYERS) throw new Invalid("range", i + 1);
            if (b.beasts < 0 || b.beasts >= b.min) throw new Invalid("count", i + 1);
            if (b.beastHealth < 0 || b.beastHealth > MAX_HEALTH || b.hunterHealth < 0 || b.hunterHealth > MAX_HEALTH)
                throw new Invalid("health", i + 1);
            for (int j = 0; j < i; j++) {
                Band other = bands.get(j);
                if (b.min <= other.max && other.min <= b.max) throw new Invalid("overlap", i + 1);
            }
        }
    }

    public int startMinutes(int explicit, int override) {
        return explicit > 0 ? explicit : override > 0 ? override : minutes;
    }

    public boolean longerThanSafety(int safeSeconds) {
        return minutes * 60 > safeSeconds;
    }

    /** 面板预览和正式分配共用；先确定双方人数，再用实际讨伐者人数计算每只血量。 */
    public Teams resolve(int players) {
        if (players < 2) throw new IllegalArgumentException("围猎至少需要两名参赛者");
        int beasts = Math.max(1, players / 6);
        int hp = fixedBeastHealth, hunterHp = hunterHealth, band = 0;
        for (int i = 0; i < bands.size(); i++) {
            Band b = bands.get(i);
            if (players < b.min || players > b.max) continue;
            if (b.beasts > 0) beasts = b.beasts;
            if (b.beastHealth > 0) hp = b.beastHealth;
            if (b.hunterHealth > 0) hunterHp = b.hunterHealth;
            band = i + 1;
            break;
        }
        int hunters = players - beasts;
        if (hp == 0) hp = 60 + Math.ceilDiv(60 * hunters, beasts);
        return new Teams(beasts, hp, hunters, hunterHp, band);
    }
}
