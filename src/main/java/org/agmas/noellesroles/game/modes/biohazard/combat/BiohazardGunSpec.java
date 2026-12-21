package org.agmas.noellesroles.game.modes.biohazard.combat;

public enum BiohazardGunSpec {
    PISTOL(
            "bio_pistol",
            0,
            false,
            10,
            0,
            0,
            20,
            28,
            1,
            32.0D,
            0.008F,
            1,
            0.10D,
            0.0F,
            0.82F,
            0.34F,
            2.6F
    ),
    AK47(
            "bio_ak47",
            30,
            true,
            3,
            32,
            160,
            10,
            15,
            1,
            42.0D,
            0.022F,
            1,
            0.14D,
            0.0F,
            1.38F,
            0.68F,
            3.8F
    ),
    SMG(
            "bio_smg",
            36,
            true,
            2,
            24,
            130,
            6,
            9,
            1,
            26.0D,
            0.032F,
            1,
            0.07D,
            0.08F,
            0.62F,
            0.46F,
            2.8F
    ),
    SHOTGUN(
            "bio_shotgun",
            8,
            false,
            17,
            34,
            150,
            9,
            13,
            6,
            18.0D,
            0.082F,
            1,
            0.55D,
            0.0F,
            2.65F,
            0.85F,
            6.2F
    ),
    HEAVY_RIFLE(
            "bio_heavy_rifle",
            5,
            false,
            28,
            40,
            260,
            95,
            135,
            1,
            64.0D,
            0.003F,
            2,
            0.65D,
            -0.06F,
            3.40F,
            0.95F,
            8.2F
    ),
    MAGNUM(
            "bio_magnum",
            6,
            false,
            11,
            30,
            115,
            38,
            62,
            1,
            38.0D,
            0.006F,
            2,
            0.38D,
            0.03F,
            2.35F,
            0.65F,
            5.2F
    ),
    M4A1(
            "bio_m4a1",
            34,
            true,
            2,
            26,
            175,
            8,
            13,
            1,
            44.0D,
            0.011F,
            1,
            0.11D,
            0.02F,
            0.46F,
            0.24F,
            2.0F
    ),
    LMG(
            "bio_lmg",
            75,
            true,
            3,
            52,
            240,
            11,
            16,
            1,
            40.0D,
            0.028F,
            1,
            0.19D,
            -0.05F,
            1.22F,
            0.64F,
            4.2F
    ),
    PLASMA_RIFLE(
            "bio_plasma_rifle",
            24,
            true,
            4,
            34,
            280,
            16,
            24,
            1,
            46.0D,
            0.009F,
            1,
            0.22D,
            0.0F,
            0.72F,
            0.35F,
            2.7F
    ),
    // 序号随特效包传输，只在末尾追加。生化模板和外形分类独立（例如短霰仍是副武器）。
    SPARK(PISTOL),
    DUET(SHOTGUN),
    FLUX(SMG),
    VEIL(PISTOL),
    ROOK(MAGNUM),
    CROWN(MAGNUM),
    ZIP(SMG),
    WHISPER(SMG),
    DRIFT(SHOTGUN),
    FORGE(SHOTGUN),
    HOUND(AK47),
    BEACON(M4A1),
    MIST(M4A1),
    RIFT(AK47),
    CREST(M4A1),
    KITE(HEAVY_RIFLE),
    TWIN(HEAVY_RIFLE),
    ECLIPSE(HEAVY_RIFLE),
    TIDE(LMG),
    TITAN(LMG),
    // 空军制式枪械（普通模式）：数值单独给出，模型 / 开镜 / ADS / 音效沿用 MP-X 与 AMR-50。
    // 战术冲锋枪：弹匣 15、伤害 5 / 爆头 7、贯穿 1，换弹与射速保持 MP-X 原值。
    AIRFORCE_SMG("airforce_smg", SMG, 15, true, 2, 130, 5, 7, 1),
    // 反器材重狙：弹匣 2、伤害 20 / 爆头 40、贯穿 2，换弹不变，射速比 AMR-50 慢 2.5 秒（28 -> 78 刻）。
    AIRFORCE_AMR("airforce_amr", HEAVY_RIFLE, 2, false, 78, 95, 20, 40, 2);

    public final BiohazardGunSpec profile;
    public final String itemId;
    public final int magSize;
    public final boolean fullAuto;
    public final int fireIntervalTicks;
    public final int reloadTicks;
    public final int shopPrice;
    static int boostedDamage(int damage) {
        return Math.round(damage * 1.20F);
    }

    public final int bodyDamage;
    public final int headDamage;
    public final int pellets;
    public final double range;
    public final float spread;
    public final int maxPenetration;
    public final double knockback;
    public final float moveSpeedBonus;
    public final float recoilPitch;
    public final float recoilYaw;
    public final float crosshairKick;

    // 直接复制已结算的值，不能再乘一次伤害和压制系数。
    BiohazardGunSpec(BiohazardGunSpec template) {
        profile = template.profile;
        itemId = "bio_" + name().toLowerCase(java.util.Locale.ROOT);
        magSize = template.magSize;
        fullAuto = template.fullAuto;
        fireIntervalTicks = template.fireIntervalTicks;
        reloadTicks = template.reloadTicks;
        shopPrice = template.shopPrice;
        bodyDamage = template.bodyDamage;
        headDamage = template.headDamage;
        pellets = template.pellets;
        range = template.range;
        spread = template.spread;
        maxPenetration = template.maxPenetration;
        knockback = template.knockback;
        moveSpeedBonus = template.moveSpeedBonus;
        recoilPitch = template.recoilPitch;
        recoilYaw = template.recoilYaw;
        crosshairKick = template.crosshairKick;
    }

    BiohazardGunSpec(
            String itemId,
            int magSize,
            boolean fullAuto,
            int fireIntervalTicks,
            int reloadTicks,
            int shopPrice,
            int bodyDamage,
            int headDamage,
            int pellets,
            double range,
            float spread,
            int maxPenetration,
            double knockback,
            float moveSpeedBonus,
            float recoilPitch,
            float recoilYaw,
            float crosshairKick) {
        this.profile = this;
        this.itemId = itemId;
        this.magSize = magSize;
        this.fullAuto = fullAuto;
        this.fireIntervalTicks = fireIntervalTicks;
        this.reloadTicks = reloadTicks;
        this.shopPrice = shopPrice;
        float damageScale = magSize == 0 ? 1.20F : 1.10F;
        // 在原有整数面板值上提升 20%，衍生型号直接继承，不再次加成。
        this.bodyDamage = boostedDamage(Math.round(bodyDamage * damageScale));
        this.headDamage = boostedDamage(Math.round(headDamage * damageScale));
        this.pellets = pellets;
        this.range = range;
        this.spread = spread;
        this.maxPenetration = maxPenetration;
        this.knockback = knockback * org.agmas.noellesroles.game.modes.biohazard.BiohazardRules.RANGED_PRESSURE;
        this.moveSpeedBonus = moveSpeedBonus;
        this.recoilPitch = recoilPitch;
        this.recoilYaw = recoilYaw;
        this.crosshairKick = crosshairKick;
    }

    /**
     * 以某把现成枪为模板、只替换面板数值的变体（空军制式枪械用）。
     *
     * <p>
     * 模型外形、开镜倍率、ADS 速度、后坐力、散布、音效全部沿用模板枪
     * （{@code profile} 指向模板枪，{@code hasScopeOverlay()} 等判定自动一致），
     * 只有弹匣、射速、换弹、伤害与贯穿按传入值生效；不再套用 10% / 20% 增伤。
     */
    BiohazardGunSpec(String itemId, BiohazardGunSpec template, int magSize, boolean fullAuto,
            int fireIntervalTicks, int reloadTicks, int bodyDamage, int headDamage, int maxPenetration) {
        this.profile = template.profile;
        this.itemId = itemId;
        this.magSize = magSize;
        this.fullAuto = fullAuto;
        this.fireIntervalTicks = fireIntervalTicks;
        this.reloadTicks = reloadTicks;
        this.shopPrice = 0;
        this.bodyDamage = bodyDamage;
        this.headDamage = headDamage;
        this.pellets = template.pellets;
        this.range = template.range;
        this.spread = template.spread;
        this.maxPenetration = maxPenetration;
        this.knockback = template.knockback;
        this.moveSpeedBonus = template.moveSpeedBonus;
        this.recoilPitch = template.recoilPitch;
        this.recoilYaw = template.recoilYaw;
        this.crosshairKick = template.crosshairKick;
    }

    public boolean hasInfiniteClip() {
        return magSize <= 0;
    }

    public boolean isSuppressed() {
        return this == PISTOL || this == SMG || this == M4A1 || this == VEIL || this == WHISPER || this == MIST
                || this == AIRFORCE_SMG;
    }

    public boolean hasChainArc() {
        return this == PLASMA_RIFLE;
    }

    public boolean isDrumFed() {
        return profile == LMG;
    }

    public boolean hasRevolvingCylinder() {
        return this == MAGNUM || this == CROWN;
    }

    public boolean hasScopeOverlay() {
        return profile == HEAVY_RIFLE;
    }

    public boolean isTwoHandedGrip() {
        return profile != PISTOL;
    }

    public boolean isSidearm() {
        return switch (this) {
            case PISTOL, MAGNUM, SPARK, DUET, FLUX, VEIL, ROOK, CROWN -> true;
            default -> false;
        };
    }

    public float adsZoomFovMult() {
        return switch (profile) {
            case HEAVY_RIFLE -> 0.38F;
            case M4A1, PLASMA_RIFLE -> 0.70F;
            case AK47, LMG -> 0.76F;
            case SMG, MAGNUM -> 0.80F;
            default -> 0.86F;
        };
    }

    public float adsSpeedPerSec() {
        return switch (profile) {
            case HEAVY_RIFLE -> 5.4F;
            case LMG -> 5.8F;
            case PISTOL, SMG, M4A1 -> 8.6F;
            default -> 7.0F;
        };
    }

    public float sightHeightY() {
        return switch (this) {
            case PISTOL, SPARK, VEIL -> 0.138F;
            case MAGNUM, DUET, FLUX, ROOK, CROWN -> 0.158F;
            case HEAVY_RIFLE, KITE, TWIN, ECLIPSE, AIRFORCE_AMR -> 0.207F;
            case LMG, TITAN, FORGE, TIDE, BEACON, CREST -> 0.188F;
            default -> 0.168F;
        };
    }

    public static BiohazardGunSpec byOrdinal(int ordinal) {
        BiohazardGunSpec[] values = values();
        if (ordinal < 0 || ordinal >= values.length) {
            return PISTOL;
        }
        return values[ordinal];
    }
}
