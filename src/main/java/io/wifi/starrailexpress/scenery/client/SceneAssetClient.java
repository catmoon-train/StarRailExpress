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

package io.wifi.starrailexpress.scenery.client;
import io.wifi.utils.SreI18n;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.netty.buffer.Unpooled;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.screen.map_dev.SceneManagerScreen;
import io.wifi.starrailexpress.network.TrafficRecorder;
import io.wifi.starrailexpress.scenery.SceneAsset;
import io.wifi.starrailexpress.scenery.SceneAssetCodec;
import io.wifi.starrailexpress.scenery.SceneGeometry;
import io.wifi.starrailexpress.scenery.SceneRegistryFingerprint;
import io.wifi.starrailexpress.scenery.network.SceneAssetNetwork;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.EmptyLevelChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.zip.CRC32;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

public final class SceneAssetClient {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final long DEFAULT_LIMIT = 2L * 1024L * 1024L * 1024L;
    private static final long DEFAULT_SINGLE_LIMIT = 512L * 1024L * 1024L;
    private static final Path ROOT = FabricLoader.getInstance().getGameDir().resolve("sre_scene_cache");
    private static final Path CACHE = ROOT.resolve("cache");
    private static final Path IMPORTS = ROOT.resolve("imports");
    private static final Path EXPORTS = ROOT.resolve("exports");
    private static final Path QUARANTINE = ROOT.resolve("quarantine");
    private static final Path INDEX_FILE = ROOT.resolve("index.json");
    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private static final Long2ObjectOpenHashMap<LevelChunk> CHUNKS = new Long2ObjectOpenHashMap<>();
    private static final LongOpenHashSet ACTIVE_SECTIONS = new LongOpenHashSet();
    private static long[] activeSectionSnapshot = it.unimi.dsi.fastutil.longs.LongArrays.EMPTY_ARRAY;
    private static final LongOpenHashSet NOTIFIED_CHUNKS = new LongOpenHashSet();
    private static final List<PreviewBlock> PREVIEW_BLOCKS = new ArrayList<>();
    private static final int MAX_PREVIEW_BLOCKS = 50_000;
    private static final int VIRTUAL_SECTION_X = 16_384;
    private static final int VIRTUAL_SECTION_Z = 16_384;
    private static final Vec3 BASE_VIRTUAL_BLOCK_OFFSET = new Vec3(SectionPos.sectionToBlockCoord(VIRTUAL_SECTION_X),
            0.0D,
            SectionPos.sectionToBlockCoord(VIRTUAL_SECTION_Z));
    private static Vec3 virtualBlockOffset = BASE_VIRTUAL_BLOCK_OFFSET;

    private static CacheIndex index = new CacheIndex();
    private static SceneAssetNetwork.ManifestS2C manifest;
    private static SceneAsset currentAsset;
    private static String currentHash = "";
    private static String downloadingHash = "";
    private static long downloadSize;
    private static int downloadGeneration;
    private static boolean remoteDownloading;
    private static SceneAssetNetwork.ManifestS2C pendingManifest;
    private static String lastCompatibilityErrorHash = "";
    private static String lastLegacyWarningHash = "";
    private static String lastEmbeddedCompatibilityWarningHash = "";
    private static String lastOverlapWarningHash = "";
    private static String lastStaleWarningMap = "";
    private static String failedDownloadHash = "";
    private static int failedDownloadAttempts;
    private static boolean previewEnabled;
    private static boolean previewPaused;
    private static float previewAlpha = 0.35F;
    private static float previewSpeed = 1.0F;
    private static double previewDistance;
    private static boolean sceneWasRunning;
    private static double sceneMotionStartTime;
    private static boolean continuousLoopAvailable = true;

    private SceneAssetClient() {
    }

    public static void initialize() {
        try {
            Files.createDirectories(CACHE);
            Files.createDirectories(IMPORTS);
            Files.createDirectories(EXPORTS);
            Files.createDirectories(QUARANTINE);
            loadIndex();
            enforceLimit();
        } catch (IOException e) {
            SRE.LOGGER.error("Unable to initialize scene asset cache", e);
        }
        ScenePreviewRenderer.register();
    }

    public static void handleManifest(SceneAssetNetwork.ManifestS2C next) {
        SceneAssetNetwork.ManifestS2C previous = manifest;
        if (previous != null && previous.transientAsset() && !previous.hash().equals(next.hash())) {
            try {
                Files.deleteIfExists(partPath(previous.hash()));
            } catch (IOException ignored) {
            }
        }
        manifest = next;
        if (!next.hash().equals(failedDownloadHash)) {
            resetDownloadFailures();
        }
        if (next.hash().isBlank()) {
            clearRuntime();
            return;
        }
        if (!SceneAssetCodec.isValidHash(next.hash()) || next.size() < 0L || next.size() > index.singleLimitBytes) {
            showError(SreI18n.tr("sre.auto.e2b19f2e2fc1"));
            clearRuntime();
            return;
        }
        RegistryAccess registryAccess = localRegistryAccess();
        if (!next.trustedFastPath() && registryAccess == null) {
            pendingManifest = next;
            return;
        }
        pendingManifest = null;
        if (!next.trustedFastPath()
                && !SceneRegistryFingerprint.isCompatible(next.registryFingerprint(), registryAccess)) {
            if (!next.hash().equals(lastCompatibilityErrorHash)) {
                lastCompatibilityErrorHash = next.hash();
                showError(SreI18n.tr("sre.auto.d6d4d3cf8856")
                        + SreI18n.tr("sre.auto.c5f1d899b099") + shortFingerprint(next.registryFingerprint())
                        + SreI18n.tr("sre.auto.3e3b77bd0ede") + shortFingerprint(SceneRegistryFingerprint.compute(registryAccess))
                        + SreI18n.tr("sre.auto.0013310014e0"));
            }
            clearRuntime();
            return;
        }
        lastCompatibilityErrorHash = "";

        Path cached = cachePath(next.hash());
        if (Files.isRegularFile(cached)) {
            boolean usable = next.trustedFastPath()
                    ? fileSize(cached) == next.size()
                    : verifyTransportFile(cached, next.hash(), next.size());
            if (usable) {
                touch(next.hash(), fileSize(cached));
                loadAssetAsync(cached, next.hash(), false, next.trustedFastPath());
                return;
            }
        }
        beginDownload(next);
    }

    public static void handleChunk(SceneAssetNetwork.ChunkS2C packet) {
        if (!packet.hash().equals(downloadingHash) || packet.totalSize() != downloadSize) {
            return;
        }
        CRC32 crc = new CRC32();
        crc.update(packet.data());
        if (crc.getValue() != packet.crc32()) {
            requestChunk(packet.offset());
            return;
        }
        Path part = partPath(packet.hash());
        try {
            long expectedOffset = Files.exists(part) ? Files.size(part) : 0L;
            if (packet.offset() != expectedOffset) {
                requestChunk(expectedOffset);
                return;
            }
            try (RandomAccessFile file = new RandomAccessFile(part.toFile(), "rw")) {
                file.seek(packet.offset());
                file.write(packet.data());
            }
            long nextOffset = packet.offset() + packet.data().length;
            if (nextOffset < packet.totalSize()) {
                requestChunk(nextOffset);
                return;
            }
            boolean trusted = manifest != null && manifest.hash().equals(packet.hash())
                    && manifest.trustedFastPath() && !manifest.transientAsset();
            if ((!trusted && !verifyTransportFile(part, packet.hash(), packet.totalSize()))
                    || (trusted && fileSize(part) != packet.totalSize())) {
                quarantine(part, packet.hash() + "-download");
                handleDownloadFailure(packet.hash(), SreI18n.tr("sre.auto.c9a950949b90"));
                return;
            }
            resetDownloadFailures();
            downloadingHash = "";
            downloadSize = 0L;
            if (manifest != null && manifest.transientAsset()) {
                loadAssetAsync(part, packet.hash(), true, false);
            } else {
                Path target = cachePath(packet.hash());
                atomicMove(part, target);
                Files.deleteIfExists(remotePartPath(packet.hash()));
                touch(packet.hash(), packet.totalSize());
                enforceLimit();
                loadAssetAsync(target, packet.hash(), false, trusted);
            }
        } catch (IOException e) {
            showError(SreI18n.tr("sre.auto.1faf6a410271") + e.getMessage());
            SRE.LOGGER.error("Unable to write scene asset download", e);
        }
    }

    public static void openEditor() {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null) {
            previewEnabled = true;
            if (currentAsset != null && PREVIEW_BLOCKS.isEmpty()) {
                rebuildPreviewBlocks(currentAsset.sourceArea());
            } else if (currentAsset != null) {
                ScenePreviewRenderer.rebuild(PREVIEW_BLOCKS,
                        SceneGeometry.expandedArea(currentAsset.sourceArea()));
            }
            client.player.connection.sendCommand("sre:scene manager");
        }
    }

    public static void closeEditor() {
        // The projection is a world tool, not a screen overlay. Keep it alive after
        // closing the editor; the explicit preview toggle controls its visibility.
    }

    public static void refreshPreview() {
        previewEnabled = true;
        if (currentAsset != null) {
            rebuildPreviewBlocks(currentAsset.sourceArea());
        }
    }

    public static void clearRuntime() {
        Minecraft client = Minecraft.getInstance();
        if (!client.isSameThread()) {
            client.execute(SceneAssetClient::clearRuntime);
            return;
        }
        downloadGeneration++;
        downloadingHash = "";
        downloadSize = 0L;
        remoteDownloading = false;
        pendingManifest = null;
        resetDownloadFailures();
        if (manifest != null && manifest.transientAsset() && SceneAssetCodec.isValidHash(manifest.hash())) {
            try {
                Files.deleteIfExists(partPath(manifest.hash()));
            } catch (IOException ignored) {
            }
        }
        clearChunks();
        previewEnabled = false;
        previewDistance = 0.0D;
    }

    private static void clearChunks() {
        Minecraft client = Minecraft.getInstance();
        if (client.level != null) {
            for (long packed : NOTIFIED_CHUNKS) {
                LevelChunk chunk = CHUNKS.get(packed);
                if (chunk != null) {
                    client.level.unload(chunk);
                    client.level.getChunkSource().getLightEngine().retainData(chunk.getPos(), false);
                }
            }
        }
        CHUNKS.clear();
        ACTIVE_SECTIONS.clear();
        activeSectionSnapshot = it.unimi.dsi.fastutil.longs.LongArrays.EMPTY_ARRAY;
        NOTIFIED_CHUNKS.clear();
        PREVIEW_BLOCKS.clear();
        ScenePreviewRenderer.release();
        currentAsset = null;
        currentHash = "";
        virtualBlockOffset = BASE_VIRTUAL_BLOCK_OFFSET;
        continuousLoopAvailable = true;
    }

    public static LevelChunk getRemoteChunk(int chunkX, int chunkZ) {
        // 普通世界的区块查询绝大多数不会命中远程场景，避免每次都查询 AutoConfig。
        LevelChunk candidate = CHUNKS.get(ChunkPos.asLong(chunkX, chunkZ));
        return candidate != null && isFormalSceneVisible() ? candidate : null;
    }

    public static boolean isActiveSection(int sectionX, int sectionY, int sectionZ) {
        return ACTIVE_SECTIONS.contains(SectionPos.asLong(sectionX, sectionY, sectionZ))
                && isFormalSceneVisible();
    }

    /**
     * 仅供渲染热点循环（每帧上千次）使用：只查活跃 section 集合，跳过配置与生命周期判定。
     *
     * <p>调用方必须先用 {@link #hasActiveAsset()} 做过一次整体判定，再把本方法当作
     * {@link #isActiveSection(int, int, int)} 的廉价版本使用——两者对同一帧内的判定结果一致。
     */
    public static boolean isActiveSectionFast(int sectionX, int sectionY, int sectionZ) {
        return ACTIVE_SECTIONS.contains(SectionPos.asLong(sectionX, sectionY, sectionZ));
    }

    public static long[] activeSections() {
        return activeSectionSnapshot.length > 0 && isFormalSceneVisible()
                ? activeSectionSnapshot : it.unimi.dsi.fastutil.longs.LongArrays.EMPTY_ARRAY;
    }

    public static boolean hasActiveAsset() {
        return currentAsset != null && !ACTIVE_SECTIONS.isEmpty() && isFormalSceneVisible();
    }

    public static void openSceneManager(List<String> sceneIds, String currentSceneId) {
        Minecraft.getInstance().setScreen(new SceneManagerScreen(sceneIds, currentSceneId));
    }

    public static boolean isMovingSceneEnabled() {
        return SREClientConfig.instance().enableMovingScenes;
    }

    public static void setMovingSceneEnabled(boolean enabled) {
        SREClientConfig.instance().enableMovingScenes = enabled;
        SREClientConfig.HANDLER.save();
        updateSceneLifecycle();
    }

    public static String currentHash() {
        return currentHash;
    }

    public static SceneAsset currentAsset() {
        return currentAsset;
    }

    public static SceneAssetNetwork.ManifestS2C manifest() {
        return manifest;
    }

    public static boolean isRemoteDownloading() {
        return remoteDownloading;
    }

    public static Vec3 renderOffset(float partialTick) {
        AreasWorldComponent areas = SREClient.areaComponent;
        if (areas == null || !isFormalSceneVisible()) {
            return Vec3.ZERO;
        }
        double scroll = 0.0D;
        if (SREClient.trainComponent != null) {
            scroll = (SREClient.trainComponent.getTime() + partialTick - sceneMotionStartTime)
                    * SREClient.getTrainSpeed() / 73.8D;
        }
        AreasWorldComponent.ScrollAxis renderAxis = !continuousLoopAvailable
                && areas.getSceneScroll() == AreasWorldComponent.ScrollAxis.Y
                        ? AreasWorldComponent.ScrollAxis.NONE
                        : areas.getSceneScroll();
        return SceneGeometry.renderOffset(
                areas.getSceneArea(),
                areas.getPlayArea(),
                renderAxis,
                areas.getSceneDisplayOffset(),
                scroll).subtract(virtualBlockOffset);
    }

    public static boolean isPreviewEnabled() {
        return previewEnabled;
    }

    public static void setPreviewEnabled(boolean enabled) {
        previewEnabled = enabled;
    }

    public static boolean isPreviewPaused() {
        return previewPaused;
    }

    public static void setPreviewPaused(boolean paused) {
        previewPaused = paused;
    }

    public static float getPreviewAlpha() {
        return previewAlpha;
    }

    public static void setPreviewAlpha(float alpha) {
        previewAlpha = Math.max(0.05F, Math.min(0.9F, alpha));
        if (currentAsset != null && !PREVIEW_BLOCKS.isEmpty()) {
            ScenePreviewRenderer.rebuild(PREVIEW_BLOCKS,
                    SceneGeometry.expandedArea(currentAsset.sourceArea()));
        }
    }

    public static float getPreviewSpeed() {
        return previewSpeed;
    }

    public static void setPreviewSpeed(float speed) {
        previewSpeed = Math.max(-8.0F, Math.min(8.0F, speed));
    }

    public static void tickPreview() {
        if (pendingManifest != null && localRegistryAccess() != null) {
            SceneAssetNetwork.ManifestS2C retry = pendingManifest;
            pendingManifest = null;
            handleManifest(retry);
        }
        if (previewEnabled && !previewPaused) {
            previewDistance += previewSpeed;
        }
        updateSceneLifecycle();
    }

    public static void adjustPreviewDistance(double delta) {
        previewDistance += delta;
    }

    public static double getPreviewDistance() {
        return previewDistance;
    }

    public static Vec3 previewRenderOffset() {
        AreasWorldComponent areas = SREClient.areaComponent;
        if (areas == null) {
            return Vec3.ZERO;
        }
        return SceneGeometry.renderOffset(
                areas.getSceneArea(),
                areas.getPlayArea(),
                areas.getSceneScroll(),
                areas.getSceneDisplayOffset(),
                previewDistance);
    }

    public static List<PreviewBlock> previewBlocks() {
        return List.copyOf(PREVIEW_BLOCKS);
    }

    public static CacheStatus cacheStatus() {
        long total = index.entries.values().stream().mapToLong(entry -> entry.size).sum();
        return new CacheStatus(index.entries.size(), total, index.limitBytes, downloadingHash, currentHash);
    }

    private static void beginDownload(SceneAssetNetwork.ManifestS2C next) {
        if (next == null) {
            return;
        }
        downloadingHash = next.hash();
        downloadSize = next.size();
        int generation = ++downloadGeneration;
        if (!next.transientAsset() && !next.remoteUrl().isBlank()) {
            beginRemoteDownload(next, generation);
            return;
        }
        beginServerDownload(next, generation);
    }

    private static void beginServerDownload(SceneAssetNetwork.ManifestS2C next, int generation) {
        if (!isCurrentDownload(next, generation)) {
            return;
        }
        remoteDownloading = false;
        Path part = partPath(next.hash());
        try {
            Files.createDirectories(part.getParent());
            long offset = Files.exists(part) ? Files.size(part) : 0L;
            if (offset > next.size()
                    || offset % io.wifi.starrailexpress.scenery.server.SceneAssetServer.CHUNK_BYTES != 0L) {
                Files.deleteIfExists(part);
                offset = 0L;
            }
            requestChunk(offset);
        } catch (IOException e) {
            showError(SreI18n.tr("sre.auto.823ccc7e4e90") + e.getMessage());
        }
    }

    private static void beginRemoteDownload(SceneAssetNetwork.ManifestS2C next, int generation) {
        remoteDownloading = true;
        CompletableFuture.runAsync(() -> {
            try {
                downloadRemote(next, generation);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }).whenComplete((ignored, error) -> Minecraft.getInstance().execute(() -> {
            if (!isCurrentDownload(next, generation)) {
                return;
            }
            remoteDownloading = false;
            if (error != null) {
                SRE.LOGGER.warn("Remote scene asset download failed for {}, falling back to game transport",
                        next.remoteUrl(), error);
                showFeedback(SreI18n.tr("sre.auto.d77cf26c7986"));
                beginServerDownload(next, generation);
                return;
            }
            finishRemoteDownload(next, generation);
        }));
    }

    private static void downloadRemote(SceneAssetNetwork.ManifestS2C next, int generation)
            throws IOException, InterruptedException {
        Path part = remotePartPath(next.hash());
        Files.createDirectories(part.getParent());
        long offset = Files.isRegularFile(part) ? Files.size(part) : 0L;
        if (offset > next.size()) {
            Files.deleteIfExists(part);
            offset = 0L;
        }
        if (offset == next.size()) {
            return;
        }
        if (!isCurrentDownload(next, generation)) {
            throw new IOException("scene download superseded");
        }

        HttpRequest.Builder requestBuilder = HttpRequest.newBuilder(URI.create(next.remoteUrl()))
                .timeout(Duration.ofMinutes(5))
                .header("Accept-Encoding", "identity")
                .GET();
        if (offset > 0L) {
            requestBuilder.header("Range", "bytes=" + offset + "-");
        }
        HttpResponse<InputStream> response = HTTP_CLIENT.send(
                requestBuilder.build(), HttpResponse.BodyHandlers.ofInputStream());
        int status = response.statusCode();
        boolean append = offset > 0L && status == 206;
        if (status == 416 && offset == next.size()) {
            response.body().close();
            return;
        }
        if (status != 200 && status != 206) {
            response.body().close();
            throw new IOException("HTTP " + status);
        }
        if (status == 200) {
            offset = 0L;
            append = false;
        }

        long written = offset;
        try (InputStream input = response.body();
                var output = Files.newOutputStream(part,
                        StandardOpenOption.CREATE,
                        StandardOpenOption.WRITE,
                        append ? StandardOpenOption.APPEND : StandardOpenOption.TRUNCATE_EXISTING)) {
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = input.read(buffer)) >= 0) {
                if (!isCurrentDownload(next, generation)) {
                    throw new IOException("scene download superseded");
                }
                written += read;
                if (written > next.size() || written > index.singleLimitBytes) {
                    throw new IOException("remote asset exceeds manifest size");
                }
                output.write(buffer, 0, read);
            }
        }
        // 本次响应真正读到的字节：续传时 written 从续传点开始累计，所以要减去起始 offset，
        // 否则会把磁盘上已有的部分重复算成流量。
        TrafficRecorder.httpClientStreamed("GET", next.remoteUrl(), 0L, written - offset);
        if (written != next.size()) {
            throw new IOException("remote asset ended at " + written + " of " + next.size() + " bytes");
        }
    }

    private static void finishRemoteDownload(SceneAssetNetwork.ManifestS2C next, int generation) {
        if (!isCurrentDownload(next, generation)) {
            return;
        }
        Path part = remotePartPath(next.hash());
        boolean usable = next.trustedFastPath()
                ? fileSize(part) == next.size()
                : verifyTransportFile(part, next.hash(), next.size());
        if (!usable) {
            quarantine(part, next.hash() + "-remote");
            showFeedback(SreI18n.tr("sre.auto.ac57957aba81"));
            beginServerDownload(next, generation);
            return;
        }
        try {
            Path target = cachePath(next.hash());
            atomicMove(part, target);
            downloadingHash = "";
            downloadSize = 0L;
            touch(next.hash(), next.size());
            enforceLimit();
            loadAssetAsync(target, next.hash(), false, next.trustedFastPath());
        } catch (IOException e) {
            showError(SreI18n.tr("sre.auto.62582c817065") + e.getMessage());
            beginServerDownload(next, generation);
        }
    }

    private static boolean isCurrentDownload(SceneAssetNetwork.ManifestS2C next, int generation) {
        return generation == downloadGeneration
                && manifest != null
                && manifest.hash().equals(next.hash())
                && downloadingHash.equals(next.hash());
    }

    private static void requestChunk(long offset) {
        if (!downloadingHash.isBlank()) {
            ClientPlayNetworking.send(new SceneAssetNetwork.RequestChunkC2S(downloadingHash, offset));
        }
    }

    private static void loadAssetAsync(Path path, String hash, boolean deleteAfterRead, boolean trustedFastPath) {
        CompletableFuture.supplyAsync(() -> {
            try {
                byte[] bytes = Files.readAllBytes(path);
                if (!trustedFastPath && !SceneAssetCodec.sha256(bytes).equals(hash)) {
                    throw new IOException("hash mismatch");
                }
                SceneAsset asset = SceneAssetCodec.decode(bytes);
                if (!trustedFastPath
                        && !asset.minecraftVersion().equals(SharedConstants.getCurrentVersion().getName())) {
                    SRE.LOGGER.warn("Loading scene asset {} from Minecraft version {} on {}",
                            hash, asset.minecraftVersion(), SharedConstants.getCurrentVersion().getName());
                }
                return asset;
            } catch (IOException e) {
                throw new RuntimeException(e);
            } finally {
                if (deleteAfterRead) {
                    try {
                        Files.deleteIfExists(path);
                    } catch (IOException ignored) {
                    }
                }
            }
        }).whenComplete((asset, error) -> Minecraft.getInstance().execute(() -> {
            if (error != null) {
                if (!deleteAfterRead) {
                    quarantine(path, hash + "-invalid");
                }
                showError(SreI18n.tr("sre.auto.c18cc3d5946f") + rootMessage(error));
                return;
            }
            install(asset, hash);
        }));
    }

    private static void install(SceneAsset asset, String hash) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || manifest == null || !manifest.hash().equals(hash)) {
            return;
        }
        boolean keepPreview = previewEnabled;
        clearChunks();
        if (!isScenePlacementSafe()) {
            currentAsset = asset;
            currentHash = hash;
            previewEnabled = keepPreview;
            if (!hash.equals(lastOverlapWarningHash)) {
                lastOverlapWarningHash = hash;
                showError(SreI18n.tr("sre.auto.a390b4e76caa")
                        + SreI18n.tr("sre.auto.99ad96fbba3b"));
            }
            ClientPlayNetworking.send(new SceneAssetNetwork.ReadyC2S(hash));
            return;
        }

        Map<Long, List<VirtualSection>> byChunk = new HashMap<>();
        SceneGeometry.SectionBounds sourceBounds = SceneGeometry.sectionBounds(asset.sourceArea());
        int periodSections = switch (SREClient.areaComponent.getSceneScroll()) {
            case X -> sourceBounds.maxX() - sourceBounds.minX() + 1;
            case Y -> sourceBounds.maxY() - sourceBounds.minY() + 1;
            case Z -> sourceBounds.maxZ() - sourceBounds.minZ() + 1;
            case NONE -> 0;
        };
        boolean yLoopFits = SREClient.areaComponent.getSceneScroll() != AreasWorldComponent.ScrollAxis.Y
                || periodSections * 2 <= client.level.getSectionsCount();
        continuousLoopAvailable = yLoopFits;
        int virtualSectionYOffset = SREClient.areaComponent.getSceneScroll() == AreasWorldComponent.ScrollAxis.Y
                ? client.level.getMinSection() + (yLoopFits ? periodSections : 0) - sourceBounds.minY()
                : 0;
        virtualBlockOffset = BASE_VIRTUAL_BLOCK_OFFSET.add(
                0.0D, SectionPos.sectionToBlockCoord(virtualSectionYOffset), 0.0D);
        int[] copies = periodSections > 0 && yLoopFits ? new int[] { -1, 0 } : new int[] { 0 };
        if (!yLoopFits) {
            showFeedback(SreI18n.tr("sre.auto.50177f30d2aa"));
        }
        for (SceneAsset.SectionData section : asset.sections()) {
            for (int copy : copies) {
                int sectionX = section.sectionX() + VIRTUAL_SECTION_X;
                int sectionY = section.sectionY() + virtualSectionYOffset;
                int sectionZ = section.sectionZ() + VIRTUAL_SECTION_Z;
                switch (SREClient.areaComponent.getSceneScroll()) {
                    case X -> sectionX += copy * periodSections;
                    case Y -> sectionY += copy * periodSections;
                    case Z -> sectionZ += copy * periodSections;
                    case NONE -> {
                    }
                }
                int indexInLevel = client.level.getSectionIndexFromSectionY(sectionY);
                if (indexInLevel < 0 || indexInLevel >= client.level.getSectionsCount()) {
                    continue;
                }
                ACTIVE_SECTIONS.add(SectionPos.asLong(sectionX, sectionY, sectionZ));
                byChunk.computeIfAbsent(ChunkPos.asLong(sectionX, sectionZ), key -> new ArrayList<>())
                        .add(new VirtualSection(section, sectionX, sectionY, sectionZ));
            }
        }
        activeSectionSnapshot = ACTIVE_SECTIONS.toLongArray();

        var biomeRegistry = client.level.registryAccess().registryOrThrow(Registries.BIOME);
        var lightEngine = client.level.getChunkSource().getLightEngine();
        int replacedSections = 0;
        for (Map.Entry<Long, List<VirtualSection>> entry : byChunk.entrySet()) {
            ChunkPos pos = new ChunkPos(entry.getKey());
            LevelChunk existing = client.level.getChunkSource()
                    .getChunk(pos.x, pos.z, ChunkStatus.FULL, false);
            boolean vanillaLoaded = existing != null
                    && !(existing instanceof EmptyLevelChunk)
                    && existing.getPos().equals(pos);

            LevelChunk chunk = new LevelChunk(client.level, pos);
            for (VirtualSection virtual : entry.getValue()) {
                SceneAsset.SectionData sectionData = virtual.data();
                int indexInChunk = client.level.getSectionIndexFromSectionY(virtual.sectionY());
                if (indexInChunk < 0 || indexInChunk >= chunk.getSections().length) {
                    continue;
                }
                LevelChunkSection section = new LevelChunkSection(biomeRegistry);
                FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.wrappedBuffer(sectionData.sectionPayload()));
                try {
                    section.read(buffer);
                } catch (IllegalArgumentException e) {
                    String message = e.getMessage();
                    if (message == null || !message.contains("No value with id")) {
                        throw e;
                    }
                    replacedSections++;
                    section = new LevelChunkSection(biomeRegistry);
                } finally {
                    buffer.release();
                }
                chunk.getSections()[indexInChunk] = section;
                SectionPos sectionPos = SectionPos.of(
                        virtual.sectionX(), virtual.sectionY(), virtual.sectionZ());
                if (sectionData.skyLight().length > 0) {
                    lightEngine.queueSectionData(LightLayer.SKY, sectionPos, new DataLayer(sectionData.skyLight()));
                }
                if (sectionData.blockLight().length > 0) {
                    lightEngine.queueSectionData(LightLayer.BLOCK, sectionPos,
                            new DataLayer(sectionData.blockLight()));
                }
                lightEngine.updateSectionStatus(sectionPos, section.hasOnlyAir());
            }
            chunk.setLoaded(true);
            CHUNKS.put(entry.getKey(), chunk);
            if (!vanillaLoaded) {
                lightEngine.retainData(pos, true);
                lightEngine.setLightEnabled(pos, true);
                if (isFormalSceneVisible()) {
                    client.level.onChunkLoaded(pos);
                    NOTIFIED_CHUNKS.add(entry.getKey());
                }
            }
        }
        if (replacedSections > 0) {
            SRE.LOGGER.warn("Replaced {} scene section(s) with air because local block registry is missing ids (asset {})",
                    replacedSections, hash.substring(0, Math.min(12, hash.length())));
        }
        lightEngine.runLightUpdates();
        currentAsset = asset;
        currentHash = hash;
        SRE.LOGGER.info(
                "Installed scene asset {} with {} source sections, {} virtual sections and {} virtual chunks (running={})",
                hash.substring(0, Math.min(12, hash.length())),
                asset.sections().size(),
                ACTIVE_SECTIONS.size(),
                CHUNKS.size(),
                sceneWasRunning);
        if (!SceneRegistryFingerprint.isCompatible(asset.registryFingerprint(), localRegistryAccess())
                && !hash.equals(lastEmbeddedCompatibilityWarningHash)) {
            lastEmbeddedCompatibilityWarningHash = hash;
            showFeedback(SreI18n.tr("sre.auto.ca2fddaa1a7c"));
        }
        if (SceneRegistryFingerprint.isLegacy(asset.registryFingerprint())
                && !hash.equals(lastLegacyWarningHash)) {
            lastLegacyWarningHash = hash;
            showFeedback(SreI18n.tr("sre.auto.3629fdc0a113"));
        }
        previewEnabled = keepPreview;
        rebuildPreviewBlocks(asset.sourceArea());
        if (manifest == null || !manifest.transientAsset()) {
            touch(hash, fileSize(cachePath(hash)));
        }
        ClientPlayNetworking.send(new SceneAssetNetwork.ReadyC2S(hash));
        if (!manifest.stale()) {
            lastStaleWarningMap = "";
        } else if (!manifest.transientAsset()
                && !manifest.mapName().equals(lastStaleWarningMap)) {
            lastStaleWarningMap = manifest.mapName();
            showFeedback(SreI18n.tr("sre.auto.21489c80d440"));
        }
    }

    private static void rebuildPreviewBlocks(AABB sourceArea) {
        PREVIEW_BLOCKS.clear();
        AABB expanded = SceneGeometry.expandedArea(sourceArea);
        int minX = (int) Math.floor(expanded.minX);
        int minY = (int) Math.floor(expanded.minY);
        int minZ = (int) Math.floor(expanded.minZ);
        int maxX = (int) Math.ceil(expanded.maxX);
        int maxY = (int) Math.ceil(expanded.maxY);
        int maxZ = (int) Math.ceil(expanded.maxZ);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int x = minX; x < maxX && PREVIEW_BLOCKS.size() < MAX_PREVIEW_BLOCKS; x++) {
            for (int z = minZ; z < maxZ && PREVIEW_BLOCKS.size() < MAX_PREVIEW_BLOCKS; z++) {
                LevelChunk chunk = CHUNKS.get(ChunkPos.asLong(
                        SectionPos.blockToSectionCoord(x) + VIRTUAL_SECTION_X,
                        SectionPos.blockToSectionCoord(z) + VIRTUAL_SECTION_Z));
                if (chunk == null) {
                    continue;
                }
                for (int y = minY; y < maxY && PREVIEW_BLOCKS.size() < MAX_PREVIEW_BLOCKS; y++) {
                    cursor.set(
                            x + (int) virtualBlockOffset.x,
                            y + (int) virtualBlockOffset.y,
                            z + (int) virtualBlockOffset.z);
                    var state = chunk.getBlockState(cursor);
                    if (!state.isAir()) {
                        PREVIEW_BLOCKS.add(new PreviewBlock(new BlockPos(x, y, z), state));
                    }
                }
            }
        }
        ScenePreviewRenderer.rebuild(PREVIEW_BLOCKS, expanded);
    }

    public record PreviewBlock(BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
    }

    private record VirtualSection(SceneAsset.SectionData data, int sectionX, int sectionY, int sectionZ) {
    }

    public static LiteralArgumentBuilder<FabricClientCommandSource> sceneSubcommand() {
        return literal("scene")
                .then(literal("enable").executes(context -> {
                    setMovingSceneEnabled(true);
                    context.getSource().sendFeedback(Component.literal(SreI18n.tr("sre.auto.79f981ea0e9b")));
                    return 1;
                }))
                .then(literal("disable").executes(context -> {
                    setMovingSceneEnabled(false);
                    context.getSource().sendFeedback(Component.literal(SreI18n.tr("sre.auto.e8355ae7ac65")));
                    return 1;
                }))
                .then(literal("cache")
                        .then(literal("status").executes(context -> {
                            CacheStatus status = cacheStatus();
                            context.getSource().sendFeedback(Component.literal(String.format(
                                    SreI18n.tr("sre.auto.a280f7336e90"),
                                    status.entries(),
                                    status.bytes() / 1048576.0D,
                                    status.limitBytes() / 1048576.0D,
                                    shortHash(status.currentHash()),
                                    shortHash(status.downloadingHash()))));
                            return 1;
                        }))
                        .then(literal("list").executes(context -> {
                            index.entries.entrySet().stream()
                                    .sorted(Comparator.comparingLong(
                                            entry -> -entry.getValue().lastAccess))
                                    .limit(20)
                                    .forEach(entry -> context.getSource()
                                            .sendFeedback(Component.literal(
                                                    shortHash(entry.getKey()) + " "
                                                            + String.format("%.1f MiB",
                                                                    entry.getValue().size / 1048576.0D)
                                                            + (entry.getValue().pinned ? SreI18n.tr("sre.auto.f8627805e111")
                                                                    : ""))));
                            return 1;
                        }))
                        .then(literal("verify")
                                .then(argument("asset", StringArgumentType.word()).executes(context -> {
                                    String hash = resolveHash(
                                            StringArgumentType.getString(context, "asset"));
                                    boolean valid = SceneAssetCodec.isValidHash(hash)
                                            && verifyFile(cachePath(hash), hash);
                                    context.getSource().sendFeedback(
                                            Component.literal(valid ? SreI18n.tr("sre.auto.f8c82f7c4286") : SreI18n.tr("sre.auto.4df907e629da")));
                                    return valid ? 1 : 0;
                                })))
                        .then(literal("save-current")
                                .executes(context -> exportAsset(currentHash, currentHash + ".sresc",
                                        context.getSource()))
                                .then(argument("name", StringArgumentType.word())
                                        .executes(context -> exportAsset(currentHash,
                                                StringArgumentType.getString(context, "name")
                                                        + ".sresc",
                                                context.getSource()))))
                        .then(literal("import")
                                .then(argument("filename", StringArgumentType.word())
                                        .executes(context -> importAsset(
                                                StringArgumentType.getString(context, "filename"),
                                                context.getSource()))))
                        .then(literal("export")
                                .then(argument("asset", StringArgumentType.word())
                                        .then(argument("filename", StringArgumentType.word())
                                                .executes(context -> exportAsset(
                                                        resolveHash(StringArgumentType
                                                                .getString(context, "asset")),
                                                        StringArgumentType.getString(context,
                                                                "filename"),
                                                        context.getSource())))))
                        .then(literal("pin")
                                .then(argument("asset", StringArgumentType.word())
                                        .executes(context -> setPinned(
                                                resolveHash(
                                                        StringArgumentType.getString(context, "asset")),
                                                true, context.getSource()))))
                        .then(literal("unpin")
                                .then(argument("asset", StringArgumentType.word())
                                        .executes(context -> setPinned(
                                                resolveHash(
                                                        StringArgumentType.getString(context, "asset")),
                                                false, context.getSource()))))
                        .then(literal("delete")
                                .then(argument("asset", StringArgumentType.word())
                                        .executes(context -> deleteAsset(
                                                resolveHash(
                                                        StringArgumentType.getString(context, "asset")),
                                                context.getSource()))))
                        .then(literal("clear").executes(context -> clearCache(context.getSource())))
                        .then(literal("limit")
                                .then(argument("mib", IntegerArgumentType.integer(64, 65536))
                                        .executes(context -> {
                                            index.limitBytes = IntegerArgumentType.getInteger(context,
                                                    "mib")
                                                    * 1024L * 1024L;
                                            saveIndex();
                                            enforceLimit();
                                            context.getSource()
                                                    .sendFeedback(Component.literal(SreI18n.tr("sre.auto.55af28214a3a")));
                                            return 1;
                                        }))));
    }

    private static int importAsset(String filename,
            net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource source) {
        Path path = safeChild(IMPORTS, filename);
        if (path == null || !Files.isRegularFile(path)) {
            source.sendError(Component.literal(SreI18n.tr("sre.auto.ac26e927cf19")));
            return 0;
        }
        try {
            byte[] bytes = Files.readAllBytes(path);
            SceneAsset asset = SceneAssetCodec.decode(bytes);
            if (!SceneRegistryFingerprint.isCompatible(asset.registryFingerprint(), localRegistryAccess())) {
                source.sendError(Component.literal(SreI18n.tr("sre.auto.0e629887c7aa")));
                return 0;
            }
            String hash = SceneAssetCodec.sha256(bytes);
            Files.copy(path, cachePath(hash), StandardCopyOption.REPLACE_EXISTING);
            touch(hash, bytes.length);
            enforceLimit();
            source.sendFeedback(Component.literal(SreI18n.tr("sre.auto.5a5b3fab1455") + hash));
            return 1;
        } catch (IOException e) {
            source.sendError(Component.literal(SreI18n.tr("sre.auto.45332d135f83") + e.getMessage()));
            return 0;
        }
    }

    private static int exportAsset(String hash, String filename,
            net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource source) {
        Path target = safeChild(EXPORTS, filename.endsWith(".sresc") ? filename : filename + ".sresc");
        if (!SceneAssetCodec.isValidHash(hash) || target == null || !Files.isRegularFile(cachePath(hash))) {
            source.sendError(Component.literal(SreI18n.tr("sre.auto.7b23f35b46d8")));
            return 0;
        }
        try {
            Files.copy(cachePath(hash), target, StandardCopyOption.REPLACE_EXISTING);
            source.sendFeedback(Component.literal(SreI18n.tr("sre.auto.74016b810204") + target));
            return 1;
        } catch (IOException e) {
            source.sendError(Component.literal(SreI18n.tr("sre.auto.2e0d8c60da96") + e.getMessage()));
            return 0;
        }
    }

    private static int setPinned(String hash, boolean pinned,
            net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource source) {
        CacheEntry entry = index.entries.get(hash);
        if (entry == null) {
            source.sendError(Component.literal(SreI18n.tr("sre.auto.e86f46c6943b")));
            return 0;
        }
        entry.pinned = pinned;
        saveIndex();
        source.sendFeedback(Component.literal(pinned ? SreI18n.tr("sre.auto.0e318d029c80") : SreI18n.tr("sre.auto.74f4e604ed13")));
        return 1;
    }

    private static int deleteAsset(String hash,
            net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource source) {
        if (hash.equals(currentHash)) {
            source.sendError(Component.literal(SreI18n.tr("sre.auto.4b309e980cbe")));
            return 0;
        }
        try {
            Files.deleteIfExists(cachePath(hash));
            Files.deleteIfExists(partPath(hash));
            Files.deleteIfExists(remotePartPath(hash));
            index.entries.remove(hash);
            saveIndex();
            source.sendFeedback(Component.literal(SreI18n.tr("sre.auto.a8c6499e29ee")));
            return 1;
        } catch (IOException e) {
            source.sendError(Component.literal(SreI18n.tr("sre.auto.ad23f0721d55") + e.getMessage()));
            return 0;
        }
    }

    private static int clearCache(net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource source) {
        List<String> hashes = new ArrayList<>(index.entries.keySet());
        int removed = 0;
        for (String hash : hashes) {
            CacheEntry entry = index.entries.get(hash);
            if (hash.equals(currentHash) || entry == null || entry.pinned) {
                continue;
            }
            try {
                if (Files.deleteIfExists(cachePath(hash))) {
                    removed++;
                }
                Files.deleteIfExists(partPath(hash));
                Files.deleteIfExists(remotePartPath(hash));
                index.entries.remove(hash);
            } catch (IOException ignored) {
            }
        }
        saveIndex();
        source.sendFeedback(Component.literal(SreI18n.tr("sre.auto.c07e7bfda16b") + removed + SreI18n.tr("sre.auto.5c9f7f11d2f3")));
        return removed;
    }

    private static void loadIndex() throws IOException {
        if (Files.isRegularFile(INDEX_FILE)) {
            CacheIndex loaded = GSON.fromJson(Files.readString(INDEX_FILE), CacheIndex.class);
            if (loaded != null) {
                index = loaded;
            }
        }
        if (index.entries == null) {
            index.entries = new HashMap<>();
        }
        if (index.limitBytes <= 0L) {
            index.limitBytes = DEFAULT_LIMIT;
        }
        if (index.singleLimitBytes <= 0L) {
            index.singleLimitBytes = DEFAULT_SINGLE_LIMIT;
        }
    }

    private static void saveIndex() {
        try {
            Files.createDirectories(ROOT);
            Path temp = INDEX_FILE.resolveSibling(INDEX_FILE.getFileName() + ".tmp");
            Files.writeString(temp, GSON.toJson(index));
            atomicMove(temp, INDEX_FILE);
        } catch (IOException e) {
            SRE.LOGGER.warn("Unable to save scene cache index", e);
        }
    }

    private static void touch(String hash, long size) {
        CacheEntry entry = index.entries.computeIfAbsent(hash, key -> new CacheEntry());
        entry.size = size;
        entry.lastAccess = System.currentTimeMillis();
        saveIndex();
    }

    private static void enforceLimit() {
        long total = index.entries.values().stream().mapToLong(entry -> entry.size).sum();
        if (total <= index.limitBytes) {
            return;
        }
        List<Map.Entry<String, CacheEntry>> candidates = index.entries.entrySet().stream()
                .filter(entry -> !entry.getValue().pinned && !entry.getKey().equals(currentHash))
                .sorted(Comparator.comparingLong(entry -> entry.getValue().lastAccess))
                .toList();
        for (Map.Entry<String, CacheEntry> entry : candidates) {
            if (total <= index.limitBytes) {
                break;
            }
            try {
                Files.deleteIfExists(cachePath(entry.getKey()));
                total -= entry.getValue().size;
                index.entries.remove(entry.getKey());
            } catch (IOException ignored) {
            }
        }
        saveIndex();
    }

    private static boolean verifyFile(Path path, String hash) {
        try {
            if (!Files.isRegularFile(path) || Files.size(path) > index.singleLimitBytes) {
                return false;
            }
            byte[] bytes = Files.readAllBytes(path);
            if (!SceneAssetCodec.sha256(bytes).equals(hash)) {
                return false;
            }
            SceneAsset asset = SceneAssetCodec.decode(bytes);
            return asset.minecraftVersion().equals(SharedConstants.getCurrentVersion().getName())
                    && SceneRegistryFingerprint.isCompatible(
                            asset.registryFingerprint(), localRegistryAccess());
        } catch (IOException e) {
            quarantine(path, hash + "-corrupt");
            return false;
        }
    }

    private static boolean verifyTransportFile(Path path, String hash, long expectedSize) {
        try {
            if (!Files.isRegularFile(path)
                    || Files.size(path) != expectedSize
                    || expectedSize < 0L
                    || expectedSize > index.singleLimitBytes) {
                return false;
            }
            return SceneAssetCodec.sha256(Files.readAllBytes(path)).equals(hash);
        } catch (IOException e) {
            SRE.LOGGER.warn("Unable to verify scene asset transport file {}", path, e);
            return false;
        }
    }

    private static void handleDownloadFailure(String hash, String reason) {
        if (!hash.equals(failedDownloadHash)) {
            failedDownloadHash = hash;
            failedDownloadAttempts = 0;
        }
        failedDownloadAttempts++;
        if (failedDownloadAttempts <= 2 && manifest != null && manifest.hash().equals(hash)) {
            showError(reason + SreI18n.tr("sre.auto.8f07560d905a") + failedDownloadAttempts + "/2）");
            beginDownload(manifest);
            return;
        }
        downloadingHash = "";
        downloadSize = 0L;
        showError(reason + SreI18n.tr("sre.auto.c550b6cc4c03"));
    }

    private static void resetDownloadFailures() {
        failedDownloadHash = "";
        failedDownloadAttempts = 0;
    }

    private static RegistryAccess localRegistryAccess() {
        Minecraft client = Minecraft.getInstance();
        if (client.level != null) {
            return client.level.registryAccess();
        }
        if (client.getConnection() != null) {
            return client.getConnection().registryAccess();
        }
        return null;
    }

    private static boolean isScenePlacementSafe() {
        AreasWorldComponent areas = SREClient.areaComponent;
        return areas != null && areas.isSceneAreaConfigured();
    }

    private static boolean isFormalSceneVisible() {
        return sceneWasRunning && isScenePlacementSafe() && isMovingSceneEnabled();
    }

    private static void updateSceneLifecycle() {
        boolean running = isMovingSceneEnabled()
                && SREClient.gameComponent != null
                && SREClient.gameComponent.isRunning();
        boolean changed = running != sceneWasRunning;
        if (running && !sceneWasRunning) {
            sceneMotionStartTime = SREClient.trainComponent == null
                    ? 0.0D
                    : SREClient.trainComponent.getTime();
        } else if (!running) {
            sceneMotionStartTime = 0.0D;
        }
        sceneWasRunning = running;
        if (changed) {
            Minecraft client = Minecraft.getInstance();
            if (running) {
                refreshSceneChunkMeshes();
            } else {
                unregisterSceneChunkMeshes();
                if (client.levelRenderer != null) {
                    client.levelRenderer.allChanged();
                }
            }
        }
    }

    private static void refreshSceneChunkMeshes() {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) {
            return;
        }
        var lightEngine = client.level.getChunkSource().getLightEngine();
        for (long packed : CHUNKS.keySet()) {
            ChunkPos pos = new ChunkPos(packed);
            LevelChunk chunk = CHUNKS.get(packed);
            if (chunk == null) {
                continue;
            }
            if (NOTIFIED_CHUNKS.remove(packed)) {
                client.level.unload(chunk);
            }
            lightEngine.retainData(pos, true);
            lightEngine.setLightEnabled(pos, true);
            client.level.onChunkLoaded(pos);
            NOTIFIED_CHUNKS.add(packed);
        }
        lightEngine.runLightUpdates();
        SRE.LOGGER.info("Registered {} virtual scene chunks for rendering", NOTIFIED_CHUNKS.size());
    }

    private static void unregisterSceneChunkMeshes() {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) {
            NOTIFIED_CHUNKS.clear();
            return;
        }
        for (long packed : NOTIFIED_CHUNKS) {
            LevelChunk chunk = CHUNKS.get(packed);
            if (chunk != null) {
                client.level.unload(chunk);
            }
        }
        NOTIFIED_CHUNKS.clear();
    }

    private static String shortFingerprint(String fingerprint) {
        if (fingerprint == null || fingerprint.isBlank()) {
            return "-";
        }
        int separator = fingerprint.lastIndexOf(':');
        String value = separator >= 0 ? fingerprint.substring(separator + 1) : fingerprint;
        return value.substring(0, Math.min(12, value.length()));
    }

    private static String resolveHash(String value) {
        return "current".equalsIgnoreCase(value) ? currentHash : value.toLowerCase(java.util.Locale.ROOT);
    }

    private static Path safeChild(Path parent, String filename) {
        if (filename == null || filename.isBlank()) {
            return null;
        }
        Path name = Path.of(filename).getFileName();
        if (!name.toString().equals(filename) || filename.contains("..")) {
            return null;
        }
        return parent.resolve(name);
    }

    private static Path cachePath(String hash) {
        return CACHE.resolve(hash + ".sresc");
    }

    private static Path partPath(String hash) {
        return CACHE.resolve(hash + ".part");
    }

    private static Path remotePartPath(String hash) {
        return CACHE.resolve(hash + ".remote.part");
    }

    private static long fileSize(Path path) {
        try {
            return Files.isRegularFile(path) ? Files.size(path) : 0L;
        } catch (IOException ignored) {
            return 0L;
        }
    }

    private static void quarantine(Path path, String name) {
        try {
            if (Files.isRegularFile(path)) {
                Files.createDirectories(QUARANTINE);
                atomicMove(path, QUARANTINE.resolve(name + "-" + System.currentTimeMillis() + ".sresc"));
            }
        } catch (IOException ignored) {
        }
    }

    private static void atomicMove(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void showFeedback(String text) {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null) {
            client.player.displayClientMessage(Component.literal(text), false);
        }
    }

    private static void showError(String text) {
        showFeedback(SreI18n.tr("sre.auto.3dd440d305c8") + text);
    }

    private static String rootMessage(Throwable error) {
        Throwable current = error;
        while (current.getCause() != null) {
            current = current.getCause();
        }
        return current.getMessage() == null ? current.getClass().getSimpleName() : current.getMessage();
    }

    private static String shortHash(String hash) {
        return hash == null || hash.isBlank() ? "-" : hash.substring(0, Math.min(12, hash.length()));
    }

    private static final class CacheIndex {
        private long limitBytes = DEFAULT_LIMIT;
        private long singleLimitBytes = DEFAULT_SINGLE_LIMIT;
        private Map<String, CacheEntry> entries = new HashMap<>();
    }

    private static final class CacheEntry {
        private long size;
        private long lastAccess;
        private boolean pinned;
    }

    public record CacheStatus(int entries, long bytes, long limitBytes, String downloadingHash, String currentHash) {
    }
}
