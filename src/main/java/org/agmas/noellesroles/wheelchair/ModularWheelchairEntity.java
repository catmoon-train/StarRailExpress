package org.agmas.noellesroles.wheelchair;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.network.syncher.*;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.Level;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import org.agmas.noellesroles.ModDataComponentTypes;
import org.agmas.noellesroles.content.entity.WheelchairEntity;
import org.agmas.noellesroles.init.*;
import java.util.*;
import static org.agmas.noellesroles.wheelchair.ChairData.*;
import static org.agmas.noellesroles.wheelchair.ModuleInteractionCondition.*;

public final class ModularWheelchairEntity extends WheelchairEntity {
    final Map<String, SlotSpec> slots = new TreeMap<>();
    final Map<String, ModuleInstance> modules = new TreeMap<>();
    private final Map<String, WheelchairModuleEntity> parts = new HashMap<>();
    private final Map<String, Work> work = new HashMap<>();
    int revision;
    private int slotLimit = WheelchairAssembly.DEFAULT_SLOT_LIMIT;
    int slotLimit() { return slotLimit; }
    void setSlotLimit(int limit) {
        if (limit < 1 || limit < slots.size()) throw new IllegalArgumentException();
        slotLimit = limit;
        revision++;
    }
    private static final EntityDataAccessor<Integer> GROUNDED_TRACKS = SynchedEntityData.defineId(ModularWheelchairEntity.class, EntityDataSerializers.INT);
    /** 不可跳跃地图下的步高上限：低于一格，履带可以提供提升但不能直接越过一格高。 */
    private static final float NO_JUMP_MAX_UP_STEP = 0.9F;
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(FOUR_WHEEL,false);
        builder.define(SEAT_ANCHORS,new CompoundTag());
        builder.define(VIEW_LOCKS,new CompoundTag());
        builder.define(DRIVER_ID,-1); builder.define(AXLE_FORWARD,new org.joml.Vector3f()); builder.define(STEERING,0); builder.define(PIVOT,new org.joml.Vector3f()); builder.define(DIFFERENTIAL,new org.joml.Vector3f());
        builder.define(GROUNDED_TRACKS, 0); builder.define(DRIVE, new org.joml.Vector3f());
        builder.define(GRAPPLE_PULL, new org.joml.Vector3f());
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
    private static final EntityDataAccessor<org.joml.Vector3f> DRIVE =
        SynchedEntityData.defineId(ModularWheelchairEntity.class, EntityDataSerializers.VECTOR3);

    private final BearingKinematics bearings = new BearingKinematics();
    private String riddenSeat = "";
    private static final EntityDataAccessor<Integer> STEERING =
        SynchedEntityData.defineId(ModularWheelchairEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<org.joml.Vector3f> PIVOT =
        SynchedEntityData.defineId(ModularWheelchairEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<org.joml.Vector3f> DIFFERENTIAL =
        SynchedEntityData.defineId(ModularWheelchairEntity.class, EntityDataSerializers.VECTOR3);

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

    private static final EntityDataAccessor<Integer> DRIVER_ID=SynchedEntityData.defineId(ModularWheelchairEntity.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<org.joml.Vector3f> AXLE_FORWARD=SynchedEntityData.defineId(ModularWheelchairEntity.class,EntityDataSerializers.VECTOR3);
    private static final float DRIVE_ACCELERATION=.16f;
    private static final class WheelCommand {
        float value, start, target;
        int elapsed, duration;

        void update(float requested,boolean turning) {
            if (!turning) {
                duration=0;
                float response=requested==0 ? .22f : DRIVE_ACCELERATION;
                value+=(requested-value)*response;
                if (Math.abs(requested-value)<.0001f) value=requested;
                return;
            }
            if (duration==0 || requested!=target) {
                start=value;
                target=requested;
                elapsed=0;
                // Twenty ticks for the full +1 to -1 span.
                duration=Math.max(1,Math.round(10*Math.abs(target-start)));
            }
            elapsed=Math.min(duration,elapsed+1);
            float t=(float)elapsed/duration;
            // Cubic Bezier with endpoint tangents of zero (control values 0,0,1,1).
            value=elapsed==duration ? target : start+(target-start)*t*t*(3-2*t);
        }
        void reset() { value=0; duration=0; }
    }
    private final WheelCommand leftWheel=new WheelCommand(), rightWheel=new WheelCommand();
    private final org.joml.Vector3f otherDriveVelocity=new org.joml.Vector3f();
    /** 抓钩牵引速度（世界坐标），通过 EntityData 同步给控制端客户端。 */
    private static final EntityDataAccessor<org.joml.Vector3f> GRAPPLE_PULL =
        SynchedEntityData.defineId(ModularWheelchairEntity.class, EntityDataSerializers.VECTOR3);
    private void resetDrive() {
        rollingVelocity.zero();
        otherDriveVelocity.zero();
        leftWheel.reset();
        rightWheel.reset();
        if (!level().isClientSide && entityData.get(GRAPPLE_PULL).lengthSquared() > 1e-6f) {
            entityData.set(GRAPPLE_PULL, new org.joml.Vector3f());
        }
    }
    /** 世界坐标的牵引速度；由抓钩会话每 tick 写入并同步给客户端。 */
    void setGrapplePull(net.minecraft.world.phys.Vec3 worldVelocity) {
        entityData.set(GRAPPLE_PULL, new org.joml.Vector3f(
            (float) worldVelocity.x, (float) worldVelocity.y, (float) worldVelocity.z));
    }
    private void applyGrappleMotion(org.joml.Vector3f pull) {
        if (pull.lengthSquared() <= 1e-6f) return;
        var dm = getDeltaMovement();
        double vy = pull.y > 0.05f ? Math.max(dm.y, pull.y)
            : (horizontalCollision ? Math.max(dm.y, 0.25D) : dm.y);
        setDeltaMovement(pull.x, vy, pull.z);
        hasImpulse = true;
    }
    private final Map<UUID,Float> frozenYaw=new HashMap<>();

    void holdBearing(Player rider,boolean hold) {
        if (!hold) {
            frozenYaw.remove(rider.getUUID());
        } else if (hasPassenger(rider)) {
            frozenYaw.putIfAbsent(rider.getUUID(),rider.getYRot());
        }
    }
    private final org.joml.Vector3f rollingVelocity=new org.joml.Vector3f();

    @Override protected net.minecraft.world.phys.Vec3 getRiddenInput(Player player, net.minecraft.world.phys.Vec3 input) {
        return new net.minecraft.world.phys.Vec3(rollingVelocity.x,0,rollingVelocity.y).normalize();
    }
    @Override protected float getRiddenSpeed(Player player) {
        return super.getRiddenSpeed(player)*(float)Math.hypot(rollingVelocity.x,rollingVelocity.y);
    }
    @Override protected void tickRidden(Player player, net.minecraft.world.phys.Vec3 input) {
        super.tickRidden(player,input);
        if (isStunned()) { resetDrive(); return; }
        float throttle=(float)super.getRiddenInput(player,input).z;
        float steer=-Math.signum(player.xxa);
        boolean turning=steer!=0;
        leftWheel.update(turning ? steer : throttle,turning);
        rightWheel.update(turning ? -steer : throttle,turning);

        var axle=entityData.get(AXLE_FORWARD);
        var target=new org.joml.Vector3f(entityData.get(DRIVE)).sub(axle).mul(throttle);
        float response=target.dot(otherDriveVelocity)<0 ? .32f :
            target.lengthSquared()<otherDriveVelocity.lengthSquared() ? .22f : DRIVE_ACCELERATION;
        otherDriveVelocity.lerp(target,response);
        rollingVelocity.set(otherDriveVelocity)
            .fma((leftWheel.value+rightWheel.value)*.5f,axle)
            .fma((leftWheel.value-rightWheel.value)*.5f,entityData.get(DIFFERENTIAL));
        if (rollingVelocity.lengthSquared()<1e-7f) rollingVelocity.zero();
        applyGrappleMotion(entityData.get(GRAPPLE_PULL));
        float turn=entityData.get(STEERING)==2 ? 0 : net.minecraft.util.Mth.clamp(
            (float)Math.toDegrees(rollingVelocity.z*super.getRiddenSpeed(player)),-32f,32f);
        setYRot(getYRot() + turn);
        yBodyRot = yHeadRot = getYRot();
    }
    private static final EntityDataAccessor<Boolean> FOUR_WHEEL=SynchedEntityData.defineId(ModularWheelchairEntity.class,EntityDataSerializers.BOOLEAN);
    public boolean isFourWheel() { return entityData.get(FOUR_WHEEL); }
    void setFourWheel(boolean value) { entityData.set(FOUR_WHEEL,value); }
    private boolean initialized;
    private record Work(Context ctx, ModuleInteractionCondition condition, ItemStack held, boolean installing, int start) {}

    public ModularWheelchairEntity(EntityType<? extends Mob> type, Level level) { super(type, level); }
    @Override public boolean usesDurability() { return false; }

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
            if (first==null) first=player;
            if (lock!=null && player.getInventory().contains(stack -> WheelchairLockItem.matches(stack,lock))) return player;
        }
        return first;
    }
    @Override protected boolean passengerNeedsKey() { return false; }

    private final Map<UUID,String> passengerSeats=new HashMap<>();
    private static final EntityDataAccessor<CompoundTag> SEAT_ANCHORS=
        SynchedEntityData.defineId(ModularWheelchairEntity.class,EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<CompoundTag> VIEW_LOCKS=
        SynchedEntityData.defineId(ModularWheelchairEntity.class,EntityDataSerializers.COMPOUND_TAG);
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
        var pos = WheelchairModuleEntity.worldAnchor(position(),getYRot(),anchor);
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

    private static String parent(String path) {
        int separator = path.lastIndexOf('/');
        return separator < 0 ? "" : path.substring(0, separator);
    }

    private static boolean below(String path, String root) { return path.startsWith(root + "/"); }

    boolean hasChildren(String path) {
        return modules.keySet().stream().anyMatch(key -> below(key, path));
    }

    long weight(String path) {
        return modules.entrySet().stream().filter(e -> e.getKey().equals(path) || below(e.getKey(), path))
            .map(e -> ChairCatalog.INSTANCE.definitions.get(e.getValue().type()))
            .mapToLong(def -> def == null ? 1001 : def.weight()).sum();
    }

    public static SlotSpec transform(SlotSpec child, SlotSpec before, SlotSpec after, boolean inherit) {
        float turn = after.yaw() - before.yaw();
        var point = child.position().subtract(before.position()).yRot((float)Math.toRadians(-turn)).add(after.position());
        return new SlotSpec(child.name(), point, net.minecraft.util.Mth.wrapDegrees(child.yaw() + turn),
            child.size(), child.load(), inherit ? after.allow() : child.allow(), inherit ? after.deny() : child.deny(),
            child.install(), child.remove(),child.sizeRange());
    }

    static SlotSpec atMount(SlotSpec child, SlotSpec mount, boolean inherit) {
        var origin = new SlotSpec("", net.minecraft.world.phys.Vec3.ZERO, 0, mount.size(), mount.load(),
            mount.allow(), mount.deny(), mount.install(), mount.remove());
        return transform(child,origin,mount,inherit);
    }

    SlotSpec oriented(String id) {
        var s = slots.get(id);
        var m = modules.get(id);
        return new SlotSpec(s.name(),s.position(),net.minecraft.util.Mth.wrapDegrees(s.yaw()+m.rotation()),s.size(),s.load(),s.allow(),s.deny(),s.install(),s.remove(),s.sizeRange());
    }

    void rotate(String id,float angle) {
        var before = oriented(id);
        modules.put(id,modules.get(id).rotate(angle));
        var after = oriented(id);
        for (String key : slots.keySet()) if (below(key,id)) {
            slots.put(key,transform(slots.get(key),before,after,false));
            changed(key);
        }
        changed(id);
    }

    private void createChildren(String id, ModuleDefinition def) {
        var mount = oriented(id);
        modules.get(id).layout(def).attachSlots(slots,id + "/",child -> atMount(child,mount,def.inheritRules()));
    }

    boolean canInstall(String id, net.minecraft.resources.ResourceLocation type) {
        return canInstall(id,new ModuleInstance(type,0,false,List.of()));
    }

    private boolean canInstall(String id, ModuleInstance module) {
        var type = module.type();
        var mount = slots.get(id);
        var def = ChairCatalog.INSTANCE.definitions.get(type);
        if (mount == null || !mount.accepts(type, def) || hasChildren(id)) return false;
        long oldSlots = slots.keySet().stream().filter(k -> below(k,id)).count();
        var children = module.layout(def).slots();
        if (slots.size() - oldSlots + children.size() > slotLimit ||
            children.keySet().stream().anyMatch(k -> !k.matches("[a-z0-9_-]+") || id.length()+1+k.length()>48)) return false;
        long delta = def.weight() - weight(id);
        for (String key = parent(id); !key.isEmpty(); key = parent(key))
            if (weight(key) + delta > slots.get(key).load()) return false;
        return true;
    }

    ModuleInstance detached(String id) {
        var module = modules.get(id);
        var mount = oriented(id);
        var origin = new SlotSpec("", net.minecraft.world.phys.Vec3.ZERO, 0, mount.size(), mount.load(),
            mount.allow(), mount.deny(), mount.install(), mount.remove());
        var local = new TreeMap<String,SlotSpec>();
        slots.forEach((key,spec) -> {
            if (parent(key).equals(id)) local.put(key.substring(id.length()+1),transform(spec,mount,origin,false));
        });
        return module.withMounts(local);
    }

    ItemStack removeTree(String id) {
        var stack = ChairModuleItem.stack(detached(id));
        var children = new TreeMap<String, ModuleInstance>();
        for (String key : modules.keySet()) if (below(key,id))
            children.put(key.substring(id.length()+1),detached(key));
        if (!children.isEmpty()) {
            stack.set(ModDataComponentTypes.CHAIR_ASSEMBLY,new WheelchairAssembly(Map.of(),children,2));
            modules.keySet().removeIf(key -> below(key,id));
        }
        replaceModule(id,null);
        return stack;
    }

    private boolean installTree(String id, ModuleInstance root, ItemStack stack) {
        var tree = stack.get(ModDataComponentTypes.CHAIR_ASSEMBLY);
        var pending = new TreeMap<String, ModuleInstance>();
        pending.put(id,root);
        if (tree != null) {
            if (tree.modules().size() >= slotLimit) return false;
            tree.modules().forEach((key,value) -> pending.put(id+"/"+key,value));
        }
        var previousSlots = new TreeMap<>(slots);
        var previousModules = new TreeMap<>(modules);
        for (var entry : pending.entrySet()) {
            String key = entry.getKey();
            var module = entry.getValue();
            if (modules.containsKey(key) || !canInstall(key,module)) {
                slots.clear(); slots.putAll(previousSlots);
                modules.clear(); modules.putAll(previousModules);
                return false;
            }
            modules.put(key,module);
            createChildren(key,ChairCatalog.INSTANCE.definitions.get(module.type()));
        }
        pending.keySet().forEach(this::changed);
        return true;
    }

    void replaceModule(String id, ModuleInstance next) {
        if (hasChildren(id) || next != null && !canInstall(id,next)) throw new IllegalArgumentException();
        for (String key : List.copyOf(slots.keySet())) if (below(key,id)) {
            slots.remove(key);
            changed(key);
        }
        if (next == null) modules.remove(id);
        else {
            modules.put(id,next);
            createChildren(id, ChairCatalog.INSTANCE.definitions.get(next.type()));
        }
        changed(id);
        if (!hasSeat()) ejectPassengers();
    }

    void updateSlot(String id, SlotSpec spec) {
        String ownerId = parent(id);
        if (!ownerId.isEmpty()) {
            var owner = modules.get(ownerId);
            if (owner == null) throw new IllegalArgumentException();
            var definition = ChairCatalog.INSTANCE.definitions.get(owner.type());
            if (definition != null && definition.inheritRules()) {
                var mount = slots.get(ownerId);
                spec = new SlotSpec(spec.name(),spec.position(),spec.yaw(),spec.size(),spec.load(),
                    mount.allow(),mount.deny(),spec.install(),spec.remove(),spec.sizeRange());
            }
        }
        if (weight(id) > spec.load()) throw new IllegalArgumentException();
        var previous = slots.get(id);
        if (previous != null) {
            var replacements = new TreeMap<String, SlotSpec>();
            replacements.put(id,spec);
            for (String key : slots.keySet()) if (below(key,id)) {
                String owner = parent(key);
                var def = ChairCatalog.INSTANCE.definitions.get(modules.get(owner).type());
                var child = transform(slots.get(key), slots.get(owner), replacements.get(owner), def != null && def.inheritRules());
                var attached = modules.get(key);
                if (attached != null && !child.accepts(attached.type(), ChairCatalog.INSTANCE.definitions.get(attached.type())))
                    throw new IllegalArgumentException();
                replacements.put(key, child);
            }
            replacements.forEach((key,value) -> { slots.put(key,value); changed(key); });
        } else slots.put(id,spec);
    }

    void restore(WheelchairAssembly assembly) {
        clearAttachments();
        revision++;
        slots.clear();
        assembly.attachSlots(slots,"",java.util.function.UnaryOperator.identity());
        modules.clear(); modules.putAll(assembly.modules());
        if (assembly.layoutVersion() == 0) {
            // Legacy chairs had an integral seat. Preserve their wheels and custom attachments.
            if (assembly != ChairCatalog.INSTANCE.chassis && !slots.containsKey("body") && ChairCatalog.INSTANCE.chassis.slots().containsKey("body")) {
                slots.put("body", ChairCatalog.INSTANCE.chassis.slots().get("body"));
                modules.put("body", new ModuleInstance(org.agmas.noellesroles.Noellesroles.id("seat"),0,false,List.of()));
            }
            for (var entry : new TreeMap<>(modules).entrySet()) {
                var def = ChairCatalog.INSTANCE.definitions.get(entry.getValue().type());
                if (def != null && slots.containsKey(entry.getKey())) createChildren(entry.getKey(), def);
            }
            if (modules.containsKey("body") && behavior(modules.get("body")).equals("seat")) {
                for (String side : List.of("left","right")) if (slots.containsKey(side)) {
                    slots.put("body/"+side,slots.remove(side));
                    if (modules.containsKey(side)) modules.put("body/"+side,modules.remove(side));
                }
            }
        }
        if (assembly.layoutVersion() < 2 && slots.containsKey("rear")) migrateRearMount(assembly.layoutVersion() == 0);
        slotLimit = Math.max(assembly.slotLimit(),slots.size());
        var body=slots.get("body");
        if (!isFourWheel() && body!=null && body.allow().equals(List.of("#body"))) {
            slots.put("body",new SlotSpec("seat_mount",body.position(),body.yaw(),body.size(),body.load(),List.of("#seat"),body.deny(),body.install(),body.remove(),body.sizeRange()));
        }
        initialized = true;
    }
    private void migrateRearMount(boolean expandedTemplate) {
        var seat = modules.get("body");
        if (seat == null || !behavior(seat).equals("seat")) {
            // Keep occupied legacy racks accessible until the owner removes their contents.
            if (!modules.containsKey("rear")) slots.remove("rear");
            return;
        }
        if ((!expandedTemplate && slots.containsKey("body/rear")) || modules.containsKey("body/rear") || hasChildren("body/rear")
            || weight("body") + weight("rear") > slots.get("body").load()) return;
        // Stored mount coordinates are chassis-relative, including those of nested docks.
        for (String old : List.copyOf(slots.keySet())) {
            if (!old.equals("rear") && !below(old,"rear")) continue;
            slots.put("body/" + old, slots.remove(old));
            if (modules.containsKey(old)) modules.put("body/" + old, modules.remove(old));
        }
    }

    WheelchairAssembly assembly() { return new WheelchairAssembly(slots, modules, 2, slotLimit); }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("FourWheel",isFourWheel());
        tag.putString("RiddenSeat",riddenSeat);
        var assignments=new CompoundTag();
        passengerSeats.forEach((uuid,seat)->assignments.putString(uuid.toString(),seat));
        tag.put("PassengerSeats",assignments);
        tag.put("BearingAngles",bearings.save());
        if (initialized) tag.put("Assembly", WheelchairAssembly.CODEC.encodeStart(registryAccess().createSerializationContext(NbtOps.INSTANCE), assembly()).getOrThrow());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setFourWheel(tag.getBoolean("FourWheel"));
        riddenSeat=tag.getString("RiddenSeat");
        var assignments=tag.getCompound("PassengerSeats");
        passengerSeats.clear();
        for (String key : assignments.getAllKeys()) {
            try { passengerSeats.put(UUID.fromString(key),assignments.getString(key)); }
            catch (IllegalArgumentException ignored) {}
        }
        if (tag.contains("Assembly")) restore(WheelchairAssembly.CODEC.parse(registryAccess().createSerializationContext(NbtOps.INSTANCE), tag.get("Assembly")).getOrThrow());
        bearings.load(tag.getCompound("BearingAngles"));
    }
    @Override public void tick() {
        super.tick();
        yBodyRotO = yRotO;
        yBodyRot = getYRot();
        if (level().isClientSide || isRemoved()) return;
        if (isStunned()) {
            if (entityData.get(GRAPPLE_PULL).lengthSquared() > 1e-6f) {
                entityData.set(GRAPPLE_PULL, new org.joml.Vector3f());
            }
        } else if (getControllingPassenger() == null) {
            applyGrappleMotion(entityData.get(GRAPPLE_PULL));
        }
        if (!initialized) restore(ChairCatalog.INSTANCE.chassis);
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

        int steeringMode=0;
        String seatRegion="";
        for (String key=parent(riddenSeat); !key.isEmpty(); key=parent(key)) {
            var ancestor=modules.get(key);
            if (ancestor!=null && behavior(ancestor).equals("slew_bearing")) { seatRegion=key; break; }
        }
        String viewPivot="";
        if (driver!=null) for (var e : modules.entrySet()) {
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
        Map<String,Float> lookTargets=new HashMap<>();
        CompoundTag viewLocks=new CompoundTag();
        for (var passenger:getPassengers()) if (passenger instanceof Player rider) {
            String seat=passengerSeats.getOrDefault(rider.getUUID(),"");
            boolean bearingCut=false;
            for (String joint=parent(seat); !joint.isEmpty(); joint=parent(joint)) {
                var ancestor=modules.get(joint);
                if (ancestor!=null && behavior(ancestor).equals("slew_bearing")) {
                    bearingCut=true;
                    float target=frozenYaw.getOrDefault(rider.getUUID(),rider.getYRot());
                    if (rider==controller) lookTargets.put(joint,target);
                    else lookTargets.putIfAbsent(joint,target);
                    break;
                }
            }
            if (!bearingCut && !seat.isEmpty() && modules.containsKey(seat)) {
                viewLocks.putBoolean(rider.getStringUUID(),true);
            }
        }
        int grounded = 0;
        float boost = 0;
        boolean powered = battery() != null;
        for (var entry : slots.entrySet()) {
            String id = entry.getKey();
            var module=modules.get(id);
            var def=module==null ? null : ChairCatalog.INSTANCE.definitions.get(module.type());
            String kind=def==null ? "" : def.behavior();
            boolean looking=driver!=null && !viewPivot.isEmpty() && id.equals(seatRegion);
            var mount=bearings.resolve(id,entry.getValue(),module,kind,getYRot(),steer,
                looking && !lookTargets.containsKey(id)?driver.getYRot():Float.NaN,looking && !lookTargets.containsKey(id)?slots.get(viewPivot).position():null);
            mount=bearings.directChildPose(id,mount,getYRot(),lookTargets,modules);
            if (id.equals(viewPivot) && seatRegion.isEmpty()) {
                steeringMode=2;
                entityData.set(PIVOT,mount.position().toVector3f());
            }
            if (occupants.containsKey(id)) {
                var coords=new CompoundTag();
                coords.putDouble("x",mount.position().x);
                coords.putDouble("y",mount.position().y);
                coords.putDouble("z",mount.position().z);
                anchors.put(occupants.get(id).toString(),coords);
            }
            var part = parts.get(id);
            if (part == null || part.isRemoved()) {
                part = ModEntities.CHAIR_MODULE.create(level());
                if (part == null) continue;
                part.update(this, id, mount, module);
                if (level().addFreshEntity(part)) parts.put(id, part);
            } else part.update(this, id, mount, module);
            if (def==null) continue;
            if (powered && module.enabled() && def.behavior().equals("motor")) boost += module.drive(def);
            if (!(def.behavior().equals("track") || def.behavior().equals("wheel"))) continue;
            var box = part.getBoundingBox();
            var contact = new AABB(box.minX, box.minY-.065, box.minZ, box.maxX, box.minY+.01, box.maxZ);
            if (!level().getBlockCollisions(this,contact).iterator().hasNext()) continue;
            float yaw=mount.yaw()+module.rotation();
            String region=bearings.region(id);
            var pivot=region.isEmpty()?net.minecraft.world.phys.Vec3.ZERO:bearings.pivot(region);
            var arm=mount.position().subtract(pivot);
            float frameYaw=region.isEmpty()?0:bearings.heading(region);
            var localArm=arm.yRot((float)Math.toRadians(frameYaw));
            double relativeAngle=Math.toRadians(yaw-frameYaw);
            float side=(float)Math.signum(localArm.x);
            float speed=module.drive(def);
            float guide=bearings.steered(id)?(float)(localArm.z*Math.sin(relativeAngle)):0;
            float moment=(float)(side*speed*Math.cos(relativeAngle))+guide;
            float differential=bearings.differential(id);
            drive.contact(speed,yaw,region.isEmpty()?mount.position().x:0,region.isEmpty()?mount.position().z:0,
                differential,kind.equals("track"));
            if (!region.isEmpty()) bearings.driveSlew(region,4*moment*((differential==0?throttle:(leftWheel.value+rightWheel.value+differential*(leftWheel.value-rightWheel.value))*.5f)));
            if (def.behavior().equals("track")) grounded++;
        }
        entityData.set(SEAT_ANCHORS,anchors);
        if (!viewLocks.equals(entityData.get(VIEW_LOCKS))) entityData.set(VIEW_LOCKS,viewLocks);
        bearings.finish();
        entityData.set(STEERING,steeringMode);

        if (boost > 0 && tickCount % 20 == 0)
            level().playSound(null, blockPosition(), net.minecraft.sounds.SoundEvents.BEACON_AMBIENT,
                net.minecraft.sounds.SoundSource.BLOCKS, .15f, 1.5f);
        float multiplier = 1 + boost;
        entityData.set(DRIVE,drive.forward(multiplier));
        entityData.set(DIFFERENTIAL,drive.differential(multiplier));
        entityData.set(AXLE_FORWARD,drive.axleForward(multiplier));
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
        frozenYaw.remove(passenger.getUUID());
        if (passenger instanceof ServerPlayer player) {
            ChairCannon.endAim(player);
            ChairGrapple.endAim(player);
            ChairShockGun.endAim(player);
        }
    }

    @Override public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (player.isSpectator() || hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        var lockAction = interactLock(player, hand);
        if (lockAction != InteractionResult.PASS) return lockAction;
        if (level().isClientSide) return InteractionResult.SUCCESS;
        var eye = player.getEyePosition();
        var end = eye.add(player.getLookAngle().scale(player.entityInteractionRange()));
        var targeted = parts.values().stream().filter(part -> part.getBoundingBox().clip(eye,end).isPresent())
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
        if (player.isShiftKeyDown() && getPassengers().isEmpty() && requireLockAccess(player)) {
            var stack = new ItemStack(isFourWheel()?ModItems.FOUR_WHEEL_CHASSIS:ModItems.MODULAR_CHAIR);
            stack.set(ModDataComponentTypes.CHAIR_ASSEMBLY, assembly());
            storeVehicleLock(stack);
            give(player, stack); discard();
        }
        return InteractionResult.CONSUME;
    }

    void interactSlot(ServerPlayer p, WheelchairModuleEntity part, InteractionHand hand) {
        String id = part.slot();
        var spec = slots.get(id);
        if (parts.get(id) != part || spec == null || !canOperate(p, part)) return;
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
            if (module == null || !canInstall(id,module)) {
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
        if (part == null || !canOperate(ctx.player(), part) || !hasLockAccess(ctx.player()) || !ItemStack.matches(held, job.held)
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
            if (module == null || modules.containsKey(id) || !canInstall(id,module)) return;
            if (!installTree(id,module,held)) { tell(ctx.player(),"invalid"); return; }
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
            case "motor", "lamp" -> {
                if (!module.enabled() && battery() == null) { tell(p, "no_power"); return; }
                modules.put(id, module.enabled(!module.enabled()));
                if (behavior(module).equals("motor")) tell(p,module.enabled() ? "motor_off" : "motor_on");
            }
            case "wheel" -> { tell(p, "tip.speed", module.drive(ChairCatalog.INSTANCE.definitions.get(module.type()))); return; }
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
