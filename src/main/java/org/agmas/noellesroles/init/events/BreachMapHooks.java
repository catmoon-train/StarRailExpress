package org.agmas.noellesroles.init.events;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.AllowSpectatorPlayerInAreas;
import io.wifi.starrailexpress.event.GameplayExtensionEvents;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.modes.breach.BreachMode;

/** 爆破使用独立场地，不沿用原地图的旁观边界、返回点和环境音。 */
public final class BreachMapHooks {
    private BreachMapHooks() {}

    public static boolean usesIndependentArena(SREGameWorldComponent game) {
        return game != null && game.getGameMode() instanceof BreachMode
                && game.getGameStatus() != SREGameWorldComponent.GameStatus.INACTIVE;
    }

    private static boolean isArenaSpectator(Player player) {
        return player != null && player.isSpectator()
                && usesIndependentArena(SREGameWorldComponent.KEY.get(player.level()));
    }

    public static void register() {
        AllowSpectatorPlayerInAreas.EVENT.register(BreachMapHooks::isArenaSpectator);
        // /stuck 默认直接传送到原地图旁观点，不经过区域限制事件。
        GameplayExtensionEvents.STUCK_COMMAND.register(context ->
                isArenaSpectator(context.getSource().getPlayer()) ? 0 : null);
    }
}
