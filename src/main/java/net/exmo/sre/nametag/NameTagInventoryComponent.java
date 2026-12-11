/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package net.exmo.sre.nametag;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.progression.ProgressionDataManager;
import net.exmo.sre.sync.MysqlPlayerDataStore;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class NameTagInventoryComponent implements RoleComponent {
    private static final Logger logger = LoggerFactory.getLogger(NameTagInventoryComponent.class);
    private static final Gson GSON = new GsonBuilder().create();
    private static final String DATABASE_SYNC_KEY = "nametags";
    private static final long DATABASE_SYNC_FLUSH_TIMEOUT_MS = 4000L;
    public static final String JUNIOR_NAME_TAG = "starrailexpress.tag.junior";
    public static final int JUNIOR_NAME_TAG_MAX_LEVEL = 30;

    public static final ComponentKey<NameTagInventoryComponent> KEY = ComponentRegistry.getOrCreate(
            SRE.id("nametag_inventory"), NameTagInventoryComponent.class);

    private final Player player;
    public ArrayList<String> nameTags = new ArrayList<>();
    public String CurrentNameTag = "";

    private boolean isNetworkSyncEnabled = false;
    private boolean databaseLoadPending = false;
    private boolean databaseSyncQueued = false;

    public NameTagInventoryComponent(Player player) {
        this.player = player;
    }

    /**
     * 初始化网络同步
     * 
     * @param host 服务器主机地址
     * @param port 服务器端口
     * @param key  认证密钥
     */
    public void initializeNetworkSync(String host, int port, String key) {
        this.isNetworkSyncEnabled = SREConfig.instance().itemSkinSyncServerEnabled
                && SREConfig.instance().mysqlPlayerSyncEnabled
                && MysqlPlayerDataStore.isAvailable();
        this.databaseLoadPending = false;
        this.databaseSyncQueued = false;
        if (this.isNetworkSyncEnabled) {
            logger.info("玩家 {} 的名片 MySQL 同步已启用", this.player.getName().getString());
        } else if (SREConfig.instance().itemSkinSyncServerEnabled) {
            logger.warn("玩家 {} 的名片 MySQL 同步未启用，数据库不可用或配置未完成。", this.player.getName().getString());
        }
    }

    /**
     * 禁用全局网络同步
     */
    public static void disableGlobalNetworkSync() {
        MysqlPlayerDataStore.shutdown();
    }

    /**
     * 禁用网络同步
     */
    public void disableNetworkSync() {
        this.isNetworkSyncEnabled = false;
        this.databaseLoadPending = false;
        this.databaseSyncQueued = false;
    }

    public void syncFromLinkedServer() {
        if (!SREConfig.instance().itemSkinSyncServerEnabled)
            return;
        if (!this.isNetworkSyncEnabled || !(this.player instanceof ServerPlayer serverPlayer)
                || serverPlayer.getServer() == null) {
            return;
        }

        this.databaseLoadPending = true;
        MysqlPlayerDataStore.loadBatchAsync(this.player.getUUID(), List.of(DATABASE_SYNC_KEY))
                .thenAccept(records -> {
                    MysqlPlayerDataStore.SyncRecord record = records.get(DATABASE_SYNC_KEY);
                    serverPlayer.getServer().execute(() -> {
                        this.databaseLoadPending = false;
                        if (record != null && record.payload() != null && !record.payload().isBlank()) {
                            @SuppressWarnings("unchecked")
                            Map<String, Object> nametagData = GSON.fromJson(record.payload(), Map.class);
                            if (nametagData != null) {
                                this.applyNetworkNametagData(nametagData);
                                logger.debug("玩家 {} 的名片数据已从 MySQL 拉取", this.player.getName().getString());
                            }
                        }
                        this.sync();
                        flushQueuedNetworkSync();
                    });
                })
                .exceptionally(throwable -> {
                    this.databaseLoadPending = false;
                    logger.error("从 MySQL 拉取玩家 {} 的名片数据时出错", this.player.getName().getString(), throwable);
                    this.isNetworkSyncEnabled = false;
                    // 出错不同步
                    return null;
                });
    }

    public MutableComponent generate() {
        ArrayList<MutableComponent> toAddNameTags = new ArrayList<>();
        if (getPlayer().isSpectator()) {
            toAddNameTags.add(Component.translatable("starrailexpress.tag.spectator"));
        }
        // ComponentUtils.formatList(toAddNameTags);
        String effectiveNameTag = getEffectiveNameTag();
        if (effectiveNameTag != null && !effectiveNameTag.isEmpty() && !effectiveNameTag.isBlank()) {
            toAddNameTags.add(Component.translatable(effectiveNameTag));
        }
        if (!toAddNameTags.isEmpty()) {
            return ComponentUtils.formatList(toAddNameTags, Component.literal(" "), (t) -> {
                return t;
            }).copy().append(" ");
        }
        return null;
    }

    @Override
    public boolean shouldSyncWith(ServerPlayer player) {
        return this.player == player;
    }

    @Override
    public void readFromNbt(CompoundTag compoundTag, HolderLookup.Provider provider) {
        nameTags.clear();
        nameTags.addAll(compoundTag.getList("nameTags", 8).stream().map(Tag::getAsString).toList());

        CurrentNameTag = compoundTag.getString("CurrentNameTag");
    }

    @Override
    public void writeToNbt(CompoundTag compoundTag, HolderLookup.Provider provider) {
        // 保存 nameTags 列表
        ListTag nameTagsList = new ListTag();
        for (String nameTag : nameTags) {
            nameTagsList.add(StringTag.valueOf(nameTag));
        }
        compoundTag.put("nameTags", nameTagsList);

        // 保存当前选中的名片
        compoundTag.putString("CurrentNameTag", CurrentNameTag);
    }

    @Override
    public Player getPlayer() {
        return player;
    }

    @Override
    public void init() {
        this.nameTags.clear();
        this.CurrentNameTag = "";
        this.sync();
    }

    @Override
    public void clear() {
        this.init();
    }

    /**
     * 同步到客户端
     */
    public void sync() {
        KEY.sync(this.player);
    }

    /** 把在线玩家当前佩戴的称号广播给所有客户端，供瞄准 HUD 按名字显示。 */
    public static void broadcastEquipped(net.minecraft.server.MinecraftServer server) {
        if (server == null || !SREConfig.instance().isItemSkinEnabled) return;
        Map<java.util.UUID, String> equipped = new HashMap<>();
        for (ServerPlayer online : server.getPlayerList().getPlayers()) {
            String tag = KEY.get(online).getEffectiveNameTag();
            if (tag != null && !tag.isBlank()) equipped.put(online.getUUID(), tag);
        }
        org.agmas.noellesroles.packet.NameTagSyncPayload payload =
                new org.agmas.noellesroles.packet.NameTagSyncPayload(equipped);
        for (ServerPlayer online : server.getPlayerList().getPlayers()) {
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(online, payload);
        }
    }

    /**
     * 添加名片
     */
    public void addNameTag(String nameTag) {
        if (!nameTags.contains(nameTag)) {
            nameTags.add(nameTag);
            this.sync();
            // 触发网络同步
            syncToNetwork();
        }
    }

    /**
     * 移除名片
     */
    public void removeNameTag(String nameTag) {
        if (nameTags.remove(nameTag)) {
            // 如果移除的是当前选中的名片，清空当前选中
            if (nameTag.equals(CurrentNameTag)) {
                CurrentNameTag = "";
            }
            this.sync();
            // 触发网络同步
            syncToNetwork();
        }
    }

    /**
     * 设置当前名片
     */
    public void setCurrentNameTag(String nameTag) {
        if (nameTags.contains(nameTag)) {
            CurrentNameTag = nameTag;
            this.sync();
            // 触发网络同步
            syncToNetwork();
        }
    }

    /**
     * 获取当前名片
     */
    public String getCurrentNameTag() {
        return CurrentNameTag;
    }

    /**
     * 实际佩戴的名片：未选择时，数据库启用且通行证等级低于 30 则默认佩戴小资历。
     */
    public String getEffectiveNameTag() {
        if (CurrentNameTag != null && !CurrentNameTag.isBlank()) {
            return CurrentNameTag;
        }
        if (shouldWearDefaultJuniorNameTag()) {
            return JUNIOR_NAME_TAG;
        }
        return "";
    }

    public boolean shouldWearDefaultJuniorNameTag() {
        if (!(this.player instanceof ServerPlayer serverPlayer)) {
            return false;
        }
        if (!SREConfig.instance().mysqlPlayerSyncEnabled || !MysqlPlayerDataStore.isAvailable()) {
            return false;
        }
        if (!ProgressionDataManager.isLoaded(serverPlayer.getUUID())) {
            return false;
        }
        return ProgressionDataManager.get(serverPlayer).level < JUNIOR_NAME_TAG_MAX_LEVEL;
    }

    /**
     * 将名片数据异步同步到 MySQL
     */
    public void syncToNetwork() {
        if (!this.isNetworkSyncEnabled) {
            return;
        }
        if (this.databaseLoadPending) {
            this.databaseSyncQueued = true;
            return;
        }

        MysqlPlayerDataStore.saveBatchAsync(
                this.player.getUUID(),
                Map.of(DATABASE_SYNC_KEY, GSON.toJson(buildNametagPayload())),
                System.currentTimeMillis())
                .whenComplete((success, throwable) -> {
                    if (throwable != null) {
                        logger.warn("异步同步玩家 {} 的名片数据到 MySQL 失败。", this.player.getName().getString(), throwable);
                        return;
                    }
                    if (!Boolean.TRUE.equals(success)) {
                        logger.warn("异步同步玩家 {} 的名片数据到 MySQL 未成功写入。", this.player.getName().getString());
                        queueReloadAfterDatabaseConflict();
                    }
                });
    }

    /**
     * 应用从网络获取的名片数据
     */
    private void applyNetworkNametagData(Map<String, Object> nametagData) {
        try {
            if (nametagData.containsKey("nameTags")) {
                Object nameTagsObj = nametagData.get("nameTags");
                if (nameTagsObj instanceof List) {
                    List<?> rawList = (List<?>) nameTagsObj;
                    List<String> newNameTags = new ArrayList<>();
                    for (Object item : rawList) {
                        if (item instanceof String) {
                            newNameTags.add((String) item);
                        }
                    }
                    this.nameTags.clear();
                    this.nameTags.addAll(newNameTags);
                }
            }

            if (nametagData.containsKey("currentNametag")) {
                Object currentNametag = nametagData.get("currentNametag");
                if (currentNametag instanceof String) {
                    this.CurrentNameTag = (String) currentNametag;
                }
            }

        } catch (Exception e) {
            logger.error("应用网络名片数据时出错", e);
        }
    }

    public boolean flushNetworkSyncBlocking() {
        if (!this.isNetworkSyncEnabled || this.databaseLoadPending) {
            return false;
        }
        boolean success = MysqlPlayerDataStore.saveBatchBlocking(
                this.player.getUUID(),
                Map.of(DATABASE_SYNC_KEY, GSON.toJson(buildNametagPayload())),
                System.currentTimeMillis(),
                DATABASE_SYNC_FLUSH_TIMEOUT_MS);
        if (!success) {
            queueReloadAfterDatabaseConflict();
        }
        return success;
    }

    public void flushNetworkSyncAsyncOnDisconnect() {
        if (!this.isNetworkSyncEnabled || this.databaseLoadPending) {
            return;
        }

        MysqlPlayerDataStore.saveBatchAsync(
                this.player.getUUID(),
                Map.of(DATABASE_SYNC_KEY, GSON.toJson(buildNametagPayload())),
                System.currentTimeMillis())
                .whenComplete((success, throwable) -> {
                    if (throwable != null) {
                        logger.warn("断线时异步同步玩家 {} 的名片数据到 MySQL 失败。", this.player.getName().getString(), throwable);
                        return;
                    }
                    if (!Boolean.TRUE.equals(success)) {
                        logger.warn("断线时异步同步玩家 {} 的名片数据到 MySQL 未成功写入。", this.player.getName().getString());
                        queueReloadAfterDatabaseConflict();
                    }
                });
    }

    private void flushQueuedNetworkSync() {
        if (!this.databaseSyncQueued || !this.isNetworkSyncEnabled || this.databaseLoadPending) {
            return;
        }
        this.databaseSyncQueued = false;
        syncToNetwork();
    }

    private void queueReloadAfterDatabaseConflict() {
        if (!this.isNetworkSyncEnabled || this.databaseLoadPending) {
            return;
        }
        this.databaseSyncQueued = true;
        syncFromLinkedServer();
    }

    /**
     * 检查网络同步是否已启用
     */
    public boolean isNetworkSyncEnabled() {
        return this.isNetworkSyncEnabled;
    }

    private Map<String, Object> buildNametagPayload() {
        Map<String, Object> nametagData = new HashMap<>();
        nametagData.put("nameTags", new ArrayList<>(this.nameTags));
        nametagData.put("currentNametag", this.CurrentNameTag);
        nametagData.put("version", System.currentTimeMillis());
        nametagData.put("timestamp", System.currentTimeMillis());
        return nametagData;
    }

    @Override
    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        String effectiveNameTag = getEffectiveNameTag();
        ListTag nameTagsList = new ListTag();
        if (JUNIOR_NAME_TAG.equals(effectiveNameTag) && !nameTags.contains(JUNIOR_NAME_TAG)) {
            nameTagsList.add(StringTag.valueOf(JUNIOR_NAME_TAG));
        }
        for (String nameTag : nameTags) {
            nameTagsList.add(StringTag.valueOf(nameTag));
        }
        tag.put("nameTags", nameTagsList);
        tag.putString("CurrentNameTag", effectiveNameTag == null ? "" : effectiveNameTag);
    }

    @Override
    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        readFromNbt(tag, registryLookup);
    }
}
