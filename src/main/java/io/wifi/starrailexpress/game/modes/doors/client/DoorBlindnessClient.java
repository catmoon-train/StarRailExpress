package io.wifi.starrailexpress.game.modes.doors.client;

import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.game.modes.doors.SREDoorGameMode;
import net.minecraft.client.Minecraft;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

/**
 * Door 模式致盲的客户端表现协调：
 *
 * <p>原版 1.21 中「失明」(BLINDNESS) 是通过 FogRenderer 的纯黑雾实现的 —— 画面会变成完全的黑屏，
 * 什么都看不见；而「黑暗」(DARKNESS) 只是把光照贴图压暗，场景轮廓仍然可见。
 *
 * <p>Doors 模式的致盲统一由「黑暗 + 失明」两个效果同时生效，因此这里判定玩家是否处于 Doors 致盲状态，
 * 让客户端停用纯黑雾、只保留黑暗带来的暗视野，使玩家不会被彻底黑屏困住。
 */
public final class DoorBlindnessClient {

    private DoorBlindnessClient() {
    }

    /**
     * 该实体当前是否处于 Doors 模式的致盲状态（同时持有黑暗与失明）。
     */
    public static boolean isDoorsBlindness(LivingEntity entity) {
        if (entity == null) {
            return false;
        }
        if (!entity.hasEffect(MobEffects.DARKNESS) || !entity.hasEffect(MobEffects.BLINDNESS)) {
            return false;
        }
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.player != entity || client.level == null) {
            return false;
        }
        if (SREClient.gameComponent == null || !SREClient.gameComponent.isRunning()) {
            return false;
        }
        return SREClient.gameComponent.getGameMode() instanceof SREDoorGameMode;
    }
}
