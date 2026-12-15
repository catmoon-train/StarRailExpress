package io.wifi.starrailexpress.customrole;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;

import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 自定义职业玩家运行时状态，基于 RoleData/SimpleRoleData 持久化与同步。
 */
public class CustomNormalRoleState extends SimpleRoleData {

    public final Map<String, Integer> skillUses = new HashMap<>();
    public final Set<String> activeToggles = new HashSet<>();
    public long lastRightClickTick = Long.MIN_VALUE;
    public long lastLeftClickTick = Long.MIN_VALUE;
    public int remainingDeathSaves = -1;
    final Map<Integer, Progress> eventProgress = new HashMap<>();
    final Set<Integer> executingEvents = new HashSet<>();

    /** 只记录实际需要跨事件保存的数据；无计数、冷却、次数限制时无需同步。 */
    record Progress(int count, int triggers, long readyAt) {
        static final Progress EMPTY = new Progress(0, 0, 0);

        boolean available(CustomRoleData.EventModuleData module, long now) {
            return now >= readyAt && (module.maxTriggers < 0 || triggers < module.maxTriggers);
        }

        Progress advance(CustomRoleData.EventModuleData module, long now, boolean success) {
            if (!success) return new Progress((count + 1) % module.every, triggers, readyAt);
            return new Progress(0, module.maxTriggers < 0 ? 0 : triggers + 1,
                    module.cooldownTicks == 0 ? 0 : now + module.cooldownTicks);
        }
    }

    public CustomNormalRoleState(RoleDataContext context) {
        super(context);
    }

    @Override
    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putLong("lastRightClickTick", lastRightClickTick);
        tag.putLong("lastLeftClickTick", lastLeftClickTick);
        tag.putInt("remainingDeathSaves", remainingDeathSaves);
        if (!eventProgress.isEmpty()) {
            CompoundTag progress = new CompoundTag();
            eventProgress.forEach((index, entry) -> progress.putLongArray(index.toString(),
                    new long[] { entry.count(), entry.triggers(), entry.readyAt() }));
            tag.put("eventProgress", progress);
        }
        if (!skillUses.isEmpty()) {
            CompoundTag usesTag = new CompoundTag();
            for (Map.Entry<String, Integer> e : skillUses.entrySet()) {
                usesTag.putInt(e.getKey(), e.getValue());
            }
            tag.put("skillUses", usesTag);
        }
        if (!activeToggles.isEmpty()) {
            ListTag toggles = new ListTag();
            for (String key : activeToggles) {
                toggles.add(StringTag.valueOf(key));
            }
            tag.put("activeToggles", toggles);
        }
    }

    @Override
    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        lastRightClickTick = tag.contains("lastRightClickTick") ? tag.getLong("lastRightClickTick") : Long.MIN_VALUE;
        lastLeftClickTick = tag.contains("lastLeftClickTick") ? tag.getLong("lastLeftClickTick") : Long.MIN_VALUE;
        remainingDeathSaves = tag.contains("remainingDeathSaves") ? tag.getInt("remainingDeathSaves") : -1;
        eventProgress.clear();
        if (tag.contains("eventProgress", Tag.TAG_COMPOUND)) {
            CompoundTag progress = tag.getCompound("eventProgress");
            for (int i = 0; i < CustomRoleModules.MAX_MODULES; i++) {
                long[] values = progress.getLongArray(Integer.toString(i));
                if (values.length == 3) eventProgress.put(i, new Progress(
                        Math.clamp(values[0], 0, 10000), Math.clamp(values[1], 0, 10000), Math.max(0, values[2])));
            }
        }
        skillUses.clear();
        if (tag.contains("skillUses")) {
            CompoundTag usesTag = tag.getCompound("skillUses");
            for (String key : usesTag.getAllKeys()) {
                skillUses.put(key, usesTag.getInt(key));
            }
        }
        activeToggles.clear();
        if (tag.contains("activeToggles", Tag.TAG_LIST)) {
            ListTag toggles = tag.getList("activeToggles", Tag.TAG_STRING);
            for (int i = 0; i < toggles.size(); i++) {
                activeToggles.add(toggles.getString(i));
            }
        }
    }
}
