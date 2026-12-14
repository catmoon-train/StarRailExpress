package org.agmas.noellesroles.game.modes.biohazard.session;

import org.agmas.noellesroles.game.modes.biohazard.roguelike.BiohazardCardId;
import org.agmas.noellesroles.game.modes.biohazard.role.BioHumanSkill;

public final class BioClientStateBridge {
    public interface Reader {
        boolean canAwakenHunter();
        boolean hasCard(BiohazardCardId card);
        boolean isEvolved();
        default org.agmas.noellesroles.game.modes.biohazard.BioStrain strain() { return null; }
        default BioHumanSkill humanSkill() { return null; }
        boolean isBioModeActive();
    }

    private static volatile Reader clientReader = new Reader() {
        @Override public boolean canAwakenHunter() { return false; }
        @Override public boolean hasCard(BiohazardCardId card) { return false; }
        @Override public boolean isEvolved() { return false; }
        @Override public boolean isBioModeActive() { return false; }
    };

    private BioClientStateBridge() {}

    public static void setClientReader(Reader reader) {
        if (reader != null) {
            clientReader = reader;
        }
    }

    public static Reader client() {
        return clientReader;
    }
}
