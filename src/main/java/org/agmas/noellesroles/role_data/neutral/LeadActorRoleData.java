package org.agmas.noellesroles.role_data.neutral;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.game.roles.neutral.director.DirectorWeaponType;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * 主演职业数据：记录关联导演、当前演绎武器、演绎间隔、进度与临时护盾/速度标记。
 */
public class LeadActorRoleData extends SimpleRoleData {

    public UUID directorUuid = null;
    public String directorName = "";
    public int currentWeaponOrdinal = -1;
    public int completedCount = 0;
    public int totalCount = 0;
    public int intervalTicks = 0;
    public int remainingOpeningTicks = 0;
    public boolean pausedForDesperado = false;
    public int grantedShieldLayers = 0;
    public boolean hasLeaderSpeedBoost = false;

    public LeadActorRoleData(RoleDataContext context) {
        super(context);
    }

    @Override
    public boolean shouldSyncWith(ServerPlayer player) {
        return player == this.player;
    }

    @Nullable
    public DirectorWeaponType getCurrentWeapon() {
        return DirectorWeaponType.byOrdinal(currentWeaponOrdinal);
    }

    @Override
    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider provider) {
        if (directorUuid != null) {
            tag.putUUID("directorUuid", directorUuid);
        }
        tag.putString("directorName", directorName == null ? "" : directorName);
        tag.putInt("currentWeaponOrdinal", currentWeaponOrdinal);
        tag.putInt("completedCount", completedCount);
        tag.putInt("totalCount", totalCount);
        tag.putInt("intervalTicks", intervalTicks);
        tag.putInt("remainingOpeningTicks", remainingOpeningTicks);
        tag.putBoolean("pausedForDesperado", pausedForDesperado);
        tag.putInt("grantedShieldLayers", grantedShieldLayers);
        tag.putBoolean("hasLeaderSpeedBoost", hasLeaderSpeedBoost);
    }

    @Override
    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider provider) {
        directorUuid = tag.hasUUID("directorUuid") ? tag.getUUID("directorUuid") : null;
        directorName = tag.getString("directorName");
        currentWeaponOrdinal = tag.contains("currentWeaponOrdinal") ? tag.getInt("currentWeaponOrdinal") : -1;
        completedCount = tag.getInt("completedCount");
        totalCount = tag.getInt("totalCount");
        intervalTicks = tag.getInt("intervalTicks");
        remainingOpeningTicks = tag.getInt("remainingOpeningTicks");
        pausedForDesperado = tag.getBoolean("pausedForDesperado");
        grantedShieldLayers = tag.getInt("grantedShieldLayers");
        hasLeaderSpeedBoost = tag.getBoolean("hasLeaderSpeedBoost");
    }
}
