package org.agmas.noellesroles.game.modes.biohazard;

import java.util.List;
import java.util.Locale;

/** 两个独立形态池。界面和服务端共享同一组数值；只缩放基础血量，不放大卡牌。 */
public enum BioStrain {
    // 母体、生命百分比、对平民/英雄的基础结算伤害、爪击间隔(tick)、专属技能冷却(秒)、主题色
    BASTION(true, 110, 23, 41, 30, 24, 0xFF83BDDF),
    MATRON(true, 100, 23, 39, 28, 25, 0xFF7ADAB0),
    TEMPEST(true, 88, 24, 39, 23, 18, 0xFFFFAD62),
    SEER(true, 94, 26, 43, 26, 22, 0xFFC7A2FF),
    WARDEN(true, 103, 27, 46, 30, 23, 0xFFFF7979),

    RAVAGER(false, 97, 15, 31, 26, 18, 0xFFFF806B),
    SKITTER(false, 86, 13, 27, 23, 14, 0xFFFFCA65),
    SHADE(false, 90, 16, 33, 28, 22, 0xFFBB94FF),
    LEECH(false, 96, 13, 28, 26, 20, 0xFF69DDB9),
    HUSK(false, 115, 15, 32, 31, 24, 0xFF85B8F3);

    public static final int CHOICE_SECONDS = 15;
    private static final List<BioStrain> MOTHERS = List.of(BASTION, MATRON, TEMPEST, SEER, WARDEN);
    private static final List<BioStrain> INFECTED = List.of(RAVAGER, SKITTER, SHADE, LEECH, HUSK);
    private static final BioStrain[] ALL = values();
    public final boolean mother;
    public final int hpPercent, clawTicks, cooldownSeconds, color;
    private final int civilianDamage, heroDamage;

    BioStrain(boolean mother, int hpPercent, int civilianDamage, int heroDamage, int clawTicks, int cooldownSeconds, int color) {
        this.mother = mother;
        this.hpPercent = hpPercent;
        this.civilianDamage = mother ? Math.round(civilianDamage * 1.5F) : civilianDamage;
        this.heroDamage = mother ? Math.round(heroDamage * 1.5F) : heroDamage;
        this.clawTicks = clawTicks;
        this.cooldownSeconds = cooldownSeconds;
        this.color = color;
    }

    public String key() { return "biohazard.strain." + name().toLowerCase(Locale.ROOT); }
    public int damage(boolean hunter) { return hunter ? heroDamage : civilianDamage; }
    public static List<BioStrain> pool(boolean mother) { return mother ? MOTHERS : INFECTED; }
    public static BioStrain byId(int id) { return id >= 0 && id < ALL.length ? ALL[id] : null; }

    public static BioStrain resolve(boolean mother, int id, long now, long deadline) {
        if (deadline <= 0) return null;
        if (now >= deadline) return pool(mother).getFirst();
        BioStrain requested = byId(id);
        return requested != null && requested.mother == mother ? requested : null;
    }

    public static int unscaledHp(int players, boolean mother, boolean evolved) {
        if (mother) return BiohazardRules.terminatorBaseHp(players);
        return evolved ? BiohazardRules.bruteBaseHp(players) : BiohazardRules.infectedBaseHp(players);
    }

    public int baseHp(int players, boolean evolved) {
        return Math.round(unscaledHp(players, mother, evolved) * hpPercent / 100F);
    }

    public static int adjustedHp(int current, int before, int after) {
        if (current <= 0) return 0;
        return Math.clamp(Math.round(current * (double) after / Math.max(1, before)), 1, after);
    }
}
