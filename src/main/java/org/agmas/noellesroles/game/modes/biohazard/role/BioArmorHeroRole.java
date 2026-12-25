package org.agmas.noellesroles.game.modes.biohazard.role;

import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.agmas.noellesroles.game.modes.biohazard.BioFaction;
import org.agmas.noellesroles.game.modes.biohazard.BiohazardRules;
import org.agmas.noellesroles.game.modes.biohazard.BiohazardVehicles;
import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardGunSpec;
import org.agmas.noellesroles.game.modes.biohazard.content.BioGunItem;
import org.agmas.noellesroles.game.modes.biohazard.content.BiohazardItems;
import org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSessions;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.utils.RoleUtils;
import org.agmas.noellesroles.vehicle.Vehicles;

import java.util.List;

public class BioArmorHeroRole extends BioHumanBaseRole {
    public BioArmorHeroRole(ResourceLocation identifier) {
        super(identifier, 0xFFFF9F1C);
    }

    @Override
    public BioFaction faction() {
        return BioFaction.GHOST_HUNTER;
    }

    @Override
    public int baseShieldLayers(int totalPlayers) {
        return BiohazardRules.armorHeroShields(totalPlayers);
    }

    @Override
    public int meleeShieldDamage(BioFaction targetFaction) {
        return 4;
    }

    @Override
    public List<ItemStack> getDefaultItems() {
        ItemStack magnum = BiohazardItems.BIO_MAGNUM.getDefaultInstance();
        BioGunItem.initStack(magnum, BiohazardGunSpec.MAGNUM);
        return List.of(
                ModItems.RPG.getDefaultInstance(),
                new ItemStack(Vehicles.AMMO, 8),
                magnum,
                BiohazardItems.BIO_WRENCH.getDefaultInstance(),
                BiohazardVehicles.Preset.BASTION.card()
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
                createBioShopEntry(
                        new ItemStack(Vehicles.AMMO, 2),
                        "item.noellesroles.bio_shop.rpg_ammo",
                        60,
                        dev.doctor4t.wathe.util.ShopEntry.Type.WEAPON,
                        null,
                        sp -> RoleUtils.insertStackInFreeSlot(sp, new ItemStack(Vehicles.AMMO, 2))),
                vehicleCardEntry(BiohazardVehicles.Preset.TANK, 280),
                vehicleCardEntry(BiohazardVehicles.Preset.BASTION, 260),
                vehicleCardEntry(BiohazardVehicles.Preset.AETHER, 240),
                vehicleCardEntry(BiohazardVehicles.Preset.GUNSHIP, 300),
                BioHumanRole.gunEntry(BiohazardGunSpec.LMG, false),
                BioHumanRole.gunEntry(BiohazardGunSpec.HEAVY_RIFLE, false),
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

    private static ShopEntry vehicleCardEntry(BiohazardVehicles.Preset preset, int price) {
        return createBioShopEntry(
                preset.card(),
                "item.noellesroles.bio_shop.vehicle_" + preset.id,
                price,
                dev.doctor4t.wathe.util.ShopEntry.Type.WEAPON,
                null,
                sp -> RoleUtils.insertStackInFreeSlot(sp, preset.card())
        );
    }
}
