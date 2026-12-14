package org.agmas.noellesroles.game.roles.neutral.director;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.AllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.event.AllowPlayerWin;
import io.wifi.starrailexpress.event.AllowShootRevolverDrop;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnGameInitialized;
import io.wifi.starrailexpress.event.OnGameTrueStarted;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import io.wifi.starrailexpress.event.OnShieldBroken;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.noellesroles.game.command_block.CommandBlockCracks;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.WeaponDestructibleTargets;

/**
 * 导演与主演统一事件注册入口。
 */
public final class DirectorEventHandler {

    private DirectorEventHandler() {
    }

    public static void register() {
        CommandBlockCracks.registerDestructibleHandler();
        DirectorScreenManager.registerDestructibleHandler();
        WeaponDestructibleTargets.registerAim();

        ServerTickEvents.END_WORLD_TICK.register(DirectorOpeningManager::tickWorld);
        ServerTickEvents.END_WORLD_TICK.register(DirectorScreenManager::tickWorld);
        ServerTickEvents.END_WORLD_TICK.register(DirectorRecorderManager::tickWorld);

        OnGameInitialized.EVENT.register(level -> {
            DirectorScreenManager.clearAll(level.getServer());
            DirectorOpeningManager.clearAll(level.getServer());
            DirectorRecorderManager.clearAll();
        });
        OnGameTrueStarted.EVENT.register(level -> {
            DirectorScreenManager.clearAll(level.getServer());
            DirectorOpeningManager.clearAll(level.getServer());
            DirectorRecorderManager.clearAll();
        });
        OnGameEnd.EVENT.register((level, game) -> {
            DirectorScreenManager.clearAll(level.getServer());
            DirectorOpeningManager.clearAll(level.getServer());
            DirectorRecorderManager.clearAll();
        });
        ServerWorldEvents.UNLOAD.register((server, level) -> {
            DirectorScreenManager.clear(level);
            DirectorOpeningManager.clear(level);
            DirectorRecorderManager.clear(level);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            DirectorScreenManager.clearAllMaps();
            DirectorOpeningManager.clearAllMaps();
            DirectorRecorderManager.clearAll();
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            DirectorScreenManager.syncToPlayer(handler.player);
        });

        AllowPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) ->
                DirectorOpeningManager.onAllowPlayerDeathWithKiller(victim, killer, deathReason));

        OnPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            if (victim instanceof ServerPlayer sp) {
                DirectorScreenManager.onPlayerDeath(sp, deathReason);
            }
            DirectorOpeningManager.onPlayerDeath(victim);
            DirectorRecorderManager.onPlayerDeath(victim, killer, deathReason);
        });

        ModdedRoleRemoved.EVENT.register((player, role) -> {
            if (player instanceof ServerPlayer sp && role != null
                    && ModRoles.LEAD_ACTOR_ID.equals(role.identifier())) {
                DirectorOpeningManager.cleanupLeadActorEffects(sp);
            }
        });

        OnShieldBroken.EVENT.register((victim, killer) -> {
            if (victim instanceof ServerPlayer sp) {
                DirectorOpeningManager.onLeadActorShieldBroken(sp);
            }
        });

        AllowShootRevolverDrop.EVENT.register((player, target) -> {
            if (player != null && SREGameWorldComponent.KEY.get(player.level()).isRole(player, ModRoles.LEAD_ACTOR)) {
                return TrueFalseResult.FALSE;
            }
            return TrueFalseResult.PASS;
        });

        // 导演独立胜利时，确保导演与主演在统计和结算中均被记录为胜者
        AllowPlayerWin.EVENT.register((world, player, playerRole, winStatus, roundEnd, gameComponent) -> {
            if ((winStatus == WinStatus.CUSTOM || winStatus == WinStatus.CUSTOM_COMPONENT)
                    && roundEnd != null
                    && "director".equals(roundEnd.CustomWinnerID)
                    && (gameComponent.isRole(player, ModRoles.DIRECTOR)
                            || gameComponent.isRole(player, ModRoles.LEAD_ACTOR))) {
                return TrueFalseResult.TRUE;
            }
            return TrueFalseResult.PASS;
        });
    }
}
