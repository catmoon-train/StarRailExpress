package org.agmas.noellesroles.game.modes.biohazard.roguelike;

import org.agmas.noellesroles.game.modes.biohazard.BioFaction;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public enum BiohazardSynergy {
    BALLISTIC("ballistic", BioFaction.HUMAN, 0xFF6EC6FF, 2),
    FORTRESS("fortress", BioFaction.HUMAN, 0xFF4ECDC4, 2),
    EXECUTION("execution", BioFaction.HUMAN, 0xFFFFD166, 2),

    MUTATION("mutation", BioFaction.INFECTED, 0xFF95D5B2, 2),
    SWARM("swarm", BioFaction.INFECTED, 0xFFFF595E, 2),
    STALKER("stalker", BioFaction.INFECTED, 0xFFB388FF, 2),
    COUNTERFLOW("counterflow", BioFaction.INFECTED, 0xFF75D6EE, 2);

    public final String id;
    public final BioFaction faction;
    public final int color;
    public final int threshold;

    BiohazardSynergy(String id, BioFaction faction, int color, int threshold) {
        this.id = id;
        this.faction = faction;
        this.color = color;
        this.threshold = threshold;
    }

    public String nameKey() {
        return "biohazard.synergy." + id + ".name";
    }

    public String descKey() {
        return "biohazard.synergy." + id + ".desc";
    }

    public static int countTag(Collection<BiohazardCardId> owned, BiohazardSynergy tag) {
        if (owned == null || owned.isEmpty() || tag == null) {
            return 0;
        }
        int c = 0;
        for (BiohazardCardId card : owned) {
            if (card.synergy == tag) {
                c++;
            }
        }
        return c;
    }

    public static List<BiohazardSynergy> activeSynergies(Collection<BiohazardCardId> owned) {
        if (owned == null || owned.isEmpty()) {
            return List.of();
        }
        List<BiohazardSynergy> active = new ArrayList<>();
        for (BiohazardSynergy s : values()) {
            if (countTag(owned, s) >= s.threshold) {
                active.add(s);
            }
        }
        return List.copyOf(active);
    }
}
