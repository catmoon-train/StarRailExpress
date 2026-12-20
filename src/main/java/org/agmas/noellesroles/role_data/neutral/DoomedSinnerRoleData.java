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

package org.agmas.noellesroles.role_data.neutral;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.replay.TimelineReplayEvent;
import io.wifi.starrailexpress.api.replay.ReplayEventTypes;
import io.wifi.starrailexpress.cca.PlayerBodyEntityComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import io.wifi.starrailexpress.event.ShouldGiveKillerBalance;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.api.replay.GameReplayUtils;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMEntities;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.events.ModifierAssigned;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.content.entity.DoomedSinnerBodyEntity;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModEntities;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.packet.BroadcastMessageS2CPacket;
import org.agmas.noellesroles.packet.DoomedSinnerFateRevealS2CPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import java.util.*;

public class DoomedSinnerRoleData extends SimpleRoleData {



    // ── 死亡事件监听：累积死因 / 安排复活 ───────────────────────────
    static {
        OnPlayerDeathWithKiller.EVENT.register((player, killer, deathReason) -> {
            if (!(player instanceof ServerPlayer)) {
                return;
            }
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
            if (!gameWorld.isRunning()) {
                return;
            }
            // 已进入胜利结算流程（STOPPING）后发生的死亡不再推进胜利进度
            if (isGameInSettlement(gameWorld)) {
                return;
            }
            if (!gameWorld.isRole(player, ModRoles.DOOMED_SINNER)) {
                return;
            }
            DoomedSinnerRoleData data = RoleData.getNullable(DoomedSinnerRoleData.class, player);
            if (data != null) {
                data.onDeath(deathReason);
            }
        });
        ModifierAssigned.EVENT.register((player, modifier) -> {
            if (modifier.equals(SEModifiers.REFUGEE) && player instanceof ServerPlayer serverPlayer) {
                removeRefugeeIfDoomedSinner(serverPlayer);
            }
        });
    }

    /**
     * 对局是否已经结束并进入胜利结算流程。
     *
     * <p>结算阶段（{@code GameStatus.STOPPING}）里 {@code isRunning()} 仍为真，
     * 因此罪人必须额外判断结算状态，避免在结算里的死亡继续累积胜利进度。</p>
     */
    public static boolean isGameInSettlement(SREGameWorldComponent gameWorld) {
        return gameWorld != null
                && gameWorld.getGameStatus() == SREGameWorldComponent.GameStatus.STOPPING;
    }

    /**
     * 该死因是否属于「不允许累积胜利进度」的死因：
     * 退出游戏（掉入后室）与挂机死亡。这类死亡会直接彻底死亡且不推进进度。
     */
    public static boolean isProgresslessDeathReason(ResourceLocation deathReason) {
        return GameConstants.DeathReasons.DISCONNECT.equals(deathReason)
                || GameConstants.DeathReasons.DEATH_AFK.equals(deathReason);
    }

    private static final Item[] FALSE_DEATH_REASON_REWARDS = {
            ModItems.FAKE_KNIFE,
            ModItems.FAKE_REVOLVER,
            ModItems.FAKE_BAT,
            ModItems.FAKE_CROWBAR,
            ModItems.FAKE_LOCKPICK
    };


    /** 已累积的不同死因（胜利进度）。 */
    private final Set<ResourceLocation> distinctReasons = new LinkedHashSet<>();
    /** 每种死因死亡次数（用于「同一死因 3 次彻底死亡」判定）。 */
    private final Map<ResourceLocation, Integer> reasonCounts = new HashMap<>();
    /** 待消失的尸体：实体 UUID -> 剩余 tick。 */
    private final Map<UUID, Integer> corpseTimers = new HashMap<>();

    /** 需要达成的不同死因数量。 */
    public int requiredReasons = 5;

    /** 自己的房间锚点（复活点）。 */
    private boolean roomCaptured = false;
    private double roomX, roomY, roomZ;
    /** 进入运行后用于让坐标稳定的延迟计数。 */
    private int roomCaptureDelay = 0;

    /** 复活调度。 */
    private boolean pendingRevive = false;
    private int reviveDelay = 0;

    /** 复活入口被其它机制否决时的重试间隔（tick）。 */
    private static final int REVIVE_RETRY_DELAY = 20;

    /** 是否已彻底死亡（达成同一死因 3 次）。 */
    private boolean permanentlyDead = false;

    public DoomedSinnerRoleData(RoleDataContext context) {
        super(context);
    }



    // ── 生命周期 ──────────────────────────────────────────────────

    @Override
    public void init() {
        distinctReasons.clear();
        reasonCounts.clear();
        corpseTimers.clear();
        roomCaptured = false;
        roomCaptureDelay = 0;
        pendingRevive = false;
        reviveDelay = 0;
        permanentlyDead = false;
        if (player.level() instanceof ServerLevel) {
            int totalPlayers = SREGameWorldComponent.KEY.get(player.level()).getPlayerCount();
            requiredReasons = computeRequiredReasons(totalPlayers);
            if (player instanceof ServerPlayer serverPlayer) {
                removeRefugeeModifier(serverPlayer);
            }
        }
        sync();
    }

    @Override
    public void clear() {
        init();
    }

    /** 不同死因目标数量：&lt;=16 人为下限，&gt;=32 人为上限，中间线性插值。 */
    public static int computeRequiredReasons(int totalPlayers) {
        NoellesRolesConfig config = NoellesRolesConfig.HANDLER.instance();
        int min = Math.max(1, config.doomedSinnerMinReasons);
        int max = Math.max(min, Math.min(config.doomedSinnerMaxReasons, 8));
        if (totalPlayers <= 16) {
            return min;
        }
        if (totalPlayers >= 32) {
            return max;
        }
        double t = (totalPlayers - 16) / (32.0 - 16.0);
        return Math.max(min, Math.min(max, (int) Math.round(min + t * (max - min))));
    }

    // ── 死亡处理 ──────────────────────────────────────────────────

    /**
     * 玩家真正死亡时（已进入旁观）调用。根据死因决定彻底死亡或安排复活。
     */
    private void onDeath(ResourceLocation deathReason) {
        if (deathReason == null) {
            deathReason = GameConstants.DeathReasons.GENERIC;
        }
        if (permanentlyDead) {
            return;
        }
        NoellesRolesConfig config = NoellesRolesConfig.HANDLER.instance();
        // 0) 退出游戏（掉入后室）与挂机死亡：直接彻底死亡，不累积胜利进度、也不计入死因次数
        if (isProgresslessDeathReason(deathReason)) {
            permanentlyDead = true;
            broadcastPermanentDeath(deathReason);
            sync();
            return;
        }

        int newCount = reasonCounts.getOrDefault(deathReason, 0) + 1;
        reasonCounts.put(deathReason, newCount);
        boolean isNewReason = distinctReasons.add(deathReason);
        if (isNewReason && player instanceof ServerPlayer serverPlayer) {
            grantRandomFalseItem(serverPlayer);
        }

        // 1) 达成不同死因数量 -> 立即独立胜利
        if (isNewReason && distinctReasons.size() >= requiredReasons
                && player.level() instanceof ServerLevel serverLevel) {
            announceProgress(deathReason, true);
            sync();
            RoleUtils.customWinnerWin(serverLevel, GameUtils.WinStatus.CUSTOM,
                    ModRoles.DOOMED_SINNER_ID.getPath(),
                    OptionalInt.of(ModRoles.DOOMED_SINNER.color()));
            return;
        }

        // 2) 同一死因达到上限 -> 彻底死亡（保留普通尸体）
        if (newCount >= Math.max(2, config.doomedSinnerSamePermanentCount)) {
            permanentlyDead = true;
            broadcastPermanentDeath(deathReason);
            sync();
            return;
        }

        // 3) 非彻底死亡 -> 标记尸体定时消失，安排回房间复活
        trackFreshCorpse();
        pendingRevive = true;
        reviveDelay = 2;
        announceProgress(deathReason, false);
        sync();
    }

    /** 找到本玩家刚生成的尸体，加入定时消失列表。 */
    private void trackFreshCorpse() {
        if (!(player.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        int despawnTicks = Math.max(20, NoellesRolesConfig.HANDLER.instance().doomedSinnerCorpseDespawnSeconds * 20);
        for (PlayerBodyEntity body : serverLevel.getEntities(TMMEntities.PLAYER_BODY,
                b -> player.getUUID().equals(b.getPlayerUuid()))) {
            PlayerBodyEntity trackedBody = ensureDoomedSinnerBody(body);
            corpseTimers.putIfAbsent(trackedBody.getUUID(), despawnTicks);
        }
    }

    private PlayerBodyEntity ensureDoomedSinnerBody(PlayerBodyEntity body) {
        if (body instanceof DoomedSinnerBodyEntity) {
            PlayerBodyEntityComponent.KEY.get(body).isFakeBody = true;
            PlayerBodyEntityComponent.KEY.get(body).sync();
            return body;
        }
        if (!(body.level() instanceof ServerLevel serverLevel)) {
            return body;
        }
        DoomedSinnerBodyEntity doomedBody = ModEntities.DOOMED_SINNER_BODY.create(serverLevel);
        if (doomedBody == null) {
            return body;
        }

        doomedBody.setPlayerUuid(body.getPlayerUuid());
        doomedBody.moveTo(body.getX(), body.getY(), body.getZ(), body.getYRot(), body.getXRot());
        doomedBody.setYRot(body.getYRot());
        doomedBody.setYHeadRot(body.getYHeadRot());
        doomedBody.yBodyRot = body.yBodyRot;
        doomedBody.yBodyRotO = body.yBodyRotO;
        if (body.getAttribute(Attributes.SCALE) != null && doomedBody.getAttribute(Attributes.SCALE) != null) {
            doomedBody.getAttribute(Attributes.SCALE).setBaseValue(body.getAttributeValue(Attributes.SCALE));
        }
        doomedBody.setCorrupted(body.isCorrupted());

        CompoundTag bodyTag = new CompoundTag();
        PlayerBodyEntityComponent.KEY.get(body).writeToNbtFromBody(bodyTag, serverLevel.registryAccess());
        PlayerBodyEntityComponent doomedComponent = PlayerBodyEntityComponent.KEY.get(doomedBody);
        doomedComponent.readFromNbtFromBody(bodyTag, serverLevel.registryAccess());
        doomedComponent.isFakeBody = true;
        doomedComponent.playerRole = ModRoles.DOOMED_SINNER_ID;

        serverLevel.addFreshEntity(doomedBody);
        doomedComponent.sync();
        body.discard();
        return doomedBody;
    }

    // ── 每 tick ───────────────────────────────────────────────────

    @Override
    public void serverTick() {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRole(player, ModRoles.DOOMED_SINNER)) {
            return;
        }
        if (!gameWorld.isRunning()) {
            return;
        }
        removeRefugeeModifier(serverPlayer);

        // 尸体定时消失（无论存活与否都要推进）
        tickCorpses();

        // 复活调度（在旁观状态下执行）
        if (pendingRevive) {
            reviveDelay--;
            if (reviveDelay <= 0) {
                doRevive(serverPlayer);
            }
            return;
        }

        // 以下仅在存活时执行
        if (!GameUtils.isPlayerAliveAndSurvival(player)) {
            return;
        }

        // 捕获房间锚点（进入存活状态后等待坐标稳定再记录）
        if (!roomCaptured) {
            roomCaptureDelay++;
            if (roomCaptureDelay >= 40) {
                roomX = serverPlayer.getX();
                roomY = serverPlayer.getY();
                roomZ = serverPlayer.getZ();
                roomCaptured = true;
                sync();
            }
        }
    }

    private void tickCorpses() {
        if (corpseTimers.isEmpty() || !(player.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        // 快照迭代：尸体消散可能重入，写入方 trackFreshCorpse() 会改本 map。
        for (var entry : new ArrayList<>(corpseTimers.entrySet())) {
            int remaining = entry.getValue() - 1;
            if (remaining <= 0) {
                Entity body = serverLevel.getEntity(entry.getKey());
                if (body != null) {
                    body.discard();
                }
                corpseTimers.remove(entry.getKey(), entry.getValue());
            } else {
                entry.setValue(remaining);
            }
        }
    }

    /** 在自己的房间复活（不是真正死亡时）。 */
    private void doRevive(ServerPlayer serverPlayer) {
        pendingRevive = false;
        if (permanentlyDead) {
            return;
        }
        if (!serverPlayer.isSpectator()) {
            return;
        }
        double x = roomCaptured ? roomX : serverPlayer.getX();
        double y = roomCaptured ? roomY : serverPlayer.getY();
        double z = roomCaptured ? roomZ : serverPlayer.getZ();
        GameUtils.revivePlayer(serverPlayer, x, y, z);
        if (serverPlayer.isSpectator()) {
            // 复活入口被其它机制否决时（例如布袋鬼里世界判死封禁、法令禁止复活）不能静默吞掉这次复活，
            // 否则罪人会出现「换了皮肤却一直留在旁观」的卡死状态。保留待复活状态并延后重试。
            pendingRevive = true;
            reviveDelay = REVIVE_RETRY_DELAY;
            return;
        }
        GameUtils.teleportToRandomRoom(serverPlayer);
        applyRandomPlayerSkin(serverPlayer);
        int invincibleTicks = Math.max(0,
                NoellesRolesConfig.HANDLER.instance().doomedSinnerReviveInvincibleSeconds * 20);
        if (invincibleTicks > 0) {
            serverPlayer
                    .addEffect(new MobEffectInstance(ModEffects.INVINCIBLE, invincibleTicks, 0, false, false, false));
        }
        serverPlayer.playNotifySound(SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.PLAYERS, 0.8f, 1.4f);
        sync();
    }

    // ── 技能 ──────────────────────────────────────────────────────

    /**
     * 技能 1「命运的启示」：近距离查看目标最近 3 次杀人方式，打开 GUI。
     *
     * @return 是否成功施放（决定是否进入冷却）。
     */
    public static boolean revealFate(ServerPlayer caster, ServerPlayer target) {
        if (target == null || target == caster) {
            caster.displayClientMessage(Component.translatable("message.noellesroles.doomed_sinner.no_target")
                    .withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        double range = NoellesRolesConfig.HANDLER.instance().doomedSinnerRevealRange;
        if (caster.distanceTo(target) > range) {
            caster.displayClientMessage(Component.translatable("message.noellesroles.doomed_sinner.too_far")
                    .withStyle(ChatFormatting.GRAY), true);
            return false;
        }

        List<String> methods = recentKillMethods(target.getUUID(), 3);
        ServerPlayNetworking.send(caster,
                new DoomedSinnerFateRevealS2CPacket(target.getGameProfile().getName(), methods));
        caster.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8f, 1.2f);
        return true;
    }

    private static void applyRandomPlayerSkin(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        boolean morphed = io.wifi.starrailexpress.morph.MorphApi.morphToRandomPlayer(player,
                candidate -> !candidate.getUUID().equals(player.getUUID()));
        if (!morphed) {
            return;
        }
        java.util.UUID skinUuid = io.wifi.starrailexpress.morph.MorphApi.getAppearance(player).targetPlayer();
        Player skinTarget = skinUuid == null ? null : level.getPlayerByUUID(skinUuid);
        SRE.REPLAY_MANAGER.recordCustomEvent(
                Component.translatable("replay.event.doomed_sinner.change_skin",
                        GameReplayUtils.getReplayPlayerDisplayText(player, true),
                        skinTarget != null ? GameReplayUtils.getReplayPlayerDisplayText(skinTarget, true)
                                : Component.literal("<???>")));
    }

    private static void grantRandomFalseItem(ServerPlayer player) {
        if (FALSE_DEATH_REASON_REWARDS.length == 0) {
            return;
        }
        Item item = FALSE_DEATH_REASON_REWARDS[player.getRandom().nextInt(FALSE_DEATH_REASON_REWARDS.length)];
        RoleUtils.insertStackInFreeSlot(player, new ItemStack(item));
    }

    private static void removeRefugeeIfDoomedSinner(ServerPlayer player) {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld != null && gameWorld.isRole(player, ModRoles.DOOMED_SINNER)) {
            removeRefugeeModifier(player);
        }
    }

    private static void removeRefugeeModifier(ServerPlayer player) {
        WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(player.level());
        if (modifiers != null && modifiers.isModifier(player.getUUID(), SEModifiers.REFUGEE)) {
            modifiers.removeModifier(player.getUUID(), SEModifiers.REFUGEE);
        }
    }

    /** 从回放记录中读取目标最近 N 次的杀人方式（死因 ResourceLocation 字符串）。 */
    public static List<String> recentKillMethods(UUID targetUuid, int limit) {
        List<String> result = new ArrayList<>();
        if (SRE.REPLAY_MANAGER == null) {
            return result;
        }
        List<TimelineReplayEvent> events = SRE.REPLAY_MANAGER.getEventsByPlayer(targetUuid);
        events.stream()
                .filter(e -> e.eventType() == ReplayEventTypes.EventType.PLAYER_KILL)
                .filter(e -> e.details() instanceof ReplayEventTypes.PlayerKillDetails d
                        && targetUuid.equals(d.killerUuid()))
                .sorted(Comparator.comparingLong(TimelineReplayEvent::timestamp).reversed())
                .limit(limit)
                .forEach(e -> result
                        .add(((ReplayEventTypes.PlayerKillDetails) e.details()).deathReason().toString()));
        return result;
    }

    /**
     * 技能 2「重启」：随机挑选一种死因进行死亡脱离 —— 回到房间、短暂无敌，
     * 不记录死亡、不推进胜利进度、不触发死亡判定。
     *
     * @return 是否成功施放（决定是否进入冷却）。
     */
    public static boolean reboot(ServerPlayer caster) {
        DoomedSinnerRoleData component = RoleData.getNullable(DoomedSinnerRoleData.class, caster);
        if (!RoleData.isAttached(component))
            return false;
        if (component.permanentlyDead || !GameUtils.isPlayerAliveAndSurvival(caster)) {
            return false;
        }
        double x = component.roomCaptured ? component.roomX : caster.getX();
        double y = component.roomCaptured ? component.roomY : caster.getY();
        double z = component.roomCaptured ? component.roomZ : caster.getZ();
        caster.teleportTo(x, y, z);
        int invincibleTicks = Math.max(20,
                NoellesRolesConfig.HANDLER.instance().doomedSinnerReviveInvincibleSeconds * 20);
        caster.addEffect(new MobEffectInstance(ModEffects.INVINCIBLE, invincibleTicks, 0, false, false, false));
        caster.playNotifySound(SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.PLAYERS, 1.0f, 0.8f);

        ResourceLocation randomReason = pickRandomDeathReason(caster);
        caster.displayClientMessage(Component.translatable("message.noellesroles.doomed_sinner.reboot",
                Component.translatable(deathReasonKey(randomReason))).withStyle(ChatFormatting.LIGHT_PURPLE), true);
        return true;
    }

    private static ResourceLocation pickRandomDeathReason(ServerPlayer caster) {
        List<ResourceLocation> reasons = new ArrayList<>(GameConstants.DeathReasons.getConstantDeathReasons());
        if (reasons.isEmpty()) {
            return GameConstants.DeathReasons.GENERIC;
        }
        int index = caster.getRandom().nextInt(reasons.size());
        return reasons.get(index);
    }

    public static String deathReasonKey(ResourceLocation reason) {
        return "death_reason." + reason.getNamespace() + "." + reason.getPath();
    }

    // ── 消息 ──────────────────────────────────────────────────────

    private void announceProgress(ResourceLocation deathReason, boolean isWin) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        Component reasonText = Component.translatable(deathReasonKey(deathReason));
        if (isWin) {
            serverPlayer.displayClientMessage(Component.translatable(
                    "message.noellesroles.doomed_sinner.final_reason", reasonText,
                    distinctReasons.size(), requiredReasons).withStyle(ChatFormatting.GOLD), true);
        } else {
            serverPlayer.displayClientMessage(Component.translatable(
                    "message.noellesroles.doomed_sinner.reborn", reasonText,
                    distinctReasons.size(), requiredReasons).withStyle(ChatFormatting.DARK_PURPLE), true);
        }
    }

    private void broadcastPermanentDeath(ResourceLocation deathReason) {
        if (!(player.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        Component message = Component.translatable("message.noellesroles.doomed_sinner.perish",
                player.getDisplayName(), Component.translatable(deathReasonKey(deathReason)))
                .withStyle(ChatFormatting.DARK_RED);
        for (ServerPlayer p : serverLevel.players()) {
            p.playNotifySound(SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 0.5F, 1.3F);
            ServerPlayNetworking.send(p, new BroadcastMessageS2CPacket(message));
        }
        SRE.REPLAY_MANAGER.recordCustomEvent(
                Component.translatable("replay.event.doomed_sinner.real_dead",
                        GameReplayUtils.getReplayPlayerDisplayText(player, true)));
    }

    // ── 胜利判定（供 CustomWinnerClass 调用） ──────────────────────

    public static boolean checkDoomedSinnerVictory(ServerLevel serverLevel) {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverLevel);
        for (ServerPlayer player : serverLevel.players()) {
            if (!gameWorld.isRole(player, ModRoles.DOOMED_SINNER)) {
                continue;
            }
            DoomedSinnerRoleData component = RoleData.getNullable(DoomedSinnerRoleData.class, player);
            if (!RoleData.isAttached(component))
                continue;
            if (!component.permanentlyDead
                    && component.requiredReasons > 0
                    && component.distinctReasons.size() >= component.requiredReasons) {
                RoleUtils.customWinnerWin(serverLevel, GameUtils.WinStatus.CUSTOM,
                        ModRoles.DOOMED_SINNER_ID.getPath(),
                        OptionalInt.of(ModRoles.DOOMED_SINNER.color()));
                return true;
            }
        }
        return false;
    }

    // ── 复活放行查询（供会封禁复活入口的机制调用） ────────────────

    /**
     * 该玩家是否仍应按「宿命的罪人」自身规则复活（尚未达成同一死因 3 次的彻底死亡）。
     *
     * <p>罪人的复活时机与次数由本职业自行结算，因此在其它机制封禁复活入口时
     * （例如布袋鬼里世界自然结束的判死是终局死亡，除颤器、搭档复活与回光返照都不再放行），
     * 只要没达成彻底死亡规则，罪人依旧应当回到房间复活。</p>
     *
     * @param player 待检查的玩家
     * @return 该玩家是宿命的罪人且尚未彻底死亡时返回 {@code true}
     */
    public static boolean canStillReviveByOwnRules(Player player) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return false;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (gameWorld == null || !gameWorld.isRunning()
                || !gameWorld.isRole(serverPlayer, ModRoles.DOOMED_SINNER)) {
            return false;
        }
        DoomedSinnerRoleData data = RoleData.getNullable(DoomedSinnerRoleData.class, serverPlayer);
        return data != null && !data.permanentlyDead;
    }

    // ── 序列化（仅同步，不持久化） ────────────────────────────────

    @Override
    public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("Required", requiredReasons);
        tag.putBoolean("Dead", permanentlyDead);
        ListTag reasonList = new ListTag();
        for (ResourceLocation reason : distinctReasons) {
            reasonList.add(StringTag.valueOf(reason.toString()));
        }
        tag.put("Reasons", reasonList);
    }

    @Override
    public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        requiredReasons = tag.getInt("Required");
        permanentlyDead = tag.getBoolean("Dead");
        distinctReasons.clear();
        if (tag.contains("Reasons", Tag.TAG_LIST)) {
            ListTag reasonList = tag.getList("Reasons", Tag.TAG_STRING);
            for (Tag t : reasonList) {
                ResourceLocation reason = ResourceLocation.tryParse(t.getAsString());
                if (reason != null) {
                    distinctReasons.add(reason);
                }
            }
        }
    }



    // ── 客户端读取（HUD） ─────────────────────────────────────────

    public int getDistinctCount() {
        return distinctReasons.size();
    }

    public boolean isPermanentlyDead() {
        return permanentlyDead;
    }

    public boolean shouldSuppressKillerReward() {
        return !permanentlyDead;
    }

    public static void registerEvents() {
        ShouldGiveKillerBalance.EVENT.register((victim, killer, deathReason) -> {
            if (victim instanceof ServerPlayer serverVictim) {
                SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverVictim.level());
                if (gameWorld.isRole(serverVictim, ModRoles.DOOMED_SINNER)) {
                    if (RoleData.test(DoomedSinnerRoleData.class, serverVictim, DoomedSinnerRoleData::shouldSuppressKillerReward)) {
                        return TrueFalseResult.FALSE;
                    }
                }
            }
            return TrueFalseResult.PASS;
        });
    }
}
