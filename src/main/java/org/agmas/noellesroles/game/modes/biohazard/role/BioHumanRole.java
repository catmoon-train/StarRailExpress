package org.agmas.noellesroles.game.modes.biohazard.role;

import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.agmas.noellesroles.game.modes.biohazard.BioFaction;
import org.agmas.noellesroles.game.modes.biohazard.BiohazardRules;
import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardGunSpec;
import org.agmas.noellesroles.game.modes.biohazard.content.BioGunItem;
import org.agmas.noellesroles.game.modes.biohazard.content.BiohazardItems;
import org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSessions;
import org.agmas.noellesroles.init.ModItems;

import java.util.List;

public class BioHumanRole extends BioHumanBaseRole {
    public BioHumanRole(ResourceLocation identifier) {
        super(identifier, 0xFF3FA7D6);
    }

    @Override
    public BioFaction faction() {
        return BioFaction.HUMAN;
    }

    @Override
    public int baseShieldLayers(int totalPlayers) {
        return 0;
    }

    @Override
    public List<ItemStack> getDefaultItems() {
        return List.of(
                BiohazardItems.BIO_KNIFE.getDefaultInstance(),
                BiohazardItems.BIO_PISTOL.getDefaultInstance(),
                TMMItems.LOCKPICK.getDefaultInstance()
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
                        "item.noellesroles.bio_shop.shield_vial",
                        120,
                        dev.doctor4t.wathe.util.ShopEntry.Type.TOOL,
                        sp -> {
                            var session = BiohazardSessions.active(sp.serverLevel());
                            return session != null && session.canBuyHumanShield(sp);
                        },
                        sp -> {
                            var session = BiohazardSessions.active(sp.serverLevel());
                            if (session == null) return false;
                            if (!session.grantHumanShield(sp, 1)) return false;
                            sp.displayClientMessage(Component.translatable("message.noellesroles.biohazard.bought_shield")
                                    .withStyle(ChatFormatting.AQUA), true);
                            return true;
                        }),
                gunEntry(BiohazardGunSpec.MAGNUM),
                gunEntry(BiohazardGunSpec.SMG),
                gunEntry(BiohazardGunSpec.SHOTGUN),
                gunEntry(BiohazardGunSpec.AK47),
                gunEntry(BiohazardGunSpec.M4A1),
                gunEntry(BiohazardGunSpec.LMG),
                gunEntry(BiohazardGunSpec.HEAVY_RIFLE),
                gunEntry(BiohazardGunSpec.PLASMA_RIFLE),
                gunEntry(BiohazardGunSpec.SPARK),
                gunEntry(BiohazardGunSpec.DUET),
                gunEntry(BiohazardGunSpec.FLUX),
                gunEntry(BiohazardGunSpec.VEIL),
                gunEntry(BiohazardGunSpec.ROOK),
                gunEntry(BiohazardGunSpec.CROWN),
                gunEntry(BiohazardGunSpec.ZIP),
                gunEntry(BiohazardGunSpec.WHISPER),
                gunEntry(BiohazardGunSpec.DRIFT),
                gunEntry(BiohazardGunSpec.FORGE),
                gunEntry(BiohazardGunSpec.HOUND),
                gunEntry(BiohazardGunSpec.BEACON),
                gunEntry(BiohazardGunSpec.MIST),
                gunEntry(BiohazardGunSpec.RIFT),
                gunEntry(BiohazardGunSpec.CREST),
                gunEntry(BiohazardGunSpec.KITE),
                gunEntry(BiohazardGunSpec.TWIN),
                gunEntry(BiohazardGunSpec.ECLIPSE),
                gunEntry(BiohazardGunSpec.TIDE),
                gunEntry(BiohazardGunSpec.TITAN),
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

    private static ShopEntry gunEntry(BiohazardGunSpec spec) {
        return gunEntry(spec, false);
    }

    static ShopEntry gunEntry(BiohazardGunSpec spec, boolean commandoOnly) {
        ItemStack gunStack = BiohazardItems.itemForGun(spec).getDefaultInstance();
        BioGunItem.initStack(gunStack, spec);
        return createBioShopEntry(
                gunStack,
                "item.noellesroles." + spec.itemId,
                spec.shopPrice,
                dev.doctor4t.wathe.util.ShopEntry.Type.WEAPON,
                sp -> {
                    if (sp.getInventory().countItem(gunStack.getItem()) != 0) return false;
                    if (!commandoOnly) return true;
                    var session = BiohazardSessions.active(sp.serverLevel());
                    return session != null && session.isCommandoHero(sp.getUUID());
                },
                sp -> {
                    ItemStack fresh = gunStack.copy();
                    BioGunItem.initStack(fresh, spec);
                    return org.agmas.noellesroles.utils.RoleUtils.insertStackInFreeSlot(sp, fresh);
                }
        );
    }
}
