package io.wifi.starrailexpress.game.modes.funny;

import io.wifi.starrailexpress.SRE;
import java.util.List;
import java.util.function.IntConsumer;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerType;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

public class DarkPickMenu extends AbstractContainerMenu {
    public record Offer(List<Component> choices, long deadline) {
        static final StreamCodec<RegistryFriendlyByteBuf, Offer> CODEC = StreamCodec.composite(
                ComponentSerialization.TRUSTED_STREAM_CODEC.apply(ByteBufCodecs.list(3)), Offer::choices,
                ByteBufCodecs.VAR_LONG, Offer::deadline, Offer::new);
    }

    public static final ExtendedScreenHandlerType<DarkPickMenu, Offer> TYPE = new ExtendedScreenHandlerType<>(
            (id, inventory, offer) -> new DarkPickMenu(id, offer, null), Offer.CODEC);

    public static void register() {
        Registry.register(BuiltInRegistries.MENU, SRE.wifiId("dark_role_pick"), TYPE);
    }

    public final Offer offer;
    private final IntConsumer submit;

    private DarkPickMenu(int id, Offer offer, IntConsumer submit) {
        super(TYPE, id);
        this.offer = offer;
        this.submit = submit;
    }

    public static void open(ServerPlayer player, Component title, Offer offer, IntConsumer submit) {
        player.openMenu(new ExtendedScreenHandlerFactory<Offer>() {
            public Component getDisplayName() { return title; }
            public Offer getScreenOpeningData(ServerPlayer viewer) { return offer; }
            public AbstractContainerMenu createMenu(int id, Inventory inventory, Player viewer) {
                return new DarkPickMenu(id, offer, submit);
            }
        });
    }

    @Override
    public boolean clickMenuButton(Player player, int index) {
        if (submit == null || index < 0 || index >= offer.choices.size()) return false;
        if (player.level().getGameTime() < offer.deadline) submit.accept(index);
        ((ServerPlayer) player).closeContainer();
        return true;
    }

    @Override
    public boolean stillValid(Player player) { return true; }

    @Override
    public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }
}
