package org.agmas.noellesroles.game.roles.shinjuku;

/** 每场独立结算。只对通过精防、无下限与保护判定的命中计入伤害。 */
final class ShinjukuTechniques {
    private int dismantleRemainder = 4, cleaveRemainder = 4;

    static boolean throughCover(int kind) {
        return kind == 9 || kind == 10 || kind == 14 || kind == 18;
    }

    static boolean sustained(int kind) {
        return kind == 16 || kind == 17 || kind == 18 || kind == ShinjukuNet.MERGE;
    }

    int total(int kind, int base, boolean inherited) {
        if (sustained(kind)) return Math.max(1, Math.round(base * 1.225f * (inherited ? .85f : 1f)));
        if (kind == 13 || kind == 14) return Math.round(base * 1.375f);
        if (kind != 9 && kind != 10) return base;
        // 每刀 2 × 11/8 = 2.75，解与捌分别保留余数，避免每刀都进位成 3 点。
        int eighths = base * 11 + (kind == 9 ? dismantleRemainder : cleaveRemainder);
        if (kind == 9) dismantleRemainder = eighths % 8;
        else cleaveRemainder = eighths % 8;
        return eighths / 8;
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
