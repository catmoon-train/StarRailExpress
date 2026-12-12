package org.agmas.noellesroles.role_data.neutral;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.game.roles.neutral.director.DirectorRole;
import org.agmas.noellesroles.game.roles.neutral.director.DirectorWeaponType;
import org.agmas.noellesroles.init.ModEffects;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 导演职业数据：保存所选主演、预演名单、胶片目标数、开幕状态与构想状态。
 */
public class DirectorRoleData extends SimpleRoleData {

    public UUID selectedActorUuid = null;
    public String selectedActorName = "";
    public final List<DirectorWeaponType> rehearsalList = new ArrayList<>();
    public int requiredFilmCount = 1;
    public boolean openingUsed = false;
    public boolean openingActive = false;
    public boolean openingPaused = false;
    public int currentActIndex = 0;
    public int remainingOpeningTicks = 0;
    public int intervalTicks = 0;
    public long conceiveUntilTick = 0L;
    public final Set<UUID> excludedActorUuids = new HashSet<>();

    private int syncTicker = 20;

    public DirectorRoleData(RoleDataContext context) {
        super(context);
    }

    @Override
    public boolean shouldSyncWith(ServerPlayer player) {
        return player == this.player;
    }

    public boolean isConceiveActive(long currentGameStartTicks) {
        return conceiveUntilTick > currentGameStartTicks;
    }

    @Override
    public void serverTick() {
        if (!(player instanceof ServerPlayer sp)) {
            return;
        }
        long now = GameUtils.getTicksFromGameStart(sp.level());
        boolean dirty = false;

        if (conceiveUntilTick > 0L && now >= conceiveUntilTick && !sp.hasEffect(ModEffects.INK_WASH_FILTER)) {
            conceiveUntilTick = 0L;
            dirty = true;
        }

        if (++syncTicker >= 20) {
            syncTicker = 0;
            int resolvedRequired = DirectorRole.resolveRequiredFilmCount(sp);
            if (resolvedRequired != requiredFilmCount) {
                requiredFilmCount = resolvedRequired;
                dirty = true;
            }
            if (refreshExcludedActors(sp)) {
                dirty = true;
            }
        }

        if (dirty) {
            sync();
        }
    }

    public boolean refreshExcludedActors(ServerPlayer self) {
        if (!(self.level() instanceof ServerLevel level)) {
            return false;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        Set<UUID> next = new HashSet<>();
        for (ServerPlayer candidate : level.getServer().getPlayerList().getPlayers()) {
            SRERole role = game.getRole(candidate);
            if (role == null || !role.canBeRandomedDefination()) {
                next.add(candidate.getUUID());
            }
        }
        if (!next.equals(excludedActorUuids)) {
            excludedActorUuids.clear();
            excludedActorUuids.addAll(next);
            return true;
        }
        return false;
    }

    @Override
    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider provider) {
        if (selectedActorUuid != null) {
            tag.putUUID("selectedActorUuid", selectedActorUuid);
        }
        tag.putString("selectedActorName", selectedActorName == null ? "" : selectedActorName);
        ListTag list = new ListTag();
        for (DirectorWeaponType type : rehearsalList) {
            list.add(StringTag.valueOf(type.id()));
        }
        tag.put("rehearsalList", list);
        tag.putInt("requiredFilmCount", requiredFilmCount);
        tag.putBoolean("openingUsed", openingUsed);
        tag.putBoolean("openingActive", openingActive);
        tag.putBoolean("openingPaused", openingPaused);
        tag.putInt("currentActIndex", currentActIndex);
        tag.putInt("remainingOpeningTicks", remainingOpeningTicks);
        tag.putInt("intervalTicks", intervalTicks);
        tag.putLong("conceiveUntilTick", conceiveUntilTick);
        ListTag excluded = new ListTag();
        for (UUID id : excludedActorUuids) {
            excluded.add(StringTag.valueOf(id.toString()));
        }
        tag.put("excludedActorUuids", excluded);
    }

    @Override
    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider provider) {
        selectedActorUuid = tag.hasUUID("selectedActorUuid") ? tag.getUUID("selectedActorUuid") : null;
        selectedActorName = tag.getString("selectedActorName");
        rehearsalList.clear();
        ListTag list = tag.getList("rehearsalList", Tag.TAG_STRING);
        for (int i = 0; i < list.size(); i++) {
            DirectorWeaponType type = DirectorWeaponType.fromId(list.getString(i));
            if (type != null) {
                rehearsalList.add(type);
            }
        }
        requiredFilmCount = Math.max(1, tag.getInt("requiredFilmCount"));
        openingUsed = tag.getBoolean("openingUsed");
        openingActive = tag.getBoolean("openingActive");
        openingPaused = tag.getBoolean("openingPaused");
        currentActIndex = tag.getInt("currentActIndex");
        remainingOpeningTicks = tag.getInt("remainingOpeningTicks");
        intervalTicks = tag.getInt("intervalTicks");
        conceiveUntilTick = tag.getLong("conceiveUntilTick");
        excludedActorUuids.clear();
        ListTag excluded = tag.getList("excludedActorUuids", Tag.TAG_STRING);
        for (int i = 0; i < excluded.size(); i++) {
            try {
                excludedActorUuids.add(UUID.fromString(excluded.getString(i)));
            } catch (IllegalArgumentException ignored) {
            }
        }
    }
}
