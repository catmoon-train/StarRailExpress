package org.agmas.noellesroles.game.modes.biohazard.role;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.modes.biohazard.BioFaction;
import org.agmas.noellesroles.game.modes.biohazard.content.BioGunItem;
import org.agmas.noellesroles.game.modes.biohazard.roguelike.BiohazardCardId;
import org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSessions;
import org.agmas.noellesroles.utils.TestRoleHelper;
import org.jetbrains.annotations.NotNull;

import java.util.function.Predicate;

public abstract class BiohazardBaseRole extends NormalRole {
    protected BiohazardBaseRole(
            ResourceLocation identifier,
            int color,
            boolean isInnocent,
            boolean canUseKiller) {
        super(identifier, color, isInnocent, canUseKiller, MoodType.NONE, -1, true);
        // 生化狂潮是刚加入的模式，其职业同样是新加入的职业，标记为测试中职业
        TestRoleHelper.markAsTestRole(this);
    }

    public abstract BioFaction faction();

    public abstract int baseShieldLayers(int totalPlayers);

    public abstract int meleeShieldDamage(BioFaction targetFaction);

    public abstract boolean permanentKillOnMelee();

    public void applyAppearance(ServerPlayer player) {
    }

    public static boolean isBioRole(SRERole role) {
        return role instanceof BiohazardBaseRole;
    }

    protected static ShopEntry createBioShopEntry(
            ItemStack iconStack,
            String nameKey,
            int price,
            dev.doctor4t.wathe.util.ShopEntry.Type type,
            Predicate<ServerPlayer> canBuyFn,
            Predicate<ServerPlayer> onBuyFn) {
        ItemStack display = iconStack.copy();
        display.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                Component.translatable(nameKey).withStyle(ChatFormatting.AQUA));
        if (nameKey.startsWith("item.noellesroles.bio_shop.")) {
            display.set(net.minecraft.core.component.DataComponents.LORE,
                    new net.minecraft.world.item.component.ItemLore(java.util.List.of(
                            Component.translatable(nameKey + ".desc")
                                    .withStyle(s -> s.withColor(ChatFormatting.GRAY).withItalic(false)))));
        }
        return new ShopEntry(display, price, type) {
            @Override
            public boolean canBuy(@NotNull Player player) {
                if (!super.canBuy(player)) return false;
                if (iconStack.getItem() instanceof BioGunItem gun && gun.alreadyOwned(player)) return false;
                if (player instanceof ServerPlayer sp && canBuyFn != null) {
                    return canBuyFn.test(sp);
                }
                return true;
            }

            @Override
            public boolean onBuy(@NotNull Player player) {
                if (!(player instanceof ServerPlayer sp)) return false;
                if (onBuyFn != null && !onBuyFn.test(sp)) return false;
                if (onBuyFn == null && !super.onBuy(player)) return false;
                if (sp.level() instanceof ServerLevel sl) {
                    var session = BiohazardSessions.active(sl);
                    if (session != null && session.hasCard(sp.getUUID(), BiohazardCardId.H_ACCOUNTANT_DIVIDEND)) {
                        int rebate = Math.max(1, Math.round(price * 0.12F));
                        SREPlayerShopComponent.KEY.get(sp).addToBalance(rebate);
                        sp.displayClientMessage(Component.translatable("message.noellesroles.biohazard.accountant_rebate", rebate)
                                .withStyle(ChatFormatting.GOLD), true);
                    }
                }
                sp.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.72F, 1.28F);
                return true;
            }
        };
    }
}
