package org.agmas.noellesroles.game.modes.breach;

/** 单槽结算。original 为 null 表示无购买凭证；原来空槽则保存一份 gun 为 null 的快照。 */
record GunTrade(Gear current, Gear original, int cash) {
    record Gear(Arsenal gun, int loaded, int spare) {}

    int paid() { return original == null ? 0 : current.gun.price; }

    GunTrade exchange(Arsenal target, boolean sell) {
        if (sell) {
            if (target != current.gun || paid() <= 0) return this;
            return new GunTrade(original, null, cash + paid());
        }
        if (current.gun == target || cash + paid() < target.price) return this;
        if (current.gun != null && current.gun.slot() != target.slot()) return this;
        // 连续换购只替换已付费的装备，不覆盖首次购买前的枪和弹药。
        Gear restore = original == null ? current : original;
        Gear next = new Gear(target, target.capacity, target.capacity * 3);
        return new GunTrade(next, target.price == 0 ? null : restore, cash + paid() - target.price);
    }
}
