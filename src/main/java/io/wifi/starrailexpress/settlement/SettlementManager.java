package io.wifi.starrailexpress.settlement;

import com.google.gson.Gson;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.replay.*;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.network.traffic.TrafficOptimization;
import io.wifi.starrailexpress.stats.PlayerStats;
import io.wifi.starrailexpress.stats.PlayerStatsManager;
import org.agmas.noellesroles.utils.RoleUtils;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** 结算是停局后的独立会话，不把主对局状态切回 ACTIVE，也不生成真实玩家替身实体。 */
public final class SettlementManager {
    private static final Gson GSON = new Gson();
    private static final Map<UUID, Viewer> VIEWERS = new LinkedHashMap<>();
    private static SettlementStage stage;
    private static SettlementSnapshot snapshot;
    private static List<String> fragments = List.of();
    private static UUID session;
    private static boolean built;
    private static boolean registered;

    private SettlementManager() { }

    public static void register() {
        if (registered) return;
        registered = true;
        ServerPlayNetworking.registerGlobalReceiver(SettlementRequest.ID,
                (packet, context) -> context.server().execute(() -> request(context.player(), packet)));
        ServerTickEvents.END_SERVER_TICK.register(SettlementManager::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            Viewer viewer = VIEWERS.get(handler.player.getUUID());
            if (viewer != null) finish(server, viewer, true);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> stopAll(server));
    }

    /** 必须在胜负统计写完、职业和本局统计清空之前调用。失败则退回原有文字结算。 */
    public static SettlementSnapshot capture(ServerLevel world, SREGameRoundEndComponent result,
                                              SREGameWorldComponent game) {
        if (result.players.isEmpty()
                || result.getWinStatus() == GameUtils.WinStatus.NONE
                || result.getWinStatus() == GameUtils.WinStatus.NO_PLAYER) return null;
        GameReplayManager replay = SRE.REPLAY_MANAGER;
        if (replay == null || replay.currentReplayData == null) return null;
        // 舞台关闭时仍要统计 MVP，因此只有需要演出时才拼事件文本。
        boolean stage = SREConfig.instance().enableSettlementStage;
        Map<UUID, int[]> bonus = new HashMap<>();
        List<SettlementSnapshot.Event> events = new ArrayList<>();
        List<GameReplayData.ReplayEvent> rawEvents = replay.currentReplayData.getTimeline();
        int searchFrom = 0;
        for (ReplayTimelineEvent event : replay.getTimelineEvents(true)) {
            GameReplayData.ReplayEvent raw = null;
            int limit = Math.min(rawEvents.size(), searchFrom + 8);
            int fallbackIndex = -1;
            for (int i = searchFrom; i < limit; i++) {
                GameReplayData.ReplayEvent candidate = rawEvents.get(i);
                if (candidate == null || candidate.timestamp != event.timestamp()) continue;
                if (fallbackIndex < 0) fallbackIndex = i;
                UUID actorId = event.actor() == null ? null : event.actor().uuid();
                if (Objects.equals(candidate.sourcePlayer, actorId)) {
                    raw = candidate;
                    searchFrom = i + 1;
                    break;
                }
            }
            if (raw == null && fallbackIndex >= 0) {
                raw = rawEvents.get(fallbackIndex);
                searchFrom = fallbackIndex + 1;
            }
            if (event.actor() != null) {
                int[] counts = bonus.computeIfAbsent(event.actor().uuid(), ignored -> new int[2]);
                switch (event.type()) {
                    case TASK_COMPLETE -> counts[0]++;
                    case SKILL_RELEASE -> counts[1]++;
                    default -> { }
                }
            }
            if (!stage) continue;
            // hidden 是回放的公开边界，不能在结算时泄漏内部诊断/私密事件。
            if (event.hidden()) continue;
            var actor = event.actor(); var target = event.target();
            // 技能释放的技能名走技能键，不套用死亡原因或物品的解析。
            Component text = SettlementEventText.resolve(event, raw, id ->
                    "SKILL_RELEASE".equals(event.type()) ? GameReplayUtils.getSkillDisplayName(id)
                            : BuiltInRegistries.ITEM.getOptional(id).map(item -> item.getDescription()).orElse(null));
            // 购买记录的数量后缀只用于文本，Event.item 仍保存可解析的纯物品 ID。
            String item = SettlementEventText.item(event, raw);
            events.add(new SettlementSnapshot.Event(Math.max(0,event.relativeTimestamp()), event.type().name(),
                    actor == null ? null : actor.uuid(), target == null ? null : target.uuid(),
                    Component.Serializer.toJson(text, world.registryAccess()),
                    eventRole(raw,actor), changedRole(event,raw,target), item));
        }
        Component winningTitle = resolveWinningTitle(result, replay);
        if (stage) {
            if (events.isEmpty() || !events.getFirst().type().equals("GAME_START"))
                events.addFirst(new SettlementSnapshot.Event(0,"GAME_START",null,null,
                        Component.Serializer.toJson(Component.translatable("sre.replay.event.game_start"),world.registryAccess()),null,null,null));
            if (!events.getLast().type().equals("GAME_END")) {
                long start = ReplayDisplayUtils.findGameStartTime(replay.currentReplayData);
                long elapsed = start <= 0 ? events.getLast().time() : Math.max(0,System.currentTimeMillis()-start);
                events.add(new SettlementSnapshot.Event(elapsed,"GAME_END",null,null,
                        Component.Serializer.toJson(winningTitle,world.registryAccess()),null,null,null));
            }
        }
        List<SettlementSnapshot.Actor> actors = new ArrayList<>();
        for (var entry : result.players) {
            UUID id = entry.player().getId();
            SRERole role = game.getRole(id);
            if (role == null && !replay.currentReplayData.getPlayerRoles().containsKey(id)) continue;
            ServerPlayer online = world.getServer().getPlayerList().getPlayer(id);
            boolean winner = entry.hasWin() || (online != null
                    && game.getGameMode().isPlayerWinning(world, online, role, result, game));
            String roleId = role == null ? replay.currentReplayData.getInitialPlayerRoleId(id) : role.identifier().toString();
            int[] counts = bonus.getOrDefault(id, new int[2]);
            boolean survived = winner && !entry.wasDead();
            // MVP 击杀按真实阵营分类（高价值 / 普通 / 误杀），购物分按消耗的货币折算。
            MvpScoreTracker.Kills kills = MvpScoreTracker.killsOf(id);
            actors.add(new SettlementSnapshot.Actor(id, entry.player().getName(), roleId == null ? "" : roleId,
                    role == null ? 0xFFD4AF37 : role.getColor(), winner, entry.wasDead(),
                    role != null && role.canUseKiller(), kills.elite(), kills.normal(), kills.friendly(),
                    counts[0], counts[1], MvpScoreTracker.purchasePointsOf(id), survived));
        }
        UUID mvp = SettlementSnapshot.selectMvp(actors);
        // 同一份 MVP 判定同时写进统计，避免舞台和战绩对“谁是 MVP”各算一套。
        recordMvp(world, game, actors, mvp);
        if (mvp == null || !stage) return null;
        ServerPlayer mvpPlayer = world.getServer().getPlayerList().getPlayer(mvp);
        // 以服务端持有记录为准；其他获胜者或观众的皮肤不能改变本次 MVP 场景。
        // 本体不解释皮肤 ID：这里只把「MVP 实际装备的那款皮肤」原样写进快照，
        // 具体布景由客户端的 SettlementSkins 注册表按 ID 分发。
        String mvpSkin = resolveMvpSkin(world, mvpPlayer);
        var config = SREConfig.instance();
        return new SettlementSnapshot(world.dimension().location().toString(), config.settlementStageX,
                config.settlementStageY, config.settlementStageZ,
                Component.Serializer.toJson(winningTitle,world.registryAccess()),
                mvp, List.copyOf(actors), List.copyOf(SettlementSnapshot.mvpTimeline(mvp, events)),
                mvpSkin);
    }

    private static Component resolveWinningTitle(SREGameRoundEndComponent result, GameReplayManager replay) {
        // 本局写入的自定义原文最先解析：自定义职业 / 命令方块的「胜利标语」必须优先于任何
        // 按胜负状态拼出来的语言键，否则玩家配置的标语会被默认文案盖掉。
        if (result != null && result.CustomWinnerTitle != null
                && !result.CustomWinnerTitle.getString().isBlank()) {
            return result.CustomWinnerTitle;
        }
        if (replay != null && replay.currentReplayData != null) {
            try {
                if (replay.currentReplayData.winningTitle != null
                        && !replay.currentReplayData.winningTitle.getString().isBlank()
                        && !isMissingWinKey(replay.currentReplayData.winningTitle)) {
                    return replay.currentReplayData.winningTitle;
                }
                String team = replay.currentReplayData.getWinningTeam();
                if (team != null && !team.isBlank()) {
                    Component title = replay.currentReplayData.getWinningTitle();
                    if (title != null && !title.getString().isBlank() && !isMissingWinKey(title)) return title;
                }
            } catch (RuntimeException ignored) { }
        }
        if (result != null) {
            if (result.CustomWinnerID != null && !result.CustomWinnerID.isBlank()) {
                // 自定义胜利 ID 来自职业/模式/脚本（含自定义职业的英文 id），语言表里常常没有条目，
                // 缺键时退回通用文案，不把 announcement.star.win.xxx 这样的键名送进结算演出。
                String key = "announcement.star.win." + result.CustomWinnerID.toLowerCase(Locale.ROOT);
                if (isMissingWinKey(Component.translatable(key))) {
                    return Component.translatable("announcement.star.win.generic", result.getCustomWinners());
                }
                return Component.translatable(key);
            }
            if (result.getWinStatus() != null && result.getWinStatus() != GameUtils.WinStatus.NONE
                    && result.getWinStatus() != GameUtils.WinStatus.NO_PLAYER) {
                return Component.translatable("announcement.star.win." + result.getWinStatus().name().toLowerCase(Locale.ROOT));
            }
        }
        return Component.translatable("settlement.starrailexpress.comic.chapter");
    }

    /**
     * 判断标题是不是「语言表里没有的翻译键」。
     *
     * <p>服务端的 {@code Component#getString()} 在缺键时会原样返回键名，无脑采用就会把
     * {@code announcement.star.win.xxx} 这类键名送进结算演出。这里先用语言表确认键存在；
     * 只有能确认本模组的胜利文案键可用时才做这项判断——专用服务器若没安装合并语言表，
     * 语言表对所有键都回答「没有」，那时宁可维持原样，也不能把正常的状态键误退成通用文案。
     */
    private static boolean isMissingWinKey(Component title) {
        if (title == null) return false;
        if (!(title.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents contents))
            return false;
        try {
            if (!canCheckWinKeys()) return false;
            return !net.minecraft.locale.Language.getInstance().has(contents.getKey());
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 服务端当前语言表是否包含本模组的胜利文案键（供 {@link #isMissingWinKey} 判断可否校验）。 */
    private static boolean canCheckWinKeys() {
        return net.minecraft.locale.Language.getInstance().has("announcement.star.win.passengers");
    }

    /**
     * 取本局 MVP 装备的结算皮肤 ID（{@code SkinTypes.MVP_ANIMATION} 槽位）。
     *
     * <p>只信任服务端记录，不读客户端上报；MVP 不在线或没解锁任何皮肤时返回
     * {@link SettlementSnapshot#DEFAULT_SKIN}，结算照常进行但没有额外布景。
     * <p>本体在这里<b>不做</b>任何具体皮肤判断——返回什么 ID 完全由玩家装备决定。
     */
    private static String resolveMvpSkin(ServerLevel world, ServerPlayer mvpPlayer) {
        if (mvpPlayer == null) return SettlementSnapshot.DEFAULT_SKIN;
        Map<String, Boolean> skins = SREPlayerSkinsComponent.KEY.get(mvpPlayer)
                .getUnlockedSkinsForItemType(io.wifi.starrailexpress.util.ItemSkinManager.SkinTypes.MVP_ANIMATION);
        String equipped = SREPlayerSkinsComponent.KEY.get(mvpPlayer)
                .getEquippedSkin(io.wifi.starrailexpress.util.ItemSkinManager.SkinTypes.MVP_ANIMATION);
        if (equipped != null && !equipped.isBlank() && Boolean.TRUE.equals(skins.get(equipped)))
            return equipped;
        return SettlementSnapshot.DEFAULT_SKIN;
    }

    /**
     * 把本局 MVP 写进玩家统计：玩家总 MVP 次数 +1，其本局职业的 MVP 次数 +1。
     * <p>只写在线条目：统计条目在断线时才落盘，给离线 UUID 建条目会连同这一局一起丢掉。
     * 不计入统计的游戏模式（{@link io.wifi.starrailexpress.api.GameMode#shouldRecordPlayerStats()} 为假）
     * 同样不记 MVP，避免只涨 MVP 不涨场次的畸形数据。</p>
     */
    private static void recordMvp(ServerLevel world, SREGameWorldComponent game,
                                  List<SettlementSnapshot.Actor> actors, UUID mvp) {
        if (mvp == null || !game.getGameMode().shouldRecordPlayerStats()) return;
        ServerPlayer player = world.getServer().getPlayerList().getPlayer(mvp);
        if (player == null) return;
        PlayerStats stats = PlayerStatsManager.get(player);
        stats.incrementTotalMvps();
        SettlementSnapshot.Actor actor = null;
        for (var candidate : actors) {
            if (candidate.id().equals(mvp)) { actor = candidate; break; }
        }
        if (actor == null || actor.role() == null || actor.role().isBlank()) return;
        ResourceLocation roleId = ResourceLocation.tryParse(actor.role());
        if (roleId != null) stats.getOrCreateRoleStats(roleId).incrementMvpsAsRole();
    }

    private static String eventRole(GameReplayData.ReplayEvent raw, ReplayPlayerProfile player) {
        if (player == null) return null;
        if (raw != null && raw.type == GameReplayData.EventType.CHANGE_ROLE && raw.message != null) {
            String[] change = raw.message.split("===",2);
            if (change.length == 2) return change[0];
        }
        if (raw != null && raw.roles != null && raw.roles.containsKey(player.uuid()))
            return raw.roles.get(player.uuid()).toString();
        return player.roleId();
    }

    /** 回放只在技能真正生效后记 SKILL_RELEASE；失败、取消和仅切换模式都不记。 */

    private static String changedRole(ReplayTimelineEvent event, GameReplayData.ReplayEvent raw,
                                      ReplayPlayerProfile target) {
        if (event.type() == ReplayEventTypes.EventType.CHANGE_ROLE) {
            String message = raw == null ? event.data().get("message") : raw.message;
            if (message != null) {
                String[] change = message.split("===",2);
                if (change.length == 2) return change[1];
            }
        }
        return eventRole(raw,target);
    }


    /** 必须在原来的 resetPlayerAfterGame 和 INACTIVE 写回完成后调用。 */
    public static void begin(ServerLevel world, SettlementSnapshot frozen) {
        if (frozen == null) return;
        MinecraftServer server = world.getServer();
        stopAll(server);
        BlockPos origin = BlockPos.containing(frozen.x(), frozen.y(), frozen.z());
        if (origin.getY() < world.getMinBuildHeight() || origin.getY()+15 >= world.getMaxBuildHeight()
                || Math.abs((long)origin.getX()) > 29999000 || Math.abs((long)origin.getZ()) > 29999000
                || !world.getWorldBorder().isWithinBounds(origin.offset(-16,0,-16))
                || !world.getWorldBorder().isWithinBounds(origin.offset(16,0,16))) {
            SRE.LOGGER.error("结算舞台坐标无效或不在世界边界内，取消舞台演出: {}", origin);
            return;
        }
        // 不允许覆盖大厅/实战/地图模板；配置坐标是专用舞台区域，内部会被重建。
        AABB bounds = new AABB(Vec3.atLowerCornerOf(origin.offset(-16,0,-15)),
                Vec3.atLowerCornerOf(origin.offset(17,15,16)));
        var areas = AreasWorldComponent.KEY.get(world);
        if (bounds.intersects(areas.getReadyArea()) || bounds.intersects(areas.getPlayArea())
                || bounds.intersects(areas.getResetPasteArea()) || bounds.intersects(areas.getResetTemplateArea())) {
            SRE.LOGGER.error("结算舞台与大厅/游戏/地图模板重叠，已拒绝写入: {}", origin);
            return;
        }
        String json = GSON.toJson(frozen);
        if (json.length() > 24000*512) {
            SRE.LOGGER.error("结算快照超过12M字符，取消舞台以免截断回放");
            return;
        }
        List<String> parts = new ArrayList<>();
        for (int i=0; i<json.length();) {
            int end = Math.min(json.length(),i+24000);
            // 不在 UTF-16 代理对中间分片，避免含表情的名字/事件经 UTF-8 编码后变成问号。
            if (end < json.length() && Character.isHighSurrogate(json.charAt(end-1))) end--;
            parts.add(json.substring(i,end)); i=end;
        }
        if (parts.size() > 512) return;
        session = UUID.randomUUID(); snapshot = frozen; fragments = List.copyOf(parts);
        // 舞台地形：按快照里的皮肤 ID 查服务端地形注册表；
        // 未注册（或默认皮肤）时传 null，使用本体中性舞台。
        SettlementTerrains.Terrain terrain = SettlementTerrains.byId(frozen.mvpSkin());
        stage = new SettlementStage(world, origin,
                terrain == null ? null : terrain::blockAt); built = false;
        for (var actor : frozen.actors()) {
            ServerPlayer player = server.getPlayerList().getPlayer(actor.id());
            if (player == null || !ServerPlayNetworking.canSend(player,SettlementPayload.ID)) continue;
            Viewer viewer = new Viewer(player);
            VIEWERS.put(player.getUUID(),viewer);
            send(player,SettlementPayload.PREPARE,"");
        }
        syncBoarding(server);
        if (VIEWERS.isEmpty()) releaseStage();
    }

    private static void request(ServerPlayer player, SettlementRequest packet) {
        Viewer viewer = VIEWERS.get(player.getUUID());
        if (viewer == null || session == null || !session.equals(packet.session())) return;
        switch (packet.action()) {
            case SettlementRequest.BLACK -> viewer.state.blackReady();
            case SettlementRequest.READY -> {
                if (viewer.teleported && built && player.serverLevel() == stage.level
                        && player.position().distanceToSqr(seat()) < 9 && viewer.state.ready()) {
                    send(player,SettlementPayload.PLAY,"");
                }
            }
            case SettlementRequest.HOLD -> viewer.state.hold();
            case SettlementRequest.RELEASE -> viewer.state.release();
            case SettlementRequest.FINISHED -> {
                if (viewer.state.mayFinish(snapshot.durationTicks())) finish(player.getServer(),viewer,false);
            }
            default -> { }
        }
    }

    private static void tick(MinecraftServer server) {
        if (stage == null) return;
        if (GameUtils.isStartingGame || SREGameWorldComponent.KEY.get(stage.level).isRunning()
                || MapVotingComponent.KEY.get(stage.level).isVotingActive()) {
            stopAll(server); return;
        }
        try {
            if (!built && VIEWERS.values().stream().anyMatch(v -> v.state.phase() == SettlementState.Phase.LOADING)) {
                if (!stagePinned) stagePinned = stage.pinTick();
                if (stagePinned) built = stage.buildTick();
            }
            for (Viewer viewer : List.copyOf(VIEWERS.values())) {
                ServerPlayer player = server.getPlayerList().getPlayer(viewer.id);
                if (player == null) { finish(server,viewer,true); continue; }
                if (viewer.teleported && player.serverLevel() != stage.level) {
                    finish(server,viewer,false); continue;
                }
                if (viewer.state.tick(snapshot.durationTicks())) { finish(server,viewer,false); continue; }
                if (built && viewer.state.phase() == SettlementState.Phase.LOADING && !viewer.teleported) {
                    // 每名观众每 tick 最多 N 片（N 可配），不能在大局结束时突发数 MB 网络流量。
                    // 结算快照单片约 24000 字符，是全服最大的单点出站流量来源。
                    int perTick = TrafficOptimization.settlementFragmentsPerTick();
                    int end = Math.min(fragments.size(),viewer.fragment+perTick);
                    int sending = end - viewer.fragment;
                    for (; viewer.fragment<end; viewer.fragment++) ServerPlayNetworking.send(player,
                            new SettlementPayload(session,SettlementPayload.SNAPSHOT,viewer.fragment,
                                    fragments.size(),fragments.get(viewer.fragment)));
                    if (sending > 0 && TrafficOptimization.isMeteringActive()) {
                        TrafficOptimization.meter().record((long) sending * SETTLEMENT_FRAGMENT_ESTIMATED_BYTES,
                                sending);
                    }
                    if (viewer.fragment < fragments.size()) continue;
                    player.removeVehicle(); player.setCamera(player);
                    player.setGameMode(GameType.SPECTATOR);
                    Vec3 seat = seat();
                    player.teleportTo(stage.level,seat.x,seat.y,seat.z,0,0);
                    player.setDeltaMovement(Vec3.ZERO);
                    viewer.teleported = true;
                    send(player,SettlementPayload.TELEPORTED,"");
                }
                if (viewer.teleported) {
                    player.setDeltaMovement(Vec3.ZERO); player.fallDistance = 0;
                    if (player.position().distanceToSqr(seat()) > 1)
                        player.teleportTo(stage.level,seat().x,seat().y,seat().z,0,0);
                }
            }
        } catch (RuntimeException exception) {
            SRE.LOGGER.error("结算舞台会话失败，恢复全部观众",exception);
            stopAll(server);
        }
    }

    /** 单片结算快照的估算字节数（实际是 24000 字符的 JSON 文本）。 */
    private static final int SETTLEMENT_FRAGMENT_ESTIMATED_BYTES = 24_000;

    private static boolean stagePinned;    private static Vec3 seat() { return new Vec3(snapshot.x()+0.5,snapshot.y()+1,snapshot.z()-10.5); }
    private static void send(ServerPlayer player,int action,String data) {
        if (ServerPlayNetworking.canSend(player,SettlementPayload.ID))
            ServerPlayNetworking.send(player,new SettlementPayload(session,action,0,0,data));
    }

    /** 开局、地图投票、模式投票均同步调用，先恢复真人，再扫描登车名单。 */
    public static void stopAll(MinecraftServer server) {
        for (Viewer viewer : List.copyOf(VIEWERS.values())) finish(server,viewer,false);
        releaseStage();
    }
    public static boolean hasViewers() { return !VIEWERS.isEmpty(); }


    private static void finish(MinecraftServer server, Viewer viewer, boolean disconnected) {
        if (VIEWERS.remove(viewer.id) == null) return;
        viewer.state.close();
        ServerPlayer player = server.getPlayerList().getPlayer(viewer.id);
        if (player != null) {
            // 游戏结束演出（破镜重圆/命令方块终局等）施加的禁移动、玩家隔离等效果，
            // 即使演出还在保持淡出，也不能跟着玩家回到大厅继续控制他。
            RoleUtils.removeAllEffects(player);
            ServerLevel back = server.getLevel(viewer.returnDimension);
            if (back == null) back = server.overworld();
            Vec3 target = boardingReturn(back,viewer.position);
            player.setGameMode(viewer.mode);
            player.setCamera(player);
            player.teleportTo(back,target.x,target.y,target.z,viewer.yaw,viewer.pitch);
            player.setDeltaMovement(Vec3.ZERO); player.fallDistance = 0;
            if (!disconnected) send(player,SettlementPayload.STOP,"");
        }
        syncBoarding(server);
        if (VIEWERS.isEmpty()) releaseStage();
    }

    /** 返回原大厅落点；若原点不在登车区，则在准备区内寻找有地板且容得下玩家的位置。 */
    private static Vec3 boardingReturn(ServerLevel world,Vec3 fallback) {
        AABB area = AreasWorldComponent.KEY.get(world).getReadyArea();
        if (area.contains(fallback)) return fallback;
        Vec3 center = area.getCenter();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y=(int)Math.min(area.maxY-1,world.getMaxBuildHeight()-2); y>=Math.max(area.minY,world.getMinBuildHeight()+1)
                && y>=area.maxY-32; y--) {
            for (int x=-8;x<=8;x++) for (int z=-8;z<=8;z++) {
                pos.set((int)Math.floor(center.x)+x,y,(int)Math.floor(center.z)+z);
                Vec3 feet = new Vec3(pos.getX()+0.5,y,pos.getZ()+0.5);
                if (area.contains(feet) && world.getBlockState(pos.below()).isCollisionShapeFullBlock(world,pos.below())
                        && world.noCollision(new AABB(feet.x-0.3,y,feet.z-0.3,feet.x+0.3,y+1.8,feet.z+0.3))) return feet;
            }
        }
        return fallback;
    }

    private static void syncBoarding(MinecraftServer server) {
        if (server == null) return;
        for (ServerLevel world : server.getAllLevels())
            ParticipationComponent.KEY.get(world).setSettlementViewers(Set.copyOf(VIEWERS.keySet()));
    }
    private static void releaseStage() {
        if (stage != null) stage.close();
        stage = null; snapshot = null; fragments = List.of(); session = null; built = false; stagePinned = false;
    }

    private static final class Viewer {
        final UUID id;
        final SettlementState state = new SettlementState();
        final ResourceKey<Level> returnDimension;
        final Vec3 position;
        final float yaw,pitch;
        final GameType mode;
        boolean teleported;
        int fragment;
        Viewer(ServerPlayer player) {
            id=player.getUUID(); returnDimension=player.level().dimension(); position=player.position();
            yaw=player.getYRot(); pitch=player.getXRot(); mode=player.gameMode.getGameModeForPlayer();
        }
    }
}
