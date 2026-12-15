package org.agmas.noellesroles.game.modes.breach;

import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.api.SREGameModes;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.GameplayExtensionEvents;
import io.wifi.starrailexpress.event.ItemGameplayEvents;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.modes.breach.map.BreachMap;
import org.agmas.noellesroles.game.modes.breach.map.TerminalStartTask;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

public final class BreachMode extends GameMode {
    private static final Map<ServerLevel, Match> MATCHES = new IdentityHashMap<>();
    private BreachMode() { super(Noellesroles.id("breach"), 30, 2); }
    static Match active(ServerLevel level) { return MATCHES.get(level); }
    public static boolean inMatch(ServerPlayer p) { return active(p.serverLevel()) != null && !p.isSpectator(); }
    @Override public boolean shouldStopWhenNoPlayers() { return false; }

    public static void register() {
        BreachItems.register();
        BreachRules.register();
        net.fabricmc.fabric.api.message.v1.ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, sender, bound) -> {
            var match = active(sender.serverLevel());
            if (match == null) return true;
            if (!sender.hasEffect(org.agmas.noellesroles.init.ModEffects.CHAT_BAN)) match.chat(sender, message);
            return false;
        });
        SREGameModes.registerGameMode(new BreachMode());
        BreachMap.register();
        BreachNet.register();
        io.wifi.starrailexpress.event.AllowGameInitialize.EVENT.register((level, mode, players) -> {
            if (!(mode instanceof BreachMode)) return true;
            if (players.size() >= 2 && (!GameUtils.isStartingGame || BreachMap.load(level) != null)) return true;
            level.players().forEach(p -> p.sendSystemMessage(Component.translatable("breach.unavailable")));
            return false;
        });
        GameplayExtensionEvents.ALLOW_DEFAULT_INTRO.register(p ->
                !(SREGameWorldComponent.KEY.get(p.level()).getGameMode() instanceof BreachMode));
        GameplayExtensionEvents.ALLOW_KILL_ENTRY.register((victim, body, killer, reason, forced) ->
                forced || !(victim.level() instanceof ServerLevel level) || active(level) == null);
        ItemGameplayEvents.ALLOW_GUN_FIRE.register((p, target) -> active(p.serverLevel()) == null);
        ItemGameplayEvents.ALLOW_KNIFE_ATTACK.register((p, target) -> active(p.serverLevel()) == null);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            Match match = active(handler.player.serverLevel());
            if (match != null) match.leave(handler.player);
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            Match match = active(handler.player.serverLevel());
            if (match != null) match.rejoin(handler.player);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> server.getAllLevels().forEach(BreachMode::clear));
    }
    // 使用独立地图包，不重置当前列车地图。
    @Override public boolean usesProceduralMap() { return true; }
    @Override public io.wifi.starrailexpress.game.ServerTaskInfoClasses.ServerTaskInfo createProceduralMapTask(
            ServerLevel level, io.wifi.starrailexpress.cca.AreasWorldComponent areas, int time) {
        return new TerminalStartTask(level, () -> GameUtils.trueStartGame(level, this, time));
    }
    @Override public boolean hasSafeTime() { return false; }
    @Override public boolean hasMood() { return false; }
    @Override public boolean suppressMoodTasks() { return true; }
    @Override public boolean usesIndependentMinigameTasks() { return true; }
    @Override public boolean shouldGrantDefaultQuestMoneyOnFinish() { return false; }
    @Override public boolean canHaveMeetingVote() { return false; }
    @Override public boolean canHaveMeeting() { return false; }
    @Override public boolean shouldRecordPlayerStats() { return false; }
    @Override public boolean enableEnvironmentDetection() { return false; }
    @Override public boolean enablePlayAreaDetections() { return false; }

    @Override public void initializeGame(ServerLevel level, SREGameWorldComponent game, List<ServerPlayer> players) {
        clear(level);
        game.clearRoleMap();
        for (var player : players) game.addRole(player, TMMRoles.DISCOVERY_CIVILIAN, false);
        game.syncRolesNow();
        var map = BreachMap.load(level);
        if (map != null && players.size() >= 2) MATCHES.put(level, new Match(level, map, players));
        var timer = SREGameTimeComponent.KEY.get(level);
        timer.setResetTime(30 * 60 * 20);
        timer.reset();
    }
    @Override public void tickServerGameLoop(ServerLevel level, SREGameWorldComponent game) {
        var match = active(level);
        if (match == null) {
            level.players().forEach(p -> p.sendSystemMessage(Component.translatable("breach.unavailable")));
            GameUtils.stopGame(level);
        } else if (!SREGameTimeComponent.KEY.get(level).isTimeFrozen()) match.tick();
    }
    private static void clear(ServerLevel level) {
        var match = MATCHES.remove(level);
        if (match != null) match.close();
    }
    @Override public void stopGame(ServerLevel level) { clear(level); }
    @Override public void finalizeGame(ServerLevel level, SREGameWorldComponent game) { clear(level); }
    @Override public boolean isPlayerWinning(ServerLevel level, ServerPlayer player, SRERole role,
            SREGameRoundEndComponent round, SREGameWorldComponent game) {
        return round != null && round.CustomWinnerPlayers.contains(player.getUUID());
    }
}
