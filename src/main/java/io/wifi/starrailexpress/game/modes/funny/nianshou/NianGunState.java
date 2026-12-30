package io.wifi.starrailexpress.game.modes.funny.nianshou;

/** 烟花枪的不可变改装快照。材料为可用余额，消耗量由三个等级唯一确定；弹药另计。 */
public record NianGunState(int chamber, int fuse, int barrel, int materials) {
    public static final int CHAMBER = 0, FUSE = 1, BARREL = 2;
    public static final int MAX_LEVEL = 2, MAX_MATERIALS = 9;
    public static final NianGunState INITIAL = new NianGunState(0, 0, 0, 0);

    public NianGunState {
        if (chamber < 0 || chamber > MAX_LEVEL || fuse < 0 || fuse > MAX_LEVEL
                || barrel < 0 || barrel > MAX_LEVEL || materials < 0
                || materials > MAX_MATERIALS - spent(chamber) - spent(fuse) - spent(barrel)) {
            throw new IllegalArgumentException("无效的烟花枪等级或材料余额");
        }
    }

    private static int spent(int level) { return level * (level + 1) / 2; }

    public int collected() { return materials + spent(chamber) + spent(fuse) + spent(barrel); }
    public boolean canCollect() { return collected() < MAX_MATERIALS; }

    /** 每次获得材料或改装恰好加一。射击、单独补弹不改变改装资格，也不能让旧请求重新生效。 */
    public int revision() { return collected() + chamber + fuse + barrel; }

    public int modelData() { return chamber + 3 * fuse + 9 * barrel; }

    /** 模型编号同时编码三个等级；不接受越界或余额不可能的展示数据。 */
    public static NianGunState fromModel(int model, int balance) {
        if (model < 0 || model >= 27 || balance < 0) return null;
        int a = model % 3, b = model / 3 % 3, c = model / 9;
        return balance > MAX_MATERIALS - spent(a) - spent(b) - spent(c)
                ? null : new NianGunState(a, b, c, balance);
    }

    public int level(int module) {
        return switch (module) {
            case CHAMBER -> chamber;
            case FUSE -> fuse;
            case BARREL -> barrel;
            default -> throw new IllegalArgumentException("未知的烟花枪模块");
        };
    }

    /** 药室对应伤害，引信对应冷却刻，枪管对应射程格数。面板预览与战斗共用数值。 */
    public static int stat(int module, int level) {
        return stat(module, level, NianGunDamage.DEFAULT);
    }

    public static int stat(int module, int level, NianGunDamage damage) {
        return switch (module) {
            case CHAMBER -> damage.atLevel(level);
            case FUSE -> 20 - 2 * level;
            case BARREL -> 24 + 8 * level;
            default -> throw new IllegalArgumentException("未知的烟花枪模块");
        };
    }

    public int cost(int module) { return level(module) == MAX_LEVEL ? 0 : level(module) + 1; }

    public boolean canUpgrade(int module) {
        return module >= CHAMBER && module <= BARREL && level(module) < MAX_LEVEL && materials >= cost(module);
    }

    public boolean canUpgrade() { return canUpgrade(CHAMBER) || canUpgrade(FUSE) || canUpgrade(BARREL); }

    NianGunState collect() {
        return canCollect() ? new NianGunState(chamber, fuse, barrel, materials + 1) : this;
    }

    NianGunState upgrade(int module, int expectedRevision) {
        if (expectedRevision != revision() || !canUpgrade(module)) return this;
        return new NianGunState(chamber + (module == CHAMBER ? 1 : 0), fuse + (module == FUSE ? 1 : 0),
                barrel + (module == BARREL ? 1 : 0), materials - cost(module));
    }
}
