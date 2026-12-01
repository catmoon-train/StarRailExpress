package org.agmas.noellesroles.role_data.innocence;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

/**
 * 突击兵的「蓄能」状态：等待二次按键的排空阶段、第一次按键扣除的体力值，以及二次按键后的冷却结束时刻。
 */
public class AssaultTrooperRoleData extends SimpleRoleData {
    /** 已按下一次技能、等待再次按下以恢复第一次按键扣除的体力。 */
    public boolean discharged = false;
    /** 第一次按键时扣除的体力值，二次按键时原样恢复。 */
    public float storedStamina = 0.0F;
    /** 技能冷却结束时刻（以开局计时器为准，暂停时不会走）。 */
    public long readyAt = 0L;

    public AssaultTrooperRoleData(RoleDataContext context) {
        super(context);
    }

    @Override
    public boolean shouldSyncWith(ServerPlayer player) {
        return this.player == player;
    }

    @Override
    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider provider) {
        tag.putBoolean("discharged", discharged);
        tag.putFloat("storedStamina", storedStamina);
        tag.putLong("readyAt", readyAt);
    }

    @Override
    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider provider) {
        discharged = tag.getBoolean("discharged");
        storedStamina = tag.getFloat("storedStamina");
        readyAt = tag.getLong("readyAt");
    }

    /** 当前是否仍在冷却中。 */
    public boolean onCooldown() {
        return GameUtils.getTicksFromGameStart(this.player.level()) < readyAt;
    }
}
