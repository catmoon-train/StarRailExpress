package org.agmas.noellesroles.game.roles.innocence.auto_mechanic;

import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.ShopEntry;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerType;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.ModEffects;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class WheelchairWarrantyMenu extends AbstractContainerMenu {
    public record Offer(ItemStack stack, int price) {
        private static final StreamCodec<RegistryFriendlyByteBuf, Offer> CODEC = StreamCodec.composite(
                ItemStack.STREAM_CODEC, Offer::stack,
                ByteBufCodecs.VAR_INT, Offer::price,
                Offer::new);
    }

    public static final ExtendedScreenHandlerType<WheelchairWarrantyMenu, List<Offer>> TYPE =
            new ExtendedScreenHandlerType<>(
                    (id, inventory, offers) -> new WheelchairWarrantyMenu(id, offers, null, List.of()),
                    Offer.CODEC.apply(ByteBufCodecs.list(3)));

    public static void register() {
        Registry.register(BuiltInRegistries.MENU, Noellesroles.id("wheelchair_warranty"), TYPE);
    }

    private final List<Offer> offers;
    private final List<ShopEntry> entries;
    private final @Nullable ServerPlayer buyer;
    private final @Nullable ServerLevel level;
    private final long roundStart = GameUtils.startTime;

    private WheelchairWarrantyMenu(int id, List<Offer> offers, @Nullable ServerPlayer buyer, List<ShopEntry> entries) {
        super(TYPE, id);
        this.offers = List.copyOf(offers);
        this.entries = entries;
        this.buyer = buyer;
        this.level = buyer == null ? null : buyer.serverLevel();
    }

    public List<Offer> offers() {
        return offers;
    }

    static boolean open(ServerPlayer buyer, List<ShopEntry> entries) {
        var offers = entries.stream().map(entry -> new Offer(entry.stack().copy(), entry.price())).toList();
        return buyer.openMenu(new ExtendedScreenHandlerFactory<List<Offer>>() {
            @Override
            public Component getDisplayName() {
                return Component.translatable("item.noellesroles.wheelchair_warranty");
            }

            @Override
            public List<Offer> getScreenOpeningData(ServerPlayer viewer) {
                return offers;
            }

            @Override
            public AbstractContainerMenu createMenu(int id, Inventory inventory, Player viewer) {
                return new WheelchairWarrantyMenu(id, offers, buyer, entries);
            }
        }).isPresent();
    }

    @Override
    public boolean stillValid(Player player) {
        return buyer == null || (player == buyer && player.level() == level
                && GameUtils.startTime == roundStart && WheelchairWarrantyItem.canOpen(player));
    }

    @Override
    public boolean clickMenuButton(Player player, int index) {
        if (buyer == null || !stillValid(player) || index < 0 || index >= entries.size()) return false;
        ShopEntry entry = entries.get(index);
        if (entry.isSafeTime(player) || player.hasEffect(ModEffects.SHOP_BANNED)
                || player.getCooldowns().isOnCooldown(entry.stack().getItem()) || !entry.canBuy(player)) {
            player.displayClientMessage(Component.translatable("message.tip.purchase_failed"), true);
            return false;
        }
        if (!entry.hasEnoughCurrency(player)) {
            player.displayClientMessage(Component.translatable("message.tip.purchase_failed.not_enough_money"), true);
            return false;
        }
        if (!entry.onBuy(player)) {
            player.displayClientMessage(Component.translatable("message.tip.purchase_failed"), true);
            return false;
        }
        entry.spendCurrency(player);
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slot) {
        return ItemStack.EMPTY;
    }
}
