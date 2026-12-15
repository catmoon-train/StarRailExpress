package org.agmas.noellesroles.game.modes.breach;

/** 保留带入本回合的旧甲，退款只能恢复旧甲和本轮支出。 */
public record ArmorTrade(int original, int paid, int points, int cash) {
    public static int price(int id) { return id == 20 ? 400 : id == 21 ? 1000 : 0; }
    public ArmorTrade exchange(int id, boolean sell) {
        int cost = price(id);
        if (cost == 0) return this;
        if (sell) return paid == cost ? new ArmorTrade(original, 0, original, cash + paid) : this;
        int target = id == 20 ? 25 : 50;
        if (cost == paid || cash + paid < cost || original >= target) return this;
        return new ArmorTrade(original, cost, target, cash + paid - cost);
    }
}
