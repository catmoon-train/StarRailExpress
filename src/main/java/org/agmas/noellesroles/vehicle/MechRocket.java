package org.agmas.noellesroles.vehicle;

import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.network.packet.CustomParticleS2CPayload.Entry;
import io.wifi.starrailexpress.util.ParticleFx;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.UUID;

/** 直飞火箭。只扫掠本刻位移，既不调用原版爆炸，也不触发方块的投掷物命中回调。 */
public final class MechRocket extends Projectile {
    public static final double RADIUS = 3.6;
    private static final float SPEED = 2.25f;
    private UUID source;
    private int slot, damage;
    private long expires;
    private boolean inRound;

    public MechRocket(EntityType<? extends MechRocket> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    // 原版 Projectile 的生成回调只设置发射者；直接从生成包还原首帧朝向和尾焰速度。
    @Override public void recreateFromPacket(ClientboundAddEntityPacket packet) {
        super.recreateFromPacket(packet);
        setDeltaMovement(packet.getXa(), packet.getYa(), packet.getZa());
    }

    @Override public boolean shouldRenderAtSqrDistance(double distance) {
        double range = getType().clientTrackingRange() * 16.0;
        return distance < range * range;
    }

    void launch(VehicleEntity car, ServerPlayer player, int slot, int damage, Vec3 muzzle, Vec3 aim) {
        setOwner(player);
        source = car.getUUID();
        this.slot = slot;
        this.damage = damage;
        inRound = GameUtils.isGameRunning(level());
        expires = level().getGameTime() + (long) (MechWeapon.ROCKET.range / SPEED);
        setPos(muzzle);
        shoot(aim.x, aim.y, aim.z, SPEED, 0);
    }

    @Override public void tick() {
        super.tick();
        if (isRemoved()) return;
        Vec3 start = position(), velocity = getDeltaMovement(), end = start.add(velocity);
        if (level().isClientSide) {
            setPos(end);
            exhaust(start, velocity);
            return;
        }
        if (!(level() instanceof ServerLevel level) || source == null || level.getGameTime() > expires
                || GameUtils.isGameRunning(level) != inRound || !level.hasChunkAt(BlockPos.containing(end))
                || !(getOwner() instanceof ServerPlayer player) || player.level() != level
                || !(level.getEntity(source) instanceof VehicleEntity car) || !MechArsenal.live(car, player)) {
            discard();
            return;
        }
        var hit = MechArsenal.trace(car, player, start, end, MechWeapon.ROCKET);
        if (hit == null) {
            setPos(end);
            return;
        }
        discard();
        // 将爆心收回到入射面前，避免贴墙命中时射线从墙内起步，误伤背面。
        Vec3 aim = velocity.normalize();
        Vec3 at = hit.point().subtract(aim.scale(Math.min(.035, start.distanceTo(hit.point()))));
        var effects = new ArrayList<Entry>();
        effects.add(Entry.at(MechArsenal.BLAST_FX, at.x, at.y, at.z, 0));
        if (MechArsenal.area(car, player, MechWeapon.ROCKET, damage, at, aim, hit, effects)) {
            MechArsenal.confirm(car, player, slot);
        }
        ParticleFx.sendCustomBatch(level, at, effects);
    }

    static int damageAt(double distance, int damage) {
        if (distance > RADIUS) return 0;
        if (distance <= 1.3) return damage;
        return Math.max(1, (int) Math.round(damage * (1 - .72 * (distance - 1.3) / (RADIUS - 1.3))));
    }

    private void exhaust(Vec3 start, Vec3 velocity) {
        // 客户端按飞行线段补齐高速尾焰，不从服务器逐刻发送粒子。
        Vec3 nozzle = start.subtract(velocity.normalize().scale(.47));
        for (int i = 0; i < 4; i++) {
            Vec3 p = nozzle.add(velocity.scale((i + 1) * .25));
            level().addParticle(i == 3 ? ParticleTypes.FLAME : ParticleTypes.SMALL_FLAME,
                    p.x, p.y, p.z, -velocity.x * .06, -velocity.y * .06, -velocity.z * .06);
        }
        level().addParticle(ParticleTypes.SMOKE, nozzle.x, nozzle.y, nozzle.z, 0, .025, 0);
        if (tickCount % 9 == 4) level().playLocalSound(getX(), getY(), getZ(),
                SoundEvents.BREEZE_SHOOT, SoundSource.PLAYERS, .48f, 1.72f, false);
    }
}
