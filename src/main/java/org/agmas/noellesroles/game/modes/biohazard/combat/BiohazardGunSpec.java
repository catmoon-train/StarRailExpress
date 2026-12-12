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
            0.48F,
            0.22F,
            2.4F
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
            0.62F,
            0.35F,
            3.2F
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
            0.34F,
            0.26F,
            2.6F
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
            0.95F,
            0.45F,
            5.4F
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
            1.25F,
            0.55F,
            7.2F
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
            0.88F,
            0.30F,
            4.2F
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
            0.28F,
            0.16F,
            1.9F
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
            0.56F,
            0.34F,
            3.6F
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
            0.36F,
            0.20F,
            2.5F
    );

    public final String itemId;
    public final int magSize;
    public final boolean fullAuto;
    public final int fireIntervalTicks;
    public final int reloadTicks;
    public final int shopPrice;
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
        this.itemId = itemId;
        this.magSize = magSize;
        this.fullAuto = fullAuto;
        this.fireIntervalTicks = fireIntervalTicks;
        this.reloadTicks = reloadTicks;
        this.shopPrice = shopPrice;
        this.bodyDamage = bodyDamage;
        this.headDamage = headDamage;
        this.pellets = pellets;
        this.range = range;
        this.spread = spread;
        this.maxPenetration = maxPenetration;
        this.knockback = knockback;
        this.moveSpeedBonus = moveSpeedBonus;
        this.recoilPitch = recoilPitch;
        this.recoilYaw = recoilYaw;
        this.crosshairKick = crosshairKick;
    }

    public boolean hasInfiniteClip() {
        return magSize <= 0;
    }

    public boolean isSuppressed() {
        return this == PISTOL || this == SMG || this == M4A1;
    }

    public boolean hasChainArc() {
        return this == PLASMA_RIFLE;
    }

    public boolean isDrumFed() {
        return this == LMG;
    }

    public boolean hasRevolvingCylinder() {
        return this == MAGNUM;
    }

    public static BiohazardGunSpec byOrdinal(int ordinal) {
        BiohazardGunSpec[] values = values();
        if (ordinal < 0 || ordinal >= values.length) {
            return PISTOL;
        }
        return values[ordinal];
    }
}
