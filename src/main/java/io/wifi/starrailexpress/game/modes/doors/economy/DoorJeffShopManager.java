package io.wifi.starrailexpress.game.modes.doors.economy;
import io.wifi.utils.SreI18n;

import com.mojang.math.Transformation;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.doors.DoorScalingProfile;
import io.wifi.starrailexpress.game.modes.doors.SREDoorGameMode;
import io.wifi.starrailexpress.game.modes.doors.item.DoorItems;
import io.wifi.starrailexpress.game.modes.doors.killer.DoorKillerRoles;
import io.wifi.starrailexpress.game.modes.doors.map.DoorRoomInstance;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.util.SREItemUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Brightness;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 第 0 关前台、第 25 关医疗前哨、第 52 关 Jeff 商店与第 75 关圣光礼拜堂补给系统：
 * 支持单人限购与随对局人数动态缩放的稀有神圣武器全局限购，防止极少数高金币前锋垄断战局。
 */
public final class DoorJeffShopManager {
    public record ShopOffer(Item item, int price, String labelKey, int perPlayerLimit, boolean usesGlobalCap) {
    }

    private static final List<ShopOffer> PRE_RUN_OFFERS = List.of(
            new ShopOffer(DoorItems.DOOR_FLASHLIGHT, 30, "item.starrailexpress.door_flashlight", 1, false),
            new ShopOffer(DoorItems.DOOR_SKELETON_KEY, 35, "item.starrailexpress.door_skeleton_key", 2, false),
            new ShopOffer(DoorItems.DOOR_BANDAGE, 25, "item.starrailexpress.door_bandage", 3, false),
            new ShopOffer(DoorItems.DOOR_VITAMINS, 40, "item.starrailexpress.door_vitamins", 2, false)
    );

    private static final List<ShopOffer> OUTPOST_25_OFFERS = List.of(
            new ShopOffer(DoorItems.DOOR_BANDAGE, 20, "item.starrailexpress.door_bandage", 4, false),
            new ShopOffer(DoorItems.DOOR_SANITY_PILL, 35, "item.starrailexpress.door_sanity_pill", 3, false),
            new ShopOffer(DoorItems.DOOR_FLASHLIGHT, 28, "item.starrailexpress.door_flashlight", 2, false),
            new ShopOffer(DoorItems.DOOR_SKELETON_KEY, 32, "item.starrailexpress.door_skeleton_key", 2, false)
    );

    private static final List<ShopOffer> JEFF_OFFERS = List.of(
            new ShopOffer(DoorItems.DOOR_CRUCIFIX, 150, "item.starrailexpress.door_crucifix", 1, true),
            new ShopOffer(DoorItems.DOOR_EXORCIST_REVOLVER, 180, "item.starrailexpress.door_exorcist_revolver", 1, true),
            new ShopOffer(DoorItems.DOOR_VITAMINS, 45, "item.starrailexpress.door_vitamins", 3, false),
            new ShopOffer(DoorItems.DOOR_SANITY_PILL, 40, "item.starrailexpress.door_sanity_pill", 3, false),
            new ShopOffer(DoorItems.DOOR_SKELETON_KEY, 35, "item.starrailexpress.door_skeleton_key", 3, false)
    );

    private static final List<ShopOffer> CHAPEL_75_OFFERS = List.of(
            new ShopOffer(DoorItems.DOOR_CRUCIFIX, 150, "item.starrailexpress.door_crucifix", 1, true),
            new ShopOffer(DoorItems.DOOR_EXORCIST_REVOLVER, 180, "item.starrailexpress.door_exorcist_revolver", 1, true),
            new ShopOffer(DoorItems.DOOR_VITAMINS, 42, "item.starrailexpress.door_vitamins", 3, false),
            new ShopOffer(DoorItems.DOOR_SANITY_PILL, 35, "item.starrailexpress.door_sanity_pill", 3, false),
            new ShopOffer(DoorItems.DOOR_BANDAGE, 20, "item.starrailexpress.door_bandage", 4, false)
    );

    private static final Map<UUID, ShopOffer> activeOffers = new HashMap<>();
    private static final Map<UUID, UUID> offerTextDisplays = new HashMap<>();
    private static final Map<UUID, UUID> offerItemDisplays = new HashMap<>();
    private static final Map<Item, Integer> globalRemainingStock = new HashMap<>();
    private static final Map<UUID, Map<Item, Integer>> playerPurchasedCounts = new HashMap<>();

    private DoorJeffShopManager() {
    }

    public static void clear() {
        activeOffers.clear();
        offerTextDisplays.clear();
        offerItemDisplays.clear();
        globalRemainingStock.clear();
        playerPurchasedCounts.clear();
    }

    public static void resetForNewMatch(DoorScalingProfile profile) {
        clear();
        DoorScalingProfile safe = profile != null ? profile : DoorScalingProfile.forPlayerCount(12);
        globalRemainingStock.put(DoorItems.DOOR_CRUCIFIX, safe.crucifixGlobalStock());
        globalRemainingStock.put(DoorItems.DOOR_EXORCIST_REVOLVER, safe.revolverGlobalStock());
    }

    public static void spawnPreRunShop(ServerLevel level, DoorRoomInstance room, int x, int y, int startZ) {
        spawnOffers(level, room, x, y, startZ, 2, PRE_RUN_OFFERS);
    }

    public static void spawnOutpostShop(ServerLevel level, DoorRoomInstance room, int x, int y, int startZ) {
        spawnOffers(level, room, x, y, startZ, 2, OUTPOST_25_OFFERS);
    }

    public static void spawnJeffShop(ServerLevel level, DoorRoomInstance room, int x, int y, int startZ) {
        spawnOffers(level, room, x, y, startZ, 2, JEFF_OFFERS);
    }

    public static void spawnChapelShop(ServerLevel level, DoorRoomInstance room, int x, int y, int startZ) {
        spawnOffers(level, room, x, y, startZ, 2, CHAPEL_75_OFFERS);
    }

    private static void spawnOffers(ServerLevel level, DoorRoomInstance room, int x, int y, int startZ, int stepZ,
                                    List<ShopOffer> offers) {
        for (int i = 0; i < offers.size(); i++) {
            ShopOffer offer = offers.get(i);
            double px = x + 0.5;
            double py = y + 0.35;
            double pz = startZ + i * stepZ + 0.5;

            UUID itemDisplayId = null;
            Display.ItemDisplay itemDisplay = EntityType.ITEM_DISPLAY.create(level);
            if (itemDisplay != null) {
                itemDisplay.setPos(px, py + 0.30, pz);
                itemDisplay.setItemStack(new ItemStack(offer.item()));
                itemDisplay.setItemTransform(ItemDisplayContext.FIXED);
                itemDisplay.setTransformationInterpolationDuration(8);
                itemDisplay.setBrightnessOverride(Brightness.FULL_BRIGHT);
                itemDisplay.setTransformation(new Transformation(
                        new Vector3f(0f, 0f, 0f), new Quaternionf().rotateY(i * 0.8f),
                        new Vector3f(0.58f, 0.58f, 0.58f), new Quaternionf()));
                level.addFreshEntity(itemDisplay);
                itemDisplayId = itemDisplay.getUUID();
                room.spawnedEntityIds.add(itemDisplayId);
            }

            UUID textId = null;
            Display.TextDisplay textDisplay = EntityType.TEXT_DISPLAY.create(level);
            if (textDisplay != null) {
                textDisplay.setPos(px, py + 0.82, pz);
                textDisplay.setText(buildOfferLabel(offer));
                textDisplay.setBillboardConstraints(Display.BillboardConstraints.CENTER);
                level.addFreshEntity(textDisplay);
                textId = textDisplay.getUUID();
                room.spawnedEntityIds.add(textId);
            }

            Interaction hitBox = EntityType.INTERACTION.create(level);
            if (hitBox != null) {
                hitBox.setPos(px, y, pz);
                hitBox.setWidth(0.95f);
                hitBox.setHeight(1.35f);
                level.addFreshEntity(hitBox);
                room.spawnedEntityIds.add(hitBox.getUUID());
                activeOffers.put(hitBox.getUUID(), offer);
                if (textId != null) {
                    offerTextDisplays.put(hitBox.getUUID(), textId);
                }
                if (itemDisplayId != null) {
                    offerItemDisplays.put(hitBox.getUUID(), itemDisplayId);
                }
            }
        }
    }

    public static void tickAnimations(ServerLevel level) {
        if (offerItemDisplays.isEmpty()) return;
        long now = level.getGameTime();
        if (now % 8L != 0L) return;
        float angle = (now % 160L) * (Mth.TWO_PI / 160.0f);
        int idx = 0;
        for (UUID displayId : offerItemDisplays.values()) {
            idx++;
            if (!(level.getEntity(displayId) instanceof Display.ItemDisplay id)) continue;
            float bob = Mth.sin(angle * 2.0f + idx * 0.9f) * 0.06f;
            id.setTransformationInterpolationDelay(0);
            id.setTransformationInterpolationDuration(8);
            id.setTransformation(new Transformation(
                    new Vector3f(0f, bob, 0f),
                    new Quaternionf().rotateY(angle + idx * 0.7f).rotateX(0.18f),
                    new Vector3f(0.58f, 0.58f, 0.58f),
                    new Quaternionf()));
        }
    }

    private static Component buildOfferLabel(ShopOffer offer) {
        if (!offer.usesGlobalCap()) {
            return Component.translatable(offer.labelKey())
                    .append(Component.literal(" §6[").append(String.valueOf(offer.price())).append(Component.translatable("sre.auto.99ee455f5bb7")));
        }
        int stock = globalRemainingStock.getOrDefault(offer.item(), 0);
        if (stock <= 0) {
            return Component.translatable(offer.labelKey())
                    .append(Component.translatable("sre.auto.40812d70ddf4"));
        }
        return Component.translatable(offer.labelKey())
                .append(Component.literal(" §6[").append(String.valueOf(offer.price())).append(Component.translatable("sre.auto.eb5d2a19e42d")).append(String.valueOf(stock)).append("]"));
    }

    public static InteractionResult onInteractEntity(ServerPlayer player, Entity entity, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        ShopOffer offer = activeOffers.get(entity.getUUID());
        if (offer == null) {
            return InteractionResult.PASS;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(player.level());
        if (!game.isRunning() || !(game.getGameMode() instanceof SREDoorGameMode)) {
            return InteractionResult.PASS;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(player) || DoorKillerRoles.isDoorKiller(game.getRole(player))) {
            return InteractionResult.FAIL;
        }

        if (offer.usesGlobalCap()) {
            int stock = globalRemainingStock.getOrDefault(offer.item(), 0);
            if (stock <= 0) {
                player.playNotifySound(TMMSounds.UI_SHOP_BUY_FAIL, SoundSource.PLAYERS, 0.9F, 0.9F);
                player.displayClientMessage(Component.translatable("message.sre.door_mode.shop.sold_out")
                        .withStyle(ChatFormatting.RED), true);
                return InteractionResult.CONSUME;
            }
        }

        Map<Item, Integer> playerCounts = playerPurchasedCounts.computeIfAbsent(player.getUUID(), k -> new HashMap<>());
        int bought = playerCounts.getOrDefault(offer.item(), 0);
        if (bought >= offer.perPlayerLimit()) {
            player.playNotifySound(TMMSounds.UI_SHOP_BUY_FAIL, SoundSource.PLAYERS, 0.9F, 1.0F);
            player.displayClientMessage(Component.translatable("message.sre.door_mode.shop.limit_reached",
                    offer.perPlayerLimit()).withStyle(ChatFormatting.YELLOW), true);
            return InteractionResult.CONSUME;
        }

        SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
        if (shop.balance < offer.price()) {
            player.playNotifySound(TMMSounds.UI_SHOP_BUY_FAIL, SoundSource.PLAYERS, 0.9F, 1.0F);
            player.displayClientMessage(Component.translatable("message.sre.door_mode.shop.not_enough_gold", offer.price())
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResult.CONSUME;
        }

        shop.addToBalance(-offer.price());
        playerCounts.put(offer.item(), bought + 1);
        if (offer.usesGlobalCap()) {
            int nextStock = Math.max(0, globalRemainingStock.getOrDefault(offer.item(), 1) - 1);
            globalRemainingStock.put(offer.item(), nextStock);
            refreshAllDisplaysForItem(player.serverLevel(), offer.item());
        }

        SREItemUtils.insertStackInFreeSlot(player, new ItemStack(offer.item()));
        player.level().playSound(null, player.blockPosition(), TMMSounds.UI_SHOP_BUY, SoundSource.PLAYERS, 1.0F, 1.05F);
        player.displayClientMessage(Component.translatable("message.sre.door_mode.shop.bought",
                Component.translatable(offer.labelKey()), offer.price()).withStyle(ChatFormatting.GOLD), true);
        if (SRE.REPLAY_MANAGER != null) {
            SRE.REPLAY_MANAGER.recordStoreBuy(player.getUUID(),
                    BuiltInRegistries.ITEM.getKey(offer.item()), 1, offer.price());
        }
        // MVP 购物评分：车门模式商店只消耗金币，按金币消耗折算。
        io.wifi.starrailexpress.settlement.MvpScoreTracker.recordGoldSpend(player.getUUID(), offer.price());
        return InteractionResult.CONSUME;
    }

    private static void refreshAllDisplaysForItem(ServerLevel level, Item item) {
        for (var entry : activeOffers.entrySet()) {
            if (entry.getValue().item() == item) {
                UUID textId = offerTextDisplays.get(entry.getKey());
                if (textId != null && level.getEntity(textId) instanceof Display.TextDisplay td) {
                    td.setText(buildOfferLabel(entry.getValue()));
                }
            }
        }
    }
}
