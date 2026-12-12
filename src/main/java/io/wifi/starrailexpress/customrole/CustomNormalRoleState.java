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

    public CustomNormalRoleState(RoleDataContext context) {
        super(context);
    }

    @Override
    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putLong("lastRightClickTick", lastRightClickTick);
        tag.putLong("lastLeftClickTick", lastLeftClickTick);
        tag.putInt("remainingDeathSaves", remainingDeathSaves);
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
