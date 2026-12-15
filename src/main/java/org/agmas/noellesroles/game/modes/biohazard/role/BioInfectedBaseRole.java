package org.agmas.noellesroles.game.modes.biohazard.role;

import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.agmas.noellesroles.game.modes.biohazard.BioFaction;
import org.agmas.noellesroles.game.modes.biohazard.content.BiohazardItems;
import org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSessions;

import java.util.List;

public abstract class BioInfectedBaseRole extends BiohazardBaseRole {
    protected BioInfectedBaseRole(ResourceLocation identifier, int color) {
        super(identifier, color, false, true);
    }

    @Override
    public BioFaction faction() {
        return BioFaction.INFECTED;
    }

    @Override
    public boolean permanentKillOnMelee() {
        return false;
    }

    @Override
    public List<ShopEntry> getShopEntries() {
        var entries = new java.util.ArrayList<ShopEntry>();
        entries.add(
                createBioShopEntry(
                        TMMItems.DEFENSE_VIAL.getDefaultInstance(),
                        "item.noellesroles.bio_shop.carapace",
                        80,
                        dev.doctor4t.wathe.util.ShopEntry.Type.TOOL,
                        sp -> sp.level() instanceof ServerLevel sl && BiohazardSessions.active(sl) != null,
                        sp -> {
                            var session = BiohazardSessions.active(sp.serverLevel());
                            if (session == null || !session.buyCarapace(sp)) return false;
                            sp.displayClientMessage(Component.translatable("message.noellesroles.biohazard.bought_carapace")
                                    .withStyle(ChatFormatting.GREEN), true);
                            return true;
                        }));
        if (this instanceof BioTerminatorRole) {
            entries.add(createBioShopEntry(
                        BiohazardItems.BIO_ACID_ORB.getDefaultInstance(),
                        "item.noellesroles.bio_acid_orb",
                        org.agmas.noellesroles.game.modes.biohazard.BiohazardRules.ACID_ORB_PRICE,
                        dev.doctor4t.wathe.util.ShopEntry.Type.WEAPON,
                        sp -> {
                            var session = BiohazardSessions.active(sp.serverLevel());
                            return session != null && session.isTerminator(sp.getUUID());
                        }, null));
        }
        entries.addAll(List.of(
                createBioShopEntry(
                        Items.REDSTONE.getDefaultInstance(),
                        "item.noellesroles.bio_shop.rage_syringe",
                        120,
                        dev.doctor4t.wathe.util.ShopEntry.Type.TOOL,
                        sp -> {
                            var session = BiohazardSessions.active(sp.serverLevel());
                            return session != null && !session.isEvolved(sp.getUUID()) && !session.isTerminator(sp.getUUID());
                        },
                        sp -> {
                            var session = BiohazardSessions.active(sp.serverLevel());
                            if (session == null) return false;
                            session.addRage(sp, 50);
                            return true;
                        }),
                createBioShopEntry(
                        Items.FERMENTED_SPIDER_EYE.getDefaultInstance(),
                        "item.noellesroles.bio_shop.evo_spore",
                        160,
                        dev.doctor4t.wathe.util.ShopEntry.Type.TOOL,
                        sp -> {
                            var session = BiohazardSessions.active(sp.serverLevel());
                            return session != null && session.canBuyShopDraft(sp.getUUID());
                        },
                        sp -> {
                            var session = BiohazardSessions.active(sp.serverLevel());
                            return session != null && session.buyShopDraft(sp);
                        })
        ));
        return List.copyOf(entries);
    }
}
