/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package org.agmas.noellesroles.client;

import io.wifi.starrailexpress.client.ReporterTerminalClient;
import io.wifi.starrailexpress.client.SecurityCameraClientState;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.init.ModItems;

import java.util.Arrays;

/** 客户端方块光快照：区块构建线程只读已发布的数据，不访问玩家状态或做射线检测。 */
public final class FlashlightLight {
    public static final float RADIUS = 5.0F;
    public static final float DEPTH = 12.0F;
    static final double TAN_ANGLE = RADIUS / DEPTH;
    private static volatile Snapshot visible;
    private static Aim lastAim;
    private static long nextRefresh;

    private FlashlightLight() {}

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(FlashlightLight::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            visible = null;
            lastAim = null;
        });
    }

    static boolean active(Minecraft client) {
        return client.level != null && client.player != null && client.player.isAlive()
                && !client.player.isSpectator() && client.getCameraEntity() == client.player
                && client.options.getCameraType().isFirstPerson()
                && !SecurityCameraClientState.isInSecurityMode() && !ReporterTerminalClient.isActive()
                && client.player.getMainHandItem().is(ModItems.FLASHLIGHT)
                && client.player.getMainHandItem().getOrDefault(SREDataComponentTypes.STATUS, false);
    }

    private static void tick(Minecraft client) {
        Snapshot previous = visible;
        if (!active(client)) {
            if (previous != null) {
                visible = null;
                lastAim = null;
                invalidate(client, previous, null);
            }
            return;
        }
        var level = client.level;
        var player = client.player;
        Aim aim = new Aim(player.getEyePosition(), player.getViewVector(1.0F));
        long now = level.getGameTime();
        if (previous != null && previous.level == level && now < nextRefresh && now >= nextRefresh - 4
                && lastAim.origin.distanceToSqr(aim.origin) < 0.015625
                && lastAim.forward.dot(aim.forward) > 0.9994) return;

        Snapshot updated = trace(level, aim, player);
        visible = updated;
        lastAim = aim;
        // 即使没有移动也定期复查遮挡，开关门后不沿用旧光。
        nextRefresh = now + 4;
        invalidate(client, previous, updated);
    }

    private static Snapshot trace(ClientLevel level, Aim aim, Player player) {
        var sections = new Long2ObjectOpenHashMap<DataLayer>();
        Vec3 origin = aim.origin;
        Vec3 forward = aim.forward;
        Vec3 end = origin.add(forward.scale(DEPTH));
        int minX = minBound(origin.x, end.x, forward.x), maxX = maxBound(origin.x, end.x, forward.x);
        int minY = Math.max(level.getMinBuildHeight(), minBound(origin.y, end.y, forward.y));
        int maxY = Math.min(level.getMaxBuildHeight() - 1, maxBound(origin.y, end.y, forward.y));
        int minZ = minBound(origin.z, end.z, forward.z), maxZ = maxBound(origin.z, end.z, forward.z);
        var pos = new BlockPos.MutableBlockPos();
        for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++) {
            if (!level.hasChunk(x >> 4, z >> 4)) continue;
            for (int y = minY; y <= maxY; y++) {
                pos.set(x, y, z);
                int value = coneLight(pos, origin, forward, RADIUS, DEPTH);
                if (value == 0) continue;
                var hit = level.clip(new ClipContext(origin, Vec3.atCenterOf(pos),
                        ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
                if (hit.getType() != HitResult.Type.MISS) continue;
                long key = SectionPos.asLong(x >> 4, y >> 4, z >> 4);
                sections.computeIfAbsent(key, ignored -> new DataLayer()).set(x & 15, y & 15, z & 15, value);
            }
        }
        return new Snapshot(level, sections);
    }

    private static int minBound(double start, double end, double axis) {
        return Mth.floor(Math.min(start, end - RADIUS * Math.sqrt(Math.max(0, 1 - axis * axis))) - 0.42);
    }

    private static int maxBound(double start, double end, double axis) {
        return Mth.floor(Math.max(start, end + RADIUS * Math.sqrt(Math.max(0, 1 - axis * axis))) + 0.42);
    }

    private static void invalidate(Minecraft client, Snapshot previous, Snapshot updated) {
        var changed = new LongOpenHashSet();
        if (previous != null && previous.level == client.level) changed.addAll(previous.sections.keySet());
        if (updated != null) changed.addAll(updated.sections.keySet());
        var rebuild = new LongOpenHashSet();
        for (long key : changed) {
            DataLayer old = previous != null && previous.level == client.level ? previous.sections.get(key) : null;
            DataLayer next = updated == null ? null : updated.sections.get(key);
            if (old != null && next != null && Arrays.equals(old.getData(), next.getData())) continue;
            int sx = SectionPos.x(key), sy = SectionPos.y(key), sz = SectionPos.z(key);
            rebuild.add(key);
            // 渲染器会采样相邻区块最多两格的光照；只有边界发生变化才重建相邻网格。
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                int dx = borderOffset(x), dy = borderOffset(y), dz = borderOffset(z);
                if ((dx | dy | dz) == 0) continue;
                if ((old == null ? 0 : old.get(x, y, z)) == (next == null ? 0 : next.get(x, y, z))) continue;
                for (int ox = Math.min(0, dx); ox <= Math.max(0, dx); ox++)
                    for (int oy = Math.min(0, dy); oy <= Math.max(0, dy); oy++)
                        for (int oz = Math.min(0, dz); oz <= Math.max(0, dz); oz++)
                            rebuild.add(SectionPos.asLong(sx + ox, sy + oy, sz + oz));
            }
        }
        for (long key : rebuild) {
            client.levelRenderer.setSectionDirty(SectionPos.x(key), SectionPos.y(key), SectionPos.z(key));
        }
    }

    private static int borderOffset(int local) {
        return local < 2 ? -1 : local >= 14 ? 1 : 0;
    }

    public static int blockLight(BlockGetter level, BlockPos pos) {
        int lightVal = 0;
        Snapshot snapshot = visible;
        if (snapshot != null && snapshot.level == level) {
            DataLayer light = snapshot.sections.get(SectionPos.asLong(pos));
            if (light != null) {
                lightVal = light.get(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
            }
        }
        int dynamicVal = io.wifi.starrailexpress.client.cinematic.CinematicDynamicLights.blockLight(level, pos);
        return Math.max(lightVal, dynamicVal);
    }

    /** Sodium 复制区块时读取数据层，不经过逐格亮度查询。合并到副本，原版光照存储保持不变。 */
    public static DataLayer mergeSection(BlockGetter level, SectionPos pos, DataLayer base) {
        DataLayer result = base;
        Snapshot snapshot = visible;
        if (snapshot != null && snapshot.level == level) {
            DataLayer light = snapshot.sections.get(pos.asLong());
            if (light != null) {
                result = mergeBlockLight(result, light);
            }
        }
        return io.wifi.starrailexpress.client.cinematic.CinematicDynamicLights.mergeSection(level, pos, result);
    }

    public static DataLayer mergeBlockLight(DataLayer base, DataLayer light) {
        if (light == null) return base;
        if (base == null) return light.copy();
        DataLayer merged = base.copy();
        for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            int value = light.get(x, y, z);
            if (value > merged.get(x, y, z)) merged.set(x, y, z, value);
        }
        return merged;
    }

    /** 平滑的中心热点、边缘和距离衰减，forward 为单位向量。 */
    public static int coneLight(BlockPos pos, Vec3 origin, Vec3 forward, float radius, float depth) {
        double dx = pos.getX() + 0.5 - origin.x;
        double dy = pos.getY() + 0.5 - origin.y;
        double dz = pos.getZ() + 0.5 - origin.z;
        double along = dx * forward.x + dy * forward.y + dz * forward.z;
        if (along <= 0.1 || along >= depth) return 0;
        double lateral = Math.sqrt(Math.max(0, dx * dx + dy * dy + dz * dz - along * along));
        double radial = lateral / (along * radius / depth + 0.42);
        if (radial >= 1.0) return 0;
        double edge = 1.0 - Mth.smoothstep(Mth.clamp((radial - 0.38) / 0.62, 0, 1));
        double distance = 1.0 - Mth.smoothstep(Mth.clamp((along - depth * 0.62) / (depth * 0.38), 0, 1));
        return Mth.floor(15 * edge * distance / (1 + along * along * 0.009));
    }

    private record Aim(Vec3 origin, Vec3 forward) {}
    private record Snapshot(ClientLevel level, Long2ObjectOpenHashMap<DataLayer> sections) {}
}
