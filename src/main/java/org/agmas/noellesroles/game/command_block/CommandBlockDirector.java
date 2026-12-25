package org.agmas.noellesroles.game.command_block;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import java.util.HashMap;
import java.util.Map;

import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.SREDisableManager;
import org.agmas.harpymodloader.commands.RoleCountManager;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.events.GameInitializeEvent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.innocence.DisabledPatientRoleData;
import org.agmas.noellesroles.game.command_block.DreadlordRole;
import org.agmas.noellesroles.utils.RoleUtils;
import org.agmas.noellesroles.utils.MoneyUtils;
import org.agmas.noellesroles.game.modifier.NRModifiers;
import org.agmas.noellesroles.packet.CommandBlockProgressS2CPacket;
import org.agmas.noellesroles.packet.CommandBlockImpactS2CPacket;
import org.agmas.harpymodloader.modded_murder.PlayerRoleWeightManager;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import net.exmo.sre.subtitle.SubtitleS2CPayload;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SRERoleDataPlayerComponent;
import org.agmas.noellesroles.api.time.TimeRewind;
import org.agmas.noellesroles.api.time.TimeRewindAreaSnapshot;
import org.agmas.noellesroles.api.time.TimeRewindOptions;
import org.agmas.noellesroles.api.time.TimeRewindSnapshot;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.component.DeathPenaltyComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import io.wifi.starrailexpress.event.AllowPlayerDeath;
import io.wifi.starrailexpress.event.AllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnGameTrueStarted;
import io.wifi.starrailexpress.event.OnGameStarted;
import io.wifi.starrailexpress.game.modes.funny.SRERoleRotationGameMode;
import io.wifi.starrailexpress.game.modes.funny.SRERoleRotationSingleSelectGameMode;
import io.wifi.starrailexpress.game.modes.funny.draft.AbstractInteractiveDraftGameMode;
import io.wifi.starrailexpress.game.modes.funny.SREVolunteerOpenSelectGameMode;
import io.wifi.starrailexpress.event.OnKillPlayerTriggered;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.SRENetworkMessageUtils;
import io.wifi.starrailexpress.util.Scheduler;
import io.wifi.starrailexpress.util.TrueFalseResult;
import io.wifi.utils.RandomSelector;
import io.wifi.starrailexpress.network.PacketTracker;
import net.exmo.sre.camera.AdvancedCameraNode;
import net.exmo.sre.camera.AdvancedCameraPayload;
import net.exmo.sre.camera.AdvancedCameraSequence;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.exmo.sre.camera.AdvancedCameraCommand;
import org.agmas.noellesroles.content.entity.CommandBlockMarkerEntity;
import org.agmas.noellesroles.init.ModEntities;
import io.wifi.starrailexpress.game.RoundOverrides;

/**
 * 命令方块不是玩家职业。它占满杀手名额，把平民标成异常，再按分钟改写成池内杀手。
 */
public final class CommandBlockDirector {
    private static final int CONVERT_INTERVAL = 60 * 20;
    private static final int EVENT_INTERVAL = 120 * 20;
    private static final int COIN_REWARD = 25;
    /** 「杀手阵营」在 PlayerRoleWeightManager 里的扮演类型编号（见 getRoleType 的 4 号分支）。 */
    private static final int KILLER_ROLE_TYPE = 4;
    /** 邪恶方（杀手阵营 / 异常 / 带异常修饰符的玩家）全灭后，多久复活一名。 */
    private static final int REVIVE_DELAY = 60 * 20;
    private static boolean registered;
    private static boolean occupySlots;
    private static boolean suppressOfficialRoll;
    private static Session session;
    /**
     * 亡命徒时刻开始时记录的破坏进度（半点）。null 表示当前没有待还原的快照。
     *
     * <p>亡命徒时刻回溯玩家与区域，但本类的静态会话不在回溯范围内；期间因死亡/裂缝
     * 新增的破坏进度必须单独记下来，在回溯结束时还原，否则回溯只复原玩家而
     * 留下多扣的血量。</p>
     */
    private static Integer looseEndDestructionHalves;

    private CommandBlockDirector() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        HimRole.registerSkill();
        SteveRole.registerSkill();
        Error404Role.registerSkill();
        Entity303Role.registerSkill();
        EntityNullRole.registerSkill();
        FarlandsRole.registerSkill();
        WhiteEyesRole.registerSkill();
        StringerRole.registerSkill();
        FogGuestRole.registerSkill();
        PaperDollRole.registerSkill();
        MustardRole.registerEvents();
        PendulumRole.registerSkill();
        CandleShadeRole.registerSkill();
        DreadlordRole.registerSkill();
        CommandBlockCracks.registerAim();
        CommandBlockFinaleManager.register();
        GameInitializeEvent.EVENT.register(CommandBlockDirector::prepare);
        OnGameTrueStarted.EVENT.register(CommandBlockDirector::onTrueStart);
        OnGameStarted.EVENT.register(CommandBlockDirector::onGameStarted);
        OnGameEnd.EVENT.register((level, game) -> clear(level));
        ServerTickEvents.END_WORLD_TICK.register(CommandBlockDirector::tick);
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register(
                (handler, server) -> Error404Role.disconnected(handler.player));
        net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) ->
                Error404Role.isHighDimension(player) ? InteractionResult.FAIL : InteractionResult.PASS);
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, world, hand, hit) ->
                Error404Role.isHighDimension(player) ? InteractionResult.FAIL : InteractionResult.PASS);
        net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.register((player, world, hand) -> {
            ItemStack stack = player.getItemInHand(hand);
            if (Error404Role.isHighDimension(player) && !stack.is(ModItems.ERROR_TERMINAL)
                    && !stack.is(ModItems.ERROR_DETONATOR) && !stack.is(ModItems.ERROR_ACCELERATOR)) {
                return net.minecraft.world.InteractionResultHolder.fail(stack);
            }
            return net.minecraft.world.InteractionResultHolder.pass(stack);
        });
        AllowPlayerDeath.EVENT.register((player, reason) -> CommandBlockCombat.allowScriptDeath(player, null, reason,
                GameUtils.isForcedDeathInProgress()));
        AllowPlayerDeathWithKiller.EVENT.register((player, killer, reason) -> CommandBlockCombat.allowScriptDeath(player,
                killer, reason, GameUtils.isForcedDeathInProgress()));
        OnKillPlayerTriggered.EVENT.register((victim, spawnBody, killer, reason, force) -> {
            // 此时已解析真实杀手，且尚未触发击杀奖励；保存全部原参数，超时只结算一次。
            if (SREGameWorldComponent.KEY.get(victim.level()).isRole(victim, ModRoles.ENTITY_NULL)
                    && CommandBlockCombat.allowScriptDeath(victim, killer, reason, force)
                    && EntityNullRole.deferDeath(victim, spawnBody, killer, reason, force)) {
                return TrueFalseResult.FALSE;
            }
            if (!force && SREGameWorldComponent.KEY.get(victim.level()).isRole(victim, ModRoles.PAPER_DOLL)
                    && CommandBlockCombat.allowScriptDeath(victim, killer, reason, false)
                    && PaperDollRole.deferDeath(victim, spawnBody, killer, reason, force)) {
                return TrueFalseResult.FALSE;
            }
            if (killer instanceof ServerPlayer attacker && victim instanceof ServerPlayer dead
                    && CommandBlockRules.isPoolRole(SREGameWorldComponent.KEY.get(attacker.level()).getRole(attacker))) {
                CommandBlockCombat.onKillerDeath(attacker, dead);
            }
            return TrueFalseResult.PASS;
        });
        // 破坏进度只在真正死亡时结算：OnKillPlayerTriggered 早于护盾、闪避、石头人无敌的否决，
        // 被挡下的命中也会走到那里，所以改听死亡通知。只认命令方块杀手（异常改写池）的死亡，
        // 改写池杀手、以及带异常修饰符的玩家真正死亡时结算破坏进度（后者只有半值）。
        OnPlayerDeathWithKiller.EVENT.register((victim, killer, reason) -> {
            if (!(victim instanceof ServerPlayer dead) || session == null) {
                return;
            }
            SRERole role = SREGameWorldComponent.KEY.get(dead.level()).getRole(dead);
            if (CommandBlockRules.isPoolRole(role)) {
                // 改写池杀手真正死亡：一次满值破坏。
                addDestruction(dead.serverLevel());
                return;
            }
            // 带异常修饰符的玩家死亡只计正常杀手死亡的一半，并可能触发邪恶方全灭复活。
            if (WorldModifierComponent.getInstance(dead).isModifier(dead, NRModifiers.ABNORMAL)) {
                addMarkedDestruction(dead.serverLevel());
            }
        });
        // 尸体已实际生成后再清除：不会把护盾、免死等被否决的命中算成抹除。
        io.wifi.starrailexpress.event.OnPlayerDeathWithBody.EVENT.register((victim, killer, reason, body) -> {
            if (killer != null && killer != victim && body != null
                    && SREGameWorldComponent.KEY.get(killer.level()).isRole(killer, ModRoles.ENTITY_NULL)) {
                body.discard();
            }
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register(CommandBlockCombat::allowDamage);
        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (player instanceof ServerPlayer serverPlayer && Error404Role.tryControl(serverPlayer, entity)) {
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });
    }

    public static int chance() {
        if (suppressOfficialRoll) {
            return 0;
        }
        return Math.max(0, NoellesRolesConfig.instance().commandBlockEnableChance);
    }

    public static boolean occupiesKillerSlots() {
        return occupySlots;
    }

    public static boolean isActive(ServerLevel level) {
        return session != null && session.active && session.levelKey.equals(level.dimension().location());
    }

    /** 是否处于「邪恶方全灭后等着被复活」的状态（傀儡不参与复活，见 {@link #isRevivable}）。 */
    public static boolean awaitingRevival(ServerPlayer player, SRERole role) {
        return holdsTheRound(player.serverLevel()) && session.reviveAt > 0 && isRevivable(player, role);
    }

    /**
     * 该玩家是否能被「邪恶方全灭复活」挑中：邪恶方（杀手 / 异常 / 带异常修饰符）的死者。
     *
     * <p>傀儡不算：它只是芥末的造物，芥末死亡时会一起倒下，单独复活会变成没有主人的傀儡。</p>
     */
    private static boolean isRevivable(ServerPlayer player, SRERole role) {
        return role != null && role != ModRoles.MUSTARD_PUPPET
                && (role.isKiller() || role == ModRoles.ABNORMAL
                        || session.abnormals.contains(player.getUUID()));
    }

    public static boolean holdsTheRound(ServerLevel level) {
        return occupySlots && session != null && !session.ended
                && session.levelKey.equals(level.dimension().location());
    }

    public static GameUtils.WinStatus filterEnd(ServerLevel level, GameUtils.WinStatus proposed,
            GameUtils.WinStatus result) {
        if (!holdsTheRound(level)) {
            return result;
        }
        GameUtils.WinStatus effective = result == null || result == GameUtils.WinStatus.NOT_MODIFY ? proposed : result;
        // 场上没有平民（好人死绝）：与普通对局一致放行杀手胜利，正常走结算。
        // 特殊中立职业的锁局已经在事件链里把 result 改成非 KILLERS（如 NONE），
        // 到这里 effective 自然不是 KILLERS，锁局不受影响。
        if (effective == GameUtils.WinStatus.KILLERS) {
            return result;
        }
        // 杀手全灭但破坏进度未满：继续对局，乘客胜利只认破坏配额。
        if (effective == GameUtils.WinStatus.PASSENGERS) {
            return GameUtils.WinStatus.NONE;
        }
        // 平滑回溯会临时把玩家切成旁观者，不能把这段保护期算作全员离场。
        if (effective == GameUtils.WinStatus.NO_PLAYER
                && level.players().stream().anyMatch(TimeRewind::isSmoothRewinding)) {
            return GameUtils.WinStatus.NONE;
        }
        return result;
    }

    public static boolean forceNextRound(ServerLevel level) {
        if (level != null && SREGameWorldComponent.KEY.get(level).isRunning()
                && !supports(SREGameWorldComponent.KEY.get(level).getGameMode())) {
            return false;
        }
        return ModRoles.COMMAND_BLOCK.forceEventEnableNextRound();
    }

    public static void onEventRollResult(ServerLevel level, boolean enabled) {
        suppressOfficialRoll = false;
        if (!supports(SREGameWorldComponent.KEY.get(level).getGameMode())) {
            if (ModRoles.COMMAND_BLOCK.wasEventForceEnabled()) {
                ModRoles.COMMAND_BLOCK.forceEventEnableNextRound();
            }
            occupySlots = false;
            session = null;
            return;
        }
        if (session != null && session.levelKey.equals(level.dimension().location())) {
            if (!session.active) {
                start(level);
            }
            return;
        }
        if (enabled) {
            start(level);
        }
    }

    public static void onEventRoundEnd(ServerLevel level) {
        clear(level);
    }

    public static void scheduleKill(ServerPlayer victim, ServerPlayer killer, ResourceLocation reason, int delay) {
        if (session == null || victim == null || killer == null) {
            return;
        }
        // 挂在会话计时上：会议(时间冻结)期间一并停表，解冻后再继续倒数。
        session.pendingKills.add(new PendingKill(victim.getUUID(), killer.getUUID(), reason,
                session.tick + delay));
    }

    private static void onTrueStart(ServerLevel level) {
        if (session != null && !session.active && session.levelKey.equals(level.dimension().location())) {
            start(level);
        }
        remindMarkedAbnormals(level);
    }

    /**
     * 安全时间结束后的提醒：异常修饰符在开局（{@link #markAbnormals}）就已经发到手，
     * 这里只负责把「你现在带上了它」再敲一次给本人看，不补发、不移除。
     */
    private static void remindMarkedAbnormals(ServerLevel level) {
        if (session == null || session.ended || !session.levelKey.equals(level.dimension().location())) {
            return;
        }
        for (ServerPlayer player : level.players()) {
            if (GameUtils.isPlayerAliveAndSurvival(player)
                    && WorldModifierComponent.getInstance(player).isModifier(player, NRModifiers.ABNORMAL)) {
                PacketTracker.sendToClient(player, new SubtitleS2CPayload(
                        Component.translatable("message.noellesroles.command_block.abnormal_marked"),
                        Component.translatable("message.noellesroles.command_block.abnormal_marked.sub"),
                        100, 0xFFC08BFF, false, SubtitleS2CPayload.POS_TOP, false));
            }
        }
    }

    private static void prepare(ServerLevel level, SREGameWorldComponent game, List<ServerPlayer> players) {
        discardMarkers(level);
        occupySlots = false;
        suppressOfficialRoll = false;
        session = null;
        CommandBlockCombat.clear();
        HimCombat.clearAndNotify(level);
        Error404Role.clear(level);
        if (!supports(game.getGameMode()) || SREDisableManager.isRoleDisabled(ModRoles.COMMAND_BLOCK)
                || Noellesroles.isRoleDisabled(ModRoles.COMMAND_BLOCK)) {
            suppressOfficialRoll = true;
            return;
        }
        int original = RoleCountManager.getKillerCount(players.size());
        boolean forced = ModRoles.COMMAND_BLOCK.isEventForcePending();
        boolean rolled = forced || RandomSelector.tryChance(chance(), 10000);
        if (!rolled) {
            suppressOfficialRoll = true;
            return;
        }
        occupySlots = true;
        session = new Session(level.dimension().location(), Math.max(1, original));
        if (!forced) {
            ModRoles.COMMAND_BLOCK.forceEventEnableNextRound();
        }
        Harpymodloader.FORCED_MODDED_ROLE.entrySet().removeIf(entry -> CommandBlockRules.isExcluded(entry.getValue()));
        // 地图 forcedRoles / enabledRoles 里的杀手职业（含绑定杀手的随从）同样不得入场
        dropExcludedMapForcedRoles();
    }

    /**
     * 命令方块事件占满杀手位时，把地图 {@code forcedRoles} / {@code enabledRoles} 里的杀手职业
     * （含绑定在杀手职业上的随从）从地图强制集合里剔除，并清掉它们本局的刷新名额。
     *
     * <p>与上面「作废管理员 {@code /forceRole} 的杀手职业」对称：事件局不该再被地图
     * 强行塞进来一个杀手。地图强制设置在同一个初始化事件里由 {@code InitModRolesMax}
     * 先登记，所以这里能直接摘掉已登记的条目。
     */
    private static void dropExcludedMapForcedRoles() {
        java.util.LinkedHashSet<ResourceLocation> excluded = new java.util.LinkedHashSet<>();
        for (ResourceLocation id : List.copyOf(Harpymodloader.MAP_FORCED_ROLES)) {
            if (isExcludedMapRole(id)) {
                excluded.add(id);
            }
        }
        for (ResourceLocation id : List.copyOf(Harpymodloader.MAP_ENABLED_ROLES)) {
            if (isExcludedMapRole(id)) {
                excluded.add(id);
            }
        }
        if (excluded.isEmpty()) {
            return;
        }
        Harpymodloader.MAP_FORCED_ROLES.removeAll(excluded);
        Harpymodloader.MAP_ENABLED_ROLES.removeAll(excluded);
        for (ResourceLocation id : excluded) {
            SRERole role = io.wifi.starrailexpress.api.TMMRoles.ROLES.get(id);
            if (role != null) {
                Harpymodloader.setRoleMaximum(role, 0);
            }
        }
        SRE.LOGGER.info("[CommandBlock] 事件占满杀手位，已剔除地图强制/启用的杀手职业：{}", excluded);
    }

    /** 该地图强制/启用的职业是否属于命令方块事件排除的职业（杀手阵营及其绑定职业等）。 */
    private static boolean isExcludedMapRole(ResourceLocation id) {
        SRERole role = id == null ? null : io.wifi.starrailexpress.api.TMMRoles.ROLES.get(id);
        return role != null && CommandBlockRules.isExcluded(role);
    }

    public static boolean replacesOpeningIntro(ServerLevel level) {
        return session != null && !session.ended && session.levelKey.equals(level.dimension().location());
    }

    private static void onGameStarted(ServerLevel level) {
        if (!replacesOpeningIntro(level) || defersIntro(level)) {
            return;
        }
        beginIntro(level);
    }

    private static boolean defersIntro(ServerLevel level) {
        GameMode mode = SREGameWorldComponent.KEY.get(level).getGameMode();
        return mode instanceof SRERoleRotationGameMode
                || mode instanceof SRERoleRotationSingleSelectGameMode
                || mode instanceof SREVolunteerOpenSelectGameMode
                || mode instanceof AbstractInteractiveDraftGameMode;
    }

    private static void beginIntro(ServerLevel level) {
        if (session == null || session.introPlayed || session.ended) {
            return;
        }
        spawnMarker(level);
        session.introPlayed = true;
        syncProgress(level);
        // 和飞机开场一样，先让区块及实体生成包同步到客户端，再切入远景。
        Session introSession = session;
        Scheduler.schedule(() -> {
            if (session == introSession && replacesOpeningIntro(level)
                    && SREGameWorldComponent.KEY.get(level).isRunning()) {
                sendIntro(level);
            }
        }, 6);
    }

    private static void sendIntro(ServerLevel level) {
        if (session == null || session.ended || !session.levelKey.equals(level.dimension().location())) {
            return;
        }
        announce(level);
        var entity = session.markerId < 0 ? null : level.getEntity(session.markerId);
        if (!(entity instanceof CommandBlockMarkerEntity marker) || !marker.isAlive()) {
            for (ServerPlayer player : level.players()) {
                if (player.gameMode.getGameModeForPlayer() == GameType.ADVENTURE) {
                    AdvancedCameraCommand.sendIntro(player, AdvancedCameraCommand.DEFAULT_INTRO_DURATION,
                            AdvancedCameraCommand.DEFAULT_INTRO_DISTANCE, AdvancedCameraCommand.DEFAULT_INTRO_HEIGHT);
                }
            }
            return;
        }
        Vec3 focus = marker.position();
        for (ServerPlayer player : level.players()) {
            if (player.gameMode.getGameModeForPlayer() != GameType.ADVENTURE) {
                continue;
            }
            PacketTracker.sendToClient(player, AdvancedCameraPayload.play(markerIntro(player, focus).toJson()));
            player.playNotifySound(SoundEvents.END_PORTAL_SPAWN, SoundSource.MASTER, 0.55F, 0.75F);
        }
    }

    /** 替代默认开场：先看天上的命令方块，再回到玩家眼睛。 */
    private static AdvancedCameraSequence markerIntro(ServerPlayer player, Vec3 focus) {
        Vec3 eye = player.getEyePosition();
        Vec3 flat = new Vec3(eye.x - focus.x, 0.0D, eye.z - focus.z);
        if (flat.lengthSqr() < 1.0D) {
            flat = new Vec3(0.0D, 0.0D, 1.0D);
        }
        flat = flat.normalize();
        Vec3 side = new Vec3(-flat.z, 0.0D, flat.x);
        Vec3 far = focus.add(flat.scale(-28.0D)).add(0.0D, 16.0D, 0.0D);
        Vec3 near = focus.add(side.scale(18.0D)).add(flat.scale(-10.0D)).add(0.0D, 6.0D, 0.0D);
        double yawRad = Math.toRadians(player.getYRot());
        Vec3 overlook = eye.add(Math.sin(yawRad) * 36.0D, 22.0D, -Math.cos(yawRad) * 36.0D);
        List<AdvancedCameraNode> nodes = new ArrayList<>();
        nodes.add(new AdvancedCameraNode(0, 16, far, focus, null, null, 52.0F));
        nodes.add(new AdvancedCameraNode(44, 12, near, focus, null, null, 60.0F));
        nodes.add(new AdvancedCameraNode(28, 0, overlook, focus, null, null, 70.0F));
        nodes.add(new AdvancedCameraNode(20, 0, eye, null, player.getYRot(), player.getXRot(), 0.0F));
        return new AdvancedCameraSequence(nodes, true, true, false);
    }

    private static void start(ServerLevel level) {
        if (session != null && session.active && session.levelKey.equals(level.dimension().location())) {
            return;
        }
        if (session == null || !session.levelKey.equals(level.dimension().location())) {
            int original = RoleCountManager.getKillerCount(level.players().size());
            session = new Session(level.dimension().location(), Math.max(1, original));
        }
        session.active = true;
        occupySlots = true;
        session.destructionQuota = CommandBlockRules.destructionQuota(session.originalKillers);
        session.quotaHalves = CommandBlockRules.destructionQuotaHalves(session.originalKillers);
        markAbnormals(level);
        assignSteve(level);
        scheduleNextConversion(level, session.tick);
        session.nextEventAt = session.tick + EVENT_INTERVAL;
        session.pendingEvent = pickEvent(level);
        armRewind(session.tick);
        announceNextEvent(level, session.pendingEvent);
        spawnMarker(level);
        session.nextCrackAt = session.tick + CommandBlockCracks.rollDelay(level);
        syncProgress(level);
        if (!session.introPlayed) {
            beginIntro(level);
        }

    }

    private static void tick(ServerLevel level) {
        boolean held = SREGameWorldComponent.KEY.get(level).isRunning() && holdsTheRound(level);
        if (!held) {
            if (level.getGameTime() % 40L == 0L) {
                discardMarkers(level);
            }
            return;
        }
        if (!session.active) {
            return;
        }
        long now = level.getGameTime();
        spinMarker(level);
        // 会议(时间冻结)期间暂停事件推进：小事件、异常改写、裂缝与待定击杀全部停表，
        // 只保留标记旋转和 HUD 同步，解冻后按会话自己的计时继续，不会把会议时间算进去。
        if (SREGameTimeComponent.KEY.get(level).isTimeFrozen()) {
            if (now % 40L == 0L) {
                syncProgress(level);
            }
            return;
        }
        session.tick++;
        now = session.tick;
        tickConversions(level, now);
        tickEvents(level, now);
        tickPendingKills(level, now);
        SteveBuilder.tick(level);
        tickRevive(level, now);
        CommandBlockCombat.tick(level);
        if (session.jumpRestoreAt > 0 && now >= session.jumpRestoreAt) {
            session.jumpRestoreAt = 0;
            SREGameWorldComponent.KEY.get(level)
                    .setJumpAvailable(AreasWorldComponent.KEY.get(level).areasSettings.canJump);
        }
        if (now >= session.nextCrackAt) {
            CommandBlockCracks.spawnOne(level);
            session.nextCrackAt = now + CommandBlockCracks.rollDelay(level);
        }
        if (now % 40L == 0L) {
            syncProgress(level);
        }
    }

    private static void tickConversions(ServerLevel level, long now) {
        if (session.previewed && session.nextConvert != null) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(session.nextConvert);
            if (player == null || !GameUtils.isPlayerAliveAndSurvival(player)) {
                session.queue.remove(session.nextConvert);
                session.nextConvert = null;
                session.nextRole = null;
                session.previewed = false;
                session.nextWarnAt = 0;
                session.nextConvertAt = 0;
                scheduleNextConversion(level, now);
                return;
            }
        }
        if (session.nextConvertAt > 0 && now >= session.nextConvertAt) {
            convertNext(level);
            scheduleNextConversion(level, now);
        }
    }

    private static void scheduleNextConversion(ServerLevel level, long now) {
        session.nextConvert = null;
        session.nextConvertAt = 0;
        session.nextWarnAt = 0;
        session.nextRole = null;
        session.previewed = false;
        if (CommandBlockRules.pool().isEmpty()) {
            // 池内职业被全部禁用（enableroles / ban）时不再改写
            return;
        }
        while (!session.queue.isEmpty()) {
            UUID id = session.queue.get(0);
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
            if (player != null && GameUtils.isPlayerAliveAndSurvival(player)
                    && !CommandBlockRules.isPoolRole(SREGameWorldComponent.KEY.get(level).getRole(player))
                    && !hasTwinChildren(player)) {
                session.nextConvert = id;
                session.nextConvertAt = now + CONVERT_INTERVAL;
                beginPreview(level, player);
                return;
            }
            session.queue.remove(0);
        }
    }

    /** 双生之子修饰符绑定双人配对，不参与异常标记与改写。 */
    private static boolean hasTwinChildren(ServerPlayer player) {
        return player != null
                && WorldModifierComponent.getInstance(player).isModifier(player, SEModifiers.TWIN_CHILDREN);
    }

    /** 命令方块局开局把一名平民改成 Steve。已经有人是 Steve 时不重复改。 */
    private static void assignSteve(ServerLevel level) {
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        List<ServerPlayer> civilians = new ArrayList<>();
        for (ServerPlayer player : level.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(player)) {
                continue;
            }
            if (game.isRole(player, ModRoles.STEVE)) {
                org.agmas.noellesroles.init.RoleInitialItems.addInitialItemsForRole(player, ModRoles.STEVE);
                return;
            }
            SRERole role = game.getRole(player);
            if (role != null && role.isInnocent() && !role.isVigilanteTeam()
                    && !CommandBlockRules.isPoolRole(role) && !session.abnormals.contains(player.getUUID())) {
                civilians.add(player);
            }
        }
        if (civilians.isEmpty()) {
            return;
        }
        ServerPlayer chosen = civilians.get(level.random.nextInt(civilians.size()));
        RoleUtils.changeRoleAndSendWelcome(chosen, ModRoles.STEVE);
    }

    private static void beginPreview(ServerLevel level, ServerPlayer player) {
        SRERole role = pickConversionRole(level);
        if (role == null || player == null) {
            return;
        }
        session.nextRole = role;
        session.previewed = true;
        session.nextWarnAt = 0;
        boolean wasMarked = WorldModifierComponent.getInstance(player).isModifier(player, NRModifiers.ABNORMAL);
        RoleUtils.changeRole(player, ModRoles.ABNORMAL, false, false, false, false, true);
        // 变成异常（中立空壳）时清掉只适用于旧阵营的修饰符，避免平民专属修饰符跟到中立身上
        RoleUtils.removeInapplicableModifiers(player, ModRoles.ABNORMAL);
        RoleUtils.addModifier(player, NRModifiers.ABNORMAL);
        // 变成异常职业后给玩家发送欢迎报幕
        RoleUtils.sendWelcomeAnnouncement(player);
        // 带异常修饰符的玩家变成异常时，额外用 SubtitleHUD 播报一次（只给本人看）
        if (wasMarked) {
            PacketTracker.sendToClient(player, new SubtitleS2CPayload(
                    Component.translatable("message.noellesroles.command_block.became_abnormal"),
                    Component.translatable("message.noellesroles.command_block.became_abnormal.sub"),
                    100, 0xFFB44DFF, false, SubtitleS2CPayload.POS_TOP, false));
        }
        PacketTracker.sendToClient(player,
                new SubtitleS2CPayload(Component.translatable("message.noellesroles.command_block.preview",
                        role.getName()), Component.empty(), 80, 0xFFE7D4FF, false,
                        SubtitleS2CPayload.POS_TOP, false));
    }

    /** 优先本局没出现的职业，池耗尽后兼顾累计次数和当前存活人数；预告后保持选定职业。 */
    private static SRERole pickConversionRole(ServerLevel level) {
        Map<SRERole, Integer> livingCounts = new HashMap<>();
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        for (ServerPlayer player : level.players()) {
            if (GameUtils.isPlayerAliveAndSurvival(player)) {
                SRERole role = game.getRole(player);
                if (role != null) {
                    livingCounts.merge(role, 1, Integer::sum);
                }
            }
        }
        List<SRERole> candidates = CommandBlockRoleSelection.candidates(
                CommandBlockRules.pool(), session.roleUses, livingCounts);
        return candidates.isEmpty() ? null : candidates.get(level.random.nextInt(candidates.size()));
    }

    private static void convertNext(ServerLevel level) {
        if (session.nextConvert == null) {
            return;
        }
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(session.nextConvert);
        session.queue.remove(session.nextConvert);
        session.nextConvert = null;
        session.previewed = false;
        SRERole role = session.nextRole;
        session.nextRole = null;
        if (player == null || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return;
        }
        if (role == null || !CommandBlockRules.isPoolRole(role)) {
            role = pickConversionRole(level);
            if (role == null) {
                // 池内职业被全部禁用时保持异常空壳，不改写
                return;
            }
        }
        RoleUtils.removeModifier(player, NRModifiers.ABNORMAL, true, true);
        RoleUtils.changeRoleAndSendWelcome(player, role);
        session.roleUses.merge(role, 1, Integer::sum);
        SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
        if (shop.balance < RoundOverrides.startingMoney()) {
            shop.setBalance(RoundOverrides.startingMoney());
        }
        player.displayClientMessage(Component.translatable("message.noellesroles.command_block.converted",
                role.getName()), false);
        announceBirth(level, role);
    }

    private static void announceBirth(ServerLevel level, SRERole role) {
        Component text = Component.translatable("message.noellesroles.command_block.born", role.getName());
        for (ServerPlayer player : level.players()) {
            PacketTracker.sendToClient(player, new SubtitleS2CPayload(text, Component.empty(), 80, 0xFFB44DFF,
                    false, SubtitleS2CPayload.POS_TOP, false));
            player.playNotifySound(SoundEvents.EVOKER_CAST_SPELL, SoundSource.MASTER, 0.8F, 0.65F);
        }
    }

    private static void tickEvents(ServerLevel level, long now) {
        maybeSaveRewind(level, now);
        if (now < session.nextEventAt || session.pendingEvent == null) {
            return;
        }
        fire(level, session.pendingEvent);
        session.pendingEvent = pickEvent(level);
        session.nextEventAt = now + EVENT_INTERVAL;
        // 事件刚触发，倒计时立刻回满，不等下一次 40 tick 的例行同步。
        syncProgress(level);
        armRewind(now);
        announceNextEvent(level, session.pendingEvent);
    }

    private static void fire(ServerLevel level, FieldEvent event) {
        switch (event) {
            case BLACKOUT -> SREWorldBlackoutComponent.KEY.get(level).triggerBlackout(true, 15 * 20);
            case CHAOS -> shuffle(level);
            case STATIC -> {
                for (ServerPlayer player : level.players()) {
                    if (GameUtils.isPlayerAliveAndSurvival(player)) {
                        player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 8 * 20, 0));
                        player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 8 * 20, 0));
                    }
                }
            }
            case REWIND -> applyRewind(level);
            case HUSH -> {
                for (ServerPlayer player : level.players()) {
                    if (GameUtils.isPlayerAliveAndSurvival(player)) {
                        player.addEffect(new MobEffectInstance(ModEffects.VOICE_SILENCE, 20 * 20, 0));
                        player.addEffect(new MobEffectInstance(ModEffects.CHAT_BAN, 20 * 20, 0));
                    }
                }
            }
            case TRACE -> {
                for (ServerPlayer player : level.players()) {
                    if (GameUtils.isPlayerAliveAndSurvival(player)) {
                        player.addEffect(new MobEffectInstance(MobEffects.GLOWING, 12 * 20, 0));
                    }
                }
            }
            case JAM -> {
                SREGameWorldComponent.KEY.get(level).setJumpAvailable(false);
                session.jumpRestoreAt = session.tick + 15 * 20;
            }
            case INJECT -> {
                for (ServerPlayer player : level.players()) {
                    if (GameUtils.isPlayerAliveAndSurvival(player)) {
                        DisabledPatientRoleData.applyRandomTemporary(player, 12 * 20);
                    }
                }
            }
            case COINS -> {
                for (ServerPlayer player : level.players()) {
                    MoneyUtils.addToBalance(player, COIN_REWARD);
                }
            }
        }
        // 事件回放：记录本次命令方块小事件，形如「命令方块事件触发了：命令注入」
        SRE.REPLAY_MANAGER.recordCustomEvent(
                Component.translatable("replay.event.command_block.event_fired",
                        Component.translatable(event.key())));
        Component text = Component.translatable(event.firedKey()).withStyle(ChatFormatting.DARK_PURPLE);
        for (ServerPlayer player : level.players()) {
            SRENetworkMessageUtils.sendBroadcast(player, text);
        }
    }

    private static void armRewind(long now) {
        session.rewindNodes.clear();
        session.rewindArea = null;
        session.rewindSaved = false;
        session.rewindSaveAt = 0;
        session.rewindTime = 0;
        if (session.pendingEvent == FieldEvent.REWIND) {
            session.rewindSaveAt = Math.max(now, session.nextEventAt - 60 * 20);
        }
    }

    private static void maybeSaveRewind(ServerLevel level, long now) {
        if (session.pendingEvent != FieldEvent.REWIND || session.rewindSaved || now < session.rewindSaveAt) {
            return;
        }
        session.rewindSaved = true;
        session.rewindNodes.clear();
        TimeRewindOptions options = TimeRewindOptions.builder()
                .excludeComponent(SRERoleDataPlayerComponent.KEY)
                .build();
        AABB box = null;
        for (ServerPlayer player : level.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(player)) {
                continue;
            }
            session.rewindNodes.put(player.getUUID(), TimeRewind.capture(player, options));
            AABB one = player.getBoundingBox().inflate(24.0D);
            box = box == null ? one
                    : new AABB(Math.min(box.minX, one.minX), Math.min(box.minY, one.minY), Math.min(box.minZ, one.minZ),
                            Math.max(box.maxX, one.maxX), Math.max(box.maxY, one.maxY), Math.max(box.maxZ, one.maxZ));
        }
        session.rewindArea = box == null ? null : TimeRewind.captureArea(level, box);
        session.rewindTime = SREGameTimeComponent.KEY.get(level).getTime();
        Component text = Component.translatable("message.noellesroles.command_block.event.rewind_saved")
                .withStyle(ChatFormatting.DARK_PURPLE);
        for (ServerPlayer player : level.players()) {
            SRENetworkMessageUtils.sendBroadcast(player, text);
        }
    }

    private static void applyRewind(ServerLevel level) {
        if (!session.rewindSaved) {
            maybeSaveRewind(level, session.tick);
        }
        for (Map.Entry<UUID, TimeRewindSnapshot> entry : session.rewindNodes.entrySet()) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(entry.getKey());
            // 节点之后死亡的人留在死亡状态，不因回溯复活。
            if (player == null || !GameUtils.isPlayerAliveAndSurvival(player)) {
                continue;
            }
            TimeRewind.smoothRestore(player, entry.getValue(), 40);
            // 回溯会把旁观者切回存活，先挂上死亡惩罚，避免这段时间看见职业。
            DeathPenaltyComponent.KEY.get(player).setPenalty(80, true);
        }
        if (session.rewindArea != null) {
            TimeRewind.restoreArea(level, session.rewindArea);
        }
        if (session.rewindTime > 0) {
            SREGameTimeComponent.KEY.get(level).setTime(session.rewindTime);
        }
        session.rewindNodes.clear();
        session.rewindArea = null;
        session.rewindSaved = false;
    }


    private static void shuffle(ServerLevel level) {
        List<ServerPlayer> living = new ArrayList<>();
        for (ServerPlayer player : level.players()) {
            if (GameUtils.isPlayerAliveAndSurvival(player)) {
                living.add(player);
            }
        }
        if (living.size() < 2) {
            return;
        }
        List<Vec3> spots = new ArrayList<>();
        for (ServerPlayer player : living) {
            spots.add(player.position());
        }
        Collections.rotate(spots, 1 + level.random.nextInt(living.size() - 1));
        for (int i = 0; i < living.size(); i++) {
            Vec3 spot = spots.get(i);
            living.get(i).teleportTo(spot.x, spot.y, spot.z);
            living.get(i).addEffect(new MobEffectInstance(MobEffects.CONFUSION, 6 * 20, 0));
        }
    }

    private static FieldEvent pickEvent(ServerLevel level) {
        FieldEvent[] values = FieldEvent.values();
        return values[level.random.nextInt(values.length)];
    }

    /**
     * 开局就把异常修饰符发给被标的人。
     *
     * <p>抽谁带修饰符按「杀手阵营概率 + 杀手阵营卡」加权（{@link CommandBlockRules#abnormalWeight}）：
     * 本局更容易被抽成杀手的平民，也更容易先被标成异常。修饰符开局可见，
     * 安全时间结束后再由 {@link #remindMarkedAbnormals} 提醒一次。</p>
     */
    private static void markAbnormals(ServerLevel level) {
        List<ServerPlayer> civilians = new ArrayList<>();
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        for (ServerPlayer player : level.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(player)) {
                continue;
            }
            // 双生之子绑定双人配对，不标记异常、不进改写队列
            if (hasTwinChildren(player)) {
                continue;
            }
            SRERole role = game.getRole(player);
            if (role != null && role.isInnocent() && !role.isVigilanteTeam() && !CommandBlockRules.isPoolRole(role)) {
                civilians.add(player);
            }
        }
        // 血量（破坏配额）比异常人数多 2，标记异常的人数仍按原杀手数量的 1.5 倍算。
        int n = Math.min(CommandBlockRules.markedCount(session.originalKillers), civilians.size());
        for (ServerPlayer chosen : pickMarked(level, civilians, n)) {
            session.abnormals.add(chosen.getUUID());
            session.queue.add(chosen.getUUID());
            RoleUtils.addModifier(chosen, NRModifiers.ABNORMAL);
        }
    }

    /**
     * 按杀手阵营概率加权抽出 {@code count} 名平民。
     *
     * <p>权重口径：本局抽到杀手阵营的权重百分比（{@code PlayerRoleWeightManager#getRoleWeightPercent}，
     * 含连续同阵营惩罚与阵营卡加成）再乘阵营卡的抽取倍率；没有卡也不会掉到 0，
     * 所以「杀手概率高 / 持杀手阵营卡」的玩家明显更容易被抽中，其余人仍有可能。</p>
     */
    private static List<ServerPlayer> pickMarked(ServerLevel level, List<ServerPlayer> civilians, int count) {
        List<ServerPlayer> pool = new ArrayList<>(civilians);
        List<ServerPlayer> picked = new ArrayList<>();
        for (int i = 0; i < count && !pool.isEmpty(); i++) {
            double total = 0.0D;
            double[] weights = new double[pool.size()];
            for (int j = 0; j < pool.size(); j++) {
                ServerPlayer candidate = pool.get(j);
                double killerPercent = PlayerRoleWeightManager.getRoleWeightPercent(candidate.getUUID(),
                        KILLER_ROLE_TYPE);
                double cardBoost = PlayerRoleWeightManager.getCardFactionBoost(candidate.getUUID(),
                        KILLER_ROLE_TYPE);
                weights[j] = CommandBlockRules.abnormalWeight(killerPercent, cardBoost);
                total += weights[j];
            }
            int hit = -1;
            if (total > 0.0D) {
                double roll = level.random.nextDouble() * total;
                double running = 0.0D;
                for (int j = 0; j < weights.length; j++) {
                    running += weights[j];
                    if (roll < running) {
                        hit = j;
                        break;
                    }
                }
            }
            picked.add(pool.remove(hit < 0 ? pool.size() - 1 : hit));
        }
        return picked;
    }

    /**
     * 下个小事件的全场广播引导：形如「即将发生：命令注入」。
     * 替代早年只通知被标记异常的做法，现在所有人共享同一条倒计时引导。
     */
    private static void announceNextEvent(ServerLevel level, FieldEvent event) {
        if (event == null) {
            return;
        }
        Component text = Component.translatable("message.noellesroles.command_block.event_soon",
                Component.translatable(event.key())).withStyle(ChatFormatting.LIGHT_PURPLE);
        for (ServerPlayer player : level.players()) {
            SRENetworkMessageUtils.sendBroadcast(player, text);
        }
    }

    /** 一次满值破坏：改写池杀手真正死亡、或好人击碎一道裂缝。 */
    public static void addDestruction(ServerLevel level) {
        addDestructionHalves(level, CommandBlockRules.KILLER_DEATH_HALVES);
    }

    /** 挂异常修饰符的玩家死亡只扣正常杀手死亡的一半。 */
    public static void addMarkedDestruction(ServerLevel level) {
        addDestructionHalves(level, CommandBlockRules.MARKED_DEATH_HALVES);
    }

    /**
     * 亡命徒时刻开始时记录当前破坏进度。
     *
     * <p>由 {@code RefugeeComponent#SavePlayersStats()} 在保存回溯节点时调用，
     * 只在本会话仍在进行时记录。</p>
     */
    public static void captureDestructionForLooseEnd() {
        looseEndDestructionHalves = (session != null && !session.ended)
                ? Integer.valueOf(session.destructionHalves) : null;
    }

    /**
     * 亡命徒时刻回溯完成后，把破坏进度还原到时刻开始前的数值。
     *
     * <p>回溯会把亡命徒时期的死亡全部撤销，因此这些死亡期间新增的破坏也要一并撤销。
     * 会话已因破坏打满而结束时不改写结果，避免把已结算的对局改回未结束状态。</p>
     */
    public static void restoreDestructionForLooseEnd(ServerLevel level) {
        if (looseEndDestructionHalves == null) {
            return;
        }
        int halves = looseEndDestructionHalves;
        looseEndDestructionHalves = null;
        if (session == null || session.ended) {
            return;
        }
        if (session.destructionHalves != halves) {
            session.destructionHalves = halves;
            syncProgress(level);
        }
    }

    /**
     * 破坏进度的唯一入口，以半点为单位累计。
     *
     * <p>每次推进都会让全场听到玻璃破碎声并震一下屏幕（见 {@code CommandBlockImpactS2CPacket}），
     * 打满时换成更强的「彻底破坏」反馈，再结算乘客胜利。</p>
     */
    private static void addDestructionHalves(ServerLevel level, int halves) {
        if (!isActive(level) || session.ended || halves <= 0) {
            return;
        }
        session.destructionHalves += halves;
        syncProgress(level);
        if (session.destructionHalves >= session.quotaHalves) {
            sendImpact(level, 2);
            endByDestruction(level);
            return;
        }
        sendImpact(level, 1);
        checkWipeOut(level);
    }

    /** 玻璃破碎声 + 一次屏幕震动，全场同一条包。 */
    private static void sendImpact(ServerLevel level, int strength) {
        CommandBlockImpactS2CPacket packet = new CommandBlockImpactS2CPacket(strength);
        for (ServerPlayer player : level.players()) {
            PacketTracker.sendToClient(player, packet);
        }
    }

    private static void syncProgress(ServerLevel level) {
        if (level == null) {
            return;
        }
        boolean show = session != null && !session.ended
                && session.levelKey.equals(level.dimension().location())
                && (session.active || session.introPlayed);
        // HUD 仍按「整次破坏」显示百分比，半点只在内部累计。
        int progress = session == null ? 0 : session.destructionHalves / CommandBlockRules.KILLER_DEATH_HALVES;
        int goal = show ? Math.max(1, session.destructionQuota) : 0;
        int eventRemaining = 0;
        int eventTotal = 0;
        if (show && session.nextEventAt > 0L) {
            long left = session.nextEventAt - session.tick;
            eventRemaining = (int) Math.max(0L, Math.min(EVENT_INTERVAL, left));
            eventTotal = EVENT_INTERVAL;
        }
        CommandBlockProgressS2CPacket packet = new CommandBlockProgressS2CPacket(progress, goal, eventRemaining,
                eventTotal);
        for (ServerPlayer player : level.players()) {
            ServerPlayNetworking.send(player, packet);
        }
    }

    /**
     * 邪恶方（杀手阵营 / 异常 / 带异常修饰符的玩家）全灭时挂上复活计时。
     *
     * <p>只有破坏进度还没打满才走这条路：打满就是对局结算。计时挂在会话 tick 上，
     * 会议（时间冻结）期间一并停表。</p>
     */
    private static void checkWipeOut(ServerLevel level) {
        if (session == null || session.ended || session.reviveAt > 0) {
            return;
        }
        if (session.destructionHalves >= session.quotaHalves) {
            return;
        }
        if (!evilSideAllDead(level) || !hasRevivableDead(level)) {
            return;
        }
        session.reviveAt = session.tick + REVIVE_DELAY;
        Component text = Component.translatable("message.noellesroles.command_block.revive_soon")
                .withStyle(ChatFormatting.DARK_PURPLE);
        for (ServerPlayer player : level.players()) {
            SRENetworkMessageUtils.sendBroadcast(player, text);
        }
    }

    /** 场上是否已经没有杀手阵营、异常、带异常修饰符的存活玩家。 */
    private static boolean evilSideAllDead(ServerLevel level) {
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        for (ServerPlayer player : level.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(player)) {
                continue;
            }
            SRERole role = game.getRole(player);
            if (role == null) {
                continue;
            }
            if (role.isKiller() || role == ModRoles.ABNORMAL
                    || WorldModifierComponent.getInstance(player).isModifier(player, NRModifiers.ABNORMAL)) {
                return false;
            }
        }
        return true;
    }

    /** 是否还有可被复活的邪恶方死者；只剩死傀儡时不挂复活计时，避免广播空转。 */
    private static boolean hasRevivableDead(ServerLevel level) {
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        for (ServerPlayer player : level.players()) {
            if (GameUtils.isPlayerAliveAndSurvival(player)) {
                continue;
            }
            if (isRevivable(player, game.getRole(player))) {
                return true;
            }
        }
        return false;
    }

    /** 复活计时到点：从已死的邪恶方里随机挑一名复活（傀儡不参与），并立刻变成随机杀手。 */
    private static void tickRevive(ServerLevel level, long now) {
        if (session.reviveAt <= 0L) {
            // 没人死亡时也要能发现「全灭」：每 20 tick 复查一次。
            if (now % 20L == 0L) {
                checkWipeOut(level);
            }
            return;
        }
        if (now < session.reviveAt) {
            return;
        }
        session.reviveAt = 0L;
        if (session.ended || session.destructionHalves >= session.quotaHalves) {
            return;
        }
        reviveOne(level);
    }

    private static void reviveOne(ServerLevel level) {
        List<ServerPlayer> candidates = new ArrayList<>();
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        for (ServerPlayer player : level.players()) {
            if (GameUtils.isPlayerAliveAndSurvival(player)) {
                continue;
            }
            if (isRevivable(player, game.getRole(player))) {
                candidates.add(player);
            }
        }
        if (candidates.isEmpty()) {
            return;
        }
        ServerPlayer revived = candidates.get(level.random.nextInt(candidates.size()));
        SRERole oldRole = game.getRole(revived);
        Vec3 spawn = GameUtils.getPlayerRoomSpawnPos(revived);
        if (spawn == null) {
            spawn = revived.position();
        }
        GameUtils.revivePlayer(revived, spawn.x, spawn.y, spawn.z);
        if (!GameUtils.isPlayerAliveAndSurvival(revived)) {
            return;
        }
        SRERole role = oldRole;
        // 异常 / 带异常修饰符的玩家立即转成随机杀手；原本就是杀手阵营的保持原职业。
        boolean wasAbnormal = oldRole == null || oldRole == ModRoles.ABNORMAL
                || WorldModifierComponent.getInstance(revived).isModifier(revived, NRModifiers.ABNORMAL);
        if (wasAbnormal) {
            SRERole converted = pickConversionRole(level);
            if (converted != null) {
                RoleUtils.removeModifier(revived, NRModifiers.ABNORMAL, true, true);
                RoleUtils.changeRoleAndSendWelcome(revived, converted);
                session.roleUses.merge(converted, 1, Integer::sum);
                role = converted;
            }
        }
        SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(revived);
        if (shop.balance < RoundOverrides.startingMoney()) {
            shop.setBalance(RoundOverrides.startingMoney());
        }
        if (role != null) {
            announceBirth(level, role);
        }
        revived.displayClientMessage(Component.translatable("message.noellesroles.command_block.revived",
                role == null ? Component.empty() : role.getName()).withStyle(ChatFormatting.LIGHT_PURPLE), false);
    }

    private static void endByDestruction(ServerLevel level) {
        if (session.ended) {
            return;
        }
        session.ended = true;
        session.destroyedByQuota = true;
        Component text = Component.translatable("message.noellesroles.command_block.destroyed")
                .withStyle(ChatFormatting.DARK_PURPLE);
        for (ServerPlayer player : level.players()) {
            SRENetworkMessageUtils.sendBroadcast(player, text);
        }
        SREGameRoundEndComponent.KEY.get(level).setRoundEndData(new ArrayList<>(level.players()),
                GameUtils.WinStatus.PASSENGERS);
        GameUtils.stopGame(level);
    }

    /**
     * 为结算演出解析本次命令方块局的结局类型与全员共享镜头锚点。
     * 返回 {@code null} 表示非命令方块结局（例如独立中立胜利或普通对局）。
     */
    static CommandBlockFinaleManager.FinaleSpec resolveFinaleSpec(ServerLevel level, GameUtils.WinStatus winStatus) {
        if (session == null || !session.levelKey.equals(level.dimension().location())) {
            return null;
        }
        int kind;
        if (session.destroyedByQuota) {
            kind = org.agmas.noellesroles.packet.CommandBlockFinaleS2CPacket.KIND_DESTROYED;
        } else if (occupySlots && !session.ended && winStatus == GameUtils.WinStatus.KILLERS
                && !CommandBlockWinPriority.isIndependentWin(level, winStatus)) {
            kind = org.agmas.noellesroles.packet.CommandBlockFinaleS2CPacket.KIND_VICTORY;
        } else {
            return null;
        }
        Vec3 anchor = currentMarkerOrSkyPos(level, null);
        Vec3 ground = resolveGroundCenter(level, anchor);
        float radius = CommandBlockFinaleManager.computeArenaRadius(level, ground);
        return new CommandBlockFinaleManager.FinaleSpec(kind, anchor, ground, radius);
    }

    /** 管理员预览命令用：优先定位当前命令方块实体或游玩区中心，否则落在执行者正上方。 */
    static CommandBlockFinaleManager.FinaleSpec resolvePreviewSpec(ServerLevel level, int kind, Vec3 fallbackPos) {
        Vec3 anchor = currentMarkerOrSkyPos(level, fallbackPos);
        Vec3 ground = fallbackPos != null && !hasPlayArea(level)
                ? new Vec3(anchor.x, fallbackPos.y, anchor.z)
                : resolveGroundCenter(level, anchor);
        float radius = CommandBlockFinaleManager.computeArenaRadius(level, ground);
        return new CommandBlockFinaleManager.FinaleSpec(kind, anchor, ground, radius);
    }

    private static boolean hasPlayArea(ServerLevel level) {
        AABB play = AreasWorldComponent.KEY.get(level).getPlayArea();
        return play != null && (play.getXsize() >= 2.0D || play.getZsize() >= 2.0D);
    }

    private static Vec3 currentMarkerOrSkyPos(ServerLevel level, Vec3 fallbackPos) {
        if (session != null && session.markerId >= 0
                && level.getEntity(session.markerId) instanceof CommandBlockMarkerEntity marker && marker.isAlive()) {
            return marker.position();
        }
        if (hasPlayArea(level)) {
            return markerPos(level);
        }
        if (fallbackPos != null) {
            return openSky(level, fallbackPos.x, fallbackPos.z, Mth.floor(fallbackPos.y));
        }
        return markerPos(level);
    }

    private static Vec3 resolveGroundCenter(ServerLevel level, Vec3 anchor) {
        AABB play = AreasWorldComponent.KEY.get(level).getPlayArea();
        if (play != null && (play.getXsize() >= 2.0D || play.getZsize() >= 2.0D)) {
            Vec3 center = play.getCenter();
            return new Vec3(anchor.x, Mth.lerp(0.35D, play.minY, play.maxY), anchor.z);
        }
        int bx = Mth.floor(anchor.x);
        int bz = Mth.floor(anchor.z);
        int startY = Mth.clamp(Mth.floor(anchor.y) - 1, level.getMinBuildHeight(), level.getMaxBuildHeight() - 1);
        for (int y = startY; y >= Math.max(level.getMinBuildHeight(), startY - 64); y--) {
            var state = level.getBlockState(new BlockPos(bx, y, bz));
            if (!state.isAir() && !state.canBeReplaced()) {
                return new Vec3(anchor.x, y + 1.0D, anchor.z);
            }
        }
        return new Vec3(anchor.x, Math.max(level.getMinBuildHeight() + 4, anchor.y - 20.0D), anchor.z);
    }

    private static void announce(ServerLevel level) {
        Component title = Component.translatable("message.noellesroles.command_block.title")
                .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD);
        Component subtitle = Component.translatable("message.noellesroles.command_block.subtitle")
                .withStyle(ChatFormatting.GRAY);
        Component broadcast = Component.translatable("message.noellesroles.command_block.broadcast")
                .withStyle(ChatFormatting.LIGHT_PURPLE);
        for (ServerPlayer player : level.players()) {
            SRENetworkMessageUtils.sendTitleTime(player, 10, 80, 20);
            SRENetworkMessageUtils.sendTitle(player, title);
            SRENetworkMessageUtils.sendSubtitle(player, subtitle);
            SRENetworkMessageUtils.sendBroadcast(player, broadcast);
            player.playNotifySound(SoundEvents.BEACON_ACTIVATE, SoundSource.MASTER, 0.8F, 0.6F);
        }
    }

    private static void spawnMarker(ServerLevel level) {
        if (session.markerId >= 0 && level.getEntity(session.markerId) instanceof CommandBlockMarkerEntity existing
                && existing.isAlive()) {

            return;
        }
        Vec3 center = markerPos(level);
        level.getChunk(BlockPos.containing(center));
        CommandBlockMarkerEntity marker = new CommandBlockMarkerEntity(ModEntities.COMMAND_BLOCK_MARKER, level);
        marker.setPos(center.x, center.y, center.z);
        marker.setStage(destructionStage());
        level.addFreshEntity(marker);
        session.markerId = marker.getId();
    }


    private static void spinMarker(ServerLevel level) {
        if (session.markerId < 0) {
            return;
        }
        if (!(level.getEntity(session.markerId) instanceof CommandBlockMarkerEntity marker)) {
            return;
        }
        int stage = destructionStage();
        if (marker.getStage() != stage) {
            marker.setStage(stage);
        }
    }

    /** 当前破坏外观阶段（0~3）；按半点进度换算，和客户端 HUD 的百分比同一口径。 */
    private static int destructionStage() {
        if (session == null) {
            return 0;
        }
        return CommandBlockRules.destructionStage(
                session.destructionHalves / CommandBlockRules.KILLER_DEATH_HALVES, session.destructionQuota);
    }


    private static Vec3 markerPos(ServerLevel level) {
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        AABB play = areas.getPlayArea();
        // getSpawnPos() 是世界重生点，可能在大厅；和飞机事件一样按本局游玩区域定位。
        if (play != null && (play.getXsize() >= 2.0D || play.getZsize() >= 2.0D)) {
            Vec3 center = play.getCenter();
            return openSky(level, center.x, center.z, Mth.floor(play.minY));
        }
        Vec3 anchor = level.players().stream()
                .filter(player -> player.gameMode.getGameModeForPlayer() == GameType.ADVENTURE)
                .map(ServerPlayer::position)
                .findFirst()
                .orElseGet(() -> Vec3.atCenterOf(level.getSharedSpawnPos()));
        return openSky(level, anchor.x, anchor.z, Mth.floor(anchor.y));
    }

    /** 沿游玩区域中心那一列爬过屋顶，把方块中心放在最高实心方块上方。 */
    private static Vec3 openSky(ServerLevel level, double x, double z, int startY) {
        int bx = Mth.floor(x);
        int bz = Mth.floor(z);
        int minY = Math.max(level.getMinBuildHeight(), startY);
        int maxY = level.getMaxBuildHeight() - 8;
        int lastSolid = minY - 1;
        int limit = Math.min(maxY, minY + 128);
        for (int y = minY; y <= limit; y++) {
            var state = level.getBlockState(new BlockPos(bx, y, bz));
            if (!state.isAir() && !state.canBeReplaced()) {
                lastSolid = y;
            }
        }
        int place = lastSolid >= minY ? lastSolid + 18 : minY + 28;
        place = Mth.clamp(place, minY + 12, Math.max(minY + 12, maxY));
        return new Vec3(bx + 0.5D, place, bz + 0.5D);
    }

    private static void discardMarkers(ServerLevel level) {
        if (level == null) {
            return;
        }
        List<CommandBlockMarkerEntity> found = new ArrayList<>();
        for (var entity : level.getAllEntities()) {
            if (entity instanceof CommandBlockMarkerEntity marker) {
                found.add(marker);
            }
        }
        for (CommandBlockMarkerEntity marker : found) {
            if (!marker.isRemoved()) {
                marker.discard();
            }
        }
    }


    private static void tickPendingKills(ServerLevel level, long now) {
        Iterator<PendingKill> it = session.pendingKills.iterator();
        while (it.hasNext()) {
            PendingKill kill = it.next();
            if (now < kill.at) {
                continue;
            }
            it.remove();
            ServerPlayer victim = level.getServer().getPlayerList().getPlayer(kill.victim);
            ServerPlayer killer = level.getServer().getPlayerList().getPlayer(kill.killer);
            if (victim != null && GameUtils.isPlayerAliveAndSurvival(victim)) {
                CommandBlockCombat.tryKill(killer == null ? victim : killer, victim, kill.reason, false);
            }
        }
    }

    private static void clear(ServerLevel level) {
        occupySlots = false;
        suppressOfficialRoll = false;
        if (level != null) {
            for (ServerPlayer player : level.players()) {
                CommandBlockCombat.strip(player);
                RoleUtils.removeModifier(player, NRModifiers.ABNORMAL, true, true);
            }
            CommandBlockCracks.discard(level);
            CommandBlockProgressS2CPacket hide = new CommandBlockProgressS2CPacket(0, 0, 0, 0);
            for (ServerPlayer player : level.players()) {
                ServerPlayNetworking.send(player, hide);
            }
            // 封锁事件可能没到时间就结束对局，结束时无条件还原跳跃开关。
            SREGameWorldComponent.KEY.get(level)
                    .setJumpAvailable(AreasWorldComponent.KEY.get(level).areasSettings.canJump);
        }
        discardMarkers(level);
        session = null;
        CommandBlockCombat.clear();
        HimCombat.clearAndNotify(level);
        if (level != null) {
            Error404Role.clear(level);
        } else {
            Error404Role.clear();
        }
        SteveBuilder.clear();
    }

    private static boolean supports(GameMode mode) {
        if (!(mode instanceof io.wifi.starrailexpress.game.modes.SREMurderGameMode)) {
            return false;
        }
        String name = mode.getClass().getSimpleName();
        return !name.contains("HideAndSeek") && !name.contains("EvilWar") && !name.contains("TNT")
                && !name.contains("Gambler") && !name.contains("Discovery") && !name.contains("Goose");
    }

    private enum FieldEvent {
        BLACKOUT("message.noellesroles.command_block.event.blackout",
                "message.noellesroles.command_block.event.blackout_fired"),
        CHAOS("message.noellesroles.command_block.event.chaos",
                "message.noellesroles.command_block.event.chaos_fired"),
        STATIC("message.noellesroles.command_block.event.static",
                "message.noellesroles.command_block.event.static_fired"),
        REWIND("message.noellesroles.command_block.event.rewind",
                "message.noellesroles.command_block.event.rewind_fired"),
        HUSH("message.noellesroles.command_block.event.hush",
                "message.noellesroles.command_block.event.hush_fired"),
        COINS("message.noellesroles.command_block.event.coins",
                "message.noellesroles.command_block.event.coins_fired"),
        TRACE("message.noellesroles.command_block.event.trace",
                "message.noellesroles.command_block.event.trace_fired"),
        JAM("message.noellesroles.command_block.event.jam",
                "message.noellesroles.command_block.event.jam_fired"),
        INJECT("message.noellesroles.command_block.event.inject",
                "message.noellesroles.command_block.event.inject_fired");

        private final String key;
        private final String fired;

        FieldEvent(String key, String fired) {
            this.key = key;
            this.fired = fired;
        }

        private String key() {
            return key;
        }

        private String firedKey() {
            return fired;
        }
    }

    private static final class Session {
        private final ResourceLocation levelKey;
        private final int originalKillers;
        /**
         * 会话自己的计时（tick）：只在非冻结期自增。
         * 会议(时间冻结)期间所有排期一起停表，避免一会长会把事件计时烧掉。
         */
        private long tick;
        private final List<UUID> abnormals = new ArrayList<>();
        private final List<UUID> queue = new ArrayList<>();
        /** 本局已成功转化的职业次数，不随死亡或时间回溯清空。 */
        private final Map<SRERole, Integer> roleUses = new HashMap<>();
        private final List<PendingKill> pendingKills = new ArrayList<>();
        private boolean active;
        private boolean ended;
        private boolean destroyedByQuota;
        private boolean introPlayed;
        /** 破坏配额（整次数），HUD 与外观阶段用。 */
        private int destructionQuota;
        /** 破坏配额（半点刻度），实际累计与判定用。 */
        private int quotaHalves;
        /** 已累计的破坏半点数。 */
        private int destructionHalves;
        /** 邪恶方全灭后，到这个会话 tick 复活一名。0 表示没在等。 */
        private long reviveAt;
        private int markerId = -1;
        private long nextConvertAt;
        private long nextWarnAt;
        private long nextEventAt;
        private long nextCrackAt;
        private long jumpRestoreAt;
        private UUID nextConvert;
        private SRERole nextRole;
        private boolean previewed;
        private FieldEvent pendingEvent;
        private final Map<UUID, TimeRewindSnapshot> rewindNodes = new HashMap<>();
        private TimeRewindAreaSnapshot rewindArea;
        private int rewindTime;
        private long rewindSaveAt;
        private boolean rewindSaved;

        private Session(ResourceLocation levelKey, int originalKillers) {
            this.levelKey = levelKey;
            this.originalKillers = originalKillers;
        }
    }

    private static final class PendingKill {
        private final UUID victim;
        private final UUID killer;
        private final ResourceLocation reason;
        private final long at;

        private PendingKill(UUID victim, UUID killer, ResourceLocation reason, long at) {
            this.victim = victim;
            this.killer = killer;
            this.reason = reason;
            this.at = at;
        }
    }
}
