package org.agmas.noellesroles.vehicle;

import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.event.OnPlayerDeathWithBody;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMEntities;
import io.wifi.starrailexpress.training.TrainingRules;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSessions;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;

/** 炮弹冲击波。死亡时沿用受击点的冲量，不能按尸体偏移后的出生位置重新计算。 */
final class TankBlast {
    static final double RADIUS = 4;
    private record Impact(ServerPlayer victim, Vec3 velocity) {}
    private static final ThreadLocal<Impact> RESOLVING = new ThreadLocal<>();

    static void register() {
        OnPlayerDeathWithBody.EVENT.register((victim, killer, reason, body) -> {
            Impact hit = RESOLVING.get();
            if (hit != null && hit.victim == victim && body != null && !body.isRemoved()
                    && GameConstants.DeathReasons.GRENADE.equals(reason)) {
                launch(body, hit.velocity);
            }
        });
    }

    static void apply(ServerLevel level, AABB area, Vec3 at, Vec3 incoming, ServerPlayer shooter, int center, int edge) {
        // 先处理爆炸前已有的尸体，避免本发刚生成的尸体受到两次冲击。拖拽和伪装中的实体不接管。
        for (PlayerBodyEntity body : level.getEntitiesOfClass(PlayerBodyEntity.class, area)) {
            if (body.getType() != TMMEntities.PLAYER_BODY || body.isNoGravity() || body.isPassenger()
                    || body.position().distanceToSqr(at) > RADIUS * RADIUS || !TrainingRules.canInteract(shooter, body)) continue;
            if (TrainingRules.isTrainingServer(level.getServer()) && (body.getPlayerUuid() == null
                    || !(level.getPlayerByUUID(body.getPlayerUuid()) instanceof ServerPlayer owner)
                    || !TrainingRules.canInteract(shooter, owner))) continue;
            launch(body, impulse(body.position().subtract(at), incoming));
        }
        var bio = BiohazardSessions.active(level);
        for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, area)) {
            // 乘员已经由上方的载具耐久结算处理；爆炸不再扣除乘员生命，也不会把幸存乘员掀出车外。
            if (player.getRootVehicle() instanceof VehicleEntity) continue;
            if (!player.isAlive() || player.isSpectator() || player.isCreative() || !GameUtils.isPlayerAliveAndSurvival(player)
                    || !TrainingRules.canInteract(shooter, player) || bio != null && bio.isTransforming(player.getUUID())) continue;
            if (bio != null && shooter != null) {
                var shooterState = bio.state(shooter.getUUID());
                var victimState = bio.state(player.getUUID());
                if (shooterState != null && victimState != null
                        && shooterState.faction.isHumanAligned() && victimState.faction.isHumanAligned()) continue;
            }
            Vec3 offset = player.position().subtract(at);
            if (offset.lengthSqr() > RADIUS * RADIUS) continue;
            Vec3 velocity = impulse(offset, incoming);
            int amount = TankShell.damageAt(offset.length(), center, edge);
            if (amount > 0) {
                // GameMode 在主线程同步生成尸体。只在这名受害者的伤害调用内传递冲量，避免影响同刻其他死亡。
                Impact previous = RESOLVING.get();
                RESOLVING.set(new Impact(player, velocity));
                try {
                    if (bio != null) bio.applyVirtualDamage(player, shooter, amount, GameConstants.DeathReasons.GRENADE, false, false);
                    else DreamHealthComponent.KEY.get(player).hurt(shooter, amount, GameConstants.DeathReasons.GRENADE);
                } finally {
                    if (previous == null) RESOLVING.remove();
                    else RESOLVING.set(previous);
                }
            }
            if (player.level() != level || !player.isAlive() || player.isSpectator() || !GameUtils.isPlayerAliveAndSurvival(player)
                    || bio != null && bio.isTransforming(player.getUUID())) continue;
            if (player.getVehicle() instanceof VehicleEntity) player.stopRiding();
            launch(player, velocity);
        }
    }

    static Vec3 impulse(Vec3 offset, Vec3 incoming) {
        double force = Math.max(0, 1 - offset.length() / RADIUS);
        Vec3 axis = offset.horizontalDistanceSqr() < .0001 ? incoming : offset;
        Vec3 away = new Vec3(axis.x, 0, axis.z).normalize();
        return away.scale(.32 + force * 1.04).add(0, .35 + force * .56, 0);
    }

    private static void launch(LivingEntity target, Vec3 velocity) {
        target.setOnGround(false);
        target.setDeltaMovement(velocity);
        target.hasImpulse = true;
        target.hurtMarked = true;
    }
}
