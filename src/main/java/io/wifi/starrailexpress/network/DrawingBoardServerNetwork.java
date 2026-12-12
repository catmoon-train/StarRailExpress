package io.wifi.starrailexpress.network;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.item.DrawingBoardItem;
import io.wifi.starrailexpress.util.DrawingBoardRecognizer;
import io.wifi.starrailexpress.util.drawing.DrawingBoardCustomConfig;
import io.wifi.starrailexpress.util.drawing.DrawingBoardPalette;
import io.wifi.starrailexpress.util.drawing.DrawingBoardTemplateExtractor;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.content.item.TimeStopClock;
import org.agmas.noellesroles.init.ModItems;

import java.util.ArrayList;
import java.util.List;

/**
 * 画板的服务端网络处理
 */
public class DrawingBoardServerNetwork {

    public static void registerPayloadTypes() {
        PayloadTypeRegistry.playC2S().register(
                DrawingBoardPayload.DrawBoardSavePayload.TYPE,
                DrawingBoardPayload.DrawBoardSavePayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                DrawingBoardPayload.DrawBoardRecognizePayload.TYPE,
                DrawingBoardPayload.DrawBoardRecognizePayload.CODEC);
        PayloadTypeRegistry.playC2S().register(
                DrawingBoardPayload.DrawBoardAdminActionPayload.TYPE,
                DrawingBoardPayload.DrawBoardAdminActionPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(
                DrawingBoardPayload.DrawBoardRegistrySyncPayload.TYPE,
                DrawingBoardPayload.DrawBoardRegistrySyncPayload.CODEC);
    }

    public static void register() {
        DrawingBoardRecognizer.getInstance().loadCustomConfig();

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            List<DrawingBoardCustomConfig.CustomEntry> entries = DrawingBoardRecognizer.getInstance().getActiveCustomEntries();
            if (!entries.isEmpty()) {
                sender.sendPacket(toSyncPayload(entries));
            }
        });

        ServerPlayNetworking.registerGlobalReceiver(DrawingBoardPayload.DrawBoardSavePayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            ItemStack stack = findDrawingBoardInHands(player);
            if (stack.isEmpty()) {
                return;
            }
            byte[] data = payload.pixels();
            if (data == null || data.length < 256) {
                return;
            }
            byte[][] pixels = new byte[16][16];
            for (int i = 0; i < 256; i++) {
                pixels[i / 16][i % 16] = data[i];
            }
            DrawingBoardItem.savePixelData(stack, pixels);
            DrawingBoardItem.setSelectedColor(stack, payload.selectedColor());
        });

        ServerPlayNetworking.registerGlobalReceiver(DrawingBoardPayload.DrawBoardRecognizePayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            ItemStack stack = findDrawingBoardInHands(player);
            if (stack.isEmpty()) {
                return;
            }

            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());

            int category = payload.category();
            if (payload.itemId() != null && !payload.itemId().isBlank()) {
                ResourceLocation rl = ResourceLocation.tryParse(payload.itemId());
                if (rl != null) {
                    int byId = DrawingBoardRecognizer.getCategoryForItemId(rl);
                    if (byId != DrawingBoardRecognizer.UNKNOWN) {
                        category = byId;
                    }
                }
            }

            boolean recognized = category != DrawingBoardRecognizer.UNKNOWN;
            boolean alreadyDrawn = recognized && gameWorld != null && gameWorld.isRunning()
                    && gameWorld.isCategoryDrawn(category);

            if (recognized && !alreadyDrawn) {
                Item item = DrawingBoardRecognizer.getItemForCategory(category);
                if (item != null) {
                    ItemStack itemStack = new ItemStack(item);
                    if (!player.getAbilities().instabuild) {
                        boolean hotbarFull = true;
                        for (int i = 0; i < 9; i++) {
                            if (player.getInventory().getItem(i).isEmpty()) {
                                hotbarFull = false;
                                break;
                            }
                        }
                        if (hotbarFull) {
                            player.displayClientMessage(
                                    Component.translatable("starrailexpress.drawing_board.recognize.inventory_full"),
                                    true);
                            return;
                        }
                        if (itemStack.getItem() == ModItems.TIME_STOP_CLOCK) {
                            itemStack.setDamageValue(TimeStopClock.MAX_DURABILITY - 1);
                        }
                        player.getInventory().add(itemStack);
                        ItemStack boardToConsume = findDrawingBoardInHands(player);
                        if (boardToConsume.isEmpty()) {
                            return;
                        }
                        boardToConsume.shrink(1);
                    } else {
                        player.getInventory().add(itemStack);
                    }
                    if (gameWorld != null) {
                        gameWorld.markCategoryDrawn(category);
                    }
                    player.displayClientMessage(
                            Component.translatable("starrailexpress.drawing_board.recognize.success_with",
                                    itemStack.getDisplayName()),
                            true);
                }
            } else if (alreadyDrawn) {
                player.displayClientMessage(
                        Component.translatable("starrailexpress.drawing_board.recognize.already_drawn"),
                        true);
            } else {
                player.displayClientMessage(
                        Component.translatable("starrailexpress.drawing_board.recognize.fail"),
                        true);
            }
        });

        ServerPlayNetworking.registerGlobalReceiver(DrawingBoardPayload.DrawBoardAdminActionPayload.TYPE,
                (payload, context) -> {
                    ServerPlayer player = context.player();
                    context.server().execute(() -> handleAdminAction(player, payload));
                });
    }

    private static void handleAdminAction(ServerPlayer player, DrawingBoardPayload.DrawBoardAdminActionPayload payload) {
        if (!player.hasPermissions(2)) {
            return;
        }
        String action = payload.action();
        DrawingBoardRecognizer recognizer = DrawingBoardRecognizer.getInstance();

        if ("reload".equals(action)) {
            recognizer.reloadAllTemplates();
            broadcastSync(player.server);
            return;
        }

        ResourceLocation itemId = ResourceLocation.tryParse(payload.itemId() == null ? "" : payload.itemId().trim());
        if (itemId == null) {
            return;
        }

        if ("remove".equals(action)) {
            if (recognizer.removeCustomItem(itemId)) {
                DrawingBoardCustomConfig.save(recognizer.getActiveCustomEntries());
                broadcastSync(player.server);
            }
            return;
        }

        byte[][] pattern = null;
        if (payload.customPixels() != null && payload.customPixels().length >= 256) {
            pattern = DrawingBoardPalette.createEmptyCanvas();
            for (int i = 0; i < 256; i++) {
                pattern[i / 16][i % 16] = payload.customPixels()[i];
            }
        }

        if ("add_default".equals(action)) {
            // 服务端优先自行提取模组内置贴图；若专用服务端缺少原版客户端贴图，则回退使用管理员端提取的默认模版
            List<byte[][]> serverExtracted = DrawingBoardTemplateExtractor.extractTemplates(itemId, null);
            if (!serverExtracted.isEmpty()) {
                recognizer.registerOrUpdateCustomItem(itemId, null, false);
            } else {
                recognizer.registerOrUpdateCustomItem(itemId, pattern, false);
            }
            DrawingBoardCustomConfig.save(recognizer.getActiveCustomEntries());
            broadcastSync(player.server);
        } else if ("add_custom".equals(action) && pattern != null) {
            recognizer.registerOrUpdateCustomItem(itemId, pattern, payload.overrideDefault());
            DrawingBoardCustomConfig.save(recognizer.getActiveCustomEntries());
            broadcastSync(player.server);
        }
    }

    private static void broadcastSync(MinecraftServer server) {
        if (server == null) {
            return;
        }
        DrawingBoardPayload.DrawBoardRegistrySyncPayload payload =
                toSyncPayload(DrawingBoardRecognizer.getInstance().getActiveCustomEntries());
        for (ServerPlayer online : server.getPlayerList().getPlayers()) {
            ServerPlayNetworking.send(online, payload);
        }
    }

    private static DrawingBoardPayload.DrawBoardRegistrySyncPayload toSyncPayload(
            List<DrawingBoardCustomConfig.CustomEntry> entries) {
        List<DrawingBoardPayload.SyncedCustomEntry> synced = new ArrayList<>(entries.size());
        for (DrawingBoardCustomConfig.CustomEntry e : entries) {
            synced.add(new DrawingBoardPayload.SyncedCustomEntry(e.itemId, e.customPatternHex, e.overrideDefault));
        }
        return new DrawingBoardPayload.DrawBoardRegistrySyncPayload(synced);
    }

    private static ItemStack findDrawingBoardInHands(ServerPlayer player) {
        ItemStack mainHand = player.getItemInHand(InteractionHand.MAIN_HAND);
        if (mainHand.getItem() instanceof DrawingBoardItem) {
            return mainHand;
        }
        ItemStack offHand = player.getItemInHand(InteractionHand.OFF_HAND);
        if (offHand.getItem() instanceof DrawingBoardItem) {
            return offHand;
        }
        return ItemStack.EMPTY;
    }
}
