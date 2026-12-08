package io.wifi.starrailexpress.game.modes.funny;

import io.wifi.starrailexpress.SRE;
import java.util.List;
import java.util.function.IntConsumer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerType;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

public class DarkPickMenu extends AbstractContainerMenu {
    public static final int MAX_GROUPS = 3;
    public static final String TITLE = "gui.sre.dark_pick.title";

    public record Choice(Component label, boolean taken, boolean selectable) {
        static final StreamCodec<RegistryFriendlyByteBuf, Choice> CODEC = StreamCodec.composite(
                ComponentSerialization.TRUSTED_STREAM_CODEC, Choice::label,
                ByteBufCodecs.BOOL, Choice::taken,
                ByteBufCodecs.BOOL, Choice::selectable, Choice::new);
    }

    public record Group(int size, int picked) {
        static final StreamCodec<RegistryFriendlyByteBuf, Group> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Group::size, ByteBufCodecs.VAR_INT, Group::picked, Group::new);
    }

    public record Turn(int id, int ownGroup, boolean picked, long deadline) {
        static final StreamCodec<RegistryFriendlyByteBuf, Turn> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Turn::id, ByteBufCodecs.VAR_INT, Turn::ownGroup,
                ByteBufCodecs.BOOL, Turn::picked, ByteBufCodecs.VAR_LONG, Turn::deadline, Turn::new);

        public boolean targetRound() { return id < MAX_GROUPS; }
        public int activeGroup() { return id % MAX_GROUPS; }
    }

    public record Offer(List<Choice> choices, List<Group> groups, Turn turn, Component instruction) {
        static final StreamCodec<RegistryFriendlyByteBuf, Offer> CODEC = StreamCodec.composite(
                Choice.CODEC.apply(ByteBufCodecs.list()), Offer::choices,
                Group.CODEC.apply(ByteBufCodecs.list(MAX_GROUPS)), Offer::groups,
                Turn.CODEC, Offer::turn, ComponentSerialization.TRUSTED_STREAM_CODEC, Offer::instruction, Offer::new);
    }

    public record Update(int containerId, Offer offer) implements CustomPacketPayload {
        public static final Type<Update> TYPE = new Type<>(SRE.wifiId("dark_pick_update"));
        static final StreamCodec<RegistryFriendlyByteBuf, Update> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Update::containerId, Offer.CODEC, Update::offer, Update::new);

        @Override public Type<Update> type() { return TYPE; }
    }

    public record Pick(int containerId, int turnId, int slot) implements CustomPacketPayload {
        static final Type<Pick> TYPE = new Type<>(SRE.wifiId("dark_pick_slot"));
        static final StreamCodec<RegistryFriendlyByteBuf, Pick> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Pick::containerId, ByteBufCodecs.VAR_INT, Pick::turnId,
                ByteBufCodecs.VAR_INT, Pick::slot, Pick::new);

        @Override public Type<Pick> type() { return TYPE; }
    }

    public static final ExtendedScreenHandlerType<DarkPickMenu, Offer> TYPE = new ExtendedScreenHandlerType<>(
            (id, inventory, offer) -> new DarkPickMenu(id, offer, null), Offer.CODEC);

    public static void register() {
        Registry.register(BuiltInRegistries.MENU, SRE.wifiId("dark_role_pick"), TYPE);
        PayloadTypeRegistry.playS2C().register(Update.TYPE, Update.CODEC);
        PayloadTypeRegistry.playC2S().register(Pick.TYPE, Pick.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Pick.TYPE, (pick, context) -> {
            ServerPlayer player = context.player();
            if (player.containerMenu instanceof DarkPickMenu menu && menu.containerId == pick.containerId()) {
                menu.select(player, pick);
            }
        });
    }

    private Offer offer;
    private final IntConsumer submit;

    private DarkPickMenu(int id, Offer offer, IntConsumer submit) {
        super(TYPE, id);
        this.offer = offer;
        this.submit = submit;
    }

    public Offer offer() { return offer; }

    public void update(Offer offer) { this.offer = offer; }

    public void sync(ServerPlayer player, Offer offer) {
        if (offer.equals(this.offer)) return;
        update(offer);
        ServerPlayNetworking.send(player, new Update(containerId, offer));
    }

    public static void open(ServerPlayer player, Offer offer, IntConsumer submit) {
        player.openMenu(new ExtendedScreenHandlerFactory<Offer>() {
            public Component getDisplayName() { return Component.translatable(TITLE); }
            public Offer getScreenOpeningData(ServerPlayer viewer) { return offer; }
            public AbstractContainerMenu createMenu(int id, Inventory inventory, Player viewer) {
                return new DarkPickMenu(id, offer, submit);
            }
        });
    }

    private void select(ServerPlayer player, Pick pick) {
        int slot = pick.slot();
        if (submit == null || pick.turnId() != offer.turn().id() || slot < 0 || slot >= offer.choices().size()
                || player.level().getGameTime() >= offer.turn().deadline() || !offer.choices().get(slot).selectable()) return;
        submit.accept(slot);
    }

    @Override
    public boolean stillValid(Player player) { return true; }

    @Override
    public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }
}
