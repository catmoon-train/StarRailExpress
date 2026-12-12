package org.agmas.noellesroles.game.modes.biohazard;

public enum BioFaction {
    HUMAN,
    GHOST_HUNTER,
    INFECTED;

    public boolean isHumanAligned() {
        return this == HUMAN || this == GHOST_HUNTER;
    }

    public boolean isInfected() {
        return this == INFECTED;
    }
}
