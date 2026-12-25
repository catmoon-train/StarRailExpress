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
    public static final int GROUND = 8192, SKID = 16384, BOOST = 32768, GRAVEL = 65536, SLIPPERY = 131072;
    public static final int SURFACE = -1, SURFACING = 262144;
    public static final int LOCKED = 524288, LOCK_HOLDER = 1048576;
    /** 直升机悬停（PARK 且未触地）时的固定耗油，单位：升/秒；对应 {@link VehicleModel#HELICOPTER}。 */
    public static final double HOVER_FUEL_PER_SECOND = 3;
    private static final EntityDataAccessor<Float> ROTOR_SPEED = number(), CLIMB = number(), TRIP = number();
    private static final EntityDataAccessor<Float> TURRET_YAW = number(), GUN_PITCH = number();
    private static final EntityDataAccessor<Integer> RELOAD = integer();
    private static final EntityDataAccessor<CompoundTag> CONFIG = tag(), WEAR = tag(), RIDERS = tag();
    private static final EntityDataAccessor<Integer> FLAGS = integer(), FUSE = integer(), BROKEN = integer();
    private static final EntityDataAccessor<Float> HP = number(), LITRES = number(), VELOCITY = number(), STEER = number();
    private static EntityDataAccessor<CompoundTag> tag() { return SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.COMPOUND_TAG); }
    private static EntityDataAccessor<Integer> integer() { return SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.INT); }
    private static EntityDataAccessor<Float> number() { return SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.FLOAT); }

    private VehicleSpec spec = new VehicleSpec();
    private DriveTrain drive = new DriveTrain();
    private FlightControl flight = new FlightControl();
    private final VehicleContact contact = new VehicleContact();
    final VehicleLock lock = new VehicleLock(this);
    private static final EntityDataAccessor<CompoundTag> MECH = tag();
    private static final EntityDataAccessor<Integer> GUNSHIP = integer();
    private static final EntityDataAccessor<CompoundTag> CARS = tag();
    private static final EntityDataAccessor<Integer> TELEGRAPH = integer();
    private static final EntityDataAccessor<Float> DEPTH = number();
    private SubmarineControl sub;
    TrainConsist train;
    VehicleEntity engineCar;
    int section;
    private GunshipControl gunship;
    private MechControl mech;
    private final TankControl tank = new TankControl();
    private final int[] deckKeys = new int[8], deckInputTick = new int[8];
    private Vec3 pendingDeck;
    private int boostTicks, oilTicks;
    private double lift, distance;
    private float rotor;
    public float pitch, roll, bounce;
    private int keys, lastInput, nextAction, nextHorn, nextImpact, nextSkid, pendingSeat = -1;
    private final int[] closeAt = new int[4];
    private UUID ignitedBy;
    private double targetX, targetY, targetZ;
    private float targetYaw;
    private int lerp;
    public final float[] doorAngles = new float[4];
    private final float[] prevDoorAngles = new float[4];
    private boolean doorStateInitialized;
    public float wheelAngle, lastWheelAngle, previousSteer;

    public VehicleEntity(EntityType<? extends VehicleEntity> type, Level level) {
        super(type, level);
        blocksBuilding = true;
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(CONFIG, new CompoundTag()).define(WEAR, new CompoundTag()).define(RIDERS, new CompoundTag());
        b.define(HP, 120f).define(LITRES, 40f).define(FLAGS, 0).define(FUSE, 0).define(BROKEN, 0);
        b.define(VELOCITY, 0f).define(STEER, 0f);
        b.define(ROTOR_SPEED, 0f).define(CLIMB, 0f).define(TRIP, 0f);
        b.define(TURRET_YAW, 0f).define(GUN_PITCH, 0f).define(RELOAD, 0);
        b.define(MECH, new CompoundTag());
        b.define(GUNSHIP, 0);
        b.define(CARS, new CompoundTag());
        b.define(TELEGRAPH, 0).define(DEPTH, 0f);
    }

    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key == CONFIG) {
            spec = VehicleSpec.read(entityData.get(CONFIG));
            mech = model().mech() ? new MechControl(this) : null;
            if (mech != null && level().isClientSide) mech.receive(entityData.get(MECH));
            setBoundingBox(makeBoundingBox());
        } else if (key == MECH && level().isClientSide && mech != null) {
            mech.receive(entityData.get(MECH));
            setBoundingBox(makeBoundingBox());
        }
    }

    public void configure(VehicleSpec next) {
        if (train != null && level() instanceof ServerLevel level) {
            train.clear(level);
            entityData.set(CARS, new CompoundTag());
        }
        train = !level().isClientSide && !isCarriage() && next.carriages() > 0 ? new TrainConsist(this, next.carriages()) : null;
        drive = new DriveTrain();
        flight = new FlightControl();
        sub = next.model() == VehicleModel.SUBMARINE ? new SubmarineControl() : null;
        entityData.set(TELEGRAPH, 0);
        entityData.set(DEPTH, 0f);
        boostTicks = oilTicks = keys = 0;
        distance = lift = 0;
        entityData.set(TRIP, 0f);
        setTurret(0, 0);
        setReloadTicks(0);
        gunship = next.model() == VehicleModel.GUNSHIP ? new GunshipControl() : null;
        setGunshipState(gunship == null ? 0 : GunshipControl.Weapon.GUN.capacity << 2);
        java.util.Arrays.fill(closeAt, 0);
        java.util.Arrays.fill(doorAngles, 0f);
        java.util.Arrays.fill(prevDoorAngles, 0f);
        doorStateInitialized = !level().isClientSide;
        entityData.set(CONFIG, next.save());
        if (next.model().mech()) {
            mech = new MechControl(this);
            publishMech(mech.snapshot());
        } else entityData.set(MECH, new CompoundTag());
        entityData.set(HP, (float) next.get(HEALTH));
        entityData.set(LITRES, (float) Math.min(next.get(INITIAL), next.get(TANK)));
        entityData.set(WEAR, new CompoundTag());
        entityData.set(BROKEN, 0);
        entityData.set(FLAGS, 0);
        entityData.set(FUSE, 0);
        ignitedBy = null;
        lock.syncFlags();
        setBoundingBox(makeBoundingBox());
    }

    public VehicleSpec spec() { return spec; }
    public MechControl mech() { return mech; }
    GunshipControl gunship() { return gunship; }
    int gunshipState() { return entityData.get(GUNSHIP); }
    public boolean isCarriage() { return getType() == Vehicles.CARRIAGE; }
    VehicleEntity rootCar() {
        if (engineCar != null) return engineCar;
        if (isCarriage() && level().isClientSide && level().getEntity(entityData.get(CARS).getInt("engine"))
                instanceof VehicleEntity head && head.model() == VehicleModel.TRAIN && !head.isCarriage()) return head;
        return this;
    }
    void linkCars(VehicleEntity[] cars) {
        var ids = new CompoundTag();
        for (int i = 0; i < cars.length; i++) if (cars[i] != null) {
            ids.putInt(Integer.toString(i + 1), cars[i].getId());
            CompoundTag link = new CompoundTag();
            link.putInt("engine", getId());
            cars[i].entityData.set(CARS, link);
        }
        entityData.set(CARS, ids);
    }
    public VehicleEntity seatBody(int seat) {
        if (model() != VehicleModel.TRAIN || seat < 2) return this;
        int id = entityData.get(CARS).getInt(Integer.toString(seat / 2));
        return level().getEntity(id) instanceof VehicleEntity car && car.isCarriage() ? car : this;
    }
    void follow(Vec3 point, float yaw) {
        setYRot(yaw);
        setPos(point);
        setBoundingBox(makeBoundingBox());
    }
    void copyTrainState(float speed) {
        entityData.set(VELOCITY, speed);
        entityData.set(FLAGS, engineCar.flags() & (GROUND | LIGHTS | BRAKING));
        entityData.set(BROKEN, engineCar.broken());
        entityData.set(HP, engineCar.health());
    }

    void setGunshipState(int state) { entityData.set(GUNSHIP, state); }
    public boolean mechVehicle() { return mech != null && mech.vehicle(); }
    public boolean mechTransforming() { return mech != null && mech.transforming(); }
    AABB[] hull() { return mech == null ? model().hull() : mech.hull(); }
    int driveKeys() { return keys; }
    void resetMechMotion() {
        drive = new DriveTrain();
        lift = boostTicks = oilTicks = 0;
        flag(BOOST | SLIPPERY | GRAVEL | SKID | BRAKING, false);
        setBoundingBox(makeBoundingBox());
    }
    void publishMech(CompoundTag state) { entityData.set(MECH, state); }
    public @Nullable ServerPlayer mechOperator(int slot) { return mech == null ? null : mech.operator(slot); }
    public Vec3 mechMuzzle(int slot) { return world(new Vec3(MechRig.muzzle(slot, mech.pose(1)))); }
    public Vec3 mechMount(int slot) { return world(new Vec3(MechRig.mount(slot, mech.pose(1)))); }
    public Vec3 mechAim(int slot) {
        var c = mech.channel(slot);
        return Vec3.directionFromRotation(c.pitch(), getYRot() + c.yaw()).normalize();
    }
    void syncMechWeapon(int slot, int ammo, int reload, int cooldown, int charge, int serial) {
        mech.syncWeapon(slot, ammo, reload, cooldown, charge, serial);
    }
    void markMechHit(int slot) { if (mech != null) mech.hit(slot); }
    public float turretYaw() { return entityData.get(TURRET_YAW); }
    public float gunPitch() { return entityData.get(GUN_PITCH); }
    public int reloadTicks() { return entityData.get(RELOAD); }
    void setTurret(float yaw, float elevation) { entityData.set(TURRET_YAW, yaw); entityData.set(GUN_PITCH, elevation); }
    void setReloadTicks(int ticks) { entityData.set(RELOAD, ticks); }
    void fire(ServerPlayer gunner) { if (gunner(gunner) && hasPassenger(gunner)) tank.fire(this, gunner); }
    public boolean gunner(Entity rider) { return model() == VehicleModel.TANK && seat(rider) == 1; }
    public VehicleModel model() { return spec == null ? VehicleModel.SEDAN : spec.model(); }
    public boolean grounded() { return active(GROUND); }
    public int telegraph() { return entityData.get(TELEGRAPH); }
    public float depth() { return entityData.get(DEPTH); }
    public boolean skidding() { return active(SKID); }
    public float climb() { return entityData.get(CLIMB); }
    public float trip() { return entityData.get(TRIP); }
    public float rotorSpeed() { return entityData.get(ROTOR_SPEED); }
    public float rotorAngle(boolean tail) { return rotor * (tail ? 3 : 1); }
    /** 五次平滑曲线，用于开关门首尾缓动。 */
    public static float easeDoor(float t) { return VehicleModel.easeDoor(t); }
    public float doorRotation(int i) { return doorRotation(i, 1f); }
    public float doorRotation(int i, float delta) {
        float t = Mth.clamp(Mth.lerp(delta, prevDoorAngles[i], doorAngles[i]), 0f, 1f);
        return (i % 2 == 0 ? -65f : 65f) * easeDoor(t);
    }
    void syncLockFlags(boolean locked, boolean hasHolder) {
        if (level().isClientSide) return;
        int next = flags() & ~(LOCKED | LOCK_HOLDER);
        if (locked) next |= LOCKED;
        if (hasHolder) next |= LOCK_HOLDER;
        if (next != flags()) entityData.set(FLAGS, next);
    }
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
    public boolean canRefuel() { return isAlive() && grounded() && fuse() == 0 && usesFuel() && Math.abs(speed()) < .02 && fuel() < capacity() - .0001f; }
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
        if (on && (fuse() > 0 || broken(VehiclePart.ROTOR) || usesFuel() && fuel() <= 0)) return;
        if (on && model().flying() && grounded() && !VehicleCollision.canStartRotor(this)) {
            for (Entity rider : getPassengers()) if (rider instanceof Player p) p.displayClientMessage(Component.translatable("vehicle.space"), true);
            return;
        }
        if (on != active(IGNITION) && model() != VehicleModel.BICYCLE) sound(on ? model().flying() ? "rotor_start" : "start" : "stop");
        flag(IGNITION, on);
    }

    private void door(int i, boolean open, boolean automatic) {
        if (i < 0 || i >= model().doors()) return;
        if (broken(VehiclePart.DOORS[i]) && !open) { closeAt[i] = 0; return; }
        int bit = 1 << i;
        if (active(bit) != open) sound(open ? "door_open" : "door_close");
        flag(bit, open);
        closeAt[i] = automatic && open && spec.enabled(AUTO_CLOSE) ? tickCount + 15 : 0;
    }

    public @Nullable UUID occupant(int i) {
        if (i < 0 || i >= VehicleContact.END) return null;
        String key = Integer.toString(i);
        CompoundTag seats = entityData.get(RIDERS);
        return seats.hasUUID(key) ? seats.getUUID(key) : null;
    }

    public int seat(Entity rider) {
        int end = model() == VehicleModel.DAYUN ? VehicleContact.END : spec.get(SEATS);
        for (int i = 0; i < end; i++) if (rider.getUUID().equals(occupant(i))) return i;
        return -1;
    }

    public boolean onDeck(Entity rider) { return model() == VehicleModel.DAYUN && seat(rider) >= VehicleContact.DECK; }
    public int seatedCount() {
        int count = 0;
        for (int i = 0; i < spec.get(SEATS); i++) if (occupant(i) != null) count++;
        return count;
    }

    /** 后排座位起始索引：5 座轿车（警车）与 4 座直升机都从索引 2 起算后排。 */
    public static final int BACK_SEAT_FIRST = 2;

    /**
     * 把玩家直接送到空的后座（民警「逮捕」用）。
     *
     * @return 是否成功入座；车正在自毁、没有空后座或目标当下不能乘车时返回 false
     */
    public boolean seatInBack(ServerPlayer rider) {
        if (isCarriage() || level().isClientSide || !isAlive() || fuse() > 0 || rider.isPassenger() || rider.isSpectator()
                || !mayRide(rider) || !lock.admits(rider)) {
            return false;
        }
        CompoundTag seats = entityData.get(RIDERS);
        int preferred = -1;
        for (int i = BACK_SEAT_FIRST; i < spec.get(SEATS); i++) {
            if (!seats.contains(Integer.toString(i))) {
                preferred = i;
                break;
            }
        }
        if (preferred < 0) {
            return false;
        }
        pendingSeat = preferred;
        try {
            return rider.startRiding(this, true);
        } finally {
            pendingSeat = -1;
        }
    }

    /** 该乘客是否坐在后座（民警判定「被逮捕的玩家」时用）。 */
    public boolean inBackSeat(Entity rider) {
        return seat(rider) >= BACK_SEAT_FIRST;
    }

    /** 后座是否还有空位（不实际入座，仅查询）。 */
    public boolean hasFreeBackSeat() {
        if (isCarriage()) return false;
        CompoundTag seats = entityData.get(RIDERS);
        for (int i = BACK_SEAT_FIRST; i < spec.get(SEATS); i++) {
            if (!seats.contains(Integer.toString(i))) {
                return true;
            }
        }
        return false;
    }

    boolean mayRide(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || player.level() != level()) return false;
        var game = io.wifi.starrailexpress.cca.SREGameWorldComponent.KEY.get(level());
        if (!game.isRunning() || !(game.getGameMode() instanceof org.agmas.noellesroles.game.modes.biohazard.BiohazardGameMode)) return true;
        var bio = org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSessions.getRaw(player.serverLevel());
        if (bio == null) return false;
        var state = bio.state(player.getUUID());
        return state != null && state.faction.isHumanAligned() && !bio.isTransforming(player.getUUID())
                && !state.permanentlyDead && state.respawnAtTick <= 0
                && bio.canOperateBioVehicle(player.getUUID(), model());
    }

    private Component bioDenyMessage(ServerPlayer player) {
        var bio = org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSessions.active(player.serverLevel());
        if (bio != null) {
            var state = bio.state(player.getUUID());
            if (state != null && state.faction.isHumanAligned() && !bio.isTransforming(player.getUUID())
                    && !state.permanentlyDead && state.respawnAtTick <= 0
                    && !bio.canOperateBioVehicle(player.getUUID(), model())) {
                return Component.translatable("message.noellesroles.biohazard.need_vehicle_upgrade");
            }
        }
        return Component.translatable("vehicle.bio_denied");
    }

    boolean boardDeck(ServerPlayer player, Vec3 relative) {
        if (model() != VehicleModel.DAYUN || player.isPassenger() || !mayRide(player) || fuse() > 0 || !lock.admits(player)) return false;
        for (int i = VehicleContact.DECK; i < VehicleContact.END; i++) {
            if (occupant(i) != null) continue;
            pendingSeat = i;
            pendingDeck = relative;
            try { return player.startRiding(this); }
            finally { pendingSeat = -1; pendingDeck = null; }
        }
        return false;
    }

    private void vacate(CompoundTag seats, int i) {
        seats.remove(Integer.toString(i));
        if (i >= VehicleContact.DECK) {
            seats.remove("deck" + i);
            deckKeys[i - VehicleContact.DECK] = 0;
        }
        if (i == 0) {
            keys = 0;
            flag(SIREN, false);
        }
    }

    boolean changeSeat(ServerPlayer player, int to) {
        int from = seat(player);
        if (to < 0 || to >= spec.get(SEATS) || from < 0 || player.getVehicle() != this || !hasPassenger(player)
                || occupant(to) != null || fuse() != 0 || !mayRide(player)) return false;
        CompoundTag seats = entityData.get(RIDERS).copy();
        vacate(seats, from);
        seats.putUUID(Integer.toString(to), player.getUUID());
        entityData.set(RIDERS, seats);
        // 一次同步，不触发下车和传送。飞行员离座时保留动力并切入悬停。
        if (from == 0 && model().flying()) flag(PARK, true);
        if (to == 0) {
            keys = 0;
            if (spec.enabled(AUTO_START)) engine(true);
        }
        positionRider(player);
        return true;
    }

    private void walkDeck() {
        if (model() != VehicleModel.DAYUN) return;
        VehicleContact.capture(this);
        CompoundTag seats = entityData.get(RIDERS), updated = null;
        for (Entity rider : getPassengers()) {
            int i = seat(rider);
            if (i < VehicleContact.DECK) continue;
            int slot = i - VehicleContact.DECK;
            if (tickCount - deckInputTick[slot] > 8 || deckKeys[slot] == 0) continue;
            Vec3 pos = VehicleContact.unpack(seats.getInt("deck" + i));
            Vec3 next = VehicleContact.walk(pos, rider.getYRot() - getYRot(), deckKeys[slot]);
            if (next.equals(pos)) continue;
            AABB bounds = rider.getDimensions(rider.getPose()).makeBoundingBox(world(next));
            if (!level().noBlockCollision(rider, bounds) || getPassengers().stream().anyMatch(other -> other != rider && bounds.intersects(other.getBoundingBox()))) continue;
            if (updated == null) updated = seats.copy();
            updated.putInt("deck" + i, VehicleContact.packed(next));
        }
        if (updated != null) entityData.set(RIDERS, updated);
    }

    private int freeSeat(int preferred) {
        CompoundTag seats = entityData.get(RIDERS);
        if (preferred >= 0 && preferred < spec.get(SEATS) && !seats.contains(Integer.toString(preferred))) return preferred;
        for (int i = 0; i < spec.get(SEATS); i++) if (!seats.contains(Integer.toString(i))) return i;
        return -1;
    }

    @Override protected boolean canAddPassenger(Entity rider) {
        if (isCarriage()) return false;
        return rider instanceof Player && (level().isClientSide || rider instanceof ServerPlayer sp && mayRide(sp)
                && lock.admits(sp) && fuse() == 0 && (pendingDeck != null || freeSeat(-1) >= 0));
    }

    @Override protected void addPassenger(Entity rider) {
        super.addPassenger(rider);
        if (level().isClientSide) return;
        int i = pendingDeck != null ? pendingSeat : freeSeat(pendingSeat);
        if (i < 0) return;
        CompoundTag seats = entityData.get(RIDERS).copy();
        seats.putUUID(Integer.toString(i), rider.getUUID());
        if (pendingDeck != null) seats.putInt("deck" + i, VehicleContact.packed(pendingDeck));
        entityData.set(RIDERS, seats);
        rider.setYRot(getYRot());
        lock.syncFlags();
        if (i == 0 && spec.enabled(AUTO_START)) engine(true);
    }

    @Override protected void removePassenger(Entity rider) {
        int i = seat(rider);
        super.removePassenger(rider);
        if (level().isClientSide || i < 0) return;
        CompoundTag seats = entityData.get(RIDERS).copy();
        vacate(seats, i);
        entityData.set(RIDERS, seats);
        lock.syncFlags();
        if (i == 0 || !isVehicle()) engine(false);
        if (isAlive() && i < VehicleContact.DECK) door(model().doorForSeat(i), true, true);
    }

    @Override protected void positionRider(Entity rider, MoveFunction move) {
        if (!hasPassenger(rider)) return;
        if (model() == VehicleModel.SUBMARINE) rider.setAirSupply(rider.getMaxAirSupply());
        int i = Math.max(0, seat(rider));
        Vec3 local = i >= VehicleContact.DECK ? VehicleContact.unpack(entityData.get(RIDERS).getInt("deck" + i)) : model().seat(i);
        if (mech != null) local = local.lerp(new Vec3(local.x, 0, .08), mech.fold());
        if (model() == VehicleModel.TANK && i == 1) local = TankControl.rotate(local, turretYaw());
        VehicleEntity body = seatBody(i);
        Vec3 pos = body == this ? world(local) : body.world(new Vec3(local.x, local.y, 0));
        move.accept(rider, pos.x, pos.y, pos.z);
    }

    @Override public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        return VehicleExit.find(train == null ? this : train.nearest(passenger.position()), passenger);
    }

    boolean nearBody(ServerPlayer player) {
        if (train != null) {
            var nearest = train.nearest(player.position());
            if (nearest != this) return nearest.nearBody(player);
        }
        Vec3 point = local(player.position());
        for (AABB part : hull()) if (part.distanceToSqr(point) <= 16) return true;
        return false;
    }

    public enum ExteriorKind { TOGGLE_DOOR, BOARD_SEAT, BOARD_DECK, NEED_OPEN_DOOR, AIM_SEAT }
    public record ExteriorHit(ExteriorKind kind, int index, int entryDoor, Vec3 worldPoint) {}

    private int seatForDoor(int door) {
        int total = spec.get(SEATS);
        if (door < total && occupant(door) == null) return door;
        for (int i = 0; i < total; i++) {
            if (model().doorForSeat(i) == door && occupant(i) == null) return i;
        }
        return Math.max(0, Math.min(door, total - 1));
    }

    private int findOpenEntryDoor(Vec3 localEye, Vec3 localHit, int preferredSeat) {
        VehicleMesh mesh = VehicleMesh.of(model());
        int preferredDoor = preferredSeat >= 0 ? model().doorForSeat(preferredSeat) : -1;
        int best = -1;
        double bestDist = Double.POSITIVE_INFINITY;
        for (int d = 0; d < model().doors(); d++) {
            if (!active(1 << d)) continue;
            AABB opening = mesh.doorOpening(d);
            if (opening == null) continue;
            AABB expanded = opening.inflate(0.22, 0.14, 0.22);
            double dist;
            if (expanded.contains(localEye)) {
                dist = 0;
            } else {
                var clipped = expanded.clip(localEye, localHit);
                if (clipped.isEmpty()) continue;
                dist = localEye.distanceToSqr(clipped.get());
            }
            if (d == preferredDoor) dist -= 0.05;
            if (dist < bestDist) {
                bestDist = dist;
                best = d;
            }
        }
        return best;
    }

    public @Nullable ExteriorHit inspectExterior(Player player, Vec3 eye, Vec3 end, float delta) {
        if (isCarriage() || model().doors() <= 0 || !isAlive()) return null;
        var blockHit = level().clip(new net.minecraft.world.level.ClipContext(eye, end,
                net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, player));
        if (blockHit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) end = blockHit.getLocation();
        VehicleMesh.Hit hit = clipMesh(eye, end, delta);
        if (hit == null) return null;
        Vec3 localEye = local(eye);
        Vec3 worldPoint = world(hit.point());
        String group = hit.group();
        if (group.startsWith("door")) {
            int door = group.charAt(4) - '0';
            boolean open = active(1 << door);
            if (!open) {
                double side = door % 2 == 0 ? 1 : -1;
                if (localEye.x * side < -0.15) {
                    int entry = findOpenEntryDoor(localEye, hit.point(), -1);
                    return entry >= 0 ? new ExteriorHit(ExteriorKind.AIM_SEAT, -1, entry, worldPoint) : null;
                }
            }
            return new ExteriorHit(ExteriorKind.TOGGLE_DOOR, door, door, worldPoint);
        }
        if (group.startsWith("seat")) {
            int seatIdx = Integer.parseInt(group.substring(4));
            int entry = findOpenEntryDoor(localEye, hit.point(), seatIdx);
            if (entry >= 0) return new ExteriorHit(ExteriorKind.BOARD_SEAT, seatIdx, entry, worldPoint);
            return new ExteriorHit(ExteriorKind.NEED_OPEN_DOOR, model().doorForSeat(seatIdx), -1, worldPoint);
        }
        if (model() == VehicleModel.DAYUN && hit.point().z < 1.12) {
            return new ExteriorHit(ExteriorKind.BOARD_DECK, -1, -1, worldPoint);
        }
        int entry = findOpenEntryDoor(localEye, hit.point(), -1);
        if (entry >= 0) {
            return new ExteriorHit(ExteriorKind.AIM_SEAT, -1, entry, worldPoint);
        }
        return new ExteriorHit(ExteriorKind.NEED_OPEN_DOOR, model().corner(hit.point()), -1, worldPoint);
    }

    private boolean boardThroughDoor(ServerPlayer player, int clickedSeat, int entryDoor) {
        int total = spec.get(SEATS);
        int preferred = clickedSeat >= 0 && clickedSeat < total && occupant(clickedSeat) == null
                ? clickedSeat : freeSeat(clickedSeat);
        if (preferred < 0) return false;
        pendingSeat = preferred;
        try {
            if (!player.startRiding(this)) return false;
            if (spec.enabled(AUTO_CLOSE)) door(entryDoor, false, false);
            return true;
        } finally { pendingSeat = -1; }
    }

    void interactExterior(ServerPlayer sp, @Nullable Vec3 fallbackRelative) {
        if (!isAlive() || isCarriage() || sp.isSpectator() || sp.isPassenger()
                || fuse() != 0 || Math.abs(speed()) >= .1 || !nearBody(sp)) return;
        var held = sp.getMainHandItem();
        if (!held.isEmpty() && !(held.is(Vehicles.LOCK_KEY) && !sp.isShiftKeyDown())) return;
        if (!mayRide(sp)) {
            sp.displayClientMessage(bioDenyMessage(sp), true);
            return;
        }
        Vec3 eye = sp.getEyePosition();
        double reach = Math.max(4.5, sp.entityInteractionRange() + 1.5);
        Vec3 end = eye.add(sp.getLookAngle().scale(reach));
        ExteriorHit target = inspectExterior(sp, eye, end, 1f);
        if (target == null) {
            if (model() == VehicleModel.DAYUN && fallbackRelative != null
                    && fallbackRelative.yRot(getYRot() * Mth.DEG_TO_RAD).z < 1.12) {
                target = new ExteriorHit(ExteriorKind.BOARD_DECK, -1, -1, position().add(fallbackRelative));
            } else return;
        }
        switch (target.kind()) {
            case TOGGLE_DOOR -> {
                int d = target.index();
                boolean open = active(1 << d);
                if (!lock.admits(sp)) {
                    if (freeSeat(-1) < 0 && lock.hasHolder()) {
                        sp.displayClientMessage(Component.translatable("vehicle.full"), true);
                    } else {
                        lock.request(sp, seatForDoor(d));
                    }
                    return;
                }
                if (open && broken(VehiclePart.DOORS[d])) {
                    sp.displayClientMessage(Component.translatable("vehicle.failure",
                            Component.translatable("vehicle." + VehiclePart.DOORS[d].key)), true);
                    return;
                }
                door(d, !open, false);
            }
            case BOARD_SEAT -> {
                if (freeSeat(-1) < 0) {
                    sp.displayClientMessage(Component.translatable("vehicle.full"), true);
                    return;
                }
                if (!lock.admits(sp)) {
                    lock.request(sp, target.index());
                    return;
                }
                if (!boardThroughDoor(sp, target.index(), target.entryDoor())) {
                    sp.displayClientMessage(Component.translatable("vehicle.full"), true);
                }
            }
            case BOARD_DECK -> {
                if (!lock.admits(sp)) {
                    lock.request(sp, -1);
                    return;
                }
                if (!board(sp, -1)) {
                    sp.displayClientMessage(Component.translatable("vehicle.bed_blocked"), true);
                }
            }
            case NEED_OPEN_DOOR -> {
                if (!lock.admits(sp)) {
                    if (freeSeat(-1) < 0 && lock.hasHolder()) {
                        sp.displayClientMessage(Component.translatable("vehicle.full"), true);
                    } else {
                        lock.request(sp, Math.max(0, seatForDoor(target.index())));
                    }
                } else {
                    sp.displayClientMessage(Component.translatable("vehicle.open_door_first"), true);
                }
            }
            case AIM_SEAT -> {
                if (!lock.admits(sp)) {
                    if (freeSeat(-1) < 0 && lock.hasHolder()) {
                        sp.displayClientMessage(Component.translatable("vehicle.full"), true);
                    } else {
                        lock.request(sp, Math.max(0, seatForDoor(target.entryDoor())));
                    }
                } else {
                    sp.displayClientMessage(Component.translatable("vehicle.aim_seat"), true);
                }
            }
        }
    }

    boolean board(ServerPlayer player, int preferred) {
        if (preferred < 0) return VehicleContact.board(this, player);
        if (preferred >= 2 && train != null && occupant(preferred) != null) preferred ^= 1;
        int i;
        if (model().doors() > 0) {
            i = freeSeat(preferred);
        } else {
            i = freeSeat(occupant(0) == null && (train == null || preferred < 2) ? 0 : preferred);
        }
        if (i < 0) return false;
        pendingSeat = i;
        try {
            if (!player.startRiding(this)) return false;
            if (model().doors() > 0) {
                int d = model().doorForSeat(i);
                if (active(1 << d)) {
                    if (spec.enabled(AUTO_CLOSE)) door(d, false, false);
                } else {
                    door(d, true, true);
                }
            }
            return true;
        } finally { pendingSeat = -1; }
    }

    @Override public InteractionResult interactAt(Player player, Vec3 relative, InteractionHand hand) {
        if (engineCar != null) return engineCar.interactSection(player, relative, hand, this);
        return interactSection(player, relative, hand, this);
    }

    private InteractionResult interactSection(Player player, Vec3 relative, InteractionHand hand, VehicleEntity body) {
        if (hand != InteractionHand.MAIN_HAND || player.isSpectator()) return InteractionResult.PASS;
        // 油桶：右键载具直接加油（见 FuelCanItem）
        if (player.getMainHandItem().getItem()
                instanceof org.agmas.noellesroles.content.item.FuelCanItem) {
            return player instanceof ServerPlayer fueler
                    ? org.agmas.noellesroles.content.item.FuelCanItem.refuel(fueler, this,
                            fueler.getMainHandItem())
                    : InteractionResult.SUCCESS;
        }
        var held = player.getMainHandItem();
        if (held.is(Vehicles.LOCK) || held.is(Vehicles.LOCK_KEY) && player.isShiftKeyDown()) {
            if (player instanceof ServerPlayer sp) lock.use(sp);
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (!held.isEmpty() && !held.is(Vehicles.EDITOR) && !held.is(Vehicles.LOCK_KEY)) return InteractionResult.PASS;
        if (!(player instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;
        if (player.getMainHandItem().is(Vehicles.EDITOR) && player.isCreative()) {
            VehicleNetwork.open(sp, this);
        } else if (!mayRide(sp)) {
            sp.displayClientMessage(bioDenyMessage(sp), true);
        } else if (!player.isPassenger() && fuse() == 0 && Math.abs(speed()) < .1) {
            if (model().doors() > 0 && !isCarriage()) {
                interactExterior(sp, relative);
                return InteractionResult.CONSUME;
            }
            Vec3 click = relative.yRot(getYRot() * Mth.DEG_TO_RAD);
            int corner = model().corner(click);
            int preferred = model() == VehicleModel.DAYUN && click.z < 1.12 ? -1 : corner;
            if (train != null) preferred = body.section * 2 + (body.local(body.position().add(relative)).x < 0 ? 1 : 0);
            if (player.isShiftKeyDown()) {
                if (lock.admits(sp)) door(corner, !active(1 << corner), false);
            } else if (preferred >= 0 && freeSeat(-1) < 0) {
                player.displayClientMessage(Component.translatable("vehicle.full"), true);
            } else if (!lock.admits(sp)) {
                lock.request(sp, preferred);
            } else if (!board(sp, preferred)) {
                player.displayClientMessage(Component.translatable(preferred < 0 ? "vehicle.bed_blocked" : "vehicle.full"), true);
            }
        }
        return InteractionResult.CONSUME;
    }

    void input(ServerPlayer sender, int pressed, int action) {
        if (sender.getVehicle() != this || !mayRide(sender)) return;
        int seat = seat(sender);
        if (seat < 0) return;
        if (seat >= VehicleContact.DECK) {
            int slot = seat - VehicleContact.DECK;
            deckKeys[slot] = pressed & 15;
            deckInputTick[slot] = tickCount;
            return;
        }
        if (seat == 0) {
            keys = pressed & (model().flying() ? 255 : mech != null || sub != null ? 63 : 31);
            lastInput = tickCount;
        }
        if (action == 0 || tickCount < nextAction && action != SURFACE) return;
        if (action == 1 || action == 2 || action == 4 || action == 8) {
            int index = Integer.numberOfTrailingZeros(action);
            if (seat != 0 && index != model().doorForSeat(seat)) return;
            door(index, !active(action), false);
        } else if (seat == 0 && fuse() == 0) {
            switch (action) {
                case IGNITION -> engine(!active(IGNITION));
                case SURFACE -> { if (sub == null) return; sub.surface(); }
                case LIGHTS, PARK, SIGNAL_L, SIGNAL_R -> flag(action, !active(action));
                case SIREN, BEACON -> {
                    if (spec.enabled(POLICE) && !broken(VehiclePart.BAR)) flag(action, !active(action));
                }
                case HORN -> {
                    if (tickCount >= nextHorn) {
                        sound(switch (model()) {
                            case BICYCLE -> "bike_bell";
                            case SPEEDBOAT, SUBMARINE -> "boat_horn";
                            case DAYUN, BUS, TRAIN -> "truck_horn";
                            default -> "horn";
                        });
                        nextHorn = tickCount + 12;
                    }
                }
                default -> { return; }
            }
        }
        nextAction = tickCount + 3;
    }

    @Override public boolean isPickable() {
        return isAlive() && !(level().isClientSide && rootCar().hasPassenger(rider -> rider instanceof Player p && p.isLocalPlayer()));
    }
    @Override public boolean canBeCollidedWith() { return isAlive(); }
    @Override public boolean dismountsUnderwater() { return model() != VehicleModel.SUBMARINE && super.dismountsUnderwater(); }
    @Override public boolean canCollideWith(Entity other) { return other instanceof VehicleEntity && other.isAlive(); }
    @Override public float maxUpStep() { return (float) (spec == null ? model().stepHeight() : spec.stepHeight()); }

    @Override protected AABB makeBoundingBox() {
        return VehicleCollision.bounds(this);
    }

    public Vec3 world(Vec3 point) { return position().add(point.yRot(-getYRot() * Mth.DEG_TO_RAD)); }
    public Vec3 local(Vec3 point) { return point.subtract(position()).yRot(getYRot() * Mth.DEG_TO_RAD); }
    public Vec3 steeringCenter() { return VehicleMesh.of(model()).steering(); }
    @Override public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(model().flying() || mech != null ? 4.6 : model() == VehicleModel.TANK ? 4 : 1.15);
    }

    public @Nullable VehicleMesh.Hit clipMesh(Vec3 start, Vec3 end) {
        return clipMesh(start, end, 1f);
    }

    public @Nullable VehicleMesh.Hit clipMesh(Vec3 start, Vec3 end, float delta) {
        return (isCarriage() ? VehicleMesh.carriage() : VehicleMesh.of(model())).clip(this, local(start), local(end), delta);
    }

    @Nullable VehicleMesh.Hit clipShot(Vec3 start, Vec3 end) {
        return clipMesh(start, end, 1f);
    }

    void hitByGun(@Nullable ServerPlayer shooter, @Nullable VehiclePart part, float damage) {
        rootCar().damage(part, damage, shooter);
    }

    /** 直接开始自毁倒计时：手榴弹、C4 等爆炸物命中时由 {@link VehicleCombat} 调用。 */
    void ignite(@Nullable ServerPlayer attacker) {
        if (engineCar != null) { engineCar.ignite(attacker); return; }
        if (level().isClientSide || fuse() > 0 || !isAlive()) return;
        ignitedBy = attacker == null ? null : attacker.getUUID();
        entityData.set(FUSE, Math.max(1, spec.get(DELAY) * 20));
        engine(false);
        flag(SIGNAL_L | SIGNAL_R, true);
    }

    @Override public boolean hurt(DamageSource source, float amount) {
        if (engineCar != null) return engineCar.hurt(source, amount);
        if (source.getDirectEntity() instanceof ServerPlayer p && p.isCreative() && p.isShiftKeyDown()) {
            discard();
            return true;
        }
        if (level().isClientSide) return false;
        // 被武器、投掷物或爆炸打中的结算规则统一由 VehicleCombat 管理。
        return VehicleCombat.onHurt(this, source, amount);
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
                if (part.key.startsWith("tyre_")) sound("puncture");
                if (part == VehiclePart.ROTOR) engine(false);
                for (int i = 0; i < 4; i++) if (part == VehiclePart.DOORS[i]) door(i, true, false);
                for (Entity rider : getPassengers()) if (rider instanceof Player p) {
                    p.displayClientMessage(Component.translatable("vehicle.failure", Component.translatable("vehicle." + part.key)), true);
                }
            }
        }
        entityData.set(HP, Math.max(0, health() - amount));
        level.sendParticles(ParticleTypes.CRIT, getX(), getY() + .8, getZ(), 6, .6, .25, .6, .1);
        // 自行车耐久耗尽只损坏，不进入自毁倒计时（手榴弹 / C4 仍可主动引爆）。
        if (model().selfDestructsOnDamage() && health() * 100 <= spec.get(HEALTH) * spec.get(CRITICAL)) ignite(attacker);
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
        if (level().isClientSide && !doorStateInitialized) {
            for (int i = 0; i < 4; i++) doorAngles[i] = prevDoorAngles[i] = active(1 << i) ? 1f : 0f;
            doorStateInitialized = true;
        } else {
            for (int i = 0; i < 4; i++) {
                prevDoorAngles[i] = doorAngles[i];
                float target = active(1 << i) ? 1f : 0f;
                float step = target > doorAngles[i] ? 0.105f : 0.125f;
                doorAngles[i] = Mth.approach(doorAngles[i], target, step);
            }
        }
        if (model().flying()) rotor = (rotor + rotorSpeed() * 1.28f) % Mth.TWO_PI;
        if (!(level() instanceof ServerLevel level)) { animate(); return; }
        if (isCarriage()) {
            if (engineCar == null || !engineCar.isAlive()) discard();
            return;
        }
        for (Entity rider : getPassengers()) {
            if (rider instanceof ServerPlayer p && (!mayRide(p) || seat(p) < 0)) p.stopRiding();
        }
        lock.tick();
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
        walkDeck();
        if (model() == VehicleModel.TANK) tank.tick(this, level);
        boolean unattended = !entityData.get(RIDERS).contains("0");
        if (tickCount - lastInput > 9) keys = 0;
        if (active(SIGNAL_L | SIGNAL_R) && tickCount % 16 == 0 && !unattended) sound("indicator");
        boolean airborne = !grounded();
        boolean flying = model().flying();
        boolean boat = model() == VehicleModel.SPEEDBOAT;
        double water = boat ? BoatWater.target(this) : sub != null ? BoatWater.depth(this) : Double.NaN;
        boolean afloat = Double.isFinite(water);
        if (mech != null) mech.beforeMove();
        boolean walking = mech != null && !mechVehicle();
        Vec3 motion;
        float turn;
        if (sub != null) {
            boolean running = !unattended && !active(PARK) && active(IGNITION) && fuse() == 0 && tickCount - lastInput <= 9;
            turn = sub.step(drive, spec, keys, running, water, broken());
            motion = new Vec3(0, sub.vertical(), drive.speed).yRot(-(getYRot() + turn * .5f) * Mth.DEG_TO_RAD);
            entityData.set(TELEGRAPH, sub.gear());
            entityData.set(DEPTH, afloat ? Math.max(0, Math.round(water * 10) / 10f) : 0f);
            flag(SURFACING, sub.emergency());
            flag(BRAKING, drive.braking);
        } else if (boat) {
            int input = unattended || active(PARK) || fuse() > 0 ? DriveTrain.HANDBRAKE : keys;
            turn = drive.boat(spec, input, active(IGNITION), afloat, broken());
            lift = BoatWater.lift(water - getY(), lift);
            motion = new Vec3(0, lift, drive.speed).yRot(-(getYRot() + turn * .5f + drive.slip) * Mth.DEG_TO_RAD);
            flag(BRAKING, drive.braking && !unattended);
        } else if (walking) {
            turn = mech.legs.step(this, level, mech.rider(0), keys);
            motion = mech.legs.velocity();
            drive.steering = turn / 8f;
        } else if (flying) {
            turn = flight.step(this, unattended || fuse() > 0 ? 0 : keys, active(IGNITION) && isVehicle());
            motion = flight.velocity;
            if (!level.isPositionEntityTicking(net.minecraft.core.BlockPos.containing(position().add(motion)))) {
                motion = new Vec3(0, motion.y, 0);
            }
            drive.speed = (float) motion.horizontalDistance();
            drive.steering = turn / 4;
            entityData.set(ROTOR_SPEED, flight.power);
        } else {
            if (boostTicks > 0) boostTicks--;
            if (oilTicks > 0) oilTicks--;
            if (grounded() && !unattended && fuse() == 0) org.agmas.noellesroles.vehicle.track.RaceTrack.touch(this);
            int input = unattended || active(PARK) || fuse() > 0 ? DriveTrain.HANDBRAKE : keys;
            var ground = level.getBlockState(net.minecraft.core.BlockPos.containing(getX(), getY() - .06, getZ()));
            boolean dirt = ground.is(net.minecraft.world.level.block.Blocks.GRAVEL) || ground.is(net.minecraft.tags.BlockTags.SAND)
                    || ground.is(net.minecraft.tags.BlockTags.DIRT);
            float grip = oilTicks > 0 ? .16f : isInWater() ? .32f : ground.getBlock().getFriction() > .9f ? .42f
                    : dirt && model() != VehicleModel.JEEP ? .72f : 1;
            flag(GRAVEL, grounded() && dirt && Math.abs(drive.speed) > .09);
            flag(BOOST, boostTicks > 0);
            flag(SLIPPERY, oilTicks > 0);
            turn = airborne ? 0 : drive.step(spec, input, active(IGNITION), grip, broken(), boostTicks > 0);
            if (train != null) {
                float limit = Math.abs(drive.speed) * 5;
                turn = drive.speed < 0 ? train.reverseTurn(drive.speed) : Mth.clamp(turn, -limit, limit);
                drive.slip = 0;
            }
            if (drive.skid && !skidding() && tickCount >= nextSkid) { sound("brake"); nextSkid = tickCount + 18; }
            if (drive.braking && !active(BRAKING) && Math.abs(drive.speed) > .18
                    && (model() == VehicleModel.DAYUN || model() == VehicleModel.BUS || model() == VehicleModel.TANK)) sound("air_brake");
            flag(SKID, drive.skid && !airborne);
            flag(BRAKING, drive.braking && !unattended);
            lift = Math.max(-2, lift - .08);
            motion = new Vec3(0, lift, drive.speed).yRot(-(getYRot() + turn * .5f + drive.slip) * Mth.DEG_TO_RAD);
        }
        Vec3 before = position();
        float oldYaw = getYRot();
        if (train != null && drive.speed < 0) motion = train.reverse(drive.speed, lift);
        if (!walking && !flying) motion = drive.withRecoil(motion);
        var hit = VehicleCollision.move(this, motion, turn);
        if (train != null) hit = train.follow(level, before, oldYaw, drive.speed, hit);
        flag(GROUND, hit.grounded() || afloat);
        Vec3 actual = position().subtract(before);
        var response = hit.resolve(model(), motion);
        if (verticalCollision) lift = response.velocity().y;
        if (sub != null && verticalCollision) sub.impact(response.velocity().y);
        if (airborne && hit.grounded() && motion.y < -.32) sound("land");
        float loss = drive.crashDamage(spec, response.lostSpeed());
        if (loss > 0 && tickCount >= nextImpact) {
            sound("crash");
            damage(flying && motion.y > .1 ? VehiclePart.ROTOR : drive.speed >= 0 ? VehiclePart.ENGINE : VehiclePart.RESERVOIR, loss, null);
            nextImpact = tickCount + 8;
        }
        if (walking) {
            mech.legs.afterMove(hit, response.velocity());
            drive.speed = (float) actual.horizontalDistance();
        } else if (flying) {
            flight.velocity = response.velocity();
            drive.speed = (float) actual.horizontalDistance();
        } else if (response.rebound()) {
            drive.rebound(response.velocity(), getYRot());
        } else if (horizontalCollision) {
            drive.speed *= (float) (response.velocity().horizontalDistance() / Math.max(.001, Math.abs(drive.speed)));
        }
        if (!walking && train == null && sub == null) contact.sweep(this, before, oldYaw);
        if (mech != null) mech.afterMove(level, actual);
        distance += flying || walking || sub != null ? actual.length() : actual.horizontalDistance();
        if (tickCount % 5 == 0) entityData.set(TRIP, (float) distance);
        entityData.set(CLIMB, (float) actual.y);
        if (usesFuel() && fuel() > 0) {
            double travel = flying ? Math.max(.13 * flight.power, actual.length()) : actual.horizontalDistance();
            if (sub != null) travel = actual.length();
            if (walking) travel = Math.max(mech.flying() ? .18 : 0, actual.length());
            // 悬停不产生位移：空军使用的直升机悬停改为按时间固定耗油（武装直升机不受影响）。
            boolean hovering = model() == VehicleModel.HELICOPTER && active(PARK) && !grounded();
            double drain = active(IGNITION) ? hovering ? HOVER_FUEL_PER_SECOND / 20
                    : travel * spec.get(CONSUMPTION) / 1000 : 0;
            if (broken(VehiclePart.RESERVOIR)) drain += .0125;
            if (drain > 0) entityData.set(LITRES, (float) Math.max(0, fuel() - drain));
            if (fuel() <= 0) engine(false);
        }
        entityData.set(VELOCITY, drive.speed);
        entityData.set(STEER, drive.steering);
        if (model().bike() || gunship != null || boat) attitude(actual);
        if (gunship != null) gunship.tick(this, level);
    }

    public float trackTurn;

    public void boost() {
        if (!active(IGNITION) || active(PARK) || boostTicks > 0) return;
        boostTicks = 32;
        drive.speed = Math.min(spec.get(SPEED) / 72f * 1.38f, drive.speed + .54f);
        sound("boost");
    }
    public void launch() { lift = .61; sound("jump"); }
    public void slowDown() { drive.speed *= .46f; boostTicks = 0; sound("brake"); }
    public void oilSlip() { oilTicks = 38; drive.slip += random.nextBoolean() ? 19 : -19; sound("brake"); }

    @Override public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        targetX = x; targetY = y; targetZ = z; targetYaw = yaw;
        lerp = distanceToSqr(x, y, z) > 64 ? 1 : 2;
    }

    private float lastRoll;
    public float bank(float partial) { return Mth.lerp(partial, lastRoll, roll); }

    // 与 CarRenderer 的绕轴顺序一致；Vec3 的 X/Z 旋转方向和模型矩阵相反。
    Vec3 tilted(Vec3 p) {
        double h = model().bike() ? 0 : model().cushion;
        return p.subtract(0, h, 0).zRot(-roll * Mth.DEG_TO_RAD).xRot(-pitch * Mth.DEG_TO_RAD).add(0, h + bounce, 0);
    }

    Vec3 untilted(Vec3 p) {
        double h = model().bike() ? 0 : model().cushion;
        return p.subtract(0, h + bounce, 0).xRot(pitch * Mth.DEG_TO_RAD).zRot(roll * Mth.DEG_TO_RAD).add(0, h, 0);
    }

    private void attitude(Vec3 travel) {
        boolean boat = model() == VehicleModel.SPEEDBOAT;
        pitch = model().bike() ? 0 : Mth.lerp(.22f, pitch, model().flying() ? (float) travel.yRot(getYRot() * Mth.DEG_TO_RAD).z * 7
                : boat ? -speed() * 4.5f : active(BRAKING) ? Math.abs(speed()) * 2 : 0);
        lastRoll = roll;
        float tilt = steering() * (model().flying() ? -10 : Math.abs(speed()) * 3);
        if (model().bike()) {
            float factor = model() == VehicleModel.BICYCLE ? 23 : 34;
            tilt = grounded() ? factor * Mth.clamp(steering() * Math.abs(speed()) * 3.4f, -1, 1) : 0;
        } else if (boat) tilt = steering() * Mth.clamp(speed() * 12, -12, 12);
        roll = Mth.lerp(model().bike() ? .28f : .19f, roll, tilt);
        bounce = Mth.lerp(.35f, bounce, grounded() ? Mth.clamp(-climb() * .24f, -.12f, .09f) : 0);
    }

    private void animate() {
        if (lerp > 0) {
            float old = getYRot();
            lerpPositionAndRotationStep(lerp--, targetX, targetY, targetZ, targetYaw, 0);
            setBoundingBox(makeBoundingBox());
            if (model() == VehicleModel.TANK) trackTurn += Mth.wrapDegrees(getYRot() - old) * Mth.DEG_TO_RAD * 1.205f / .404f;
            for (Entity rider : getPassengers()) if (rider instanceof Player p && p.isLocalPlayer() && !gunner(p)
                    && !(model() == VehicleModel.GUNSHIP && seat(p) == 1)
                    && (mech == null || mechVehicle() && seat(p) == 0)) {
                VehicleEntity body = seatBody(seat(p));
                float delta = body == this ? Mth.wrapDegrees(getYRot() - old) : Mth.wrapDegrees(body.getYRot() - body.yRotO);
                p.setYRot(p.getYRot() + delta);
                p.yRotO += delta;
            }
        }
        boolean boat = model() == VehicleModel.SPEEDBOAT;
        attitude(model().flying() ? position().subtract(xo, yo, zo) : Vec3.ZERO);
        lastWheelAngle = wheelAngle;
        if (model().wheels() != 0) wheelAngle += speed() / (float) model().wheelRadius();
        else if (model() == VehicleModel.SUBMARINE) wheelAngle += speed() * 2.8f;
        else if (boat) {
            wheelAngle += speed() * 2.2f;
            if (grounded() && Math.abs(speed()) > .09 && tickCount % 2 == 0) {
                for (int side = -1; side <= 1; side += 2) {
                    Vec3 pos = world(new Vec3(side * 1.04, BoatWater.DRAFT, -2.45));
                    var wake = new Vec3(side * .14, .05, -.22).yRot(-getYRot() * Mth.DEG_TO_RAD);
                    level().addParticle(ParticleTypes.SPLASH, pos.x, pos.y, pos.z, wake.x, wake.y, wake.z);
                }
            }
        }
        previousSteer = Mth.approach(previousSteer, steering(), .13f);
        if (fuse() > 0 || broken(VehiclePart.ENGINE) && tickCount % 4 == 0) {
            Vec3 hood = world(new Vec3(0, model().cushion + .47, model().flying() ? -.7 : model().length * .36));
            level().addParticle(ParticleTypes.LARGE_SMOKE, hood.x, hood.y, hood.z, 0, .09, 0);
            if (fuse() > 0) level().addParticle(ParticleTypes.FLAME, hood.x, hood.y, hood.z, 0, .12, 0);
        }
    }

    @Override protected void addAdditionalSaveData(CompoundTag data) {
        data.put("Spec", spec.save());
        data.putDouble("Odometer", distance);
        lock.save(data);
        if (train != null) train.save(data);
        if (mech != null) mech.save(data);
        if (gunship != null) gunship.save(data);
        if (model() == VehicleModel.TANK) {
            data.putFloat("Turret", turretYaw());
            data.putFloat("Elevation", gunPitch());
            data.putInt("Reload", reloadTicks());
        }
        data.put("Wear", entityData.get(WEAR).copy());
        data.putFloat("HP", health());
        data.putFloat("Fuel", fuel());
        data.putInt("Fuse", fuse());
        data.putInt("Flags", flags() & ~(IGNITION | BRAKING | SIREN));
        if (ignitedBy != null) data.putUUID("IgnitedBy", ignitedBy);
    }

    @Override protected void readAdditionalSaveData(CompoundTag data) {
        configure(VehicleSpec.read(data.getCompound("Spec")));
        lock.load(data);
        if (train != null) train.load(data);
        if (gunship != null) gunship.load(data);
        if (mech != null) {
            mech.load(data);
            setBoundingBox(makeBoundingBox());
        }
        if (model() == VehicleModel.TANK) {
            setTurret(Mth.wrapDegrees(data.getFloat("Turret")), Mth.clamp(data.getFloat("Elevation"), -12, 30));
            setReloadTicks(Mth.clamp(data.getInt("Reload"), 0, TankControl.RELOAD_TICKS));
        }
        distance = Math.max(0, data.getDouble("Odometer"));
        if (data.contains("HP")) entityData.set(HP, Mth.clamp(data.getFloat("HP"), 0, spec.get(HEALTH)));
        if (data.contains("Fuel")) entityData.set(LITRES, Mth.clamp(data.getFloat("Fuel"), 0, capacity()));
        entityData.set(FUSE, Mth.clamp(data.getInt("Fuse"), 0, 600));
        entityData.set(FLAGS, data.getInt("Flags") & (15 | LIGHTS | BEACON | SIGNAL_L | SIGNAL_R | PARK));
        entityData.set(WEAR, data.getCompound("Wear").copy());
        if (data.hasUUID("IgnitedBy")) ignitedBy = data.getUUID("IgnitedBy");
        int broken = 0;
        for (VehiclePart part : VehiclePart.values()) if (spec.independent(part) && remaining(part) <= 0) broken |= part.bit();
        entityData.set(BROKEN, broken);
        lock.syncFlags();
    }
}
