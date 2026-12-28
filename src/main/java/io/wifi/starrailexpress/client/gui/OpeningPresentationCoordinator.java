/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.wifi.starrailexpress.client.gui;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.client.gui.screen.gamemode.custom_role.DarkPickScreen;
import io.wifi.starrailexpress.client.gui.screen.MapSelectorScreen;
import io.wifi.starrailexpress.client.gui.screen.MapVoteResultScreen;
import io.wifi.starrailexpress.client.gui.screen.MapVoteScreen;
import io.wifi.starrailexpress.client.gui.screen.WithParentScreenPauseScreen;
import io.wifi.starrailexpress.client.gui.screen.gamemode.draft.SpecialDraftScreen;
import io.wifi.starrailexpress.client.gui.screen.gamemode.role_rotation.RoleRotationScreen;
import io.wifi.starrailexpress.client.gui.screen.gamemode.role_rotation.RoleSelectionScreenFactory;
import io.wifi.starrailexpress.client.gui.screen.gamemode.role_rotation.VolunteerOpenSelectScreen;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapIntroClientCache;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.content.vote.client.RoleRotationCache;
import io.wifi.starrailexpress.content.vote.client.SpringDeparture;
import io.wifi.starrailexpress.content.vote.client.VoteStyle;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.exmo.sre.camera.client.AdvancedCameraDirector;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

/**
 * Serializes role rotation, camera, welcome copy, and the final map-rules HUD.
 */
public final class OpeningPresentationCoordinator {
    public enum State {
        IDLE, WAITING_FOR_GAME, WAITING_FOR_PRESENTATION, WAITING_FOR_TRACK, SHOWING_RULES, COMPLETE
    }

    private static State state = State.IDLE;
    private static String mapId;
    private static long eligibleAfter;
    private static int quietTicks;
    private static final DepartureCurtain departure = new DepartureCurtain();
    private static final long RESULT_SCREEN_MS = 10_000L;
    private static final long DEPARTURE_STALL_MS = 30_000L;
    private static long resultScreenDeadline;
    private static long departureDeadline;
    private static long springStartedAt;
    private static int highestStartingFade;
    private static int lowestRunningFade;
    private static boolean suppressInterruptedFade;

    private OpeningPresentationCoordinator() {
    }

    public static void queueMap(String id) {
        mapId = id;
        state = State.WAITING_FOR_GAME;
        eligibleAfter = 0L;
        quietTicks = 0;
        departure.clear();
        // 结果页到点收起，黑幕仍等运镜、选职或世界淡入接管，不能一起掀开。
        long now = Util.getMillis();
        springStartedAt = 0L;
        resultScreenDeadline = now + RESULT_SCREEN_MS;
        departureDeadline = now + DEPARTURE_STALL_MS;
        highestStartingFade = -1;
        lowestRunningFade = Integer.MAX_VALUE;
        suppressInterruptedFade = false;
        MapRuleIntroHud.clear();
    }

    /** 仅撤销投票过场。不要用 clear() 清掉已经收到的职业公布或接管画面的开场演出。 */
    public static void cancelDeparture(Minecraft client) {
        closeDeparture(client, false);
    }

    private static void closeDeparture(Minecraft client, boolean timedOut) {
        if (departureDeadline != 0L || state == State.WAITING_FOR_TRACK) {
            departureDeadline = 0L;
            departure.clear();
            suppressInterruptedFade = hasOpeningFade(client);
            // 开局通知和运镜分开发送。若前者刚到，先恢复 HUD，留两秒给后续镜头显示规则卡。
            if (timedOut && state == State.WAITING_FOR_PRESENTATION) {
                state = State.WAITING_FOR_TRACK;
            } else {
                state = State.IDLE;
                mapId = null;
            }
            eligibleAfter = 0L;
            quietTicks = 0;
        }
        if (client.screen instanceof MapVoteScreen || client.screen instanceof MapSelectorScreen) {
            client.setScreen(null);
        }
    }

    private static boolean hasOpeningFade(Minecraft client) {
        if (client.level == null) return false;
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(client.level);
        return game.getFade() > 0 && game.getGameStatus() != SREGameWorldComponent.GameStatus.STOPPING;
    }

    public static void onGameStarted() {
        onGameStarted("");
    }

    public static void onGameStarted(String authoritativeMapId) {
        if (authoritativeMapId != null && !authoritativeMapId.isBlank()) {
            mapId = authoritativeMapId;
        }
        if (mapId == null)
            mapId = currentMapId(Minecraft.getInstance());
        if (state == State.WAITING_FOR_GAME && departureDeadline != 0L) {
            departureDeadline = Util.getMillis() + DEPARTURE_STALL_MS;
        }
        state = State.WAITING_FOR_PRESENTATION;
        eligibleAfter = System.currentTimeMillis() + 500L;
        quietTicks = 0;
    }

    /** STARTING 时渐黑、开局后逐步淡入。只认本轮的新进度，重复同步或来回跳动不能无限续期。 */
    private static boolean departureStalled(SREGameWorldComponent game, long now) {
        int fade = game.getFade();
        if (game.getGameStatus() == SREGameWorldComponent.GameStatus.STARTING
                && lowestRunningFade == Integer.MAX_VALUE && fade > highestStartingFade) {
            highestStartingFade = fade;
            departureDeadline = now + DEPARTURE_STALL_MS;
        } else if (game.isRunning() && game.getGameStatus() != SREGameWorldComponent.GameStatus.STOPPING
                && fade < lowestRunningFade) {
            lowestRunningFade = fade;
            departureDeadline = now + DEPARTURE_STALL_MS;
        }
        return now >= departureDeadline;
    }

    public static void tick(Minecraft client) {
        if (client.level == null || client.player == null) {
            if (state != State.IDLE || departure.isVisible() || suppressInterruptedFade) clear();
            return;
        }
        // 回收黑幕后，不要让同一段尚未退完的世界淡入重新盖住画面。
        if (suppressInterruptedFade && !hasOpeningFade(client)) suppressInterruptedFade = false;
        boolean voteGui = isVoteResultScreen(client.screen);
        if (voteGui && departureDeadline == 0L) {
            // ESC 菜单持有旧结果页，取消或超时后返回不能再次启动黑幕。
            client.setScreen(null);
            voteGui = false;
        }
        boolean rotationReady = RoleRotationCache.canReOpen()
                || io.wifi.starrailexpress.content.vote.client.SpecialDraftClientCache.isActive();
        boolean cameraIntro = AdvancedCameraDirector.isPresentationActive();
        long now = Util.getMillis();
        boolean resultExpired = departureDeadline != 0L && now > resultScreenDeadline;
        if (voteGui && (cameraIntro || (resultExpired && rotationReady))) {
            leaveVoteGui(client, true, rotationReady);
            voteGui = false;
        } else if (voteGui && resultExpired) {
            // 沿用原来结果页的关闭时机；慢地图此时可能尚未进入 STARTING。
            client.setScreen(null);
            voteGui = false;
        }
        tickDeparture(client, voteGui, rotationReady, resultExpired);
        voteGui = isVoteResultScreen(client.screen);
        if (departureDeadline != 0L) {
            SREGameWorldComponent game = SREGameWorldComponent.KEY.get(client.level);
            if (!voteGui && (cameraIntro || rotationReady || client.screen instanceof DarkPickScreen
                    || (game.isRunning() && game.getFade() == 0))) {
                departureDeadline = 0L;
                if (!departure.isReleasing()) departure.clear();
                if (state == State.WAITING_FOR_GAME) state = State.IDLE;
            } else if (departureStalled(game, now)) {
                SRE.LOGGER.warn("[MapVote] 发车过场超时，撤销黑幕: stallMs={}, map={}, state={}, game={}, fade={}, screen={}",
                        now - departureDeadline + DEPARTURE_STALL_MS, mapId, state, game.getGameStatus(), game.getFade(),
                        client.screen == null ? "none" : client.screen.getClass().getSimpleName());
                closeDeparture(client, true);
                return;
            }
        }
        if (state == State.WAITING_FOR_TRACK) {
            if (++quietTicks > 40) {
                state = State.COMPLETE;
                return;
            }
            if (!AdvancedCameraDirector.isTrackActive() || client.screen != null) return;
            state = State.WAITING_FOR_PRESENTATION;
        }
        rotationReady = RoleRotationCache.canReOpen()
                || io.wifi.starrailexpress.content.vote.client.SpecialDraftClientCache.isActive();
        if (state == State.WAITING_FOR_PRESENTATION) {
            if (mapId == null)
                mapId = currentMapId(client);
            // 开局运镜一激活，规则卡就与它同步显示（而不是等运镜播完再单独展示）。
            // 注意：角色公布的 welcome 在开局时已置位、但会被运镜暂停（不渲染），
            // 因此这里不因 welcome 待播而推迟规则卡；welcome 等运镜结束后再播放。
            if (AdvancedCameraDirector.isTrackActive()) {
                // 真开局镜头开始 = 职业已确定、轮选阶段已结束：清理客户端可能残留的
                // 轮选状态，避免其把轮选界面反复顶出或冻结后续的 welcome。
                RoleRotationCache.finishRotation();
                if (mapId != null && client.screen == null) {
                    MapRuleIntroHud.start(mapId);
                    state = State.SHOWING_RULES;
                }
                return;
            }
            boolean blocked = isPresentationBlocked(client, voteGui);
            quietTicks = blocked ? 0 : quietTicks + 1;
            if (quietTicks >= 8 && (!voteGui || departure.isFullyCovered())) {
                leaveVoteGui(client, voteGui, rotationReady);
                // 没有开局运镜（如观战者收不到开场镜头）：不展示规则卡，直接结束开场流程。
                if (!rotationReady && !RoundTextRenderer.isWelcomeActive()) {
                    state = State.COMPLETE;
                }
            }
        } else if (state == State.SHOWING_RULES) {
            // 规则卡只在开局运镜期间展示。按 T 开聊天等屏幕不暂停也不清空它：
            // 只是悬浮在卡片上方，卡片时间轴照常推进，运镜轨道结束即同步结束。
            if (!AdvancedCameraDirector.isTrackActive()) {
                MapRuleIntroHud.clear();
                state = State.COMPLETE;
                return;
            }
            MapRuleIntroHud.tick(client);
        }
    }

    public static void render(FakeGuiGraphics graphics, float partialTick) {
        Minecraft client = Minecraft.getInstance();
        boolean screenOpen = client.screen != null;
        if (!screenOpen) {
            renderCurtain(graphics.getDefaultGuiGraphics(), partialTick, false);
        }
        boolean welcomeActive = RoundTextRenderer.isWelcomeActive();
        // 规则卡与开局运镜同步显示：聊天等悬浮屏打开也不暂停，卡片照常绘制在其背后；
        // welcome 同样不因普通 UI 暂停，可绘制时照常绘制。
        if (state == State.SHOWING_RULES && (!welcomeActive || shouldWaitForWelcome())) {
            MapRuleIntroHud.render(graphics.getDefaultGuiGraphics(), partialTick);
            return;
        }
        if (welcomeActive && !shouldWaitForWelcome()) {
            if (client.player != null)
                RoundTextRenderer.renderWelcomeGui(client.font, client.player, graphics, partialTick);
        }
    }

    private static void tickDeparture(Minecraft client, boolean voteGui, boolean rotationReady, boolean resultExpired) {
        if (client.screen instanceof DarkPickScreen) {
            departure.clear();
            return;
        }
        if (voteGui) {
            float cover = client.screen instanceof MapVoteScreen vote ? vote.guiCoverAmount() : 1.0F;
            // 结果页只跟发车倒计时铺黑，不要因为游戏已开始就提前盖住。
            departure.tick(cover, rotationReady);
            if (rotationReady && departure.canHandoff(true)) {
                if (!departure.isReleasing())
                    departure.release();
                // 开局运镜还在播时（志愿海选模式）先只把黑幕收掉，界面等运镜播完再打开
                client.setScreen(RoleSelectionScreenFactory.canShowNow()
                        ? RoleSelectionScreenFactory.create()
                        : null);
            }
            return;
        }
        if (AdvancedCameraDirector.isPresentationActive()) {
            departure.clear();
            return;
        }
        if (!departure.isVisible())
            return;
        if (rotationReady) {
            if (!departure.isReleasing())
                departure.release();
            departure.tick(0, false);
            return;
        }
        if (departure.isReleasing()) {
            departure.tick(0, false);
            return;
        }
        // 菜单本身不铺黑，但返回结果页或仍在加载的世界时不能提前露出画面。
        if (client.screen != null && departureDeadline != 0L && (resultExpired
                || (client.screen instanceof WithParentScreenPauseScreen pause && isVoteResultScreen(pause.parent)))) {
            return;
        }
        // 仅延续已经铺好的黑幕。异步重置时世界仍可为 INACTIVE，由无进展超时兜底。
        if (client.screen == null && departureDeadline != 0L && (hasOpeningFade(client)
                || (resultExpired && !SREGameWorldComponent.KEY.get(client.level).isRunning()))) {
            departure.tick(1.0F, true);
            return;
        }
        departure.clear();
    }

    private static boolean isPresentationBlocked(Minecraft client, boolean voteGui) {
        if (AdvancedCameraDirector.isPresentationActive())
            return false;
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(client.level);
        return mapId == null || MapIntroClientCache.isRefreshPending()
                || System.currentTimeMillis() < eligibleAfter
                || RoleRotationCache.isSelecting() || RoleRotationCache.getConfirmCountdown() > 0
                || io.wifi.starrailexpress.content.vote.client.SpecialDraftClientCache.isActive()
                || !game.isRunning() || game.getFade() > 0
                || (client.screen != null && !voteGui);
    }

    private static void leaveVoteGui(Minecraft client, boolean voteGui, boolean rotationReady) {
        if (!voteGui)
            return;
        if (!rotationReady) {
            client.setScreen(null);
            departure.clear();
            return;
        }
        if (!departure.isReleasing())
            departure.release();
        // 开局运镜还在播时（志愿海选模式）先把投票结果页收掉、露出动画画面，
        // 界面等运镜结束后由 SREClient / 接收器自动打开。
        if (RoleSelectionScreenFactory.canShowNow()) {
            client.setScreen(RoleSelectionScreenFactory.create());
        } else {
            client.setScreen(null);
            departure.tick(0.0F, false);
        }
    }

    /** Runs after Screen.render: destination artwork and text fade together. */
    public static void renderScreenOverlay(Screen screen, GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (Minecraft.getInstance().screen != screen) return;
        boolean outgoing = isVoteResultScreen(screen);
        // 暂停菜单等普通界面不能被黑幕覆盖；仅保留选职接管时的淡出。
        boolean selecting = screen instanceof RoleRotationScreen || screen instanceof VolunteerOpenSelectScreen
                || screen instanceof SpecialDraftScreen;
        if (outgoing || (selecting && departure.isReleasing())) {
            renderCurtain(graphics, partialTick, outgoing);
        }
        // 结果界面仍接收输入时，风格菜单最后绘制，不被发车幕布盖住。
        if (outgoing && screen instanceof MapVoteScreen vote) {
            graphics.pose().pushPose();
            try {
                graphics.pose().translate(0, 0, 1000);
                vote.renderResultOverlay(graphics, mouseX, mouseY, departure.opacity(partialTick));
                graphics.flush();
            } finally {
                graphics.pose().popPose();
            }
        }
    }

    private static void renderCurtain(GuiGraphics graphics, float partialTick, boolean outgoingScreen) {
        if (!departure.isVisible())
            return;
        float opacity = departure.opacity(partialTick);
        int alpha = Math.round(255.0F * opacity);
        graphics.pose().pushPose();
        try {
            graphics.pose().translate(0, 0, 1000);
            graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), alpha << 24);
            graphics.flush();
            if (VoteStyle.isSpring()) {
                long now = Util.getMillis();
                if (springStartedAt == 0L) springStartedAt = now;
                float fade = departure.isReleasing() ? opacity : Math.max(0, (opacity - .55F) / .45F);
                SpringDeparture.render(graphics, mapId, (now - springStartedAt) / 1000F, fade);
                graphics.flush();
            }
        } finally {
            graphics.pose().popPose();
        }
        if (outgoingScreen) {
            departure.frameRendered(partialTick);
        }
    }

    /**
     * Pause welcome copy and sounds while another cinematic opening stage owns the
     * screen (intro camera / role rotation / departure curtain). Plain UIs such as
     * the chat must NOT pause welcome: it simply continues.
     */
    public static boolean shouldWaitForWelcome() {
        return Minecraft.getInstance().screen instanceof DarkPickScreen
                || RoleRotationCache.canReOpen()
                || io.wifi.starrailexpress.content.vote.client.SpecialDraftClientCache.isActive()
                || AdvancedCameraDirector.isPresentationActive()
                || (departure.isVisible() && !departure.isReleasing());
    }

    public static void skip() {
        MapRuleIntroHud.clear();
        state = State.COMPLETE;
    }

    public static void clear() {
        MapRuleIntroHud.clear();
        state = State.IDLE;
        departureDeadline = 0L;
        suppressInterruptedFade = false;
        departure.clear();
        RoundTextRenderer.clearWelcome();
        mapId = null;
        eligibleAfter = 0L;
        quietTicks = 0;
    }

    public static boolean isRulesVisible() {
        return state == State.SHOWING_RULES && MapRuleIntroHud.isVisible();
    }

    /**
     * Keeps persistent role/game HUD from competing with the cinematic opening GUI.
     * welcome 角色公布只负责自己那层文字，不再抑制其它 HUD。
     */
    public static boolean shouldSuppressGameplayHud() {
        return state == State.WAITING_FOR_PRESENTATION || state == State.SHOWING_RULES || departure.isVisible();
    }

    /**
     * Vote GUI already covers the world: skip the HUD fade so closing the screen
     * does not start a second blackout.
     */
    public static boolean shouldSuppressWorldFade() {
        if (AdvancedCameraDirector.isPresentationActive())
            return true;
        return suppressInterruptedFade || state == State.WAITING_FOR_GAME
                || isVoteResultScreen(Minecraft.getInstance().screen) || departure.isVisible();
    }

    /**
     * Server CloseUi must not dismiss the vote result; this coordinator closes it
     * after the start fade.
     */
    public static boolean shouldHoldVoteGui() {
        if (AdvancedCameraDirector.isPresentationActive())
            return false;
        if (departureDeadline == 0L)
            return false;
        Screen screen = Minecraft.getInstance().screen;
        return isVoteResultScreen(screen) || screen instanceof MapVoteScreen
                || screen instanceof MapSelectorScreen;
    }

    /**
     * Vote result content can stop drawing once the GUI curtain is already opaque.
     */
    public static boolean shouldCoverVoteGui() {
        return !departure.isReleasing() && departure.opacity() >= 0.55F;
    }

    public static State state() {
        return state;
    }

    private static String currentMapId(Minecraft client) {
        if (client == null || client.level == null)
            return null;
        String current = AreasWorldComponent.KEY.get(client.level).mapName;
        return current == null || current.isBlank() ? null : current;
    }

    /** Only these screens participate in the vote-to-game curtain handoff. */
    public static boolean isVoteResultScreen(net.minecraft.client.gui.screens.Screen screen) {
        return screen instanceof MapVoteResultScreen
                || screen instanceof MapVoteScreen mapVote && mapVote.isShowingResult();
    }
}
