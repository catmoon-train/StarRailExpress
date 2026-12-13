package org.agmas.noellesroles.game.christmas.role;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.christmas.ChristmasRuntime;

public final class ReindeerData extends SimpleRoleData {
    ChristmasRuntime.Session session;
    int disarmCooldown, disarmTicks;
    java.util.UUID target;
    public ReindeerData(RoleDataContext context) { super(context); }

    /** 仅公开冲刺结束时刻，拆弹信息仍然只同步给本人。 */
    public interface DashState {
        long reindeer$dashEnd();
        void reindeer$setDashEnd(long tick);
    }

    public static boolean isDashing(Player player) {
        return player instanceof DashState state && state.reindeer$dashEnd() > player.level().getGameTime()
                && player.isAlive() && !player.isSpectator() && !player.isPassenger()
                && ChristmasRuntime.isEnabled(player.level());
    }

    void startDash(int ticks) {
        ((DashState) player).reindeer$setDashEnd(player.level().getGameTime() + ticks);
    }

    @Override public void clear() {
        if (player instanceof ServerPlayer) ((DashState) player).reindeer$setDashEnd(0L);
    }

    @Override public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) { tag.putInt("Cooldown", disarmCooldown); }
    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) { disarmCooldown = tag.getInt("Cooldown"); }
    @Override public void readFromRewindNbt(CompoundTag tag, HolderLookup.Provider lookup) {}
}
