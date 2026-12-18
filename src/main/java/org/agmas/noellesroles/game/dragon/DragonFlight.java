package org.agmas.noellesroles.game.dragon;

import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** 少年是真实乘客，只有恶龙获得临时飞行权。沿用原版方向键、升降与惯性。 */
public final class DragonFlight {
    record Pilot(boolean allowed, boolean flying, float speed, boolean noGravity) {}

    /** 仅在新一轮疯魔成功骑乘后重置，上轮的落地黑烟不能遮住本轮龙形。 */
    static void beginFlight(DragonData rider, DragonData mount) {
        rider.smokeUntil = mount.smokeUntil = 0;
        mount.jawUntil = 0;
        rider.flying = mount.flying = true;
        rider.shield = mount.shield = new DragonRules.Shield();
    }

    // 原版跟踪器不向作为载具的玩家本人发送乘客列表，其他观察者仍由原版同步。
    private static void syncPassengers(ServerPlayer dragon) {
        if (!dragon.hasDisconnected()) dragon.connection.send(new ClientboundSetPassengersPacket(dragon));
    }

    static void start(ServerPlayer boy, SREPlayerPsychoComponent psycho) {
        ServerPlayer dragon = DragonData.partner(boy);
        DragonData rider = DragonData.of(boy);
        if (rider == null || rider.pending != null || !DragonBond.available(boy, dragon)
                || boy.distanceToSqr(dragon) > 36 || dragon.isPassenger()) return;
        // 已骑在搭档身上时原版 startRiding 会返回 false，直接沿用这段骑乘关系。
        if (boy.getVehicle() != dragon && (dragon.isVehicle() || !boy.startRiding(dragon, true))) return;
        DragonData mount = DragonData.of(dragon);
        var ability = dragon.getAbilities();
        if (mount.pilot == null) {
            mount.pilot = new Pilot(ability.mayfly, ability.flying, ability.getFlyingSpeed(), dragon.isNoGravity());
        }
        beginFlight(rider, mount);
        dragon.setNoGravity(true);
        dragon.setDeltaMovement(Vec3.ZERO);
        dragon.hurtMarked = true;
        dragon.fallDistance = boy.fallDistance = 0;
        ability.mayfly = ability.flying = true;
        ability.setFlyingSpeed(.061f);
        dragon.onUpdateAbilities();
        dragon.positionRider(boy);
        syncPassengers(dragon);
        // 接管疯魔盾，不再让少年额外保留一层个人盾。
        psycho.setArmour(0);
        psycho.sync();
        mount.sync();
        rider.sync();
        DragonBond.fx(dragon, 1);
        dragon.serverLevel().playSound(null, dragon.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, .65f, 1.25f);
        DragonBond.tell(dragon, "pilot");
        DragonBond.tell(boy, "rider");
    }

    /** 从脚底向下探测实际碰撞面，室内楼板也算地面，不能用世界最高方块。 */
    public static double clearance(Player dragon) {
        Vec3 from = dragon.position().add(0, .05, 0);
        var hit = dragon.level().clip(new ClipContext(from, from.add(0, -32, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, dragon));
        return hit.getType() == HitResult.Type.MISS ? 32 : Math.max(0, dragon.getY() - hit.getLocation().y);
    }

    /** 先按视角转向，再交给原版移动处理碰撞。俯仰只影响瞄准，不带动升降。 */
    public static Vec3 steer(Vec3 velocity, float yaw, double forward, double left, int lift,
            boolean boost, double height) {
        double magnitude = Math.hypot(forward, left);
        double speed = (boost ? 1.05 : .72) / Math.max(1, magnitude);
        double angle = Math.toRadians(yaw);
        double x = (left * Math.cos(angle) - forward * Math.sin(angle)) * speed;
        double z = (forward * Math.cos(angle) + left * Math.sin(angle)) * speed;
        // 松键快速悬停，反向时比同向加速更灵敏，斜飞不额外加速。
        double response = magnitude < .01 ? .78 : velocity.x * x + velocity.z * z < 0 ? .68 : .43;
        // 松开升降键即定高；低空自动离地，仍交给原版碰撞限制头顶空间。
        double vertical = lift == 0 ? Math.clamp((1.2 - height) * .45, 0, .24)
                : velocity.y * .24 + lift * .36;
        Vec3 next = new Vec3(velocity.x + (x - velocity.x) * response,
                DragonRules.verticalSpeed(height, Math.clamp(vertical, -.55, .55)),
                velocity.z + (z - velocity.z) * response);
        return next.lengthSqr() < .0001 ? Vec3.ZERO : next;
    }

    public static boolean riding(Player player) {
        return player != null && player.getVehicle() instanceof Player mount && DragonData.isFlying(player)
                && DragonData.isBoy(player) && DragonData.isDragon(mount) && DragonData.partners(player, mount);
    }

    /** 相机与石矛共用肩后瞄准轴。空间不足时缩回眼位，不能从墙的另一侧发射。 */
    public static Vec3 aimOrigin(Player rider, Vec3 eye, float pitch, float yaw) {
        Vec3 offset = Vec3.directionFromRotation(0, yaw + 90).scale(.82)
                .add(Vec3.directionFromRotation(pitch - 90, yaw).scale(.55));
        Vec3 shoulder = eye.add(offset);
        var space = new net.minecraft.world.phys.AABB(eye, shoulder).inflate(.12);
        return rider.level().getBlockCollisions(rider, space).iterator().hasNext() ? eye : shoulder;
    }

    static void tick(ServerPlayer p, DragonData d) {
        ServerPlayer other = DragonData.partner(p);
        if (!DragonBond.available(p, other) || !DragonData.isFlying(other)) { end(p); return; }
        p.fallDistance = 0;
        if (d.pilot == null) {
            if (!DragonData.isPsycho(p) || p.getVehicle() != other) end(p);
            return;
        }
        if (other.getVehicle() != p || !DragonData.isPsycho(other)) { end(p); return; }
        if (!p.getAbilities().mayfly || !p.getAbilities().flying) {
            p.getAbilities().mayfly = p.getAbilities().flying = true;
            p.onUpdateAbilities();
        }
        double drop = -DragonRules.verticalSpeed(clearance(p), 0);
        if (drop > .001) {
            if (!p.level().getBlockCollisions(p, p.getBoundingBox().move(0, -drop, 0)).iterator().hasNext()) {
                p.connection.teleport(p.getX(), p.getY() - drop, p.getZ(), p.getYRot(), p.getXRot());
            }
        }
        if (p.tickCount % 28 == 0) p.serverLevel().playSound(null, p.blockPosition(),
                SoundEvents.ENDER_DRAGON_FLAP, SoundSource.PLAYERS, .4f, 1.1f);
    }

    static void end(ServerPlayer player) {
        DragonData d = DragonData.of(player);
        if (d == null || !d.flying) return;
        ServerPlayer other = DragonData.partner(player);
        stopOne(player, d, true);
        if (other != null) stopOne(other, DragonData.of(other), true);
    }

    static void stopOne(ServerPlayer p, DragonData d, boolean landing) {
        if (!d.flying) return;
        d.flying = false;
        d.shield = null;
        if (d.pilot != null) {
            // 下骑可能由驾驶者、乘客或断线触发，先解除关系再同步空座。
            if (p.getFirstPassenger() instanceof Player rider && rider.getUUID().equals(d.mate)) {
                rider.stopRiding();
            }
            syncPassengers(p);
            p.setNoGravity(d.pilot.noGravity);
            var a = p.getAbilities();
            if (!p.isSpectator() && !p.isCreative()) {
                a.mayfly = d.pilot.allowed;
                a.flying = d.pilot.flying;
            }
            a.setFlyingSpeed(d.pilot.speed);
            p.onUpdateAbilities();
            d.pilot = null;
        } else if (p.getVehicle() instanceof Player vehicle && vehicle.getUUID().equals(d.mate)) {
            p.stopRiding();
        }
        if (landing && GameUtils.isPlayerAliveAndSurvival(p)) {
            p.fallDistance = 0;
            p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 100, 0, false, false));
            DragonBond.smoke(p);
        } else if (landing) d.sync();
    }
}
