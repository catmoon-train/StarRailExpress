package io.wifi.starrailexpress.unlock;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.random.RandomGenerator;

import com.google.gson.Gson;
import io.wifi.starrailexpress.roster.pool.RolePoolLoader;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** 共用一个世界进度。基础池按当前数据包解析，不把临时锁定写进全局禁用配置。 */
final class JourneyData extends SavedData {
    record Edit(String id, String name, List<String> roles) {}
    private static final Gson GSON = new Gson();
    final Map<String, Edit> edits = new LinkedHashMap<>();
    final Set<String> earned = new HashSet<>();
    final Set<String> excludedPools = new HashSet<>();
    boolean enabled, forceVote;
    boolean includeBase = true;
    int interval = 1, progress, games;
    String latest = "";

    static JourneyData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new Factory<>(JourneyData::new, JourneyData::load, null), "sre_role_journey");
    }

    RolePoolLoader.Snapshot overlay(RolePoolLoader.Snapshot base) {
        if (edits.isEmpty()) return base;
        return RolePoolLoader.applyPatch(GSON.toJson(Map.of("pools", edits.values())), base);
    }

    String finish(Set<String> locked, RandomGenerator random) {
        if (!enabled || locked.isEmpty()) return "";
        games++;
        setDirty();
        if (++progress < interval) return "";
        progress = 0;
        latest = List.copyOf(locked).get(random.nextInt(locked.size()));
        earned.add(latest);
        return latest;
    }

    private static ListTag strings(Iterable<String> values) {
        ListTag list = new ListTag();
        values.forEach(value -> list.add(StringTag.valueOf(value)));
        return list;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        tag.putBoolean("Enabled", enabled);
        tag.putBoolean("ForceVote", forceVote);
        tag.putBoolean("IncludeBase", includeBase);
        tag.putInt("Interval", interval);
        tag.putInt("Progress", progress);
        tag.putInt("Games", games);
        tag.putString("Latest", latest);
        tag.put("Earned", strings(earned));
        tag.put("ExcludedPools", strings(excludedPools));
        ListTag pools = new ListTag();
        for (Edit edit : edits.values()) {
            CompoundTag pool = new CompoundTag();
            pool.putString("Id", edit.id());
            pool.putString("Name", edit.name());
            pool.put("Roles", strings(edit.roles()));
            pools.add(pool);
        }
        tag.put("Pools", pools);
        return tag;
    }

    static JourneyData load(CompoundTag tag, HolderLookup.Provider provider) {
        JourneyData data = new JourneyData();
        data.enabled = tag.getBoolean("Enabled");
        data.forceVote = tag.getBoolean("ForceVote");
        data.includeBase = !tag.contains("IncludeBase") || tag.getBoolean("IncludeBase");
        data.interval = Math.clamp(tag.getInt("Interval"), 1, 100);
        data.progress = Math.clamp(tag.getInt("Progress"), 0, data.interval - 1);
        data.games = Math.max(0, tag.getInt("Games"));
        data.latest = tag.getString("Latest");
        tag.getList("Earned", Tag.TAG_STRING).forEach(id -> data.earned.add(id.getAsString()));
        tag.getList("ExcludedPools", Tag.TAG_STRING).forEach(id -> data.excludedPools.add(id.getAsString()));
        for (Tag entry : tag.getList("Pools", Tag.TAG_COMPOUND)) {
            CompoundTag pool = (CompoundTag) entry;
            String id = pool.getString("Id");
            var roles = pool.getList("Roles", Tag.TAG_STRING).stream().map(Tag::getAsString).toList();
            if (!roles.isEmpty()) data.edits.put(id, new Edit(id, pool.getString("Name"), roles));
        }
        return data;
    }
}
