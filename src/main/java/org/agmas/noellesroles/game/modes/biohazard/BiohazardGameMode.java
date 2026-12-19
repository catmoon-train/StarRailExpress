package org.agmas.noellesroles.game.modes.biohazard;

import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardCombatService;
import org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSession;
import org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSessions;

import java.util.ArrayList;
import java.util.List;

public final class BiohazardGameMode extends GameMode {
    public static final net.minecraft.resources.ResourceLocation ID = Noellesroles.id("biohazard");

    public BiohazardGameMode() {
        super(ID, BiohazardRules.DEFAULT_TIME_MINUTES, BiohazardRules.MIN_PLAYER_COUNT);
    }

    @Override
    public boolean hasSafeTime() {
        return false;
    }

    @Override
    public boolean hasMood() {
        return false;
    }

    @Override
    public boolean suppressMoodTasks() {
        return true;
    }

    @Override
    public boolean usesIndependentMinigameTasks() {
        return true;
    }

    @Override
    public boolean minigameReplacesMoodTasks() {
        return true;
    }

    @Override
    public boolean shouldGrantDefaultQuestMoneyOnFinish() {
        return false;
    }

    @Override
    public boolean canHaveMeetingVote() {
        return false;
    }

    @Override
    public boolean canHaveMeeting() {
        return false;
    }

    @Override
    public boolean canAllPeopleSeeTime() {
        return true;
    }

    @Override
    public boolean shouldRecordPlayerStats() {
        return false;
    }

    @Override
    public boolean enableEnvironmentDetection() {
        return false;
    }

    @Override
    public void initializeGame(ServerLevel level, SREGameWorldComponent gameComp, List<ServerPlayer> players) {
        BiohazardCombatService.clearRuntimeState();
        BiohazardSession session = BiohazardSessions.create(level);
        session.initialize(level, gameComp, players);
    }

    @Override
    public void gameStarted(ServerLevel level, SREGameWorldComponent gameComp, ArrayList<ServerPlayer> players) {
        for (ServerPlayer player : players) {
            SREPlayerShopComponent.KEY.get(player).setBalance(BiohazardRules.STARTING_GOLD);
        }
        SREGameTimeComponent timer = SREGameTimeComponent.KEY.get(level);
        timer.setResetTime(BiohazardRules.matchDurationSeconds(players.size()) * 20);
        timer.reset();
        gameComp.isSkillAvailable = true;
    }

    @Override
    public void tickServerGameLoop(ServerLevel level, SREGameWorldComponent gameComp) {
        // 用 active() 而不是 getRaw()：只有「游戏在跑 + 当前模式仍是生化」时才推进会话，
        // 避免换模式/已结束后残留会话继续被 tick（潜伏期心跳等周期性逻辑随之外泄）。
        BiohazardSession session = BiohazardSessions.active(level);
        if (session == null) {
            return;
        }
        BiohazardCombatService.tickAcidOrbs(level);
        session.tick(level, gameComp);
    }

    @Override
    public void stopGame(ServerLevel level) {
        BiohazardSession session = BiohazardSessions.getRaw(level);
        if (session != null) {
            session.finalizeCleanup(level);
        }
        BiohazardCombatService.clearRuntimeState();
    }

    @Override
    public void finalizeGame(ServerLevel level, SREGameWorldComponent gameComp) {
        BiohazardSession session = BiohazardSessions.getRaw(level);
        if (session != null) {
            session.finalizeCleanup(level);
            BiohazardSessions.remove(level);
        }
        BiohazardCombatService.clearRuntimeState();
    }

    @Override
    public void recordWinStats(ServerLevel level, SREGameRoundEndComponent round, SREGameWorldComponent component) {
        // 生化模式独立战果，不写入默认谋杀段位统计
    }

    @Override
    public boolean isPlayerWinning(
            ServerLevel level,
            ServerPlayer player,
            SRERole role,
            SREGameRoundEndComponent round,
            SREGameWorldComponent component) {
        // finalizeGame 会先移除 session，结算阶段的 capture/recordWinStats 不能再读它；
        // 胜负已在 finishRound 写入 CustomWinnerPlayers，且该列表在 capture 之后才被清理。
        return round != null && round.CustomWinnerPlayers != null
                && round.CustomWinnerPlayers.contains(player.getUUID());
    }
}
