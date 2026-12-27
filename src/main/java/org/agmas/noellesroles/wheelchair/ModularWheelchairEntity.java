package org.agmas.noellesroles.wheelchair;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.network.syncher.*;
import net.minecraft.world.level.Level;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import org.agmas.noellesroles.ModDataComponentTypes;
import org.agmas.noellesroles.content.entity.WheelchairEntity;
import org.agmas.noellesroles.init.*;
import java.util.*;
import static org.agmas.noellesroles.wheelchair.ChairData.*;
import static org.agmas.noellesroles.wheelchair.ModuleInteractionCondition.*;

public final class ModularWheelchairEntity extends WheelchairEntity {
    // 同步字段编号按静态声明顺序分配，直接对应网络包字段下标；只能在末尾追加，
    // 禁止插入、删除或重排，否则新服务端与已发布客户端会在 set_entity_data 上因字段类型不符而断开。
    private static final EntityDataAccessor<org.joml.Vector3f> BODY_POSE =
        SynchedEntityData.defineId(ModularWheelchairEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Integer> GROUNDED_TRACKS =
        SynchedEntityData.defineId(ModularWheelchairEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<org.joml.Vector3f> BODY_SIZE =
        SynchedEntityData.defineId(ModularWheelchairEntity.class, EntityDataSerializers.VECTOR3);
    // 保留旧版同步字段及编号，新版的主碰撞箱始终从实体脚底开始。
    private static final EntityDataAccessor<Float> CLEARANCE =
        SynchedEntityData.defineId(ModularWheelchairEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<org.joml.Vector3f> DRIVE =
        SynchedEntityData.defineId(ModularWheelchairEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Integer> STEERING =
        SynchedEntityData.defineId(ModularWheelchairEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<org.joml.Vector3f> PIVOT =
        SynchedEntityData.defineId(ModularWheelchairEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<org.joml.Vector3f> DIFFERENTIAL =
        SynchedEntityData.defineId(ModularWheelchairEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Integer> DRIVER_ID =
        SynchedEntityData.defineId(ModularWheelchairEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<org.joml.Vector3f> AXLE_FORWARD =
        SynchedEntityData.defineId(ModularWheelchairEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Float> WHEEL_INERTIA =
        SynchedEntityData.defineId(ModularWheelchairEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<org.joml.Vector3f> DRIVE_FACTORS =
        SynchedEntityData.defineId(ModularWheelchairEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Boolean> ROTOR_ACTIVE =
        SynchedEntityData.defineId(ModularWheelchairEntity.class, EntityDataSerializers.BOOLEAN);
    // 锚点拆分为整数坐标和局部偏移，避免远离世界原点时丢失精度。
    private static final EntityDataAccessor<BlockPos> GRAPPLE_BLOCK =
        SynchedEntityData.defineId(ModularWheelchairEntity.class, EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<org.joml.Vector3f> GRAPPLE_OFFSET =
        SynchedEntityData.defineId(ModularWheelchairEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Float> ROPE_LENGTH =
        SynchedEntityData.defineId(ModularWheelchairEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<String> FRAME =
        SynchedEntityData.defineId(ModularWheelchairEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<CompoundTag> SEAT_ANCHORS =
        SynchedEntityData.defineId(ModularWheelchairEntity.class, EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<CompoundTag> VIEW_LOCKS =
        SynchedEntityData.defineId(ModularWheelchairEntity.class, EntityDataSerializers.COMPOUND_TAG);
    final Map<String, SlotSpec> slots = new TreeMap<>();
    final Map<String, ModuleInstance> modules = new TreeMap<>();
    private final Map<String, WheelchairModuleEntity> parts = new HashMap<>();
    private final Map<String, Work> work = new HashMap<>();
    int revision;
    final ChairAssemblyState assemblyState = new ChairAssemblyState(
        slots, modules, this::frame, this::changed, () -> { if (!hasSeat()) ejectPassengers(); });
    int slotLimit() { return assemblyState.slotLimit(); }
    void setSlotLimit(int limit) {
        assemblyState.setSlotLimit(limit);
        revision++;
    }
    private ChairBodyPose previousPose = ChairBodyPose.LEVEL;
    private ChairBodyPose currentPose = ChairBodyPose.LEVEL;

    public ChairBodyPose bodyPose(float delta) {
        return level().isClientSide ? previousPose.lerp(currentPose, delta) : currentPose;
    }

    /** 不可跳跃地图下的步高上限：低于一格，履带可以提供提升但不能直接越过一格高。 */
    private static final float NO_JUMP_MAX_UP_STEP = 0.9F;
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(BODY_POSE, new org.joml.Vector3f());
        builder.define(ROTOR_ACTIVE, false);
        builder.define(FRAME, ChairFrame.STANDARD.name());
        builder.define(SEAT_ANCHORS,new CompoundTag());
        builder.define(VIEW_LOCKS,new CompoundTag());
        builder.define(DRIVER_ID,-1); builder.define(AXLE_FORWARD,new org.joml.Vector3f()); builder.define(STEERING,0); builder.define(PIVOT,new org.joml.Vector3f()); builder.define(DIFFERENTIAL,new org.joml.Vector3f());
        builder.define(GROUNDED_TRACKS, 0); builder.define(DRIVE, new org.joml.Vector3f());
        builder.define(WHEEL_INERTIA, 1f);
        builder.define(BODY_SIZE, new org.joml.Vector3f(.8f, .56f, .8f));
        builder.define(CLEARANCE, 0f);
        builder.define(DRIVE_FACTORS, new org.joml.Vector3f());
        builder.define(GRAPPLE_BLOCK, BlockPos.ZERO);
        builder.define(GRAPPLE_OFFSET, new org.joml.Vector3f());
        builder.define(ROPE_LENGTH, 0f);
    }
    @Override public float maxUpStep() {
        float step = super.maxUpStep() + (onGround() ? entityData.get(GROUNDED_TRACKS) * .5f : 0);
        var game = SREGameWorldComponent.KEY.maybeGet(level()).orElse(null);
        if (game != null && game.isRunning() && !game.isJumpAvailable()) {
            step = Math.min(step, NO_JUMP_MAX_UP_STEP);
        }
        return step;
    }
    // Chassis-local lateral and forward drive, followed by the longitudinal left/right difference.

    private final BearingKinematics bearings = new BearingKinematics();
    private String riddenSeat = "";

    @Override protected void steerRidden(Player player) {
        switch (entityData.get(STEERING)) {
            case 2 -> {
                float before=getYRot();
                var pivot=new net.minecraft.world.phys.Vec3(entityData.get(PIVOT));
                var offset=pivot.yRot((float)Math.toRadians(-before))
                    .subtract(pivot.yRot((float)Math.toRadians(-player.getYRot())));
                move(MoverType.SELF,offset);
                setYRot(player.getYRot());
            }
            default -> { } // Ground contacts supply steering.
        }
    }

    private float driveSpeed;
    private static final double MAX_FLIGHT_HEIGHT = 12;
    private int verticalInput;

    public void setFlightInput(boolean climb, boolean descend) {
        verticalInput = (climb ? 1 : 0) - (descend ? 1 : 0);
    }

    @Override public boolean isNoGravity() {
        return super.isNoGravity() || entityData.get(ROTOR_ACTIVE);
    }

    // 取机身下方九条垂线中最高的碰撞面。全部落空时缓降，避免跨入深谷后继续爬升。
    private double climbLimit() {
        double limit = -.18;
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                Vec3 start = position().add(x * .55, .05, z * .55);
                var hit = level().clip(new net.minecraft.world.level.ClipContext(start,
                    start.add(0, -MAX_FLIGHT_HEIGHT - .3, 0),
                    net.minecraft.world.level.ClipContext.Block.COLLIDER,
                    net.minecraft.world.level.ClipContext.Fluid.NONE, this));
                if (hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK)
                    limit = Math.max(limit, hit.getLocation().y + MAX_FLIGHT_HEIGHT - getY());
            }
        }
        return limit;
    }

    private void flyRotor() {
        Vec3 velocity = getDeltaMovement();
        double limit = climbLimit();
        double target = Math.min(verticalInput * .22, limit);
        // 关闭原版重力后统一积分。升力沿桨面法线，垂直分量补偿重力并调节升降速度。
        Vec3 normal = currentPose.world(Vec3.ZERO, getYRot(), new Vec3(0, 1, 0))
            .subtract(0, currentPose.height(), 0);
        double lift = Math.max(0, .08 + (target - velocity.y) * .4) / normal.y;
        Vec3 next = velocity.add(normal.scale(lift)).add(0, -.08, 0);
        setDeltaMovement(next.x, Math.min(next.y, limit), next.z);
        fallDistance = 0;
    }

    private static final class WheelCommand {
        float value, start, target;
        int elapsed, duration;

        void update(float requested,boolean turning, float response) {
            if (!turning) {
                duration=0;
                value=requested;
                return;
            }
            if (duration==0 || requested!=target) {
                start=value;
                target=requested;
                elapsed=0;
                // 只延长差速转向的换向时间，直行仍直接响应油门。
                duration=Math.max(1,Math.round(10*Math.abs(target-start)/response));
            }
            elapsed=Math.min(duration,elapsed+1);
            float t=(float)elapsed/duration;
            // Cubic Bezier with endpoint tangents of zero (control values 0,0,1,1).
            value=elapsed==duration ? target : start+(target-start)*t*t*(3-2*t);
        }
        void reset() { value=0; duration=0; }
    }
    private final WheelCommand leftWheel=new WheelCommand(), rightWheel=new WheelCommand();
    private long moduleWeight;
    private float poweredMotorOutput;

    double winchLoad() {
        // 底盘自重 8，每位乘员 4，嵌套模块各计一次。
        return 8.0 + moduleWeight + 4.0 * getPassengers().size();
    }

    double winchPower() {
        return isStunned() || battery() == null ? 0 : poweredMotorOutput;
    }

    private void resetDrive() {
        rollingVelocity.zero();
        driveSpeed = 0;
        leftWheel.reset();
        rightWheel.reset();
    }

    void attachRope(BlockPos block, Vec3 point) {
        entityData.set(GRAPPLE_BLOCK, block);
        entityData.set(GRAPPLE_OFFSET, point.subtract(Vec3.atLowerCornerOf(block)).toVector3f());
    }

    void setRopeLength(double length) {
        entityData.set(ROPE_LENGTH, (float) length);
    }

    public float ropeLength() { return entityData.get(ROPE_LENGTH); }

    private void applyGrappleMotion() {
        float length = ropeLength();
        if (length <= 0) return;
        var anchor = Vec3.atLowerCornerOf(entityData.get(GRAPPLE_BLOCK)).add(new Vec3(entityData.get(GRAPPLE_OFFSET)));
        var velocity = getDeltaMovement();
        var constrained = ChairGrapplePhysics.constrain(anchor.subtract(position()), velocity, length);
        if (constrained != velocity) {
            setDeltaMovement(constrained);
            hasImpulse = true;
        }
    }
    private record BearingControl(String joint, boolean following, float yaw) {}
    private final Map<UUID, BearingControl> bearingControls = new HashMap<>();
    private UUID rotorFollower;

    // 多桨按挂点路径选取首个工作桨作为转轴，失电后必须重新启动。
    private String activeRotor() {
        boolean powered = hasPoweredMotor();
        for (var entry : modules.entrySet()) {
            var module = entry.getValue();
            if (!module.enabled() || !behavior(module).equals("propeller")) continue;
            if (powered) return entry.getKey();
            entry.setValue(module.enabled(false));
            revision++;
        }
        return "";
    }

    private String seatBearing(String seat) {
        for (String joint = parent(seat); !joint.isEmpty(); joint = parent(joint)) {
            var ancestor = modules.get(joint);
            if (ancestor != null && behavior(ancestor).equals("slew_bearing")) return joint;
        }
        return "";
    }

    void toggleBearing(Player rider) {
        if (!hasPassenger(rider)) return;
        UUID uuid = rider.getUUID();
        if (rider == getControllingPassenger() && entityData.get(ROTOR_ACTIVE)) {
            rotorFollower = uuid.equals(rotorFollower) ? null : uuid;
            tell(rider, rotorFollower == null ? "rotor_hold" : "rotor_follow");
            return;
        }
        String joint = seatBearing(passengerSeats.getOrDefault(uuid, ""));
        if (joint.isEmpty()) return;
        var control = bearingControls.get(uuid);
        boolean following = control == null || !control.joint().equals(joint) || !control.following();
        bearingControls.put(uuid, new BearingControl(joint, following, Float.NaN));
    }

    private void coast(float resistance) {
        float next = DrivePhysics.advance(driveSpeed, 0, 0, resistance, entityData.get(WHEEL_INERTIA));
        if (driveSpeed > 0) rollingVelocity.mul(next / driveSpeed);
        driveSpeed = next;
    }

    private static final float DIFFERENTIAL_STEERING_RESPONSE = .55f;
    private final org.joml.Vector3f rollingVelocity = new org.joml.Vector3f();

    private boolean hasRoadContact() {
        var factors = entityData.get(DRIVE_FACTORS);
        return onGround() && (factors.y > 0 || factors.z > 0);
    }

    @Override protected net.minecraft.world.phys.Vec3 getRiddenInput(Player player, net.minecraft.world.phys.Vec3 input) {
        if (!hasRoadContact() || isStunned() || entityData.get(ROTOR_ACTIVE)) return Vec3.ZERO;
        return new net.minecraft.world.phys.Vec3(rollingVelocity.x,0,rollingVelocity.y).normalize();
    }
    @Override protected float getRiddenSpeed(Player player) {
        if (!hasRoadContact() || isStunned() || entityData.get(ROTOR_ACTIVE)) return 0;
        return super.getRiddenSpeed(player)*(float)Math.hypot(rollingVelocity.x,rollingVelocity.y);
    }
    @Override protected void tickRidden(Player player, net.minecraft.world.phys.Vec3 input) {
        super.tickRidden(player,input);
        if (isStunned()) { resetDrive(); applyGrappleMotion(); return; }
        if (entityData.get(ROTOR_ACTIVE)) {
            resetDrive();
            if (isControlledByLocalInstance()) flyRotor();
            applyGrappleMotion();
            return;
        }
        if (!hasRoadContact()) {
            // 实体水平动量交由原版空气阻尼处理。轮速只为落地衔接保留，不再推进或转向。
            float retention = horizontalCollision ? 0f : .91f;
            driveSpeed *= retention;
            rollingVelocity.mul(retention);
            rollingVelocity.z = 0;
            leftWheel.reset();
            rightWheel.reset();
            applyGrappleMotion();
            return;
        }
        float throttle=(float)super.getRiddenInput(player,input).z;
        float steer=-Math.signum(player.xxa);
        boolean turning=steer!=0;
        var differential = entityData.get(DIFFERENTIAL);
        boolean differentialDrive = differential.lengthSquared() > 1e-7f;
        float response = differentialDrive ? DIFFERENTIAL_STEERING_RESPONSE : 1f;
        leftWheel.update(turning ? steer : throttle,turning,response);
        rightWheel.update(turning ? -steer : throttle,turning,response);

        var axle=entityData.get(AXLE_FORWARD);
        var target=new org.joml.Vector3f(entityData.get(DRIVE)).sub(axle).mul(throttle);
        target.fma((leftWheel.value+rightWheel.value)*.5f,axle)
            .fma((leftWheel.value-rightWheel.value)*.5f, differential);
        var factors = entityData.get(DRIVE_FACTORS);
        if (target.lengthSquared() > 1e-7f && factors.y > 0) {
            // 换向先刹停，避免将前进动量瞬间翻转。
            if (target.dot(rollingVelocity) < 0) {
                coast(factors.z + factors.y);
            } else {
                driveSpeed = DrivePhysics.advance(driveSpeed, factors.x, factors.y, factors.z, entityData.get(WHEEL_INERTIA));
                rollingVelocity.set(target).mul(driveSpeed);
            }
        } else {
            coast(factors.z);
        }
        if (rollingVelocity.lengthSquared()<1e-7f) rollingVelocity.zero();
        applyGrappleMotion();
        // 车辆模拟中的横摆角速度需要受限。差速轴承在窄轮距、高动力配置下会解出很大的
        // 瞬时角速度，直接套用会表现成原地陀螺旋转。低速保留灵活性，高速逐步收紧上限。
        float turnSpeed = Math.abs(super.getRiddenSpeed(player)) * (float)Math.hypot(rollingVelocity.x, rollingVelocity.y);
        float maxTurn = differentialDrive ? Math.max(4f, 7f - turnSpeed * 5f) : 32f;
        float turn=entityData.get(STEERING)==2 ? 0 : net.minecraft.util.Mth.clamp(
            (float)Math.toDegrees(rollingVelocity.z*super.getRiddenSpeed(player)),-maxTurn,maxTurn);
        setYRot(getYRot() + turn);
        yBodyRot = yHeadRot = getYRot();
    }
    public ChairFrame frame() { return ChairFrame.parse(entityData.get(FRAME)); }
    public boolean isFourWheel() { return frame() == ChairFrame.FOUR_WHEEL; }
    void setFrame(ChairFrame frame) { entityData.set(FRAME, frame.name()); }

    /** 碰撞箱来自同步数据；{@code LivingEntity#getDimensions(Pose)} 是 final，只能覆写默认尺寸这一层。 */
    @Override protected EntityDimensions getDefaultDimensions(Pose pose) {
        if (entityData == null) return super.getDefaultDimensions(pose);
        var size = entityData.get(BODY_SIZE);
        return EntityDimensions.scalable(Math.max(size.x, size.z), size.y);
    }

    // 始终让原版移动、落地和传送共用实体脚底，轮组悬挂仅影响姿态与驱动。
    @Override protected AABB makeBoundingBox() {
        if (entityData == null) return super.makeBoundingBox();
        return ChairCollisionBounds.box(position(), entityData.get(BODY_SIZE));
    }

    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (BODY_SIZE.equals(key)) {
            var size = entityData.get(BODY_SIZE);
            if (Math.abs(getBbWidth() - Math.max(size.x, size.z)) > .01 || Math.abs(getBbHeight() - size.y) > .01)
                refreshDimensions();
            setBoundingBox(makeBoundingBox());
        }
    }

    /** 车身范围按模型的主要结构取值，不计座椅、门、灯、旋翼等附件。 */
    private void updateCollisionBody(ChairBodyPose pose, Map<String, SlotSpec> mounts, boolean supported, boolean placing) {
        var bounds = new ChairCollisionBounds(pose, getYRot());
        bounds.add(Vec3.ZERO, 0, isFourWheel() ? .4375 : .4, isFourWheel() ? 1 : .4,
                frame() == ChairFrame.BICYCLE ? .8 : .56);
        for (var entry : modules.entrySet()) {
            var module = entry.getValue();
            var mount = mounts.get(entry.getKey());
            if (mount == null || !"vehicle_body".equals(behavior(module))) continue;
            boolean mini = module.type().getPath().equals("mini_helicopter");
            double scale = mount.size() / .34;
            bounds.add(mount.position(), mount.yaw() + module.rotation(),
                    (mini ? .44 : .72) * scale, (mini ? .56 : 1.06) * scale, (mini ? 1.48 : .76) * scale);
        }
        var size = bounds.size(supported);
        var previous = entityData.get(BODY_SIZE);
        if (previous.equals(size)) return;
        // 放置时必须交给物品逻辑检查完整尺寸，不能用旧的小盒绕过检查。
        if (!placing) {
            size = ChairCollisionBounds.fit(previous, size, candidate ->
                    !level().getBlockCollisions(this, ChairCollisionBounds.box(position(), candidate)).iterator().hasNext());
        }
        if (!previous.equals(size)) entityData.set(BODY_SIZE, size);
    }

    // 转弯导致外包盒变宽时，禁止原版按正方形宽度自动挪车。放置时另行检查真实包围盒。
    @Override public boolean fudgePositionAfterSizeChange(EntityDimensions previous) {
        return false;
    }

    void prepareCollision() {
        var resolved = new TreeMap<String, SlotSpec>();
        var support = new ChairGroundSupport();
        var preview = new BearingKinematics();
        preview.load(bearings.save(), bearings.legacyWorldAngles());
        preview.begin();
        for (var entry : slots.entrySet()) {
            String path = entry.getKey();
            var module = modules.get(path);
            var def = module == null ? null : ChairCatalog.INSTANCE.definitions.get(module.type());
            var mount = preview.resolve(path, entry.getValue(), module, def == null ? "" : def.behavior(),
                    getYRot(), 0, Float.NaN);
            resolved.put(path, mount);
            if (ChairGroundSupport.runningGear(def)) support.probe(this, path, mount.position(), def);
        }
        updateCollisionBody(support.solve(), resolved, support.supportsBase(), true);
    }

    private boolean initialized;
    private record Work(Context ctx, ModuleInteractionCondition condition, ItemStack held, boolean installing, int start) {}

    public ModularWheelchairEntity(EntityType<? extends Mob> type, Level level) { super(type, level); }
    @Override public boolean usesDurability() { return false; }

    /**
     * 改装轮椅车体不参与投射物命中判定：飞刀、飞斧、手榴弹、箭矢、子弹射线等都应直接穿过车体，
     * 命中只由乘员自身的受击盒结算（见 {@link #isPickable()} 仅用于交互选中，不受影响）。
     */
    @Override public boolean canBeHitByProjectile() { return false; }

    /** 可乘坐人数等于已安装的座位模块数量，没有座位时不能载人。 */
    @Override protected int seatCapacity() {
        int seats = 0;
        for (var module : modules.values()) if (behavior(module).equals("seat")) seats++;
        return seats;
    }

    /**
     * 驾驶者判定：有车锁时只有持锁的乘客可以驾驶，没有车锁时由首位上车的乘客驾驶。
     * 其余乘客的输入不会驱动车辆。
     */
    @Override public LivingEntity getControllingPassenger() {
        if (!level().isClientSide) return chooseDriver();
        var driver=level().getEntity(entityData.get(DRIVER_ID));
        return driver instanceof Player player && hasPassenger(player) ? player : null;
    }
    private Player chooseDriver() {
        Player first=null;
        var lock=getVehicleLock();
        for (var passenger:getPassengers()) if (passenger instanceof Player player && player.isAlive()) {
            // 交互被封印（禁止右键交互）的玩家拿不到驾驶权（即使有其它路径把他塞上了车）。
            if (player.hasEffect(ModEffects.INTERACT_BANED)) continue;
            if (first==null) first=player;
            if (lock!=null && player.getInventory().contains(stack -> WheelchairLockItem.matches(stack,lock))) return player;
        }
        return lock == null ? first : null;
    }
    @Override protected boolean passengerNeedsKey() { return false; }

    private final Map<UUID,String> passengerSeats=new HashMap<>();
    public boolean isViewLockedFor(Player player) {
        return entityData.get(VIEW_LOCKS).getBoolean(player.getStringUUID());
    }
    @Override protected void positionRider(Entity passenger, MoveFunction move) {
        if (!hasPassenger(passenger)) return;
        var coords=entityData.get(SEAT_ANCHORS).getCompound(passenger.getStringUUID());
        var anchor=new net.minecraft.world.phys.Vec3(coords.getDouble("x"),coords.getDouble("y"),coords.getDouble("z"));
        if (coords.isEmpty()) {
            // 锚点还没同步时：服务端用该乘客自己的座位挂点兜底，客户端保持原位等待同步，
            // 否则多名乘客会在同一 tick 全部被摆到车体原点。
            var spec=level().isClientSide ? null : slots.get(passengerSeats.getOrDefault(passenger.getStringUUID(),""));
            if (spec==null) return;
            anchor=spec.position();
        }
        var pos = currentPose.world(position(), getYRot(), anchor);
        move.accept(passenger,pos.x,pos.y - .5,pos.z);
    }

    private boolean hasSeat() {
        return modules.values().stream().anyMatch(module -> behavior(module).equals("seat"));
    }

    /** 找出一个还没人坐的座位，没有空位时返回空串。 */
    private String freeSeat() {
        for (var entry : modules.entrySet())
            if (behavior(entry.getValue()).equals("seat") && !passengerSeats.containsValue(entry.getKey())) return entry.getKey();
        return "";
    }

    private static String parent(String path) { return ChairAssemblyState.parent(path); }

    private static boolean below(String path, String root) { return ChairAssemblyState.below(path, root); }

    boolean hasChildren(String path) { return assemblyState.hasChildren(path); }

    long weight(String path) { return assemblyState.weight(path); }

    public static SlotSpec transform(SlotSpec child, SlotSpec before, SlotSpec after, boolean inherit) {
        return ChairAssemblyState.transform(child, before, after, inherit);
    }

    static SlotSpec atMount(SlotSpec child, SlotSpec mount, boolean inherit) {
        return ChairAssemblyState.atMount(child, mount, inherit);
    }

    SlotSpec oriented(String id) { return assemblyState.oriented(id); }

    void rotate(String id,float angle) { assemblyState.rotate(id, angle); }

    boolean canInstall(String id, net.minecraft.resources.ResourceLocation type) {
        return assemblyState.canInstall(id, type);
    }

    boolean canInstall(String id, ModuleInstance module) {
        return assemblyState.canInstall(id, module, false);
    }

    boolean canInstall(String id, ModuleInstance module, boolean ignoreRules) {
        return assemblyState.canInstall(id, module, ignoreRules);
    }

    ModuleInstance detached(String id) { return assemblyState.detached(id); }

    ItemStack copyTree(String id) { return assemblyState.copyTree(id); }

    ItemStack removeTree(String id) { return assemblyState.removeTree(id); }

    void removeTreeSilent(String id) { assemblyState.removeTreeSilent(id); }

    void replaceModule(String id, ModuleInstance next) {
        assemblyState.replaceModule(id, next, false);
    }

    void replaceModule(String id, ModuleInstance next, boolean ignoreRules) {
        assemblyState.replaceModule(id, next, ignoreRules);
    }

    void updateSlot(String id, SlotSpec spec) {
        assemblyState.updateSlot(id, spec, false);
    }

    void updateSlot(String id, SlotSpec spec, boolean ignoreRules) {
        assemblyState.updateSlot(id, spec, ignoreRules);
    }

    void restore(WheelchairAssembly assembly) {
        clearAttachments();
        revision++;
        chargeTicks.clear();
        assemblyState.restore(assembly);
        initialized = true;
    }

    WheelchairAssembly assembly() { return assemblyState.assembly(); }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("ChairFrame", frame().name());
        tag.putString("RiddenSeat",riddenSeat);
        var assignments=new CompoundTag();
        passengerSeats.forEach((uuid,seat)->assignments.putString(uuid.toString(),seat));
        tag.put("PassengerSeats",assignments);
        writeBearingAngles(tag);
        if (initialized) tag.put("Assembly", WheelchairAssembly.CODEC.encodeStart(registryAccess().createSerializationContext(NbtOps.INSTANCE), assembly()).getOrThrow());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setFrame(tag.contains("ChairFrame") ? ChairFrame.parse(tag.getString("ChairFrame"))
            : tag.getBoolean("FourWheel") ? ChairFrame.FOUR_WHEEL : ChairFrame.STANDARD);
        riddenSeat=tag.getString("RiddenSeat");
        var assignments=tag.getCompound("PassengerSeats");
        passengerSeats.clear();
        for (String key : assignments.getAllKeys()) {
            try { passengerSeats.put(UUID.fromString(key),assignments.getString(key)); }
            catch (IllegalArgumentException ignored) {}
        }
        if (tag.contains("Assembly")) restore(WheelchairAssembly.CODEC.parse(registryAccess().createSerializationContext(NbtOps.INSTANCE), tag.get("Assembly")).getOrThrow());
        readBearingAngles(tag);
    }

    private void writeBearingAngles(CompoundTag tag) {
        tag.put(bearings.legacyWorldAngles() ? "BearingAngles" : "LocalBearingAngles", bearings.save());
    }

    private void readBearingAngles(CompoundTag tag) {
        boolean legacy = !tag.contains("LocalBearingAngles") && tag.contains("BearingAngles");
        bearings.load(tag.getCompound(legacy ? "BearingAngles" : "LocalBearingAngles"), legacy);
    }

    void restoreBearingAngles(ItemStack stack) {
        readBearingAngles(stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag());
    }
    @Override public void tick() {
        if (level().isClientSide) {
            previousPose = currentPose;
            currentPose = new ChairBodyPose(entityData.get(BODY_POSE));
        }
        super.tick();
        yBodyRotO = yRotO;
        yBodyRot = getYRot();
        if (level().isClientSide || isRemoved()) return;
        if (getControllingPassenger() == null) applyGrappleMotion();
        if (!initialized) restore(frame().template());
        var drive=new GroundDrive();
        var occupants=new HashMap<String,UUID>();
        for (var rider : List.copyOf(getPassengers())) {
            var uuid=rider.getUUID();
            String seat=passengerSeats.getOrDefault(uuid,"");
            if (seat.isEmpty() || !modules.containsKey(seat) || !behavior(modules.get(seat)).equals("seat") || occupants.containsKey(seat)) {
                // 座位被拆下或被占用时改用空余座位，没有空位才下车。
                seat=modules.entrySet().stream().filter(e -> behavior(e.getValue()).equals("seat") && !occupants.containsKey(e.getKey()))
                    .map(Map.Entry::getKey).findFirst().orElse("");
            }
            if (seat.isEmpty()) { rider.stopRiding(); continue; }
            passengerSeats.put(uuid,seat);
            occupants.put(seat,uuid);
        }
        passengerSeats.keySet().retainAll(occupants.values());
        var controller=getControllingPassenger();
        entityData.set(DRIVER_ID,controller==null?-1:controller.getId());
        riddenSeat=controller==null ? "" : passengerSeats.getOrDefault(controller.getUUID(),"");
        var anchors=new CompoundTag();
        var driver=controller instanceof Player p && !isStunned() ? p : null;
        float steer=driver==null ? 0 : -driver.xxa;
        float throttle=driver==null ? 0 : driver.zza;

        String rotor = activeRotor();
        boolean flying = driver != null && !rotor.isEmpty();
        entityData.set(ROTOR_ACTIVE, flying);
        if (!flying || !driver.getUUID().equals(rotorFollower)) rotorFollower = null;
        int steeringMode=0;
        String seatRegion = seatBearing(riddenSeat);
        String viewPivot="";
        if (flying) {
            if (rotorFollower != null) viewPivot = rotor;
        } else if (driver!=null) for (var e : modules.entrySet()) {
            if (!behavior(e.getValue()).equals("slew_bearing") || e.getKey().equals(seatRegion)) continue;
            String owner=parent(e.getKey());
            while (!owner.isEmpty()) {
                var ancestor=modules.get(owner);
                if (ancestor!=null && behavior(ancestor).equals("slew_bearing")) break;
                owner=parent(owner);
            }
            if (owner.equals(seatRegion)) { viewPivot=e.getKey(); break; }
        }
        bearings.begin();
        if (driver == null) bearings.clearDrive();
        Map<String, Player> bearingRiders = new HashMap<>();
        CompoundTag viewLocks=new CompoundTag();
        for (var passenger:getPassengers()) if (passenger instanceof Player rider) {
            // 飞行时驾驶员的 Alt 控制桨轴父侧，不再让座位轴承反向抵消机身转动。
            if (flying && rider == driver) {
                bearingControls.remove(rider.getUUID());
                continue;
            }
            String seat=passengerSeats.getOrDefault(rider.getUUID(),"");
            String joint = seatBearing(seat);
            var control = bearingControls.get(rider.getUUID());
            if (control != null && !control.joint().equals(joint)) bearingControls.remove(rider.getUUID());
            if (!joint.isEmpty()) {
                if (rider == controller) bearingRiders.put(joint, rider);
                else bearingRiders.putIfAbsent(joint, rider);
            } else if (!seat.isEmpty() && modules.containsKey(seat)) {
                viewLocks.putBoolean(rider.getStringUUID(), true);
            }
        }
        int grounded = 0;
        float motorPower = 0;
        moduleWeight = 0;
        if (!chargeTicks.isEmpty()) chargeTicks.keySet().retainAll(slots.keySet());
        boolean powered = battery() != null;
        // 先完整解算转向与嵌套挂点，然后统一拟合支撑面，避免遍历顺序影响接地。
        var support = new ChairGroundSupport();
        var resolved = new LinkedHashMap<String, SlotSpec>();
        for (var entry : slots.entrySet()) {
            String id = entry.getKey();
            var module=modules.get(id);
            var def=module==null ? null : ChairCatalog.INSTANCE.definitions.get(module.type());
            String kind=def==null ? "" : def.behavior();
            if (kind.equals("shock_gun") && module.charge() < ChairShockGun.SHOT_COST) {
                rechargeShockGun(id, module);
                module = modules.get(id);
            } else if (!chargeTicks.isEmpty()) {
                chargeTicks.remove(id);
            }
            var rider = bearingRiders.get(id);
            var control = rider == null ? null : bearingControls.get(rider.getUUID());
            float target = control == null ? Float.NaN : control.following() ? rider.getYRot() : control.yaw();
            var mount = bearings.resolve(id, entry.getValue(), module, kind, getYRot(), steer, target);
            if (rider != null && !Float.isFinite(target)) {
                // 初次落座或结束跟随时锁住轴承实际朝向，避免轴承继续追赶玩家的视角。
                bearingControls.put(rider.getUUID(), new BearingControl(id, false, getYRot() + bearings.heading(id)));
            }
            resolved.put(id, mount);
            if (ChairGroundSupport.runningGear(def)) support.probe(this, id, mount.position(), def);
        }
        var groundPose = support.solve();
        if (flying) {
            // 原版骑乘输入的正横轴指向车左。限制斜向输入，避免同时按两键时倾角增大。
            float tilt = .34f / Math.max(1f, (float)Math.hypot(driver.xxa, driver.zza));
            currentPose = currentPose.lerp(new ChairBodyPose(groundPose.height(),
                -driver.xxa * tilt, -driver.zza * tilt), .25f);
            fallDistance = 0;
        } else {
            currentPose = groundPose;
        }
        updateCollisionBody(currentPose, resolved, !flying && support.supportsBase(), false);
        entityData.set(BODY_POSE, currentPose.packed());
        // 大装配只在附近有玩家时创建空挂点，分刻生成交互实体，物理计算不等待实体创建。
        boolean showEmpty = resolved.size() <= 128 || level().hasNearbyAlivePlayer(getX(), getY(), getZ(), 12);
        int spawnBudget = 64;
        for (var entry : resolved.entrySet()) {
            String id = entry.getKey();
            var mount = entry.getValue();
            var module = modules.get(id);
            var def = module == null ? null : ChairCatalog.INSTANCE.definitions.get(module.type());
            String kind = def == null ? "" : def.behavior();
            if (id.equals(viewPivot) && (flying || seatRegion.isEmpty())) {
                steeringMode=2;
                entityData.set(PIVOT,currentPose.transform(mount.position()).toVector3f());
            }
            if (occupants.containsKey(id)) {
                var coords=new CompoundTag();
                coords.putDouble("x",mount.position().x);
                coords.putDouble("y",mount.position().y);
                coords.putDouble("z",mount.position().z);
                anchors.put(occupants.get(id).toString(),coords);
            }
            var part = parts.get(id);
            if (module == null && !showEmpty) {
                if (part != null) {
                    parts.remove(id);
                    part.discard();
                }
                continue;
            }
            if (part == null || part.isRemoved()) {
                if (spawnBudget > 0) {
                    spawnBudget--;
                    part = ModEntities.CHAIR_MODULE.create(level());
                    if (part != null) {
                        part.update(this, id, mount, module, support);
                        if (level().addFreshEntity(part)) parts.put(id, part);
                    }
                }
            } else part.update(this, id, mount, module, support);
            if (def==null) continue;
            moduleWeight += def.weight();
            if (powered && module.enabled() && def.behavior().equals("motor")) motorPower += module.power(def);
            if (!support.grounded(id)) continue;
            float yaw=mount.yaw()+module.rotation();
            String region=bearings.region(id);
            var pivot=region.isEmpty()?net.minecraft.world.phys.Vec3.ZERO:bearings.pivot(region);
            var contact = currentPose.transform(ChairGroundSupport.axle(mount.position(), def)
                .add(0, support.travel(id), 0));
            var arm=contact.subtract(currentPose.transform(pivot));
            float frameYaw=region.isEmpty()?0:bearings.heading(region);
            var localArm=arm.yRot((float)Math.toRadians(frameYaw));
            double relativeAngle=Math.toRadians(yaw-frameYaw);
            float side=(float)Math.signum(localArm.x);
            boolean driven = kind.equals("track") || module.connected();
            float load = support.loadFactor(id);
            float grip = module.grip(def) * load;
            float guide=bearings.steered(id)?(float)(localArm.z*Math.sin(relativeAngle)):0;
            float moment=(float)(side*grip*Math.cos(relativeAngle))+guide;
            float differential=bearings.differential(id);
            drive.contact(driven,grip,def.rollingResistance() * load,yaw,region.isEmpty()?contact.x:0,region.isEmpty()?contact.z:0,
                differential,kind.equals("track"),def.mountSize());
            // 无驾驶员时不沿用差速轮上次的指令，视角控制期间也不积攒下一刻的转矩。
            if (!flying && driver != null && driven && grip > 0 && !region.isEmpty() && !bearingRiders.containsKey(region)) {
                float command = differential == 0 ? throttle
                    : (leftWheel.value + rightWheel.value + differential * (leftWheel.value - rightWheel.value)) * .5f;
                bearings.driveSlew(region, 4 * moment * command);
            }
            if (def.behavior().equals("track")) grounded++;
        }
        entityData.set(SEAT_ANCHORS,anchors);
        if (!viewLocks.equals(entityData.get(VIEW_LOCKS))) entityData.set(VIEW_LOCKS,viewLocks);
        bearings.finish();
        entityData.set(STEERING,steeringMode);

        poweredMotorOutput = motorPower;
        if (motorPower > 0 && tickCount % 20 == 0)
            level().playSound(null, blockPosition(), net.minecraft.sounds.SoundEvents.BEACON_AMBIENT,
                net.minecraft.sounds.SoundSource.BLOCKS, .15f, 1.5f);
        float manualPower = getPassengers().isEmpty() ? 0 : DrivePhysics.MANUAL_POWER;
        entityData.set(WHEEL_INERTIA, drive.inertia());
        boolean rocking = driver != null && onGround() && support.canRock(id -> {
            var module = modules.get(id);
            return module != null && (behavior(module).equals("track") || module.connected())
                && module.grip(ChairCatalog.INSTANCE.definitions.get(module.type())) > 0;
        });
        // 托底时只用人力沿车身纵向脱困。沿用加减速逻辑，额外阻力使稳态速度约为标准轮的三成。
        entityData.set(DRIVE_FACTORS, rocking
            ? new org.joml.Vector3f(DrivePhysics.MANUAL_POWER, .03f, .024f)
            : drive.factors(manualPower + motorPower));
        entityData.set(DRIVE, rocking ? new org.joml.Vector3f(0, 1, 0) : drive.forward());
        entityData.set(DIFFERENTIAL,drive.differential());
        entityData.set(AXLE_FORWARD,drive.axleForward());
        entityData.set(GROUNDED_TRACKS, grounded);
        for (var job : List.copyOf(work.values())) advance(job, null);
        if (tickCount % 20 == 0) {
            for (String id : modules.keySet()) {
                var module = modules.get(id);
                if (module.enabled() && (behavior(module).equals("lamp") || behavior(module).equals("motor"))) {
                    var power = battery();
                    if (power == null) modules.put(id, module.enabled(false));
                    else if (!isUnlimitedBattery(modules.get(power)))
                        modules.put(power, modules.get(power).charge(modules.get(power).charge() - 1));
                }
            }
        }
    }
    private static String behavior(ModuleInstance module) {
        var def = ChairCatalog.INSTANCE.definitions.get(module.type());
        return def == null ? "" : def.behavior();
    }
    private static boolean isUnlimitedBattery(ModuleInstance module) {
        return module != null && module.type().equals(org.agmas.noellesroles.Noellesroles.id("creative_battery"));
    }
    boolean hasPoweredMotor() {
        return battery() != null && modules.values().stream().anyMatch(m -> m.enabled() && behavior(m).equals("motor"));
    }
    private String battery() {
        for (var e : modules.entrySet())
            if (behavior(e.getValue()).equals("battery") && e.getValue().charge() > 0) return e.getKey();
        return null;
    }
    // 按挂点累计供电时间，退出瞄准不影响充能，拆装后沿用模块已存电量。
    private final Map<String, Integer> chargeTicks = new HashMap<>();

    private void rechargeShockGun(String slot, ModuleInstance gun) {
        if (battery() == null) return;
        if (chargeTicks.merge(slot, 1, Integer::sum) < ChairShockGun.TICKS_PER_UNIT) return;
        chargeTicks.remove(slot);
        if (drainBattery(1) == 1) {
            modules.put(slot, gun.charge(gun.charge() + 1));
            revision++;
            ChairShockGun.syncCharge(this, slot);
        }
    }

    /** 从车体电池取电，创造电池不消耗。返回实际取得的电量。 */
    int drainBattery(int amount) {
        String slot = battery();
        if (slot == null || amount <= 0) return 0;
        var module = modules.get(slot);
        if (isUnlimitedBattery(module)) return amount;
        int taken = Math.min(amount, module.charge());
        if (taken > 0) modules.put(slot, module.charge(module.charge() - taken));
        return taken;
    }
    static void tell(Player p, String key, Object... args) { p.displayClientMessage(Component.translatable("chair." + key, args), true); }
    private static void give(Player p, ItemStack stack) {
        p.getInventory().placeItemBackInInventory(stack);
    }

    @Override public void addPassenger(Entity passenger) {
        super.addPassenger(passenger);
        if (passenger instanceof ServerPlayer player) {
            ChairCannon.endAim(player);
            ChairGrapple.endAim(player);
            ChairShockGun.endAim(player);
        }
    }

    @Override public void removePassenger(Entity passenger) {
        super.removePassenger(passenger);
        if (getPassengers().isEmpty()) { resetDrive(); }
        bearingControls.remove(passenger.getUUID());
        if (passenger.getUUID().equals(rotorFollower)) rotorFollower = null;
        if (passenger instanceof ServerPlayer player) {
            ChairCannon.endAim(player);
            ChairGrapple.endAim(player);
            ChairShockGun.endAim(player);
        }
    }

    @Override public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (player.isSpectator() || hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        // 禁止右键交互（交互封印）：有该药水效果的玩家不允许操作 / 乘坐轮椅。
        if (player.hasEffect(ModEffects.INTERACT_BANED)) return InteractionResult.CONSUME;
        var lockAction = interactLock(player, hand);
        if (lockAction != InteractionResult.PASS) return lockAction;
        if (level().isClientSide) return InteractionResult.SUCCESS;
        var eye = player.getEyePosition();
        var end = eye.add(player.getLookAngle().scale(player.entityInteractionRange()));
        var targeted = parts.values().stream().filter(WheelchairModuleEntity::isPickable)
            .filter(part -> part.getBoundingBox().clip(eye,end).isPresent())
            .min(Comparator.comparingDouble(part -> eye.distanceToSqr(part.getBoundingBox().clip(eye,end).orElseThrow())));
        if (targeted.isPresent() && player instanceof ServerPlayer serverPlayer) {
            interactSlot(serverPlayer,targeted.get(),hand);
            return InteractionResult.CONSUME;
        }
        if (!player.isShiftKeyDown() && player.getItemInHand(hand).isEmpty()) {
            // 直接点击车体时坐进空余座位，车上可按座位模块数量乘坐多人。
            String seat=freeSeat();
            if (!seat.isEmpty() && player.getVehicle()!=this && player.startRiding(this,true)) {
                passengerSeats.put(player.getUUID(),seat);
                return InteractionResult.CONSUME;
            }
        }
        if (player.isShiftKeyDown()) packVehicle(player);
        return InteractionResult.CONSUME;
    }

    @Override public void setVehicleLock(UUID id) {
        if (!Objects.equals(getVehicleLock(), id)) revision++;
        super.setVehicleLock(id);
    }

    /** 世界交互和改装台共用收车流程，保留装配、车锁和轴承角度。 */
    boolean packVehicle(Player player) {
        if (level().isClientSide || !isAlive() || !player.isAlive() || player.isSpectator()
                || player.hasEffect(ModEffects.INTERACT_BANED) || !requireLockAccess(player)) return false;
        if (!getPassengers().isEmpty() || !work.isEmpty() || ChairManagement.isWorkingOn(this)) {
            tell(player, "pack_busy");
            return false;
        }
        var stack = new ItemStack(frame().item());
        stack.set(ModDataComponentTypes.CHAIR_ASSEMBLY, assembly());
        storeVehicleLock(stack);
        var data = new CompoundTag();
        writeBearingAngles(data);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        give(player, stack);
        discard();
        return true;
    }

    boolean coveredByHood(String id) {
        String owner = parent(id);
        if (owner.isEmpty() || !id.startsWith("power_", owner.length() + 1)) return false;
        var bay = modules.get(owner);
        return bay != null && behavior(bay).equals("engine_bay") && !bay.enabled();
    }

    void interactSlot(ServerPlayer p, WheelchairModuleEntity part, InteractionHand hand) {
        // 禁止右键交互（交互封印）：不允许对轮椅挂点做安装 / 拆下 / 开关 / 开火等操作。
        if (p.hasEffect(ModEffects.INTERACT_BANED)) return;
        String id = part.slot();
        var spec = slots.get(id);
        if (parts.get(id) != part || spec == null || coveredByHood(id) || !canOperate(p, part)) return;
        if (interactLock(p, hand) != InteractionResult.PASS) return;
        boolean boarding=!p.isShiftKeyDown() && modules.containsKey(id) && behavior(modules.get(id)).equals("seat");
        if (!boarding && !requireLockAccess(p)) return;
        if (work.containsKey(id)) { tell(p, "busy"); return; }
        var held = p.getItemInHand(hand);
        var installed = modules.get(id);
        boolean installing = installed == null;
        if (!installing && p.isShiftKeyDown() && !p.isCreative() && hasChildren(id)) { tell(p,"children"); return; }
        if (!installing && !p.isShiftKeyDown()) { useModule(p, id, installed, held); return; }
        if (installing) {
            var module = held.get(ModDataComponentTypes.CHAIR_MODULE);
            if (module == null || !assemblyState.canInstall(id,module,false,p.isCreative())) {
                var definition = module == null ? null : ChairCatalog.INSTANCE.definitions.get(module.type());
                if (definition != null && definition.weight() > spec.load()) tell(p, "overweight", definition.weight(), spec.load());
                else tell(p, "incompatible", spec.name());
                return;
            }
        }
        var gate = installing ? spec.install() : spec.remove();
        if (!p.isCreative() && !toolMatches(p, gate, installing)) { tell(p, "tool", gate.tool().map(Object::toString).orElse("")); return; }
        if (!installing && gate.tool().isEmpty() && !held.isEmpty()) { tell(p, "empty_hand"); return; }
        var condition = ModuleInteractionCondition.Registry.find(gate.condition());
        if (condition == null) { tell(p, "invalid"); return; }
        var ctx = new Context(p, this, id, hand, gate);
        var job = new Work(ctx, condition, held.copy(), installing, tickCount);
        work.put(id, job);
        advance(job, p.isCreative() ? Result.COMPLETE : condition.begin(ctx));
    }
    private boolean canOperate(ServerPlayer p, Entity part) {
        return p.isAlive() && !p.hasDisconnected() && p.level() == level() && !p.isSpectator()
            && p.canInteractWithEntity(part, 0) && p.hasLineOfSight(part);
    }
    private boolean toolMatches(ServerPlayer p, Gate gate, boolean install) {
        return gate.tool().map(id -> BuiltInRegistries.ITEM.getKey(p.getItemInHand(install ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND).getItem()).equals(id)).orElse(true);
    }
    public void conditionInput(ServerPlayer player, String slot, String input) {
        var job = work.get(slot);
        if (job != null && job.ctx.player() == player) {
            advance(job, hasLockAccess(player) ? job.condition.input(job.ctx, input) : Result.CANCEL);
        }
    }
    private void advance(Work job, Result result) {
        var ctx = job.ctx;
        String id = ctx.slot();
        var held = ctx.player().getItemInHand(ctx.hand());
        var part = parts.get(id);
        if (part == null || coveredByHood(id) || !canOperate(ctx.player(), part) || !hasLockAccess(ctx.player()) || !ItemStack.matches(held, job.held)
            || (!ctx.player().isCreative() && !toolMatches(ctx.player(), ctx.gate(), job.installing))) result = Result.CANCEL;
        int elapsed = tickCount - job.start;
        if (result == null) result = job.condition.tick(ctx, elapsed);
        if (result == Result.WAIT) {
            if (elapsed % 5 == 0) {
                int percent = Math.min(100, 100 * elapsed / Math.max(1, ctx.gate().ticks()));
                int filled = percent / 10;
                tell(ctx.player(), "progress", "▰".repeat(filled) + "▱".repeat(10 - filled), percent);
            }
            return;
        }
        work.remove(id);
        if (result == Result.CANCEL) { job.condition.cancel(ctx); return; }
        if (job.installing) {
            var module = held.get(ModDataComponentTypes.CHAIR_MODULE);
            if (module == null || modules.containsKey(id) || !assemblyState.canInstall(id,module,false,ctx.player().isCreative())) return;
            if (!assemblyState.installTree(id,module,held,false,ctx.player().isCreative())) { tell(ctx.player(),"invalid"); return; }
            held.consume(1, ctx.player());
        } else {
            if (!ctx.player().isCreative() && hasChildren(id)) { tell(ctx.player(),"children"); return; }
            if (modules.containsKey(id)) give(ctx.player(),removeTree(id));
        }
        revision++;
        tell(ctx.player(), "done");
    }
    boolean isCannon(WheelchairModuleEntity part) {
        return isModule(part, "cannon");
    }
    boolean isModule(WheelchairModuleEntity part, String expected) {
        var module = modules.get(part.slot());
        return parts.get(part.slot()) == part && module != null && behavior(module).equals(expected);
    }

    private void useModule(ServerPlayer p, String id, ModuleInstance module, ItemStack held) {
        switch (behavior(module)) {
            case "cannon" -> { ChairCannon.begin(p,parts.get(id)); return; }
            case "grapple" -> { ChairGrapple.begin(p,parts.get(id)); return; }
            case "shock_gun" -> { ChairShockGun.begin(p,parts.get(id)); return; }
            case "seat" -> {
                // 交互被封印（禁止右键交互）的玩家不能上车（座位模块交互也是上车的入口之一）。
                if (p.hasEffect(ModEffects.INTERACT_BANED)) return;
                if (p.getVehicle()==this) {
                    // 已在车上：换到另一个空座位，保持原有上车次序不变。
                    if (passengerSeats.containsValue(id)) { tell(p,"seat_full"); return; }
                    passengerSeats.put(p.getUUID(),id);
                    return;
                }
                if (passengerSeats.containsValue(id)) { tell(p,"seat_full"); return; }
                if (getPassengers().size()>=seatCapacity()) { tell(p,"seat_full"); return; }
                // 容量与座位由本类自行校验，因此使用强制上车，避开原版单乘客限制。
                if (p.startRiding(this,true)) passengerSeats.put(p.getUUID(),id);
                return;
            }
            case "dock" -> { tell(p,"tip."+behavior(module)); return; }
            case "vehicle_door", "engine_bay" -> {
                if (behavior(module).equals("engine_bay") && !module.enabled()) {
                    // 仅从上表面掀盖，打开后可点击竖起的盖板关闭。
                    var box = parts.get(id).getBoundingBox();
                    var eye = p.getEyePosition();
                    var hit = box.clip(eye, eye.add(p.getLookAngle().scale(p.entityInteractionRange())));
                    if (hit.isEmpty() || hit.get().y < box.maxY - .01) return;
                }
                modules.put(id, module.enabled(!module.enabled()));
            }
            case "propeller" -> {
                if (!module.enabled() && !hasPoweredMotor()) { tell(p, "rotor_motor_required"); return; }
                modules.put(id, module.enabled(!module.enabled()));
                if (module.enabled()) tell(p, "rotor_off");
                else tell(p, "rotor_on", Component.keybind("key.noellesroles.chair_follow"));
            }
            case "motor", "lamp" -> {
                if (!module.enabled() && battery() == null) { tell(p, "no_power"); return; }
                modules.put(id, module.enabled(!module.enabled()));
                if (behavior(module).equals("motor")) tell(p,module.enabled() ? "motor_off" : "motor_on");
            }
            case "wheel" -> {
                tell(p, module.connected() ? "tip.connected" : "tip.passive", module.connector().getHoverName());
                return;
            }
            case "track" -> { tell(p, "tip.track"); return; }
            case "battery" -> { tell(p, "charge", module.charge()); return; }
            case "cargo" -> {
                var cargo = new ArrayList<>(module.cargo());
                if (held.isEmpty()) {
                    if (cargo.isEmpty()) { tell(p, "empty"); return; }
                    give(p, cargo.removeLast().copy());
                } else {
                    if (cargo.size() >= module.capacity(ChairCatalog.INSTANCE.definitions.get(module.type()))) { tell(p, "full"); return; }
                    if (held.has(ModDataComponentTypes.CHAIR_MODULE) || held.has(ModDataComponentTypes.CHAIR_ASSEMBLY)
                            || WheelchairLockItem.matches(held, getVehicleLock()) || !held.getItem().canFitInsideContainerItems()) {
                        tell(p, "invalid"); return;
                    }
                    cargo.add(held.copy()); held.shrink(held.getCount());
                }
                modules.put(id, module.cargo(cargo));
            }
            default -> { tell(p, "invalid"); return; }
        }
        revision++;
    }
    void changed(String id) {
        bearings.forget(id);
        Work job = work.remove(id);
        if (job != null) job.condition.cancel(job.ctx);
        var part = parts.remove(id);
        if (part != null) part.discard();
        revision++;
    }
    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override public boolean hurt(net.minecraft.world.damagesource.DamageSource source, float damage) {
        if (source.isCreativePlayer() || source.is(net.minecraft.world.damagesource.DamageTypes.GENERIC_KILL)) {
            if (!level().isClientSide) kill();
            return true;
        }
        return super.hurt(source, damage);
    }
    @Override public void kill() {
        if (!level().isClientSide && !isRemoved()) modules.keySet().forEach(id -> spawnAtLocation(ChairModuleItem.stack(detached(id))));
        super.kill();
    }
    @Override public void remove(RemovalReason reason) {
        super.remove(reason);
        clearAttachments();
    }
    private void clearAttachments() {
        parts.values().forEach(Entity::discard);
        parts.clear();
        work.values().forEach(job -> job.condition.cancel(job.ctx));
        work.clear();
    }
}
