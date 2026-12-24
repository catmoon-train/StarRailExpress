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

package org.agmas.noellesroles.cca;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.Noellesroles;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;

import io.wifi.starrailexpress.SRE;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * C4背部组件 - 管理玩家身上的C4炸药
 */
public class C4BackComponent implements AutoSyncedComponent {
    public static final ComponentKey<C4BackComponent> KEY = ComponentRegistry.getOrCreate(
        ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "c4_back"),
        C4BackComponent.class
    );

    private final Level level;
    /** 玩家UUID -> C4引爆时刻的世界tick */
    private final Map<UUID, Long> carriers = new LinkedHashMap<>();
    /** 玩家UUID -> planter UUID（C4的放置者） */
    private final Map<UUID, UUID> planters = new LinkedHashMap<>();
    private final Map<UUID, Long> readOnlyCarriers = Collections.unmodifiableMap(carriers);
    private final Map<UUID, Long> plantedAt = new LinkedHashMap<>();

    // 默认配置：首次beep延迟3秒，fuse时间15秒
    private static final int C4_FIRST_BEEP_SECONDS = 3;
    private static final int C4_FUSE_SECONDS = 15;

    public C4BackComponent(Level level) {
        this.level = level;
    }

    public boolean hasC4(UUID uuid) {
        return uuid != null && carriers.containsKey(uuid);
    }

    /** 静态便捷方法：检查实体（玩家）身上是否有C4 */
    public static boolean hasC4(Entity entity) {
        if (!(entity instanceof Player player)) return false;
        C4BackComponent comp = KEY.getNullable(player.level());
        return comp != null && comp.hasC4(player.getUUID());
    }

    public Map<UUID, Long> getCarriers() {
        return readOnlyCarriers;
    }

    /** 附加C4到玩家（使用默认fuse时间）。planter为C4放置者UUID */
    public boolean addC4(UUID uuid, UUID planter) {
        return addC4(uuid, C4_FUSE_SECONDS * 20L, planter);
    }

    /**
     * 附加C4到玩家，指定fuse长度（tick）和放置者
     */
    public boolean addC4(UUID uuid, long fuseTicks, UUID planter) {
        if (uuid == null || carriers.containsKey(uuid)) return false;
        long firstBeepDelayTicks = Math.max(0L, (long) C4_FIRST_BEEP_SECONDS * 20L);
        long detonationAt = SRE.getTicksFromGameStart() + firstBeepDelayTicks + Math.max(1L, fuseTicks);
        carriers.put(uuid, detonationAt);
        plantedAt.put(uuid, SRE.getTicksFromGameStart());
        if (planter != null) planters.put(uuid, planter);
        KEY.sync(this.level);
        return true;
    }

    /**
     * 还原一个已有计时信息的 C4（灵界行者回归本体时，把贴在玩家傀儡上的 C4 重新贴回玩家身上）。
     *
     * <p>
     * 引爆时刻与放置时刻原样保留，不重新开始倒计时；放置者为 {@code null} 时不记录放置者。
     * </p>
     *
     * @param uuid         携带者（玩家）UUID
     * @param detonationAt 引爆时刻（世界 tick）
     * @param plantedTick  C4 最初的放置时刻（世界 tick）
     * @param planter      C4 放置者 UUID，可为 {@code null}
     * @return 是否写入成功（该玩家身上已有 C4 时返回 {@code false}）
     */
    public boolean restoreC4(UUID uuid, long detonationAt, long plantedTick, UUID planter) {
        if (uuid == null || carriers.containsKey(uuid)) return false;
        long now = SRE.getTicksFromGameStart();
        carriers.put(uuid, detonationAt);
        plantedAt.put(uuid, Math.min(plantedTick, now));
        if (planter != null) planters.put(uuid, planter);
        KEY.sync(this.level);
        return true;
    }

    /** 获取C4放置者UUID，如果不存在返回null */
    public UUID getPlanter(UUID carrierUuid) {
        return planters.get(carrierUuid);
    }

    public boolean removeC4(UUID uuid) {
        if (uuid == null || carriers.remove(uuid) == null) return false;
        plantedAt.remove(uuid);
        planters.remove(uuid);
        KEY.sync(this.level);
        return true;
    }

    public boolean clearAll() {
        if (carriers.isEmpty()) return false;
        carriers.clear();
        plantedAt.clear();
        planters.clear();
        KEY.sync(this.level);
        return true;
    }

    /** 距离引爆的剩余tick数。-1表示未附加 */
    public long ticksUntilDetonation(UUID uuid) {
        Long t = carriers.get(uuid);
        if (t == null) return -1L;
        return Math.max(0L, t - SRE.getTicksFromGameStart());
    }

    public long ticksSincePlant(UUID uuid) {
        Long t = plantedAt.get(uuid);
        if (t == null) return Long.MAX_VALUE;
        return Math.max(0L, SRE.getTicksFromGameStart() - t);
    }

    @Override
    public void readFromNbt(CompoundTag tag, HolderLookup.Provider lookup) {
        carriers.clear();
        plantedAt.clear();
        planters.clear();
        ListTag list = tag.getList("carriers", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            String uuidStr = entry.getString("uuid");
            long detonationAt = entry.getLong("detonation_tick");
            long plantedTick = entry.contains("planted_tick")
                ? entry.getLong("planted_tick")
                : detonationAt - ((long) C4_FIRST_BEEP_SECONDS + (long) C4_FUSE_SECONDS) * 20L;
            if (uuidStr == null || uuidStr.isEmpty()) continue;
            try {
                UUID uuid = UUID.fromString(uuidStr);
                carriers.put(uuid, detonationAt);
                plantedAt.put(uuid, plantedTick);
                if (entry.contains("planter")) {
                    planters.put(uuid, UUID.fromString(entry.getString("planter")));
                }
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    @Override
    public void writeToNbt(CompoundTag tag, HolderLookup.Provider lookup) {
        ListTag list = new ListTag();
        for (Map.Entry<UUID, Long> e : carriers.entrySet()) {
            CompoundTag entry = new CompoundTag();
            entry.putString("uuid", e.getKey().toString());
            entry.putLong("detonation_tick", e.getValue());
            entry.putLong("planted_tick", plantedAt.getOrDefault(e.getKey(), SRE.getTicksFromGameStart()));
            UUID planter = planters.get(e.getKey());
            if (planter != null) entry.putString("planter", planter.toString());
            list.add(entry);
        }
        tag.put("carriers", list);
    }

    public static C4BackComponent getInstance(ServerPlayer player) {
        return C4BackComponent.KEY.get(player.level());
    }
}
