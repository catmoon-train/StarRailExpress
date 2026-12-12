package net.exmo.sre.npc.runtime;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import io.wifi.starrailexpress.SRE;
import net.exmo.sre.npc.data.NpcConfigData;
import net.exmo.sre.npc.entity.SreNpcEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 大厅/常驻 NPC 持久化管理器：保存到 {@code <world>/sre_persistent_npcs.json}，并自动迁移旧版 {@code dummies.json}。
 */
public final class PersistentNpcManager {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type ENTRY_LIST_TYPE = new TypeToken<List<PersistentEntry>>() {}.getType();
    private static final Type LEGACY_LIST_TYPE = new TypeToken<List<LegacyDummyRecord>>() {}.getType();
    private static final Path LEGACY_DUMMIES_PATH = Paths.get("config", "starrailexpress", "dummies.json");
    private static final Path LEGACY_DUMMIES_MIGRATED = Paths.get("config", "starrailexpress", "dummies.json.migrated");

    public static final class PersistentEntry {
        public String id = "";
        public String dimension = "minecraft:overworld";
        public double x;
        public double y;
        public double z;
        public float yaw;
        public NpcConfigData config = new NpcConfigData();

        public void normalize() {
            if (id == null || id.isBlank()) {
                id = UUID.randomUUID().toString().substring(0, 8);
            } else {
                id = id.trim();
            }
            if (dimension == null || dimension.isBlank()) {
                dimension = "minecraft:overworld";
            }
            if (config == null) config = new NpcConfigData();
            config.id = id;
            config.persistentLobby = true;
            config.normalize();
        }
    }

    private static final class LegacyDummyRecord {
        String name;
        String skin;
        boolean invincible = true;
        String world = "minecraft:overworld";
        double x;
        double y;
        double z;
        float yaw;
        float pitch;
    }

    private static final Map<String, PersistentEntry> entries = new LinkedHashMap<>();
    private static final Map<String, SreNpcEntity> spawnedEntities = new LinkedHashMap<>();
    private static @Nullable Path storePath;

    private PersistentNpcManager() {
    }

    public static synchronized void load(MinecraftServer server) {
        entries.clear();
        despawnAllLive();
        if (server == null) return;

        storePath = server.getWorldPath(LevelResource.ROOT).resolve("sre_persistent_npcs.json");
        if (Files.isRegularFile(storePath)) {
            try {
                String json = Files.readString(storePath, StandardCharsets.UTF_8);
                List<PersistentEntry> loaded = GSON.fromJson(json, ENTRY_LIST_TYPE);
                if (loaded != null) {
                    for (PersistentEntry e : loaded) {
                        if (e == null) continue;
                        e.normalize();
                        entries.put(e.id, e);
                    }
                }
            } catch (Exception e) {
                SRE.LOGGER.error("[SRE-NPC] Failed to load sre_persistent_npcs.json", e);
            }
        }

        migrateLegacyDummiesIfNeeded();
        saveQuietly();
        syncLiveNpcs(server);
        SRE.LOGGER.info("[SRE-NPC] Loaded {} persistent lobby NPC(s)", entries.size());
    }

    public static synchronized void clearOnStop() {
        entries.clear();
        despawnAllLive();
        storePath = null;
    }

    private static void migrateLegacyDummiesIfNeeded() {
        if (!Files.isRegularFile(LEGACY_DUMMIES_PATH) || Files.exists(LEGACY_DUMMIES_MIGRATED)) {
            return;
        }
        try {
            String raw = Files.readString(LEGACY_DUMMIES_PATH, StandardCharsets.UTF_8);
            List<LegacyDummyRecord> oldList = GSON.fromJson(raw, LEGACY_LIST_TYPE);
            int migratedCount = 0;
            if (oldList != null) {
                for (LegacyDummyRecord d : oldList) {
                    if (d == null) continue;
                    PersistentEntry entry = new PersistentEntry();
                    entry.id = "legacy_" + sanitizeKey(d.name == null ? "dummy" : d.name) + "_" + migratedCount;
                    entry.dimension = (d.world == null || d.world.isBlank()) ? "minecraft:overworld" : d.world;
                    entry.x = d.x;
                    entry.y = d.y;
                    entry.z = d.z;
                    entry.yaw = d.yaw;
                    entry.config = new NpcConfigData();
                    entry.config.id = entry.id;
                    entry.config.name = (d.name == null || d.name.isBlank()) ? "Dummy" : d.name;
                    entry.config.skinSource = d.skin == null ? "" : d.skin;
                    entry.config.killable = !d.invincible;
                    entry.config.persistentLobby = true;
                    entry.normalize();
                    entries.put(entry.id, entry);
                    migratedCount++;
                }
            }
            Files.move(LEGACY_DUMMIES_PATH, LEGACY_DUMMIES_MIGRATED, StandardCopyOption.REPLACE_EXISTING);
            SRE.LOGGER.info("[SRE-NPC] Migrated {} legacy dummy entry(ies) from dummies.json", migratedCount);
        } catch (Exception e) {
            SRE.LOGGER.warn("[SRE-NPC] Failed to migrate legacy dummies.json: {}", e.getMessage());
        }
    }

    public static synchronized Collection<PersistentEntry> getAll() {
        return List.copyOf(entries.values());
    }

    public static synchronized @Nullable PersistentEntry get(String id) {
        return id == null ? null : entries.get(id);
    }

    public static synchronized @Nullable PersistentEntry findByIdOrName(String query) {
        if (query == null || query.isBlank()) return null;
        PersistentEntry exact = entries.get(query.trim());
        if (exact != null) return exact;
        String lower = query.trim().toLowerCase(Locale.ROOT);
        for (PersistentEntry e : entries.values()) {
            if (e.id.equalsIgnoreCase(lower) || e.config.name.toLowerCase(Locale.ROOT).equals(lower)) {
                return e;
            }
        }
        return null;
    }

    public static synchronized PersistentEntry createOrUpdate(MinecraftServer server, @Nullable String explicitId,
                                                              ResourceKey<Level> dim, Vec3 pos, float yaw,
                                                              NpcConfigData cfg) {
        String id = (explicitId != null && !explicitId.isBlank())
                ? explicitId.trim()
                : (cfg.id != null && !cfg.id.isBlank() ? cfg.id.trim() : "npc_" + UUID.randomUUID().toString().substring(0, 6));

        PersistentEntry entry = entries.getOrDefault(id, new PersistentEntry());
        entry.id = id;
        entry.dimension = dim.location().toString();
        entry.x = pos.x;
        entry.y = pos.y;
        entry.z = pos.z;
        entry.yaw = yaw;
        entry.config = cfg.copy();
        entry.normalize();
        entries.put(id, entry);
        saveQuietly();
        respawnSingle(server, entry);
        return entry;
    }

    public static synchronized boolean updateConfig(MinecraftServer server, String id, NpcConfigData cfg) {
        PersistentEntry entry = entries.get(id);
        if (entry == null) return false;
        entry.config = cfg.copy();
        entry.normalize();
        saveQuietly();
        SreNpcEntity live = spawnedEntities.get(id);
        if (live != null && !live.isRemoved()) {
            live.applyConfig(entry.config);
        } else {
            respawnSingle(server, entry);
        }
        return true;
    }

    public static synchronized boolean moveEntry(MinecraftServer server, String id, ResourceKey<Level> dim, Vec3 pos, float yaw) {
        PersistentEntry entry = entries.get(id);
        if (entry == null) return false;
        entry.dimension = dim.location().toString();
        entry.x = pos.x;
        entry.y = pos.y;
        entry.z = pos.z;
        entry.yaw = yaw;
        saveQuietly();
        respawnSingle(server, entry);
        return true;
    }

    public static synchronized boolean removeEntry(String idOrName) {
        PersistentEntry entry = findByIdOrName(idOrName);
        if (entry == null) return false;
        entries.remove(entry.id);
        SreNpcEntity live = spawnedEntities.remove(entry.id);
        if (live != null && !live.isRemoved()) {
            live.discard();
        }
        saveQuietly();
        return true;
    }

    public static synchronized @Nullable SreNpcEntity getLiveEntity(String id) {
        SreNpcEntity e = spawnedEntities.get(id);
        return (e != null && !e.isRemoved()) ? e : null;
    }

    public static synchronized void syncLiveNpcs(MinecraftServer server) {
        if (server == null) return;
        for (PersistentEntry entry : entries.values()) {
            SreNpcEntity live = spawnedEntities.get(entry.id);
            if (live == null || live.isRemoved()) {
                spawnIfLoaded(server, entry);
            }
        }
    }

    private static void respawnSingle(MinecraftServer server, PersistentEntry entry) {
        SreNpcEntity prev = spawnedEntities.remove(entry.id);
        if (prev != null && !prev.isRemoved()) {
            prev.discard();
        }
        spawnIfLoaded(server, entry);
    }

    private static void spawnIfLoaded(MinecraftServer server, PersistentEntry entry) {
        if (server == null) return;
        ResourceLocation dimRl = ResourceLocation.tryParse(entry.dimension);
        if (dimRl == null) return;
        ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, dimRl));
        if (level == null) return;
        int chunkX = ((int) Math.floor(entry.x)) >> 4;
        int chunkZ = ((int) Math.floor(entry.z)) >> 4;
        if (!level.hasChunk(chunkX, chunkZ)) {
            return;
        }
        SreNpcEntity npc = SreNpcEntity.TYPE.create(level);
        if (npc == null) return;
        npc.moveTo(entry.x, entry.y, entry.z, entry.yaw, 0.0f);
        npc.setYHeadRot(entry.yaw);
        npc.setSpawnAnchor(new Vec3(entry.x, entry.y, entry.z), entry.yaw);
        entry.config.id = entry.id;
        entry.config.persistentLobby = true;
        npc.applyConfig(entry.config);
        level.addFreshEntity(npc);
        spawnedEntities.put(entry.id, npc);
    }

    private static void despawnAllLive() {
        for (SreNpcEntity entity : new ArrayList<>(spawnedEntities.values())) {
            if (entity != null && !entity.isRemoved()) {
                entity.discard();
            }
        }
        spawnedEntities.clear();
    }

    private static void saveQuietly() {
        if (storePath == null) return;
        try {
            Files.createDirectories(storePath.getParent());
            Files.writeString(storePath, GSON.toJson(new ArrayList<>(entries.values())), StandardCharsets.UTF_8);
        } catch (Exception e) {
            SRE.LOGGER.error("[SRE-NPC] Failed to save sre_persistent_npcs.json", e);
        }
    }

    private static String sanitizeKey(String s) {
        String clean = s.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
        return clean.isEmpty() ? "npc" : clean;
    }
}
