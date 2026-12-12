package org.agmas.noellesroles.game.modes.biohazard.role;

import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.game.modes.biohazard.BioFaction;
import org.agmas.noellesroles.game.modes.biohazard.BiohazardRules;
import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardCombatService;
import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardGunSpec;
import org.agmas.noellesroles.game.modes.biohazard.content.BioGunItem;
import org.agmas.noellesroles.game.modes.biohazard.content.BiohazardItems;

import java.util.List;

public class BioGhostHunterRole extends BioHumanBaseRole {
    public BioGhostHunterRole(ResourceLocation identifier) {
        super(identifier, 0xFF38E8C6);
    }

    @Override
    public BioFaction faction() {
        return BioFaction.GHOST_HUNTER;
    }

    @Override
    public int baseShieldLayers(int totalPlayers) {
        return BiohazardRules.ghostHunterShields(totalPlayers);
    }

    @Override
    public int meleeShieldDamage(BioFaction targetFaction) {
        return 6;
    }

    @Override
    public List<ItemStack> getDefaultItems() {
        ItemStack magnum = BiohazardItems.BIO_MAGNUM.getDefaultInstance();
        BioGunItem.initStack(magnum, BiohazardGunSpec.MAGNUM);
        return List.of(
                TMMItems.BAT.getDefaultInstance(),
                magnum,
                TMMItems.CROWBAR.getDefaultInstance()
        );
    }

    @Override
    public InteractionResultHolder<ItemStack> onItemUse(Player player, Level world, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (hand == InteractionHand.MAIN_HAND && stack.is(TMMItems.BAT)
                && !world.isClientSide && world instanceof ServerLevel level && player instanceof ServerPlayer sp) {
            if (BiohazardCombatService.handleGhostHunterRightClickBat(level, sp)) {
                return InteractionResultHolder.success(stack);
            }
        }
        return super.onItemUse(player, world, hand);
    }
}
