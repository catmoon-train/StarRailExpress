package org.agmas.noellesroles.game.christmas.role;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import org.agmas.noellesroles.game.christmas.ChristmasRuntime;

public final class GoblinData extends SimpleRoleData {
    ChristmasRuntime.Session session;
    int incomeTicks;
    int cooldown;
    int swapCooldown, bombCooldown, boughtBombs;
    net.minecraft.core.BlockPos swapping;
    int swapTicks;
    boolean extendKnifeCooldown;
    public GoblinData(RoleDataContext context) { super(context); }
    @Override public void clientTick() { if (cooldown > 0) cooldown--; }
    public int cooldown() { return cooldown; }
    @Override public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) { tag.putInt("Cooldown", cooldown); }
    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) { cooldown = tag.getInt("Cooldown"); }
    @Override public void readFromRewindNbt(CompoundTag tag, HolderLookup.Provider lookup) {}
}
