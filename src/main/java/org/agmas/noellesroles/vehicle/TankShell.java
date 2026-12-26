package org.agmas.noellesroles.vehicle;

import io.wifi.starrailexpress.api.mirror.MirrorCopies;
import io.wifi.starrailexpress.content.entity.GrenadeEntity;
import io.wifi.starrailexpress.event.TargetingEvents;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.training.TrainingRules;
import io.wifi.starrailexpress.util.ParticleFx;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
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
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.modes.biohazard.BiohazardVehicles;
import org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSessions;

import java.util.UUID;

import static org.agmas.noellesroles.vehicle.VehicleSpec.Setting.*;

/** 炮弹保存发射时的伤害参数，命中后产生冲击波并结算虚拟生命和车损，不破坏地图。 */
public final class TankShell extends ThrowableItemProjectile {
    public static final ResourceLocation BLAST_FX = Noellesroles.id("tank_shell_blast");
    private UUID source;
    private int center, edge;
    private boolean inRound;
    private UUID protectedAircraft;

    public TankShell(EntityType<? extends TankShell> type, Level level) { super(type, level); }
    @Override protected Item getDefaultItem() { return Vehicles.AMMO; }
    @Override protected double getDefaultGravity() { return TankControl.SHELL_GRAVITY; }

    // 按已配置的实体追踪范围显示，避免开镜时在原版小投掷物的 64 格界限突然消失。
    @Override public boolean shouldRenderAtSqrDistance(double distance) {
        double range = getType().clientTrackingRange() * 16.0;
        return distance < range * range;
    }

    void launch(ServerPlayer owner, VehicleEntity tank, Vec3 muzzle, Vec3 direction) {
        launch(owner, tank.getUUID(), muzzle, direction, tank.spec().get(SHELL_CENTER), tank.spec().get(SHELL_EDGE));
    }

    public void launchGunship(ServerPlayer owner, VehicleEntity helicopter, Vec3 muzzle, Vec3 direction) {
        launch(owner, helicopter.getUUID(), muzzle, direction, helicopter.spec().get(SHELL_CENTER), helicopter.spec().get(SHELL_EDGE));
        protectedAircraft = helicopter.getUUID();
    }

    public void launchRpg(ServerPlayer owner, Vec3 muzzle, Vec3 direction) {
        var rocket = Vehicles.AMMO.getDefaultInstance();
        rocket.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(1));
        setItem(rocket);
        boolean bio = BiohazardSessions.active(owner.serverLevel()) != null;
        int center = bio ? BiohazardVehicles.RPG_BIO_CENTER : SHELL_CENTER.initial;
        int edge = bio ? BiohazardVehicles.RPG_BIO_EDGE : SHELL_EDGE.initial;
        launch(owner, owner.getRootVehicle().getUUID(), muzzle, direction, center, edge);
    }

    // 发射时固定来源和伤害，射手换座、下车或切换物品不改变飞行中的弹药。
    private void launch(ServerPlayer owner, UUID source, Vec3 muzzle, Vec3 direction, int center, int edge) {
        setOwner(owner);
        this.source = source;
        this.center = center;
        this.edge = Math.min(center, edge);
        inRound = GameUtils.isGameRunning(level());
        setPos(muzzle);
        shoot(direction.x, direction.y, direction.z, TankControl.SHELL_SPEED, 0);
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
                || shooter.level() != level() || !TrainingRules.canInteract(shooter, this)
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
        if (level().isClientSide || isRemoved() || !(getOwner() instanceof ServerPlayer shooter)) return;
        Vec3 point = impact(hit);
        VehicleGunfire.Hit carHit = null;
        // 炮弹穿过门窗命中乘员时仍按车体直击处理，不能绕过车壳再对乘员直接爆炸。
        if (hit instanceof EntityHitResult entity && entity.getEntity().getRootVehicle() instanceof VehicleEntity target
                && !target.getUUID().equals(source) && shooter.getRootVehicle() != target) {
            carHit = new VehicleGunfire.Hit(target, point, VehiclePart.at(target.local(point), target.model()));
        }
        explode(point, shooter, carHit);
    }

    public static int damageAt(double distance, int center, int edge) {
        if (distance > 4) return 0;
        if (distance <= 2) return center;
        return (int) Math.round(Mth.lerp((distance - 2) / 2, center, edge));
    }

    private void explode(Vec3 at, ServerPlayer shooter, VehicleGunfire.Hit direct) {
        if (isRemoved() || !(level() instanceof ServerLevel level)) return;
        discard();
        ParticleFx.sendCustom(level, BLAST_FX, at);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 3, .85f);
        // 先结算车损，避免近距离自伤淘汰射手后漏算溅射。车体命中不改变发射器的冷却。
        if (direct != null && direct.target() instanceof VehicleEntity target) {
            VehicleCombat.hitVehicle(target, direct.part(), shooter, center, false);
        }
        var area = new AABB(at, at).inflate(TankBlast.RADIUS + .01);
        Vec3 outside = at.subtract(getDeltaMovement().normalize().scale(.002));
        for (VehicleEntity car : level.getEntitiesOfClass(VehicleEntity.class, area)) {
            if (car.getUUID().equals(protectedAircraft) || direct != null && direct.target() == car || MirrorCopies.isCopy(car)
                    || !TargetingEvents.ALLOW_GUN_TARGET.invoker().allow(shooter, car)
                    || !GrenadeEntity.hasExplosionLineOfSight(level, outside, car)) continue;
            int amount = damageAt(car.position().distanceTo(at), center, edge);
            if (amount > 0) VehicleCombat.hitVehicle(car, VehiclePart.at(car.local(at), car.model()), shooter, amount, false);
        }
        TankBlast.apply(level, area, at, getDeltaMovement(), shooter, center, edge);
    }
}
