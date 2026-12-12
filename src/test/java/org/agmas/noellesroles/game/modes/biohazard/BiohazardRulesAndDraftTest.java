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
    void draftOffersSynergiesAndRerollExclusionsWork() {
        assertEquals(5, BiohazardRules.MAX_DRAFT_SLOTS);
        assertEquals(28, BiohazardCardId.values().length);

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
                BiohazardCardId.H_SCAVENGER_BOUNTY,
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
    void allNineFirearmSpecsSanityChecks() {
        assertEquals(9, BiohazardGunSpec.values().length);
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

        assertTrue(BiohazardRules.infectedBaseShields(32) > BiohazardRules.infectedBaseShields(12));
        assertTrue(BiohazardRules.terminatorBaseShields(32) > BiohazardRules.terminatorBaseShields(12));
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
}
