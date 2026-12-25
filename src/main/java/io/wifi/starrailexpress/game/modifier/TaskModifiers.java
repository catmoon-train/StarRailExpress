package io.wifi.starrailexpress.game.modifier;

import io.wifi.starrailexpress.SRE;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.modifiers.HMLModifiers;
import org.agmas.harpymodloader.modifiers.ModifierType;
import org.agmas.harpymodloader.modifiers.SREModifier;

public final class TaskModifiers {

    /** 任务管理大师：刷新任务时间间隔 -50%。 */
    public static final SREModifier TASK_MANAGER = HMLModifiers.registerModifier(new SREModifier(
            SRE.id("task_manager"),
            0x38BDF8,
            null, null, false, false).setModifierType(ModifierType.POSITIVE))
            .setDefaultEnableChance(1000)
            .setDefaultMax(1)
            .setAddedVersion("4.5");

    /** 无序者：任务刷新没有冷却。 */
    public static final SREModifier DISORDERED = HMLModifiers.registerModifier(new SREModifier(
            SRE.id("disordered"),
            0xA855F7,
            null, null, false, false).setModifierType(ModifierType.NEUTRAL))
            .setDefaultEnableChance(1000)
            .setDefaultMax(1)
            .setAddedVersion("4.5");

    private TaskModifiers() {
    }

    public static void init() {
        TASK_MANAGER.addTwoWayOpposingModifier(DISORDERED);
    }

    public static boolean hasNoTaskRefreshCooldown(Player player) {
        if (!(player instanceof ServerPlayer serverPlayer) || serverPlayer.level().isClientSide) {
            return false;
        }
        WorldModifierComponent modifiers = WorldModifierComponent.KEY.maybeGet(serverPlayer.level()).orElse(null);
        return modifiers != null && modifiers.isModifier(serverPlayer.getUUID(), DISORDERED);
    }

    public static int adjustTaskRefreshCooldown(Player player, int cooldownTicks) {
        if (!(player instanceof ServerPlayer serverPlayer) || serverPlayer.level().isClientSide) {
            return cooldownTicks;
        }
        WorldModifierComponent modifiers = WorldModifierComponent.KEY.maybeGet(serverPlayer.level()).orElse(null);
        if (modifiers == null) {
            return cooldownTicks;
        }
        if (modifiers.isModifier(serverPlayer.getUUID(), DISORDERED)) {
            // 保留 1 tick，确保下一 tick 立即触发刷新且兼容依赖 nextTaskTimer == 1 的预知逻辑
            return 1;
        }
        if (modifiers.isModifier(serverPlayer.getUUID(), TASK_MANAGER)) {
            return Math.max(2, (int) (cooldownTicks * 0.5f));
        }
        return cooldownTicks;
    }
}
