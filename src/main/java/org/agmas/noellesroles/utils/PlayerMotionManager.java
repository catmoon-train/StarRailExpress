package org.agmas.noellesroles.utils;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.AABB;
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
 * 直线位移可选自动跨越低台阶（例如扑击手套后撤跨半格方块）。
 */
public final class PlayerMotionManager {
    /** 钩索/后撤的直线速度（格/tick）。 */
    private static final double LINEAR_SPEED = 0.85D;
    /** 蹬墙反跳的水平初速度，参考飓风装置甩出玩家的速度。 */
    private static final double BOUNCE_HORIZONTAL_IMPULSE = 1.5D;
    /** 蹬墙反跳的向上初速度，参考飓风装置甩出玩家的速度（已对半下调）。 */
    private static final double BOUNCE_UPWARD_IMPULSE = 0.25D;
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
        startLinear(player, direction, distance, bounceOnHorizontal, onImpact, 0.0D);
    }

    /**
     * 单阶段直线位移，可自动跨越低台阶。
     *
     * @param bounceOnHorizontal 撞到侧面墙时是否触发反跳；脚底碰地不会触发
     * @param onImpact           真正触发反跳时播放撞击反馈
     * @param stepUpHeight       被方块挡住时允许跨上的高度（格），0 表示不跨越
     */
    public static void startLinear(ServerPlayer player, Vec3 direction, double distance,
            boolean bounceOnHorizontal, @Nullable Runnable onImpact, double stepUpHeight) {
        if (direction.lengthSqr() < 0.0001D || distance <= 0.0001D) {
            return;
        }
        List<Phase> phases = List.of(new Phase(direction.normalize(), distance,
                bounceOnHorizontal, false, stepUpHeight));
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
            phases.add(new Phase(up.normalize(), up.length(), false, true, 0.0D));
        }
        if (forward.lengthSqr() > 0.0001D && forwardDistance > 0.0001D) {
            phases.add(new Phase(forward.normalize(), forwardDistance, true, false, 0.0D));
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
            boolean advanceOnVertical, double stepUpHeight) {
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
            Vec3 delta = phase.direction().scale(step);
            // 低台阶要在原版横向碰撞终止位移前跨上，否则半格方块会把后撤直接打断。
            boolean steppedUp = phase.stepUpHeight() > 0.0D
                    && tryStepUp(player, delta, phase.stepUpHeight());
            if (!steppedUp) {
                move(player, delta);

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
            if (bounceTicks++ >= BOUNCE_WINDOW_TICKS || player.onGround()) {
                return false;
            }
            // 甩出后完全交给原版物理，和飓风装置一致，不再由管理器逐 tick 写位移。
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
            bounceTicks = 0;
            mode = Mode.BOUNCE;
            // 恢复原版重力，给一次水平+向上的瞬时速度，并同步给客户端（水平对齐飓风装置，向上已减半）。
            player.setNoGravity(originalNoGravity);
            double upward = flipped ? -BOUNCE_UPWARD_IMPULSE : BOUNCE_UPWARD_IMPULSE;
            player.setDeltaMovement(bounceHorizontal.x * BOUNCE_HORIZONTAL_IMPULSE, upward,
                    bounceHorizontal.z * BOUNCE_HORIZONTAL_IMPULSE);
            player.hurtMarked = true;
            player.connection.send(new ClientboundSetEntityMotionPacket(player));
        }

        private void notifyImpact() {
            if (onImpact != null) {
                onImpact.run();
            }
        }

        /**
         * 被方块挡住时尝试跨上低台阶：检测整段位移的扫掠 AABB，从小到大找第一个能通过的抬高量，
         * 这样半格以下的小台阶不会被抬到半格高度。反重力时方向相反，向天花板跨。
         */
        private boolean tryStepUp(ServerPlayer player, Vec3 delta, double height) {
            AABB box = player.getBoundingBox();
            AABB swept = box.minmax(box.move(delta.x, 0.0D, delta.z));
            // 只在确实被方块挡住时跨台阶，平地移动不能被凭空抬高。
            if (level.noCollision(player, swept)) {
                return false;
            }
            boolean flipped = GravityFlipEffect.isFlipped(player);
            Vec3 original = player.position();
            for (int i = 1; i <= 10; i++) {
                double vertical = (flipped ? -1.0D : 1.0D) * height * i / 10.0D;
                if (!level.noCollision(player, swept.move(0.0D, vertical, 0.0D))) {
                    continue;
                }
                player.setPos(original.x, original.y + vertical, original.z);
                move(player, delta);
                if (!player.horizontalCollision) {
                    return true;
                }
                // 极端情况下仍撞到实体或世界边界：退回原位，继续尝试或交给普通碰撞处理。
                player.setPos(original);
            }
            return false;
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
