package io.wifi.starrailexpress.content.entity;

import io.wifi.starrailexpress.content.entity.no_water_influenced.NoHeavyWaterInfluencedThrowableItemProjectile;
import io.wifi.starrailexpress.index.TMMEntities;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public class PhasePearlEntity extends NoHeavyWaterInfluencedThrowableItemProjectile {
    private static final float TRAIL_PARTICLE_SCALE = 0.85F;
    private static final float BURST_PARTICLE_SCALE = 1.15F;

    public PhasePearlEntity(EntityType<? extends PhasePearlEntity> entityType, Level level) {
        super(entityType, level);
    }

    public PhasePearlEntity(Level level, LivingEntity owner) {
        super(TMMEntities.PHASE_PEARL, owner, level);
    }

    @Override
    protected Item getDefaultItem() {
        return TMMItems.PHASE_PEARL;
    }

    @Override
    public void tick() {
        double prevX = this.getX();
        double prevY = this.getY();
        double prevZ = this.getZ();
        super.tick();
        if (this.level().isClientSide && !this.isRemoved()) {
            spawnClientTrail(prevX, prevY, prevZ, this.getX(), this.getY(), this.getZ());
        }
    }

    private void spawnClientTrail(double prevX, double prevY, double prevZ, double x, double y, double z) {
        int steps = 4;
        for (int i = 0; i < steps; i++) {
            float t = i / (float) steps;
            double px = Mth.lerp(t, prevX, x);
            double py = Mth.lerp(t, prevY, y);
            double pz = Mth.lerp(t, prevZ, z);
            float hue = (this.tickCount * 0.085F + i * 0.03F + (this.getId() & 15) * 0.0625F) % 1.0F;
            Vector3f color = hsvToVector(hue, 0.9F, 1.0F);
            this.level().addParticle(
                    new DustParticleOptions(color, TRAIL_PARTICLE_SCALE),
                    px + (this.random.nextDouble() - 0.5) * 0.06,
                    py + (this.random.nextDouble() - 0.5) * 0.06,
                    pz + (this.random.nextDouble() - 0.5) * 0.06,
                    0.0, 0.0, 0.0);
        }
        this.level().addParticle(
                ParticleTypes.PORTAL,
                x + (this.random.nextDouble() - 0.5) * 0.12,
                y + (this.random.nextDouble() - 0.5) * 0.12,
                z + (this.random.nextDouble() - 0.5) * 0.12,
                (this.random.nextDouble() - 0.5) * 0.15,
                (this.random.nextDouble() - 0.5) * 0.15,
                (this.random.nextDouble() - 0.5) * 0.15);
        if (this.tickCount % 2 == 0) {
            this.level().addParticle(ParticleTypes.END_ROD, x, y, z, 0.0, 0.0, 0.0);
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        result.getEntity().hurt(this.damageSources().thrown(this, this.getOwner()), 0.0F);
    }

    @Override
    protected void onHit(HitResult hitResult) {
        super.onHit(hitResult);
        if (this.isRemoved() || !(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        Vec3 impact = this.position();
        spawnImpactBurst(serverLevel, impact);

        Entity owner = this.getOwner();
        if (owner != null && owner.isAlive() && owner.level() == serverLevel && !owner.isRemoved()) {
            boolean canTeleport = true;
            if (owner instanceof ServerPlayer serverPlayer) {
                canTeleport = serverPlayer.connection.isAcceptingMessages() && !serverPlayer.isSleeping();
            }
            if (canTeleport) {
                if (owner.isPassenger()) {
                    owner.dismountTo(impact.x, impact.y, impact.z);
                } else {
                    owner.teleportTo(impact.x, impact.y, impact.z);
                }
                owner.resetFallDistance();
                serverLevel.playSound(null, impact.x, impact.y, impact.z,
                        SoundEvents.PLAYER_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.0F);
            }
        }
        this.discard();
    }

    private void spawnImpactBurst(ServerLevel level, Vec3 pos) {
        for (int i = 0; i < 16; i++) {
            float hue = i / 16.0F;
            Vector3f color = hsvToVector(hue, 0.9F, 1.0F);
            double angle = (Math.PI * 2.0 * i) / 16.0;
            double ox = Math.cos(angle) * 0.35;
            double oz = Math.sin(angle) * 0.35;
            level.sendParticles(
                    new DustParticleOptions(color, BURST_PARTICLE_SCALE),
                    pos.x + ox, pos.y + 0.15, pos.z + oz,
                    1, 0.12, 0.18, 0.12, 0.02);
        }
        level.sendParticles(ParticleTypes.PORTAL, pos.x, pos.y + 0.3, pos.z, 24, 0.25, 0.35, 0.25, 0.5);
    }

    public static Vector3f hsvToVector(float hue, float saturation, float value) {
        int rgb = Mth.hsvToRgb(Mth.frac(hue), saturation, value);
        float r = ((rgb >> 16) & 0xFF) / 255.0F;
        float g = ((rgb >> 8) & 0xFF) / 255.0F;
        float b = (rgb & 0xFF) / 255.0F;
        return new Vector3f(r, g, b);
    }
}
