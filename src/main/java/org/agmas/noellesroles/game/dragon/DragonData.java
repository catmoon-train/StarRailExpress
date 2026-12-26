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
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.role.ModRoles;

import java.util.UUID;

/**
 * 伙伴在相认时双向绑定。使用世界时钟，客户端只在状态变化时接收截止时间。
 * <p>
 * 例外是伙伴复活倒计时 {@link #reviveAt}：它挂冻结感知的局内时钟
 * （{@link GameUtils#getTicksFromGameStart}），这样会议 / 时停冻结期间倒计时停住，
 * 客户端 HUD（{@link #reviveSeconds()}）读的也是同一份时钟。
 * </p>
 */
public final class DragonData extends SimpleRoleData {
    UUID mate;
    // 阵亡记录不等于缔结羁绊：未相认就阵亡，复活后仍要手动相认。
    private UUID fallen;
    private boolean mateDead;
    boolean flying, sharing;
    DragonRules.Shield shield;
    private boolean visualReset;
    long smokeUntil, jawUntil, reviveAt, summonedAt = -1, nextAid, psychoAt;
    Runnable startPsycho;
    DragonFlight.Pilot pilot;
    Vec3 lastClear;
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
    ServerPlayer fallenMate(ServerPlayer p) {
        if (fallen == null) return null;
        ServerPlayer other = p.serverLevel().getServer().getPlayerList().getPlayer(fallen);
        if (other == null || other.level() != p.level() || !other.isSpectator() || other.hasDisconnected()) return null;
        if (isBoy(p) ? !isDragon(other) : !isBoy(other)) return null;
        return mate == null ? (isBonded(other) ? null : other) : partners(p, other) ? other : null;
    }
    public static boolean hasFallenMate(Player p) {
        DragonData d = of(p);
        return d != null && d.mateDead && (!(p instanceof ServerPlayer sp) || d.fallenMate(sp) != null);
    }
    public static boolean unlocked(Player p) {
        return isBonded(p) || hasFallenMate(p);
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
    public boolean preparing() { return psychoAt != 0; }
    public int reviveSeconds() { return (int) Math.max(0, (reviveAt - GameUtils.getTicksFromGameStart(player.level()) + 19) / 20); }

    static void died(ServerPlayer sp) {
        DragonData d = of(sp);
        if (d == null) return;
        d.visualReset = d.flying || d.smokeUntil != 0;
        DragonFlight.cancelSummon(sp);
        DragonFlight.end(sp);
        d.pending = null;
        d.summonedAt = -1;
        d.smokeUntil = d.jawUntil = d.nextAid = 0;
        if (d.reviveAt != 0) DragonBond.refund(sp, d);
        d.sync();
        d.visualReset = false;

        // 只有确定死亡的回调才能解锁，不把掉线、临时旁观或本局未抽到另一方当作阵亡。
        ServerPlayer other = partner(sp);
        if (d.mate == null) {
            for (ServerPlayer candidate : sp.serverLevel().players()) {
                if (of(candidate) == null || isBonded(candidate) || isBoy(sp) == isBoy(candidate)) continue;
                if (other != null) return; // 管理员额外指定了多个未绑定的同职业，不猜测搭档。
                other = candidate;
            }
        }
        if (other != null) {
            DragonData survivor = of(other);
            survivor.fallen = sp.getUUID();
            survivor.mateDead = true;
            survivor.nextAid = sp.level().getGameTime() + DragonRules.AID_INTERVAL;
            survivor.summonedAt = -1;
            survivor.syncTo(other);
        }
    }

    @Override public void serverTick() {
        if (!(player instanceof ServerPlayer sp)) return;
        long now = sp.level().getGameTime();
        if (smokeUntil != 0 && now >= smokeUntil) smokeUntil = 0;
        if (mateDead && fallenMate(sp) == null) {
            fallen = null;
            mateDead = false;
            nextAid = 0;
            syncTo(sp);
        }
        if (pending != null && !DragonRules.covers(now, pending.tick())) DragonDamage.resolve(sp, sp, this);
        if (startPsycho != null && now >= psychoAt) DragonFlight.finishSummon(sp, this);
        if (flying) DragonFlight.tick(sp, this);
        if (reviveAt != 0) DragonBond.tickRevive(sp, this);
        else if (mateDead && isBoy(sp)) DragonBond.tickAid(sp, this, now);
    }

    @Override public void clear() {
        if (player instanceof ServerPlayer sp) {
            startPsycho = null;
            psychoAt = 0;
            DragonFlight.stopOne(sp, this, false);
            ServerPlayer other = mate == null ? null : sp.serverLevel().getServer().getPlayerList().getPlayer(mate);
            DragonData d = of(other);
            if (d != null && sp.getUUID().equals(d.mate)) {
                d.visualReset = d.flying;
                DragonFlight.stopOne(other, d, false);
                d.mate = null;
                d.summonedAt = -1;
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
        tag.putBoolean("MateDead", mateDead);
        tag.putBoolean("Flying", flying);
        tag.putBoolean("Shield", shielded());
        tag.putLong("Smoke", smokeUntil);
        tag.putLong("Jaw", jawUntil);
        if (reviveAt != 0) tag.putLong("Revive", reviveAt);
        if (psychoAt != 0) tag.putLong("PsychoAt", psychoAt);
    }
    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) {
        mate = tag.hasUUID("Mate") ? tag.getUUID("Mate") : null;
        mateDead = tag.getBoolean("MateDead");
        flying = tag.getBoolean("Flying");
        shield = tag.getBoolean("Shield") ? new DragonRules.Shield() : null;
        smokeUntil = tag.getLong("Smoke");
        jawUntil = tag.getLong("Jaw");
        reviveAt = tag.getLong("Revive");
        psychoAt = tag.getLong("PsychoAt");
    }
}
