package org.agmas.noellesroles.game.christmas.role;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.game.christmas.ChristmasRuntime;

public final class SantaData extends SimpleRoleData {
    ChristmasRuntime.Session session;
    final SantaProgress progress = new SantaProgress();
    public int delivered;
    public int target;
    public int packed;
    final java.util.Set<java.util.UUID> issued = new java.util.HashSet<>();
    boolean escapeUsed;
    long escapeUntil, packUntil;

    public SantaData(RoleDataContext context) { super(context); }
    void update() {
        delivered = progress.delivered();
        target = progress.target();
        sync();
    }
    @Override public boolean shouldSyncWith(ServerPlayer other) { return other == player; }
    @Override public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) {
        tag.putInt("Delivered", delivered);
        tag.putInt("Target", target);
        tag.putInt("Packed", packed);
    }
    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) {
        delivered = tag.getInt("Delivered");
        target = tag.getInt("Target");
        packed = tag.getInt("Packed");
    }
    @Override public void readFromRewindNbt(CompoundTag tag, HolderLookup.Provider lookup) {}
}
