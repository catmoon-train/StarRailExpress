package org.agmas.noellesroles.game.dragon;

import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.game.GameUtils;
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
    record Pilot(boolean allowed, boolean flying, float speed) {}

    static void start(ServerPlayer boy, SREPlayerPsychoComponent psycho) {
        ServerPlayer dragon = DragonData.partner(boy);
        DragonData rider = DragonData.of(boy);
        if (rider == null || rider.flying || rider.pending != null || !DragonBond.available(boy, dragon)
                || boy.distanceToSqr(dragon) > 36 || dragon.isPassenger() || dragon.isVehicle()
                || DragonData.isSmoke(dragon) || !boy.startRiding(dragon, true)) return;
        DragonData mount = DragonData.of(dragon);
        var ability = dragon.getAbilities();
        mount.pilot = new Pilot(ability.mayfly, ability.flying, ability.getFlyingSpeed());
        ability.mayfly = ability.flying = true;
        ability.setFlyingSpeed(.061f);
        dragon.onUpdateAbilities();
        rider.flying = mount.flying = true;
        rider.shield = mount.shield = new DragonRules.Shield();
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

    public static void constrain(Player dragon) {
        double height = clearance(dragon);
        Vec3 v = dragon.getDeltaMovement();
        // 越过断崖时受控下沉，不把骑手瞬移进下层方块。
        double up = DragonRules.verticalSpeed(height, v.y);
        if (v.y != up) dragon.setDeltaMovement(v.x, up, v.z);
    }

    static void tick(ServerPlayer p, DragonData d) {
        ServerPlayer other = DragonData.partner(p);
        if (!DragonBond.available(p, other) || !DragonData.isFlying(other)) { end(p); return; }
        p.fallDistance = 0;
        if (d.pilot == null) {
            if (!DragonData.isPsycho(p) || p.getVehicle() != other) end(p);
            return;
        }
        if (!p.getAbilities().flying) {
            p.getAbilities().flying = true;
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
