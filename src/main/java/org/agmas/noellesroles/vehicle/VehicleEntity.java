package org.agmas.noellesroles.vehicle;

import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

import static org.agmas.noellesroles.vehicle.VehicleSpec.Setting.*;

/** 不交给原版客户端控车包：司机只发送按键，服务端计算位移和碰撞。 */
public final class VehicleEntity extends Entity {
    public static final int IGNITION = 16, LIGHTS = 32, BEACON = 64, SIREN = 128, BRAKING = 256,
            SIGNAL_L = 512, SIGNAL_R = 1024, PARK = 2048, HORN = 4096;
    private static final EntityDataAccessor<CompoundTag> CONFIG = tag(), WEAR = tag(), RIDERS = tag();
    private static final EntityDataAccessor<Integer> FLAGS = integer(), FUSE = integer(), BROKEN = integer();
    private static final EntityDataAccessor<Float> HP = number(), LITRES = number(), VELOCITY = number(), STEER = number();
    private static EntityDataAccessor<CompoundTag> tag() { return SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.COMPOUND_TAG); }
    private static EntityDataAccessor<Integer> integer() { return SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.INT); }
    private static EntityDataAccessor<Float> number() { return SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.FLOAT); }

    private VehicleSpec spec = new VehicleSpec();
    private final DriveTrain drive = new DriveTrain();
    private int keys, lastInput, nextAction, nextHorn, nextImpact, nextSkid, pendingSeat = -1;
    private final int[] closeAt = new int[4];
    private UUID ignitedBy;
    private double targetX, targetY, targetZ;
    private float targetYaw;
    private int lerp;
    public final float[] doorAngles = new float[4];
    public float wheelAngle, lastWheelAngle, previousSteer;

    public VehicleEntity(EntityType<? extends VehicleEntity> type, Level level) {
        super(type, level);
        blocksBuilding = true;
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(CONFIG, new CompoundTag()).define(WEAR, new CompoundTag()).define(RIDERS, new CompoundTag());
        b.define(HP, 120f).define(LITRES, 40f).define(FLAGS, 0).define(FUSE, 0).define(BROKEN, 0);
        b.define(VELOCITY, 0f).define(STEER, 0f);
    }

    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key == CONFIG) spec = VehicleSpec.read(entityData.get(CONFIG));
    }

    public void configure(VehicleSpec next) {
        entityData.set(CONFIG, next.save());
        entityData.set(HP, (float) next.get(HEALTH));
        entityData.set(LITRES, (float) Math.min(next.get(INITIAL), next.get(TANK)));
        entityData.set(WEAR, new CompoundTag());
        entityData.set(BROKEN, 0);
        entityData.set(FLAGS, 0);
        entityData.set(FUSE, 0);
        ignitedBy = null;
        setBoundingBox(makeBoundingBox());
    }

    public VehicleSpec spec() { return spec; }
    public float health() { return entityData.get(HP); }
    public float speed() { return entityData.get(VELOCITY); }
    public float steering() { return entityData.get(STEER); }
    public int fuse() { return entityData.get(FUSE); }
    public int flags() { return entityData.get(FLAGS); }
    public boolean active(int flag) { return (flags() & flag) != 0; }
    public int broken() { return entityData.get(BROKEN); }
    public boolean broken(VehiclePart part) { return (broken() & part.bit()) != 0; }
    public float remaining(VehiclePart part) { return Math.max(0, spec.limit(part) - entityData.get(WEAR).getFloat(part.key)); }
    public boolean usesFuel() { return spec.enabled(FUEL); }
    public float fuel() { return entityData.get(LITRES); }
    public float capacity() { return spec.get(TANK); }
    public boolean canRefuel() { return isAlive() && fuse() == 0 && usesFuel() && Math.abs(speed()) < .02 && fuel() < capacity() - .0001f; }
    public float refuel(float litres) {
        if (level().isClientSide || !canRefuel() || !Float.isFinite(litres) || litres <= 0) return 0;
        float added = Math.min(litres, capacity() - fuel());
        entityData.set(LITRES, fuel() + added);
        sound("pump");
        return added;
    }

    private void flag(int bit, boolean on) {
        entityData.set(FLAGS, on ? flags() | bit : flags() & ~bit);
    }

    private void sound(String id) {
        level().playSound(null, getX(), getY(), getZ(), Vehicles.SOUNDS.get(id), SoundSource.NEUTRAL, 1, 1);
    }

    private void engine(boolean on) {
        if (on && (fuse() > 0 || usesFuel() && fuel() <= 0)) return;
        if (on != active(IGNITION)) sound(on ? "start" : "stop");
        flag(IGNITION, on);
    }

    private void door(int i, boolean open, boolean automatic) {
        if (broken(VehiclePart.DOORS[i]) && !open) { closeAt[i] = 0; return; }
        int bit = 1 << i;
        if (active(bit) != open) sound(open ? "door_open" : "door_close");
        flag(bit, open);
        closeAt[i] = automatic && open && spec.enabled(AUTO_CLOSE) ? tickCount + 15 : 0;
    }

    public int seat(Entity rider) {
        CompoundTag seats = entityData.get(RIDERS);
        for (int i = 0; i < spec.get(SEATS); i++) {
            String key = String.valueOf(i);
            if (seats.hasUUID(key) && rider.getUUID().equals(seats.getUUID(key))) return i;
        }
        return -1;
    }

    private int freeSeat(int preferred) {
        CompoundTag seats = entityData.get(RIDERS);
        if (preferred >= 0 && preferred < spec.get(SEATS) && !seats.contains(Integer.toString(preferred))) return preferred;
        for (int i = 0; i < spec.get(SEATS); i++) if (!seats.contains(Integer.toString(i))) return i;
        return -1;
    }

    @Override protected boolean canAddPassenger(Entity rider) {
        return rider instanceof Player && (level().isClientSide || fuse() == 0 && freeSeat(-1) >= 0);
    }

    @Override protected void addPassenger(Entity rider) {
        super.addPassenger(rider);
        if (level().isClientSide) return;
        int i = freeSeat(pendingSeat);
        if (i < 0) return;
        CompoundTag seats = entityData.get(RIDERS).copy();
        seats.putUUID(Integer.toString(i), rider.getUUID());
        entityData.set(RIDERS, seats);
        rider.setYRot(getYRot());
        if (i == 0 && spec.enabled(AUTO_START)) engine(true);
    }

    @Override protected void removePassenger(Entity rider) {
        int i = seat(rider);
        super.removePassenger(rider);
        if (level().isClientSide || i < 0) return;
        CompoundTag seats = entityData.get(RIDERS).copy();
        seats.remove(Integer.toString(i));
        entityData.set(RIDERS, seats);
        if (i == 0) {
            keys = 0;
            engine(false);
            flag(SIREN, false);
        }
        if (isAlive()) door(i == 4 ? 2 : i, true, true);
    }

    @Override protected void positionRider(Entity rider, MoveFunction move) {
        if (!hasPassenger(rider)) return;
        int i = Math.max(0, seat(rider));
        Vec3 pos = world(new Vec3(i == 4 ? 0 : i % 2 == 0 ? .435 : -.435, -.29, i < 2 ? .16 : -.79));
        move.accept(rider, pos.x, pos.y, pos.z);
    }

    @Override public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        double side = local(passenger.position()).x < 0 ? -1 : 1;
        for (double offset : new double[]{1.42 * side, -1.42 * side, 2.2 * side, -2.2 * side}) {
            Vec3 pos = world(new Vec3(offset, .05, 0));
            if (level().noCollision(passenger, passenger.getDimensions(passenger.getPose()).makeBoundingBox(pos))) return pos;
        }
        return position().add(0, 1.82, 0);
    }

    @Override public InteractionResult interactAt(Player player, Vec3 relative, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || player.isSpectator()) return InteractionResult.PASS;
        if (!player.getMainHandItem().isEmpty() && !player.getMainHandItem().is(Vehicles.EDITOR)) return InteractionResult.PASS;
        if (!(player instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;
        if (player.getMainHandItem().is(Vehicles.EDITOR) && player.isCreative()) {
            VehicleNetwork.open(sp, this);
        } else if (!player.isPassenger() && fuse() == 0 && Math.abs(speed()) < .1) {
            int corner = VehiclePart.corner(relative.yRot(getYRot() * Mth.DEG_TO_RAD));
            if (player.isShiftKeyDown()) {
                door(corner, !active(1 << corner), false);
            } else {
                int i = freeSeat(!isVehicle() ? 0 : corner);
                if (i < 0) player.displayClientMessage(Component.translatable("vehicle.full"), true);
                else {
                    pendingSeat = i;
                    try {
                        if (player.startRiding(this)) door(i == 4 ? 2 : i, true, true);
                    } finally { pendingSeat = -1; }
                }
            }
        }
        return InteractionResult.CONSUME;
    }

    void input(ServerPlayer sender, int pressed, int action) {
        if (sender.getVehicle() != this || sender.isSpectator() || !sender.isAlive()) return;
        int seat = seat(sender);
        if (seat < 0) return;
        if (seat == 0) {
            keys = pressed & 31;
            lastInput = tickCount;
        }
        if (action == 0 || tickCount < nextAction) return;
        if (action == 1 || action == 2 || action == 4 || action == 8) {
            int index = Integer.numberOfTrailingZeros(action);
            if (seat != 0 && index != (seat == 4 ? 2 : seat)) return;
            door(index, !active(action), false);
        } else if (seat == 0 && fuse() == 0) {
            switch (action) {
                case IGNITION -> engine(!active(IGNITION));
                case LIGHTS, PARK, SIGNAL_L, SIGNAL_R -> flag(action, !active(action));
                case SIREN, BEACON -> {
                    if (spec.enabled(POLICE) && !broken(VehiclePart.BAR)) flag(action, !active(action));
                }
                case HORN -> {
                    if (tickCount >= nextHorn) { sound("horn"); nextHorn = tickCount + 12; }
                }
                default -> { return; }
            }
        }
        nextAction = tickCount + 3;
    }

    @Override public boolean isPickable() {
        return isAlive() && !(level().isClientSide && hasPassenger(rider -> rider instanceof Player p && p.isLocalPlayer()));
    }
    @Override public boolean canBeCollidedWith() { return isAlive(); }
    @Override public boolean canCollideWith(Entity other) { return other instanceof VehicleEntity && other.isAlive(); }
    @Override public float maxUpStep() { return .62f; }

    @Override protected AABB makeBoundingBox() {
        float a = getYRot() * Mth.DEG_TO_RAD;
        double sin = Math.abs(Mth.sin(a)), cos = Math.abs(Mth.cos(a));
        double dx = .96 * cos + 2.31 * sin, dz = .96 * sin + 2.31 * cos;
        return new AABB(getX() - dx, getY(), getZ() - dz, getX() + dx, getY() + 1.81, getZ() + dz);
    }

    public Vec3 world(Vec3 point) { return position().add(point.yRot(-getYRot() * Mth.DEG_TO_RAD)); }
    private Vec3 local(Vec3 point) { return point.subtract(position()).yRot(getYRot() * Mth.DEG_TO_RAD); }

    @Nullable public Vec3 clipShot(Vec3 start, Vec3 end) {
        Vec3 hit = VehiclePart.clip(local(start), local(end), spec.enabled(POLICE), broken(), flags());
        return hit == null ? null : world(hit);
    }

    public void hitByGun(ServerPlayer shooter, Vec3 worldHit, float damage) {
        damage(VehiclePart.at(local(worldHit), spec.enabled(POLICE)), damage, shooter);
    }

    @Override public boolean hurt(DamageSource source, float amount) {
        if (source.getDirectEntity() instanceof ServerPlayer p && p.isCreative() && p.isShiftKeyDown()) {
            discard();
            return true;
        }
        if (level().isClientSide || source.getDirectEntity() == null || source.getDirectEntity() instanceof Player) return false;
        damage(VehiclePart.at(local(source.getDirectEntity().position()), spec.enabled(POLICE)), amount,
                source.getEntity() instanceof ServerPlayer p ? p : null);
        return true;
    }

    private void damage(@Nullable VehiclePart part, float amount, @Nullable ServerPlayer attacker) {
        if (!(level() instanceof ServerLevel level) || fuse() > 0 || !Float.isFinite(amount) || amount <= 0) return;
        if (part != null && spec.independent(part) && !broken(part)) {
            CompoundTag wear = entityData.get(WEAR).copy();
            wear.putFloat(part.key, Math.min(spec.limit(part), wear.getFloat(part.key) + amount));
            entityData.set(WEAR, wear);
            if (remaining(part) <= 0) {
                entityData.set(BROKEN, broken() | part.bit());
                if (part == VehiclePart.BAR) flag(SIREN | BEACON, false);
                for (int i = 0; i < 4; i++) if (part == VehiclePart.DOORS[i]) door(i, true, false);
                for (Entity rider : getPassengers()) if (rider instanceof Player p) {
                    p.displayClientMessage(Component.translatable("vehicle.failure", Component.translatable("vehicle." + part.key)), true);
                }
            }
        }
        entityData.set(HP, Math.max(0, health() - amount));
        level.sendParticles(ParticleTypes.CRIT, getX(), getY() + .8, getZ(), 6, .6, .25, .6, .1);
        if (health() * 100 <= spec.get(HEALTH) * spec.get(CRITICAL)) {
            ignitedBy = attacker == null ? null : attacker.getUUID();
            entityData.set(FUSE, spec.get(DELAY) * 20);
            engine(false);
            flag(SIGNAL_L | SIGNAL_R, true);
        }
    }

    private void explode(ServerLevel level) {
        int radius = spec.get(RADIUS);
        ServerPlayer killer = ignitedBy != null && level.getEntity(ignitedBy) instanceof ServerPlayer p ? p : null;
        Vec3 center = position();
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, getX(), getY() + .65, getZ(), 1, 0, 0, 0, 0);
        level.playSound(null, blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.NEUTRAL, 3, .9f);
        for (ServerPlayer victim : level.getEntitiesOfClass(ServerPlayer.class, new AABB(center, center).inflate(radius + 1))) {
            if (!victim.isAlive() || victim.isSpectator() || victim.isCreative() || !GameUtils.isPlayerAliveAndSurvival(victim)) continue;
            double d = center.distanceTo(victim.position());
            if (d >= radius) continue;
            var hp = DreamHealthComponent.KEY.get(victim);
            if (d <= 3) {
                hp.setHealth(0);
                GameUtils.forceKillPlayer(victim, true, killer, GameConstants.DeathReasons.BOMB_DEATH);
            } else {
                int amount = Mth.ceil(spec.get(DAMAGE) * (radius - d) / (radius - 3));
                hp.hurt(killer, amount, GameConstants.DeathReasons.BOMB_DEATH);
            }
        }
        discard();
    }

    @Override public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) { animate(); return; }
        if (fuse() > 0) {
            if (fuse() == 1) { explode(level); return; }
            if (fuse() % 20 == 0) {
                for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, getBoundingBox().inflate(spec.get(RADIUS)))) {
                    p.displayClientMessage(Component.translatable("vehicle.evacuate", fuse() / 20), true);
                }
            }
            entityData.set(FUSE, fuse() - 1);
        }
        for (int i = 0; i < 4; i++) if (closeAt[i] > 0 && tickCount >= closeAt[i]) door(i, false, false);
        boolean unattended = !entityData.get(RIDERS).contains("0");
        if (tickCount - lastInput > 9) keys = 0;
        int input = unattended || active(PARK) || fuse() > 0 ? DriveTrain.HANDBRAKE : keys;
        float grip = isInWater() ? .32f : level.getBlockState(getOnPos()).getBlock().getFriction() > .9f ? .48f : 1;
        float turn = drive.step(spec, input, active(IGNITION) && onGround(), grip, broken());
        if (turn != 0 && onGround()) {
            float old = getYRot();
            setYRot(old + turn);
            AABB box = makeBoundingBox();
            if (level.noCollision(this, box)) setBoundingBox(box);
            else setYRot(old);
        }
        boolean skid = drive.braking && Math.abs(drive.speed) > .42;
        if (skid && !active(BRAKING) && tickCount >= nextSkid) { sound("brake"); nextSkid = tickCount + 18; }
        flag(BRAKING, drive.braking && !unattended);
        Vec3 motion = new Vec3(0, Math.max(-2, getDeltaMovement().y - .08), drive.speed)
                .yRot(-(getYRot() + drive.slip) * Mth.DEG_TO_RAD);
        Vec3 before = position();
        setDeltaMovement(motion);
        move(MoverType.SELF, motion);
        Vec3 actual = position().subtract(before);
        if (horizontalCollision) {
            double normalX = Math.abs(actual.x - motion.x) > 1e-5 ? motion.x : 0;
            double normalZ = Math.abs(actual.z - motion.z) > 1e-5 ? motion.z : 0;
            float hit = drive.crashDamage(spec, Math.hypot(normalX, normalZ));
            if (hit > 0 && tickCount >= nextImpact) {
                sound("crash");
                damage(drive.speed >= 0 ? VehiclePart.ENGINE : VehiclePart.RESERVOIR, hit, null);
                nextImpact = tickCount + 8;
            }
            drive.speed *= .32f;
        }
        if (onGround()) setDeltaMovement(0, 0, 0);
        if (usesFuel() && fuel() > 0) {
            double drain = active(IGNITION) ? actual.horizontalDistance() * spec.get(CONSUMPTION) / 1000 : 0;
            if (broken(VehiclePart.RESERVOIR)) drain += .0125;
            if (drain > 0) entityData.set(LITRES, (float) Math.max(0, fuel() - drain));
            if (fuel() <= 0) engine(false);
        }
        entityData.set(VELOCITY, drive.speed);
        entityData.set(STEER, drive.steering);
    }

    @Override public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        targetX = x; targetY = y; targetZ = z; targetYaw = yaw;
        lerp = distanceToSqr(x, y, z) > 64 ? 1 : 2;
    }

    private void animate() {
        if (lerp > 0) {
            float old = getYRot();
            lerpPositionAndRotationStep(lerp--, targetX, targetY, targetZ, targetYaw, 0);
            setBoundingBox(makeBoundingBox());
            for (Entity rider : getPassengers()) if (rider instanceof Player p && p.isLocalPlayer()) {
                float delta = Mth.wrapDegrees(getYRot() - old);
                p.setYRot(p.getYRot() + delta);
                p.yRotO += delta;
            }
        }
        for (int i = 0; i < 4; i++) doorAngles[i] = Mth.approach(doorAngles[i], active(1 << i) ? 1 : 0, .14f);
        lastWheelAngle = wheelAngle;
        wheelAngle += speed() / .35f;
        previousSteer = Mth.approach(previousSteer, steering(), .13f);
        if (fuse() > 0 || broken(VehiclePart.ENGINE) && tickCount % 4 == 0) {
            Vec3 hood = world(new Vec3(0, 1, 1.44));
            level().addParticle(ParticleTypes.LARGE_SMOKE, hood.x, hood.y, hood.z, 0, .09, 0);
            if (fuse() > 0) level().addParticle(ParticleTypes.FLAME, hood.x, hood.y, hood.z, 0, .12, 0);
        }
    }

    @Override protected void addAdditionalSaveData(CompoundTag data) {
        data.put("Spec", spec.save());
        data.put("Wear", entityData.get(WEAR).copy());
        data.putFloat("HP", health());
        data.putFloat("Fuel", fuel());
        data.putInt("Fuse", fuse());
        data.putInt("Flags", flags() & ~(IGNITION | BRAKING | SIREN));
        if (ignitedBy != null) data.putUUID("IgnitedBy", ignitedBy);
    }

    @Override protected void readAdditionalSaveData(CompoundTag data) {
        configure(VehicleSpec.read(data.getCompound("Spec")));
        if (data.contains("HP")) entityData.set(HP, Mth.clamp(data.getFloat("HP"), 0, spec.get(HEALTH)));
        if (data.contains("Fuel")) entityData.set(LITRES, Mth.clamp(data.getFloat("Fuel"), 0, capacity()));
        entityData.set(FUSE, Mth.clamp(data.getInt("Fuse"), 0, 600));
        entityData.set(FLAGS, data.getInt("Flags") & (15 | LIGHTS | BEACON | SIGNAL_L | SIGNAL_R | PARK));
        entityData.set(WEAR, data.getCompound("Wear").copy());
        if (data.hasUUID("IgnitedBy")) ignitedBy = data.getUUID("IgnitedBy");
        int broken = 0;
        for (VehiclePart part : VehiclePart.values()) if (spec.independent(part) && remaining(part) <= 0) broken |= part.bit();
        entityData.set(BROKEN, broken);
    }
}
