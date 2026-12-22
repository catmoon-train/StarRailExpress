package org.agmas.noellesroles.game.modes.breach;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.api.SREGameModes;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SRETrainWorldComponent;
import io.wifi.starrailexpress.event.GameplayExtensionEvents;
import io.wifi.starrailexpress.event.ItemGameplayEvents;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameRules;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.modes.breach.map.BreachMap;
import org.agmas.noellesroles.game.modes.breach.map.TerminalStartTask;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

public final class BreachMode extends GameMode {
    private record Running(Match match, boolean previousJump, TerminalSky sky) {}
    private static final Map<ServerLevel, Running> MATCHES = new IdentityHashMap<>();
    private BreachMode() { super(Noellesroles.id("breach"), 30, 2); }
    static Match active(ServerLevel level) {
        var running = MATCHES.get(level);
        return running == null ? null : running.match();
    }
    public static boolean inMatch(ServerPlayer p) { return active(p.serverLevel()) != null && !p.isSpectator(); }
    public static boolean awaitingNextRound(ServerPlayer player) {
        Match match = active(player.serverLevel());
        return match != null && match.awaitingNextRound(player);
    }

    public static void selected(ServerPlayer player) {
        Match match = active(player.serverLevel());
        if (match != null) match.selected(player);
    }

    /** SRE 已在 getSpeed 结算技能增减速，仅取相对普通步行的倍率。 */
    public static double runSpeed(net.minecraft.world.entity.player.Player player) {
        var hand = player.getMainHandItem();
        double weight = hand.is(BreachItems.BLADE) ? 1 : hand.getItem() instanceof
                org.agmas.noellesroles.game.modes.biohazard.content.BioGunItem gun
                ? Arsenal.moveFactor(gun.spec()) : Arsenal.Kind.RIFLE.movement;
        double modifier = player.getSpeed() / (player.isSprinting() ? .1f : .07f);
        return BreachMovement.BLADE_SPEED * weight * Math.clamp(modifier, 0, 2);
    }

    /** 两端共用移速和体力判定，不写入永久属性或药水效果。 */
    public static boolean controlsMovement(net.minecraft.world.entity.player.Player player) {
        if (player.isSpectator() || player.isCreative() || !player.isAlive()) return false;
        var game = SREGameWorldComponent.KEY.get(player.level());
        return game.isRunning() && game.getGameMode() instanceof BreachMode && game.getRole(player) != null;
    }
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
            if (match != null) {
                clearMapJumpLimits(handler.player);
                match.rejoin(handler.player);
            }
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
        if (map != null && players.size() >= 2) {
            var sky = map.isBuiltinTerminal() ? new TerminalSky(AreasWorldComponent.KEY.get(level).areasSettings) : null;
            MATCHES.put(level, new Running(new Match(level, map, players), game.isJumpAvailable(), sky));
            // 在全局开局事件添加禁跳属性之前，同步放开客户端按键与服务端跳跃。
            game.setJumpAvailable(true);
            players.forEach(BreachMode::clearMapJumpLimits);
        }
        var timer = SREGameTimeComponent.KEY.get(level);
        timer.setResetTime(30 * 60 * 20);
        timer.reset();
    }
    private static void clearMapJumpLimits(ServerPlayer player) {
        // 包括上局离线、未走结算清理的玩家；不改基础值和其他来源的属性。
        player.getAttribute(Attributes.JUMP_STRENGTH).removeModifier(Noellesroles.id("no_jumping"));
        player.getAttribute(Attributes.GRAVITY).removeModifier(SRE.id("map"));
    }

    @Override public void gameStarted(ServerLevel level, SREGameWorldComponent game, ArrayList<ServerPlayer> players) {
        super.gameStarted(level, game, players);
        var running = MATCHES.get(level);
        if (running != null && running.sky() != null) running.sky().apply(level);
    }

    /** 基础初始化及地图开局函数之后应用。世界时间、天气、循环和车速由公共结算流程重置。 */
    private record TerminalSky(AreasSettings settings, boolean skybox, boolean fog, String fogColor) {
        TerminalSky(AreasSettings settings) {
            this(settings, settings.skyboxEnabled, settings.fogEnabled, settings.fogColor);
        }

        void apply(ServerLevel level) {
            var train = SRETrainWorldComponent.KEY.get(level);
            // 行车会隐藏原版天空，列车组件同步前还会用自己的时刻覆写世界时间。
            train.setSpeed(0);
            train.setTimeOfDay(SRETrainWorldComponent.TimeOfDay.NOON);
            SRETrainWorldComponent.KEY.sync(level);
            level.setDayTime(SRETrainWorldComponent.TimeOfDay.NOON.time);
            level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, level.getServer());
            level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, level.getServer());
            level.setWeatherParameters(120000, 0, false, false);
            settings.skyboxEnabled = false;
            settings.fogEnabled = false;
            settings.fogColor = "";
            AreasWorldComponent.KEY.get(level).sync();
        }

        void restore(ServerLevel level) {
            settings.skyboxEnabled = skybox;
            settings.fogEnabled = fog;
            settings.fogColor = fogColor;
            var areas = AreasWorldComponent.KEY.get(level);
            if (areas.areasSettings == settings) areas.sync();
        }
    }

    @Override public void tickServerGameLoop(ServerLevel level, SREGameWorldComponent game) {
        var match = active(level);
        if (match == null) {
            level.players().forEach(p -> p.sendSystemMessage(Component.translatable("breach.unavailable")));
            GameUtils.stopGame(level);
        } else if (!SREGameTimeComponent.KEY.get(level).isTimeFrozen()) match.tick();
    }
    private static void clear(ServerLevel level) {
        var running = MATCHES.remove(level);
        if (running == null) return;
        try {
            running.match().close();
        } finally {
            SREGameWorldComponent.KEY.get(level).setJumpAvailable(running.previousJump());
            if (running.sky() != null) running.sky().restore(level);
        }
    }
    @Override public void stopGame(ServerLevel level) { clear(level); }
    @Override public void finalizeGame(ServerLevel level, SREGameWorldComponent game) { clear(level); }
    @Override public boolean isPlayerWinning(ServerLevel level, ServerPlayer player, SRERole role,
            SREGameRoundEndComponent round, SREGameWorldComponent game) {
        return round != null && round.CustomWinnerPlayers.contains(player.getUUID());
    }
}
