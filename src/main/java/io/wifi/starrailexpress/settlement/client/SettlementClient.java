package io.wifi.starrailexpress.settlement.client;
import io.wifi.utils.SreI18n;

import com.google.gson.Gson;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.MapVotingComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.settlement.SettlementPayload;
import io.wifi.starrailexpress.settlement.SettlementRequest;
import io.wifi.starrailexpress.settlement.SettlementSnapshot;
import io.wifi.starrailexpress.settlement.SettlementChoreography;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** 舞台客户端唯一入口。所有状态只在客户端线程变更；语音线程只读取 active。 */
public final class SettlementClient {
    private enum Phase { OFF, LOADING, READY, PLAYING, FINISHING, DONE }
    /** DONE 冻结最后一个演出帧（最后一个黑帧），等下一局开始或超时兜底再整场清理。 */
    private static final int DONE_LIMIT = 200;
    /**
     * 收到 STOP 后解除原版 HUD 隐藏所需的 tick：镜头此时已交回玩家，
     * 原版 HUD 必须重新出现（只保留本叠层的黑场），否则结算结束后会一直黑屏。
     */
    private static final int DONE_RELEASE_GUI = 2;
    /**
     * 收到 FINISHED、等 STOP 时还允许把演出帧画完的 tick 数。
     *
     * <p>服务端在收到 FINISHED 的同一 tick 内就会恢复并回 STOP（约 1 帧），
     * 所以这里只给一帧缓冲；超过就交给 {@link #vacate()}，不再让观众盯着旧舞台。
     */
    private static final int FINISH_GRACE = 1;
    /** 离场后等待原版重建区块的上限；超时只解除叠层，不再强行压黑。 */
    private static final int VACATE_LIMIT = 400;
    /** 离场后光照更新跑满这么多渲染帧仍未稳定就照常点亮，避免强卡或光影把画面卡死。 */
    private static final int VACATE_SETTLE_FRAMES = 3;
    private static final Gson GSON = new Gson();
    private static volatile boolean active;
    /**
     * 演出是否仍在接管画面与玩家。
     *
     * <p>与 {@link #active}（会话是否还没清理）分开：收到 STOP 后 active 还要再保持 {@link #DONE_LIMIT}
     * 兜底，但那时镜头已经交还、服务端也已经放行玩家，继续拿 active 锁输入、藏 HUD，
     * 就会让玩家在原地站十秒、屏幕十秒没有任何界面。语音线程也要读这个标记，故为 volatile。
     */
    private static volatile boolean performing;
    private static Phase phase = Phase.OFF;
    private static UUID session;
    private static SettlementSnapshot snapshot;
    private static String[] fragments;
    private static int received, stable, age, playTick, holdTicks, eventIndex = -1, finishTicks, finishedAge;
    private static boolean teleported, holding, parsing, seenIdle;
    private static String dimension;
    private static Entity oldCamera;
    private static CameraType oldCameraType;
    private static boolean oldHideGui;
    private static Vec3 oldPosition, smoothPosition;
    private static float oldYaw, oldPitch, smoothYaw, smoothPitch;
    private static long lastCameraFrame;
    private static Component title = Component.empty(), eventText = Component.empty();
    private static final Set<UUID> retired = new HashSet<>();
    static final List<ActorState> actors = new ArrayList<>();
    static final Map<UUID, ActorState> byId = new LinkedHashMap<>();
    private static SettlementPhysics physics = new SettlementPhysics();
    private static List<SettlementPresentation.Cue> cues = List.of();
    private static SettlementComic.ComicFeature comicFeature = new SettlementComic.ComicFeature(
            SettlementComic.Template.EXPRESS_CHRONICLE, -1, null, List.of(), 0);
    private static SettlementComic.PortraitStyle mvpPortraitStyle = SettlementComic.PortraitStyle.HEROIC;
    private static net.minecraft.world.item.ItemStack mvpShowcaseItem = net.minecraft.world.item.ItemStack.EMPTY;
    private static int corpseSoundCount;
    private static SettlementPresentation.Bounds castBounds;
    private static Vec3 smoothLook;
    /** 演出机位；帧间平滑要留下上一帧的数值，否则松开镜头时会跳回上一帧位置。 */
    private static Vec3 lastCameraPosition;
    private static double smoothFov = 46, smoothRoll;
    private static int layoutWidth, layoutHeight, layoutEvent = -2;
    private static boolean layoutHero;
    private static SettlementPresentation.Layout cachedLayout;
    private static List<net.minecraft.util.FormattedCharSequence> captionLines = List.of();
    private static boolean registered;
    /**
     * 已上报 FINISHED、正在等 STOP：服务端要先送回大厅再发 STOP，这段时间必须继续压黑。
     * 旧版在这里冻结成 DONE 并立刻交还画面，镜头还停在舞台座位上方，露出的就是黑箱内部
     * ——地平线还在、地形全黑。
     */
    private static boolean leaving, hideSampleValid, localPreview;
    /** {@link #vacate()} 之后为真：演出不再接管世界，画面由原版世界逐帧重建。 */
    private static boolean vacated;
    /** 离场后区块是否已重建、光照是否已稳定；确认前保持压黑，不显示半成品世界。 */
    private static boolean worldReady;
    private static int vacateTicks, settleFrames;
    private static double vacateX, vacateY, vacateZ;

    private SettlementClient() { }
    public static boolean isActive() { return active; }
    /**
     * 演出是否仍在接管画面与玩家（LOADING/READY/PLAYING/FINISHING）。
     *
     * <p>只有这段时间才应该锁住移动输入、隐藏 HUD、遮住真实世界。收到 STOP（自然结束或长按跳过）
     * 后立刻为假：服务端此时已经把玩家送回大厅并撤销旁观者，输入、HUD 与真实世界当帧交还原版。
     */
    public static boolean isPerforming() { return performing; }
    public static boolean isPlaying() { return phase == Phase.PLAYING; }
    /** 演出窗口（开场、回放、闭幕与合页淡出）都已结束，只剩等待下一局或超时清理。 */
    public static boolean isFinished() { return phase == Phase.DONE; }
    /** 已上报 FINISHED、还在补画收尾帧（等服务端 STOP）；舞台与叠层在这段时间继续渲染。 */
    public static boolean isFinishing() { return phase == Phase.FINISHING; }
    /**
     * 需要整屏压黑的阶段：加载/待命、以及已上报 FINISHED 仍在等 STOP 的那一帧。
     *
     * <p>等 STOP 时服务端还要把玩家送回大厅，镜头仍在舞台座位上；如果这时放开压黑，
     * 观众会看到黑箱内部——地平线还在、地形全黑。真正结束后的 DONE 不再压黑。
     */
    public static boolean isBlack() { return active && (phase == Phase.LOADING || phase == Phase.READY || leaving); }
    /** 已把镜头与画面交还现场，正在等原版重建区块。此阶段只画黑场，不再画舞台。 */
    public static boolean isVacated() { return active && vacated; }
    /** 离场后真实世界是否已经可以见人（区块重建完成 + 光照稳定）。 */
    public static boolean isWorldReady() { return worldReady; }
    public static SettlementSnapshot snapshot() { return snapshot; }
    public static int tick() { return playTick; }
    public static int eventIndex() { return eventIndex; }
    public static int holdTicks() { return holdTicks; }
    public static Component title() { return title; }
    public static Component eventText() { return eventText; }
    static SettlementComic.ComicFeature comicFeature() { return comicFeature; }
    static SettlementComic.PortraitStyle mvpPortraitStyle() { return mvpPortraitStyle; }
    static net.minecraft.world.item.ItemStack mvpShowcaseItem() { return mvpShowcaseItem; }

    static double climaxStrength(float partial) {
        if (snapshot == null) return 0;
        return SettlementComic.climaxStrength(clock(partial), snapshot.durationTicks(), snapshot.eventTicks(),
                snapshot.events().size(), comicFeature.climaxEventIndex());
    }

    static SettlementComic.Template activeTemplate(float partial) {
        if (snapshot == null) return SettlementComic.Template.EXPRESS_CHRONICLE;
        if (climaxStrength(partial) > 0.05) return comicFeature.primary();
        if (eventIndex >= 0 && eventIndex < snapshot.events().size()) {
            var ev = snapshot.events().get(eventIndex);
            var mvp = byId.get(snapshot.mvp());
            return SettlementComic.matchTemplate(ev, mvp != null && mvp.fact.killer(),
                    mvpShowcaseItem.isEmpty() ? null : net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(mvpShowcaseItem.getItem()).toString());
        }
        return comicFeature.primary();
    }

    static int activeAccentRgb(float partial) {
        return activeTemplate(partial).accentRgb;
    }

    public static void register() {
        if (registered) return;
        registered = true;
        ClientPlayNetworking.registerGlobalReceiver(SettlementPayload.ID,
                (payload, context) -> context.client().execute(() -> receive(payload)));
        ClientTickEvents.END_CLIENT_TICK.register(SettlementClient::clientTick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            clear(); retired.clear();
        });
        WorldRenderEvents.AFTER_ENTITIES.register(SettlementStageRenderer::render);
        SettlementPostEffect.register();
        SettlementHeroRenderer.register();
    }

    private static void receive(SettlementPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (payload.action() == SettlementPayload.PREPARE) {
            if (retired.contains(payload.session()) || Objects.equals(session, payload.session())) return;
            clear();
            session = payload.session();
            oldCamera = mc.getCameraEntity();
            oldCameraType = mc.options.getCameraType(); oldHideGui = mc.options.hideGui;
            Camera camera = mc.gameRenderer.getMainCamera();
            oldPosition = camera.getPosition(); oldYaw = camera.getYRot(); oldPitch = camera.getXRot();
            dimension = mc.level == null ? null : mc.level.dimension().location().toString();
            seenIdle = mc.level != null && !SREGameWorldComponent.KEY.get(mc.level).isRunning();
            phase = Phase.LOADING; active = true; performing = true;
            mc.options.hideGui = true;
            mc.getSoundManager().stop();
            // PREPARE 只确认黑屏，绝不能把上一场的 FINISHED 带进新会话。
            send(SettlementRequest.BLACK);
            return;
        }
        if (!active || !Objects.equals(session, payload.session())) return;
        switch (payload.action()) {
            case SettlementPayload.SNAPSHOT -> fragment(payload);
            case SettlementPayload.TELEPORTED -> teleported = true;
            case SettlementPayload.PLAY -> {
                if (phase != Phase.READY || snapshot == null) return;
                if (title.getString().isBlank()) title = parse(snapshot.titleJson());
                if (title.getString().isBlank()) title = Component.translatable("settlement.starrailexpress.comic.chapter");
                phase = Phase.PLAYING; playTick = 0; eventIndex = -1;
                lastCameraFrame = 0;
                SettlementAudio.cue("INTRO");
                // 演出一开始就放本局胜利/失败对应的结算音乐，PREPARE 已把上一份现场音停掉。
                SettlementAudio.playSettlementMusic(localWin());
            }
            case SettlementPayload.STOP -> {
                // 服务端已把玩家送回落点并撤销相机绑定，STOP 就是交接完成的信号：
                // 先停掉收尾补画，再交回镜头。不能在这里继续冻结演出帧——此时镜头已被原版
                // 重新接管，「演出画面」已经不在了，剩下的只有真实的（尚未重建的）世界。
                finish();
                if (mc.level != null && !SREGameWorldComponent.KEY.get(mc.level).isRunning()
                        && !MapVotingComponent.KEY.get(mc.level).isVotingActive())
                    io.wifi.starrailexpress.client.gui.RoundTextRenderer.resumeAfterSettlement();
            }
            default -> { }
        }
    }

    private static void fragment(SettlementPayload payload) {
        if (phase != Phase.LOADING || parsing || snapshot != null) return;
        if (payload.total() < 1 || payload.total() > 512 || payload.index() < 0
                || payload.index() >= payload.total() || payload.data().length() > 24000) { clear(); return; }
        if (fragments == null) fragments = new String[payload.total()];
        if (fragments.length != payload.total()) { clear(); return; }
        if (fragments[payload.index()] != null) {
            if (!fragments[payload.index()].equals(payload.data())) clear();
            return;
        }
        fragments[payload.index()] = payload.data(); received++;
        if (received != fragments.length) return;
        String[] complete = fragments; fragments = null; parsing = true;
        UUID expectedSession = session;
        // 最大约 12 MB 的 JSON 在后台拼接和解析，tick 不做等待或一次性大解析。
        CompletableFuture.supplyAsync(() -> decode(complete), Util.backgroundExecutor())
                .whenComplete((decoded, error) -> Minecraft.getInstance().execute(() -> {
            if (!active || !Objects.equals(session, expectedSession)) return;
            parsing = false;
            if (error != null || decoded == null) {
                SRE.LOGGER.warn("Rejected settlement snapshot", error); clear(); return;
            }
            snapshot = decoded.snapshot();
            title = parse(snapshot.titleJson());
            arrange(snapshot);
            for (var actor : actors) actor.initialRole = decoded.initialRoles().getOrDefault(actor.fact.id(), actor.role);
        }));
    }

    private record Decoded(SettlementSnapshot snapshot, Map<UUID, String> initialRoles) { }

    private static Decoded decode(String[] complete) {
        SettlementSnapshot value = GSON.fromJson(String.join("", complete), SettlementSnapshot.class);
        if (!valid(value)) return null;
        Map<UUID, String> initial = new LinkedHashMap<>();
        for (var event : value.events()) {
            if (event.source() != null && event.sourceRole() != null && !event.sourceRole().isBlank())
                initial.putIfAbsent(event.source(), event.sourceRole());
            if (event.target() != null && event.targetRole() != null && !event.targetRole().isBlank())
                initial.putIfAbsent(event.target(), event.targetRole());
        }
        return new Decoded(value, initial);
    }

    private static boolean valid(SettlementSnapshot value) {
        if (value == null || value.dimension() == null || value.actors() == null || value.events() == null
                || !Double.isFinite(value.x()) || !Double.isFinite(value.y()) || !Double.isFinite(value.z())
                || value.events().size() > 100000 || value.actors().size() > 512) return false;
        Set<UUID> ids = new HashSet<>();
        for (var actor : value.actors()) if (actor == null || actor.id() == null || actor.name() == null
                || actor.role() == null || !ids.add(actor.id())) return false;
        for (var event : value.events()) if (event == null || event.type() == null) return false;
        return true;
    }

    private static void arrange(SettlementSnapshot value) {
        // 存活者居中、死亡者分列两侧，MVP 永远正中。
        List<SettlementSnapshot.Actor> winners = SettlementChoreography.winnerOrder(
                value.actors().stream().filter(SettlementSnapshot.Actor::winner).toList(), value.mvp());
        int winner = 0, loser = 0;
        int losers = value.actors().size() - winners.size();
        physics = new SettlementPhysics(losers, SettlementChoreography.REAR_FLOOR);
        for (var actor : winners) {
            var slot = SettlementChoreography.winner(winner, winners.size());
            addActor(actor, slot.x(), slot.y(), slot.z(), winner++);
        }
        castBounds = null;
        for (var actor : actors) castBounds = castBounds == null ? bounds(actor) : castBounds.union(bounds(actor));
        cues = SettlementPresentation.cues(value);
        ActorState mvpActor = byId.get(value.mvp());
        String mvpHeldId = mvpActor != null && !mvpActor.heldItem.isEmpty()
                ? net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(mvpActor.heldItem.getItem()).toString()
                : null;
        comicFeature = SettlementComic.selectFeature(value, mvpHeldId);
        mvpShowcaseItem = resolveShowcaseItem(mvpActor, comicFeature);
        String styleItemId = !mvpShowcaseItem.isEmpty()
                ? net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(mvpShowcaseItem.getItem()).toString()
                : mvpHeldId;
        mvpPortraitStyle = SettlementComic.classifyPortrait(styleItemId,
                mvpActor != null && mvpActor.fact.killer(), false);
        corpseSoundCount = 0;
        for (var actor : value.actors()) if (!actor.winner()) {
            var slot = SettlementChoreography.drop(loser, losers);
            addActor(actor, slot.x(), 0, slot.z(), loser++);
        }
    }

    private static void addActor(SettlementSnapshot.Actor actor, double x, double y, double z, int order) {
        ActorState state = new ActorState(actor, x, y, z, order);
        actors.add(state); byId.put(actor.id(), state); physics.bodies.add(state.body);
    }

    private static void clientTick(Minecraft mc) {
        if (!active) return;
        age++;
        if (mc.level == null || mc.player == null) { if (age > 100) clear(); return; }
        String currentDimension = mc.level.dimension().location().toString();
        // 本功能只在原维度远处演出；任何维度切换（含重生）均撤销本地独占状态。
        if (dimension != null && !dimension.equals(currentDimension)) { clear(); return; }
        boolean running = SREGameWorldComponent.KEY.get(mc.level).isRunning();
        if (!running) seenIdle = true;
        if (!localPreview && ((seenIdle && running) || MapVotingComponent.KEY.get(mc.level).isVotingActive()
                || age > (snapshot == null ? 1200 : snapshot.durationTicks() + 1200))) {
            clear(); return;
        }
        if (phase == Phase.DONE) {
            // 服务端已回 STOP：不再推进时钟，也不再切回黑屏；原版 HUD 必须重新交还。
            finishedAge++;
            tickVacate(mc);
            if (finishedAge == DONE_RELEASE_GUI) mc.options.hideGui = oldHideGui;
            if (finishedAge > DONE_LIMIT) clear();
            return;
        }
        mc.options.hideGui = true;
        if (mc.getCameraEntity() != mc.player) mc.setCameraEntity(mc.player);
        if (phase == Phase.LOADING && snapshot != null && teleported) {
            if (stageReady(mc)) stable++; else stable = 0;
            if (stable >= 8) { phase = Phase.READY; send(SettlementRequest.READY); }
        }
        if (phase == Phase.FINISHING) {
            // 已上报 FINISHED，等服务端 STOP：这段窗口里服务端还要把玩家送回大厅。
            // 角色/物理继续停摆，但必须保持压黑，绝不能把镜头下那块尚未重建的现场露出来。
            finishTicks++;
            leaving = true;
            if (finishTicks > FINISH_GRACE) vacate(mc);
            return;
        }
        if (phase != Phase.PLAYING) return;
        advance(true);
    }

    /** 演出时钟只在这里推进：play 为真时正常播放，收尾补画只结算身体/物理/黑场，不重放音效与事件。 */
    private static void advance(boolean play) {
        SettlementSnapshot snapshot = SettlementClient.snapshot;
        if (snapshot == null) return;
        playTick++;
        // 皮肤专属音效：本体只问「这个 tick 有没有专属音效」，
        // 具体播放什么由已注册的皮肤实现决定；收尾补画不重放。
        SettlementSkin skin = play ? SettlementSkins.byId(snapshot.mvpSkin()) : null;
        if (skin != null && playTick >= SettlementPresentation.POSTER_TICKS) {
            try {
                skin.cueSound(playTick-SettlementPresentation.POSTER_TICKS);
            } catch (RuntimeException error) {
                SRE.LOGGER.warn("结算皮肤音效回调失败: {}", snapshot.mvpSkin(), error);
            }
        }
        int losers = physics.bodies.size() - (int)actors.stream().filter(a -> a.fact.winner()).count();
        for (ActorState actor : actors) {
            if (!actor.fact.winner() && playTick-SettlementPresentation.POSTER_TICKS >= SettlementChoreography.dropTick(actor.order, losers) && !actor.body.active) {
                var drop = SettlementChoreography.drop(actor.order, losers);
                actor.body.release(drop.x(), drop.y(), drop.z());
                if (play && corpseSoundCount < 4) {
                    corpseSoundCount++;
                    SettlementAudio.corpseLandCue(playTick);
                }
            }
            // 只有获胜阵营里已死亡的人变黑；落败者保持原色，存活者不变黑。
            boolean black = SettlementChoreography.silhouette(actor.fact.winner(), actor.fact.dead());
            actor.blackness += ((black ? 1 : 0) - actor.blackness) * .12f;
        }
        physics.tick();
        if (play) {
            if (playTick < SettlementPresentation.POSTER_TICKS) {
                SettlementAudio.posterCue(playTick, mvpPortraitStyle);
            } else {
                SettlementAudio.stageBeat(playTick);
            }
            if (snapshot.durationTicks() - 116 >= SettlementSnapshot.INTRO_TICKS
                    && playTick == snapshot.durationTicks() - 116
                    && (snapshot.eventTicks() < 22 || comicFeature.climaxEventIndex() < 0)
                    && !snapshot.events().isEmpty()) {
                SettlementAudio.climaxFreezeCue();
            }
            if (playTick == SettlementSnapshot.INTRO_TICKS) {
                for (ActorState actor : actors) actor.dead = actor.fact.dead();
                for (ActorState actor : actors) actor.role = actor.initialRole;
            }
            int next = (playTick - SettlementSnapshot.INTRO_TICKS) / snapshot.eventTicks();
            if (playTick >= SettlementSnapshot.INTRO_TICKS && next >= 0 && next < snapshot.events().size()
                    && next != eventIndex) {
                eventIndex = next; showEvent(snapshot.events().get(next));
            }
            if (playTick == snapshot.durationTicks() - 80) {
                for (ActorState actor : actors) { actor.dead = actor.fact.dead(); actor.role = actor.fact.role(); }
            }
        }
        // 演出窗口结束后不再轮询按键：避免收尾等待期里重复上报 HOLD/RELEASE。
        if (phase != Phase.PLAYING) return;
        var mc = Minecraft.getInstance();
        boolean down = playTick >= SettlementSnapshot.SKIP_AFTER_TICKS && mc.isWindowActive()
                && (GLFW.glfwGetKey(mc.getWindow().getWindow(), GLFW.GLFW_KEY_ENTER) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(mc.getWindow().getWindow(), GLFW.GLFW_KEY_KP_ENTER) == GLFW.GLFW_PRESS);
        if (down) {
            if (!holding || holdTicks % 5 == 0) send(SettlementRequest.HOLD);
            holdTicks++; holding = true;
        } else {
            if (holding) send(SettlementRequest.RELEASE);
            holdTicks = 0; holding = false;
        }
        if (localPreview && ((holding && holdTicks >= SettlementSnapshot.HOLD_TICKS) || playTick >= snapshot.durationTicks())) {
            clear();
            return;
        }
        if (playTick >= snapshot.durationTicks()) {
            if (holding) send(SettlementRequest.RELEASE);
            holding = false; holdTicks = 0;
            send(SettlementRequest.FINISHED); phase = Phase.FINISHING; finishTicks = 0;
        }
    }

    private static boolean stageReady(Minecraft mc) {
        if (!snapshot.dimension().equals(mc.level.dimension().location().toString())) return false;
        if (mc.player.distanceToSqr(snapshot.x() + .5, snapshot.y() + 1, snapshot.z() - 10.5) >= 9) return false;
        int minX = Mth.floor(snapshot.x() - 16) >> 4, maxX = Mth.floor(snapshot.x() + 16) >> 4;
        int minZ = Mth.floor(snapshot.z() - 16) >> 4, maxZ = Mth.floor(snapshot.z() + 16) >> 4;
        for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++)
            if (mc.level.getChunkSource().getChunk(x, z,
                    net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false) == null) return false;
        return true;
    }

    /** 本地玩家本局胜负：优先用舞台快照里的本人条目，未参与的旁观者回落到回合结束组件。 */
    private static boolean localWin() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return false;
        ActorState self = byId.get(mc.player.getUUID());
        if (self != null) return self.fact.winner();
        if (mc.level == null) return false;
        try {
            return io.wifi.starrailexpress.cca.SREGameRoundEndComponent.KEY.get(mc.level).didWin(mc.player.getUUID());
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    /** 获胜阵营里已死亡的角色才标 X；落败者在尸堆里不标。 */
    static boolean isDeathMarked(ActorState actor) {
        return actor != null && actor.fact.winner() && actor.fact.dead();
    }

    private static void showEvent(SettlementSnapshot.Event event) {
        Component parsed = parse(event.textJson());
        if (parsed.getString().isBlank()) {
            parsed = io.wifi.starrailexpress.settlement.SettlementEventText.clientFallback(event,
                    id -> {
                        var actor = byId.get(id);
                        return actor == null ? null : Component.literal(actor.fact.name());
                    },
                    id -> net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(id)
                            .map(net.minecraft.world.item.Item::getDescription).orElse(null));
        }
        eventText = SettlementCaption.readable(parsed);
        ActorState source = byId.get(event.source()), target = byId.get(event.target());
        if (source != null) { source.actionAt = playTick; source.actionEvent = event; }
        if (target != null) { target.actionAt = playTick; target.actionEvent = event; }
        // 回放只驱动动作/职业，不改写舞台已冻结的死亡事实；尸堆始终保留在后台。
        // 两个字段分别属于 source/target 的事件时职业，不将 targetRole 误当作 source 的新职业。
        if (source != null && event.sourceRole() != null && !event.sourceRole().isBlank()) source.role = event.sourceRole();
        if (target != null && event.targetRole() != null && !event.targetRole().isBlank()) target.role = event.targetRole();
        ActorState mvp = snapshot == null ? null : byId.get(snapshot.mvp());
        String heldId = mvpShowcaseItem.isEmpty() ? null
                : net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(mvpShowcaseItem.getItem()).toString();
        SettlementComic.Template tpl = SettlementComic.matchTemplate(event, mvp != null && mvp.fact.killer(), heldId);
        boolean isClimax = eventIndex == comicFeature.climaxEventIndex();
        SettlementAudio.comicCue(tpl, event.type(), isClimax, playTick);
    }

    public static Component parse(String json) {
        if (json == null || json.isEmpty()) return Component.empty();
        try {
            var level = Minecraft.getInstance().level;
            var access = level != null ? level.registryAccess() : net.minecraft.core.RegistryAccess.EMPTY;
            Component component = Component.Serializer.fromJson(json, access);
            return component == null ? Component.empty() : component;
        } catch (RuntimeException ignored) {
            return Component.translatable("settlement.starrailexpress.unreadable");
        }
    }

    private static void send(int action) {
        if (localPreview) return;
        if (session != null && ClientPlayNetworking.canSend(SettlementRequest.ID))
            ClientPlayNetworking.send(new SettlementRequest(session, action));
    }

    /**
     * 演出结束：冻结在最后一个演出帧，不再推进时钟，也不再回到黑屏遮罩。
     * <p>服务端 STOP 之后玩家位置/镜头是由服务端 teleport 恢复的，客户端本地并不立刻知道，
     * 此时若直接拆掉叠层会把原舞台和头顶机位闪出来；保持压黑画面直到下一局开始（clear）、
     * 新会话（PREPARE）或 {@link #DONE_LIMIT} 兜底。
     */
    private static void finish() {
        if (phase == Phase.DONE) return;
        phase = Phase.DONE; finishedAge = 0;
        // 演出到此为止：镜头已交还、服务端已放行玩家，输入/HUD/真实世界当帧就交还原版。
        performing = false;
        io.wifi.utils.client.betterrender.OptimizedTextRenderer.INSTANCE.markTickDirty();
        // STOP 已到：压黑交还给「世界重建」那一层判断，而不是继续冻结演出帧。
        leaving = false;
        settleCamera();
        if (!vacated) vacate(Minecraft.getInstance());
    }

    /**
     * 区域是否已有可渲染的区块：全部到 FULL，并且都已经推进到渲染器里。
     *
     * <p>{@code LevelRenderer} 在摄像机所在区块之外找不到已推进区块时会跳过整个世界绘制，
     * 只剩天空与虚空；提前脱离镜头必须等这个判定为真。
     */
    public static boolean regionRenderable(Level level, int minX, int minZ, int maxX, int maxZ) {
        if (level == null) return false;
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                if (level.getChunkSource().getChunk(x, z,
                        net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false) == null) return false;
                if (!level.getChunkSource().hasChunk(x, z)) return false;
            }
        }
        return true;
    }

    /**
     * 无论从哪个分支收束，镜头都交回玩家自己。
     * <p>回到会话开始前的实体会把玩家拉回舞台后方（服务端已把玩家送回大厅），
     * 所以这里只移除客户端设置的自定义相机实体，位置与朝向继续用客户端始终保留的
     * {@link Minecraft#getCameraEntity()} 自身坐标。
     */
    private static void settleCamera() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (mc.getCameraEntity() != mc.player) mc.setCameraEntity(mc.player);
    }
    /**
     * 等 STOP 超时后的兜底离场：停止接管镜头与画面，交给原版逐帧重建。
     *
     * <p>这里不再写任何舞台机位、也不再画舞台；镜头交回玩家后由原版按玩家（或旁观者）
     * 的真实位置重建视角。重建期间 {@link #isBlack()} 仍为真，配合
     * {@link #isWorldReady()} 等区块与光照就绪，避免把半成品世界当成演出画面放出来。
     */
    private static void vacate(Minecraft mc) {
        if (vacated) return;
        vacated = true; worldReady = false;
        vacateTicks = 0; settleFrames = 0;
        // 释放相机实体并记录本帧位置：之后只等区块重建，不再移动玩家。
        settleCamera();
        if (mc.player != null) {
            vacateX = mc.player.getX(); vacateY = mc.player.getY(); vacateZ = mc.player.getZ();
        } else if (mc.level != null) {
            Vec3 fallback = mc.gameRenderer.getMainCamera().getPosition();
            vacateX = fallback.x; vacateY = fallback.y; vacateZ = fallback.z;
        }
    }

    /**
     * 离场后是否已经有可以见人的真实世界。
     *
     * <p>服务端舞台建在远处独立的强载区块里，停局时这些票据会被撤销；镜头交还现场的瞬间，
     * 客人脚下的客户端区块可能已经卸载或还没编译完，直接放开就会看到「地平线 + 没有地形」。
     * 所以这里等脚下区块回到 {@code FULL}、光照更新跑空、并且渲染管线实际重建过若干帧，
     * 才开始显示世界；超过 {@link #VACATE_LIMIT} 则放弃等待，避免强卡或特定光影把画面卡死。
     */
    private static void tickVacate(Minecraft mc) {
        if (worldReady) return;
        vacateTicks++;
        if (vacateTicks > VACATE_LIMIT) { worldReady = true; return; }
        if (mc.level == null || mc.player == null) { worldReady = true; return; }
        // 服务端把观众传送回大厅后，玩家已经可以自由走动：这里只判断「位置没有跳到别处」
        // （传送确实生效），容差必须给得足够大，否则玩家顺手走开几十格就会被当成传送没生效，
        // 一直压黑到 VACATE_LIMIT 兜底。
        boolean near = Math.abs(mc.player.getX() - vacateX) < 256
                && Math.abs(mc.player.getY() - vacateY) < 32
                && Math.abs(mc.player.getZ() - vacateZ) < 256;
        int fx = Mth.floor(mc.player.getX()) >> 4, fz = Mth.floor(mc.player.getZ()) >> 4;
        boolean loaded = regionRenderable(mc.level, fx - 1, fz - 1, fx + 1, fz + 1);
        boolean lit = mc.level.getChunkSource().getLightEngine().runLightUpdates() == 0;
        if (near && loaded && lit && ++settleFrames >= VACATE_SETTLE_FRAMES) worldReady = true;
    }

    public static void clear() {
        if (session != null) {
            if (holding) send(SettlementRequest.RELEASE);
            if (retired.size() > 32) retired.clear();
            retired.add(session);
        }
        Minecraft mc = Minecraft.getInstance();
        if (active) {
            mc.getSoundManager().stop();
            mc.options.hideGui = oldHideGui;
            if (oldCameraType != null) mc.options.setCameraType(oldCameraType);
            settleCamera();
            // 会话结束把相机交还原版（位置由原版按视角实体重建），不再把旧的舞台落点写回去。
            surrenderCamera(mc.gameRenderer.getMainCamera());
        }
        phase = Phase.OFF; active = false; performing = false; session = null; snapshot = null;
        fragments = null; received = stable = age = playTick = holdTicks = 0;
        finishTicks = finishedAge = 0;
        teleported = holding = parsing = false; eventIndex = -1;
        leaving = vacated = worldReady = hideSampleValid = localPreview = false;
        vacateTicks = settleFrames = 0;
        oldCamera = null; oldPosition = smoothPosition = null; oldCameraType = null;
        title = eventText = Component.empty(); actors.clear(); byId.clear();
        physics = new SettlementPhysics(); lastCameraFrame = 0;
        castBounds = null; cues = List.of(); smoothLook = null; smoothFov = 46; smoothRoll = 0;
        comicFeature = new SettlementComic.ComicFeature(SettlementComic.Template.EXPRESS_CHRONICLE, -1, null, List.of(), 0);
        mvpPortraitStyle = SettlementComic.PortraitStyle.HEROIC;
        mvpShowcaseItem = net.minecraft.world.item.ItemStack.EMPTY;
        corpseSoundCount = 0;
        cachedLayout = null; captionLines = List.of(); layoutEvent = -2;
        io.wifi.utils.client.betterrender.OptimizedTextRenderer.INSTANCE.markTickDirty();
        SettlementStageRenderer.clearLabels();
        SettlementOverlay.clear();
        SettlementHeroRenderer.close();
        SettlementAudio.clear(); SettlementPostEffect.close();
        // 皮肤布景由各自实现自行清理；本体不持有具体皮肤的静态状态。
    }

    /**
     * 叠层与世界的分镜时钟。partial 不做超出下一 tick 的外推：帧间插值最多 +1，
     * 越过海报/回放的时间点在下一 tick 才切换，避免极端低帧率下 hero() 瞬间复位。
     */
    static double clock(float partial) {
        return playTick + Mth.clamp(partial, 0, 1);
    }
    /** 叠层与世界共用同一个分镜帧。 */
    static SettlementPresentation.Frame presentation(float partial) {
        return SettlementPresentation.frame(snapshot, cues, clock(partial));
    }
    /** 同一份正文换行结果同时决定字幕高度和镜头安全区，只在文本/窗口变化时重排。 */
    static SettlementPresentation.Layout layout(float partial) {
        var mc = Minecraft.getInstance(); var window = mc.getWindow();
        int w = window.getGuiScaledWidth(), h = window.getGuiScaledHeight();
        boolean hero = clock(partial) < SettlementPresentation.POSTER_TICKS;
        if (cachedLayout == null || layoutWidth != w || layoutHeight != h || layoutEvent != eventIndex || layoutHero != hero) {
            var probe = SettlementPresentation.layout(w,h,hero,eventIndex >= 0,1);
            captionLines = mc.font.split(eventText, Math.max(1,(int)((probe.caption().w()-24*probe.ui())/probe.ui())));
            cachedLayout = SettlementPresentation.layout(w,h,hero,eventIndex >= 0,captionLines.size());
            layoutWidth=w; layoutHeight=h; layoutEvent=eventIndex; layoutHero=hero;
        }
        return cachedLayout;
    }

    static List<net.minecraft.util.FormattedCharSequence> captionLines() { return captionLines; }

    private static SettlementPresentation.Bounds bounds(ActorState actor) {
        // 包含举臂、正常手持道具与皇冠的完整范围，不只拟合身体宽度。
        return new SettlementPresentation.Bounds(actor.x-.82,0,actor.z-.65,actor.x+.82,2.5,actor.z+.65);
    }

    private static SettlementPresentation.Bounds bounds(ActorState actor, double time) {
        return actor.fact.winner() ? SettlementPresentation.winnerBounds(actor.x,actor.z,actor.order,time) : bounds(actor);
    }

    public static double cameraFov(float partialTick) { return smoothFov; }
    public static float cameraRoll(float partialTick) { return (float)smoothRoll; }

    /** 本地预览重构后的午夜列车聚光灯结算舞台（纯客户端演出，无服务端网络请求）。 */
    public static void startLocalPreview(boolean asKillerMvp) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        clear();
        UUID selfId = mc.player.getUUID();
        String selfName = mc.player.getGameProfile().getName();
        String mvpRole = asKillerMvp ? "wathe:killer" : "wathe:vigilante";
        String mateRole = asKillerMvp ? "wathe:killer" : "wathe:civilian";
        int mvpColor = asKillerMvp ? 0xD9384E : 0x56A8E8;
        UUID mate1 = UUID.nameUUIDFromBytes("sre_preview_mate_1".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        UUID mate2 = UUID.nameUUIDFromBytes("sre_preview_mate_2".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        UUID loser1 = UUID.nameUUIDFromBytes("sre_preview_loser_1".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        UUID loser2 = UUID.nameUUIDFromBytes("sre_preview_loser_2".getBytes(java.nio.charset.StandardCharsets.UTF_8));

        List<SettlementSnapshot.Actor> previewActors = List.of(
                new SettlementSnapshot.Actor(selfId, selfName, mvpRole, mvpColor, true, false, asKillerMvp,
                        asKillerMvp ? 4 : 1, asKillerMvp ? 0 : 2, 0, asKillerMvp ? 0 : 3, 4, 2, true),
                new SettlementSnapshot.Actor(mate1, "Harpy_A", mateRole, mvpColor, true, false, asKillerMvp,
                        asKillerMvp ? 2 : 1, 0, 0, 2, 2, 1, true),
                new SettlementSnapshot.Actor(mate2, "Express_B", mateRole, mvpColor, true, true, asKillerMvp,
                        1, 0, 0, 1, 0, 0, false),
                new SettlementSnapshot.Actor(loser1, "Passenger_C", "wathe:civilian", 0x62C370, false, true, false,
                        0, 0, 0, 2, 0, 0, false),
                new SettlementSnapshot.Actor(loser2, "Passenger_D", "wathe:civilian", 0x62C370, false, true, false,
                        0, 0, 0, 1, 0, 0, false)
        );
        List<SettlementSnapshot.Event> previewEvents = asKillerMvp ? List.of(
                new SettlementSnapshot.Event(12000L, "STORE_BUY", selfId, null, Component.Serializer.toJson(Component.literal(SreI18n.tr("sre.auto.15203afdf883")), mc.level.registryAccess()), mvpRole, null, "wathe:knife"),
                new SettlementSnapshot.Event(34000L, "BLACKOUT_START", mate1, null, Component.Serializer.toJson(Component.literal(SreI18n.tr("sre.auto.9b1a90aab44d")), mc.level.registryAccess()), mateRole, null, null),
                new SettlementSnapshot.Event(58000L, "GRENADE_THROWN", selfId, loser2, Component.Serializer.toJson(Component.literal(SreI18n.tr("sre.auto.6fa6e687e569")), mc.level.registryAccess()), mvpRole, "wathe:civilian", "wathe:grenade"),
                new SettlementSnapshot.Event(86000L, "PLAYER_KILL", selfId, loser1, Component.Serializer.toJson(Component.literal(SreI18n.tr("sre.auto.f523de32c383")), mc.level.registryAccess()), mvpRole, "wathe:civilian", "noellesroles:katana")
        ) : List.of(
                new SettlementSnapshot.Event(12000L, "TASK_COMPLETE", mate1, null, Component.Serializer.toJson(Component.literal(SreI18n.tr("sre.auto.071f7ef16b72")), mc.level.registryAccess()), mateRole, null, null),
                new SettlementSnapshot.Event(36000L, "DOOR_PRY", selfId, null, Component.Serializer.toJson(Component.literal(SreI18n.tr("sre.auto.1c28d9e51aa9")), mc.level.registryAccess()), mvpRole, null, "wathe:crowbar"),
                new SettlementSnapshot.Event(62000L, "BOMB_DEFUSE", selfId, null, Component.Serializer.toJson(Component.literal(SreI18n.tr("sre.auto.df48f22c1c99")), mc.level.registryAccess()), mvpRole, null, null),
                new SettlementSnapshot.Event(88000L, "PLAYER_KILL", selfId, loser1, Component.Serializer.toJson(Component.literal(SreI18n.tr("sre.auto.6195487888f1")), mc.level.registryAccess()), mvpRole, "wathe:killer", "wathe:revolver")
        );
        String winTitle = asKillerMvp ? SreI18n.tr("sre.auto.8b506d4c6306") : SreI18n.tr("sre.auto.0fe8c1c7d601");
        double stageY = Math.max(mc.player.getY() + 96.0, mc.level.getMaxBuildHeight() - 32.0);
        SettlementSnapshot previewSnapshot = new SettlementSnapshot(
                mc.level.dimension().location().toString(),
                mc.player.getX(), stageY, mc.player.getZ(),
                Component.Serializer.toJson(Component.literal(winTitle), mc.level.registryAccess()),
                selfId, previewActors, previewEvents, SettlementSnapshot.DEFAULT_SKIN);

        session = UUID.randomUUID();
        oldCamera = mc.getCameraEntity();
        oldCameraType = mc.options.getCameraType();
        oldHideGui = mc.options.hideGui;
        Camera camera = mc.gameRenderer.getMainCamera();
        oldPosition = camera.getPosition();
        oldYaw = camera.getYRot();
        oldPitch = camera.getXRot();
        dimension = mc.level.dimension().location().toString();
        localPreview = true;
        active = true;
        performing = true;
        snapshot = previewSnapshot;
        title = Component.literal(winTitle);
        arrange(previewSnapshot);
        for (var actor : actors) actor.initialRole = actor.role;
        phase = Phase.PLAYING;
        playTick = 0;
        eventIndex = -1;
        lastCameraFrame = 0;
        mc.options.hideGui = true;
        mc.getSoundManager().stop();
        SettlementAudio.cue("INTRO");
        SettlementAudio.playSettlementMusic(true);
    }

    /** 只说明当前机位是否由结算接管；交还窗口（FINISHING/DONE）一律为假。 */
    public static boolean ownsCamera() {
        return active && phase != Phase.FINISHING && phase != Phase.DONE;
    }

    public static void applyCamera(Camera camera, float partialTick) {
        settleCamera();
        if (!active) return;
        // FINISHING/DONE 已交还镜头：不要再写舞台机位，让原版算出的结果留在相机上。
        if (phase == Phase.FINISHING || phase == Phase.DONE) { if (camera instanceof SettlementCameraAccess c) c.markSettled(); return; }
        if (snapshot == null) {
            if (oldPosition != null) { camera.setPosition(oldPosition); camera.setRotation(oldYaw, oldPitch); }
            return;
        }
        // 演出一开始就接管机位：LOADING/READY 阶段用舞台中心，不能等到 PLAYING 才生效，
        // 否则这几帧会按玩家脚下的原始坐标取景，看起来像世界丢失。
        if (phase != Phase.PLAYING) {
            Vec3 focus = new Vec3(snapshot.x() + .5, snapshot.y() + 1.75, snapshot.z() + .5);
            camera.setPosition(focus);
            camera.setRotation(0, 2);
            lastCameraPosition = focus;
            return;
        }
        float partial = partialTick;
        var frame = presentation(partial);
        var all = castBounds == null ? new SettlementPresentation.Bounds(-1,0,-1,1,2.5,1) : castBounds;
        if(frame.time()<SettlementPresentation.ENTRANCE_END) {
            SettlementPresentation.Bounds entering = null;
            for (var actor : actors) if (actor.fact.winner()) {
                var animated = bounds(actor, frame.time());
                entering = entering == null ? animated : entering.union(animated);
            }
            if (entering != null) all = entering;
        }
        if (SettlementPresentation.stageTime(frame.time()) >= 150 && actors.size() > actors.stream().filter(a -> a.fact.winner()).count())
            all = all.union(new SettlementPresentation.Bounds(-1.4,0,4.2,1.4,2.05,6.6));
        ActorState primary = byId.get(frame.primary()), secondary = byId.get(frame.secondary());
        var subject = primary == null ? all : bounds(primary,frame.time());
        if (secondary != null) subject = subject.union(bounds(secondary,frame.time()));
        var shot = SettlementPresentation.camera(all.blend(subject,frame.detail()),layout(partial),frame);
        double lift = 0;
        SettlementSkin skin = SettlementSkins.byId(snapshot.mvpSkin());
        if (skin != null) {
            try { lift = skin.cameraLift(SettlementPresentation.stageTime(frame.time())); }
            catch (RuntimeException error) { SRE.LOGGER.warn("结算皮肤镜头回调失败: {}",snapshot.mvpSkin(),error); }
        }
        Vec3 origin = new Vec3(snapshot.x()+.5,snapshot.y()+1+lift,snapshot.z()+.5);
        double jolt=frame.impact()*Math.sin(frame.time()*2.4)*.028;
        Vec3 desired = origin.add(shot.eye().x+jolt,shot.eye().y+jolt*.35,shot.eye().z);
        Vec3 look = origin.add(shot.look().x,shot.look().y,shot.look().z);
        long now = System.nanoTime();
        boolean first = lastCameraFrame == 0;
        double dt = first ? 1 : Math.min(.1,(now-lastCameraFrame)/1e9);
        lastCameraFrame=now;
        double damping=frame.time()<SettlementPresentation.ENTRANCE_END+8?14:9;
        double alpha=first?1:1-Math.exp(-dt*damping);
        // 演出刚开始时从上一帧留下的机位（LOADING 用的是舞台中心）平滑推进，
        // 不从玩家脚下旧坐标插值，避免开场那几帧镜头飞过一段空世界。
        Vec3 from = smoothPosition != null ? smoothPosition : lastCameraPosition;
        smoothPosition = from == null ? desired : from.lerp(desired,alpha);
        lastCameraPosition = smoothPosition;
        smoothLook = smoothLook == null ? look : smoothLook.lerp(look,alpha);
        smoothFov += (shot.fov()-smoothFov)*alpha;
        smoothRoll += (shot.roll()-smoothRoll)*alpha;
        Vec3 delta=smoothLook.subtract(smoothPosition);
        smoothYaw=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
        smoothPitch=(float)-Math.toDegrees(Math.atan2(delta.y,Math.hypot(delta.x,delta.z)));
        camera.setPosition(smoothPosition); camera.setRotation(smoothYaw,smoothPitch);
    }

    /** 同帧重申最终姿态，不再次积分平滑时钟。 */
    public static void reassertCamera(Camera camera) {
        settleCamera();
        // 与 applyCamera 同步：收尾/结束阶段不再接管机位，原版按玩家坐标重建视角。
        if (!active) return;
        if (phase == Phase.FINISHING || phase == Phase.DONE) { if (camera instanceof SettlementCameraAccess c) c.markSettled(); return; }
        if (smoothPosition == null) {
            if (oldPosition != null) { camera.setPosition(oldPosition); camera.setRotation(oldYaw, oldPitch); }
            return;
        }
        if (phase != Phase.PLAYING) return;
        camera.setPosition(smoothPosition); camera.setRotation(smoothYaw, smoothPitch);
    }

    /**
     * 把相机交还原版：只补齐 {@link Camera#setup} 本该填好的「看向谁、在哪个世界」。
     *
     * <p>旧实现在 FINISHING/DONE 里直接 return，mixin 仍然取消原版 setup，
     * Camera 既可能没有 level 也可能停在旧的舞台机位上——画面只剩天空 + 虚空，
     * 要等服务端传送或别处重建相机才恢复。这里写入视角实体就收手，
     * 之后每一帧都由原版按玩家（或旁观实体）的真实位置与区块重建视角。
     */
    private static void surrenderCamera(Camera camera) {
        Minecraft mc = Minecraft.getInstance();
        Entity view = mc.getCameraEntity();
        if (view == null) view = mc.player;
        if (view == null || mc.level == null) return;
        if (camera instanceof SettlementCameraAccess access) access.surrenderTo(mc.level, view);
    }

    static double smooth(double value) {
        double t = Math.max(0, Math.min(1, value)); return t * t * (3 - 2 * t);
    }

    private static net.minecraft.world.item.ItemStack resolveShowcaseItem(ActorState mvpActor,
                                                                          SettlementComic.ComicFeature feature) {
        if (feature != null && feature.climaxEvent() != null) {
            String itemStr = feature.climaxEvent().item();
            if (itemStr != null && !itemStr.isBlank()) {
                var id = net.minecraft.resources.ResourceLocation.tryParse(itemStr);
                var item = id == null ? null : net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(id).orElse(null);
                if (item != null && item != net.minecraft.world.item.Items.AIR) {
                    return new net.minecraft.world.item.ItemStack(item);
                }
            }
        }
        return mvpActor == null ? net.minecraft.world.item.ItemStack.EMPTY : mvpActor.heldItem;
    }

    /** 只生成展示用副本，不购买、不发物品，也不修改职业的初始物品模板。 */
    private static net.minecraft.world.item.ItemStack chooseHeldItem(SettlementSnapshot.Actor actor) {
        var id = net.minecraft.resources.ResourceLocation.tryParse(actor.role());
        var role = id == null ? null : io.wifi.starrailexpress.api.TMMRoles.ROLES.get(id);
        List<net.minecraft.world.item.ItemStack> candidates = new ArrayList<>();
        if (role != null) {
            for (var stack : role.getDefaultItems()) {
                if (!stack.isEmpty()) candidates.add(stack);
            }
        }
        if (candidates.isEmpty()) {
            var entries = role == null ? List.<io.wifi.starrailexpress.util.ShopEntry>of()
                    : io.wifi.starrailexpress.game.ShopContent.getShopEntries(role);
            for (var entry : entries) {
                if (!entry.stack().isEmpty()) candidates.add(entry.stack());
            }
            if (candidates.isEmpty()) {
                for (var entry : io.wifi.starrailexpress.game.ShopContent.getDefaultKnifeEntries()) {
                    if (!entry.stack().isEmpty()) candidates.add(entry.stack());
                }
            }
        }
        if (candidates.isEmpty()) return net.minecraft.world.item.ItemStack.EMPTY;
        var stack = candidates.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(candidates.size())).copy();
        stack.setCount(1);
        return stack;
    }

    static final class ActorState {
        final SettlementSnapshot.Actor fact;
        final double x, y, z;
        final int order;
        final SettlementPhysics.Body body;
        final net.minecraft.world.item.ItemStack heldItem;
        String role;
        String initialRole;
        boolean dead;
        float blackness;
        int actionAt = -1000;
        SettlementSnapshot.Event actionEvent;
        ActorState(SettlementSnapshot.Actor fact, double x, double y, double z, int order) {
            this.fact = fact; this.x = x; this.y = y; this.z = z; this.order = order;
            initialRole = role = fact.role(); dead = fact.dead();
            body = new SettlementPhysics.Body(x, 1, z, order);
            heldItem = chooseHeldItem(fact);
        }
    }
}
