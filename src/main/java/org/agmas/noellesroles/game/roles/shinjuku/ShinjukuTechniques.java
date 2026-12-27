package org.agmas.noellesroles.game.roles.shinjuku;

/** 每场独立结算。只对通过精防、无下限与保护判定的命中计入伤害。 */
final class ShinjukuTechniques {
    private int dismantles, cleaves;

    static int cooldown(int kind) {
        return switch (kind) {
            case 9 -> 14;
            case 10, 17 -> 64;
            case 13 -> 240;
            case 14 -> 320;
            case 16 -> 60;
            case 18 -> 160;
            default -> throw new IllegalArgumentException("未知术式：" + kind);
        };
    }

    static int range(int kind, boolean charged) {
        return switch (kind) {
            case 9 -> 46;
            case 10 -> 18;
            case 13 -> 50;
            case 14, 18 -> 100;
            case 16, 17 -> charged ? 44 : 24;
            default -> throw new IllegalArgumentException("未知术式：" + kind);
        };
    }

    static int meleeInterval(boolean sukuna, int kind) {
        if (kind == 4) return 9;
        return sukuna && (kind == 1 || kind == 2) ? 5 : 6;
    }

    /** 展延只卸正面的苍、赫；短冲可顶着术式前进，出拳至收招期间不能卸力。 */
    static boolean dampens(int kind, boolean amplifying, boolean facing, boolean dashing, boolean attacking) {
        return (kind == 16 || kind == 17) && amplifying && facing && (dashing || !attacking);
    }

    static int chant(boolean red, int slot, boolean evolved, boolean home) {
        if (slot == 5) return 20;
        if (red) return (int)Math.ceil((slot == 3 ? 16 : 24) * (evolved ? .8 : 1));
        if (slot == 4) return 40;
        return (int)Math.ceil(((slot == 3 ? 22 : 14) + (evolved ? 5 : 0)) * (home ? .85 : 1));
    }

    /** 直接列出一次命中的总伤害；火矢仅在完整领域内取强化档。 */
    static int power(int kind, boolean empowered) {
        return switch (kind) {
            case 9, 10 -> 2;
            case 13 -> empowered ? 32 : 21;
            case 14 -> 30;
            case 16 -> empowered ? 12 : 6;
            case 17 -> empowered ? 17 : 9;
            case 18 -> empowered ? 32 : 14;
            case ShinjukuNet.MERGE -> 36;
            default -> throw new IllegalArgumentException("未知术式：" + kind);
        };
    }

    static boolean throughCover(int kind) {
        return kind == 9 || kind == 10 || kind == 14 || kind == 18;
    }

    static boolean sustained(int kind) {
        return kind == 16 || kind == 17 || kind == 18 || kind == ShinjukuNet.MERGE;
    }

    int total(int kind, int base, boolean inherited) {
        // 解、捌各自每两刀补一点，只统计通过防御判定的刀次，平均每刀 2.5 点。
        if (kind == 9) return base + (++dismantles & 1);
        if (kind == 10) return base + (++cleaves & 1);
        return inherited && sustained(kind) ? Math.round(base * .85f) : base;
    }

    /** 在分摊余波前只结算一次减伤，展延与普通防御不叠加。 */
    static int defendedDamage(int amount, boolean blocked, boolean dampened) {
        if (blocked) return Math.max(1, amount / 3);
        return dampened ? (amount + 1) / 2 : amount;
    }

    /** 每次未格挡的有效命中只判一次，余波不会再次打断。 */
    static boolean interrupts(boolean red, int slot, int damage, int roll) {
        if (roll >= 20) return false;
        if (slot == 5) return damage >= 5;
        if (red) return slot == 3 || slot == 4;
        return slot >= 1 && slot <= 3 || slot == 4 && damage >= 5;
    }

    static int stun(int kind, int amount, int streak) {
        if (kind == 23) return 2;
        int base;
        if (sustained(kind)) base = amount >= 20 ? 9 : 7;
        else if (kind == 9 || kind == 10) base = 4;
        else if (kind > 5) base = amount >= 10 ? 7 : 5;
        else base = amount >= 5 ? 5 : 3;
        return Math.max(1, base - streak);
    }

    /** 首段约 40%，余下每 3 刻一段；低伤害时为后三段各保留至少一点。 */
    static int pulse(int total, int index) {
        int first = Math.min(total - 3, (total * 2 + 2) / 5);
        if (index == 0) return first;
        int rest = total - first;
        return (rest * index + 1) / 3 - (rest * (index - 1) + 1) / 3;
    }
}
