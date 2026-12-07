package org.agmas.noellesroles.game.christmas;

import io.wifi.starrailexpress.index.TMMDescItems;
import io.wifi.starrailexpress.index.TMMItems;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.game.christmas.gift.GiftBoxManager;
import org.agmas.noellesroles.game.christmas.gift.GiftLootRules;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import java.util.List;

public final class ChristmasItems {
    public static final Item FESTIVE_ORNAMENT = register("festive_ornament", new Item(new Item.Properties()));
    public static final Item WISH_GIFT_BOX = register("wish_gift_box", new Item(new Item.Properties().stacksTo(1)));
    public static final Item PUBLIC_GIFT_BOX = register("public_gift_box", new EventItem(Action.PUBLIC));
    public static final Item PRANK_GIFT_BOX = register("prank_gift_box", new EventItem(Action.PRANK));
    public static final Item COAL_BOMB_GIFT_BOX = register("coal_bomb_gift_box", new EventItem(Action.COAL));
    public static final Item HOT_COCOA = register("hot_cocoa", new EventItem(Action.COCOA));
    public static final Item GINGERBREAD_CHARM = register("gingerbread_charm", new EventItem(Action.CHARM));
    public static final Item SLEIGH_BELL = register("sleigh_bell", new EventItem(Action.BELL));
    public static final Item TASK_SKIP_TICKET = register("task_skip_ticket", new EventItem(Action.TICKET));
    private static final List<Item> ALL = List.of(FESTIVE_ORNAMENT, WISH_GIFT_BOX, PUBLIC_GIFT_BOX, PRANK_GIFT_BOX, COAL_BOMB_GIFT_BOX, HOT_COCOA, GINGERBREAD_CHARM, SLEIGH_BELL, TASK_SKIP_TICKET);
    private static boolean initialized;

    private ChristmasItems() {}
    private static Item register(String id, Item item) {
        return Registry.register(BuiltInRegistries.ITEM, ResourceLocation.fromNamespaceAndPath("noellesroles", "christmas_" + id), item);
    }
    public static void initialize() {
        if (initialized) return;
        initialized = true;
        TMMDescItems.introItems.addAll(ALL);
        ItemGroupEvents.modifyEntriesEvent(TMMItems.NOELLESROLES_ALL_GROUP).register(entries -> ALL.forEach(entries::accept));
        ItemGroupEvents.modifyEntriesEvent(TMMItems.CONSUMABLES_GROUP).register(entries -> {
            for (Item item : List.of(HOT_COCOA, GINGERBREAD_CHARM, SLEIGH_BELL, TASK_SKIP_TICKET, PUBLIC_GIFT_BOX)) entries.accept(item);
        });
        ItemGroupEvents.modifyEntriesEvent(TMMItems.MISC_ITEMS_GROUP).register(entries -> {
            for (Item item : List.of(FESTIVE_ORNAMENT, WISH_GIFT_BOX, PRANK_GIFT_BOX, COAL_BOMB_GIFT_BOX)) entries.accept(item);
        });
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (!entity.getTags().contains(GiftBoxManager.TARGET_TAG)) return InteractionResult.PASS;
            if (hand != InteractionHand.MAIN_HAND) return InteractionResult.FAIL;
            if (level.isClientSide) return InteractionResult.SUCCESS;
            if (!(player instanceof ServerPlayer sp) || !ChristmasRuntime.eligible(sp)) return InteractionResult.FAIL;
            return ChristmasRuntime.session(sp.serverLevel()).gifts.interactEntity(sp, entity);
        });
    }
    public static boolean isEventItem(Item item) { return ALL.contains(item); }
    public static void give(ServerPlayer player, ItemStack stack) {
        if (stack.isEmpty()) return;
        player.getInventory().add(stack);
        if (!stack.isEmpty()) player.drop(stack, false);
        player.getInventory().setChanged();
        player.inventoryMenu.broadcastChanges();
    }
    public static boolean consumeCharm(ServerPlayer player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.is(GINGERBREAD_CHARM)) { stack.shrink(1); player.getInventory().setChanged(); return true; }
        }
        return false;
    }
    private enum Action { PUBLIC, PRANK, COAL, COCOA, CHARM, BELL, TICKET }
    private static final class EventItem extends Item {
        private final Action action;
        EventItem(Action action) { super(new Properties()); this.action = action; }
        @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!ChristmasRuntime.isEnabled(level)) return InteractionResultHolder.pass(stack);
            if (level.isClientSide) return InteractionResultHolder.success(stack);
            if (!(player instanceof ServerPlayer sp) || !ChristmasRuntime.eligible(sp)) return InteractionResultHolder.fail(stack);
            var session = ChristmasRuntime.session(sp.serverLevel());
            boolean used = switch (action) {
                case PUBLIC -> { GiftLootRules.reward(sp); yield true; }
                case PRANK -> { GiftLootRules.prank(sp); yield true; }
                case COAL -> { var tag = stack.getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.EMPTY).copyTag(); yield session.bombs.arm(sp, tag.hasUUID("GoblinUuid") ? tag.getUUID("GoblinUuid") : null); }
                case COCOA -> { session.bombs.disarm(sp); io.wifi.starrailexpress.cca.SREPlayerMoodComponent.KEY.get(sp).addMood(.25f); yield true; }
                case CHARM -> session.bombs.disarm(sp);
                case BELL -> { sp.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 100, 1)); yield true; }
                case TICKET -> GiftLootRules.skipTask(sp);
            };
            if (!used) return InteractionResultHolder.fail(stack);
            stack.shrink(1);
            return InteractionResultHolder.consume(stack);
        }
    }
}
