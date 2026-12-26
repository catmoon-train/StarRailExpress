package org.agmas.noellesroles.game.dragon;

import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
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

    /** 只有已相认、存活且不在身旁的恶龙需要先召回。 */
    public static ServerPlayer distantPartner(ServerPlayer boy) {
        if (!DragonData.isBoy(boy)) return null;
        ServerPlayer dragon = DragonData.partner(boy);
        return DragonBond.available(boy, dragon) && DragonRules.needsSummon(boy.distanceToSqr(dragon)) ? dragon : null;
    }

    public static boolean canStartPsycho(ServerPlayer sp) {
        DragonData d = DragonData.of(sp);
        if (d == null || d.flying || d.preparing() || d.pending != null || !GameUtils.isPlayerAliveAndSurvival(sp)
                || !SREGameWorldComponent.KEY.get(sp.level()).isRunning()) return false;
        if (DragonData.isDragon(sp)) return DragonData.hasFallenMate(sp) && !sp.isPassenger() && !sp.isVehicle();
        ServerPlayer dragon = DragonData.partner(sp);
        return !DragonBond.available(sp, dragon) || (!dragon.isVehicle() || sp.getVehicle() == dragon);
    }

    public static void summonForPsycho(ServerPlayer boy, ServerPlayer dragon, Runnable start) {
        DragonData d = DragonData.of(boy);
        d.psychoAt = boy.level().getGameTime() + DragonRules.PSYCHO_DELAY;
        d.startPsycho = start;
        d.syncTo(boy);
        DragonBond.descend(boy, dragon, true);
    }

    public static void cancelSummon(Player p) {
        if (!(p instanceof ServerPlayer sp)) return;
        DragonData d = DragonData.of(sp);
        if (d == null || !d.preparing()) return;
        d.psychoAt = 0;
        d.startPsycho = null;
        if (!sp.hasDisconnected()) d.syncTo(sp);
    }

    static void finishSummon(ServerPlayer boy, DragonData d) {
        try {
            if (!boy.hasDisconnected() && DragonData.isBoy(boy) && GameUtils.isPlayerAliveAndSurvival(boy)
                    && !DragonData.isPsycho(boy)) d.startPsycho.run();
        } finally {
            cancelSummon(boy);
        }
    }

    /** 关闭上一轮的落地黑烟；少年阵亡后恶龙单飞，使用同一套护盾和飞行能力。 */
    static void beginFlight(DragonData rider, DragonData mount) {
        mount.smokeUntil = mount.jawUntil = 0;
        mount.flying = true;
        mount.shield = new DragonRules.Shield();
        if (rider != null) {
            rider.smokeUntil = 0;
            rider.flying = true;
            rider.shield = mount.shield;
        }
    }

    // 原版跟踪器不向作为载具的玩家本人发送乘客列表，其他观察者仍由原版同步。
    private static void syncPassengers(ServerPlayer dragon) {
        if (!dragon.hasDisconnected()) dragon.connection.send(new ClientboundSetPassengersPacket(dragon));
    }

    static void start(ServerPlayer owner, SREPlayerPsychoComponent psycho) {
        ServerPlayer boy = DragonData.isBoy(owner) ? owner : null;
        ServerPlayer dragon = boy == null ? owner : DragonData.partner(boy);
        DragonData rider = DragonData.of(boy);
        if (boy != null) {
            if (rider == null || !DragonBond.available(boy, dragon)) return;
            dragon.stopRiding();
            if (boy.getVehicle() != dragon && (dragon.isVehicle() || !boy.startRiding(dragon, true))) return;
            rider.lastClear = boy.position();
            boy.noPhysics = true;
            boy.fallDistance = 0;
        } else if (!DragonData.hasFallenMate(dragon)) return;
        DragonData mount = DragonData.of(dragon);
        var ability = dragon.getAbilities();
        if (mount.pilot == null) {
            mount.pilot = new Pilot(ability.mayfly, ability.flying, ability.getFlyingSpeed(), dragon.isNoGravity());
        }
        beginFlight(rider, mount);
        mount.lastClear = dragon.position();
        dragon.noPhysics = true;
        dragon.setOnGround(false);
        dragon.setNoGravity(true);
        dragon.setDeltaMovement(Vec3.ZERO);
        dragon.hurtMarked = true;
        dragon.fallDistance = 0;
        ability.mayfly = ability.flying = true;
        ability.setFlyingSpeed(.061f);
        dragon.onUpdateAbilities();
        double maxY = maxFeetY(dragon);
        if (dragon.getY() > maxY + .01) {
            dragon.teleportTo(dragon.getX(), maxY, dragon.getZ());
        }
        if (boy != null) {
            if (!rider.preparing()) DragonBond.notifySummon(dragon, "called_near");
            dragon.positionRider(boy);
            syncPassengers(dragon);
            rider.sync();
            DragonBond.tell(boy, "rider");
        }
        // 接管疯魔盾，不再让少年额外保留一层个人盾。
        psycho.setArmour(0);
        psycho.sync();
        mount.sync();
        DragonBond.fx(dragon, 1);
        dragon.playNotifySound(SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, .65f, 1.25f);
        DragonBond.tell(dragon, "pilot");
    }

    private static final double CLEARANCE_RANGE = DragonRules.MAX_FLIGHT_HEIGHT + 10.0;

    /** 从脚底向下探测实际碰撞面，室内楼板也算地面，不能用世界最高方块。 */
    public static double clearance(Player dragon) {
        Vec3 from = dragon.position().add(0, .05, 0);
        var hit = dragon.level().clip(new ClipContext(from, from.add(0, -CLEARANCE_RANGE, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, dragon));
        return hit.getType() == HitResult.Type.MISS ? CLEARANCE_RANGE : Math.max(0, dragon.getY() - hit.getLocation().y);
    }

    /** 恶龙脚底可到达的安全 Y 上限，同时为骑乘少年与世界建筑高度预留余量，避免出图死亡。 */
    public static double maxFeetY(Player dragon) {
        var level = dragon.level();
        double worldMaxY = level.getMaxBuildHeight();
        var game = SREGameWorldComponent.KEY.get(level);
        boolean usePlayArea = game.getGameMode() != null && game.getGameMode().enablePlayAreaDetections();
        var area = AreasWorldComponent.KEY.get(level).getPlayArea();
        double mapMaxY = usePlayArea && area != null && area.maxY > area.minY ? area.maxY : Double.POSITIVE_INFINITY;
        Player rider = dragon.getFirstPassenger() instanceof Player p ? p : null;
        double riderFeetOffset = rider == null ? 0.0 : Math.max(1.25, rider.getY() - dragon.getY());
        double riderHeight = rider == null ? 0.0 : rider.getBbHeight();
        return DragonRules.maxFeetY(mapMaxY, worldMaxY, dragon.getBbHeight(), rider != null, riderFeetOffset, riderHeight);
    }

    /** 按视角转向，俯仰只影响瞄准，不带动升降。 */
    public static Vec3 steer(Vec3 velocity, float yaw, double forward, double left, int lift,
            boolean boost, double height) {
        return steer(velocity, yaw, forward, left, lift, boost, height, 0.0, Double.POSITIVE_INFINITY);
    }

    public static Vec3 steer(Vec3 velocity, float yaw, double forward, double left, int lift,
            boolean boost, double height, double currentY, double maxFeetY) {
        double magnitude = Math.hypot(forward, left);
        double speed = (boost ? 1.05 : .72) / Math.max(1, magnitude);
        double angle = Math.toRadians(yaw);
        double x = (left * Math.cos(angle) - forward * Math.sin(angle)) * speed;
        double z = (forward * Math.cos(angle) + left * Math.sin(angle)) * speed;
        // 松键快速悬停，反向时比同向加速更灵敏，斜飞不额外加速。
        double response = magnitude < .01 ? .78 : velocity.x * x + velocity.z * z < 0 ? .68 : .43;
        // 松开升降键即定高；低空自动离地。
        double vertical = lift == 0 ? Math.clamp((1.2 - height) * .45, 0, .24)
                : velocity.y * .24 + lift * .36;
        Vec3 next = new Vec3(velocity.x + (x - velocity.x) * response,
                DragonRules.verticalSpeed(height, currentY, maxFeetY, Math.clamp(vertical, -.55, .55)),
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

    private static boolean clearAt(ServerPlayer p, Vec3 position) {
        var box = p.getBoundingBox().move(position.subtract(p.position()));
        return p.level().getWorldBorder().isWithinBounds(box) && box.minY >= p.level().getMinBuildHeight()
                && box.maxY <= p.level().getMaxBuildHeight() && !p.level().getBlockCollisions(p, box).iterator().hasNext();
    }

    static void tick(ServerPlayer p, DragonData d) {
        boolean solo = d.pilot != null && DragonData.isPsycho(p);
        ServerPlayer other = solo ? null : DragonData.partner(p);
        if (!GameUtils.isPlayerAliveAndSurvival(p) || (solo ? !DragonData.hasFallenMate(p)
                : !DragonBond.available(p, other) || !DragonData.isFlying(other))) {
            end(p);
            if (solo) SREPlayerPsychoComponent.KEY.get(p).stopPsychoAndSync();
            return;
        }
        if (clearAt(p, p.position())) d.lastClear = p.position();
        p.noPhysics = true;
        p.fallDistance = 0;
        if (d.pilot == null) {
            if (!DragonData.isPsycho(p) || p.getVehicle() != other) end(p);
            return;
        }
        if (!solo && (other.getVehicle() != p || !DragonData.isPsycho(other))) { end(p); return; }
        if (!p.isNoGravity()) p.setNoGravity(true);
        if (!p.getAbilities().mayfly || !p.getAbilities().flying) {
            p.getAbilities().mayfly = p.getAbilities().flying = true;
            p.onUpdateAbilities();
        }
        // 仅兜底限制在地图/世界安全 Y 上限内，达到离地 30 格时不强制下压，防止飞过悬崖或空洞突然坠落。
        double maxY = maxFeetY(p);
        if (p.getY() > maxY + .01) {
            p.connection.teleport(p.getX(), maxY, p.getZ(), p.getYRot(), p.getXRot());
            if (!solo) p.positionRider(other);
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
        d.jawUntil = 0;
        p.noPhysics = p.isSpectator();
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
        // 关掉穿墙时不能把人留在实心方块里；乘客先解骑，再独立检查自己的落点。
        if (!p.hasDisconnected() && !p.isSpectator() && !clearAt(p, p.position())) {
            Vec3 safe = d.lastClear;
            if (safe == null || !clearAt(p, safe)) safe = GameUtils.getPlayerRoomSpawnPos(p);
            if (safe != null) p.teleportTo(safe.x, safe.y, safe.z);
        }
        d.lastClear = null;
        if (landing && GameUtils.isPlayerAliveAndSurvival(p)) {
            p.fallDistance = 0;
            p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 100, 0, false, false));
            DragonBond.smoke(p);
        } else if (landing) d.sync();
    }
}
