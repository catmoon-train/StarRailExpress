package io.wifi.starrailexpress.game.modes.funny.nianshou;

/** 本局烟花枪药室的三档伤害。各档独立配置，不要求递增。 */
public record NianGunDamage(int base, int first, int second) {
    public static final int MAX = 9999;
    public static final NianGunDamage DEFAULT = new NianGunDamage(4, 5, 6);

    public NianGunDamage {
        if (!valid(base) || !valid(first) || !valid(second)) {
            throw new IllegalArgumentException("烟花枪各档伤害必须在 1 到 " + MAX + " 之间");
        }
    }

    private static boolean valid(int value) { return value >= 1 && value <= MAX; }

    public int atLevel(int level) {
        return switch (level) {
            case 0 -> base;
            case 1 -> first;
            case 2 -> second;
            default -> throw new IllegalArgumentException("无效的烟花枪药室等级");
        };
    }
}
