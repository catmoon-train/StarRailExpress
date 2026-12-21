package org.agmas.noellesroles.vehicle;

import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.training.TrainingRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSessions;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;

import java.util.UUID;

import static org.agmas.noellesroles.vehicle.VehicleSpec.Setting.*;

/** 真实投射物，随弹保存发射时的伤害参数；爆炸只结算虚拟生命和车损，不破坏地图。 */
public final class TankShell extends ThrowableItemProjectile {
    private UUID source;
    private int center, edge;
    private boolean inRound;

    public TankShell(EntityType<? extends TankShell> type, Level level) { super(type, level); }
    @Override protected Item getDefaultItem() { return Vehicles.AMMO; }
    @Override protected double getDefaultGravity() { return .026; }

    void launch(ServerPlayer owner, VehicleEntity tank, Vec3 muzzle, Vec3 direction) {
        setOwner(owner);
        source = tank.getUUID();
        center = tank.spec().get(SHELL_CENTER);
        edge = Math.min(center, tank.spec().get(SHELL_EDGE));
        inRound = GameUtils.isGameRunning(level());
        setPos(muzzle);
        shoot(direction.x, direction.y, direction.z, 2.85f, 0);
    }

    @Override protected boolean canHitEntity(Entity other) {
        // 载具另按网格扫掠，不能在旋转车身外包围的空角引爆。
        return other instanceof LivingEntity && other != getOwner() && !other.getRootVehicle().getUUID().equals(source)
                && super.canHitEntity(other);
    }

    @Override public void tick() {
        if (level().isClientSide) {
            super.tick();
            level().addParticle(ParticleTypes.SMOKE, getX(), getY(), getZ(), 0, .01, 0);
            return;
        }
        if (tickCount > 100 || !(getOwner() instanceof ServerPlayer shooter) || source == null
                || GameUtils.isGameRunning(level()) != inRound || !level().hasChunkAt(BlockPos.containing(position().add(getDeltaMovement())))) {
            discard();
            return;
        }
        Vec3 start = position();
        var car = VehicleGunfire.clip(shooter, start, start.add(getDeltaMovement()));
        if (car != null && car.target() instanceof VehicleEntity target && !target.getUUID().equals(source)) {
            // 只有车体可能拦截时才预查原版命中，不能让墙后或人后的车抢先引爆。
            HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
            if (hit.getType() == HitResult.Type.MISS || start.distanceToSqr(car.point()) < start.distanceToSqr(impact(hit))) {
                explode(car.point(), shooter, car);
                return;
            }
        }
        super.tick();
    }

    private Vec3 impact(HitResult hit) {
        // 1.21.1 的实体命中结果返回目标脚下坐标，重新取同一条弹道与受击面的交点。
        if (!(hit instanceof EntityHitResult entity)) return hit.getLocation();
        AABB box = entity.getEntity().getBoundingBox().inflate(.3f);
        return box.clip(position(), position().add(getDeltaMovement())).orElse(position());
    }

    @Override protected void onHit(HitResult hit) {
        if (!level().isClientSide && !isRemoved() && getOwner() instanceof ServerPlayer shooter) explode(impact(hit), shooter, null);
    }

    public static int damageAt(double distance, int center, int edge) {
        if (distance > 4) return 0;
        if (distance <= 2) return center;
        return (int) Math.round(Mth.lerp((distance - 2) / 2, center, edge));
    }

    private void explode(Vec3 at, ServerPlayer shooter, VehicleGunfire.Hit direct) {
        if (isRemoved() || !(level() instanceof ServerLevel level)) return;
        discard();
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, at.x, at.y, at.z, 1, 0, 0, 0, 0);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 3, .85f);
        // 主炮有自己的装填周期，不能缩短炮手手持物的冷却。
        if (direct != null && direct.target() instanceof VehicleEntity target) {
            VehicleCombat.hitVehicle(target, direct.part(), shooter, center, false);
        }
        var bio = BiohazardSessions.active(level);
        var area = new AABB(at, at).inflate(4.01);
        for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, area)) {
            if (!player.isAlive() || player.isSpectator() || player.isCreative() || !GameUtils.isPlayerAliveAndSurvival(player)
                    || !TrainingRules.canInteract(shooter, player)) continue;
            int amount = damageAt(player.position().distanceTo(at), center, edge);
            if (amount <= 0) continue;
            if (bio != null) bio.applyVirtualDamage(player, shooter, amount, GameConstants.DeathReasons.GRENADE, false, false);
            else DreamHealthComponent.KEY.get(player).hurt(shooter, amount, GameConstants.DeathReasons.GRENADE);
        }
        for (VehicleEntity car : level.getEntitiesOfClass(VehicleEntity.class, area)) {
            if (direct != null && direct.target() == car) continue;
            int amount = damageAt(car.position().distanceTo(at), center, edge);
            if (amount > 0) VehicleCombat.hitVehicle(car, VehiclePart.at(car.local(at), car.model()), shooter, amount, false);
        }
    }
}
