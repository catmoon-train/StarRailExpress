package org.agmas.noellesroles.game.roles.neutral.cockroach;

import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.api.visual.SouthernCockroachVisualState;
import org.agmas.noellesroles.role_data.neutral.CockroachRoleData;

/** 俯冲和附着由同一个职业实例维护，只有本次目标无法伤害施法者。 */
public final class CockroachPounce {
    private static final int ATTACH_TICKS = 10 * 20;
    private ServerPlayer target;
    private int diveTicks;
    private int elapsed;
    private boolean attached;
    private double angle;
    private double height;
    private int side;
    private int vertical;
    private MobEffectInstance ownSlow;

    public static boolean protects(Player victim, Entity attacker) {
        if (!(attacker instanceof ServerPlayer)) return false;
        var data = CockroachRole.data(victim);
        return data != null && data.pounce.target == attacker;
    }

    boolean start(ServerPlayer player, ServerPlayer host) {
        if (target != null || host == player || SouthernCockroachVisualState.seesAttachedCostume(host)) return false;
        target = host;
        diveTicks = elapsed = side = vertical = 0;
        player.stopFallFlying();
        return true;
    }

    void input(CockroachInput input) {
        side = Integer.signum(input.side());
        vertical = Integer.signum(input.vertical());
    }

    public void tick(ServerPlayer player, CockroachRoleData data) {
        if (target == null) return;
        if (target.isRemoved() || target.isSpectator() || target.level() != player.level()
                || !GameUtils.isPlayerAliveAndSurvival(target)) {
            clear(player);
            return;
        }
        if (!attached) {
            dive(player, data);
            return;
        }
        if (player.getVehicle() != target) {
            clear(player);
            return;
        }
        angle -= side * 0.13;
        height = Math.clamp(height + vertical * 0.04, 0.0, 1.0);
        follow(player);
        elapsed++;
        if (elapsed % 20 == 0) {
            transferOne(player, data);
            if (elapsed < ATTACH_TICKS) data.sync();
        }
        if (elapsed >= ATTACH_TICKS) clear(player);
        else if (!target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)) slow();
    }

    private void dive(ServerPlayer player, CockroachRoleData data) {
        var box = target.getBoundingBox();
        Vec3 delta = box.getCenter().subtract(player.getBoundingBox().getCenter());
        if (player.getBoundingBox().inflate(0.08).intersects(box)) {
            if (SouthernCockroachVisualState.seesAttachedCostume(target)) {
                clear(player);
                return;
            }
            if (player.isPassenger() || target.isVehicle() || !player.startRiding(target, true)) {
                clear(player);
                return;
            }
            attached = true;
            angle = Math.atan2(-delta.z, -delta.x);
            height = 0.55;
            SouthernCockroachVisualState.setSkillAttached(target, true);
            data.setCrawling(true);
            slow();
            follow(player);
            target.connection.send(new ClientboundSetPassengersPacket(target));
            return;
        }
        if (++diveTicks > 12 || !player.hasLineOfSight(target)) {
            clear(player);
            return;
        }
        Vec3 step = delta.normalize().scale(Math.min(0.85, delta.length()));
        if (!move(player, player.position().add(step))) clear(player);
    }

    private void slow() {
        if (target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)) return;
        ownSlow = new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ATTACH_TICKS - elapsed, 0, false, false, true);
        target.addEffect(ownSlow);
    }

    /** 只同步相对挂点，宿主的移动由原版乘客系统在两端跟随。 */
    private void follow(ServerPlayer player) {
        var box = target.getBoundingBox();
        double dx = Math.cos(angle), dz = Math.sin(angle);
        double extent = Math.max(Math.abs(dx), Math.abs(dz));
        double x = dx / extent * (box.getXsize() + player.getBbWidth()) / 2;
        double z = dz / extent * (box.getZsize() + player.getBbWidth()) / 2;
        double y = height * Math.max(0, box.getYsize() - player.getBbHeight());
        // 贴墙时逐步收回，避免在边缘和宿主中心之间来回跳动。
        for (int i = 8; i >= 0; i--) {
            Vec3 offset = new Vec3(x * i / 8, y, z * i / 8);
            var next = player.getBoundingBox().move(target.position().add(offset).subtract(player.position()));
            if (player.level().getBlockCollisions(player, next).iterator().hasNext()) continue;
            ((SouthernCockroachVisualState.Accessor) target).southernCockroach$setOffset(offset.toVector3f());
            player.fallDistance = 0;
            target.positionRider(player);
            return;
        }
    }

    private static boolean move(ServerPlayer player, Vec3 destination) {
        var next = player.getBoundingBox().move(destination.subtract(player.position()));
        if (player.level().getBlockCollisions(player, next).iterator().hasNext()) return false;
        player.fallDistance = 0;
        player.setDeltaMovement(Vec3.ZERO);
        if (player.distanceToSqr(destination) > 1.0E-8) {
            player.connection.teleport(destination.x, destination.y, destination.z, player.getYRot(), player.getXRot());
        }
        return true;
    }

    private void transferOne(ServerPlayer player, CockroachRoleData data) {
        var from = SREPlayerShopComponent.KEY.get(target);
        var to = SREPlayerShopComponent.KEY.get(player);
        if (from.balance <= 0 || to.balance == Integer.MAX_VALUE) return;
        // 两侧同步转账，避开普通收入的税收、加成和禁收规则。
        from.balance--;
        to.balance++;
        from.sync();
        to.sync();
        data.addGrowthCoin(player);
    }

    public void clear(ServerPlayer player) {
        if (target == null) return;
        if (attached) {
            if (player.getVehicle() == target) player.stopRiding();
            if (!target.isRemoved()) target.connection.send(new ClientboundSetPassengersPacket(target));
            SouthernCockroachVisualState.setSkillAttached(target, false);
            var current = target.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            if (current != null && current == ownSlow && current.getAmplifier() == 0
                    && current.getDuration() <= ATTACH_TICKS - elapsed + 1) {
                target.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
            }
            var data = CockroachRole.data(player);
            if (data != null && data.pounce == this) data.setCrawling(false);
        }
        attached = false;
        ownSlow = null;
        target = null;
    }

    public int remainingSeconds() {
        return attached ? (ATTACH_TICKS - elapsed + 19) / 20 : 0;
    }
}
