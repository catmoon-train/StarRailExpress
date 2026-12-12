package io.wifi.starrailexpress.client.cinematic;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.FlashlightLight;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 客户端瞬态与应急动态点光源快照器：
 * <ul>
 *   <li>枪口闪光：110ms 高亮瞬态点光源（前 60ms 亮度 15，后 50ms 亮度 9），带射线防穿墙裁剪；</li>
 *   <li>应急红灯：停电期间最多 4 盏量化微光，不随每帧连续刷新触发无意义区块重建。</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class CinematicDynamicLights {
    private static final long MUZZLE_TOTAL_MS = 110L;
    private static final long MUZZLE_PEAK_MS = 60L;

    private record MuzzleFlash(Vec3 pos, long startMs) {}
    private record PointSource(Vec3 pos, int level, float radius) {}
    private record Snapshot(ClientLevel level, Long2ObjectOpenHashMap<DataLayer> sections) {}

    private static final List<MuzzleFlash> muzzleFlashes = new ArrayList<>(4);
    private static List<BlockPos> emergencyAnchors = List.of();
    private static int emergencyLevel = 0;

    private static volatile Snapshot visible;
    private static long lastSignature = Long.MIN_VALUE;

    private CinematicDynamicLights() {
    }

    public static void triggerMuzzleFlash(Vec3 worldPos) {
        if (worldPos == null || !CinematicFeelClient.isEnabled()) {
            return;
        }
        if (muzzleFlashes.size() >= 4) {
            muzzleFlashes.remove(0);
        }
        muzzleFlashes.add(new MuzzleFlash(worldPos, System.currentTimeMillis()));
    }

    public static void setEmergencyLights(@Nullable List<BlockPos> anchors, int quantizedLevel) {
        if (anchors == null || anchors.isEmpty() || quantizedLevel <= 0) {
            emergencyAnchors = List.of();
            emergencyLevel = 0;
            return;
        }
        emergencyAnchors = List.copyOf(anchors);
        emergencyLevel = Mth.clamp(quantizedLevel, 0, 15);
    }

    public static void clear() {
        muzzleFlashes.clear();
        emergencyAnchors = List.of();
        emergencyLevel = 0;
        lastSignature = Long.MIN_VALUE;
        Snapshot old = visible;
        visible = null;
        if (old != null) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null && mc.level == old.level && mc.levelRenderer != null) {
                invalidate(mc, old, null);
            }
        }
    }

    public static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null || !CinematicFeelClient.isEnabled()) {
            if (visible != null) {
                clear();
            }
            return;
        }
        long now = System.currentTimeMillis();
        muzzleFlashes.removeIf(f -> now - f.startMs() >= MUZZLE_TOTAL_MS);

        List<PointSource> active = new ArrayList<>(8);
        long sig = 17L;
        for (MuzzleFlash flash : muzzleFlashes) {
            long age = now - flash.startMs();
            int lvl = age < MUZZLE_PEAK_MS ? 15 : 9;
            float rad = age < MUZZLE_PEAK_MS ? 6.5f : 4.5f;
            active.add(new PointSource(flash.pos(), lvl, rad));
            sig = sig * 31L + Double.doubleToLongBits(Math.floor(flash.pos().x * 2.0));
            sig = sig * 31L + Double.doubleToLongBits(Math.floor(flash.pos().y * 2.0));
            sig = sig * 31L + Double.doubleToLongBits(Math.floor(flash.pos().z * 2.0));
            sig = sig * 31L + lvl;
        }
        if (emergencyLevel > 0 && !emergencyAnchors.isEmpty()) {
            for (BlockPos anchor : emergencyAnchors) {
                Vec3 center = Vec3.atCenterOf(anchor).add(0.0, -0.15, 0.0);
                active.add(new PointSource(center, emergencyLevel, 3.6f));
                sig = sig * 31L + anchor.asLong();
            }
            sig = sig * 31L + emergencyLevel;
        }

        if (active.isEmpty()) {
            if (visible != null) {
                Snapshot prev = visible;
                visible = null;
                lastSignature = Long.MIN_VALUE;
                invalidate(mc, prev, null);
            }
            return;
        }

        if (visible != null && visible.level() == mc.level && sig == lastSignature) {
            return;
        }

        Snapshot prev = visible;
        Snapshot updated = trace(mc.level, mc, active);
        visible = updated;
        lastSignature = sig;
        invalidate(mc, prev, updated);
    }

    private static Snapshot trace(ClientLevel level, Minecraft mc, List<PointSource> sources) {
        Long2ObjectOpenHashMap<DataLayer> sections = new Long2ObjectOpenHashMap<>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int minBuild = level.getMinBuildHeight();
        int maxBuild = level.getMaxBuildHeight() - 1;

        for (PointSource src : sources) {
            int minX = Mth.floor(src.pos().x - src.radius());
            int maxX = Mth.floor(src.pos().x + src.radius());
            int minY = Math.max(minBuild, Mth.floor(src.pos().y - src.radius()));
            int maxY = Math.min(maxBuild, Mth.floor(src.pos().y + src.radius()));
            int minZ = Mth.floor(src.pos().z - src.radius());
            int maxZ = Mth.floor(src.pos().z + src.radius());
            double radSq = src.radius() * src.radius();

            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    if (!level.hasChunk(x >> 4, z >> 4)) {
                        continue;
                    }
                    for (int y = minY; y <= maxY; y++) {
                        double dx = (x + 0.5) - src.pos().x;
                        double dy = (y + 0.5) - src.pos().y;
                        double dz = (z + 0.5) - src.pos().z;
                        double distSq = dx * dx + dy * dy + dz * dz;
                        if (distSq > radSq) {
                            continue;
                        }
                        double dist = Math.sqrt(distSq);
                        float atten = 1.0f - (float) (dist / src.radius());
                        int value = Mth.clamp(Math.round(src.level() * atten * atten), 0, 15);
                        if (value <= 0) {
                            continue;
                        }
                        pos.set(x, y, z);
                        // 距离 > 1.2 格做墙体遮挡检测，杜绝瞬态枪火或应急灯穿墙漏光
                        if (dist > 1.2 && mc.player != null) {
                            Vec3 target = new Vec3(x + 0.5, y + 0.5, z + 0.5);
                            HitResult hit = level.clip(new ClipContext(
                                    src.pos(), target, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
                            if (hit.getType() != HitResult.Type.MISS
                                    && hit.getLocation().distanceToSqr(src.pos()) + 0.35 < distSq) {
                                continue;
                            }
                        }
                        long key = SectionPos.asLong(x >> 4, y >> 4, z >> 4);
                        DataLayer layer = sections.computeIfAbsent(key, k -> new DataLayer());
                        int cur = layer.get(x & 15, y & 15, z & 15);
                        if (value > cur) {
                            layer.set(x & 15, y & 15, z & 15, value);
                        }
                    }
                }
            }
        }
        return new Snapshot(level, sections);
    }

    private static void invalidate(Minecraft client, @Nullable Snapshot previous, @Nullable Snapshot updated) {
        if (client.levelRenderer == null) {
            return;
        }
        LongOpenHashSet changed = new LongOpenHashSet();
        if (previous != null && previous.level() == client.level) {
            changed.addAll(previous.sections().keySet());
        }
        if (updated != null) {
            changed.addAll(updated.sections().keySet());
        }
        LongOpenHashSet rebuild = new LongOpenHashSet();
        for (long key : changed) {
            DataLayer old = previous != null && previous.level() == client.level ? previous.sections().get(key) : null;
            DataLayer next = updated == null ? null : updated.sections().get(key);
            if (old != null && next != null && Arrays.equals(old.getData(), next.getData())) {
                continue;
            }
            int sx = SectionPos.x(key), sy = SectionPos.y(key), sz = SectionPos.z(key);
            rebuild.add(key);
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        int dx = x < 2 ? -1 : x >= 14 ? 1 : 0;
                        int dy = y < 2 ? -1 : y >= 14 ? 1 : 0;
                        int dz = z < 2 ? -1 : z >= 14 ? 1 : 0;
                        if ((dx | dy | dz) == 0) {
                            continue;
                        }
                        if ((old == null ? 0 : old.get(x, y, z)) == (next == null ? 0 : next.get(x, y, z))) {
                            continue;
                        }
                        for (int ox = Math.min(0, dx); ox <= Math.max(0, dx); ox++) {
                            for (int oy = Math.min(0, dy); oy <= Math.max(0, dy); oy++) {
                                for (int oz = Math.min(0, dz); oz <= Math.max(0, dz); oz++) {
                                    rebuild.add(SectionPos.asLong(sx + ox, sy + oy, sz + oz));
                                }
                            }
                        }
                    }
                }
            }
        }
        for (long key : rebuild) {
            client.levelRenderer.setSectionDirty(SectionPos.x(key), SectionPos.y(key), SectionPos.z(key));
        }
    }

    public static int blockLight(BlockGetter level, BlockPos pos) {
        Snapshot snapshot = visible;
        if (snapshot == null || snapshot.level() != level) {
            return 0;
        }
        DataLayer light = snapshot.sections().get(SectionPos.asLong(pos));
        return light == null ? 0 : light.get(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
    }

    public static DataLayer mergeSection(BlockGetter level, SectionPos pos, DataLayer base) {
        Snapshot snapshot = visible;
        if (snapshot == null || snapshot.level() != level) {
            return base;
        }
        DataLayer light = snapshot.sections().get(pos.asLong());
        if (light == null) {
            return base;
        }
        return FlashlightLight.mergeBlockLight(base, light);
    }
}
