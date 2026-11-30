package org.agmas.noellesroles.utils;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.effects.GravityFlipEffect;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 服务端逐 tick 玩家位移管理器。
 *
 * <p>使用 {@link ServerPlayer#move(MoverType, Vec3)} 做带碰撞的连续移动，客户端按实体移动包平滑插值。
 * 钩索支持多阶段拉取、天花板先上拉再前移、途中脚底碰地继续滑行，以及撞墙后带初速度的自由下落反跳。
 */
public final class PlayerMotionManager {
    /** 钩索/后撤的直线速度（格/tick）。 */
    private static final double LINEAR_SPEED = 0.85D;
    /** 反跳初速度（格/tick）。 */
    private static final double BOUNCE_IMPULSE = 1.6D;
    /** 反跳速度衰减后的下限。 */
    private static final double BOUNCE_MIN_SPEED = 0.35D;
    /** 反跳的速度衰减系数。 */
    private static final double BOUNCE_DRAG = 0.94D;
    /** 反跳自由下落的重力（格/tick²）。 */
    private static final double GRAVITY = 0.08D;
    /** 蹬墙反跳的判定时间：4 秒。 */
    private static final int BOUNCE_WINDOW_TICKS = 4 * 20;
    /** 单次位移的最大 tick 数，防止异常卡住。 */
    private static final int MAX_TICKS = 240;

    private static final Map<UUID, Motion> ACTIVE = new HashMap<>();

    static {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (var iterator = ACTIVE.entrySet().iterator(); iterator.hasNext();) {
                Motion motion = iterator.next().getValue();
                ServerPlayer player = server.getPlayerList().getPlayer(motion.playerId);
                if (player == null || player.serverLevel() != motion.level
                        || !player.isAlive() || player.isSpectator()) {
                    motion.restore(player);
                    iterator.remove();
                    continue;
                }
                if (!motion.tick(player)) {
                    motion.restore(player);
                    iterator.remove();
                }
            }
        });
    }

    private PlayerMotionManager() {
    }

    /**
     * 单阶段直线位移。
     *
     * @param bounceOnHorizontal 撞到侧面墙时是否触发反跳；脚底碰地不会触发
     * @param onImpact           真正触发反跳时播放撞击反馈
     */
    public static void startLinear(ServerPlayer player, Vec3 direction, double distance,
            boolean bounceOnHorizontal, @Nullable Runnable onImpact) {
        if (direction.lengthSqr() < 0.0001D || distance <= 0.0001D) {
            return;
        }
        List<Phase> phases = List.of(new Phase(direction.normalize(), distance,
                bounceOnHorizontal, false));
        begin(player, new Motion(player, phases, bounceOnHorizontal ? BOUNCE_WINDOW_TICKS : 0,
                onImpact));
    }

    /**
     * 天花板钩索：先把玩家拉到落点正下方，再沿视角前移。前移距离由发射仰角决定。
     */
    public static void startCeiling(ServerPlayer player, Vec3 anchor, Vec3 forward,
            double forwardDistance, @Nullable Runnable onImpact) {
        Vec3 up = anchor.subtract(player.position());
        List<Phase> phases = new ArrayList<>();
        if (up.lengthSqr() > 0.0001D) {
            phases.add(new Phase(up.normalize(), up.length(), false, true));
        }
        if (forward.lengthSqr() > 0.0001D && forwardDistance > 0.0001D) {
            phases.add(new Phase(forward.normalize(), forwardDistance, true, false));
        }
        if (phases.isEmpty()) {
            return;
        }
        begin(player, new Motion(player, phases, BOUNCE_WINDOW_TICKS, onImpact));
    }

    /** 主动结束某玩家的位移并恢复其重力状态。 */
    public static void stop(ServerPlayer player) {
        Motion motion = ACTIVE.remove(player.getUUID());
        if (motion != null) {
            motion.restore(player);
        }
    }

    private static void begin(ServerPlayer player, Motion motion) {
        Motion previous = ACTIVE.remove(player.getUUID());
        if (previous != null) {
            previous.restore(player);
        }
        ACTIVE.put(player.getUUID(), motion);
        player.setNoGravity(true);
        if (!motion.tick(player)) {
            motion.restore(player);
            ACTIVE.remove(player.getUUID());
        }
    }

    /** 一个位移阶段。 */
    private record Phase(Vec3 direction, double distance, boolean bounceOnHorizontal,
            boolean advanceOnVertical) {
    }

    private enum Mode {
        SEQUENCE, BOUNCE
    }

    private static final class Motion {
        private final UUID playerId;
        private final ServerLevel level;
        private final boolean originalNoGravity;
        private final @Nullable Runnable onImpact;
        private final List<Phase> phases;
        private final long bounceWindowEnd;
        private Mode mode;
        private int ticks;
        private boolean flipped;

        private int phaseIndex;
        private double remaining;

        // BOUNCE
        private Vec3 bounceHorizontal;
        private double bounceSpeed;
        private double verticalVelocity;
        private int bounceTicks;

        private Motion(ServerPlayer player, List<Phase> phases, int bounceWindowTicks,
                @Nullable Runnable onImpact) {
            this.playerId = player.getUUID();
            this.level = player.serverLevel();
            this.originalNoGravity = player.isNoGravity();
            this.onImpact = onImpact;
            this.phases = phases;
            this.flipped = GravityFlipEffect.isFlipped(player);
            this.bounceWindowEnd = player.level().getGameTime() + bounceWindowTicks;
            this.mode = Mode.SEQUENCE;
            this.phaseIndex = 0;
            this.remaining = phases.get(0).distance();
        }

        /** @return 是否还有后续位移 */
        private boolean tick(ServerPlayer player) {
            if (ticks++ >= MAX_TICKS) {
                return false;
            }
            player.horizontalCollision = false;
            player.verticalCollision = false;
            return switch (mode) {
                case SEQUENCE -> tickSequence(player);
                case BOUNCE -> tickBounce(player);
            };
        }

        private boolean tickSequence(ServerPlayer player) {
            if (phaseIndex >= phases.size()) {
                return false;
            }
            Phase phase = phases.get(phaseIndex);
            double step = Math.min(LINEAR_SPEED, remaining);
            move(player, phase.direction().scale(step));

            // 只把侧面碰撞当作撞墙；脚底碰到方块时继续滑行，不结束拉取。
            if (player.horizontalCollision) {
                if (phase.bounceOnHorizontal() && canBounce(player)) {
                    notifyImpact();
                    toBounce(player);
                    return true;
                }
                return false;
            }
            if (player.verticalCollision && phase.advanceOnVertical()) {
                return advancePhase();
            }

            remaining -= step;
            if (remaining <= 0.0001D) {
                if (phase.bounceOnHorizontal() && canBounce(player)) {
                    notifyImpact();
                    toBounce(player);
                    return true;
                }
                return advancePhase();
            }
            return true;
        }

        private boolean tickBounce(ServerPlayer player) {
            if (bounceTicks++ >= BOUNCE_WINDOW_TICKS) {
                return false;
            }
            flipped = GravityFlipEffect.isFlipped(player);
            bounceSpeed = Math.max(BOUNCE_MIN_SPEED, bounceSpeed * BOUNCE_DRAG);
            verticalVelocity += flipped ? GRAVITY : -GRAVITY;
            Vec3 delta = new Vec3(bounceHorizontal.x * bounceSpeed, verticalVelocity,
                    bounceHorizontal.z * bounceSpeed);
            move(player, delta);
            if (player.onGround()
                    || (player.verticalCollision && (flipped ? verticalVelocity > 0.0D : verticalVelocity < 0.0D))) {
                return false;
            }
            return true;
        }

        private boolean advancePhase() {
            phaseIndex++;
            if (phaseIndex >= phases.size()) {
                return false;
            }
            remaining = phases.get(phaseIndex).distance();
            return true;
        }

        private boolean canBounce(ServerPlayer player) {
            return bounceWindowEnd > 0L && player.level().getGameTime() < bounceWindowEnd;
        }

        /** 撞墙后：水平方向取玩家当前视角，垂直方向只由重力决定，并给一次瞬时速度。 */
        private void toBounce(ServerPlayer player) {
            flipped = GravityFlipEffect.isFlipped(player);
            Vec3 view = player.getViewVector(1.0F);
            double length = Math.hypot(view.x, view.z);
            if (length > 0.0001D) {
                bounceHorizontal = new Vec3(view.x / length, 0.0D, view.z / length);
            } else {
                double yaw = Math.toRadians(player.getYRot());
                bounceHorizontal = new Vec3(-Math.sin(yaw), 0.0D, Math.cos(yaw));
            }
            bounceSpeed = BOUNCE_IMPULSE;
            verticalVelocity = 0.0D;
            bounceTicks = 0;
            mode = Mode.BOUNCE;
            player.connection.send(new ClientboundSetEntityMotionPacket(player.getId(),
                    bounceHorizontal.scale(bounceSpeed)));
        }

        private void notifyImpact() {
            if (onImpact != null) {
                onImpact.run();
            }
        }

        private static void move(ServerPlayer player, Vec3 delta) {
            player.move(MoverType.SELF, delta);
            // 清掉原版残余速度，避免玩家输入或惯性在下一 tick 叠加到钩索轨迹上。
            player.setDeltaMovement(Vec3.ZERO);
            player.hurtMarked = true;
        }

        private void restore(@Nullable ServerPlayer player) {
            if (player == null) {
                return;
            }
            player.setNoGravity(originalNoGravity);
            player.setDeltaMovement(Vec3.ZERO);
            player.hurtMarked = true;
            player.fallDistance = 0.0F;
        }
    }
}
