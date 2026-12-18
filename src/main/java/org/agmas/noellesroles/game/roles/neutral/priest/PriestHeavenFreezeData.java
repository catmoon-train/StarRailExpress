package org.agmas.noellesroles.game.roles.neutral.priest;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * 记录「局内时间冻结」是否由神父的「天堂制造」序列造成，并随存档持久化。
 *
 * <p>{@code SREGameTimeComponent.timeFrozen} 本身会被写进存档，而神父的序列进度只存在进程内的静态
 * {@code session} 里。服务器崩溃 / 强停后重新加载世界时 {@code session} 已经丢失，无法再靠它判断
 * 那次冻结是否属于神父。这份持久化标记补上归属信息：只有它记着「是神父冻结的」时才在重启后解冻，
 * 不会误清其它玩法（抽卡 / 志愿 / 缺德 / 回响等）自己设置的冻结。
 */
public final class PriestHeavenFreezeData extends SavedData {
    private static final String DATA_NAME = "starrailexpress_priest_heaven_freeze";
    private static final String TAG_FROZEN_BY_PRIEST = "frozen_by_priest";

    private boolean frozenByPriest;

    private PriestHeavenFreezeData() {
    }

    /** 取主世界共用的那一份数据（所有神父序列都在主世界推进）。 */
    public static PriestHeavenFreezeData get(ServerLevel level) {
        ServerLevel overworld = level.getServer().overworld();
        ServerLevel target = overworld != null ? overworld : level;
        return target.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(PriestHeavenFreezeData::new, PriestHeavenFreezeData::load, null),
                DATA_NAME);
    }

    public boolean isFrozenByPriest() {
        return frozenByPriest;
    }

    /** 更新归属标记；值变化时才标记存档需要落盘。 */
    public void setFrozenByPriest(boolean flag) {
        if (this.frozenByPriest != flag) {
            this.frozenByPriest = flag;
            setDirty();
        }
    }

    public static PriestHeavenFreezeData load(CompoundTag tag, HolderLookup.Provider provider) {
        PriestHeavenFreezeData data = new PriestHeavenFreezeData();
        data.frozenByPriest = tag.getBoolean(TAG_FROZEN_BY_PRIEST);
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        tag.putBoolean(TAG_FROZEN_BY_PRIEST, frozenByPriest);
        return tag;
    }
}
