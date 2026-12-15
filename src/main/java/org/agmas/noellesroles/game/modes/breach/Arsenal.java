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

    public enum Kind { SIDE, SMG, SHOT, RIFLE, SCOPE, HEAVY }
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
        double movement = !grounded ? .105 : Math.clamp((speed - .033) * .34, 0, .078);
        double base = pellets > 1 ? .063 : kind == Kind.SCOPE && !ads ? .038 : .00065;
        double bloom = Math.min(.032, Math.min(2, chain)*.0018 + Math.max(0,chain-2)*.0042);
        return base + movement + bloom * (ads ? .66 : 1);
    }

    public int recoveredChain(int chain, int elapsed) {
        if (chain <= 0 || elapsed <= 0) return Math.max(0, chain);
        int grace = automatic ? (int)Math.ceil(period(chain)) : 2;
        if (elapsed <= grace) return chain;
        return Math.max(0, Math.min(chain, 10) - (elapsed - grace)*3);
    }
}
