package org.agmas.noellesroles.game.modes.biohazard.role;

import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.morph.MorphApi;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.modes.biohazard.BioFaction;
import org.agmas.noellesroles.game.modes.biohazard.BiohazardRules;
import org.agmas.noellesroles.game.modes.biohazard.content.BiohazardItems;

import java.util.List;

public class BioInfectedRole extends BioInfectedBaseRole {
    private static final List<ResourceLocation> VARIANTS = List.of(
            Noellesroles.id("textures/entity/sixty_seconds_runner.png"),
            Noellesroles.id("textures/entity/sixty_seconds_shambler.png"),
            Noellesroles.id("textures/entity/sixty_seconds_spitter.png")
    );
    public static final ResourceLocation BRUTE_TEXTURE = Noellesroles.id("textures/entity/sixty_seconds_brute.png");

    public BioInfectedRole(ResourceLocation identifier) {
        super(identifier, 0xFF7FD957);
    }

    @Override
    public int baseShieldLayers(int totalPlayers) {
        return BiohazardRules.infectedBaseShields(totalPlayers);
    }

    @Override
    public int meleeShieldDamage(BioFaction targetFaction) {
        return targetFaction == BioFaction.GHOST_HUNTER ? 2 : 1;
    }

    @Override
    public List<ItemStack> getDefaultItems() {
        return List.of(
                BiohazardItems.BIO_KNIFE.getDefaultInstance(),
                TMMItems.CROWBAR.getDefaultInstance()
        );
    }

    @Override
    public void applyAppearance(ServerPlayer player) {
        ResourceLocation tex = VARIANTS.get(Math.floorMod(player.getUUID().hashCode(), VARIANTS.size()));
        MorphApi.morphToTexture(player, tex, false);
    }
}
