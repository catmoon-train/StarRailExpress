package io.wifi.starrailexpress.game.modes.doors;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Door 模式致盲统一管控：
 * - 单次致盲最长 {@link #MAX_BLIND_TICKS}（6 秒），杜绝「整个实体态全程致盲」这类长时间黑屏；
 * - 两次致盲之间强制保留 {@link #VISIBLE_WINDOW_TICKS}（10 秒）可见窗口，保证玩家能看清场景再被致盲；
 * - 房间停电（熄灯）不属于致盲事件，不受本管控限制。
 *
 * <p>所有 Door 模式内的 BLINDNESS / DARKNESS 施加都必须走这里，避免各处分头施加导致黑屏叠加成持续全黑。
 */
public final class DoorBlindnessController {
    /** 单次致盲最长 6 秒。 */
    public static final int MAX_BLIND_TICKS = 120;
    /** 两次致盲之间的可见窗口 10 秒。 */
    public static final int VISIBLE_WINDOW_TICKS = 200;

    /** 玩家下一次允许被致盲的时间点（致盲结束 + 可见窗口）。 */
    private static final Map<UUID, Long> nextAllowedTick = new HashMap<>();

    private DoorBlindnessController() {
    }

    public static void clear() {
        nextAllowedTick.clear();
    }

    /**
     * 尝试施加一次致盲。
     *
     * <p>致盲统一以「黑暗 + 失明」两个效果同时生效：
     * 黑暗负责把视野压暗（场景轮廓仍可见），失明负责保留"看不见"的语义与各类判定；
     * 客户端会停用原版纯黑失明雾，避免画面变成完全黑屏。
     *
     * @return true 表示已致盲；false 表示仍处于可见窗口内，本次致盲被跳过
     */
    public static boolean applyBlindness(ServerPlayer player, int ticks) {
        return applyBlindness(player, ticks, true);
    }

    /**
     * 尝试施加一次致盲（可指定是否在被抵消时提示玩家）。
     *
     * @return true 表示已致盲；false 表示仍处于可见窗口内，本次致盲被跳过
     */
    public static boolean applyBlindness(ServerPlayer player, int ticks, boolean notifyOnResist) {
        if (player == null) {
            return false;
        }
        long now = player.serverLevel().getGameTime();
        Long next = nextAllowedTick.get(player.getUUID());
        if (next != null && now < next) {
            // 可见窗口内：拒绝再次致盲，让玩家先看清场景
            if (notifyOnResist) {
                player.displayClientMessage(Component.translatable("message.sre.door_mode.blind_resisted")
                        .withStyle(ChatFormatting.AQUA), true);
            }
            return false;
        }
        int duration = Math.min(MAX_BLIND_TICKS, Math.max(1, ticks));
        // 黑暗 + 失明 同时生效：黑暗压暗视野、失明保留"看不见"的语义
        player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, duration, 0, false, true, true));
        player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, duration, 0, false, true, true));
        nextAllowedTick.put(player.getUUID(), now + duration + VISIBLE_WINDOW_TICKS);
        return true;
    }

    /**
     * 距离下一次允许致盲还剩多少 tick（0 表示现在就可以致盲）。
     */
    public static long ticksUntilBlindAllowed(ServerPlayer player) {
        if (player == null) {
            return 0L;
        }
        Long next = nextAllowedTick.get(player.getUUID());
        if (next == null) {
            return 0L;
        }
        return Math.max(0L, next - player.serverLevel().getGameTime());
    }

    /**
     * 解除致盲效果但保留可见窗口计时（局势解除时立刻恢复视野，且不会打破 10 秒窗口）。
     */
    public static void removeBlindEffects(ServerPlayer player) {
        if (player == null) {
            return;
        }
        player.removeEffect(MobEffects.BLINDNESS);
        player.removeEffect(MobEffects.DARKNESS);
    }

    /**
     * 解除致盲并结束当前可见窗口（用于玩家被解救 / 局势解除时立刻恢复视野）。
     */
    public static void clearBlindness(ServerPlayer player) {
        if (player == null) {
            return;
        }
        removeBlindEffects(player);
        nextAllowedTick.remove(player.getUUID());
    }
}
