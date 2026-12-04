package org.agmas.noellesroles.role_data.neutral;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 老鹰的充能、解锁与喷火状态；灼烧进度只在服务端使用，不参与同步。 */
public class EagleRoleData extends SimpleRoleData {
    public int charge = 0;
    public int requiredCharges = 4;
    public boolean unlocked = false;
    public boolean flaming = false;

    private final Map<UUID, Integer> burnTicks = new HashMap<>();
    private final Map<UUID, Integer> burnHits = new HashMap<>();

    public EagleRoleData(RoleDataContext context) {
        super(context);
    }

    @Override
    public boolean shouldSyncWith(ServerPlayer target) {
        return target == this.player;
    }

    @Override
    public void clear() {
        flaming = false;
        clearBurn();
    }

    @Override
    public void serverTick() {
        if (!(this.player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        org.agmas.noellesroles.game.roles.neutral.eagle.EagleRole.tick(serverPlayer, this);
    }

    /** 目标留在火焰里累计的 tick 数。 */
    public int addBurnTick(UUID target) {
        return burnTicks.merge(target, 1, Integer::sum);
    }

    public int burnHits(UUID target) {
        return burnHits.getOrDefault(target, 0);
    }

    public void registerBurnHit(UUID target) {
        burnHits.merge(target, 1, Integer::sum);
    }

    public void clearBurn(UUID target) {
        burnTicks.remove(target);
        burnHits.remove(target);
    }

    public void clearBurn() {
        burnTicks.clear();
        burnHits.clear();
    }

    public boolean burnTicksEmpty() {
        return burnTicks.isEmpty();
    }

    @Override
    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider provider) {
        tag.putInt("charge", charge);
        tag.putInt("requiredCharges", requiredCharges);
        tag.putBoolean("unlocked", unlocked);
        tag.putBoolean("flaming", flaming);
    }

    @Override
    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider provider) {
        charge = tag.getInt("charge");
        requiredCharges = tag.getInt("requiredCharges");
        unlocked = tag.getBoolean("unlocked");
        flaming = tag.getBoolean("flaming");
    }
}
