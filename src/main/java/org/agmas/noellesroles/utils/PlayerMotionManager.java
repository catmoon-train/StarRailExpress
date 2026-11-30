package org.agmas.noellesroles.utils;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.MoverType;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.effects.GravityFlipEffect;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 服务端逐 tick 玩家位移管理器。
 *
 * <p>使用 {@link ServerPlayer#move(MoverType, Vec3)} 做带碰撞的连续移动，客户端会按实体移动包平滑插值，
 * 不是瞬移。钩索支持沿角度拉拽、天花板钟摆式弧线，以及撞墙后沿视角水平方向反跳并自由下落。
 */
public final class PlayerMotionManager {
    /** 钩索/后撤的直线速度（格/tick）。 */
    private static final double LINEAR_SPEED = 0.5D;
    /** 反跳的水平速度（格/tick）。 */
    private static final double BOUNCE_H_SPEED = 0.45D;
    /** 反跳自由下落的重力（格/tick²）。 */
    private static final double GRAVITY = 0.08D;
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
     * 直线拉拽。速度方向与距离都按真实的三维方向计算，玩家高度会随钩索角度变化。
     *
     * @param bounceOnImpact 撞墙或到达目标时是否切换为反跳下落（钩索传 true，扑击手套传 false）
     */
    public static void startLinear(ServerPlayer player, Vec3 direction, double distance,
            boolean bounceOnImpact, @Nullable Runnable onImpact) {
        if (direction.lengthSqr() < 0.0001D || distance <= 0.0001D) {
            return;
        }
        begin(player, new Motion(player, Mode.LINEAR, onImpact, direction.normalize(), distance,
                null, null));
    }

    /** 天花板钟摆：玩家绕钩索落点做弧线运动，轨迹由重力与绳长决定。 */
    public static void startSwing(ServerPlayer player, Vec3 anchor, Vec3 forward,
            @Nullable Runnable onImpact) {
        Vec3 relative = player.position().subtract(anchor);
        double ropeLength = Math.max(1.0D, relative.length());
        double horizontal = relative.x * forward.x + relative.z * forward.z;
        boolean flipped = GravityFlipEffect.isFlipped(player);
        // 反重力玩家的「下方」是世界 +Y，起摆角要按他自己的上下方向算。
        double downOffset = flipped ? relative.y : -relative.y;
        // 强制从锚点后方开始，保证摆荡方向是玩家的视线前方。
        double angle = -Math.abs(Math.atan2(horizontal, downOffset));
        if (angle > -0.08D) {
            angle = -0.08D;
        }
        begin(player, new Motion(player, Mode.SWING, onImpact, null, 0.0D,
                anchor, forward, ropeLength, angle));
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

    private enum Mode {
        LINEAR, SWING, BOUNCE
    }

    private static final class Motion {
        private final UUID playerId;
        private final ServerLevel level;
        private final boolean originalNoGravity;
        private final @Nullable Runnable onImpact;
        private boolean flipped;
        private Mode mode;
        private int ticks;

        // LINEAR
        private Vec3 direction;
        private double remaining;
        private boolean bounceOnImpact;

        // SWING
        private Vec3 anchor;
        private Vec3 forward;
        private double ropeLength;
        private double angle;
        private double angularVelocity;
        private double maxAngle;

        // BOUNCE
        private Vec3 bounceHorizontal;
        private double verticalVelocity;

        private Motion(ServerPlayer player, Mode mode, @Nullable Runnable onImpact,
                Vec3 direction, double distance, Vec3 anchor, Vec3 forward) {
            this(player, mode, onImpact, direction, distance, anchor, forward, 0.0D, 0.0D);
        }

        private Motion(ServerPlayer player, Mode mode, @Nullable Runnable onImpact,
                Vec3 direction, double distance, Vec3 anchor, Vec3 forward,
                double ropeLength, double angle) {
            this.playerId = player.getUUID();
            this.level = player.serverLevel();
            this.originalNoGravity = player.isNoGravity();
            this.onImpact = onImpact;
            this.flipped = GravityFlipEffect.isFlipped(player);
            this.mode = mode;
            this.direction = direction;
            this.remaining = distance;
            this.anchor = anchor;
            this.forward = forward;
            this.ropeLength = ropeLength;
            this.angle = angle;
            this.angularVelocity = 0.0D;
            this.maxAngle = Math.min(1.2D, Math.abs(angle) + 0.8D);
            this.bounceOnImpact = mode == Mode.LINEAR;
        }

        /** @return 是否还有后续位移 */
        private boolean tick(ServerPlayer player) {
            if (ticks++ >= MAX_TICKS) {
                return false;
            }
            player.horizontalCollision = false;
            player.verticalCollision = false;
            return switch (mode) {
                case LINEAR -> tickLinear(player);
                case SWING -> tickSwing(player);
                case BOUNCE -> tickBounce(player);
            };
        }

        private boolean tickLinear(ServerPlayer player) {
            double step = Math.min(LINEAR_SPEED, remaining);
            Vec3 delta = direction.scale(step);
            move(player, delta);

            if (player.horizontalCollision || player.verticalCollision) {
                notifyImpact();
                if (bounceOnImpact) {
                    toBounce(player);
                    return true;
                }
                return false;
            }
            remaining -= step;
            if (remaining <= 0.0001D) {
                if (bounceOnImpact) {
                    toBounce(player);
                    return true;
                }
                return false;
            }
            return true;
        }

        private boolean tickSwing(ServerPlayer player) {
            flipped = GravityFlipEffect.isFlipped(player);
            // 单摆：重力提供回复力，绳长决定角加速度；角度公式在两种重力方向下一致。
            angularVelocity += -(GRAVITY / ropeLength) * Math.sin(angle);
            angularVelocity *= 0.995D;
            angle += angularVelocity;
            if (angle > maxAngle) {
                angle = maxAngle;
            }

            // 反重力玩家的「下方」是世界 +Y，弧线整体围绕锚点翻到上方。
            double verticalSign = flipped ? 1.0D : -1.0D;
            Vec3 target = anchor.add(new Vec3(
                    forward.x * Math.sin(angle) * ropeLength,
                    verticalSign * Math.cos(angle) * ropeLength,
                    forward.z * Math.sin(angle) * ropeLength));
            Vec3 delta = target.subtract(player.position());
            move(player, delta);

            if (player.horizontalCollision || player.verticalCollision) {
                notifyImpact();
                toBounce(player);
                return true;
            }
            return angle < maxAngle - 0.001D;
        }

        private boolean tickBounce(ServerPlayer player) {
            flipped = GravityFlipEffect.isFlipped(player);
            // 垂直方向只由当前重力方向决定，与玩家朝向无关。
            verticalVelocity += flipped ? GRAVITY : -GRAVITY;
            Vec3 delta = new Vec3(bounceHorizontal.x * BOUNCE_H_SPEED, verticalVelocity,
                    bounceHorizontal.z * BOUNCE_H_SPEED);
            move(player, delta);
            if (player.onGround()
                    || (player.verticalCollision && (flipped ? verticalVelocity > 0.0D : verticalVelocity < 0.0D))) {
                return false;
            }
            return true;
        }

        /** 撞墙后：水平方向取玩家当前视角，垂直方向完全交给重力。 */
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
            verticalVelocity = 0.0D;
            mode = Mode.BOUNCE;
        }

        private void notifyImpact() {
            if (onImpact != null) {
                onImpact.run();
            }
        }

        private static void move(ServerPlayer player, Vec3 delta) {
            player.move(MoverType.SELF, delta);
            // 清掉残余速度，避免玩家输入或原版惯性在下一 tick 叠加到钩索轨迹上。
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
