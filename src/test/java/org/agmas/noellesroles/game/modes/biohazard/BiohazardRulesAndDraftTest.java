package org.agmas.noellesroles.game.modes.biohazard;

import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardGunSpec;
import org.agmas.noellesroles.game.modes.biohazard.roguelike.BiohazardCardId;
import org.agmas.noellesroles.game.modes.biohazard.roguelike.BiohazardDraftService;
import org.agmas.noellesroles.game.modes.biohazard.roguelike.BiohazardSynergy;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

public class BiohazardRulesAndDraftTest {
    @Test
    void civilianHealthAndShopOrbAreModeSpecific() {
        assertEquals(99, BiohazardRules.ACID_ORB_PRICE);
        assertEquals(200, BiohazardRules.ACID_ORB_COOLDOWN_TICKS);
        assertEquals(20, BiohazardRules.ACID_ORB_DAMAGE);
        assertEquals(2.28, BiohazardRules.ACID_ORB_RADIUS);
        int base = BiohazardRules.humanBaseHp(BioFaction.HUMAN, 20);
        assertEquals(32, base);
        assertEquals(20, BiohazardRules.humanBaseHp(BioFaction.GHOST_HUNTER, 20));
        assertEquals(300, BiohazardRules.humanBaseHp(BioFaction.INFECTED, 300));
        var first = BiohazardRules.resolveVirtualDamage(72, base, 2, 20);
        assertEquals(new BiohazardRules.DamageResolution(52, 1, 1, false), first);
        assertEquals(new BiohazardRules.DamageResolution(32, 0, 1, false),
                BiohazardRules.resolveVirtualDamage(first.newHp(), base, first.shieldsAfter(), 20));
    }

    @Test
    void virtualHealthAndShieldOverflowResolvesCorrectly() {
        int maxHp = BiohazardRules.maxVirtualHpForShields(10);
        assertEquals(220, maxHp);

        BiohazardRules.DamageResolution hit1 = BiohazardRules.resolveVirtualDamage(220, 20, 10, 45);
        assertFalse(hit1.died());
        assertEquals(175, hit1.newHp());
        assertEquals(8, hit1.shieldsAfter());
        assertEquals(2, hit1.shieldsBroken());

        BiohazardRules.DamageResolution knifeKill = BiohazardRules.resolveVirtualDamage(60, 20, 2, 60);
        assertTrue(knifeKill.died());
        assertEquals(0, knifeKill.newHp());
        assertEquals(0, knifeKill.shieldsAfter());
        assertEquals(2, knifeKill.shieldsBroken());

        BiohazardRules.DamageResolution batHit = BiohazardRules.resolveVirtualDamage(140, 20, 6, 120);
        assertFalse(batHit.died());
        assertEquals(20, batHit.newHp());
        assertEquals(0, batHit.shieldsAfter());
        assertEquals(6, batHit.shieldsBroken());
    }

    @Test
    void slownessStateMachineStripsSpeedAndCapsForPhantomStalk() {
        var s1 = BiohazardRules.computeNextSlowness(true, -1, false);
        assertTrue(s1.removeSpeed());
        assertEquals(0, s1.amplifier());

        var s2 = BiohazardRules.computeNextSlowness(false, 0, false);
        assertFalse(s2.removeSpeed());
        assertEquals(1, s2.amplifier());

        var s3 = BiohazardRules.computeNextSlowness(false, 1, false);
        assertEquals(2, s3.amplifier());

        var s4 = BiohazardRules.computeNextSlowness(false, 2, false);
        assertEquals(2, s4.amplifier());

        var capped = BiohazardRules.computeNextSlowness(false, 0, true);
        assertEquals(0, capped.amplifier());
    }

    @Test
    void startingGoldAndHeroHealthFollowLobbyRules() {
        assertEquals(100, BiohazardRules.STARTING_GOLD);
        assertHeroHealth(12, 200, 160);
        assertHeroHealth(24, 260, 220);
        assertHeroHealth(32, 320, 260);
    }

    private static void assertHeroHealth(int players, int hunterHp, int commandoHp) {
        assertEquals(hunterHp, BiohazardRules.maxVirtualHpForShields(BiohazardRules.ghostHunterShields(players)));
        assertEquals(commandoHp, BiohazardRules.maxVirtualHpForShields(BiohazardRules.commandoHeroShields(players)));
    }

    @Test
    void scalingMoraleAndHunterAwakeningFollowRules() {
        assertEquals(1, BiohazardRules.initialTerminatorCount(2));
        assertEquals(2, BiohazardRules.initialTerminatorCount(24));
        assertEquals(0, BiohazardRules.initialHelperInfectedCount(8));
        assertEquals(1, BiohazardRules.initialHelperInfectedCount(12));
        assertEquals(3, BiohazardRules.initialHelperInfectedCount(24));
        assertEquals(4, BiohazardRules.initialHelperInfectedCount(32));

        assertEquals(1, BiohazardRules.maxGhostHunters(12));
        assertEquals(3, BiohazardRules.maxGhostHunters(24));
        assertEquals(4, BiohazardRules.maxGhostHunters(32));
        assertTrue(BiohazardRules.ghostHunterShields(10) >= 6);

        assertTrue(BiohazardRules.canAwakenGhostHunter(1, 10, 2000, 0));
        assertFalse(BiohazardRules.canAwakenGhostHunter(1, 10, 2000, 1));
        assertTrue(BiohazardRules.canAwakenGhostHunter(5, 10, BiohazardRules.climaxRemainingTicks(10), 0));
        assertFalse(BiohazardRules.canAwakenGhostHunter(5, 10, BiohazardRules.climaxRemainingTicks(10) + 10, 0));

        assertEquals(100, BiohazardRules.computeHumanMoralePct(0));
        assertEquals(140, BiohazardRules.computeHumanMoralePct(5));
        assertEquals(BiohazardRules.MAX_MORALE_PCT, BiohazardRules.computeHumanMoralePct(25));
        assertEquals(30, BiohazardRules.scaleDamageByMorale(20, 150));
    }

    @Test
    void dnaCapacityUnlocksEveryNinetySecondsAfterOutbreak() {
        assertEquals(5, BiohazardRules.draftSlotsAfterOutbreak(0));
        assertEquals(5, BiohazardRules.draftSlotsAfterOutbreak(1799));
        assertEquals(6, BiohazardRules.draftSlotsAfterOutbreak(1800));
        assertEquals(7, BiohazardRules.draftSlotsAfterOutbreak(3600));
        assertEquals(8, BiohazardRules.draftSlotsAfterOutbreak(5400));
        assertEquals(8, BiohazardRules.draftSlotsAfterOutbreak(9000));
    }

    @Test
    void balanceScalesWithLobbySizeAndCapsMultiHits() {
        assertEquals(BiohazardRules.ScaleTier.TACTICAL_12, BiohazardRules.tierForPlayers(15));
        assertEquals(BiohazardRules.ScaleTier.ASSAULT_24, BiohazardRules.tierForPlayers(16));
        assertEquals(BiohazardRules.ScaleTier.ASSAULT_24, BiohazardRules.tierForPlayers(27));
        assertEquals(BiohazardRules.ScaleTier.CATACLYSM_32, BiohazardRules.tierForPlayers(28));
        assertBalance(12, 3, 20, 142, 16);
        assertBalance(24, 4, 30, 139, 14);
        assertBalance(32, 4, 36, 136, 12);
    }

    private static void assertBalance(int players, int shooters, int reduction, int morale, int charge) {
        var tier = BiohazardRules.tierForPlayers(players);
        assertEquals(shooters, tier.armorShooters);
        assertEquals(reduction, tier.armorReductionPct);
        assertEquals(morale, BiohazardRules.computeRatioMoralePct(players / 2, players / 2, players));
        assertEquals(charge, tier.rangedChargeGain(0));
        assertEquals(charge, tier.rangedChargeGain(charge));
        assertEquals(0, tier.rangedChargeGain(2 * charge));
    }

    @Test
    void bothFactionsCanDrawTheirEntirePool() {
        for (var faction : List.of(BioFaction.HUMAN, BioFaction.INFECTED)) {
            Set<String> ids = new HashSet<>();
            Random random = new Random(42);
            for (int i = 0; i < 500; i++) {
                var offer = BiohazardDraftService.drawOffer(faction, List.of(), BiohazardCardId.Rarity.COMMON, random);
                assertEquals(3, new HashSet<>(offer).size());
                for (var card : offer) {
                    assertEquals(faction, card.faction);
                    ids.add(card.id);
                }
            }
            assertEquals(faction.isInfected() ? 42 : 80, ids.size());
        }
    }

    @Test
    void draftOffersSynergiesAndRerollExclusionsWork() {
        assertEquals(8, BiohazardRules.MAX_DRAFT_SLOTS);
        assertEquals(129, BiohazardCardId.values().length);
        assertEquals(BiohazardCardId.Z_BREAKTHROUGH, BiohazardCardId.byOrdinal(52));
        for (var card : BiohazardCardId.values()) {
            assertSame(card, BiohazardCardId.byOrdinal(Byte.toUnsignedInt((byte) card.ordinal())));
            assertEquals(card.faction, card.synergy.faction);
        }

        Random rng = new Random(42L);
        List<BiohazardCardId> offer = BiohazardDraftService.drawOffer(
                BioFaction.HUMAN, List.of(), BiohazardCardId.Rarity.RARE, rng);
        assertEquals(3, offer.size());
        Set<BiohazardCardId> distinct = new HashSet<>(offer);
        assertEquals(3, distinct.size());
        assertTrue(offer.stream().allMatch(c -> c.faction == BioFaction.HUMAN));
        assertTrue(offer.stream().anyMatch(c -> c.rarity.ordinal() >= BiohazardCardId.Rarity.RARE.ordinal()));

        // 重随应尽量避开上一组提供的 3 张卡
        List<BiohazardCardId> rerolled = BiohazardDraftService.drawOfferExcluding(
                BioFaction.HUMAN, List.of(), offer, BiohazardCardId.Rarity.COMMON, rng);
        assertEquals(3, rerolled.size());
        assertTrue(rerolled.stream().noneMatch(offer::contains));

        // 2-piece Synergy activation check
        List<BiohazardCardId> ballisticPair = List.of(
                BiohazardCardId.H_SHERIFF_SILVER_CORE,
                BiohazardCardId.H_GUNSMITH_OVERCLOCK,
                BiohazardCardId.H_ENGINEER_PROTOCOL);
        List<BiohazardSynergy> activeSyn = BiohazardSynergy.activeSynergies(ballisticPair);
        assertEquals(List.of(BiohazardSynergy.BALLISTIC), activeSyn);
        assertEquals(1, BiohazardSynergy.countTag(ballisticPair, BiohazardSynergy.FORTRESS));

        // Human-to-Infected corruption preserves exact card rarity tier
        List<BiohazardCardId> humanOwned = List.of(
                BiohazardCardId.H_ENGINEER_PROTOCOL,
                BiohazardCardId.H_RAILGUN_CAPACITOR);
        List<BiohazardCardId.Rarity> inherited = BiohazardDraftService.corruptToInfectedGuarantees(humanOwned);
        assertEquals(List.of(BiohazardCardId.Rarity.COMMON, BiohazardCardId.Rarity.LEGENDARY), inherited);

        List<BiohazardCardId> infOffer = BiohazardDraftService.drawOffer(
                BioFaction.INFECTED, List.of(), inherited.get(1), rng);
        assertEquals(3, infOffer.size());
        assertTrue(infOffer.stream().allMatch(c -> c.faction == BioFaction.INFECTED));
        assertTrue(infOffer.stream().anyMatch(c -> c.rarity == BiohazardCardId.Rarity.LEGENDARY));
    }

    @Test
    void allFirearmSpecsSanityChecks() {
        assertEquals(31, BiohazardGunSpec.values().length);
        for (var spec : BiohazardGunSpec.values()) {
            // 空军制式枪械是「沿用模板外形 / 手感、只换面板数值」的例外，单独断言。
            if (spec == BiohazardGunSpec.AIRFORCE_SMG || spec == BiohazardGunSpec.AIRFORCE_AMR) {
                continue;
            }
            assertEquals(spec.profile.bodyDamage, spec.bodyDamage, spec.itemId);
            assertEquals(spec.profile.headDamage, spec.headDamage, spec.itemId);
            assertEquals(spec.profile.magSize, spec.magSize, spec.itemId);
            assertEquals(spec.profile.fireIntervalTicks, spec.fireIntervalTicks, spec.itemId);
            assertEquals(spec.profile.shopPrice, spec.shopPrice, spec.itemId);
        }
        // 空军·战术冲锋枪：5 / 7、贯穿 1、弹匣 15，换弹与射速沿用 MP-X
        assertEquals(5, BiohazardGunSpec.AIRFORCE_SMG.bodyDamage);
        assertEquals(7, BiohazardGunSpec.AIRFORCE_SMG.headDamage);
        assertEquals(15, BiohazardGunSpec.AIRFORCE_SMG.magSize);
        assertEquals(1, BiohazardGunSpec.AIRFORCE_SMG.maxPenetration);
        assertEquals(2, BiohazardGunSpec.AIRFORCE_SMG.fireIntervalTicks);
        assertEquals(130, BiohazardGunSpec.AIRFORCE_SMG.reloadTicks);
        assertTrue(BiohazardGunSpec.AIRFORCE_SMG.isSuppressed());
        assertEquals(BiohazardGunSpec.SMG.profile, BiohazardGunSpec.AIRFORCE_SMG.profile);
        // 空军·反器材重狙：20 / 40、贯穿 2、弹匣 2，换弹不变，射速比 AMR-50 慢 2.5 秒
        assertEquals(20, BiohazardGunSpec.AIRFORCE_AMR.bodyDamage);
        assertEquals(40, BiohazardGunSpec.AIRFORCE_AMR.headDamage);
        assertEquals(2, BiohazardGunSpec.AIRFORCE_AMR.magSize);
        assertEquals(2, BiohazardGunSpec.AIRFORCE_AMR.maxPenetration);
        assertEquals(BiohazardGunSpec.HEAVY_RIFLE.fireIntervalTicks + 50, BiohazardGunSpec.AIRFORCE_AMR.fireIntervalTicks);
        assertEquals(95, BiohazardGunSpec.AIRFORCE_AMR.reloadTicks);
        assertTrue(BiohazardGunSpec.AIRFORCE_AMR.hasScopeOverlay());
        assertTrue(BiohazardGunSpec.PISTOL.hasInfiniteClip());
        assertTrue(BiohazardGunSpec.MAGNUM.hasRevolvingCylinder());
        assertEquals(2, BiohazardGunSpec.MAGNUM.maxPenetration);
        assertTrue(BiohazardGunSpec.M4A1.isSuppressed());
        assertEquals(34, BiohazardGunSpec.M4A1.magSize);
        assertTrue(BiohazardGunSpec.LMG.isDrumFed());
        assertEquals(75, BiohazardGunSpec.LMG.magSize);
        assertTrue(BiohazardGunSpec.PLASMA_RIFLE.hasChainArc());
        assertEquals(24, BiohazardGunSpec.PLASMA_RIFLE.magSize);
    }

    @Test
    void tierScaling12_24_32AndAntiCrowdBalanceWorkProperly() {
        assertEquals(BiohazardRules.ScaleTier.TACTICAL_12, BiohazardRules.tierForPlayers(12));
        assertEquals(BiohazardRules.ScaleTier.ASSAULT_24, BiohazardRules.tierForPlayers(24));
        assertEquals(BiohazardRules.ScaleTier.CATACLYSM_32, BiohazardRules.tierForPlayers(32));

        assertEquals(330, BiohazardRules.matchDurationSeconds(12));
        assertEquals(390, BiohazardRules.matchDurationSeconds(24));
        assertEquals(450, BiohazardRules.matchDurationSeconds(32));

        assertEquals(0, BiohazardRules.infectedBaseShields(12));
        assertEquals(0, BiohazardRules.bruteBaseShields(24));
        assertEquals(0, BiohazardRules.terminatorBaseShields(32));
        assertTrue(BiohazardRules.infectedBaseHp(32) > BiohazardRules.infectedBaseHp(12));
        assertTrue(BiohazardRules.bruteBaseHp(32) > BiohazardRules.bruteBaseHp(12));
        assertTrue(BiohazardRules.terminatorBaseHp(32) > BiohazardRules.terminatorBaseHp(12));
        assertTrue(BiohazardRules.HUMAN_PASSIVE_INCOME_GOLD < BiohazardRules.INFECTED_PASSIVE_INCOME_GOLD);
        assertTrue(BiohazardRules.HUMAN_GUN_KILL_GOLD < 60 && BiohazardRules.HUMAN_MELEE_KILL_GOLD < 180);
        assertTrue(BiohazardRules.doorFatigueTicks(32) > BiohazardRules.doorFatigueTicks(12));
        assertTrue(BiohazardRules.crowbarCooldownTicks(32) < BiohazardRules.crowbarCooldownTicks(12));
        assertEquals(1, BiohazardRules.airdropSpotCount(12));
        assertEquals(2, BiohazardRules.airdropSpotCount(24));
        assertEquals(3, BiohazardRules.airdropSpotCount(32));
        assertEquals(1, BiohazardRules.toxicZoneCount(24));
        assertEquals(2, BiohazardRules.toxicZoneCount(32));

        assertEquals(100, BiohazardRules.computeRatioMoralePct(0, 12, 12));
        int early24 = BiohazardRules.computeRatioMoralePct(5, 19, 24);
        int late24 = BiohazardRules.computeRatioMoralePct(19, 5, 24);
        assertTrue(early24 > 100 && late24 > early24 && late24 <= BiohazardRules.MAX_MORALE_PCT);

        float singleHit = BiohazardRules.computeKnockbackDiminishingMultiplier(1, 1, false);
        float crowdHit = BiohazardRules.computeKnockbackDiminishingMultiplier(7, 4, true);
        assertEquals(1.0F, singleHit, 0.001F);
        assertTrue(crowdHit < 0.35F && crowdHit >= 0.15F);
    }

    @Test
    void slowMeleeRespawnCannotKeepAnEliminatedTeamAlive() {
        assertEquals(3600, BiohazardRules.MELEE_RESPAWN_TICKS);
        assertTrue(BiohazardRules.infectedWipedOut(0, 0, 1, 1));
        assertTrue(BiohazardRules.infectedWipedOut(0, 0, 3, 1));
        assertTrue(BiohazardRules.infectedWipedOut(0, 0, 0, 0));
        assertFalse(BiohazardRules.infectedWipedOut(0, 0, 2, 0));
        assertFalse(BiohazardRules.infectedWipedOut(0, 1, 2, 1));
        assertFalse(BiohazardRules.infectedWipedOut(1, 0, 1, 1));
    }

    @Test
    void clawSweepAndLateGameLimits() {
        assertTrue(BiohazardRules.inClawArc(3.25 * 3.25, Math.cos(Math.toRadians(49))));
        assertFalse(BiohazardRules.inClawArc(4, Math.cos(Math.toRadians(51))));
        assertFalse(BiohazardRules.inClawArc(11, 1));
        assertEquals(8, BiohazardRules.clawSplashDamage(15));
        assertEquals(141, BiohazardRules.computeRatioMoralePct(24, 8, 32));
        assertEquals(31, BiohazardRules.reloadDuration(BiohazardGunSpec.M4A1.reloadTicks));
        assertEquals(0, BiohazardRules.reloadDuration(0));
    }

    @Test
    void carapaceRestoresOnlyOneQuarterOfTheNewMaximum() {
        assertEquals(130, BiohazardRules.carapaceHealth(30, 400));
        assertEquals(442, BiohazardRules.carapaceHealth(10, 1728));
        assertEquals(400, BiohazardRules.carapaceHealth(390, 400));
        assertEquals(110, BiohazardRules.carapaceHealth(10, 403));
    }

    @Test
    void startingPistolAndSuppressionHaveSeparateBudgets() {
        assertEquals(60, BiohazardRules.INFECTION_COCOON_TICKS);
        assertEquals(29, BiohazardGunSpec.PISTOL.bodyDamage);
        assertEquals(41, BiohazardGunSpec.PISTOL.headDamage);
        assertEquals(0.0765D, BiohazardGunSpec.PISTOL.knockback, 1e-6);
        assertEquals(8, BiohazardRules.pressureTicks(10, false));
        assertEquals(5, BiohazardRules.pressureTicks(10, true));
        var pair = List.of(BiohazardCardId.Z_QUICK_RECOVERY, BiohazardCardId.Z_BREAKTHROUGH);
        assertTrue(BiohazardSynergy.activeSynergies(pair).contains(BiohazardSynergy.COUNTERFLOW));
    }

    @Test
    void gunStatsRpmAndMobilityInvariantsHold() {
        for (BiohazardGunSpec spec : BiohazardGunSpec.values()) {
            // 空军制式枪械（普通模式用）面板单独给出，见 allFirearmSpecsSanityChecks 里的专门断言。
            if (spec == BiohazardGunSpec.AIRFORCE_SMG || spec == BiohazardGunSpec.AIRFORCE_AMR) {
                continue;
            }
            assertTrue(spec.fireIntervalTicks >= 1, spec.itemId);
            assertTrue(spec.bodyDamage > 0 && spec.headDamage >= spec.bodyDamage, spec.itemId);
            assertTrue(spec.maxPenetration >= 1, spec.itemId);
            assertTrue(spec.moveSpeedBonus >= -0.10F && spec.moveSpeedBonus <= 0.15F, spec.itemId);
            int rpm = Math.round(1200.0F / Math.max(1, spec.fireIntervalTicks));
            assertTrue(rpm >= 40 && rpm <= 600, spec.itemId);
            if (!spec.hasInfiniteClip()) {
                assertTrue(spec.magSize > 0 && spec.reloadTicks > 0, spec.itemId);
            }
        }
    }

    @Test
    void adsSightMetadataAndRecoilHierarchyHold() {
        assertTrue(BiohazardGunSpec.HEAVY_RIFLE.hasScopeOverlay());
        assertFalse(BiohazardGunSpec.AK47.hasScopeOverlay());
        assertFalse(BiohazardGunSpec.PISTOL.isTwoHandedGrip());
        for (BiohazardGunSpec spec : BiohazardGunSpec.values()) {
            boolean singleHand = spec == BiohazardGunSpec.PISTOL || spec == BiohazardGunSpec.SPARK
                    || spec == BiohazardGunSpec.VEIL;
            assertEquals(!singleHand, spec.isTwoHandedGrip(), spec.itemId);
            assertTrue(spec.sightHeightY() >= 0.10F && spec.sightHeightY() <= 0.22F, spec.itemId);
            assertTrue(spec.adsSpeedPerSec() >= 5.0F, spec.itemId);
            assertTrue(spec.adsZoomFovMult() > 0.25F && spec.adsZoomFovMult() < 1.0F, spec.itemId);
        }
        assertTrue(BiohazardGunSpec.HEAVY_RIFLE.adsZoomFovMult() < BiohazardGunSpec.M4A1.adsZoomFovMult());
        assertTrue(BiohazardGunSpec.M4A1.adsZoomFovMult() < BiohazardGunSpec.PISTOL.adsZoomFovMult());
        assertTrue(BiohazardGunSpec.HEAVY_RIFLE.recoilPitch > BiohazardGunSpec.SHOTGUN.recoilPitch);
        assertTrue(BiohazardGunSpec.SHOTGUN.recoilPitch > BiohazardGunSpec.AK47.recoilPitch);
        assertTrue(BiohazardGunSpec.AK47.recoilPitch > BiohazardGunSpec.M4A1.recoilPitch);
    }
}
