package org.agmas.noellesroles.game.roles.shinjuku;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;

/** 只同步本人的回场形态与身份锁；换职不能刷新整场的死亡资格。 */
public final class ShinjukuData extends SimpleRoleData {
    boolean locked, evolved;
    int adaptation;
    long stepReady;

    public ShinjukuData(RoleDataContext ctx) { super(ctx); }

    public long stepRemaining() { return Math.max(0, stepReady - player.level().getGameTime()); }

    void update(boolean locked, boolean evolved, int adaptation) {
        if (this.locked == locked && this.evolved == evolved && this.adaptation == adaptation) return;
        this.locked = locked;
        this.evolved = evolved;
        this.adaptation = adaptation;
        sync();
    }

    @Override public void writeToSyncNbt(CompoundTag n, HolderLookup.Provider r) {
        n.putBoolean("Duel", locked);
        n.putBoolean("Evolved", evolved);
        n.putInt("Adaptation", adaptation);
        n.putLong("StepReady", stepReady);
    }

    @Override public void readFromSyncNbt(CompoundTag n, HolderLookup.Provider r) {
        locked = n.getBoolean("Duel");
        evolved = n.getBoolean("Evolved");
        adaptation = n.getInt("Adaptation");
        stepReady = n.getLong("StepReady");
    }
}
