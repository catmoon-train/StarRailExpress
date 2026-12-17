package org.agmas.noellesroles.game.dragon;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.role.ModRoles;

import java.util.UUID;

/** 伙伴在相认时双向绑定。使用世界时钟，客户端只在状态变化时接收截止时间。 */
public final class DragonData extends SimpleRoleData {
    UUID mate;
    boolean flying, sharing;
    final DragonRules.Income income = new DragonRules.Income();
    DragonRules.Shield shield;
    private boolean visualReset;
    long smokeUntil, jawUntil, reviveAt, summonedAt = -1;
    DragonFlight.Pilot pilot;
    DragonDamage.Hit pending;
    boolean settling;

    public DragonData(RoleDataContext context) { super(context); }

    public static DragonData of(Player p) {
        return p == null ? null : RoleData.getNullable(DragonData.class, p);
    }
    public static boolean isBoy(Player p) {
        return p != null && SREGameWorldComponent.KEY.get(p.level()).isRole(p, ModRoles.DRAGON_BOY);
    }
    public static boolean isDragon(Player p) {
        return p != null && SREGameWorldComponent.KEY.get(p.level()).isRole(p, ModRoles.EVIL_DRAGON);
    }
    public static boolean isEnemy(Player p) {
        return GameUtils.isPlayerAliveAndSurvival(p) && !SREGameWorldComponent.KEY.get(p.level()).isActualKillerTeam(p.getUUID());
    }
    public static boolean isPsycho(Player p) { return SREPlayerPsychoComponent.KEY.get(p).getPsychoTicks() > 0; }
    public static boolean isBonded(Player p) {
        DragonData d = of(p);
        return d != null && d.mate != null;
    }
    public static boolean partners(Player a, Player b) {
        DragonData left = of(a), right = of(b);
        return left != null && right != null && b.getUUID().equals(left.mate) && a.getUUID().equals(right.mate);
    }
    public static ServerPlayer partner(ServerPlayer p) {
        DragonData d = of(p);
        if (d == null || d.mate == null) return null;
        ServerPlayer other = p.serverLevel().getServer().getPlayerList().getPlayer(d.mate);
        return partners(p, other) && isBoy(p) != isBoy(other) ? other : null;
    }
    public static boolean isFlying(Player p) {
        DragonData d = of(p);
        return d != null && d.flying;
    }
    public static boolean isSmoke(Player p) {
        DragonData d = of(p);
        return d != null && d.smokeUntil > p.level().getGameTime();
    }
    public static float jaw(Player p) {
        DragonData d = of(p);
        return d == null ? 0 : Math.clamp((d.jawUntil - p.level().getGameTime()) / 9f, 0f, 1f);
    }
    public boolean shielded() { return shield != null && shield.intact(); }
    public int reviveSeconds() { return (int) Math.max(0, (reviveAt - player.level().getGameTime() + 19) / 20); }

    static void died(ServerPlayer sp) {
        DragonData d = of(sp);
        if (d == null) return;
        d.visualReset = d.flying || d.smokeUntil != 0;
        DragonFlight.end(sp);
        d.pending = null;
        d.summonedAt = -1;
        d.smokeUntil = 0;
        d.sync();
        d.visualReset = false;
    }

    @Override public void serverTick() {
        if (!(player instanceof ServerPlayer sp)) return;
        if (smokeUntil != 0 && sp.level().getGameTime() >= smokeUntil) smokeUntil = 0;
        if (flying) DragonFlight.tick(sp, this);
        if (pending != null && !DragonRules.covers(sp.level().getGameTime(), pending.tick())) DragonDamage.resolve(sp, sp, this);
        if (reviveAt != 0) DragonBond.tickRevive(sp, this);
    }

    @Override public void clear() {
        if (player instanceof ServerPlayer sp) {
            DragonFlight.stopOne(sp, this, false);
            ServerPlayer other = mate == null ? null : sp.serverLevel().getServer().getPlayerList().getPlayer(mate);
            DragonData d = of(other);
            if (d != null && sp.getUUID().equals(d.mate)) {
                d.visualReset = d.flying;
                DragonFlight.stopOne(other, d, false);
                d.mate = null;
                d.sync();
                d.visualReset = false;
            }
        }
    }

    @Override public boolean shouldSyncWith(ServerPlayer viewer) {
        return viewer == player || viewer.getUUID().equals(mate) || flying || smokeUntil != 0 || visualReset;
    }

    @Override public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) {
        if (mate != null) tag.putUUID("Mate", mate);
        tag.putBoolean("Flying", flying);
        tag.putBoolean("Shield", shielded());
        tag.putLong("Smoke", smokeUntil);
        tag.putLong("Jaw", jawUntil);
        if (reviveAt != 0) tag.putLong("Revive", reviveAt);
    }
    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) {
        mate = tag.hasUUID("Mate") ? tag.getUUID("Mate") : null;
        flying = tag.getBoolean("Flying");
        shield = tag.getBoolean("Shield") ? new DragonRules.Shield() : null;
        smokeUntil = tag.getLong("Smoke");
        jawUntil = tag.getLong("Jaw");
        reviveAt = tag.getLong("Revive");
    }
}
