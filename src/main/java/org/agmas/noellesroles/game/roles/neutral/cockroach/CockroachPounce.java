package org.agmas.noellesroles.game.roles.neutral.cockroach;

import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.api.visual.SouthernCockroachVisualState;
import org.agmas.noellesroles.role_data.neutral.CockroachRoleData;
import org.jetbrains.annotations.Nullable;

/** 俯冲和附着由同一个职业实例维护，只有本次目标无法伤害施法者。 */
public final class CockroachPounce {
    private static final int ATTACH_TICKS = 10 * 20;
    /**
     * 附着期间允许的最大「蟑螂—宿主」距离（格）。
     * <p>
     * 超过即视为被外力拆开（领域传送、命令传送、跨维度等）：蟑螂骑在宿主身上，
     * 宿主的 {@code positionRider} 会把乘客一起拖走，宁可立刻松手把蟑螂留在原地，
     * 也不要被拖进两万格外的领域 / 虚空。与卡布奇诺咖啡师的
     * {@code ChinoHeadRideManager#MAX_RIDE_DISTANCE}、双生之子的
     * {@code TwinChildrenHandler#MAX_BIND_TELEPORT_DISTANCE} 保持同一取舍。
     */
    public static final double MAX_ATTACH_DISTANCE = 20.0D;
    private static final double MAX_ATTACH_DISTANCE_SQ = MAX_ATTACH_DISTANCE * MAX_ATTACH_DISTANCE;
    private ServerPlayer target;
    private int diveTicks;
    private int elapsed;
    private boolean attached;
    private double angle;
    private double height;
    private int side;
    private int vertical;
    private MobEffectInstance ownSlow;

    public static boolean protects(Player victim, Entity attacker) {
        if (!(attacker instanceof ServerPlayer)) return false;
        var data = CockroachRole.data(victim);
        return data != null && data.pounce.target == attacker;
    }

    boolean start(ServerPlayer player, ServerPlayer host) {
        if (target != null || host == player || SouthernCockroachVisualState.seesAttachedCostume(host)) return false;
        target = host;
        diveTicks = elapsed = side = vertical = 0;
        player.stopFallFlying();
        return true;
    }

    void input(CockroachInput input) {
        side = Integer.signum(input.side());
        vertical = Integer.signum(input.vertical());
    }

    public void tick(ServerPlayer player, CockroachRoleData data) {
        if (target == null) return;
        if (target.isRemoved() || target.isSpectator() || target.level() != player.level()
                || !GameUtils.isPlayerAliveAndSurvival(target)) {
            clear(player);
            return;
        }
        if (isFarFrom(player, target)) {
            // 兜底：未经 teleportTo 钩子的远距离位移（领域吸附、命令直接改坐标等）同样立刻松手。
            detach(player);
            return;
        }
        if (!attached) {
            dive(player, data);
            return;
        }
        if (player.getVehicle() != target) {
            clear(player);
            return;
        }
        angle -= side * 0.13;
        height = Math.clamp(height + vertical * 0.04, 0.0, 1.0);
        follow(player);
        elapsed++;
        if (elapsed % 20 == 0) {
            transferOne(player, data);
            if (elapsed < ATTACH_TICKS) data.sync();
        }
        if (elapsed >= ATTACH_TICKS) clear(player);
        else if (!target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)) slow();
    }

    private void dive(ServerPlayer player, CockroachRoleData data) {
        var box = target.getBoundingBox();
        Vec3 delta = box.getCenter().subtract(player.getBoundingBox().getCenter());
        if (player.getBoundingBox().inflate(0.08).intersects(box)) {
            if (SouthernCockroachVisualState.seesAttachedCostume(target)) {
                clear(player);
                return;
            }
            if (player.isPassenger() || target.isVehicle() || !player.startRiding(target, true)) {
                clear(player);
                return;
            }
            attached = true;
            angle = Math.atan2(-delta.z, -delta.x);
            height = 0.55;
            SouthernCockroachVisualState.setSkillAttached(target, true);
            data.setCrawling(true);
            slow();
            follow(player);
            target.connection.send(new ClientboundSetPassengersPacket(target));
            return;
        }
        if (++diveTicks > 12 || !player.hasLineOfSight(target)) {
            clear(player);
            return;
        }
        Vec3 step = delta.normalize().scale(Math.min(0.85, delta.length()));
        if (!move(player, player.position().add(step))) clear(player);
    }

    private void slow() {
        if (target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)) return;
        ownSlow = new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ATTACH_TICKS - elapsed, 0, false, false, true);
        target.addEffect(ownSlow);
    }

    /** 只同步相对挂点，宿主的移动由原版乘客系统在两端跟随。 */
    private void follow(ServerPlayer player) {
        var box = target.getBoundingBox();
        double dx = Math.cos(angle), dz = Math.sin(angle);
        double extent = Math.max(Math.abs(dx), Math.abs(dz));
        double x = dx / extent * (box.getXsize() + player.getBbWidth()) / 2;
        double z = dz / extent * (box.getZsize() + player.getBbWidth()) / 2;
        double y = height * Math.max(0, box.getYsize() - player.getBbHeight());
        // 贴墙时逐步收回，避免在边缘和宿主中心之间来回跳动。
        for (int i = 8; i >= 0; i--) {
            Vec3 offset = new Vec3(x * i / 8, y, z * i / 8);
            var next = player.getBoundingBox().move(target.position().add(offset).subtract(player.position()));
            if (player.level().getBlockCollisions(player, next).iterator().hasNext()) continue;
            ((SouthernCockroachVisualState.Accessor) target).southernCockroach$setOffset(offset.toVector3f());
            player.fallDistance = 0;
            target.positionRider(player);
            return;
        }
    }

    private static boolean move(ServerPlayer player, Vec3 destination) {
        var next = player.getBoundingBox().move(destination.subtract(player.position()));
        if (player.level().getBlockCollisions(player, next).iterator().hasNext()) return false;
        player.fallDistance = 0;
        player.setDeltaMovement(Vec3.ZERO);
        if (player.distanceToSqr(destination) > 1.0E-8) {
            player.connection.teleport(destination.x, destination.y, destination.z, player.getYRot(), player.getXRot());
        }
        return true;
    }

    private void transferOne(ServerPlayer player, CockroachRoleData data) {
        if (pro.fazeclan.river.stupid_express.modifier.rich_heir.RichHeirHandler.blocksCoinGain(player)) return;
        var from = SREPlayerShopComponent.KEY.get(target);
        var to = SREPlayerShopComponent.KEY.get(player);
        if (from.balance <= 0 || to.balance == Integer.MAX_VALUE) return;
        // 两侧同步转账，避开普通收入的税收、加成和禁收规则。
        from.balance--;
        to.balance++;
        from.sync();
        to.sync();
        data.addGrowthCoin(player);
    }

    public void clear(ServerPlayer player) {
        if (target == null) return;
        if (attached) {
            if (player.getVehicle() == target) player.stopRiding();
            if (!target.isRemoved()) target.connection.send(new ClientboundSetPassengersPacket(target));
            SouthernCockroachVisualState.setSkillAttached(target, false);
            var current = target.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            if (current != null && current == ownSlow && current.getAmplifier() == 0
                    && current.getDuration() <= ATTACH_TICKS - elapsed + 1) {
                target.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
            }
            var data = CockroachRole.data(player);
            if (data != null && data.pounce == this) data.setCrawling(false);
        }
        attached = false;
        ownSlow = null;
        target = null;
    }

    /** 因宿主被远距离传走/位移而松手；原本已在附着中就再给双方一句提示。 */
    private void detach(ServerPlayer player) {
        ServerPlayer host = target;
        boolean wasAttached = attached;
        clear(player);
        if (wasAttached) notifyBroken(player, host);
    }

    /** 目标点与参照玩家的距离是否超过 {@link #MAX_ATTACH_DISTANCE}。 */
    private static boolean isFarFrom(double x, double y, double z, ServerPlayer reference) {
        double dx = x - reference.getX();
        double dy = y - reference.getY();
        double dz = z - reference.getZ();
        return dx * dx + dy * dy + dz * dz > MAX_ATTACH_DISTANCE_SQ;
    }

    private static boolean isFarFrom(ServerPlayer a, ServerPlayer b) {
        return a.distanceToSqr(b) > MAX_ATTACH_DISTANCE_SQ;
    }

    /**
     * 瞬间传送前置钩子（由 {@code CockroachTeleportMixin} 在 {@code teleportTo} 前调用）。
     * <p>
     * 镜像 {@code ChinoHeadRideManager#onTeleportStarting}：落点离「另一方」超过
     * {@link #MAX_ATTACH_DISTANCE} 格就先把附着解除，再让传送生效。否则下一 tick 宿主的
     * {@code positionRider} 会把骑在身上的蟑螂一并拖过去，领域崩解时人留在虚空里。
     * <p>
     * 两个方向都处理：宿主被传送 → 蟑螂留在原地；蟑螂自己被传送 → 宿主留在原地。
     *
     * @param teleported 即将被传送的玩家
     * @param destX      传送目标 X
     * @param destY      传送目标 Y
     * @param destZ      传送目标 Z
     */
    public static void onTeleportStarting(ServerPlayer teleported, double destX, double destY, double destZ) {
        if (teleported == null || teleported.level().isClientSide()) return;
        // 没有骑乘关系就不可能有附着，快速跳过（蟑螂自己的俯冲位移每 tick 都会走这里）。
        if (teleported.getVehicle() == null && teleported.getPassengers().isEmpty()) return;
        // 情况一：被传送的是宿主——挂在它身上的蟑螂留在原地
        MinecraftServer server = teleported.server;
        if (server != null) {
            for (ServerPlayer rider : server.getPlayerList().getPlayers()) {
                if (rider == teleported) continue;
                var data = CockroachRole.data(rider);
                if (data == null || data.pounce.target != teleported) continue;
                if (isFarFrom(destX, destY, destZ, rider)) data.pounce.detach(rider);
            }
        }
        // 情况二：被传送的是蟑螂本人——宿主留在原地
        var own = CockroachRole.data(teleported);
        if (own != null && own.pounce.target != null && isFarFrom(destX, destY, destZ, own.pounce.target)) {
            own.pounce.detach(teleported);
        }
    }

    /** 因远距离传送/位移被动松手时给双方一句提示，避免玩家以为是自己掉下来的。 */
    private static void notifyBroken(@Nullable ServerPlayer rider, @Nullable ServerPlayer host) {
        Component message = Component.translatable("message.noellesroles.cockroach.detached")
                .withStyle(ChatFormatting.YELLOW);
        if (rider != null) rider.displayClientMessage(message, true);
        if (host != null) host.displayClientMessage(message, true);
    }

    public int remainingSeconds() {
        return attached ? (ATTACH_TICKS - elapsed + 19) / 20 : 0;
    }
}
