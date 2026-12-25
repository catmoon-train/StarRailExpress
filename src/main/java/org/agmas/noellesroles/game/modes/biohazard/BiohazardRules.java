package org.agmas.noellesroles.game.modes.biohazard;

public final class BiohazardRules {
    private BiohazardRules() {}

    public enum ScaleTier {
        TACTICAL_12(3, 20, 84, 16),
        ASSAULT_24(4, 30, 78, 14),
        CATACLYSM_32(4, 36, 72, 12);

        public final int armorShooters;
        public final int armorReductionPct;
        public final int moraleScale;
        public final int rangedCharge;

        ScaleTier(int armorShooters, int armorReductionPct, int moraleScale, int rangedCharge) {
            this.armorShooters = armorShooters;
            this.armorReductionPct = armorReductionPct;
            this.moraleScale = moraleScale;
            this.rangedCharge = rangedCharge;
        }

        // 同一刻的多弹丸、穿透和连锁伤害共享两次命中的充能额度。
        public int rangedChargeGain(int earnedThisTick) {
            return Math.clamp(2 * rangedCharge - earnedThisTick, 0, rangedCharge);
        }
    }

    public static final int DEFAULT_TIME_MINUTES = 6;
    public static final int MIN_PLAYER_COUNT = 2;

    public static final int INTRO_TICKS = 5 * 20;
    public static final int INCUBATION_TICKS = 45 * 20;
    public static final int HEARTBEAT_WARN_TICKS = 5 * 20;
    public static final int RESPAWN_TICKS = 10 * 20;
    public static final int MELEE_RESPAWN_TICKS = 180 * 20;
    public static final float COMMANDO_DAMAGE_SCALE = 1.10F;
    public static final float COMMANDO_ALL_DAMAGE_SCALE = 1.10F;
    public static final int GHOST_SPRINT_TICKS = 3 * 20;
    public static final int INFECTION_COCOON_TICKS = 3 * 20;
    public static final double INFECTED_SPEED_BONUS = 0.15D;
    public static final double RANGED_PRESSURE = 0.90D * 0.85D;
    public static final int PASSIVE_INCOME_INTERVAL_TICKS = 40 * 20;
    public static final int STARTING_GOLD = 100;
    public static final int HUMAN_OUTBREAK_BONUS_GOLD = 200;
    public static final int HUMAN_PASSIVE_INCOME_GOLD = 24;
    public static final int INFECTED_PASSIVE_INCOME_GOLD = 45;
    public static final int PASSIVE_INCOME_GOLD = HUMAN_PASSIVE_INCOME_GOLD;
    public static final int CRISIS_INTERVAL_TICKS = 65 * 20;
    public static final int CRISIS_WARN_TICKS = 10 * 20;
    public static final int FIELD_SUPPLY_INTERVAL_TICKS = 25 * 20;
    public static final int DOOR_FATIGUE_TICKS = 8 * 20;
    public static final int CLIMAX_REMAINING_TICKS = 30 * 20;

    public static final int SPEED_REFRESH_INTERVAL_TICKS = 5;
    public static final int SPEED_REFRESH_DURATION_TICKS = 20;
    public static final int GUN_SLOW_DURATION_TICKS = 6;
    public static final int MAX_SLOWNESS_AMPLIFIER = 2;

    public static final int BASE_VIRTUAL_HP = 20;
    public static final int CIVILIAN_HP = 32;
    public static final int VIRTUAL_HP_PER_SHIELD = 20;
    public static final int HUMAN_MAX_STORE_SHIELDS = 3;
    public static final int HUMAN_FORTRESS_STORE_SHIELDS = 5;
    public static final int INFECTED_BASE_SHIELDS = 10;
    public static final int LESSER_TERMINATOR_SHIELDS = 13;
    public static final int TERMINATOR_BASE_SHIELDS = 15;

    public static final int HUMAN_KNIFE_DAMAGE = 78;
    public static final int HUMAN_BLADED_KNIFE_DAMAGE = 130;
    public static final int COMMANDO_KNIFE_DAMAGE = 117;
    public static final int HUNTER_BAT_DAMAGE = 145;
    public static final int INFECTED_CLAW_VS_HUMAN = 22;
    public static final int INFECTED_CLAW_VS_HUNTER = 44;
    public static final int TERMINATOR_CLAW_VS_HUMAN = 38;
    public static final int TERMINATOR_CLAW_VS_HUNTER = 64;

    public static final int KNIFE_HUMAN_COOLDOWN_TICKS = 10;
    public static final int BAT_HUNTER_COOLDOWN_TICKS = 7;
    public static final int KNIFE_INFECTED_COOLDOWN_TICKS = 26;
    public static final int CROWBAR_INFECTED_COOLDOWN_TICKS = 200;

    public static final int HUMAN_GUN_KILL_GOLD = 45;
    public static final int HUMAN_MELEE_KILL_GOLD = 135;
    public static final int INFECTED_KILL_HUMAN_GOLD = 100;
    public static final int INFECTED_KILL_HUNTER_GOLD = 500;
    public static final int MINIGAME_QUEST_GOLD = 32;
    public static final int MINIGAME_QUEST_CHARGE = 35;

    public static final int HUMAN_DAMAGE_MILESTONE = 120;
    public static final int HUMAN_DAMAGE_MILESTONE_GOLD = 8;
    public static final int ASSIST_REWARD_GOLD = 18;
    public static final int ASSIST_REWARD_CHARGE = 18;
    public static final int SHUTDOWN_BOUNTY_GOLD = 35;

    public static final int INFECTED_SPAWN_PROTECT_TICKS = 50;
    public static final int CROWD_ARMOR_WINDOW_TICKS = 40;
    public static final int CROWD_ARMOR_DURATION_TICKS = 60;
    public static final int MAX_MUTATION_WAVES = 2;

    public static final int WRENCH_PRICE = 30;
    public static final int ACID_ORB_PRICE = 99;
    public static final int ACID_ORB_COOLDOWN_TICKS = 10 * 20;
    public static final int ACID_ORB_DAMAGE = 20;
    public static final double ACID_ORB_RADIUS = 2.28D;
    public static final double ACID_ORB_LIFT = 0.28D;
    public static final double ACID_ORB_GRAVITY = 0.055D;
    public static final int DRAFT_REROLL_GOLD = 40;
    public static final int INITIAL_DRAFT_SLOTS = 5;
    public static final int MAX_DRAFT_SLOTS = 8;
    public static final int SLOT_INTERVAL_TICKS = 90 * 20;

    public static int draftSlotsAfterOutbreak(long elapsedTicks) {
        return (int) Math.min(MAX_DRAFT_SLOTS, INITIAL_DRAFT_SLOTS + Math.max(0L, elapsedTicks) / SLOT_INTERVAL_TICKS);
    }

    public static final int MORALE_PER_INFECTED_PCT = 8;
    public static final int MAX_MORALE_PCT = 180;

    public record DamageResolution(int newHp, int shieldsAfter, int shieldsBroken, boolean died) {}

    public record SlownessResult(boolean removeSpeed, int amplifier, int durationTicks) {}

    public static ScaleTier tierForPlayers(int totalPlayers) {
        if (totalPlayers <= 15) {
            return ScaleTier.TACTICAL_12;
        }
        if (totalPlayers <= 27) {
            return ScaleTier.ASSAULT_24;
        }
        return ScaleTier.CATACLYSM_32;
    }

    public static int matchDurationSeconds(int totalPlayers) {
        return switch (tierForPlayers(totalPlayers)) {
            case TACTICAL_12 -> 330;
            case ASSAULT_24 -> 390;
            case CATACLYSM_32 -> 450;
        };
    }

    public static int initialTerminatorCount(int totalPlayers) {
        if (totalPlayers < 2) {
            return 0;
        }
        return totalPlayers >= 16 ? 2 : 1;
    }

    public static int initialHelperInfectedCount(int totalPlayers) {
        if (totalPlayers < 10) {
            return 0;
        }
        if (totalPlayers <= 15) {
            return 1;
        }
        if (totalPlayers <= 27) {
            return 3;
        }
        return 4;
    }

    public static int infectedBaseHp(int totalPlayers) {
        return switch (tierForPlayers(totalPlayers)) {
            case TACTICAL_12 -> 314;
            case ASSAULT_24 -> 377;
            case CATACLYSM_32 -> 440;
        };
    }

    public static int bruteBaseHp(int totalPlayers) {
        return switch (tierForPlayers(totalPlayers)) {
            case TACTICAL_12 -> 410;
            case ASSAULT_24 -> 503;
            case CATACLYSM_32 -> 566;
        };
    }

    public static int terminatorBaseHp(int totalPlayers) {
        return switch (tierForPlayers(totalPlayers)) {
            case TACTICAL_12 -> 1236;
            case ASSAULT_24 -> 1485;
            case CATACLYSM_32 -> 1728;
        };
    }

    public static int infectedBaseShields(int totalPlayers) {
        return 0;
    }

    public static int bruteBaseShields(int totalPlayers) {
        return 0;
    }

    public static int terminatorBaseShields(int totalPlayers) {
        return 0;
    }

    public static int maxGhostHunters(int totalPlayers) {
        if (totalPlayers <= 15) {
            return 1;
        }
        if (totalPlayers <= 21) {
            return 2;
        }
        if (totalPlayers <= 27) {
            return 3;
        }
        return 4;
    }

    public static int ghostHunterShields(int totalPlayers) {
        return switch (tierForPlayers(totalPlayers)) {
            case TACTICAL_12 -> 9;
            case ASSAULT_24 -> 12;
            case CATACLYSM_32 -> 15;
        };
    }

    public static int commandoHeroShields(int totalPlayers) {
        return switch (tierForPlayers(totalPlayers)) {
            case TACTICAL_12 -> 7;
            case ASSAULT_24 -> 10;
            case CATACLYSM_32 -> 12;
        };
    }

    public static int armorHeroShields(int totalPlayers) {
        return switch (tierForPlayers(totalPlayers)) {
            case TACTICAL_12 -> 8;
            case ASSAULT_24 -> 11;
            case CATACLYSM_32 -> 14;
        };
    }

    public static int climaxRemainingTicks(int totalPlayers) {
        return switch (tierForPlayers(totalPlayers)) {
            case TACTICAL_12 -> 35 * 20;
            case ASSAULT_24 -> 45 * 20;
            case CATACLYSM_32 -> 60 * 20;
        };
    }

    public static int climaxHumanThreshold(int totalPlayers) {
        return maxGhostHunters(totalPlayers);
    }

    public static int doorFatigueTicks(int totalPlayers) {
        return switch (tierForPlayers(totalPlayers)) {
            case TACTICAL_12 -> 8 * 20;
            case ASSAULT_24 -> 10 * 20;
            case CATACLYSM_32 -> 13 * 20;
        };
    }

    public static int crowbarCooldownTicks(int totalPlayers) {
        return switch (tierForPlayers(totalPlayers)) {
            case TACTICAL_12 -> 200;
            case ASSAULT_24 -> 160;
            case CATACLYSM_32 -> 120;
        };
    }

    public static int crisisIntervalTicks(int totalPlayers) {
        return switch (tierForPlayers(totalPlayers)) {
            case TACTICAL_12 -> 60 * 20;
            case ASSAULT_24 -> 52 * 20;
            case CATACLYSM_32 -> 45 * 20;
        };
    }

    public static int fieldSupplyIntervalTicks(int totalPlayers) {
        return switch (tierForPlayers(totalPlayers)) {
            case TACTICAL_12 -> 25 * 20;
            case ASSAULT_24 -> 20 * 20;
            case CATACLYSM_32 -> 15 * 20;
        };
    }

    public static int maxFieldSupplyCaches(int totalPlayers) {
        return switch (tierForPlayers(totalPlayers)) {
            case TACTICAL_12 -> 2;
            case ASSAULT_24 -> 3;
            case CATACLYSM_32 -> 4;
        };
    }

    public static int airdropSpotCount(int totalPlayers) {
        return switch (tierForPlayers(totalPlayers)) {
            case TACTICAL_12 -> 1;
            case ASSAULT_24 -> 2;
            case CATACLYSM_32 -> 3;
        };
    }

    public static int sporeSpotCount(int totalPlayers) {
        return switch (tierForPlayers(totalPlayers)) {
            case TACTICAL_12 -> 1;
            case ASSAULT_24 -> 2;
            case CATACLYSM_32 -> 2;
        };
    }

    public static int toxicZoneCount(int totalPlayers) {
        return tierForPlayers(totalPlayers) == ScaleTier.CATACLYSM_32 ? 2 : 1;
    }

    public static int stalemateMutationTicks(int totalPlayers) {
        return switch (tierForPlayers(totalPlayers)) {
            case TACTICAL_12 -> 65 * 20;
            case ASSAULT_24 -> 55 * 20;
            case CATACLYSM_32 -> 48 * 20;
        };
    }

    public static int humanBaseHp(BioFaction faction, int defaultHp) {
        return faction == BioFaction.HUMAN ? CIVILIAN_HP : defaultHp;
    }

    public static int maxVirtualHpForShields(int shields) {
        return BASE_VIRTUAL_HP + Math.max(0, shields) * VIRTUAL_HP_PER_SHIELD;
    }

    public static int computeHumanMoralePct(int aliveInfected) {
        return Math.min(MAX_MORALE_PCT, 100 + Math.max(0, aliveInfected) * MORALE_PER_INFECTED_PCT);
    }

    public static int computeRatioMoralePct(int aliveInfected, int aliveHumans, int totalPlayers) {
        if (aliveInfected <= 0) {
            return 100;
        }
        int active = Math.max(1, aliveInfected + Math.max(0, aliveHumans));
        float infectedShare = Math.min(1.0F, (float) aliveInfected / Math.max(active, Math.max(1, totalPlayers) / 2.0F));
        // 感染者过半后保留追赶机制，但新增士气只按原斜率的 30% 增长。
        float weightedShare = Math.min(0.5F, infectedShare) + Math.max(0F, infectedShare - 0.5F) * 0.30F;
        int bonus = Math.round(weightedShare * tierForPlayers(totalPlayers).moraleScale);
        return Math.min(MAX_MORALE_PCT, Math.max(100, 100 + bonus));
    }

    public static float computeKnockbackDiminishingMultiplier(int recentGunHits, int uniqueShootersInWindow, boolean crowdArmorActive) {
        float mult = 1.0F;
        if (recentGunHits >= 4) {
            mult *= Math.max(0.28F, 1.0F - (recentGunHits - 3) * 0.14F);
        }
        if (uniqueShootersInWindow >= 3) {
            mult *= Math.max(0.40F, 1.0F - (uniqueShootersInWindow - 2) * 0.18F);
        }
        if (crowdArmorActive) {
            mult *= 0.55F;
        }
        return Math.max(0.15F, Math.min(1.0F, mult));
    }

    public static int scaleDamageByMorale(int baseDamage, int moralePct) {
        if (baseDamage <= 0) {
            return 0;
        }
        return Math.max(1, Math.round(baseDamage * (Math.max(100, moralePct) / 100.0F)));
    }

    public static boolean canAwakenGhostHunter(int aliveHumanOnly, int totalPlayers, int remainingTicks, int alreadyHunters) {
        int maxHunters = maxGhostHunters(totalPlayers);
        if (alreadyHunters >= maxHunters) {
            return false;
        }
        return aliveHumanOnly <= climaxHumanThreshold(totalPlayers)
                || (remainingTicks > 0 && remainingTicks <= climaxRemainingTicks(totalPlayers));
    }

    public static int carapaceHealth(int current, int newMax) {
        return Math.min(newMax, current + newMax / 4);
    }

    public static int reloadDuration(int adjustedTicks) {
        return Math.round(adjustedTicks * 1.20F);
    }

    public static boolean infectedWipedOut(int living, int transforming, int waiting, int slowRespawns) {
        // 纯远程击倒仍可正常复活；有手刃重伤者时，等待复活的队友不能延续对局。
        return living == 0 && transforming == 0 && (waiting == 0 || slowRespawns > 0);
    }

    public static boolean inClawArc(double distanceSquared, double facingDot) {
        return distanceSquared <= 3.25D * 3.25D && facingDot >= Math.cos(Math.toRadians(50));
    }

    public static int clawSplashDamage(int baseDamage) {
        return Math.max(1, Math.round(baseDamage * 0.50F));
    }

    public static int pressureTicks(int ticks, boolean resistant) {
        return Math.max(1, (int) Math.round(ticks * RANGED_PRESSURE * (resistant ? 0.65D : 1.0D)));
    }

    public static SlownessResult computeNextSlowness(boolean hasSpeed, int currentSlowAmplifier, boolean capAtLevelOne) {
        if (hasSpeed) {
            return new SlownessResult(true, 0, GUN_SLOW_DURATION_TICKS);
        }
        if (currentSlowAmplifier >= 0) {
            int maxAmp = capAtLevelOne ? 0 : MAX_SLOWNESS_AMPLIFIER;
            int nextAmp = Math.min(maxAmp, currentSlowAmplifier + 1);
            return new SlownessResult(false, nextAmp, GUN_SLOW_DURATION_TICKS);
        }
        return new SlownessResult(false, 0, GUN_SLOW_DURATION_TICKS);
    }

    public static DamageResolution resolveVirtualDamage(int currentHp, int baseMaxHp, int shieldsBefore, int damage) {
        int safeHp = Math.max(0, currentHp);
        int safeBase = Math.max(1, baseMaxHp);
        int safeShields = Math.max(0, shieldsBefore);
        if (damage <= 0) {
            int s = Math.min(safeShields, shieldLayersForHp(safeHp, safeBase));
            return new DamageResolution(safeHp, s, 0, safeHp <= 0);
        }
        int newHp = Math.max(0, safeHp - damage);
        boolean died = newHp <= 0;
        int shieldsAfter = died ? 0 : Math.min(safeShields, shieldLayersForHp(newHp, safeBase));
        int broken = Math.max(0, safeShields - shieldsAfter);
        return new DamageResolution(newHp, shieldsAfter, broken, died);
    }

    public static int shieldLayersForHp(int hp, int baseMaxHp) {
        int extra = Math.max(0, hp - Math.max(1, baseMaxHp));
        return Math.ceilDiv(extra, VIRTUAL_HP_PER_SHIELD);
    }
}
