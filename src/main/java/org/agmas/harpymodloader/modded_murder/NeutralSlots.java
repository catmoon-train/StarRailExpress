package org.agmas.harpymodloader.modded_murder;

/** 一局中立名额的分布。只拆分已有名额，不改变人数公式或管理员设定的总数。 */
public record NeutralSlots(int independent, int killer, int other) {
    public static boolean enabled(int participants) {
        return participants >= 18;
    }

    static NeutralSlots split(int total, boolean extraIndependent) {
        int base = total / 3;
        // 整除时严格均分；否则在相邻两个整数中，把偶数分给杀手方。
        int killer = total % 3 == 0 ? base : base + (base % 2);
        int rest = total - killer;
        int independent = rest / 2 + (extraIndependent ? rest % 2 : 0);
        return new NeutralSlots(independent, killer, rest - independent);
    }
}
