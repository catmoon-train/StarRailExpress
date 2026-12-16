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
        SIDE(.85f), SMG(.83f), SHOT(.78f), RIFLE(.8f), SCOPE(.76f), HEAVY(.73f);
        public final float movement;
        Kind(float movement) { this.movement = movement; }
    }

    private static final java.util.EnumMap<BiohazardGunSpec, Kind> KINDS = new java.util.EnumMap<>(BiohazardGunSpec.class);
    static {
        for (var gun : values()) KINDS.put(gun.model(), gun.kind);
    }
    public static float moveFactor(BiohazardGunSpec spec) { return KINDS.getOrDefault(spec, Kind.RIFLE).movement; }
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
    public double spread(double speed, boolean grounded, int chain, boolean ads) {
        double movement = !grounded ? .072 : Math.clamp((speed - .033) * .23, 0, .046);
        double base = pellets > 1 ? .048 : kind == Kind.SCOPE && !ads ? .026 : .00035;
        double bloom = Math.min(.004, Math.max(0, chain-1)*.00045);
        return base + movement + bloom * (ads ? .65 : 1);
    }

    /** 连射曲线表示相对原始视角的累计偏移，不是逐发累加的增量。 */
    public record Recoil(float pitch, float yaw) {
        public static final Recoil ZERO = new Recoil(0,0);
    }
    private static final float[] RISE = {0, .72f, 1.65f, 2.85f, 4.2f, 5.6f, 6.95f, 8.1f, 9.05f, 9.7f, 10.1f};
    private static final float[] SWAY = {0, .12f, .32f, .18f, -.38f, -.98f, -1.46f, -1.1f, -.3f, .68f};
    private static final float[] LOOP = {1.78f, 2.8f, 3.42f, 3.16f, 2.36f, 1.25f, .05f,
            -1.2f, -2.46f, -3.18f, -3.32f, -2.65f, -1.7f, -.52f, .65f};

    public Recoil recoil(int shots) {
        if (shots <= 0) return Recoil.ZERO;
        float strength = switch (kind) {
            case SMG -> .82f;
            case SIDE -> automatic ? .9f : 1.32f;
            case SHOT -> 2.2f;
            case SCOPE -> 3.2f;
            case RIFLE -> this == RIFT ? 1.12f : 1f;
            case HEAVY -> 1.2f;
        };
        float yaw = shots < SWAY.length ? SWAY[shots] : LOOP[(shots-SWAY.length)%LOOP.length];
        return new Recoil(-RISE[Math.min(shots,RISE.length-1)] * strength, yaw * strength);
    }

    /** 停火后沿当前偏移直接回中，避免反向重放整个横摆序列。 */
    public float recovery(int shots, double elapsedTicks) {
        int grace = automatic ? (int)Math.ceil(period(shots)) : 2;
        double duration = Math.min(7, 2 + shots*.6);
        double t = Math.clamp((elapsedTicks-grace)/duration,0,1);
        return (float)(1-t*t*(3-2*t));
    }

    public int recoveredChain(int chain, int elapsed) {
        if (chain <= 0) return 0;
        float remaining = recovery(chain, elapsed);
        return remaining >= 1 ? chain : Math.round(Math.min(chain, 10)*remaining);
    }
}
