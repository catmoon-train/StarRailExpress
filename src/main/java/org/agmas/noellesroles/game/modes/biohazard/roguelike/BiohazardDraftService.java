package org.agmas.noellesroles.game.modes.biohazard.roguelike;

import org.agmas.noellesroles.game.modes.biohazard.BioFaction;
import org.agmas.noellesroles.game.modes.biohazard.roguelike.BiohazardCardId.Rarity;

import java.util.*;
import java.util.random.RandomGenerator;

public final class BiohazardDraftService {
    private BiohazardDraftService() {}

    public static List<BiohazardCardId> drawOffer(
            BioFaction faction,
            Collection<BiohazardCardId> owned,
            Rarity minGuarantee,
            RandomGenerator rng) {
        return drawOfferExcluding(faction, owned, List.of(), minGuarantee, rng);
    }

    public static List<BiohazardCardId> drawOfferExcluding(
            BioFaction faction,
            Collection<BiohazardCardId> owned,
            Collection<BiohazardCardId> tempExclude,
            Rarity minGuarantee,
            RandomGenerator rng) {
        BioFaction targetFaction = faction.isInfected() ? BioFaction.INFECTED : BioFaction.HUMAN;
        Set<BiohazardCardId> excluded = new HashSet<>();
        if (owned != null) excluded.addAll(owned);
        if (tempExclude != null) excluded.addAll(tempExclude);
        List<BiohazardCardId> pool = new ArrayList<>();
        for (BiohazardCardId card : BiohazardCardId.values()) {
            if (card.weight > 0 && card.faction == targetFaction && !excluded.contains(card)) {
                pool.add(card);
            }
        }
        if (pool.size() < 3) {
            Set<BiohazardCardId> hardExcluded = owned == null ? Set.of() : new HashSet<>(owned);
            for (BiohazardCardId card : BiohazardCardId.values()) {
                if (card.weight > 0 && card.faction == targetFaction && !hardExcluded.contains(card) && !pool.contains(card)) {
                    pool.add(card);
                }
            }
        }
        if (pool.size() < 3) {
            // 若极少数极端情况已抽近池底，允许兜底补足 3 个候选
            for (BiohazardCardId card : BiohazardCardId.values()) {
                if (card.weight > 0 && card.faction == targetFaction && !pool.contains(card)) {
                    pool.add(card);
                }
            }
        }
        List<BiohazardCardId> picks = new ArrayList<>(3);
        if (minGuarantee != null) {
            BiohazardCardId guaranteed = pickWeightedAtLeast(pool, minGuarantee, rng);
            if (guaranteed != null) {
                picks.add(guaranteed);
                pool.remove(guaranteed);
            }
        }
        while (picks.size() < 3 && !pool.isEmpty()) {
            BiohazardCardId next = pickWeighted(pool, rng);
            picks.add(next);
            pool.remove(next);
        }
        return List.copyOf(picks);
    }

    public static List<Rarity> corruptToInfectedGuarantees(Collection<BiohazardCardId> humanCards) {
        if (humanCards == null || humanCards.isEmpty()) {
            return List.of();
        }
        List<Rarity> result = new ArrayList<>(humanCards.size());
        for (BiohazardCardId card : humanCards) {
            result.add(card.rarity);
        }
        return result;
    }

    private static BiohazardCardId pickWeightedAtLeast(List<BiohazardCardId> pool, Rarity min, RandomGenerator rng) {
        List<BiohazardCardId> filtered = pool.stream()
                .filter(c -> c.rarity.ordinal() >= min.ordinal())
                .toList();
        if (filtered.isEmpty()) {
            return pool.isEmpty() ? null : pickWeighted(pool, rng);
        }
        return pickWeighted(filtered, rng);
    }

    private static BiohazardCardId pickWeighted(List<BiohazardCardId> pool, RandomGenerator rng) {
        int total = 0;
        for (BiohazardCardId c : pool) {
            total += Math.max(1, c.weight);
        }
        int roll = rng.nextInt(total);
        for (BiohazardCardId c : pool) {
            roll -= Math.max(1, c.weight);
            if (roll < 0) {
                return c;
            }
        }
        return pool.getLast();
    }
}
