package org.agmas.noellesroles.game.roles.vigilante.returnvigilante;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.GameUtilityEvents;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnGameStarted;
import io.wifi.starrailexpress.event.OnGameTrueStarted;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.exmo.sre.meeting.MeetingApi;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.game.motion.Gesture;
import org.agmas.noellesroles.game.motion.SkillMotion;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.events.GameInitializeEvent;
import org.agmas.noellesroles.game.moment.MomentManager;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.packet.BroadcastMessageS2CPacket;
import org.agmas.noellesroles.packet.ReturnVigilantePlayerListS2CPacket;
import org.agmas.noellesroles.packet.ReturnVigilantePossessC2SPacket;
import org.agmas.noellesroles.packet.ReturnVigilanteRebirthC2SPacket;
import org.agmas.noellesroles.packet.ReturnVigilanteRoomListS2CPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 返魂义警：开局旁观并随机跟随一名玩家，限时内通过「反生」选择房间复生为义警，死亡后回到本职业。
 */
public class ReturnVigilanteRole extends NormalRole {
    /** 反生技能 ID。 */
    public static final ResourceLocation SKILL_ID = SRE.id("return_vigilante_rebirth");
    /** 附魂技能 ID。 */
    public static final ResourceLocation POSSESS_SKILL_ID = SRE.id("return_vigilante_possess");

    /**
     * 旁观等待复生期间断线的玩家。
     *
     * <p>玩家组件不跨重连保存，断线时先按 UUID 记账，重连时由账本判定真正死亡，
     * 避免新玩家实体上的组件已经重置而漏判。
     */
    private static final Map<UUID, ServerLevel> REJOIN_DEATHS = new HashMap<>();

    public ReturnVigilanteRole(ResourceLocation id, int color) {
        super(id, color, true, false, MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false);
    }

    /** 集中注册技能与事件，由 {@code ModRoles.init()} 在所有职业注册完成后调用。 */
    public static void register() {
        RoleSkill.register(ModRoles.RETURN_VIGILANTE,
                RoleSkill.skill(SKILL_ID, "skill.noellesroles.return_vigilante.rebirth",
                        context -> useSkill(context.player()))
                        .charges(ReturnVigilantePlayerComponent.MAX_USES)
                        .cooldownSeconds(ReturnVigilantePlayerComponent.COOLDOWN_SECONDS)
                        .showOnHud(true).announceToSelf(false).build(),
                RoleSkill.skill(POSSESS_SKILL_ID, "skill.noellesroles.return_vigilante.possess",
                        context -> usePossessSkill(context.player()))
                        .charges(ReturnVigilantePlayerComponent.MAX_POSSESS_USES)
                        .cooldownSeconds(ReturnVigilantePlayerComponent.POSSESS_COOLDOWN_SECONDS)
                        .showOnHud(true).announceToSelf(false).build());

        // 新一局先清空所有玩家状态，再按实际职业初始化，避免跨局残留。
        GameInitializeEvent.EVENT.register((level, game, players) -> {
            REJOIN_DEATHS.values().removeIf(saved -> saved == level);
            for (ServerPlayer player : level.players()) {
                ReturnVigilantePlayerComponent.KEY.get(player).clear();
            }
        });
        OnGameStarted.EVENT.register(ReturnVigilanteRole::onGameStarted);
        OnGameTrueStarted.EVENT.register(ReturnVigilanteRole::onGameTrueStarted);
        OnGameEnd.EVENT.register((level, game) -> {
            REJOIN_DEATHS.values().removeIf(saved -> saved == level);
            for (ServerPlayer player : level.players()) {
                ReturnVigilantePlayerComponent component = ReturnVigilantePlayerComponent.KEY.get(player);
                // 复生身份只在本局有效：局末仍是义警时先变回返魂义警，再做统一清理。
                SRERole role = game.getRole(player);
                if (component.isReborn() && role != null
                        && role.identifier().equals(TMMRoles.VIGILANTE.identifier())) {
                    component.setRebornTransition(true);
                    RoleUtils.changeRole(player, ModRoles.RETURN_VIGILANTE, true, false, false, false, true);
                    component.setRebornTransition(false);
                }
                // 游戏结束立即回到自己的视角，不等待下一 tick 的组件清理。
                component.releasePossession(player);
                component.clearRestrictions();
                component.clear();
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> REJOIN_DEATHS.clear());

        // 超时 / 退出重进造成的真正死亡不可被任何复活入口救回；会议期间也不允许返魂义警复活。
        // 会议期间复活会绕过会议流程（复生者不在参会名单里，会议结束后不会被送回），
        // 而且 GameDeath 会用除颤器给会议期间的复活者塞一枚「待复活」标记，
        // 让其之后再死时免费复活一次且不消耗反生次数、不进冷却，等于白得一次复活。
        GameUtilityEvents.ALLOW_REVIVE.register((player, destination) -> {
            if (ReturnVigilantePlayerComponent.isTrulyDead(player)) return false;
            if (!MeetingApi.isMeetingActive()) return true;
            return !isReturnVigilante(player);
        });

        // 义警死亡后变回返魂义警。
        OnPlayerDeath.EVENT.register((player, reason) -> {
            if (!(player instanceof ServerPlayer sp)) return;
            ReturnVigilantePlayerComponent component = ReturnVigilantePlayerComponent.KEY.get(sp);
            if (!component.isReborn()) return;
            SREGameWorldComponent game = SREGameWorldComponent.KEY.get(sp.level());
            SRERole role = game.getRole(sp);
            if (role == null || !role.identifier().equals(TMMRoles.VIGILANTE.identifier())) return;
            // 被鹈鹕吞入肚内只是被强制切成旁观、并未真正死亡：必须保持义警身份与肚内状态，
            // 不转回返魂义警，也不进入反生 / 附魂等后续逻辑；吐出或消化致死后再走正常流程。
            if (PelicanManager.isStashed(sp)) return;
            // 亡命徒时刻期间，死亡会在时刻结束时被整局回溯撤销，玩家会带着义警身份复活。
            // 此时若立刻转回返魂义警，回溯后的职业（返魂义警）与快照里的职业（义警）不一致，
            // RoleData 复原会抛错，死于时刻期间的玩家复活后会卡在「活着却无法再复生的返魂义警」。
            // 所以时刻期间只保持旁观身份，等回溯把义警身份还回来；若回溯没能把他复活，
            // 由 ReturnVigilantePlayerComponent#serverTick 在时刻结束后补做这个转职。
            if (MomentManager.isDesperadoActive(sp.serverLevel())) {
                component.releasePossession(sp);
                sp.setGameMode(GameType.SPECTATOR);
                sp.setCamera(sp);
                return;
            }
            completeSuspendedDeath(sp);
        });

        // 旁观等待期间断线：按 UUID 记账；玩家组件不跨重连，不能把判定留在 JOIN 时读组件。
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ServerPlayer sp = handler.getPlayer();
            if (sp == null || sp.level().isClientSide()) return;
            SREGameWorldComponent game = SREGameWorldComponent.KEY.get(sp.level());
            if (game.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE) return;
            if (!game.isRole(sp, ModRoles.RETURN_VIGILANTE)) return;
            ReturnVigilantePlayerComponent component = ReturnVigilantePlayerComponent.KEY.get(sp);
            if (!component.isWaitingRebirth() || component.isTrulyDead() || !sp.isSpectator()) return;
            REJOIN_DEATHS.put(sp.getUUID(), sp.serverLevel());
        });

        // 旁观期间退出重进：由账本命中后判真正死亡，并清零全部技能次数。
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> server.execute(() -> {
            ServerPlayer sp = handler.getPlayer();
            if (sp == null || sp.level().isClientSide()) return;
            ServerLevel pending = REJOIN_DEATHS.remove(sp.getUUID());
            if (pending == null) return;
            SREGameWorldComponent game = SREGameWorldComponent.KEY.get(sp.level());
            if (game.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE) return;
            if (!game.isRole(sp, ModRoles.RETURN_VIGILANTE)) return;
            ReturnVigilantePlayerComponent component = ReturnVigilantePlayerComponent.KEY.get(sp);
            component.trueDeath(sp);
            GameUtils.forceKillPlayer(sp, false, null, GameConstants.DeathReasons.FELL_OUT_OF_TRAIN);
        }));
    }

    /** 该玩家当前是否还是返魂义警本人（尚未复生为义警）。 */
    private static boolean isReturnVigilante(ServerPlayer player) {
        if (player == null || player.level().isClientSide()) return false;
        return SREGameWorldComponent.KEY.get(player.level()).isRole(player, ModRoles.RETURN_VIGILANTE);
    }

    /**
     * 注册复活时的附身守卫。
     *
     * <p>必须放在其它复活否决监听之后：数组事件遇到首个否决就会短路，
     * 这样只有复活确实放行时才会解除附身，不会误清掉被否决后的旁观视角。
     * 返魂义警的职业数据跨复活保留，因此需要在这里主动断开。</p>
     */
    public static void registerRevivePossessionGuard() {
        GameUtilityEvents.ALLOW_REVIVE.register((player, destination) -> {
            if (player instanceof ServerPlayer sp) {
                ReturnVigilantePlayerComponent.KEY.maybeGet(sp)
                        .ifPresent(component -> component.releasePossession(sp));
            }
            return true;
        });
    }

    /**
     * 完成「义警死亡」：转回返魂义警、进入旁观并恢复等待复生状态。
     *
     * <p>正常死亡时由 {@code OnPlayerDeath} 直接调用。亡命徒时刻期间不会立刻转职
     * （回溯会把义警身份还回来），若时刻结束、回溯也已收尾而玩家仍在旁观，
     * 由 {@link ReturnVigilantePlayerComponent#serverTick} 调用这里补做转职，
     * 避免永久卡在死亡的义警状态。被鹈鹕吞入肚内期间玩家只是被强制旁观、并未死亡，
     * 此方法会直接跳过，保持义警身份与肚内状态，不改写职业也不进入复生 / 附魂逻辑。</p>
     */
    public static void completeSuspendedDeath(ServerPlayer sp) {
        if (sp == null || sp.level().isClientSide()) return;
        // 被鹈鹕吞入肚内只是被强制切成旁观、并未死亡：直接跳过，不做转职与后续处理；
        // 吐出或消化致死时肚内标记已被摘除，本守卫不再生效，按正常死亡流程继续。
        if (PelicanManager.isStashed(sp)) return;
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(sp.level());
        if (!game.isRunning()) return;
        SRERole role = game.getRole(sp);
        if (role == null || !role.identifier().equals(TMMRoles.VIGILANTE.identifier())) return;
        ReturnVigilantePlayerComponent component = ReturnVigilantePlayerComponent.KEY.get(sp);
        if (!component.isReborn() || component.isTrulyDead()) return;
        component.setRebornTransition(true);
        RoleUtils.changeRole(sp, ModRoles.RETURN_VIGILANTE, true, false, false, false, true);
        component.setRebornTransition(false);
        sp.setGameMode(GameType.SPECTATOR);
        sp.setCamera(sp);
        component.onRebornDeath(sp);
        RoleUtils.sendWelcomeAnnouncement(sp, ModRoles.RETURN_VIGILANTE);
    }

    /**
     * 完成「普通复活」：返魂义警在待复生期间被心脏起搏器 / 除颤器倒计时、蕾米莉亚血仆等
     * 任何普通复活入口救回后，重新变回义警继续游戏。
     *
     * <p>普通复活不消耗反生次数，也不改写冷却：这里只把身份还原成义警并进入复生状态，
     * 与反生的转职共用 {@code rebornTransition} 保护，避免跨职业数据被当成新一局重置；
     * 同时把旁观阶段施加的 debuff 药水（语音隔离 / 聊天与语音禁用）以及聊天、死亡惩罚限制全部摘掉。
     * 由 {@link ReturnVigilantePlayerComponent#serverTick} 在发现玩家已不再是旁观者时统一调用，
     * 因此所有复活入口都会走到同一处收尾。</p>
     */
    public static void completeNormalRevive(ServerPlayer sp) {
        if (sp == null || sp.level().isClientSide()) return;
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(sp.level());
        if (!game.isRunning() || !game.isRole(sp, ModRoles.RETURN_VIGILANTE)) return;
        // 已经不是旁观者状态的待复生玩家：再校验一次存活与状态，避免重复转职。
        if (sp.isSpectator() || !sp.isAlive()) return;
        ReturnVigilantePlayerComponent component = ReturnVigilantePlayerComponent.KEY.get(sp);
        if (!component.isWaitingRebirth() || component.isTrulyDead()) return;
        component.setRebornTransition(true);
        RoleUtils.changeRole(sp, TMMRoles.VIGILANTE, true, false, false, false, true);
        component.setRebornTransition(false);
        component.markReborn(sp);
        // 普通复活后必须恢复正常状态：清掉旁观阶段给的 debuff 药水与聊天 / 惩罚限制。
        // markReborn 内已清过一次，这里再显式兜底，防止复活路径里的其它逻辑把限制又加回来。
        component.clearRestrictions();
        RoleUtils.sendWelcomeAnnouncement(sp, TMMRoles.VIGILANTE);
    }

    private static void onGameStarted(ServerLevel level) {
        initializeWaitingPlayers(level);
    }

    /**
     * 职业轮选、志愿海选等模式在开局时仍是「职业待定」，真正职业到选完才写入。
     * 因此在正式开局时再检查一次，保证返魂义警无论何时拿到职业都会进入旁观等待复生。
     */
    private static void onGameTrueStarted(ServerLevel level) {
        initializeWaitingPlayers(level);
    }

    /** 按实际职业初始化旁观状态；已初始化过的玩家不再重复处理。 */
    private static void initializeWaitingPlayers(ServerLevel level) {
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        for (ServerPlayer sp : level.players()) {
            if (!game.isRole(sp, ModRoles.RETURN_VIGILANTE)) continue;
            ReturnVigilantePlayerComponent component = ReturnVigilantePlayerComponent.KEY.get(sp);
            if (component.isRoundInitialized()) continue;
            sp.setGameMode(GameType.SPECTATOR);
            sp.setCamera(sp);
            component.startRound(sp);
        }
    }

    /** 一技能「反生」入口：仅能在返魂义警的旁观状态下释放。 */
    public static boolean useSkill(ServerPlayer sp) {
        if (sp == null || sp.level().isClientSide()) return false;
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(sp.level());
        if (!game.isRunning() || !game.isRole(sp, ModRoles.RETURN_VIGILANTE)) return false;
        // 会议期间禁止复活：会议中复活既绕过会议流程，又会拿到一枚免费复活的除颤器标记。
        if (MeetingApi.isMeetingActive()) {
            sp.displayClientMessage(
                    Component.translatable("message.noellesroles.return_vigilante.meeting_blocked")
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        ReturnVigilantePlayerComponent component = ReturnVigilantePlayerComponent.KEY.get(sp);
        if (!component.canUseSkill(sp)) {
            sp.displayClientMessage(
                    Component.translatable("message.noellesroles.return_vigilante.cannot_use")
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        // 页面可被取消：此时只打开选择器，不扣次数、不进入冷却。
        component.setAwaitingPick(true);
        if (!openPicker(sp)) {
            component.setAwaitingPick(false);
            return false;
        }
        return false;
    }

    /** 下发可选房间列表，页面由客户端绘制。 */
    private static boolean openPicker(ServerPlayer sp) {
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(sp.level());
        List<Integer> rooms = new ArrayList<>();
        for (int room = 1; room <= areas.getRoomCount(); room++) {
            if (areas.getRoomPosition(room) != null) {
                rooms.add(room);
            }
        }
        if (rooms.isEmpty()) {
            sp.displayClientMessage(
                    Component.translatable("message.noellesroles.return_vigilante.no_room")
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        ServerPlayNetworking.send(sp, new ReturnVigilanteRoomListS2CPacket(rooms));
        return true;
    }

    /** 二技能「附魂」入口：仅能在返魂义警的旁观状态下释放。 */
    public static boolean usePossessSkill(ServerPlayer sp) {
        if (sp == null || sp.level().isClientSide()) return false;
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(sp.level());
        if (!game.isRunning() || !game.isRole(sp, ModRoles.RETURN_VIGILANTE)) return false;
        ReturnVigilantePlayerComponent component = ReturnVigilantePlayerComponent.KEY.get(sp);
        if (!component.canUsePossessSkill(sp)) {
            sp.displayClientMessage(
                    Component.translatable("message.noellesroles.return_vigilante.cannot_possess")
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        // 取消或没有可用目标都不扣次数、不进入冷却。
        component.setAwaitingPossessPick(true);
        if (!openPlayerPicker(sp)) {
            component.setAwaitingPossessPick(false);
            return false;
        }
        return false;
    }

    /** 下发可选玩家列表，头像页面由客户端绘制。 */
    private static boolean openPlayerPicker(ServerPlayer sp) {
        List<UUID> candidates = new ArrayList<>();
        for (ServerPlayer candidate : sp.serverLevel().players()) {
            if (candidate.getUUID().equals(sp.getUUID())) continue;
            if (GameUtils.isPlayerAliveAndSurvival(candidate)) {
                candidates.add(candidate.getUUID());
            }
        }
        if (candidates.isEmpty()) {
            sp.displayClientMessage(
                    Component.translatable("message.noellesroles.return_vigilante.no_player")
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        ServerPlayNetworking.send(sp, new ReturnVigilantePlayerListS2CPacket(candidates));
        return true;
    }

    /** 服务端处理页面回传；所有选择都重新校验，防止伪造包。 */
    public static void handleChoice(ServerPlayer sp, ReturnVigilanteRebirthC2SPacket payload) {
        if (sp == null || sp.level().isClientSide()) return;
        ReturnVigilantePlayerComponent component = ReturnVigilantePlayerComponent.KEY.get(sp);
        if (!component.isAwaitingPick()) return;
        if (payload.cancel()) {
            component.setAwaitingPick(false);
            return;
        }
        // 页面可能在会议开始前就已打开：会议期间确认同样不放行，直接关掉页面，不消耗次数与冷却。
        if (MeetingApi.isMeetingActive()) {
            component.setAwaitingPick(false);
            sp.displayClientMessage(
                    Component.translatable("message.noellesroles.return_vigilante.meeting_blocked")
                            .withStyle(ChatFormatting.RED), true);
            return;
        }
        if (!component.isWaitingRebirth() || component.isTrulyDead()) {
            component.setAwaitingPick(false);
            return;
        }

        AreasWorldComponent areas = AreasWorldComponent.KEY.get(sp.level());
        Vec3 spawn = payload.room() >= 1 && payload.room() <= areas.getRoomCount()
                ? areas.getRoomPosition(payload.room()) : null;
        if (spawn == null) {
            sp.displayClientMessage(
                    Component.translatable("message.noellesroles.return_vigilante.spawn_failed")
                            .withStyle(ChatFormatting.RED), true);
            component.setAwaitingPick(false);
            return;
        }

        // 确认选择后才真正消耗次数与冷却；取消或无效房间都不会消耗。
        component.consumeSkill(sp, SKILL_ID);
        GameUtils.revivePlayer(sp, spawn.x, spawn.y + 1.0D, spawn.z);
        RoleUtils.changeRole(sp, TMMRoles.VIGILANTE, true, false, false, false, true);
        RoleUtils.sendWelcomeAnnouncement(sp, TMMRoles.VIGILANTE);
        component.markReborn(sp);
        SkillMotion.play(sp, Gesture.RISE);
        broadcastRebirth(sp);
    }

    /** 附魂页面回传：只有点击了仍可附身的玩家才会扣次数与冷却。 */
    public static void handlePossessChoice(ServerPlayer sp, ReturnVigilantePossessC2SPacket payload) {
        if (sp == null || sp.level().isClientSide()) return;
        ReturnVigilantePlayerComponent component = ReturnVigilantePlayerComponent.KEY.get(sp);
        if (!component.isAwaitingPossessPick()) return;
        component.setAwaitingPossessPick(false);
        if (payload.cancel()) return;

        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(sp.level());
        if (!game.isRunning() || !game.isRole(sp, ModRoles.RETURN_VIGILANTE)) return;
        if (!component.canUsePossessSkill(sp)) return;

        UUID targetUuid = payload.target();
        if (targetUuid == null || targetUuid.equals(sp.getUUID())) return;
        if (!(sp.serverLevel().getPlayerByUUID(targetUuid) instanceof ServerPlayer target)
                || !GameUtils.isPlayerAliveAndSurvival(target)) return;
        if (!component.possess(sp, targetUuid)) return;
        component.consumeSkill(sp, POSSESS_SKILL_ID);
    }

    /** 全场播报与音效：播报写法参考起义军修饰符，不套用广播员前缀。 */
    private static void broadcastRebirth(ServerPlayer sp) {
        Component content = Component.translatable("message.noellesroles.return_vigilante.reborn")
                .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD);
        if (sp.getServer() == null) return;
        for (ServerPlayer player : sp.getServer().getPlayerList().getPlayers()) {
            ServerPlayNetworking.send(player, new BroadcastMessageS2CPacket(content));
            player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.EVOKER_PREPARE_SUMMON, SoundSource.MASTER, 1.0f, 1.0f);
        }
    }
}
