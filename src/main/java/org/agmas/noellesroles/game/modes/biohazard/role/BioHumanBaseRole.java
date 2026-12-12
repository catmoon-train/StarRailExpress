package org.agmas.noellesroles.game.modes.biohazard.role;

import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.game.modes.biohazard.BioFaction;

public abstract class BioHumanBaseRole extends BiohazardBaseRole {
    protected BioHumanBaseRole(ResourceLocation identifier, int color) {
        super(identifier, color, true, false);
    }

    @Override
    public boolean permanentKillOnMelee() {
        return true;
    }

    @Override
    public int meleeShieldDamage(BioFaction targetFaction) {
        return 3;
    }
}
