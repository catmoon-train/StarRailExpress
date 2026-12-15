package org.agmas.noellesroles.game.modes.biohazard.role;

import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.game.modes.biohazard.BioFaction;
import org.agmas.noellesroles.game.modes.biohazard.BiohazardRules;
import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardCombatService;
import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardGunSpec;
import org.agmas.noellesroles.game.modes.biohazard.content.BioGunItem;
import org.agmas.noellesroles.game.modes.biohazard.content.BiohazardItems;
import org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSessions;
import org.agmas.noellesroles.init.ModItems;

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
    public List<ShopEntry> getShopEntries() {
        return List.of(
                createBioShopEntry(
                        BiohazardItems.BIO_WRENCH.getDefaultInstance(),
                        "item.noellesroles.bio_wrench",
                        BiohazardRules.WRENCH_PRICE,
                        dev.doctor4t.wathe.util.ShopEntry.Type.TOOL,
                        null,
                        null),
                createBioShopEntry(
                        ModItems.REINFORCEMENT.getDefaultInstance(),
                        "item.noellesroles.reinforcement",
                        60,
                        dev.doctor4t.wathe.util.ShopEntry.Type.TOOL,
                        null,
                        null),
                createBioShopEntry(
                        BiohazardItems.BIO_SHOCK_GRENADE.getDefaultInstance(),
                        "item.noellesroles.bio_shock_grenade",
                        90,
                        dev.doctor4t.wathe.util.ShopEntry.Type.WEAPON,
                        null,
                        null),
                createBioShopEntry(
                        TMMItems.DEFENSE_VIAL.getDefaultInstance(),
                        "item.noellesroles.bio_shop.hero_shield",
                        140,
                        dev.doctor4t.wathe.util.ShopEntry.Type.TOOL,
                        sp -> {
                            var session = BiohazardSessions.active(sp.serverLevel());
                            return session != null && session.canRestoreHeroShields(sp);
                        },
                        sp -> {
                            var session = BiohazardSessions.active(sp.serverLevel());
                            if (session == null || !session.restoreHeroShields(sp, 2)) return false;
                            sp.displayClientMessage(Component.translatable("message.noellesroles.biohazard.bought_shield")
                                    .withStyle(ChatFormatting.AQUA), true);
                            return true;
                        }),
                BioHumanRole.gunEntry(BiohazardGunSpec.LMG, true),
                BioHumanRole.gunEntry(BiohazardGunSpec.HEAVY_RIFLE, true),
                BioHumanRole.gunEntry(BiohazardGunSpec.PLASMA_RIFLE, true),
                BioHumanRole.gunEntry(BiohazardGunSpec.KITE, true),
                BioHumanRole.gunEntry(BiohazardGunSpec.TWIN, true),
                BioHumanRole.gunEntry(BiohazardGunSpec.ECLIPSE, true),
                BioHumanRole.gunEntry(BiohazardGunSpec.TIDE, true),
                BioHumanRole.gunEntry(BiohazardGunSpec.TITAN, true),
                createBioShopEntry(
                        Items.EMERALD.getDefaultInstance(),
                        "item.noellesroles.bio_shop.gene_chip",
                        180,
                        dev.doctor4t.wathe.util.ShopEntry.Type.TOOL,
                        sp -> {
                            var session = BiohazardSessions.active(sp.serverLevel());
                            return session != null && session.canBuyShopDraft(sp.getUUID());
                        },
                        sp -> {
                            var session = BiohazardSessions.active(sp.serverLevel());
                            return session != null && session.buyShopDraft(sp);
                        })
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
