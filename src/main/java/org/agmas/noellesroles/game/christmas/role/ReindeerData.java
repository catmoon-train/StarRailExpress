package org.agmas.noellesroles.game.christmas.role;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import org.agmas.noellesroles.game.christmas.ChristmasRuntime;

public final class ReindeerData extends SimpleRoleData {
    ChristmasRuntime.Session session;
    int disarmCooldown, dashCooldown, disarmTicks;
    java.util.UUID target;
    public ReindeerData(RoleDataContext context) { super(context); }
    @Override public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) { tag.putInt("Cooldown", disarmCooldown); }
    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) { disarmCooldown = tag.getInt("Cooldown"); }
    @Override public void readFromRewindNbt(CompoundTag tag, HolderLookup.Provider lookup) {}
}
