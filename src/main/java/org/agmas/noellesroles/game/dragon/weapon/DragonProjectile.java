package org.agmas.noellesroles.game.dragon.weapon;

import io.wifi.starrailexpress.game.GameUtils;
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
import org.agmas.noellesroles.game.command_block.CommandBlockThrownEntity;
import org.agmas.noellesroles.game.dragon.DragonData;
import org.agmas.noellesroles.init.ModEntities;

/** 只同步弹种和原版实体位置、朝向；飞行轨迹的粒子在跟踪该实体的客户端生成。 */
public final class DragonProjectile extends Entity {
    private static final byte SPEAR = 0, LARGE_SPEAR = 1, FIREBALL = 2;
    private static final EntityDataAccessor<Byte> KIND = SynchedEntityData.defineId(
            DragonProjectile.class, EntityDataSerializers.BYTE);
    private ServerPlayer owner;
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
        shot.expires = level.getGameTime() + 80;
        shot.entityData.set(KIND, fireball ? FIREBALL : psycho ? LARGE_SPEAR : SPEAR);
        // 以骑手实际视线为准，不叠加坐骑或飞行速度，也不跳过眼前的第一段碰撞。
        shot.setPos(owner.getEyePosition());
        shot.aim(owner.getLookAngle().scale(fireball ? 1.55 : CommandBlockThrownEntity.SPEAR_SPEED));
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
        if (owner == null || owner.level() != level || level.getGameTime() >= expires
                || !DragonWeapons.canShoot(owner, fireball())) {
            discard();
            return;
        }
        Vec3 from = position();
        Vec3 to = from.add(getDeltaMovement());
        if (!level.hasChunkAt(BlockPos.containing(to)) || level.isOutsideBuildHeight(BlockPos.containing(to))) {
            discard();
            return;
        }
        // 用同一半径对方块碰撞形状和玩家作线段扫掠，距离相同则优先撞墙。
        double radius = fireball() ? 0.3 : 0.2 * scaleFactor();
        AABB sweep = new AABB(from, to).inflate(radius);
        Vec3 hit = null;
        ServerPlayer direct = null;
        for (var shape : level.getBlockCollisions(this, sweep)) {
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
        if (hit != null) {
            discard();
            DragonWeapons.impact(owner, fireball(), hit, direct);
            return;
        }
        setPos(to);
        if (!fireball()) aim(getDeltaMovement().add(0, -0.03, 0));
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
