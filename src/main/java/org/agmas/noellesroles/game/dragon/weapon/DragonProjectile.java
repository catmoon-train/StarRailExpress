package org.agmas.noellesroles.game.dragon.weapon;

import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.ParticleFx;
import org.agmas.noellesroles.Noellesroles;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.dragon.DragonFlight;
import org.agmas.noellesroles.game.dragon.DragonData;
import org.agmas.noellesroles.init.ModEntities;

/** 只同步弹种和原版实体位置、朝向；飞行轨迹的粒子在跟踪该实体的客户端生成。 */
public final class DragonProjectile extends Entity {
    private static final byte SPEAR = 0, LARGE_SPEAR = 1, FIREBALL = 2;
    private static final EntityDataAccessor<Byte> KIND = SynchedEntityData.defineId(
            DragonProjectile.class, EntityDataSerializers.BYTE);
    private ServerPlayer owner;
    private long launchTick;
    private long expires;

    public DragonProjectile(EntityType<?> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    static boolean launch(ServerPlayer owner, boolean fireball, boolean psycho) {
        ServerLevel level = owner.serverLevel();
        DragonProjectile shot = new DragonProjectile(ModEntities.DRAGON_PROJECTILE, level);
        shot.owner = owner;
        shot.launchTick = level.getGameTime();
        // 石矛提速到每刻 6 格，缩短存活时间，射程仍约 148 格。
        shot.expires = level.getGameTime() + (fireball ? 80 : 25);
        shot.entityData.set(KIND, fireball ? FIREBALL : psycho ? LARGE_SPEAR : SPEAR);
        // 原版使用物品包会先更新投掷者朝向，石矛不继承坐骑速度，也不受重力影响。
        Vec3 origin = owner.getEyePosition();
        if (!fireball && DragonFlight.riding(owner)) {
            origin = DragonFlight.aimOrigin(owner, origin, owner.getXRot(), owner.getYRot());
        }
        shot.setPos(origin);
        shot.aim(owner.getLookAngle().scale(fireball ? 1.55 : 6));
        shot.yRotO = shot.getYRot();
        shot.xRotO = shot.getXRot();
        if (!level.addFreshEntity(shot)) return false;
        level.playSound(null, owner.getX(), owner.getY(), owner.getZ(),
                fireball ? SoundEvents.GHAST_SHOOT : SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 0.9F, 0.8F);
        return true;
    }

    private void aim(Vec3 velocity) {
        setDeltaMovement(velocity);
        setYRot((float) (Mth.atan2(velocity.x, velocity.z) * Mth.RAD_TO_DEG));
        setXRot((float) (Mth.atan2(velocity.y, velocity.horizontalDistance()) * Mth.RAD_TO_DEG));
    }

    boolean fireball() { return entityData.get(KIND) == FIREBALL; }
    float scaleFactor() { return entityData.get(KIND) == LARGE_SPEAR ? 2.0F : 1.0F; }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) {
            trail();
            return;
        }
        if (owner == null || owner.level() != level
                || !DragonWeapons.canShoot(owner, fireball())) {
            discard();
            return;
        }
        Vec3 from = position();
        Vec3 to = from.add(getDeltaMovement());
        if (level.getGameTime() >= expires || !level.hasChunkAt(BlockPos.containing(to))
                || level.isOutsideBuildHeight(BlockPos.containing(to))) {
            if (fireball()) DragonWeapons.impact(owner, true, from, null);
            else DragonWeapons.spearMiss(owner, launchTick);
            discard();
            return;
        }
        // 石矛优先撞墙；火球只检测玩家，沿途的破坏仅在客户端表现。
        double radius = fireball() ? 0.3 : 0.2 * scaleFactor();
        AABB sweep = new AABB(from, to).inflate(radius);
        Vec3 hit = null;
        ServerPlayer direct = null;
        if (!fireball()) for (var shape : level.getBlockCollisions(this, sweep)) {
            for (AABB box : shape.toAabbs()) {
                Vec3 point = contact(box.inflate(radius), from, to);
                if (point != null && (hit == null || from.distanceToSqr(point) < from.distanceToSqr(hit))) hit = point;
            }
        }
        for (ServerPlayer target : level.getEntitiesOfClass(ServerPlayer.class, sweep)) {
            if (target == owner || owner.isPassengerOfSameVehicle(target) || !GameUtils.isPlayerAliveAndSurvival(target)) continue;
            Vec3 point = contact(target.getBoundingBox().inflate(radius), from, to);
            if (point != null && (hit == null || from.distanceToSqr(point) < from.distanceToSqr(hit))) {
                hit = point;
                direct = DragonData.isEnemy(target) ? target : null;
            }
        }
        if (fireball()) {
            Vec3 end = hit == null ? to : hit;
            if (level.getBlockStates(new AABB(from, end).inflate(1.25)).anyMatch(state -> !state.isAir())) {
                Vec3 delta = end.subtract(from);
                ParticleFx.sendCustom(level, Noellesroles.id("dragon_tunnel"), from, 60,
                        (float) delta.x, (float) delta.y, (float) delta.z);
            }
        }
        if (hit != null) {
            boolean ball = fireball();
            discard();
            DragonWeapons.impact(owner, ball, hit, direct);
            // 撞墙或擦过非敌人都不算击中目标，石矛冷却按未命中结算。
            if (!ball && direct == null) DragonWeapons.spearMiss(owner, launchTick);
            return;
        }
        setPos(to);
    }

    private static Vec3 contact(AABB box, Vec3 from, Vec3 to) {
        return box.contains(from) ? from : box.clip(from, to).orElse(null);
    }

    private void trail() {
        Vec3 velocity = getDeltaMovement();
        int count = fireball() ? 6 : 3;
        for (int i = 0; i < count; i++) {
            Vec3 at = position().subtract(velocity.scale((double) i / count));
            double drift = fireball() ? 0.035 : 0.01 * scaleFactor();
            level().addParticle(fireball() ? ParticleTypes.FLAME : ParticleTypes.CRIT, at.x, at.y, at.z,
                    random.nextGaussian() * drift, random.nextGaussian() * drift, random.nextGaussian() * drift);
        }
        if (fireball()) level().addParticle(ParticleTypes.SMOKE, getX(), getY(), getZ(), 0, 0.025, 0);
    }

    @Override
    public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(2.5); }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) { builder.define(KIND, SPEAR); }

    // 局内短命实体，不随区块保存。
    @Override
    public boolean shouldBeSaved() { return false; }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
