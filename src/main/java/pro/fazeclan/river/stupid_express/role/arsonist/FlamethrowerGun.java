package pro.fazeclan.river.stupid_express.role.arsonist;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.ParticleFx;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.neutral.leader.LeaderFollowerEffects;
import pro.fazeclan.river.stupid_express.StupidExpress;
import pro.fazeclan.river.stupid_express.constants.SEEffects;
import pro.fazeclan.river.stupid_express.constants.SEItems;
import pro.fazeclan.river.stupid_express.constants.SERoles;

/**
 * 不依赖纵火犯职业的喷火枪状态：燃料、装填冷却与喷火命中都在这里结算。
 *
 * <p>纵火犯本人继续用 {@link ArsonistRoleData}（纵火时刻会接管喷火枪、给护盾和胜利判定），
 * 其它职业拿着同一把喷火枪时走本类，因此任何人都受同样的火力上限与装填冷却约束。
 *
 * <p>本类只结算纵火犯以外的玩家，而且状态存在 {@link SimpleFlamethrowerState#HOLDER_FIELDS}
 * 里，不占用玩家的职业数据组件，所以不会影响没有职业的玩家。
 */
public final class FlamethrowerGun extends SimpleFlamethrowerState {

    /** 持有者；断线后由 {@link #forget} 丢弃整份状态。 */
    private ServerPlayer player;

    FlamethrowerGun(ServerPlayer player) {
        super();
        this.player = player;
    }

    /** 只读兜底：数据还没建立时用它画 HUD，不参与任何结算。 */
    private FlamethrowerGun() {
        super();
        this.player = null;
    }

    private static final FlamethrowerGun PLACEHOLDER = new FlamethrowerGun();

    /** HUD 在数据建立前使用的占位读数。 */
    public static FlamethrowerGun placeholder() { return PLACEHOLDER; }

    /** 玩家重连后复用同一份状态，重新指向新的 ServerPlayer。 */
    void rebind(ServerPlayer holder) { this.player = holder; }

    @Override protected void syncFlamethrowerState() {
        // 独立状态没有 RoleData 同步通道：燃料与装填由 pushState 定时推给 HUD。
    }

    /** 纵火犯由纵火时刻结算，其余玩家一律交给本类。 */
    @Override
    public boolean settledByRole() {
        if (player == null || player.level() == null) return false;
        return SREGameWorldComponent.KEY.get(player.level()).isRole(player, SERoles.ARSONIST);
    }

    private SREGameWorldComponent currentGame() {
        return player == null || player.level() == null ? null : SREGameWorldComponent.KEY.get(player.level());
    }

    /** 被操纵师、双重人格远程使用身体时，喷火枪属于真正开枪的那具身体。 */
    public static ServerPlayer resolveUser(ServerPlayer sender) {
        if (sender == null) return null;
        ServerPlayer host = org.agmas.noellesroles.game.roles.killer.manipulator.InControlCCA
                .resolveControlledHost(sender);
        return host != null ? host : sender;
    }

    /** 玩家断线 / 局末：丢弃整份状态。 */
    public static void forget(ServerPlayer holder) {
        SimpleFlamethrowerState.forget(holder);
    }

    /**
     * 把读数推给本人和观察者（被远程操控的身体不会走自己的 RoleData Tick，只能主动推送）。
     * 本类状态不占用职业数据组件，所以客户端 HUD 完全依赖这份推送。
     */
    public void pushState() {
        if (player == null) return;
        ArsonistPackets.FlamethrowerStateS2C payload = new ArsonistPackets.FlamethrowerStateS2C(
                player.getUUID(), fuelUnits, reloadTicks, reloadSpanTicks, player.isUsingItem());
        ServerPlayNetworking.send(player, payload);
        for (ServerPlayer viewer : listenersFor(player)) ServerPlayNetworking.send(viewer, payload);
    }

    // ---------------------------------------------------------------- 喷火入口

    /** 右键开火：冷却中只提示，不开火也不消耗燃料。 */
    public boolean beginSpray(ServerPlayer holder) {
        if (holder == null) return false;
        if (!canSprayNow(holder, currentGame())) {
            holder.displayClientMessage(
                    net.minecraft.network.chat.Component.translatable("message.stupid_express.flamethrower.not_ready"), true);
            return false;
        }
        holder.startUsingItem(InteractionHand.MAIN_HAND);
        return true;
    }

    /** 客户端 / 远程操控显式请求装填。 */
    public void requestReload() {
        if (player == null || settledByRole()) return;
        startReload(player, null);
    }

    /**
     * 远程操控等间接使用入口：把手里的喷火枪交给本类开始喷火。
     *
     * @return 是否已进入喷火状态。
     */
    public static boolean tryUse(ServerPlayer holder) {
        if (holder == null || !holder.getMainHandItem().is(SEItems.FLAMETHROWER)) return false;
        FlamethrowerGun gun = stateOf(holder);
        if (gun == null) return false;
        gun.pushState();
        return gun.beginSpray(holder);
    }

    // ---------------------------------------------------------------- 服务端每tick

    /** 由 {@link ArsonistEvents} 的服务端 Tick 驱动（独立状态没有 RoleData Tick）。 */
    public void serverTick(ServerPlayer holder) {
        if (holder == null) return;
        MinecraftServer server = holder.getServer();
        if (server == null) return;
        player = holder;
        // 读数每 2 tick 推一次，足够 HUD 平滑显示且不刷屏。
        if (server.getTickCount() % 2 == 0) pushState();
        if (settledByRole()) {
            // 拿到职业后由纵火时刻接管同一把枪，这里立刻退出，避免双份燃料。
            disarm(holder);
            return;
        }
        if (isSpraying(holder)) {
            if (!canOperate(holder, currentGame())) { disarm(holder); return; }
            if (!spraying) FlamethrowerSound.sprayStart(holder.serverLevel(), holder);
            spray(holder);
            return;
        }
        if (reloadTicks > 0) {
            // 比赛暂停时冻住装填进度，和纵火时刻的计时保持一致。
            if (frozen(holder)) return;
            if (!canOperate(holder, currentGame())) { disarm(holder); return; }
            if (--reloadTicks <= 0) finishReload(holder);
            return;
        }
        // 没在喷火也没在装填：收起喷火枪就清掉残留燃烧值；还握着则等下一次右键。
        if (!canOperate(holder, currentGame()) || !holder.getMainHandItem().is(SEItems.FLAMETHROWER)) {
            disarm(holder);
        }
    }

    private boolean isSpraying(ServerPlayer holder) {
        return holder.isUsingItem() && holder.getUseItem().is(SEItems.FLAMETHROWER) && fuelUnits > 0;
    }

    // ---------------------------------------------------------------- 喷火

    /** 锥形取样与纵火犯一致：碰撞箱 8 个角 + 中心，任一点进入锥形即算被火焰覆盖。 */
    private static final double[][] FLAME_SAMPLE_OFFSETS = {
            {0.0, 0.0, 0.0}, {1.0, 0.0, 0.0}, {0.0, 1.0, 0.0}, {0.0, 0.0, 1.0},
            {1.0, 1.0, 0.0}, {1.0, 0.0, 1.0}, {0.0, 1.0, 1.0}, {1.0, 1.0, 1.0},
            {0.5, 0.5, 0.5}
    };

    private static boolean inFlameCone(Vec3 origin, Vec3 look, AABB box) {
        double sx = box.maxX - box.minX;
        double sy = box.maxY - box.minY;
        double sz = box.maxZ - box.minZ;
        for (double[] offset : FLAME_SAMPLE_OFFSETS) {
            double dx = box.minX + sx * offset[0] - origin.x;
            double dy = box.minY + sy * offset[1] - origin.y;
            double dz = box.minZ + sz * offset[2] - origin.z;
            if (ArsonistRules.inFlame(dx, dy, dz, look.x, look.y, look.z)) return true;
        }
        return false;
    }

    private void spray(ServerPlayer holder) {
        SREGameWorldComponent game = currentGame();
        if (!canOperate(holder, game)) return;
        boolean boosted = LeaderFollowerEffects.isFollowerOfLeader(holder);
        Vec3 origin = holder.getEyePosition();
        Vec3 look = holder.getLookAngle().normalize();
        long now = holder.level().getGameTime();
        spraying = true;
        if (ArsonistRules.shouldConsumeFuel(now, lastPulse)) {
            lastPulse = now;
            // 参数：yaw、pitch、射程、锥半角、shooter、持枪手；客户端按同一组参数画出与实际命中一致的锥形。
            ParticleFx.sendCustom(holder.serverLevel(), StupidExpress.id("arsonist_flame"), origin, 3,
                    holder.getYRot(), holder.getXRot(), (float) ArsonistRules.FLAME_RADIUS,
                    (float) ArsonistRules.FLAME_HALF_ANGLE_DEGREES, holder.getId(),
                    holder.getMainArm() == HumanoidArm.RIGHT ? 1 : -1);
            FlamethrowerSound.sprayTick(holder.serverLevel(), holder);
            fuelUnits = ArsonistRules.fuelAfterPulse(fuelUnits);
            if (fuelUnits <= 0) {
                startReload(holder, "message.stupid_express.flamethrower.empty");
                return;
            }
        }
        for (ServerPlayer target : holder.serverLevel().getEntitiesOfClass(ServerPlayer.class,
                holder.getBoundingBox().inflate(ArsonistRules.FLAME_RADIUS),
                p -> p != holder && GameUtils.isPlayerAliveAndSurvival(p))) {
            if (!inFlameCone(origin, look, target.getBoundingBox()) || !holder.hasLineOfSight(target)) continue;
            int heat = ArsonistRules.heatAfterTick(burnValues.getOrDefault(target.getUUID(), 0),
                    boosted, holder.tickCount % 2 == 0);
            setHeat(target, heat);
            if (heat >= 100) killByFlame(holder, target);
        }
    }

    /** 烧死沿用统一的点燃死因，尸体处理、击杀结算和死亡回放都与纵火犯一致。 */
    private void killByFlame(ServerPlayer holder, ServerPlayer target) {
        target.clearFire();
        target.removeEffect(SEEffects.BURNING);
        dropHeat(target);
        GameUtils.killPlayer(target, true, holder, GameConstants.DeathReasons.IGNITED, true);
    }

    // ---------------------------------------------------------------- 状态退出

    /** 收起 / 死亡 / 局末：停止使用并清掉燃烧值，但保留燃料与装填进度。 */
    public void disarm(ServerPlayer holder) {
        boolean wasSpraying = spraying;
        if (holder != null && holder.isUsingItem() && holder.getUseItem().is(SEItems.FLAMETHROWER)) {
            holder.stopUsingItem();
        }
        forceStop();
        clearHeat(holder);
        if (wasSpraying && holder != null) FlamethrowerSound.sprayStop(holder.serverLevel(), holder);
        broadcastStop(holder);
    }

    /** 停止喷火后补发一次读数，避免客户端残留"正在喷火"。 */
    private void broadcastStop(ServerPlayer holder) {
        if (holder == null) return;
        ArsonistPackets.FlamethrowerStateS2C payload = new ArsonistPackets.FlamethrowerStateS2C(
                holder.getUUID(), fuelUnits, reloadTicks, reloadSpanTicks, false);
        ServerPlayNetworking.send(holder, payload);
        for (ServerPlayer viewer : listenersFor(holder)) ServerPlayNetworking.send(viewer, payload);
    }

    /** 松开扳机（或切枪）时调用：停火并立刻进入装填。 */
    public static void onHolderStopped(ServerPlayer holder) {
        if (holder == null) return;
        FlamethrowerGun gun = existingGun(holder);
        if (gun == null) return;
        gun.forceStop();
        if (gun.settledByRole()) return;
        if (gun.fuelUnits >= ArsonistRules.FULL_FUEL || gun.reloadTicks > 0) return;
        boolean empty = gun.fuelUnits <= 0;
        gun.startReload(holder, empty ? "message.stupid_express.flamethrower.empty" : null);
    }

    private static FlamethrowerGun existingGun(ServerPlayer holder) {
        SimpleFlamethrowerState state = existing(holder);
        return state instanceof FlamethrowerGun gun ? gun : null;
    }
}
