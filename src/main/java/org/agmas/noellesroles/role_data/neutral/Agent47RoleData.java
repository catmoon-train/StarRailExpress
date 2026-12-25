package org.agmas.noellesroles.role_data.neutral;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.game.roles.neutral.agent47.Agent47Role;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class Agent47RoleData extends SimpleRoleData {

    public record StolenShopRef(ResourceLocation roleId, int entryIndex) {
    }

    public final List<UUID> explicitTargets = new ArrayList<>();
    public final List<UUID> hiddenTargets = new ArrayList<>();
    /**
     * 是否已经向代号47 播报过开局契约目标（仅服务端状态，不参与同步）。
     *
     * <p>开局时若所有候选者都暂时处于无敌 / 隐身等状态，目标名额会先空着，
     * 等后续补位成功后再补播报一次，避免玩家一直看不到明确目标。</p>
     */
    public boolean contractAnnounced = false;
    /**
     * 已死亡但尚未完成击杀结算的"曾是我的目标"快照（仅服务端使用，不参与同步）。
     *
     * <p>死亡管线会先触发 {@code OnPlayerDeath}、再触发 {@code OnPlayerDeathWithKiller}，
     * 若在前者里就把目标从名单移除，后者判定"是否是我的目标"时就会误判成误杀，
     * 从而扣金币甚至让代号47 自杀。这里先记快照，等结算阶段再真正移除名单。</p>
     */
    public final Set<UUID> pendingTargetDeaths = new HashSet<>();
    public final List<StolenShopRef> stolenShopEntries = new ArrayList<>();
    public int requiredKills = 0;
    public int killedTargets = 0;
    public boolean initialized = false;

    public Agent47RoleData(RoleDataContext context) {
        super(context);
    }

    @Override
    public boolean shouldSyncWith(ServerPlayer player) {
        return player == this.player;
    }

    public boolean isExplicitTarget(UUID uuid) {
        return uuid != null && explicitTargets.contains(uuid);
    }

    public boolean isHiddenTarget(UUID uuid) {
        return uuid != null && hiddenTargets.contains(uuid);
    }

    public boolean isAnyTarget(UUID uuid) {
        return isExplicitTarget(uuid) || isHiddenTarget(uuid);
    }

    public boolean hasMetKillGoal() {
        return requiredKills > 0 && killedTargets >= requiredKills;
    }

    @Override
    public void serverTick() {
        if (player instanceof ServerPlayer serverPlayer) {
            Agent47Role.tick(serverPlayer, this);
        }
    }

    @Override
    public void writeToSyncNbt(@NotNull CompoundTag tag, @NotNull HolderLookup.Provider provider) {
        tag.putInt("RequiredKills", requiredKills);
        tag.putInt("KilledTargets", killedTargets);
        tag.putBoolean("Initialized", initialized);

        ListTag explicitList = new ListTag();
        for (UUID uuid : explicitTargets) {
            explicitList.add(StringTag.valueOf(uuid.toString()));
        }
        tag.put("ExplicitTargets", explicitList);

        ListTag hiddenList = new ListTag();
        for (UUID uuid : hiddenTargets) {
            hiddenList.add(StringTag.valueOf(uuid.toString()));
        }
        tag.put("HiddenTargets", hiddenList);

        ListTag shopList = new ListTag();
        for (StolenShopRef ref : stolenShopEntries) {
            CompoundTag entryTag = new CompoundTag();
            entryTag.putString("Role", ref.roleId().toString());
            entryTag.putInt("Index", ref.entryIndex());
            shopList.add(entryTag);
        }
        tag.put("StolenShopEntries", shopList);
    }

    @Override
    public void readFromSyncNbt(@NotNull CompoundTag tag, @NotNull HolderLookup.Provider provider) {
        requiredKills = tag.getInt("RequiredKills");
        killedTargets = tag.getInt("KilledTargets");
        initialized = tag.getBoolean("Initialized");

        explicitTargets.clear();
        ListTag explicitList = tag.getList("ExplicitTargets", Tag.TAG_STRING);
        for (int i = 0; i < explicitList.size(); i++) {
            try {
                explicitTargets.add(UUID.fromString(explicitList.getString(i)));
            } catch (IllegalArgumentException ignored) {
            }
        }

        hiddenTargets.clear();
        ListTag hiddenList = tag.getList("HiddenTargets", Tag.TAG_STRING);
        for (int i = 0; i < hiddenList.size(); i++) {
            try {
                hiddenTargets.add(UUID.fromString(hiddenList.getString(i)));
            } catch (IllegalArgumentException ignored) {
            }
        }

        stolenShopEntries.clear();
        ListTag shopList = tag.getList("StolenShopEntries", Tag.TAG_COMPOUND);
        for (int i = 0; i < shopList.size(); i++) {
            CompoundTag entryTag = shopList.getCompound(i);
            ResourceLocation roleId = ResourceLocation.tryParse(entryTag.getString("Role"));
            int index = entryTag.getInt("Index");
            if (roleId != null && index >= 0) {
                stolenShopEntries.add(new StolenShopRef(roleId, index));
            }
        }
    }
}
