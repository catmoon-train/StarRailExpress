package org.agmas.noellesroles.vehicle;

import java.util.Locale;

/** 两个挂点共用武器定义，不共用弹匣、扳机或冷却。顺序同时用于特效协议。 */
public enum MechWeapon {
    //     弹量  装填  预热  间隔  伤害  射程  按住连发
    SABER(    0,   0,   0,  12,   6,  4.2, false),
    PULSE(   18,  30,   0,   4,   5,   56, true),
    CANNON(  44,  44,   8,   2,   4,   44, true),
    ROCKET(   3,  52,   0,  16,   6,   72, false),
    BEAM(     0,   0,  14,  10,   6,   92, false);

    public static final double SABER_HALF_ANGLE = Math.toRadians(49);
    public final String id;
    public final int capacity, reloadTicks, chargeTicks, cooldownTicks, damage;
    public final double range;
    /** 机炮完成一次旋起后持续射击；光束蓄满自动发射一发，松开才能再次蓄力。 */
    public final boolean automatic;

    MechWeapon(int capacity, int reloadTicks, int chargeTicks, int cooldownTicks, int damage,
               double range, boolean automatic) {
        this.id = name().toLowerCase(Locale.ROOT);
        this.capacity = capacity;
        this.reloadTicks = reloadTicks;
        this.chargeTicks = chargeTicks;
        this.cooldownTicks = cooldownTicks;
        this.damage = damage;
        this.range = range;
        this.automatic = automatic;
    }
}
