package io.wifi.starrailexpress.jiangnan.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public class WupengBoatEntity extends Entity {
    private static final EntityDataAccessor<Float> DATA_OAR_PHASE =
            SynchedEntityData.defineId(WupengBoatEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> DATA_DOCKED =
            SynchedEntityData.defineId(WupengBoatEntity.class, EntityDataSerializers.BOOLEAN);

    private static final double CRUISE_SPEED = 0.085;
    private static final int DOCK_PAUSE_TICKS = 45;

    private final List<Vec3> routePoints = new ArrayList<>();
    private final List<Boolean> dockPoints = new ArrayList<>();
    private int currentWaypoint = 0;
    private int dockPauseTicks = 0;
    private float oarPhase = 0.0f;
    /** 是否沿航线来回行驶（true：到两端原路折返；false：闭合环线绕圈）。 */
    private boolean pingPong = false;
    /** 往返模式下的行驶方向（+1 朝航线末尾，-1 朝航线起点）。 */
    private int travelDirection = 1;

    public WupengBoatEntity(EntityType<?> entityType, Level level) {
        super(entityType, level);
        this.blocksBuilding = true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_OAR_PHASE, 0.0f);
        builder.define(DATA_DOCKED, false);
    }

    public void setRoute(List<Vec3> points, List<Boolean> docks, int startIndex) {
        this.routePoints.clear();
        this.dockPoints.clear();
        this.routePoints.addAll(points);
        this.dockPoints.addAll(docks);
        this.currentWaypoint = points.isEmpty() ? 0 : Math.floorMod(startIndex, points.size());
        this.travelDirection = 1;
    }

    /** 设置是否沿航线来回行驶（默认 false，即沿闭合环线一直绕圈）。 */
    public void setPingPong(boolean pingPong) {
        this.pingPong = pingPong;
    }

    /** 是否沿航线来回行驶。 */
    public boolean isPingPong() {
        return pingPong;
    }

    public float getOarPhase() {
        return entityData.get(DATA_OAR_PHASE);
    }

    public boolean isDocked() {
        return entityData.get(DATA_DOCKED);
    }

    @Override
    public boolean canCollideWith(Entity other) {
        return (other.canBeCollidedWith() || other.isPushable()) && !isPassengerOfSameVehicle(other);
    }

    @Override
    public boolean canBeCollidedWith() {
        return true;
    }

    @Override
    public boolean isPickable() {
        return !isRemoved();
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return getPassengers().size() < 2;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (player.isSecondaryUseActive()) {
            return InteractionResult.PASS;
        }
        if (!level().isClientSide) {
            return player.startRiding(this) ? InteractionResult.CONSUME : InteractionResult.PASS;
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void positionRider(Entity passenger, MoveFunction callback) {
        if (!hasPassenger(passenger)) {
            return;
        }
        int idx = getPassengers().indexOf(passenger);
        double longitudinal = idx == 0 ? 0.35 : -0.45;
        Vec3 offset = new Vec3(0.0, 0.32, longitudinal)
                .yRot(-getYRot() * Mth.DEG_TO_RAD);
        callback.accept(passenger, getX() + offset.x, getY() + offset.y, getZ() + offset.z);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            return;
        }
        if (routePoints.isEmpty()) {
            return;
        }
        if (dockPauseTicks > 0) {
            dockPauseTicks--;
            entityData.set(DATA_DOCKED, true);
            return;
        }
        entityData.set(DATA_DOCKED, false);

        Vec3 target = routePoints.get(currentWaypoint);
        double dx = target.x - getX();
        double dz = target.z - getZ();
        double distSq = dx * dx + dz * dz;

        if (distSq < 0.16) {
            boolean shouldDock = currentWaypoint < dockPoints.size() && dockPoints.get(currentWaypoint);
            advanceWaypoint();
            if (shouldDock) {
                dockPauseTicks = DOCK_PAUSE_TICKS;
                entityData.set(DATA_DOCKED, true);
            }
            return;
        }

        double dist = Math.sqrt(distSq);
        double step = Math.min(CRUISE_SPEED, dist);
        double mx = (dx / dist) * step;
        double mz = (dz / dist) * step;
        double my = (target.y - getY()) * 0.25;

        float desiredYaw = (float) (Mth.atan2(-dx, dz) * Mth.RAD_TO_DEG);
        float deltaYaw = Mth.wrapDegrees(desiredYaw - getYRot());
        setYRot(getYRot() + Mth.clamp(deltaYaw, -5.0f, 5.0f));

        carryDeckWalkers(mx, mz);
        setPos(getX() + mx, getY() + my, getZ() + mz);

        oarPhase = (oarPhase + 0.14f) % (Mth.TWO_PI);
        entityData.set(DATA_OAR_PHASE, oarPhase);
    }

    /** 前移到下一个航点；往返模式下走到端点会自动掉头。 */
    private void advanceWaypoint() {
        int size = routePoints.size();
        if (size <= 1) {
            currentWaypoint = 0;
            return;
        }
        if (!pingPong) {
            currentWaypoint = (currentWaypoint + 1) % size;
            return;
        }
        int next = currentWaypoint + travelDirection;
        if (next < 0 || next >= size) {
            travelDirection = -travelDirection;
            next = currentWaypoint + travelDirection;
        }
        currentWaypoint = Mth.clamp(next, 0, size - 1);
    }

    private void carryDeckWalkers(double mx, double mz) {
        AABB deckZone = getBoundingBox().inflate(0.2, 0.45, 0.2);
        List<LivingEntity> entities = level().getEntitiesOfClass(LivingEntity.class, deckZone,
                e -> !e.isSpectator() && !hasPassenger(e) && e.getY() >= getY() + 0.35);
        for (LivingEntity entity : entities) {
            entity.move(MoverType.SELF, new Vec3(mx, 0.0, mz));
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        routePoints.clear();
        dockPoints.clear();
        if (tag.contains("Route", Tag.TAG_LIST)) {
            ListTag list = tag.getList("Route", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag p = list.getCompound(i);
                routePoints.add(new Vec3(p.getDouble("x"), p.getDouble("y"), p.getDouble("z")));
                dockPoints.add(p.getBoolean("dock"));
            }
        }
        currentWaypoint = tag.getInt("WaypointIndex");
        if (!routePoints.isEmpty()) {
            currentWaypoint = Math.floorMod(currentWaypoint, routePoints.size());
        }
        dockPauseTicks = tag.getInt("DockPause");
        pingPong = tag.getBoolean("PingPong");
        travelDirection = tag.getInt("TravelDirection") < 0 ? -1 : 1;
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        ListTag list = new ListTag();
        for (int i = 0; i < routePoints.size(); i++) {
            Vec3 v = routePoints.get(i);
            CompoundTag p = new CompoundTag();
            p.putDouble("x", v.x);
            p.putDouble("y", v.y);
            p.putDouble("z", v.z);
            p.putBoolean("dock", i < dockPoints.size() && dockPoints.get(i));
            list.add(p);
        }
        tag.put("Route", list);
        tag.putInt("WaypointIndex", currentWaypoint);
        tag.putInt("DockPause", dockPauseTicks);
        tag.putBoolean("PingPong", pingPong);
        tag.putInt("TravelDirection", travelDirection);
    }
}
