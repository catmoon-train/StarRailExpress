package io.wifi.starrailexpress.game.modes.funny.wheelchair_war;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.index.TMMItems;
import net.exmo.sre.sync.MysqlPlayerDataStore;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;
import org.agmas.noellesroles.init.ModItems;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 轮椅大战服务器层战备仓库与战备背包管理器（MySQL 同步 + 本地 JSON 兜底）。
 */
public final class WheelchairWarStashManager {
    public static final String DATA_KEY = "wheelchair_war_stash";
    private static final Gson GSON = new GsonBuilder().create();
    private static final long DEBOUNCE_MS = 5_000L;

    public static final class PlayerStash {
        public StashGrid warehouse = new StashGrid(StashGrid.WAREHOUSE_COLS, StashGrid.WAREHOUSE_ROWS);
        public StashGrid backpack = new StashGrid(StashGrid.BACKPACK_COLS, StashGrid.BACKPACK_ROWS);
        public boolean initialized;
        public boolean loadedFromMysql;
    }

    private static final Map<UUID, PlayerStash> CACHE = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> PENDING_SAVES = new ConcurrentHashMap<>();

    private WheelchairWarStashManager() {
    }

    public static void registerEvents() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                loadPlayer(server, handler.getPlayer()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                flushOnDisconnect(server, handler.getPlayer().getUUID()));
        ServerTickEvents.END_SERVER_TICK.register(WheelchairWarStashManager::tick);
        ServerLifecycleEvents.SERVER_STOPPING.register(WheelchairWarStashManager::flushAllOnShutdown);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            CACHE.clear();
            PENDING_SAVES.clear();
        });
    }

    public static PlayerStash getOrCreate(ServerPlayer player) {
        PlayerStash stash = CACHE.computeIfAbsent(player.getUUID(), id -> new PlayerStash());
        if (!stash.initialized) {
            loadLocalInto(player.server, player.getUUID(), stash);
            if (!stash.initialized) {
                populateStarterKit(stash, player.registryAccess());
                stash.initialized = true;
                queueSave(player.getUUID());
            }
        }
        return stash;
    }

    private static void populateStarterKit(PlayerStash stash, HolderLookup.Provider registries) {
        addStarterItem(stash.warehouse, new ItemStack(ModItems.MODULAR_CHAIR), registries);
        addStarterItem(stash.warehouse, new ItemStack(ModItems.CHAIR_WHEEL), registries);
        addStarterItem(stash.warehouse, new ItemStack(ModItems.CHAIR_WHEEL), registries);
        addStarterItem(stash.warehouse, new ItemStack(ModItems.CHAIR_SEAT), registries);
        addStarterItem(stash.warehouse, new ItemStack(ModItems.CHAIR_BATTERY), registries);
        addStarterItem(stash.warehouse, new ItemStack(ModItems.CHAIR_MOTOR), registries);
        addStarterItem(stash.backpack, new ItemStack(TMMItems.GRENADE), registries);
    }

    private static void addStarterItem(StashGrid grid, ItemStack stack, HolderLookup.Provider registries) {
        if (stack.isEmpty()) return;
        String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        String json = WheelchairWarItemWeights.serializeStack(stack, registries);
        int weight = WheelchairWarItemWeights.getWeight(stack);
        grid.placeAuto(itemId, stack.getCount(), json, weight);
    }

    private static void loadPlayer(MinecraftServer server, ServerPlayer player) {
        UUID uuid = player.getUUID();
        PlayerStash stash = CACHE.computeIfAbsent(uuid, id -> new PlayerStash());
        if (MysqlPlayerDataStore.isAvailable()) {
            MysqlPlayerDataStore.loadBatchAsync(uuid, List.of(DATA_KEY)).whenComplete((records, err) ->
                    server.execute(() -> {
                        if (err == null && records != null && records.containsKey(DATA_KEY)) {
                            applyJson(stash, records.get(DATA_KEY).payload());
                            stash.loadedFromMysql = true;
                            stash.initialized = true;
                        } else {
                            if (err == null) {
                                stash.loadedFromMysql = true;
                            }
                            if (!stash.initialized) {
                                loadLocalInto(server, uuid, stash);
                            }
                            if (!stash.initialized) {
                                populateStarterKit(stash, server.registryAccess());
                                stash.initialized = true;
                                queueSave(uuid);
                            }
                        }
                        syncToClient(player, false);
                    }));
        } else {
            getOrCreate(player);
        }
    }

    private static void applyJson(PlayerStash stash, String raw) {
        if (raw == null || raw.isBlank()) return;
        try {
            JsonObject root = JsonParser.parseString(raw).getAsJsonObject();
            if (root.has("warehouse") && root.get("warehouse").isJsonObject()) {
                stash.warehouse = StashGrid.fromJson(root.getAsJsonObject("warehouse"),
                        StashGrid.WAREHOUSE_COLS, StashGrid.WAREHOUSE_ROWS);
            }
            if (root.has("backpack") && root.get("backpack").isJsonObject()) {
                stash.backpack = StashGrid.fromJson(root.getAsJsonObject("backpack"),
                        StashGrid.BACKPACK_COLS, StashGrid.BACKPACK_ROWS);
            }
        } catch (Exception e) {
            SRE.LOGGER.warn("解析轮椅大战战备仓库 JSON 失败", e);
        }
    }

    private static String toJsonString(PlayerStash stash) {
        JsonObject root = new JsonObject();
        root.add("warehouse", stash.warehouse.toJson());
        root.add("backpack", stash.backpack.toJson());
        return GSON.toJson(root);
    }

    private static Path localFile(MinecraftServer server, UUID uuid) {
        return server.getWorldPath(LevelResource.ROOT).resolve("wheelchair_war_stashes").resolve(uuid + ".json");
    }

    private static void loadLocalInto(MinecraftServer server, UUID uuid, PlayerStash stash) {
        if (server == null) return;
        Path path = localFile(server, uuid);
        if (!Files.exists(path)) return;
        try {
            String content = Files.readString(path, StandardCharsets.UTF_8);
            applyJson(stash, content);
            stash.initialized = true;
        } catch (Exception e) {
            SRE.LOGGER.warn("读取本地战备仓库文件失败: {}", path, e);
        }
    }

    private static void saveLocal(MinecraftServer server, UUID uuid, PlayerStash stash) {
        if (server == null || stash == null) return;
        try {
            Path path = localFile(server, uuid);
            Files.createDirectories(path.getParent());
            Files.writeString(path, toJsonString(stash), StandardCharsets.UTF_8);
        } catch (Exception e) {
            SRE.LOGGER.warn("写入本地战备仓库文件失败: {}", uuid, e);
        }
    }

    public static void queueSave(UUID uuid) {
        PENDING_SAVES.put(uuid, System.currentTimeMillis() + DEBOUNCE_MS);
    }

    private static void tick(MinecraftServer server) {
        if (PENDING_SAVES.isEmpty()) return;
        long now = System.currentTimeMillis();
        var it = PENDING_SAVES.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            if (now < entry.getValue()) continue;
            it.remove();
            saveNow(server, entry.getKey(), false);
        }
    }

    private static void flushOnDisconnect(MinecraftServer server, UUID uuid) {
        PENDING_SAVES.remove(uuid);
        saveNow(server, uuid, true);
    }

    private static void flushAllOnShutdown(MinecraftServer server) {
        for (UUID uuid : List.copyOf(CACHE.keySet())) {
            PENDING_SAVES.remove(uuid);
            saveNow(server, uuid, true);
        }
    }

    private static void saveNow(MinecraftServer server, UUID uuid, boolean force) {
        PlayerStash stash = CACHE.get(uuid);
        if (stash == null || !stash.initialized) return;
        saveLocal(server, uuid, stash);
        if (MysqlPlayerDataStore.isAvailable()) {
            String payload = toJsonString(stash);
            long now = System.currentTimeMillis();
            Map<String, String> map = Map.of(DATA_KEY, payload);
            var future = (force || !stash.loadedFromMysql)
                    ? MysqlPlayerDataStore.saveBatchForceAsync(uuid, map, now)
                    : MysqlPlayerDataStore.saveBatchAsync(uuid, map, now);
            future.whenComplete((ok, err) -> {
                if (Boolean.TRUE.equals(ok)) {
                    stash.loadedFromMysql = true;
                }
            });
        }
    }

    public static void openStashScreen(ServerPlayer player) {
        getOrCreate(player);
        syncToClient(player, true);
    }

    public static void syncToClient(ServerPlayer player, boolean openScreen) {
        PlayerStash stash = getOrCreate(player);
        ServerPlayNetworking.send(player, new WheelchairWarStashSyncPayload(
                GSON.toJson(stash.warehouse.toJson()),
                GSON.toJson(stash.backpack.toJson()),
                openScreen
        ));
    }

    public static void handleAction(ServerPlayer player, WheelchairWarStashActionPayload payload) {
        if (payload.action() == WheelchairWarStashActionPayload.ACTION_OPEN) {
            openStashScreen(player);
            return;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(player.level());
        if (game.isRunning()) {
            player.displayClientMessage(
                    Component.translatable("message.sre.wheelchair_war.stash_locked_in_game")
                            .withStyle(ChatFormatting.RED),
                    true);
            return;
        }
        PlayerStash stash = getOrCreate(player);
        boolean changed = false;
        if (payload.action() == WheelchairWarStashActionPayload.ACTION_TO_BACKPACK) {
            changed = stash.warehouse.moveItemTo(payload.entryId(), stash.backpack);
            if (!changed) {
                player.displayClientMessage(
                        Component.translatable("message.sre.wheelchair_war.backpack_full")
                                .withStyle(ChatFormatting.RED),
                        true);
            }
        } else if (payload.action() == WheelchairWarStashActionPayload.ACTION_TO_WAREHOUSE) {
            changed = stash.backpack.moveItemTo(payload.entryId(), stash.warehouse);
            if (!changed) {
                player.displayClientMessage(
                        Component.translatable("message.sre.wheelchair_war.warehouse_full")
                                .withStyle(ChatFormatting.RED),
                        true);
            }
        }
        if (changed) {
            queueSave(player.getUUID());
            syncToClient(player, false);
        }
    }

    /**
     * 开局将玩家战备背包的物品发放到局内物品栏，并清空战备背包。
     */
    public static void deployBackpackToGame(ServerPlayer player) {
        PlayerStash stash = getOrCreate(player);
        List<StashGridItem> brought = List.copyOf(stash.backpack.items());
        if (brought.isEmpty()) return;
        for (StashGridItem entry : brought) {
            ItemStack stack = WheelchairWarItemWeights.deserializeStack(entry, player.registryAccess());
            if (!stack.isEmpty() && !player.getInventory().add(stack)) {
                player.drop(stack, false);
            }
        }
        stash.backpack.clear();
        saveNow(player.server, player.getUUID(), true);
        syncToClient(player, false);
    }

    /**
     * 撤离或吃鸡结算时，将玩家局内物品栏中的物资回收至战备仓库（仓库满则溢入战备背包）。
     */
    public static int extractFromGame(ServerPlayer player) {
        PlayerStash stash = getOrCreate(player);
        int savedCount = 0;
        int droppedCount = 0;
        for (List<ItemStack> list : List.of(player.getInventory().items, player.getInventory().offhand)) {
            for (int i = 0; i < list.size(); i++) {
                ItemStack stack = list.get(i);
                if (stack.isEmpty() || stack.is(ModItems.WHEELCHAIR_LOCK)) {
                    continue;
                }
                String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
                String stackJson = WheelchairWarItemWeights.serializeStack(stack, player.registryAccess());
                int weight = WheelchairWarItemWeights.getWeight(stack);
                if (stash.warehouse.placeAuto(itemId, stack.getCount(), stackJson, weight) != null
                        || stash.backpack.placeAuto(itemId, stack.getCount(), stackJson, weight) != null) {
                    savedCount++;
                } else {
                    droppedCount++;
                }
                list.set(i, ItemStack.EMPTY);
            }
        }
        saveNow(player.server, player.getUUID(), true);
        syncToClient(player, false);
        player.displayClientMessage(
                Component.translatable("message.sre.wheelchair_war.extracted_summary", savedCount, droppedCount)
                        .withStyle(droppedCount > 0 ? ChatFormatting.YELLOW : ChatFormatting.GREEN),
                false);
        return savedCount;
    }
}
