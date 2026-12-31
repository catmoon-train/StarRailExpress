package io.wifi.starrailexpress.game.modes.funny.nianshou;

import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianShouRules.Skill;

/** 围猎开局时只读一次服务端设置。手写配置越界时只回退该招，不影响另两招。 */
public record NianBeastDamage(int claw, int charge, int roar) {
    public static final int CLAW = 10, CHARGE = 16, ROAR = 6, MAX = 9999;

    public NianBeastDamage {
        if (claw < 1 || claw > MAX) claw = CLAW;
        if (charge < 1 || charge > MAX) charge = CHARGE;
        if (roar < 1 || roar > MAX) roar = ROAR;
    }

    static NianBeastDamage snapshot(SREConfig config) {
        return new NianBeastDamage(config.nianClawDamage, config.nianChargeDamage, config.nianRoarDamage);
    }

    int forSkill(Skill skill) {
        return switch (skill) {
            case CLAW -> claw;
            case CHARGE -> charge;
            case ROAR -> roar;
            default -> throw new IllegalArgumentException("不是年兽攻击：" + skill);
        };
    }
}
