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

package pro.fazeclan.river.stupid_express.modifier.refugee.cca;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.compat.TrainVoicePlugin;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.funny.SREDarkRoleGameMode;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.network.RemoveStatusBarPayload;
import io.wifi.starrailexpress.network.TriggerStatusBarPayload;
import io.wifi.starrailexpress.util.SRENetworkMessageUtils;
import net.fabricmc.api.EnvType;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.utils.ReplayEventLog;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.component.DeathPenaltyComponent;
import org.agmas.noellesroles.game.modifier.refugee.LooseEndSpectatorRules;
import org.agmas.noellesroles.component.DefibrillatorComponent;
import org.agmas.noellesroles.content.item.GroselleJourneyManager;
import org.agmas.noellesroles.game.command_block.CommandBlockDirector;
import org.agmas.noellesroles.game.roles.innocence.fool.TarotAssemblyManager;
import org.agmas.noellesroles.game.roles.killer.warlock.WarlockDomainManager;
import org.agmas.noellesroles.role_data.neutral.MonokumaRoleData;
import org.agmas.noellesroles.game.moment.MomentManager;
import org.agmas.noellesroles.game.moment.MomentType;
import org.agmas.noellesroles.role_data.neutral.AmonRoleData;
import org.agmas.noellesroles.role_data.neutral.CockroachRoleData;
import org.agmas.noellesroles.api.time.TimeRewind;
import org.agmas.noellesroles.api.time.TimeRewindAreaResult;
import org.agmas.noellesroles.api.time.TimeRewindAreaSnapshot;
import org.agmas.noellesroles.api.time.TimeRewindResult;
import org.agmas.noellesroles.api.time.TimeRewindSnapshot;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModEventsRegister;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.bouns.BounsRoles;
import org.agmas.noellesroles.utils.MCItemsUtils;
import org.agmas.noellesroles.utils.RoleUtils;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import org.ladysnake.cca.api.v3.util.CheckEnvironment;
import pro.fazeclan.river.stupid_express.StupidExpress;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

public class RefugeeComponent implements AutoSyncedComponent, ServerTickingComponent, ClientTickingComponent {
    /** 亡命徒时刻基础持续时间（90 秒）。 */
    public static final int LOOSE_END_DURATION_TICKS = 90 * 20;
    /** 亡命徒每击杀一人增加的持续时间（5 秒）。 */
    public static final int LOOSE_END_KILL_BONUS_TICKS = 5 * 20;

    public static final ComponentKey<RefugeeComponent> KEY = ComponentRegistry.getOrCreate(
            StupidExpress.id("refugee"),
            RefugeeComponent.class);

    public HashMap<UUID, PlayerStatsBeforeRefugee> players_stats = new HashMap<>();
    /** Full snapshots replacing the old partial loose-end rewind. */
    private final HashMap<UUID, TimeRewindSnapshot> playerTimeRewindSnapshots = new HashMap<>();
    /** 阿蒙专用兜底节点：完整回溯失败时也不能丢失服务端职业数据。 */
    private final HashMap<UUID, CompoundTag> suspendedAmons = new HashMap<>();
    private TimeRewindAreaSnapshot areaTimeRewindSnapshot;
    private final Level level;

    @Override
    public boolean shouldSyncWith(ServerPlayer sp) {
        return true;
    }

    public void clear() {
        this.pendingRevivals.clear();
        this.pendingWho = null;
        this.isPendingRestore = false;
        this.players_stats.clear();
        this.playerTimeRewindSnapshots.clear();
        this.suspendedAmons.clear();
        this.areaTimeRewindSnapshot = null;
    }

    public List<RefugeeData> getPendingRevivals() {
        return pendingRevivals;
    }

    private final List<RefugeeData> pendingRevivals = new ArrayList<>();
    public boolean isAnyRevivals = false;
    public boolean isPendingRestore = false;
    private Player pendingWho = null;

    /**
     * 触发（最近一次复活成）亡命徒时刻的那名亡命徒 UUID：收尾看门狗只判定他一个人，
     * 不遍历全场玩家（见 {@link #ensureDesperadoMomentEnds()}）。
     */
    private UUID lastLooseEndId = null;

    public RefugeeComponent(Level level) {
        this.level = level;
    }

    @Override
    public void serverTick() {
        if (isPendingRestore) {
            isPendingRestore = false;
            afterLooseEndTryRestore(pendingWho);
        }
        // 亡命徒时刻收尾看门狗：亡命徒职业被转职 / 替换后仍能按时结束时刻。
        ensureDesperadoMomentEnds();

        if (level instanceof ServerLevel serverLevel) {
            LooseEndSpectatorRules.tick(serverLevel, isAnyRevivals);
        }
        if (pendingRevivals.isEmpty()) {
            return;
        }
        boolean shouldSync = false;

        long currentTime = level.getGameTime();
        boolean timeFrozen = SREGameTimeComponent.KEY.get(level).timeFrozen;
        for (RefugeeData data : new ArrayList<>(pendingRevivals)) {
            final var player = level.getPlayerByUUID(data.uuid);
            if (player == null) {
                data.isDead = true;
                continue;
            }
            if (GameUtils.isPlayerAliveAndSurvival(player) && !data.isRevive) {
                data.isDead = true;
                continue;
            }
            if (DefibrillatorComponent.KEY.get(player).isReviving()) {
                data.isDead = true;
                continue;
            }
            if (timeFrozen) {
                if (data.isRevive) {
                    data.looseEndEndTime += 1;
                } else {
                    data.revivalTime += 1;
                }
                continue;
            }
            if (!data.isRevive && currentTime >= data.revivalTime) {
                if (org.agmas.noellesroles.game.roles.innocence.decree.DecreeService.blocksRevival(player)) continue;
                reviveLooseEnd(data);
                data.isRevive = true;
            }
            if (data.isRevive && !data.isDead && currentTime >= data.getLooseEndEndTime()) {
                data.isDead = true;
                {
                    if (player.getUUID().equals(data.uuid)) {
                        if (GameUtils.isPlayerAliveAndSurvival(player)) {
                            GameUtils.killPlayer(player, true, null, StupidExpress.id("loose_end"), true);
                            break;
                        }
                    }
                }
            }
        }
        AtomicBoolean anyOneRemoved = new AtomicBoolean(false);
        pendingRevivals.removeIf((data) -> {
            if (data.isDead) {
                anyOneRemoved.set(true);
                return true;
            }
            return false;
        });
        shouldSync = anyOneRemoved.get() || anyOneRemoved.get();
        // 每600 tick（30秒）发送一次倒计时提示
        if (currentTime % 600 == 0) {
            sendCountdownMessages();
            shouldSync = true;
        }
        if (shouldSync) {
            sync();
        }
    }

    private void sendCountdownMessages() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }

        long currentTime = level.getGameTime();
        for (RefugeeData data : pendingRevivals) {
            ServerPlayer player = serverLevel.getServer().getPlayerList().getPlayer(data.uuid);
            if (player == null) {
                continue;
            }

            long ticksRemaining = data.revivalTime - currentTime;
            int secondsRemaining = (int) ((ticksRemaining + 19) / 20);

            // 只在特定时间点发送消息（60秒、30秒、10秒）
            if (secondsRemaining == 60 || secondsRemaining == 30 || secondsRemaining == 10) {
                player.sendSystemMessage(
                        Component.translatable("hud.stupid_express.refugee.countdown", secondsRemaining), true);
            }
        }
    }

    public void sync() {
        KEY.sync(this.level);
    }

    private static int lastTime = -1;

    private void reviveLooseEnd(RefugeeData data) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        ServerPlayer player = serverLevel.getServer().getPlayerList().getPlayer(data.uuid);
        if (player == null) {
            return; // Player is offline
        }
        // 布袋鬼判死是终局死亡：亡命徒的群体复活也不能把标记目标拉回来。
        if (org.agmas.noellesroles.game.roles.killer.ma_chen_xu.SackGhostItems.isFinalDeath(player)) {
            data.isDead = true;
            return;
        }

        var i = GameUtils.roomToPlayer.get(data.uuid);
        if (i == null) {
            i = 1;
        }
        MonokumaRoleData monokumaData = io.wifi.starrailexpress.api.data.RoleData.getNullable(MonokumaRoleData.class,
                player);
        if (monokumaData != null) {
            monokumaData.clear();
        }
        WorldModifierComponent.KEY.get(player.serverLevel()).removeModifier(data.uuid, SEModifiers.REFUGEE);

        final var areasWorldComponent = AreasWorldComponent.KEY.get(serverLevel);
        // 出生点房间统一解析：训练场假人是它的初始点位；旧存档没有登记坐标时仍回退房间锚点。
        Vec3 roomPosition = GameUtils.getPlayerRoomSpawnPos(player);
        if (roomPosition == null) roomPosition = data.spawnPos;
        if (roomPosition == null) roomPosition = areasWorldComponent.getRoomPosition(i);
        if (roomPosition != null) {
            player.teleportTo(serverLevel, roomPosition.x, roomPosition.y, roomPosition.z, player.getYRot(),
                    player.getXRot());
        }
        SREArmorPlayerComponent armorCCA = SREArmorPlayerComponent.KEY.get(player);
        int size = serverLevel.getPlayers(GameUtils::isPlayerAliveAndSurvival).size();
        armorCCA.addArmor((Math.clamp(size / 6, 1, 3)));
        player.setGameMode(GameType.ADVENTURE);

        player.addEffect(ModEffects.of(ModEffects.SAFE_TIME, 10, 1, false, false, true));

        // 立马取消领域技能
        TarotAssemblyManager.endMeeting(serverLevel);
        GroselleJourneyManager.returnAllPlayer(serverLevel);
        WarlockDomainManager.returnAllPlayer(serverLevel);

        SREWorldBlackoutComponent.KEY.get(player.level()).triggerBlackout();
        // Remove body entity
        var bodies = serverLevel.getAllEntities();

        List<Entity> bodiesToRemove = new ArrayList<>();
        for (var body : bodies) {
            if (body instanceof PlayerBodyEntity bodyEntity) {
                if (data.uuid != null && data.uuid.equals(bodyEntity.getPlayerUuid())) {
                    bodiesToRemove.add(body);
                    break;
                }
            }
        }
        bodiesToRemove.forEach(Entity::discard);
        player.getInventory().clearContent();

        // Change role to LOOSE_END and remove REFUGEE modifier
        RoleUtils.changeRole(player, TMMRoles.LOOSE_END, false, false);
        // 记录这名亡命徒，供亡命徒时刻的收尾看门狗定位（见 ensureDesperadoMomentEnds）。
        lastLooseEndId = player.getUUID();
        SREDarkRoleGameMode.clearFollowVictory(player);
        org.agmas.noellesroles.game.modifier.refugee.RefugeeDesperadoFx.replaceStarterWeapons(player);
        org.agmas.noellesroles.game.modifier.refugee.RefugeeDesperadoFx.playSpawn(serverLevel, player);
        SRE.REPLAY_MANAGER.recordPlayerRevival(player.getUUID(), TMMRoles.LOOSE_END);

        player.updateFluidOnEyes();
        player.updateInWaterStateAndDoFluidPushing();

        RoleUtils.sendWelcomeAnnouncement(player);

        // 亡命徒复活倒计时归零时，释放鹈鹕肚子里的所有玩家
        org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager.onLastStand(serverLevel);
        org.agmas.noellesroles.role_data.neutral.RavenRoleData.onLastStand(serverLevel);

        TrainVoicePlugin.resetPlayer(player.getUUID());
        SREGameTimeComponent gameTimeComponent = SREGameTimeComponent.KEY.get(serverLevel);
        lastTime = gameTimeComponent.getTime();
        gameTimeComponent.setTime(gameTimeComponent.getTime() + LOOSE_END_DURATION_TICKS);
        long now = serverLevel.getGameTime();
        data.looseEndEndTime = now + LOOSE_END_DURATION_TICKS;
        data.looseEndTotalTicks = LOOSE_END_DURATION_TICKS;
        WorldModifierComponent worldModifierComponent = WorldModifierComponent.KEY.get(serverLevel);
        worldModifierComponent.removeModifier(player.getUUID(), SEModifiers.REFUGEE);
        // 给效果前保存状态
        if (!isAnyRevivals) {
            SavePlayersStats();
        }

        // Effects and notifications
        // 变更：亡命徒发光时间由 30s 调整为 5 分钟（300s）
        player.addEffect(new MobEffectInstance(MobEffects.GLOWING, 5 * 60 * 20, 0, false, false));
        for (final ServerPlayer p : player.getServer().getPlayerList().getPlayers()) {
            SRENetworkMessageUtils.sendSubtitle(p,
                    Component.translatable("title.stupid_express.refugee.subtlte.active")
                            .withStyle(ChatFormatting.LIGHT_PURPLE));
            SRENetworkMessageUtils.sendTitle(p,
                    Component.translatable("title.stupid_express.refugee.active").withStyle(ChatFormatting.DARK_RED));
        }
        serverLevel.players().forEach(p -> {
            ServerPlayNetworking.send(p, new TriggerStatusBarPayload("loose_end"));
            p.playNotifySound(SoundEvents.WITHER_DEATH, SoundSource.PLAYERS, 1.0f, 1.0f);
            p.addEffect(new MobEffectInstance(ModEffects.PURGATORY, LOOSE_END_DURATION_TICKS, 0, false, false));
            p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0, false, false));
            p.playNotifySound(SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 1.0f, 1.0f);

            p.displayClientMessage(Component.translatable("hud.stupid_express.refugee.revived", player.getName()),
                    true);
        });
        isAnyRevivals = true;
        // 亡命徒时刻插队：暂停其它时刻并让位（其它时刻进度冻结，音乐切换到亡命徒音乐）
        MomentManager.yieldToDesperado(serverLevel);
        // 回放记录：难民修饰符触发亡命徒时刻
        ReplayEventLog.record("replay.event.moment.refugee", ReplayEventLog.player(player));
        var gameWorldComponent = SREGameWorldComponent.KEY.get(this.level);
        // 给所有鹈鹕玩家施加技能禁用效果，持续时间与亡命徒时刻一致
        for (var p : serverLevel.players()) {
            if (GameUtils.isPlayerAliveAndSurvival(p) && gameWorldComponent.isRole(p, ModRoles.PELICAN)) {
                p.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, LOOSE_END_DURATION_TICKS, 0, false, false, true));
            }
        }
        gameWorldComponent.disableSkillsAndSync();
        this.sync();
    }

    public void SavePlayersStats() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        // 亡命徒时刻期间的死亡会推进命令方块破坏进度，回溯时要一并还原，先记录节点前的值。
        CommandBlockDirector.captureDestructionForLooseEnd();
        // 先关闭专属轮盘并返还背包，回溯节点不能保存已清理黑室或临时库存。
        org.agmas.noellesroles.game.roles.neutral.roulette_devil.RouletteDevilSessions
                .cancelAllForRefugee(serverLevel.getServer());
        List<ServerPlayer> players = serverLevel.getServer().getPlayerList().getPlayers();
        players_stats.clear();
        playerTimeRewindSnapshots.clear();
        // 先清理附着和宿主减速，避免玩家遍历顺序影响回溯快照。
        for (ServerPlayer player : players) {
            var cockroach = RoleData.getNullable(CockroachRoleData.class, player);
            if (cockroach != null) cockroach.pounce.clear(player);
        }
        suspendedAmons.clear();
        for (var player : players) {
            boolean isAlive = GameUtils.isPlayerAliveAndSurvival(player);
            if (isAlive) {
                player.stopRiding();
                player.stopSleeping();
                var ppc = SREPlayerPsychoComponent.KEY.get(player);
                if (ppc.psychoTicks > 0) {
                    ppc.stopPsychoAndRefreshPsychoCount(true);
                    ppc.sync();
                    SREPlayerShopComponent srePlayerShopComponent = SREPlayerShopComponent.KEY.get(player);
                    srePlayerShopComponent.addToBalance((int) (SREConfig.instance().psychoModePrice * 0.75));
                    srePlayerShopComponent.sync();
                }
                players_stats.put(player.getUUID(), PlayerStatsBeforeRefugee.SaveFromPlayer(player, true));
                AmonRoleData amon = RoleData.getNullable(AmonRoleData.class, player);
                if (amon != null) {
                    CompoundTag state = new CompoundTag();
                    amon.writeToRewindNbt(state, player.registryAccess());
                    suspendedAmons.put(player.getUUID(), state);
                }
                try {
                    playerTimeRewindSnapshots.put(player.getUUID(), TimeRewind.capture(player));
                } catch (RuntimeException exception) {
                    StupidExpress.LOGGER.error("Failed to capture full loose-end rewind for {}",
                            player.getScoreboardName(), exception);
                }
            }
        }
        try {
            areaTimeRewindSnapshot = TimeRewind.captureArea(serverLevel,
                    AreasWorldComponent.KEY.get(serverLevel).getPlayArea());
        } catch (RuntimeException exception) {
            areaTimeRewindSnapshot = null;
            StupidExpress.LOGGER.error("Failed to capture loose-end game-area rewind", exception);
        }
        // 所有人（含宿主）的节点保存完毕后才旁观，不能将旁观模式写进恢复节点。
        for (var player : players) {
            boolean wasAlive = GameUtils.isPlayerAliveAndSurvival(player);
            if (suspendedAmons.containsKey(player.getUUID())) {
                AmonRoleData amon = RoleData.getNullable(AmonRoleData.class, player);
                if (amon != null)
                    amon.suspendForRefugee();
            }
            // 与阿蒙一致：所有存活节点保存后才旁观，不走真正死亡和轮盘败局结算。
            org.agmas.noellesroles.game.roles.neutral.roulette_devil.RouletteDevilRole
                    .suspendForRefugee(player);
            org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladesRole
                    .suspendForRefugee(player);
            org.agmas.noellesroles.game.roles.shinjuku.ShinjukuDuel.suspendForRefugee(player);
            var cockroach = RoleData.getNullable(CockroachRoleData.class, player);
            if (cockroach != null && players_stats.containsKey(player.getUUID())) {
                cockroach.suspendForRefugee(player);
            }
            if (wasAlive) {
                // 刚被亡命徒时刻切到旁观的存活职业（阿蒙 / 轮盘恶魔 / 对立双刃 / 南方大蟑螂）：
                // 由 LooseEndSpectatorRules 统一补上死亡惩罚与耳聋 / 禁止聊天 / 禁言。
                LooseEndSpectatorRules.markSuspended(player);
            }
        }
        SREGameWorldComponent.KEY.get(level).sync();
    }

    public void LoadPlayersStats() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        TimeRewindAreaSnapshot capturedArea = areaTimeRewindSnapshot;
        areaTimeRewindSnapshot = null;
        List<ServerPlayer> players = serverLevel.getServer().getPlayerList().getPlayers();
        var gameWorldComponent = SREGameWorldComponent.KEY.get(level);
        var entities = serverLevel.getAllEntities();
        var bodies = new HashMap<UUID, PlayerBodyEntity>();
        for (var entity : entities) {
            if (entity instanceof PlayerBodyEntity body) {
                bodies.put(body.getPlayerUuid(), body);
            }
        }
        WorldModifierComponent worldModifierComponent = WorldModifierComponent.KEY.get(this.level);
        // 当前使用同步 TimeRewind.restore，无异步回调需要等待。
        // 给予 2 tick 的deathPenalty
        for (var player : players) {
            {
                if (players_stats.containsKey(player.getUUID()) ||
                        playerTimeRewindSnapshots.containsKey(player.getUUID())) {
                    var dpc = DeathPenaltyComponent.KEY.get(player);
                    if (dpc.hasPenalty()) {
                        continue;
                    }
                    dpc.setPenalty(2, true);
                }
            }
        }
        for (var player : players) {
            var ppc = SREPlayerPsychoComponent.KEY.get(player);
            if (ppc.psychoTicks > 0) {
                ppc.stopPsychoAndRefreshPsychoCount(false);
            }
            var r = gameWorldComponent.getRole(player);
            if (r != null) {
                if (r.identifier().getPath().equals(TMMRoles.LOOSE_END.identifier().getPath())
                        || r.identifier().getPath().equals(ModRoles.MONOKUMA.identifier().getPath())) {
                    continue;
                }
            }
            var data = players_stats.get(player.getUUID());
            var snapshot = playerTimeRewindSnapshots.get(player.getUUID());

            if (data != null || snapshot != null) {
                boolean wasAlive = GameUtils.isPlayerAliveAndSurvival(player);

                if (snapshot != null) {
                    PlayerStatsBeforeRefugee.invokeBeforeLoad(player);
                    TimeRewindResult result = TimeRewind.restore(player, snapshot);
                    finishLooseEndPlayer(player, r, data, wasAlive, true, result,
                            gameWorldComponent, worldModifierComponent, bodies);
                } else {
                    // Original partial rewind remains the compatibility fallback.
                    PlayerStatsBeforeRefugee.LoadToPlayer(player, data, r, this,
                            worldModifierComponent, true);
                    removeBody(player, bodies);
                }
            }
        }
        SREGameWorldComponent.getInstance(serverLevel).refreshPsychoCount(true);
        finishLooseEndRestore(serverLevel, capturedArea, bodies);
    }

    private void finishLooseEndPlayer(ServerPlayer player, io.wifi.starrailexpress.api.SRERole role,
            PlayerStatsBeforeRefugee legacyData, boolean wasAlive, boolean beforeLoadInvoked,
            TimeRewindResult result, SREGameWorldComponent gameWorldComponent,
            WorldModifierComponent worldModifierComponent, HashMap<UUID, PlayerBodyEntity> bodies) {
        boolean vanillaRestored = result.failures().stream()
                .noneMatch(failure -> failure.scope().equals("player")
                        || failure.scope().equals("vanilla")
                        || failure.scope().equals("playback"));
        if (!result.isSuccess()) {
            StupidExpress.LOGGER.warn(
                    "Loose-end rewind for {} completed with {} recoverable issue(s): {}",
                    player.getScoreboardName(), result.failures().size(), result.failures());
        }
        if (player.hasDisconnected()) {
            removeBody(player, bodies);
            return;
        }
        if (vanillaRestored) {
            if (!wasAlive) {
                {
                    if (GameUtils.shouldGiveSpectatorsDeathPenalty(player)) {
                        GameUtils.pendingReJudgeSpectatorsPenalty();
                    }
                    SRE.REPLAY_MANAGER.recordPlayerRevival(player.getUUID(), role);
                }
                player.updateFluidOnEyes();
                player.updateInWaterStateAndDoFluidPushing();
            }
            if (!gameWorldComponent.isRole(player, BounsRoles.BASEBALL_PLAYER)) {
                RoleUtils.clearAllSatisfiedItems(player, TMMItems.BAT);
            }
            player.setCamera(player);
            player.addEffect(ModEffects.of(ModEffects.SAFE_TIME, 20, 0, true, false, true));
            TrainVoicePlugin.resetPlayer(player.getUUID());
        } else if (legacyData != null) {
            PlayerStatsBeforeRefugee.LoadToPlayer(player, legacyData, role, this,
                    worldModifierComponent, !beforeLoadInvoked);
        }
        removeBody(player, bodies);
    }

    private static void removeBody(ServerPlayer player, HashMap<UUID, PlayerBodyEntity> bodies) {
        var body = bodies.remove(player.getUUID());
        if (body != null) {
            body.remove(Entity.RemovalReason.DISCARDED);
        }
    }

    private void finishLooseEndRestore(ServerLevel serverLevel,
            TimeRewindAreaSnapshot capturedArea, HashMap<UUID, PlayerBodyEntity> bodies) {
        if (capturedArea != null) {
            try {
                TimeRewindAreaResult result = TimeRewind.restoreArea(serverLevel, capturedArea);
                if (!result.isSuccess()) {
                    StupidExpress.LOGGER.warn(
                            "Loose-end area rewind completed with {} recoverable issue(s): {}",
                            result.failures().size(), result.failures());
                }
            } catch (RuntimeException exception) {
                StupidExpress.LOGGER.error("Failed to restore loose-end game-area rewind", exception);
            }
        }
        // 所有宿主及区域都已复原，再恢复阿蒙的附身/伪装/终幕表现。
        for (var entry : suspendedAmons.entrySet()) {
            ServerPlayer player = serverLevel.getServer().getPlayerList().getPlayer(entry.getKey());
            if (player == null || !SREGameWorldComponent.KEY.get(player.level()).isRole(player, ModRoles.AMON))
                continue;
            AmonRoleData amon = RoleData.getNullable(AmonRoleData.class, player);
            if (amon != null)
                amon.resumeAfterRefugee(entry.getValue());
        }
        suspendedAmons.clear();
        org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladesArena.restoreAfterRefugee(serverLevel);
        // 回溯已完成，把亡命徒时期新增的命令方块破坏进度还原回节点前的值。
        CommandBlockDirector.restoreDestructionForLooseEnd(serverLevel);
        SREGameWorldComponent.KEY.get(level).sync();
        bodies.clear();
        ModEventsRegister.reJudgeSpectatorsPenalty(level);
        this.sync();
    }

    public void onLooseEndDeath(Player who, ResourceLocation deathReason) {
        if (!(who instanceof ServerPlayer sp)) {
            return;
        }
        MCItemsUtils.clearItem(who);
        SREGameTimeComponent gameTimeComponent = SREGameTimeComponent.KEY.get(sp.level());
        gameTimeComponent.setTime(lastTime);
        var gameWorldComponent = SREGameWorldComponent.KEY.get(sp.level());
        var a = sp.getServer().getPlayerList().getPlayers().stream().anyMatch((p) -> {
            if (!GameUtils.isPlayerAliveAndSurvival(p) || p.getUUID().equals(who.getUUID())) {
                return false;
            }
            var r = gameWorldComponent.getRole(p);
            if (r != null) {
                if (r.identifier().getPath().equals(TMMRoles.LOOSE_END.identifier().getPath())) {
                    return true;
                }
            }
            return false;
        });
        if (a) {
            return;
        }

        if (deathReason.equals(GameConstants.DeathReasons.DISCONNECT)) {
            afterLooseEndTryRestore(who);
            return;
        }
        isPendingRestore = true;
        pendingWho = who;
        sp.setGameMode(GameType.SPECTATOR);
    }

    /**
     * 亡命徒时刻收尾：撤时刻、恢复技能并完成整局回溯。
     *
     * <p>
     * {@code who} 为触发本时刻的那名亡命徒，<b>允许为 {@code null}</b>——他已下线时由
     * {@link #ensureDesperadoMomentEnds()} 传入 {@code null}：此时没有可操作的玩家实体，
     * 只做「撤时刻 + 恢复技能 + 整局回溯」，玩家自身残留状态在他重连时由整局重置统一清理。
     * </p>
     */
    public void afterLooseEndTryRestore(Player who) {
        ServerPlayer sp = who instanceof ServerPlayer serverPlayer ? serverPlayer : null;
        if (who != null && sp == null) {
            return;
        }
        ServerLevel restoreLevel = sp != null ? sp.serverLevel()
                : (level instanceof ServerLevel serverLevel ? serverLevel : null);
        if (restoreLevel == null) {
            return;
        }
        final UUID whoId = sp != null ? sp.getUUID() : null;
        var gameWorldComponent = SREGameWorldComponent.KEY.get(restoreLevel);
        var a = restoreLevel.getServer().getPlayerList().getPlayers().stream().anyMatch((p) -> {
            if (!GameUtils.isPlayerAliveAndSurvival(p) || (whoId != null && p.getUUID().equals(whoId))) {
                return false;
            }
            var r = gameWorldComponent.getRole(p);
            if (r != null) {
                if (r.identifier().getPath().equals(TMMRoles.LOOSE_END.identifier().getPath())) {
                    return true;
                }
            }
            return false;
        });
        if (a) {
            return;
        }
        if (sp != null) {
            sp.setGameMode(GameType.SPECTATOR);
        }
        isAnyRevivals = false;
        StupidExpress.LOGGER.info("Try to restore player's stat");
        if (whoId != null) {
            for (var rev : this.pendingRevivals) {
                if (rev.uuid.equals(whoId)) {
                    rev.isDead = true;
                }
            }
        }
        isAnyRevivals = false;
        gameWorldComponent.enableSkillsAndSync();
        for (final ServerPlayer p : restoreLevel.getServer().getPlayerList().getPlayers()) {
            SRENetworkMessageUtils.sendTitle(p,
                    Component.translatable("title.stupid_express.refugee.died").withStyle(ChatFormatting.GOLD));
            SRENetworkMessageUtils.sendSubtitle(p,
                    Component.translatable("title.stupid_express.refugee.died.subtitle")
                            .withStyle(ChatFormatting.AQUA));
        }

        restoreLevel.getServer().getPlayerList().getPlayers().forEach((p) -> {
            ServerPlayNetworking.send(p, new RemoveStatusBarPayload("loose_end"));
            p.playNotifySound(SoundEvents.ENDER_DRAGON_DEATH, SoundSource.PLAYERS, 1.0f, 1.0f);
            p.addEffect(new MobEffectInstance(ModEffects.BLACK_MONITOR, 40, 0, false, false));
            if (p.hasEffect(ModEffects.PURGATORY)) {
                p.removeEffect(ModEffects.PURGATORY);
            }
            p.displayClientMessage(Component.translatable("gui.stupid_express.refugee.all_death"), true);
            StopSound(p, StupidExpress.SOUND_REGUGEE.getLocation(), SoundSource.AMBIENT);
        });

        LoadPlayersStats();
        // 亡命徒时刻结束（时间回溯已完成）：恢复被暂停的旧时刻与音乐
        MomentManager.resumeFromDesperado(restoreLevel);
        players_stats.clear(); // 清空玩家位置信息，避免浪费资源
        playerTimeRewindSnapshots.clear();
        areaTimeRewindSnapshot = null;
        // Penalty re-evaluation runs after every smooth player and the area have
        GameUtils.pendingReJudgeSpectatorsPenalty();
        // reached their rewind nodes.
        this.sync();
    }

    /**
     * 亡命徒时刻收尾看门狗。
     *
     * <p>
     * 正常收尾依赖「亡命徒本人死亡」这条链路：{@code OnPlayerDeath} 按<b>当前职业</b>判定是不是
     * 亡命徒，命中后才调用 {@link #onLooseEndDeath} 置位 {@link #isPendingRestore}，下一次
     * {@link #serverTick()} 再走 {@link #afterLooseEndTryRestore} 把时刻和整局回溯收干净。若那名
     * 亡命徒在时刻中被转职 / 被替换成别的职业，或者直接在时刻中断线，这条链路都不会再命中，
     * {@link #isAnyRevivals} 永远归不了 false——亡命徒时刻卡在活动栈里，其它时刻被永久暂停、
     * 技能也一直处于禁用状态。
     * </p>
     *
     * <p>
     * 这里每 2 秒（{@code 40} tick）只复查「触发本时刻的那名亡命徒」一个人
     * （{@link #lastLooseEndId}），<b>不遍历全场玩家</b>：
     * </p>
     * <ul>
     * <li>他仍在线上且当前职业仍是亡命徒 → 不管，由正常死亡 / 到点强杀的链路收尾；</li>
     * <li>他已下线 → 立刻收尾，不等重连（重连后残留状态由整局重置统一清理）；</li>
     * <li>他被转职 / 被替换成别的职业 → 先切回亡命徒，再走与正常死亡完全相同的收尾路径，
     * 令回溯时像正常流程一样跳过这名已出局的玩家。</li>
     * </ul>
     */
    private void ensureDesperadoMomentEnds() {
        if (level == null || !isAnyRevivals || isPendingRestore) {
            return;
        }
        // 每 2 秒（40 tick）复查一次，且只看持有者本人：开销与在场人数无关。
        if (level.getGameTime() % 40 != 0) {
            return;
        }
        if (!(level instanceof ServerLevel serverLevel) || lastLooseEndId == null) {
            return;
        }
        ServerPlayer who = serverLevel.getServer().getPlayerList().getPlayer(lastLooseEndId);
        if (who == null) {
            // 持有者已下线：立刻收尾，不等重连。
            afterLooseEndTryRestore(null);
            return;
        }
        var role = SREGameWorldComponent.KEY.get(serverLevel).getRole(who);
        if (role != null && role.identifier().getPath().equals(TMMRoles.LOOSE_END.identifier().getPath())) {
            // 仍是亡命徒：由正常死亡 / 到点强杀的链路自行收尾。
            return;
        }
        // 职业已被换掉：切回亡命徒后走与正常死亡完全相同的收尾路径。
        RoleUtils.changeRole(who, TMMRoles.LOOSE_END, false, false);
        afterLooseEndTryRestore(who);
    }

    public static void StopSound(ServerPlayer serverPlayer, ResourceLocation resourceLocation,
            SoundSource soundSource) {
        ClientboundStopSoundPacket clientboundStopSoundPacket = new ClientboundStopSoundPacket(resourceLocation,
                soundSource);
        serverPlayer.connection.send(clientboundStopSoundPacket);
    }

    public void addPendingRevival(UUID uuid, double x, double y, double z) {
        // 2 minutes = 120 seconds = 2400 ticks
        long revivalTime = level.getGameTime() + 2400;
        // 记录死亡时登记的出生点房间（训练场假人即初始点位），复活时不能丢弃。
        pendingRevivals.add(new RefugeeData(uuid, revivalTime, false, new Vec3(x, y, z)));
        this.sync();
    }

    /** 亡命徒击杀时延长当前亡命徒时刻及同步效果的剩余时间。 */
    public void addLooseEndTime(Player killer, int bonusTicks) {
        if (!(level instanceof ServerLevel serverLevel) || !isAnyRevivals || bonusTicks <= 0 || killer == null) {
            return;
        }
        RefugeeData target = null;
        for (RefugeeData data : pendingRevivals) {
            if (data.isRevive && !data.isDead && data.uuid.equals(killer.getUUID())) {
                target = data;
                break;
            }
        }
        if (target == null) {
            return;
        }
        long currentTime = serverLevel.getGameTime();
        long baseEnd = Math.max(target.getLooseEndEndTime(), currentTime);
        target.looseEndEndTime = baseEnd + bonusTicks;
        target.looseEndTotalTicks = Math.max(LOOSE_END_DURATION_TICKS, target.looseEndTotalTicks) + bonusTicks;

        SREGameTimeComponent gameTimeComponent = SREGameTimeComponent.KEY.get(serverLevel);
        gameTimeComponent.setTime(gameTimeComponent.getTime() + bonusTicks);

        var gameWorldComponent = SREGameWorldComponent.KEY.get(serverLevel);
        for (ServerPlayer p : serverLevel.players()) {
            MobEffectInstance purgatory = p.getEffect(ModEffects.PURGATORY);
            if (purgatory != null) {
                p.addEffect(new MobEffectInstance(ModEffects.PURGATORY, purgatory.getDuration() + bonusTicks,
                        purgatory.getAmplifier(), purgatory.isAmbient(), purgatory.isVisible()));
            }
            if (GameUtils.isPlayerAliveAndSurvival(p) && gameWorldComponent.isRole(p, ModRoles.PELICAN)) {
                MobEffectInstance skillBaned = p.getEffect(ModEffects.SKILL_BANED);
                if (skillBaned != null) {
                    p.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, skillBaned.getDuration() + bonusTicks,
                            skillBaned.getAmplifier(), skillBaned.isAmbient(), skillBaned.isVisible(),
                            skillBaned.showIcon()));
                }
            }
        }

        int bonusSeconds = Math.max(1, bonusTicks / 20);
        int remainingSeconds = (int) Math.max(0, (target.looseEndEndTime - currentTime + 19) / 20);
        killer.displayClientMessage(
                Component.translatable("hud.stupid_express.refugee.kill_bonus", bonusSeconds, remainingSeconds)
                        .withStyle(ChatFormatting.GOLD),
                true);
        org.agmas.noellesroles.game.modifier.refugee.RefugeeDesperadoFx.playKillPulse(serverLevel, killer.position());
        this.sync();
    }

    public boolean awaitingRevival(UUID uuid) {
        for (RefugeeData data : pendingRevivals) {
            if (data.uuid.equals(uuid) && !data.isRevive && !data.isDead) return true;
        }
        return false;
    }

    public long getRevivalTime(UUID uuid) {
        for (RefugeeData data : pendingRevivals) {
            if (data.uuid.equals(uuid)) {
                return data.revivalTime;
            }
        }
        return -1;
    }

    @Override
    public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }

    @Override
    public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }

    @Override
    public void writeSyncPacket(RegistryFriendlyByteBuf buf, ServerPlayer recipient) {
        CompoundTag tag = new CompoundTag();
        this.writeToSyncNbt(tag, buf.registryAccess());
        buf.writeNbt(tag);
    }

    @CheckEnvironment(EnvType.CLIENT)
    public void applySyncPacket(RegistryFriendlyByteBuf buf) {
        CompoundTag tag = buf.readNbt();
        if (tag != null) {
            this.readFromSyncNbt(tag, buf.registryAccess());
        }
    }

    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        pendingRevivals.clear();
        if (tag.contains("pending_revivals")) {
            ListTag list = tag.getList("pending_revivals", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag item = list.getCompound(i);
                Vec3 spawnPos = item.contains("spawn_x")
                        ? new Vec3(item.getDouble("spawn_x"), item.getDouble("spawn_y"), item.getDouble("spawn_z"))
                        : null;
                long revivalTime = item.getLong("revival_time");
                boolean isRevive = item.getBoolean("is_revive");
                long looseEndEndTime = item.contains("loose_end_end_time")
                        ? item.getLong("loose_end_end_time")
                        : revivalTime + LOOSE_END_DURATION_TICKS;
                int looseEndTotalTicks = item.contains("loose_end_total_ticks")
                        ? item.getInt("loose_end_total_ticks")
                        : LOOSE_END_DURATION_TICKS;
                RefugeeData data = new RefugeeData(item.getUUID("uuid"), revivalTime, isRevive, spawnPos);
                data.looseEndEndTime = looseEndEndTime;
                data.looseEndTotalTicks = Math.max(1, looseEndTotalTicks);
                pendingRevivals.add(data);
            }
        }
        isAnyRevivals = tag.getBoolean("isAnyRevivals");
    }

    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        ListTag list = new ListTag();
        for (RefugeeData data : pendingRevivals) {
            CompoundTag item = new CompoundTag();
            item.putUUID("uuid", data.uuid);
            item.putLong("revival_time", data.revivalTime);
            item.putBoolean("is_revive", data.isRevive);
            item.putLong("loose_end_end_time", data.looseEndEndTime);
            item.putInt("loose_end_total_ticks", data.looseEndTotalTicks);
            if (data.spawnPos != null) {
                item.putDouble("spawn_x", data.spawnPos.x);
                item.putDouble("spawn_y", data.spawnPos.y);
                item.putDouble("spawn_z", data.spawnPos.z);
            }

            list.add(item);
        }
        tag.put("pending_revivals", list);
        tag.putBoolean("isAnyRevivals", isAnyRevivals);
    }

    public static class RefugeeData {
        final UUID uuid;
        long revivalTime;
        long looseEndEndTime;
        int looseEndTotalTicks = LOOSE_END_DURATION_TICKS;
        /** 死亡时登记的出生点房间（训练场假人即初始点位）；旧数据可能为空。 */
        Vec3 spawnPos;

        public boolean isRevive() {
            return isRevive;
        }

        public RefugeeData setRevive(boolean revive) {
            isRevive = revive;
            return this;
        }

        public long getRevivalTime() {
            return revivalTime;
        }

        public long getLooseEndEndTime() {
            return looseEndEndTime > 0 ? looseEndEndTime : revivalTime + LOOSE_END_DURATION_TICKS;
        }

        public int getLooseEndTotalTicks() {
            return Math.max(1, looseEndTotalTicks);
        }

        public UUID getUuid() {
            return uuid;
        }

        boolean isRevive, isDead = false;

        RefugeeData(UUID uuid, long revivalTime, boolean isRevive) {
            this(uuid, revivalTime, isRevive, null);
        }

        RefugeeData(UUID uuid, long revivalTime, boolean isRevive, Vec3 spawnPos) {
            this.uuid = uuid;
            this.revivalTime = revivalTime;
            this.looseEndEndTime = revivalTime + LOOSE_END_DURATION_TICKS;
            this.looseEndTotalTicks = LOOSE_END_DURATION_TICKS;
            this.isRevive = isRevive;
            this.spawnPos = spawnPos;
        }
    }

    public void reset() {
        this.clear();
        this.isAnyRevivals = false;
        this.lastLooseEndId = null;
        this.sync();
    }

    public static void register() {
        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, sender, bound) -> {
            if (RoleUtils.isPlayerTheJob(sender, TMMRoles.LOOSE_END)
                    && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(sender))
                return false;
            return true;
        });
    }

    @Override
    public void clientTick() {
        boolean timeFrozen = SREGameTimeComponent.KEY.get(level).timeFrozen;
        if (timeFrozen) {
            for (RefugeeData data : new ArrayList<>(pendingRevivals)) {
                if (data.isRevive) {
                    data.looseEndEndTime++;
                } else {
                    data.revivalTime++;
                }
            }
        }
    }
}
