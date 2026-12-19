package org.agmas.noellesroles.game.modes.breach;

import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardGunSpec;

/** 仅爆破模式使用；距离段按左闭右开计算，最后一档延伸至地图边缘。 */
public enum Arsenal {
    SPARK(Kind.SIDE, 0,12,6.75,false,1, band(0,78,26,22), band(30,66,22,18)),
    DUET(Kind.SIDE, 200,2,3.3,false,15, band(0,36,12,10), band(9,24,8,6), band(15,9,3,2)),
    FLUX(Kind.SIDE, 400,13,10,true,1, band(0,78,26,22), band(20,63,21,17)),
    VEIL(Kind.SIDE, 500,15,6.75,false,1, band(0,105,30,26), band(30,88,25,21)),
    ROOK(Kind.SIDE, 600,8,5.1,false,1, band(0,152,39,33), band(10,128,39,33), band(30,112,34,28)),
    CROWN(Kind.SIDE, 800,6,4,false,1, band(0,159,55,46), band(30,145,50,42)),
    ZIP(Kind.SMG, 1000,20,18,true,1, band(0,67,27,23), band(20,62,25,21)),
    WHISPER(Kind.SMG, 1600,30,13.33,true,1, band(0,78,26,22), band(15,66,22,18)),
    DRIFT(Kind.SHOT, 900,5,1.1,false,15, band(0,40,20,17), band(8,26,13,11), band(12,18,9,7)),
    FORGE(Kind.SHOT, 1850,7,3.5,true,12, band(0,34,17,14), band(10,20,10,8), band(15,14,7,5)),
    HOUND(Kind.RIFLE, 2050,24,10,true,1, band(0,115,35,29)),
    BEACON(Kind.RIFLE, 2250,12,5.25,false,1, band(0,195,65,49)),
    MIST(Kind.RIFLE, 2900,30,11,true,1, band(0,156,39,33), band(20,140,35,29)),
    RIFT(Kind.RIFLE, 2900,25,9.25,true,1, band(0,160,40,34)),
    CREST(Kind.RIFLE, 2900,16,6.5,false,1, band(0,200,50,42)),
    KITE(Kind.SCOPE, 950,5,1.5,false,1, band(0,202,101,85)),
    TWIN(Kind.SCOPE, 2400,2,2.75,false,1, band(0,238,140,119)),
    ECLIPSE(Kind.SCOPE, 4700,5,0.6,false,1, band(0,255,150,120)),
    TIDE(Kind.HEAVY, 1600,50,13,true,1, band(0,75,30,25), band(30,70,28,23)),
    TITAN(Kind.HEAVY, 3200,100,12,true,1, band(0,95,38,32), band(30,77,31,26));

    public enum Kind {
        // 持枪速度、开镜刻数、开镜视野倍率、开镜移速、满速跑射误差半径（方向正切）。
        SIDE(.85f, 2, .91f, .85f, .050), SMG(.83f, 2, .83f, .80f, .043),
        SHOT(.78f, 3, .88f, .76f, .036), RIFLE(.80f, 3, .80f, .76f, .082),
        SCOPE(.76f, 4, .38f, .58f, .115), HEAVY(.73f, 4, .79f, .72f, .095);

        public final float movement, zoom, aimSpeed;
        public final int aimTicks;
        final double runError;

        Kind(float movement, int aimTicks, float zoom, float aimSpeed, double runError) {
            this.movement = movement;
            this.aimTicks = aimTicks;
            this.zoom = zoom;
            this.aimSpeed = aimSpeed;
            this.runError = runError;
        }
    }

    private static final java.util.EnumMap<BiohazardGunSpec, Kind> KINDS = new java.util.EnumMap<>(BiohazardGunSpec.class);
    static {
        for (var gun : values()) KINDS.put(gun.model(), gun.kind);
    }
    public static Kind kindOf(BiohazardGunSpec spec) { return KINDS.getOrDefault(spec, Kind.RIFLE); }
    public static float moveFactor(BiohazardGunSpec spec) { return kindOf(spec).movement; }
    public enum Bone { HEAD, CHEST, LEFT_ARM, RIGHT_ARM, LEFT_LEG, RIGHT_LEG }
    public record Band(int from, int head, int body, int leg) {
        public int damage(Bone bone) {
            return switch (bone) {
                case HEAD -> head;
                case LEFT_LEG, RIGHT_LEG -> leg;
                default -> body;
            };
        }
    }
    private static Band band(int from, int head, int body, int leg) { return new Band(from, head, body, leg); }

    public final Kind kind;
    public final int price, capacity, pellets;
    public final boolean automatic;
    public final double rate;
    private final Band[] bands;

    Arsenal(Kind kind, int price, int capacity, double rate, boolean automatic, int pellets, Band... bands) {
        this.kind = kind;
        this.price = price;
        this.capacity = capacity;
        this.rate = rate;
        this.automatic = automatic;
        this.pellets = pellets;
        this.bands = bands;
    }

    public BiohazardGunSpec model() { return BiohazardGunSpec.valueOf(name()); }
    public int slot() { return kind == Kind.SIDE ? 1 : 0; }
    public int reloadTicks() {
        return switch (kind) {
            case SIDE -> 30;
            case SMG -> 36;
            case SHOT, RIFLE -> 46;
            case SCOPE -> 58;
            case HEAVY -> 78;
        };
    }
    public Band at(double distance) {
        for (int i = bands.length - 1; i > 0; i--) if (distance >= bands[i].from) return bands[i];
        return bands[0];
    }
    public double period(int chain) {
        return 20.0 / (rate + (this == TITAN ? Math.min(3.6, chain * 0.24) : 0));
    }
    public double period(int chain, boolean ads) {
        boolean slower = automatic && (kind == Kind.RIFLE || kind == Kind.SMG);
        return period(chain) / (ads && slower ? .90 : 1);
    }

    /** 误差半径不是高斯标准差。判定和准星使用同一份速度死区、落地和连射恢复值。 */
    public double spread(double speed, boolean grounded, int chain, boolean ads) {
        return spread(speed, grounded, chain, ads, false, 0);
    }

    public double spread(double speed, boolean grounded, int chain, boolean ads, boolean crouch, double landing) {
        double base = switch (this) {
            case DUET -> .092;
            case DRIFT -> .068;
            case FORGE -> .079;
            case KITE -> ads ? .0001 : .026;
            case TWIN, ECLIPSE -> ads ? 0 : .075;
            case BEACON, CREST -> .00022;
            case MIST -> .00042;
            case RIFT, HOUND -> .00068;
            case ZIP, WHISPER, FLUX -> .0018;
            case TIDE, TITAN -> .0015;
            case CROWN, VEIL -> .0008;
            default -> .0012;
        };
        double ratio = speed / (BreachMovement.BLADE_SPEED * kind.movement);
        double dead = kind == Kind.SCOPE ? .10 : .26;
        double motion = Math.clamp((ratio-dead)/(1-dead), 0, 1);
        double moving = kind.runError * motion * (.22 + .78*motion);
        double air = grounded ? landing * .055 : .13;
        // 自动武器前三发由可控的枪口上跳决定落点，随后再逐步扩大随机散布。
        double heat = Math.clamp(automatic ? (chain-2) / 9.0 : (chain-1) / 8.0, 0, 1);
        double bloom = heat * heat * switch (kind) {
            case RIFLE -> this == MIST ? .0044 : .0056;
            case HEAVY, SMG -> .008;
            case SIDE -> .011;
            case SHOT -> .015;
            case SCOPE -> 0;
        };
        double brace = grounded && crouch ? .78 : 1;
        double cone = pellets > 1 ? base : base * brace * (ads ? .68 : 1);
        return cone + Math.max(moving * brace, air) + bloom * brace * (ads ? .62 : 1);
    }

    /** 连射曲线表示相对原始视角的累计偏移，不是逐发累加的增量。 */
    public record Recoil(float pitch, float yaw) {
        public static final Recoil ZERO = new Recoil(0,0);
        public Recoil scale(float k) { return k <= 0 ? ZERO : new Recoil(pitch*k, yaw*k); }
    }
    private static final float[] RISE = {0, .18f, .42f, .76f, 1.25f, 1.86f, 2.53f, 3.16f, 3.72f, 4.13f, 4.38f};
    private static final float[] SWAY = {0, .01f, .022f, .005f, -.07f, -.19f, -.38f, -.31f, -.04f, .46f};
    private static final float[] LOOP = {1.28f, 2.12f, 2.64f, 2.48f, 1.94f, 1.08f, .11f,
            -.89f, -1.78f, -2.37f, -2.61f, -2.31f, -1.55f, -.66f, .31f};

    public Recoil recoil(int shots) {
        if (shots <= 0) return Recoil.ZERO;
        float strength = switch (this) {
            case ZIP -> .94f;
            case WHISPER -> .82f;
            case DUET, DRIFT, FORGE -> 2.15f;
            case KITE, TWIN, ECLIPSE -> 3.8f;
            case CROWN, BEACON, CREST -> 2.05f;
            case SPARK, ROOK, VEIL -> 1.42f;
            case RIFT -> 1.12f;
            case MIST -> .96f;
            case TITAN, TIDE -> 1.18f;
            default -> 1f;
        };
        float yaw = shots < SWAY.length ? SWAY[shots] : LOOP[(shots-SWAY.length)%LOOP.length];
        return new Recoil(-RISE[Math.min(shots,RISE.length-1)] * strength, yaw * strength);
    }

    /** 停火后沿当前偏移直接回中，避免反向重放整个横摆序列。 */
    public float recovery(int shots, double elapsedTicks) {
        int grace = automatic ? (int)Math.ceil(period(shots, true)) : 1;
        double duration = automatic ? Math.min(7.5, 1.35 + shots*.64)
                : kind == Kind.SCOPE ? 5 : Math.min(6, 2.7 + shots*.55);
        double t = Math.clamp((elapsedTicks-grace)/duration,0,1);
        return (float)(1-t*t*(3-2*t));
    }

    public int recoveredChain(int chain, int elapsed) {
        if (chain <= 0) return 0;
        float remaining = recovery(chain, elapsed);
        return remaining >= 1 ? chain : Math.round(Math.min(chain, 10)*remaining);
    }
}
