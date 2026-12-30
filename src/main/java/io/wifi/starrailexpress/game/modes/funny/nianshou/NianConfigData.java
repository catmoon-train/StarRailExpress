package io.wifi.starrailexpress.game.modes.funny.nianshou;

import com.mojang.logging.LogUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;

import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** 同一存档共用一份规则，不把某个服务器或单人世界的设置带到另一个世界。 */
public final class NianConfigData extends SavedData {
    private NianSettings settings = NianSettings.DEFAULT;
    private UUID revision = UUID.randomUUID();
    // 按在线的玩家实例绑定，重新连接不能继续用旧窗口。窗口不进入存档。
    private final Map<ServerPlayer, UUID> windows = new WeakHashMap<>();

    UUID open(ServerPlayer player) {
        UUID window = UUID.randomUUID();
        windows.put(player, window);
        return window;
    }

    UUID window(ServerPlayer player) { return windows.get(player); }

    public static NianConfigData get(MinecraftServer server) {
        return get(server.overworld().getDataStorage());
    }

    static NianConfigData get(DimensionDataStorage storage) {
        // 1.21.1 读盘时必调类型的 update，不能传 null。按普通自定义 NBT 存储处理。
        return storage.computeIfAbsent(new Factory<>(NianConfigData::new, NianConfigData::load,
                DataFixTypes.SAVED_DATA_COMMAND_STORAGE), "sre_nianshou");
    }

    public NianSettings settings() { return settings; }
    UUID revision() { return revision; }

    /** 版本只在本次服务端运行期间有效；重启、其他 OP 已保存都需要重新打开面板。 */
    boolean update(UUID expected, NianSettings next) {
        if (!revision.equals(expected)) return false;
        if (settings.equals(next)) return true;
        settings = next;
        revision = UUID.randomUUID();
        setDirty();
        return true;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        tag.putInt("BeastHealth", settings.fixedBeastHealth());
        tag.putInt("HunterHealth", settings.hunterHealth());
        tag.putInt("Minutes", settings.minutes());
        var damage = settings.damage();
        tag.putIntArray("Damage", new int[]{damage.base(), damage.first(), damage.second()});
        ListTag bands = new ListTag();
        for (var b : settings.bands()) {
            CompoundTag row = new CompoundTag();
            row.putInt("Min", b.min());
            row.putInt("Max", b.max());
            row.putInt("Beasts", b.beasts());
            row.putInt("BeastHealth", b.beastHealth());
            row.putInt("HunterHealth", b.hunterHealth());
            bands.add(row);
        }
        tag.put("Bands", bands);
        return tag;
    }

    static NianConfigData load(CompoundTag tag, HolderLookup.Provider provider) {
        var data = new NianConfigData();
        try {
            int[] damage = tag.getIntArray("Damage");
            var rows = tag.getList("Bands", Tag.TAG_COMPOUND);
            if (damage.length != 3 || rows.size() > NianSettings.MAX_BANDS)
                throw new IllegalArgumentException("围猎伤害档数或人数段数量不正确");
            var bands = new ArrayList<NianSettings.Band>(rows.size());
            for (int i = 0; i < rows.size(); i++) {
                var b = rows.getCompound(i);
                bands.add(new NianSettings.Band(b.getInt("Min"), b.getInt("Max"), b.getInt("Beasts"),
                        b.getInt("BeastHealth"), b.getInt("HunterHealth")));
            }
            data.settings = new NianSettings(tag.getInt("BeastHealth"), tag.getInt("HunterHealth"),
                    new NianGunDamage(damage[0], damage[1], damage[2]), tag.getInt("Minutes"), bands);
        } catch (IllegalArgumentException ex) {
            LogUtils.getLogger().warn("围猎年兽配置无效，本次使用默认设置：{}", ex.getMessage());
        }
        return data;
    }
}
