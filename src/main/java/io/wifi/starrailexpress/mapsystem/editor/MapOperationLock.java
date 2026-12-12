package io.wifi.starrailexpress.mapsystem.editor;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** 维度级互斥锁，避免地图还原与对局开局/再次清理并发执行。 */
public final class MapOperationLock {
    private static final Set<ResourceKey<Level>> BUSY = ConcurrentHashMap.newKeySet();
    private MapOperationLock() {}
    public static boolean isBusy(ServerLevel level) { return BUSY.contains(level.dimension()); }
    public static boolean acquire(ServerLevel level) { return BUSY.add(level.dimension()); }
    public static void release(ServerLevel level) { BUSY.remove(level.dimension()); }
}
