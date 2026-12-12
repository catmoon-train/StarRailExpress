package org.agmas.noellesroles.game.modes.biohazard.role;

import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.morph.MorphApi;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.modes.biohazard.BioFaction;
import org.agmas.noellesroles.game.modes.biohazard.BiohazardRules;
import org.agmas.noellesroles.init.ModItems;

import java.util.List;

public class BioTerminatorRole extends BioInfectedBaseRole {
    public static final ResourceLocation BOSS_TEXTURE = Noellesroles.id("textures/entity/sixty_seconds_boss.png");
    public static final ResourceLocation SCALE_MODIFIER_ID = Noellesroles.id("bio_terminator_scale");
    private static final AttributeModifier TERMINATOR_SCALE = new AttributeModifier(
            SCALE_MODIFIER_ID, 0.12D, AttributeModifier.Operation.ADD_VALUE);

    public BioTerminatorRole(ResourceLocation identifier) {
        super(identifier, 0xFFE63946);
    }

    @Override
    public int baseShieldLayers(int totalPlayers) {
        return BiohazardRules.terminatorBaseShields(totalPlayers);
    }

    @Override
    public int meleeShieldDamage(BioFaction targetFaction) {
        return targetFaction == BioFaction.GHOST_HUNTER ? 3 : 2;
    }

    @Override
    public List<ItemStack> getDefaultItems() {
        return List.of(
                ModItems.DESPERADO_KNIFE.getDefaultInstance(),
                TMMItems.CROWBAR.getDefaultInstance()
        );
    }

    @Override
    public void applyAppearance(ServerPlayer player) {
        MorphApi.morphToTexture(player, BOSS_TEXTURE, false);
        AttributeInstance scale = player.getAttribute(Attributes.SCALE);
        if (scale != null) {
            scale.removeModifier(SCALE_MODIFIER_ID);
            scale.addPermanentModifier(TERMINATOR_SCALE);
        }
    }

    public static void clearScale(ServerPlayer player) {
        AttributeInstance scale = player.getAttribute(Attributes.SCALE);
        if (scale != null) {
            scale.removeModifier(SCALE_MODIFIER_ID);
        }
    }
}
