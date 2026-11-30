package org.agmas.noellesroles.utils;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 服务端逐 tick 玩家位移队列：让钩索/扑击手套的位移表现为连续移动而不是瞬移。
 *
 * <p>位移期间锁定高度并关闭重力，遇到方块时按段落配置决定停下或继续下一段。
 */
public final class PlayerMotionManager {
    /** 每 tick 移动 0.5 格，约 10 格/秒。 */
    private static final double SPEED = 0.5D;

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

    /** 一段直线位移。方向与距离都应为水平量；{@code continueOnCollision} 表示撞墙后仍继续下一段。 */
    public record Segment(Vec3 direction, double distance, boolean continueOnCollision) {
    }

    /**
     * 开始一段连续位移。若已在位移中，会先按旧位移的设定恢复玩家状态再替换。
     *
     * @param keepHeight 是否全程保持当前高度（钩索与扑击手套都传 true）
     * @param onImpact   位移撞到方块时的回调，可传 null
     */
    public static void start(ServerPlayer player, List<Segment> segments, boolean keepHeight,
            @Nullable Runnable onImpact) {
        Motion previous = ACTIVE.remove(player.getUUID());
        if (previous != null) {
            previous.restore(player);
        }
        List<Segment> normalized = new ArrayList<>();
        for (Segment segment : segments) {
            if (segment == null || segment.distance() <= 0.0001D
                    || segment.direction().lengthSqr() < 0.0001D) {
                continue;
            }
            normalized.add(new Segment(segment.direction().normalize(), segment.distance(),
                    segment.continueOnCollision()));
        }
        if (normalized.isEmpty()) {
            return;
        }
        Motion motion = new Motion(player, normalized, keepHeight, onImpact);
        ACTIVE.put(player.getUUID(), motion);
        player.setNoGravity(true);
        motion.push(player);
    }

    /** 计算沿某方向在无碰撞情况下能移动的最大距离，用于让撞墙后的反向位移距离与拉拽距离一致。 */
    public static double freeDistance(ServerPlayer player, Vec3 direction, double maxDistance) {
        Vec3 origin = player.position();
        Vec3 dir = direction.normalize();
        double step = 0.1D;
        int steps = (int) Math.ceil(maxDistance / step);
        var dimensions = player.getDimensions(player.getPose());
        double halfWidth = dimensions.width() / 2.0D;
        double height = dimensions.height();
        double travelled = 0.0D;
        for (int i = 1; i <= steps; i++) {
            double d = Math.min(i * step, maxDistance);
            Vec3 candidate = origin.add(dir.x * d, 0.0D, dir.z * d);
            AABB box = new AABB(candidate.x - halfWidth, candidate.y, candidate.z - halfWidth,
                    candidate.x + halfWidth, candidate.y + height, candidate.z + halfWidth);
            if (!player.level().noCollision(player, box)) {
                break;
            }
            travelled = d;
        }
        return travelled;
    }

    private static final class Motion {
        private final UUID playerId;
        private final ServerLevel level;
        private final List<Segment> segments;
        private final boolean keepHeight;
        private final boolean originalNoGravity;
        private final @Nullable Runnable onImpact;
        private int index;
        private double remaining;
        /** 上一 tick 结束时的位置，用于计算本 tick 由速度产生的实际位移。 */
        private Vec3 lastPosition;

        private Motion(ServerPlayer player, List<Segment> segments, boolean keepHeight,
                @Nullable Runnable onImpact) {
            this.playerId = player.getUUID();
            this.level = player.serverLevel();
            this.segments = segments;
            this.keepHeight = keepHeight;
            this.originalNoGravity = player.isNoGravity();
            this.onImpact = onImpact;
            this.index = 0;
            this.remaining = segments.get(0).distance();
            this.lastPosition = player.position();
        }

        /**
         * 本 tick 的服务器物理已经跑完，按实际位移推进距离，并为下一 tick 设置速度。
         * 使用速度驱动而不是每 tick 直接写坐标，客户端才能平滑插值。
         *
         * @return 是否还有后续位移
         */
        private boolean tick(ServerPlayer player) {
            if (index >= segments.size()) {
                return false;
            }
            Segment segment = segments.get(index);
            Vec3 current = player.position();
            Vec3 moved = current.subtract(lastPosition);
            lastPosition = current;
            double expected = Math.min(SPEED, remaining);
            double progress = moved.x * segment.direction().x + moved.z * segment.direction().z;

            if (progress < expected * 0.35D) {
                if (onImpact != null) {
                    onImpact.run();
                }
                if (segment.continueOnCollision() && advance()) {
                    push(player);
                    return true;
                }
                return false;
            }

            remaining -= Math.max(0.0D, progress);
            if (remaining <= 0.0001D && !advance()) {
                return false;
            }
            push(player);
            return true;
        }

        /** 为下一 tick 设置水平速度；最后一段不足一个完整步长时自动减速。 */
        private void push(ServerPlayer player) {
            Segment segment = segments.get(index);
            double speed = Math.min(SPEED, remaining);
            player.setDeltaMovement(segment.direction().x * speed,
                    keepHeight ? 0.0D : segment.direction().y * speed,
                    segment.direction().z * speed);
            player.hurtMarked = true;
        }

        private boolean advance() {
            index++;
            if (index >= segments.size()) {
                return false;
            }
            remaining = segments.get(index).distance();
            return true;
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
