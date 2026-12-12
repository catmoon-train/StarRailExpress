package org.agmas.noellesroles.game.christmas;

import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.index.TMMDescItems;
import io.wifi.starrailexpress.index.TMMItems;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.christmas.gift.ChristmasFx;
import org.agmas.noellesroles.game.christmas.gift.GiftBoxManager;
import org.agmas.noellesroles.game.christmas.gift.GiftLootRules;

import java.util.List;

public final class ChristmasItems {
    public static final Item FESTIVE_ORNAMENT = register("festive_ornament", new Item(new Item.Properties()));
    public static final Item WISH_GIFT_BOX = register("wish_gift_box", new Item(new Item.Properties().stacksTo(1)));
    public static final Item SURPRISE_GIFT_BOX = register("surprise_gift_box", new Item(new Item.Properties().stacksTo(1)));
    public static final Item PUBLIC_GIFT_BOX = register("public_gift_box", new EventItem(Action.PUBLIC));
    public static final Item PRANK_GIFT_BOX = register("prank_gift_box", new EventItem(Action.PRANK));
    public static final Item COAL_BOMB_GIFT_BOX = register("coal_bomb_gift_box", new EventItem(Action.COAL));
    public static final Item HOT_COCOA = register("hot_cocoa", new EventItem(Action.COCOA));
    public static final Item GINGERBREAD_CHARM = register("gingerbread_charm", new EventItem(Action.CHARM));
    public static final Item SLEIGH_BELL = register("sleigh_bell", new EventItem(Action.BELL));
    public static final Item TASK_SKIP_TICKET = register("task_skip_ticket", new EventItem(Action.TICKET));
    public static final Item CANDY_CANE = register("candy_cane", new EventItem(Action.CANDY_CANE));
    public static final Item DEFUSER = register("defuser", new EventItem(Action.DEFUSER));
    public static final Item PARTY_BELL = register("bell", new EventItem(Action.PARTY_BELL));

    private static final List<Item> ALL = List.of(
            FESTIVE_ORNAMENT, WISH_GIFT_BOX, SURPRISE_GIFT_BOX, PUBLIC_GIFT_BOX, PRANK_GIFT_BOX,
            COAL_BOMB_GIFT_BOX, HOT_COCOA, GINGERBREAD_CHARM, SLEIGH_BELL, TASK_SKIP_TICKET,
            CANDY_CANE, DEFUSER, PARTY_BELL);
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
            for (Item item : List.of(HOT_COCOA, CANDY_CANE, GINGERBREAD_CHARM, SLEIGH_BELL, PARTY_BELL, TASK_SKIP_TICKET, PUBLIC_GIFT_BOX)) {
                entries.accept(item);
            }
        });
        ItemGroupEvents.modifyEntriesEvent(TMMItems.MISC_ITEMS_GROUP).register(entries -> {
            for (Item item : List.of(FESTIVE_ORNAMENT, WISH_GIFT_BOX, SURPRISE_GIFT_BOX, DEFUSER, PRANK_GIFT_BOX, COAL_BOMB_GIFT_BOX)) {
                entries.accept(item);
            }
        });
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (entity.getTags().contains(GiftBoxManager.TARGET_TAG)) {
                if (hand != InteractionHand.MAIN_HAND) return InteractionResult.FAIL;
                if (level.isClientSide) return InteractionResult.SUCCESS;
                if (!(player instanceof ServerPlayer sp) || !ChristmasRuntime.eligible(sp)) return InteractionResult.FAIL;
                return ChristmasRuntime.session(sp.serverLevel()).gifts.interactEntity(sp, entity);
            }
            if (hand == InteractionHand.MAIN_HAND && entity instanceof Player && player.getMainHandItem().is(DEFUSER)) {
                if (!ChristmasRuntime.isEnabled(level)) return InteractionResult.PASS;
                if (level.isClientSide) return InteractionResult.SUCCESS;
                if (!(player instanceof ServerPlayer sp) || !(entity instanceof ServerPlayer target) || !ChristmasRuntime.eligible(sp)) {
                    return InteractionResult.FAIL;
                }
                var session = ChristmasRuntime.session(sp.serverLevel());
                if (session != null && session.bombs.has(target) && sp.canInteractWithEntity(target, 0) && session.bombs.disarm(target)) {
                    sp.getMainHandItem().shrink(1);
                    SREPlayerShopComponent.KEY.get(sp).addToBalance(25);
                    ChristmasRuntime.reward(sp, 5);
                    sp.level().playSound(null, target.blockPosition(), SoundEvents.SHEEP_SHEAR, SoundSource.PLAYERS, 1.0f, 1.2f);
                    sp.displayClientMessage(Component.translatable("message.noellesroles.christmas.defuser_teammate", target.getDisplayName()), true);
                    target.displayClientMessage(Component.translatable("message.noellesroles.christmas.defused_by_ally"), true);
                    return InteractionResult.CONSUME;
                }
                return InteractionResult.FAIL;
            }
            return InteractionResult.PASS;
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
            if (stack.is(GINGERBREAD_CHARM)) {
                stack.shrink(1);
                player.getInventory().setChanged();
                return true;
            }
        }
        return false;
    }

    private enum Action { PUBLIC, PRANK, COAL, COCOA, CHARM, BELL, TICKET, CANDY_CANE, DEFUSER, PARTY_BELL }

    private static final class EventItem extends Item {
        private final Action action;
        EventItem(Action action) { super(new Properties()); this.action = action; }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!ChristmasRuntime.isEnabled(level)) return InteractionResultHolder.pass(stack);
            if (level.isClientSide) return InteractionResultHolder.success(stack);
            if (!(player instanceof ServerPlayer sp) || !ChristmasRuntime.eligible(sp)) return InteractionResultHolder.fail(stack);
            var session = ChristmasRuntime.session(sp.serverLevel());
            boolean consume = true;
            boolean used = switch (action) {
                case PUBLIC -> { GiftLootRules.reward(sp); yield true; }
                case PRANK -> { GiftLootRules.prank(sp); yield true; }
                case COAL -> {
                    var tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
                    yield session.bombs.arm(sp, tag.hasUUID("GoblinUuid") ? tag.getUUID("GoblinUuid") : null);
                }
                case COCOA -> {
                    session.bombs.disarm(sp);
                    SREPlayerMoodComponent.KEY.get(sp).addMood(.25f);
                    sp.level().playSound(null, sp.blockPosition(), SoundEvents.GENERIC_DRINK, SoundSource.PLAYERS, 0.9f, 1.15f);
                    yield true;
                }
                case CHARM -> session.bombs.disarm(sp);
                case BELL -> {
                    sp.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 100, 1));
                    sp.level().playSound(null, sp.blockPosition(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 0.9f, 1.35f);
                    yield true;
                }
                case TICKET -> GiftLootRules.skipTask(sp);
                case CANDY_CANE -> {
                    SREPlayerMoodComponent.KEY.get(sp).addMood(.35f);
                    sp.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 120, 0));
                    sp.serverLevel().sendParticles(ParticleTypes.HEART, sp.getX(), sp.getY() + 1.2, sp.getZ(), 6, 0.35, 0.35, 0.35, 0.02);
                    sp.level().playSound(null, sp.blockPosition(), SoundEvents.GENERIC_EAT, SoundSource.PLAYERS, 0.9f, 1.2f);
                    yield true;
                }
                case DEFUSER -> {
                    if (!session.bombs.disarm(sp)) yield false;
                    SREPlayerShopComponent.KEY.get(sp).addToBalance(15);
                    ChristmasRuntime.reward(sp, 3);
                    sp.level().playSound(null, sp.blockPosition(), SoundEvents.SHEEP_SHEAR, SoundSource.PLAYERS, 1.0f, 1.2f);
                    sp.displayClientMessage(Component.translatable("message.noellesroles.christmas.defuser_self"), true);
                    yield true;
                }
                case PARTY_BELL -> {
                    if (sp.getCooldowns().isOnCooldown(this)) yield false;
                    boolean infinite = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getBoolean("InfinitePartyBell");
                    Vec3 eye = sp.getEyePosition();
                    Vec3 look = sp.getLookAngle();
                    ChristmasFx.playConfettiGun(sp.serverLevel(), eye.add(look.scale(0.5)), look, ChristmasFx.STYLE_BELL_POP, 1);
                    for (ServerPlayer nearby : sp.serverLevel().players()) {
                        if (!ChristmasRuntime.eligible(nearby) || nearby.distanceToSqr(sp) > 25.0) continue;
                        SREPlayerMoodComponent.KEY.get(nearby).addMood(0.20f);
                        nearby.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
                        nearby.removeEffect(MobEffects.BLINDNESS);
                    }
                    if (infinite) {
                        consume = false;
                        sp.getCooldowns().addCooldown(this, 240);
                    }
                    yield true;
                }
            };
            if (!used) return InteractionResultHolder.fail(stack);
            if (consume) stack.shrink(1);
            return InteractionResultHolder.consume(stack);
        }
    }
}
