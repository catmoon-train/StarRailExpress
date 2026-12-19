package org.agmas.noellesroles.game.modes.breach.map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 每个维度一份已发布快照。草稿仅在本次服务器会话内由管理员共享。 */
final class BreachData extends SavedData {
    List<MapZone> active = List.of();
    List<MapZone> draft;
    // 经编辑命令发布的地图即使复用了内置分区，也不参与自动安装或升级。
    boolean custom;
    final Set<BlockPos> placed = new HashSet<>();
    final Set<BlockPos> wards = new HashSet<>();

    static BreachData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(BreachData::new, BreachData::read, null),
                "sre_breach_map");
    }

    boolean canInstall() {
        return !custom && draft == null && placed.isEmpty() && wards.isEmpty();
    }

    void install(List<MapZone> zones) {
        if (!canInstall()) throw new IllegalArgumentException("已有自定义地图、草稿或光幕记录");
        active = List.copyOf(zones);
        setDirty();
    }

    void publish(List<MapZone> zones) {
        if (!placed.isEmpty() || !wards.isEmpty()) throw new IllegalArgumentException("请先执行 /breachmap open 撤回临时方块");
        active = List.copyOf(zones);
        custom = true;
        draft = null;
        setDirty();
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (MapZone z : active) list.add(new IntArrayTag(z.encode()));
        tag.put("Zones", list);
        tag.putBoolean("Custom", custom);
        tag.putLongArray("Placed", placed.stream().mapToLong(BlockPos::asLong).toArray());
        tag.putLongArray("Wards", wards.stream().mapToLong(BlockPos::asLong).toArray());
        return tag;
    }

    private static BreachData read(CompoundTag tag, HolderLookup.Provider registries) {
        BreachData result = new BreachData();
        // 损坏或无法识别的存档不能当成从未配置过的空场地。
        result.custom = true;
        ListTag list = tag.getList("Zones", Tag.TAG_INT_ARRAY);
        if (list.isEmpty() || list.size() > MapZone.LIMIT) return result;
        List<MapZone> zones = new ArrayList<>();
        for (Tag entry : list) {
            int[] a = ((IntArrayTag) entry).getAsIntArray();
            if (a.length != 7 || a[0] < 0 || a[0] >= MapZone.NAMES.size()) return result;
            zones.add(new MapZone(a[0], new BlockPos(a[1], a[2], a[3]), new BlockPos(a[4], a[5], a[6])));
        }
        result.active = List.copyOf(zones);
        long[] wards = tag.getLongArray("Wards");
        if (wards.length <= 32 * 21) for (long packed : wards) {
            BlockPos pos = BlockPos.of(packed);
            if (zones.getFirst().covers(pos)) result.wards.add(pos);
        }
        long[] placed = tag.getLongArray("Placed");
        if (placed.length <= MapZone.MAX_GLASS) {
            for (long packed : placed) {
                BlockPos pos = BlockPos.of(packed);
                if (zones.stream().anyMatch(z -> z.type() == MapZone.CURTAIN && z.covers(pos))) result.placed.add(pos);
            }
            result.custom = tag.getBoolean("Custom") || result.placed.size() != placed.length;
        }
        return result;
    }
}
