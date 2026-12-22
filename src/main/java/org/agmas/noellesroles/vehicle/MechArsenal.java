package org.agmas.noellesroles.vehicle;

import io.wifi.starrailexpress.api.hit.HitType;
import io.wifi.starrailexpress.api.hit.SREHitManager;
import io.wifi.starrailexpress.api.mirror.MirrorCopies;
import io.wifi.starrailexpress.content.item.SleepingBagManager;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.network.packet.CustomParticleS2CPayload;
import io.wifi.starrailexpress.network.packet.CustomParticleS2CPayload.Entry;
import io.wifi.starrailexpress.traindummy.TrainDummyCombat;
import io.wifi.starrailexpress.traindummy.TrainDummyEntity;
import io.wifi.starrailexpress.training.TrainingRules;
import io.wifi.starrailexpress.util.ParticleFx;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSession;
import org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSessions;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;
import org.agmas.noellesroles.vehicle.VehicleGunfire.Hit;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

import static org.agmas.noellesroles.vehicle.MechWeapon.*;

/** 服务端双挂点。输入只改变扳机，所有射击都在炮口转向完成后按槽结算一次。 */
public final class MechArsenal {
    public static final ResourceLocation SHOT_FX = Noellesroles.id("mech_shot");
    public static final ResourceLocation IMPACT_FX = Noellesroles.id("mech_impact");
    public static final ResourceLocation CHARGE_FX = Noellesroles.id("mech_charge");
    public static final ResourceLocation BLAST_FX = Noellesroles.id("mech_blast");
    private static final int TIMEOUT = 10;
    private final Slot[] slots = new Slot[2];

    private static final class Slot {
        final MechWeapon weapon;
        int ammo, reload, cooldown, serial;
        int operator = -1, seat, charge;
        long heartbeat, nextCue, nextWarning;
        boolean held, pressed;

        Slot(MechWeapon weapon) {
            this.weapon = weapon;
            ammo = weapon.capacity;
        }

        void cancel() {
            operator = -1;
            held = pressed = false;
            charge = 0;
        }

        void beginReload(VehicleEntity car) {
            if (ammo >= weapon.capacity || reload > 0) return;
            pressed = false;
            charge = 0;
            reload = weapon.reloadTicks;
            car.playSound(SoundEvents.CROSSBOW_LOADING_START.value(), .7f, .76f);
        }
    }

    public void reset(VehicleSpec spec) {
        for (int i = 0; i < 2; i++) slots[i] = new Slot(spec.weapon(i));
    }

    public void save(CompoundTag data) {
        for (int i = 0; i < 2; i++) {
            Slot s = slots[i];
            CompoundTag tag = new CompoundTag();
            tag.putString("Weapon", s.weapon.id);
            tag.putInt("Ammo", s.ammo);
            tag.putInt("Reload", s.reload);
            tag.putInt("Cooldown", s.cooldown);
            data.put("Magazine" + i, tag);
        }
    }

    public void load(CompoundTag data, VehicleSpec spec) {
        reset(spec);
        for (int i = 0; i < 2; i++) {
            Slot s = slots[i];
            CompoundTag tag = data.getCompound("Magazine" + i);
            if (!s.weapon.id.equals(tag.getString("Weapon"))) continue;
            s.ammo = Mth.clamp(tag.getInt("Ammo"), 0, s.weapon.capacity);
            s.reload = Mth.clamp(tag.getInt("Reload"), 0, s.weapon.reloadTicks);
            s.cooldown = Mth.clamp(tag.getInt("Cooldown"), 0, s.weapon.cooldownTicks);
            if (s.ammo == 0 && s.reload == 0) s.reload = s.weapon.reloadTicks;
        }
    }

    static boolean live(VehicleEntity car, ServerPlayer player) {
        if (!car.isAlive() || !car.mayRide(player) || player.hasDisconnected()
                || !TrainingRules.canInteract(player, car)
                || !player.isCreative() && !GameUtils.isPlayerAliveAndSurvival(player)) return false;
        var bio = BiohazardSessions.active(player.serverLevel());
        return bio == null || bio.phase() != BiohazardSession.Phase.INTRO && bio.phase() != BiohazardSession.Phase.ENDED;
    }

    private boolean usable(VehicleEntity car, ServerPlayer player, int slot) {
        return player.getVehicle() == car && car.mechOperator(slot) == player && car.fuse() == 0
                && !car.mechTransforming() && (!car.mechVehicle() || slots[slot].weapon != SABER) && live(car, player);
    }

    public void trigger(VehicleEntity car, ServerPlayer player, int slot, boolean held) {
        if (slot < 0 || slot > 1) return;
        Slot s = slots[slot];
        if (!held) {
            if (s.operator == player.getId()) {
                s.held = false;
                s.charge = 0;
                // 同一刻收到按下和松开时，保留一次无需蓄力的短按。
                if (!s.pressed || s.weapon.chargeTicks > 0) s.cancel();
            }
            return;
        }
        if (!usable(car, player, slot)) return;
        long now = car.level().getGameTime();
        int seat = car.seat(player);
        if (s.operator != player.getId() || s.seat != seat || now - s.heartbeat > TIMEOUT) s.cancel();
        s.operator = player.getId();
        s.seat = seat;
        s.heartbeat = now;
        if (!s.held) s.pressed = true;
        s.held = true;
    }

    public void reload(VehicleEntity car, ServerPlayer player, int slot) {
        if (slot >= 0 && slot < 2 && usable(car, player, slot)) slots[slot].beginReload(car);
    }

    public void tick(VehicleEntity car, ServerLevel level) {
        update(car, level, 0);
        update(car, level, 1);
        for (int i = 0; i < 2; i++) {
            Slot s = slots[i];
            car.syncMechWeapon(i, s.ammo, s.reload, s.cooldown, s.charge, s.serial);
        }
    }

    private void update(VehicleEntity car, ServerLevel level, int slot) {
        Slot s = slots[slot];
        MechWeapon weapon = s.weapon;
        // 弹匣和冷却一直跟着挂点走；离座、切槽、变形只取消扳机与预热。
        if (s.cooldown > 0) s.cooldown--;
        if (s.reload > 0 && --s.reload == 0) {
            s.ammo = weapon.capacity;
            car.playSound(SoundEvents.IRON_TRAPDOOR_CLOSE, .62f, 1.3f);
        }
        if (s.operator == -1) return;
        ServerPlayer player = car.mechOperator(slot);
        long now = level.getGameTime();
        if (player == null || player.getId() != s.operator || car.seat(player) != s.seat
                || now - s.heartbeat > TIMEOUT || !usable(car, player, slot)) {
            s.cancel();
            return;
        }
        boolean press = s.pressed;
        if (!s.held) s.cancel();
        if (s.reload > 0 || s.cooldown > 0) {
            // 提前按住光束炮可以在冷却结束后开始蓄力，点射武器不排队补发。
            if (weapon != BEAM) s.pressed = false;
            return;
        }
        s.pressed = false;
        if (!press && !weapon.automatic && s.charge == 0) return;
        if (s.charge < weapon.chargeTicks && ++s.charge < weapon.chargeTicks) {
            if ((s.charge - 1) % 5 == 0 && now >= s.nextCue) {
                s.nextCue = now + 5;
                ParticleFx.sendCustom(level, CHARGE_FX, car.mechMuzzle(slot), 5,
                        weapon.ordinal(), (float) s.charge / weapon.chargeTicks);
            }
            return;
        }
        if (weapon == BEAM) s.charge = 0;
        if (!fire(car, player, slot, weapon)) {
            if (now >= s.nextWarning) {
                s.nextWarning = now + 12;
                player.displayClientMessage(Component.translatable("vehicle.gun_blocked"), true);
            }
            return;
        }
        s.serial++;
        s.cooldown = weapon.cooldownTicks;
        if (weapon.capacity > 0 && --s.ammo == 0) s.beginReload(car);
    }

    private static boolean fire(VehicleEntity car, ServerPlayer player, int slot, MechWeapon weapon) {
        ServerLevel level = player.serverLevel();
        Vec3 mount = car.mechMount(slot), muzzle = car.mechMuzzle(slot), aim = car.mechAim(slot).normalize();
        if (!(aim.lengthSqr() > .99) || !Double.isFinite(mount.distanceToSqr(muzzle))
                || !level.hasChunkAt(BlockPos.containing(mount)) || !level.hasChunkAt(BlockPos.containing(muzzle))) return false;
        // 肩轴自身不能隔墙；贴脸时以轴为起点，不能跳过伸入枪管与枪口之间的目标。
        Vec3 center = car.getBoundingBox().getCenter();
        if (wall(player, center, mount) != null || VehicleGunfire.clip(player, center, mount) != null) return false;
        if (weapon == SABER || trace(car, player, mount, muzzle, weapon) != null) muzzle = mount;
        return shoot(car, player, slot, weapon, car.spec().weaponDamage(slot), mount, muzzle, aim);
    }

    /** 各平台负责校验炮架、射界和发射条件，共用后续弹道、虚拟伤害与命中特效。 */
    static boolean shoot(VehicleEntity car, ServerPlayer player, int slot, MechWeapon weapon, int damage,
                         Vec3 mount, Vec3 muzzle, Vec3 aim) {
        ServerLevel level = player.serverLevel();
        if (weapon == CANNON) {
            var random = level.random;
            aim = aim.add(random.triangle(0, .022), random.triangle(0, .022), random.triangle(0, .022)).normalize();
        }
        Vec3 end = muzzle.add(aim);
        Hit hit = null;
        if (weapon == ROCKET) {
            MechRocket rocket = new MechRocket(Vehicles.ROCKET, level);
            rocket.launch(car, player, slot, damage, muzzle, aim);
            if (!level.addFreshEntity(rocket)) return false;
        } else if (weapon == SABER) {
            hit = trace(car, player, mount, mount.add(aim.scale(weapon.range)), weapon);
        } else {
            end = muzzle.add(aim.scale(weapon.range));
            // 远射只在已有区块中扫掠，不因向视距外开火而请求同步加载。
            while (!level.hasChunksAt(Mth.floor(Math.min(muzzle.x, end.x)), Mth.floor(Math.min(muzzle.z, end.z)),
                    Mth.floor(Math.max(muzzle.x, end.x)), Mth.floor(Math.max(muzzle.z, end.z)))) {
                if (muzzle.distanceToSqr(end) < 16) return false;
                end = end.subtract(aim.scale(4));
            }
            hit = trace(car, player, muzzle, end, weapon);
            if (hit != null) end = hit.point();
        }
        Vec3 delta = end.subtract(muzzle);
        var effects = new ArrayList<Entry>();
        effects.add(Entry.at(SHOT_FX, muzzle.x, muzzle.y, muzzle.z, 0, weapon.ordinal(),
                (float) delta.x, (float) delta.y, (float) delta.z, slot));
        boolean landed = weapon == SABER
                ? area(car, player, weapon, damage, mount, aim, hit, effects)
                : hit != null && impact(car, player, weapon, damage, hit, effects);
        if (landed) confirm(car, player, slot);
        // 轨迹的中点兼顾射手和远端受击者；一次挥砍的所有火花也只发一个包。
        ParticleFx.sendCustomBatch(level, muzzle.lerp(end, .5), effects);
        return true;
    }

    private static @Nullable Vec3 wall(ServerPlayer shooter, Vec3 start, Vec3 end) {
        var hit = shooter.level().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
        return hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : null;
    }

    private static boolean targetable(VehicleEntity car, ServerPlayer shooter, Entity target, MechWeapon weapon) {
        if (!target.isAlive() || target.isSpectator() || target.getRootVehicle() == car
                || target.getRootVehicle() instanceof VehicleEntity
                || target == shooter || shooter.isPassengerOfSameVehicle(target) || !TrainingRules.canInteract(shooter, target)) return false;
        if (target instanceof TrainDummyEntity dummy) return dummy.canReceiveHits();
        if (target instanceof ServerPlayer p) {
            if (p.isCreative() || p.hasDisconnected() || !GameUtils.isPlayerAliveAndSurvival(p)) return false;
            var bio = BiohazardSessions.active(shooter.serverLevel());
            if (bio != null) {
                var state = bio.state(p.getUUID());
                if (state == null || !state.faction.isInfected() || state.permanentlyDead
                        || state.respawnAtTick > 0 || bio.isTransforming(p.getUUID())) return false;
            }
        } else if (target instanceof LivingEntity && target.isPickable() && !MirrorCopies.isCopy(target)) {
            return true;
        }
        return SREHitManager.isPrimaryTarget(target, shooter, weapon == SABER ? HitType.KNIFE : HitType.GUN);
    }

    /** 墙先截短射线，车体只认真实网格；再取比两者都近的实体受击面，不用实体脚下坐标。 */
    static @Nullable Hit trace(VehicleEntity car, ServerPlayer shooter, Vec3 start, Vec3 end, MechWeapon weapon) {
        Vec3 block = wall(shooter, start, end);
        Hit nearest = block == null ? null : new Hit(null, block);
        if (block != null) end = block;
        Hit hull = VehicleGunfire.clip(shooter, start, end);
        if (hull != null) {
            nearest = hull;
            end = hull.point();
        }
        for (Entity entity : shooter.level().getEntities(shooter, new AABB(start, end).inflate(2),
                e -> !(e instanceof VehicleEntity) && targetable(car, shooter, e, weapon))) {
            AABB box = entity.getBoundingBox();
            Vec3 point = box.contains(start) ? start : box.clip(start, end).orElse(null);
            if (entity instanceof ServerPlayer p) {
                Vec3 lying = SleepingBagManager.clipLyingHitBox(p, start, point == null ? end : point);
                if (lying != null) point = lying;
            }
            if (point != null) {
                nearest = new Hit(entity, point);
                end = point;
                if (point == start) break;
            }
        }
        return nearest;
    }

    /** 光剑和火箭都从作用点向候选目标反查一次无遮挡的命中面。直击目标不再吃第二次溅射。 */
    static boolean area(VehicleEntity car, ServerPlayer player, MechWeapon weapon, int damage, Vec3 origin,
                        Vec3 aim, @Nullable Hit direct, List<Entry> effects) {
        boolean saber = weapon == SABER;
        boolean landed = direct != null && (saber || direct.target() != null)
                && impact(car, player, weapon, damage, direct, effects);
        double radius = saber ? weapon.range : MechRocket.RADIUS;
        Vec3 side = new Vec3(aim.z, 0, -aim.x).normalize();
        Vec3 up = aim.cross(side);
        var area = new AABB(origin, origin).inflate(radius);
        for (Entity target : player.level().getEntities(car, area, e -> e instanceof VehicleEntity || targetable(car, player, e, weapon))) {
            if (direct != null && target == direct.target() || target.getRootVehicle() == car) continue;
            AABB box = target.getBoundingBox();
            if (box.distanceToSqr(origin) > radius * radius) continue;
            Vec3 offset = box.getCenter().subtract(origin);
            if (saber) {
                // 剑刃扫过整个身高范围内最近的高度，贴身矮目标也能砍中。
                double height = origin.y + aim.y * offset.horizontalDistance() / Math.max(.01, aim.horizontalDistance());
                offset = new Vec3(offset.x, Mth.clamp(height, box.minY + .01, box.maxY - .01) - origin.y, offset.z);
                double forward = aim.dot(offset);
                if (forward <= 0 || Math.abs(side.dot(offset)) > forward * Math.tan(SABER_HALF_ANGLE)
                        || Math.abs(up.dot(offset)) > .55 + forward * .48) continue;
            }
            Vec3 end = origin.add(offset.normalize().scale(radius));
            Hit hit = trace(car, player, origin, end, weapon);
            if (hit == null || hit.target() != target) continue;
            int amount = saber ? damage : MechRocket.damageAt(origin.distanceTo(hit.point()), damage);
            landed |= impact(car, player, weapon, amount, hit, effects);
        }
        return landed;
    }

    private static boolean impact(VehicleEntity car, ServerPlayer player, MechWeapon weapon, int amount,
                                  Hit hit, List<Entry> effects) {
        Entity target = hit.target();
        boolean landed = false;
        if (target != null && amount > 0 && target.getRootVehicle() != car && TrainingRules.canInteract(player, target)) {
            if (target instanceof VehicleEntity other && other.isAlive() && other.fuse() == 0) {
                VehicleCombat.hitVehicle(other, hit.part(), player, amount, false);
                landed = true;
            } else {
                ResourceLocation reason = switch (weapon) {
                    case SABER -> GameConstants.DeathReasons.GENERAL_ATTACK;
                    case ROCKET -> GameConstants.DeathReasons.GRENADE;
                    case BEAM -> GameConstants.DeathReasons.LASER_PENETRATE;
                    default -> GameConstants.DeathReasons.GUN_SHOT;
                };
                if (target instanceof TrainDummyEntity dummy) {
                    landed = TrainDummyCombat.applyVirtualDamage(dummy, player, amount, reason, false, false);
                } else if (target instanceof ServerPlayer victim) {
                    var bio = BiohazardSessions.active(player.serverLevel());
                    if (bio == null) landed = DreamHealthComponent.KEY.get(victim).hurt(player, amount, reason);
                    else {
                        bio.applyVirtualDamage(victim, player, amount, reason, weapon == SABER, false);
                        landed = true;
                    }
                }
            }
        }
        Vec3 p = hit.point();
        if (effects.size() < CustomParticleS2CPayload.MAX_ENTRIES) {
            effects.add(Entry.at(IMPACT_FX, p.x, p.y, p.z, 0, weapon.ordinal(),
                    !landed ? 0 : target instanceof VehicleEntity ? 2 : 1));
        }
        return landed;
    }

    static void confirm(VehicleEntity car, ServerPlayer player, int slot) {
        car.markMechHit(slot);
        player.playNotifySound(SoundEvents.ARROW_HIT_PLAYER, SoundSource.PLAYERS, .36f, 1.53f);
    }
}
