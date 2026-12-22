package org.agmas.noellesroles.vehicle;

import io.wifi.starrailexpress.api.hit.HitType;
import io.wifi.starrailexpress.api.hit.SREHitManager;
import io.wifi.starrailexpress.api.mirror.MirrorCopies;
import io.wifi.starrailexpress.content.item.SleepingBagManager;
import io.wifi.starrailexpress.customitem.CustomItemData;
import io.wifi.starrailexpress.event.TargetingEvents;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.util.SniperProjectileUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.agmas.noellesroles.client.gunfx.GunTracerS2CPacket;
import org.agmas.noellesroles.client.gunfx.GunTracers;
import org.agmas.noellesroles.init.ModItems;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.Predicate;

/** 车的外包围只用于粗筛。命中、损伤部件和弹道终点均取同一次车体求交。 */
public final class VehicleGunfire {
    /** 手枪对载具的单发耐久，数值统一由 {@link VehicleCombat} 管理。 */
    public static final float HANDGUN = VehicleCombat.REVOLVER_DAMAGE;
    /** 狙击枪对载具的单发耐久（手枪的 2.5 倍），数值统一由 {@link VehicleCombat} 管理。 */
    public static final float SNIPER = VehicleCombat.SNIPER_DAMAGE;

    private VehicleGunfire() {}

    /** point 为空表示车未干预，沿用原目标；只有实际截获的车辆可以结算损伤。 */
    public record Hit(@Nullable Entity target, @Nullable Vec3 point, @Nullable VehiclePart part) {
        public Hit(Entity target, Vec3 point) { this(target, point, null); }
        public void damageHandgun(ServerPlayer shooter, ItemStack gun) {
            if (!gun.is(ModItems.FAKE_REVOLVER)) {
                damage(shooter, gun.is(ModItems.ZERO_ONE_FIVE_GUN) ? HANDGUN / 2.0F : HANDGUN);
            }
        }

        /** 耐久与冷却规则统一转交 {@link VehicleCombat}，这里只负责“确实命中了车体”。 */
        public void damage(ServerPlayer shooter, float damage) {
            if (point == null) return;
            if (target instanceof VehicleEntity vehicle) {
                VehicleCombat.hitVehicle(vehicle, part, shooter, damage, true);
            } else if (target instanceof ServerPlayer rider) {
                VehicleCombat.interceptRiderDamage(rider, shooter, damage);
            }
        }

        public void trace(ServerPlayer shooter, double range) {
            if (point == null) GunTracers.broadcast(shooter, target, range);
            else GunTracers.toPoint(shooter, point, false, GunTracerS2CPacket.STYLE_DEFAULT);
        }
    }

    /** 给已有弹道的枪使用：end 已按墙、屏障或更近目标截短，不重算准心或散布。 */
    public static @Nullable Hit clip(Player shooter, Vec3 start, Vec3 end) {
        if (!Double.isFinite(start.distanceToSqr(end))) return null;
        return nearest(vehicles(shooter, new AABB(start, end)), start, end);
    }

    /** 已指定目标的枪线以目标受击面为终点，不能让目标身后的车抢走这发子弹。 */
    public static @Nullable Hit between(Player shooter, Entity target) {
        Vec3 eye = shooter.getEyePosition();
        if (target.getBoundingBox().contains(eye)) return null;
        Vec3 end = target.getEyePosition();
        Hit car = clip(shooter, eye, target.getBoundingBox().clip(eye, end).orElse(end));
        return car != null && wall(shooter, eye, car.point, false) == null ? car : null;
    }

    private static List<VehicleEntity> vehicles(Player shooter, AABB box) {
        return shooter.level().getEntitiesOfClass(VehicleEntity.class, box.inflate(5.3D),
                vehicle -> vehicle.isAlive() && !shooter.isPassengerOfSameVehicle(vehicle.rootCar())
                        && !MirrorCopies.isCopy(vehicle)
                        && TargetingEvents.ALLOW_GUN_TARGET.invoker().allow(shooter, vehicle));
    }

    private static @Nullable Hit nearest(List<VehicleEntity> cars, Vec3 start, Vec3 end) {
        Hit nearest = null;
        double distance = start.distanceToSqr(end);
        for (VehicleEntity vehicle : cars) {
            VehicleMesh.Hit surface = vehicle.clipShot(start, end);
            if (surface == null) continue;
            Vec3 point = vehicle.world(surface.point());
            if (point != null && start.distanceToSqr(point) < distance) {
                distance = start.distanceToSqr(point);
                nearest = new Hit(vehicle, point, surface.part());
            }
        }
        return nearest;
    }

    /** 左轮客户端射程有 15 / 20 格之分，不能拿服务端收包的距离容差延长射程。 */
    public static Hit handgun(ServerPlayer shooter, @Nullable Entity reported) {
        ItemStack gun = shooter.getMainHandItem();
        if (!gun.is(TMMItemTags.GUNS) || gun.is(ModItems.FAKE_REVOLVER)) return new Hit(reported, null);
        if (gun.is(ModItems.ZERO_ONE_FIVE_GUN)) return resolve(shooter, reported, 30.0D, false);
        double range = gun.is(ModItems.SHERIFF_REVOLVER) || gun.is(ModItems.PATROLLER_REVOLVER)
                || gun.is(ModItems.ONCE_REVOLVER) || gun.is(ModItems.EXECUTIONER_GUN) ? 15.0D : 20.0D;
        return resolve(shooter, reported, range, false);
    }

    /** 旧协议只上报实体编号。即使报空枪也要沿服务端视线求交，不能凭车辆编号直接扣血。 */
    public static Hit resolve(ServerPlayer shooter, @Nullable Entity reported, double range, boolean sniper) {
        VehicleEntity reportedCar = reported instanceof VehicleEntity vehicle ? vehicle : null;
        if (reportedCar != null) reported = null;
        Vec3 eye = shooter.getEyePosition();
        Vec3 endRay = eye.add(shooter.getViewVector(1.0F).scale(range));
        Hit car = clip(shooter, eye, endRay);
        if (car == null) {
            if (reportedCar != null) {
                Hit occupied = occupiedCar(shooter, reportedCar, eye, endRay, sniper);
                return occupied == null ? new Hit(null, null) : occupied;
            }
            VehicleEntity carrier = riderCarrier(reported, shooter);
            if (carrier != null && reported != null) {
                Vec3 point = reported.getBoundingBox().clip(eye, endRay).orElse(null);
                if (point != null && wall(shooter, eye, point, sniper) == null && eye.distanceTo(point) <= range) {
                    return hitCarrier(carrier, point);
                }
                return new Hit(null, null);
            }
            return new Hit(reported, null);
        }
        Vec3 wall = wall(shooter, eye, car.point, sniper);
        Vec3 end = wall == null ? car.point : wall;
        if (reported != null && before(reported, eye, end)) return new Hit(reported, null);
        if (wall != null) return new Hit(null, null);

        // 漏报、旧客户端或移动中的近目标也能挡车；不能把旧包的空枪改成对玩家的击杀。
        HitType type = sniper ? HitType.SNIPER : HitType.GUN;
        EntityHitResult front = frontTarget(shooter, eye, end, type);
        if (front != null) {
            Vec3 point = front.getEntity().getBoundingBox().clip(eye, end).orElse(front.getLocation());
            VehicleEntity carrier = riderCarrier(front.getEntity(), shooter);
            return carrier == null ? new Hit(null, point) : hitCarrier(carrier, point);
        }
        return car;
    }

    /** 只接受车内确实存在可攻击乘员的射线；不信任仅凭实体编号上报的载具目标。 */
    private static @Nullable Hit occupiedCar(ServerPlayer shooter, VehicleEntity car, Vec3 eye, Vec3 rayEnd, boolean sniper) {
        if (!car.isAlive() || shooter.isPassengerOfSameVehicle(car.rootCar())) return null;
        Vec3 wall = wall(shooter, eye, rayEnd, sniper);
        Vec3 end = wall == null ? rayEnd : wall;
        HitType type = sniper ? HitType.SNIPER : HitType.GUN;
        Vec3 nearest = null;
        for (Entity passenger : car.rootCar().getPassengers()) {
            if (!(passenger instanceof ServerPlayer) || !SREHitManager.isPrimaryTarget(passenger, shooter, type)) continue;
            Vec3 point = passenger.getBoundingBox().clip(eye, end).orElse(null);
            if (point != null && (nearest == null || eye.distanceToSqr(point) < eye.distanceToSqr(nearest))) nearest = point;
        }
        return nearest == null ? null : hitCarrier(car, nearest);
    }

    private static @Nullable VehicleEntity riderCarrier(@Nullable Entity target, Entity shooter) {
        if (!(target instanceof net.minecraft.world.entity.player.Player)) return null;
        return target.getRootVehicle() instanceof VehicleEntity car && car.isAlive()
                && !shooter.isPassengerOfSameVehicle(car) ? car.seatBody(car.seat(target)) : null;
    }

    private static Hit hitCarrier(VehicleEntity carrier, Vec3 point) {
        if (carrier.train != null) carrier = carrier.train.nearest(point);
        return new Hit(carrier, point, VehiclePart.at(carrier.local(point), carrier.model()));
    }

    private static @Nullable EntityHitResult frontTarget(Player shooter, Vec3 eye, Vec3 end, HitType type) {
        for (Player player : shooter.level().players()) {
            if (player != shooter && player.getBoundingBox().contains(eye)
                    && SREHitManager.isPrimaryTarget(player, shooter, type)) return new EntityHitResult(player, eye);
        }
        return ProjectileUtil.getEntityHitResult(shooter.level(), shooter, eye, end,
                new AABB(eye, end).inflate(1.0D), e -> SREHitManager.isPrimaryTarget(e, shooter, type), 0.0F);
    }

    /** 与原 ProjectileUtil.getHitResultOnViewVector 共用同一根射线（插值参数为 0）。 */
    private static @Nullable Hit intercept(Player shooter, HitResult original, double range, boolean sniper) {
        Vec3 eye = shooter.getEyePosition();
        Hit car = clip(shooter, eye, eye.add(shooter.getViewVector(0.0F).scale(range)));
        if (car == null || original instanceof EntityHitResult entity && before(entity.getEntity(), eye, car.point)) {
            return null;
        }
        return wall(shooter, eye, car.point, sniper) == null ? car : null;
    }

    /** 客户端也选中车而不是车后的人；狙击烟迹等可以直接使用精确命中点。 */
    public static HitResult prefer(Player shooter, HitResult original, double range, boolean sniper) {
        Hit car = intercept(shooter, original, range, sniper);
        if (car != null) return new EntityHitResult(car.target, car.point);
        // 射线穿过开放车门/玻璃瞄准乘员时仍以车体为目标，不能绕过载具耐久直接击杀玩家。
        if (original instanceof EntityHitResult entityHit) {
            VehicleEntity carrier = riderCarrier(entityHit.getEntity(), shooter);
            if (carrier != null) {
                Vec3 point = entityHit.getEntity().getBoundingBox().clip(shooter.getEyePosition(),
                        shooter.getViewVector(1.0F).scale(range).add(shooter.getEyePosition())).orElse(entityHit.getLocation());
                return new EntityHitResult(carrier, point);
            }
        }
        return original;
    }
    /** 自定义枪可以穿人但不能穿车。逐发按致死所需命中数均摊，弹道样式只影响显示。 */
    public static boolean interceptCustom(ServerPlayer shooter, HitResult original, CustomItemData data,
            Predicate<Entity> targets, boolean autoMode, boolean first) {
        Hit car = intercept(shooter, original, data.gunRange, data.tracerThroughBarrier);
        if (car == null) return false;
        // 旧穿屏障逻辑只继续查方块；不能因此把屏障后、车辆前的有效目标当成空气。
        if (data.tracerThroughBarrier && !(original instanceof EntityHitResult)) {
            Vec3 eye = shooter.getEyePosition();
            if (ProjectileUtil.getEntityHitResult(shooter.level(), shooter, eye, car.point,
                    new AABB(eye, car.point).inflate(1.0D), targets, 0.0F) != null) return false;
        }
        if (first && data.showTracer) {
            int style = data.tracerStyle() == CustomItemData.TracerStyle.SNIPER
                    ? GunTracerS2CPacket.STYLE_SNIPER : GunTracerS2CPacket.STYLE_DEFAULT;
            GunTracers.toPoint(shooter, car.point, true, style);
        }
        float base = GameConstants.DeathReasons.SNIPER_RIFLE.toString().equals(data.lethalDeathReason) ? SNIPER : HANDGUN;
        int shots = data.lethalOnRayHit ? 1 : autoMode ? data.autoShotsToFinal : data.hitsToFinal;
        car.damage(shooter, base / Math.max(1, shots));
        return true;
    }

    /** 短霰弹只有锥形范围、没有逐弹轨迹。中心线优先，再逐圈采样；同一台车只结算一次。 */
    public static Collection<Hit> fan(Player shooter, Vec3 eye, Vec3 aim, Vec3 right,
            double halfAngle, double lethalRange, double range) {
        List<VehicleEntity> cars = vehicles(shooter, new AABB(eye, eye).inflate(range));
        if (cars.isEmpty()) return List.of();
        var hits = new LinkedHashMap<Entity, Hit>();
        Vec3 up = right.cross(aim).normalize();
        for (int ring = 0; ring <= 3; ring++) {
            double radius = Math.tan(Math.toRadians(halfAngle * ring / 3.0D));
            int rays = Math.max(1, 8 * ring);
            for (int i = 0; i < rays; i++) {
                double angle = i * 2.0D * Math.PI / rays;
                Vec3 dir = aim.add(right.scale(radius * Math.cos(angle))).add(up.scale(radius * Math.sin(angle)));
                Hit car = nearest(cars, eye, eye.add(dir.normalize().scale(range)));
                if (car == null) continue;
                Hit previous = hits.get(car.target);
                if (previous != null && (eye.distanceTo(previous.point) <= lethalRange
                        || eye.distanceTo(car.point) > lethalRange)) continue;
                if (wall(shooter, eye, car.point, false) == null && frontTarget(shooter, eye, car.point, HitType.GUN) == null) {
                    hits.put(car.target, car);
                }
            }
        }
        return hits.values();
    }

    // ProjectileUtil 的普通实体命中位置是脚部，必须比较真正的入射面（包括睡袋躺姿和贴脸）。
    private static boolean before(Entity entity, Vec3 eye, Vec3 end) {
        AABB box = entity.getBoundingBox();
        return box.contains(eye) || box.clip(eye, end).isPresent()
                || entity instanceof Player player && SleepingBagManager.clipLyingHitBox(player, eye, end) != null;
    }

    private static @Nullable Vec3 wall(Player shooter, Vec3 eye, Vec3 end, boolean sniper) {
        var result = shooter.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, shooter) {
            @Override
            public VoxelShape getBlockShape(BlockState state, BlockGetter level, BlockPos pos) {
                if (sniper && SniperProjectileUtil.isBarrierBlock(state)) return Shapes.empty();
                return super.getBlockShape(state, level, pos);
            }
        });
        return result.getType() == HitResult.Type.BLOCK ? result.getLocation() : null;
    }
}
