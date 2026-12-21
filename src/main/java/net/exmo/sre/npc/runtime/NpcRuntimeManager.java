package net.exmo.sre.npc.runtime;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.mapsystem.MapPackageManifest;
import net.exmo.sre.npc.data.NpcConfigData;
import net.exmo.sre.npc.entity.SreNpcEntity;
import net.exmo.sre.npc.patch.ChatterPatch;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 地图局内 NPC 生命周期管理器：开局/重置时从清单或方块生成，局末安全清理（不误删大厅常驻 NPC）。
 */
public final class NpcRuntimeManager {

    private static final Map<ResourceKey<Level>, Map<UUID, SreNpcEntity>> activeByLevel = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, List<MapPackageManifest.NpcSpawnEntry>> loadedManifestSpawns = new ConcurrentHashMap<>();
    private static int tickCounter = 0;

    private NpcRuntimeManager() {
    }

    public static void trackNpc(ServerLevel level, SreNpcEntity npc) {
        if (level == null || npc == null) return;
        activeByLevel.computeIfAbsent(level.dimension(), k -> new ConcurrentHashMap<>()).put(npc.getUUID(), npc);
    }

    public static void untrackNpc(ServerLevel level, SreNpcEntity npc) {
        if (level == null || npc == null) return;
        Map<UUID, SreNpcEntity> map = activeByLevel.get(level.dimension());
        if (map != null) {
            map.remove(npc.getUUID());
        }
    }

    public static Collection<SreNpcEntity> getNpcsInLevel(ServerLevel level) {
        if (level == null) return List.of();
        Map<UUID, SreNpcEntity> map = activeByLevel.get(level.dimension());
        if (map == null || map.isEmpty()) return List.of();
        List<SreNpcEntity> valid = new ArrayList<>();
        for (SreNpcEntity npc : map.values()) {
            if (npc != null && !npc.isRemoved()) {
                valid.add(npc);
            }
        }
        return Collections.unmodifiableList(valid);
    }

    public static void setManifestSpawns(ServerLevel level, List<MapPackageManifest.NpcSpawnEntry> entries) {
        if (level == null) return;
        if (entries == null || entries.isEmpty()) {
            loadedManifestSpawns.remove(level.dimension());
        } else {
            List<MapPackageManifest.NpcSpawnEntry> copy = new ArrayList<>(entries.size());
            for (MapPackageManifest.NpcSpawnEntry e : entries) {
                if (e != null) copy.add(e.copy());
            }
            loadedManifestSpawns.put(level.dimension(), copy);
        }
    }

    /** 生成点保存后同步已生成的地图 NPC，不能用整套 applyConfig 重置血量、巡逻和服务冷却。 */
    public static void syncSpawnPresentation(ServerLevel level, BlockPos pos, NpcConfigData source) {
        for (SreNpcEntity npc : getNpcsInLevel(level)) {
            if (npc.isPersistentLobby() || !pos.equals(npc.getBoundSpawnBlockPos())) continue;
            copyPresentation(source, npc.getConfig());
            npc.refreshAppearance();
            ChatterPatch.reset(npc);
        }
        List<MapPackageManifest.NpcSpawnEntry> entries = loadedManifestSpawns.get(level.dimension());
        if (entries == null) return;
        for (MapPackageManifest.NpcSpawnEntry entry : entries) {
            if (entry.config != null && pos.equals(BlockPos.containing(entry.x, entry.y, entry.z))) {
                copyPresentation(source, entry.config);
            }
        }
    }

    private static void copyPresentation(NpcConfigData source, NpcConfigData target) {
        target.name = source.name;
        target.subtitle = source.subtitle;
        target.nameColor = source.nameColor;
        target.showName = source.showName;
        target.showSubtitle = source.showSubtitle;
        target.modelType = source.modelType;
        target.armStyle = source.armStyle;
        target.skinSource = source.skinSource;
        target.scale = source.scale;
        target.chatter = source.chatter.copy();
        target.interactMode = source.interactMode;
        target.modeBeforeService = source.modeBeforeService;
        target.dialogueId = source.dialogueId;
        target.dialogueStyle = source.dialogueStyle;
    }

    public static void respawnMapNpcs(ServerLevel level) {
        if (level == null) return;
        clearMapNpcs(level);
        NpcTransactionEngine.clearAllUsageLedgers();

        List<MapPackageManifest.NpcSpawnEntry> entries = loadedManifestSpawns.get(level.dimension());
        if (entries == null || entries.isEmpty()) {
            AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
            entries = NpcMapScanner.scanWorldAreas(level, areas);
        }
        if (entries.isEmpty()) return;

        int spawned = 0;
        for (MapPackageManifest.NpcSpawnEntry entry : entries) {
            if (entry == null || entry.config == null) continue;
            SreNpcEntity npc = SreNpcEntity.TYPE.create(level);
            if (npc == null) continue;
            npc.moveTo(entry.x, entry.y, entry.z, entry.yaw, 0.0f);
            npc.setYHeadRot(entry.yaw);
            npc.setSpawnAnchor(new Vec3(entry.x, entry.y, entry.z), entry.yaw);
            NpcConfigData cfg = entry.config.copy();
            cfg.persistentLobby = false;
            npc.applyConfig(cfg);
            level.addFreshEntity(npc);
            spawned++;
        }
        SRE.LOGGER.info("[SRE-NPC] Spawned {} map NPC(s) in {}", spawned, level.dimension().location());
    }

    public static void clearMapNpcs(ServerLevel level) {
        if (level == null) return;
        List<SreNpcEntity> toRemove = new ArrayList<>();
        for (SreNpcEntity npc : getNpcsInLevel(level)) {
            if (!npc.isPersistentLobby()) {
                toRemove.add(npc);
            }
        }
        for (SreNpcEntity npc : toRemove) {
            if (!npc.isRemoved()) {
                npc.discard();
            }
        }
    }

    public static void onGameEnd(ServerLevel level) {
        clearMapNpcs(level);
        NpcDialogueSessionManager.clearAll();
        NpcTransactionEngine.clearAllUsageLedgers();
    }

    public static void tickServer(MinecraftServer server) {
        tickCounter++;
        if (tickCounter % 40 == 0) {
            PersistentNpcManager.syncLiveNpcs(server);
        }
    }

    public static void clearAll() {
        activeByLevel.clear();
        loadedManifestSpawns.clear();
        NpcDialogueSessionManager.clearAll();
        NpcTransactionEngine.clearAllUsageLedgers();
    }
}
