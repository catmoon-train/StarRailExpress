package io.wifi.starrailexpress.game.modes.funny.nianshou;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.AllowGameInitialize;
import io.wifi.starrailexpress.event.GameUtilityEvents;
import io.wifi.starrailexpress.event.ItemGameplayEvents;
import io.wifi.starrailexpress.game.GameConstants.DeathReasons;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** 独立春节讨伐局。模式实例由注册表共享，战斗状态仅保存在对应的服务端世界。 */
public final class SRENianShouGameMode extends GameMode {
    private static final Map<ServerLevel, NianSkinState<ServerPlayer>> SKINS = new IdentityHashMap<>();
    private final Map<ServerLevel, NianShouRound> rounds = new HashMap<>();

    static NianSkinState<ServerPlayer> skins(ServerLevel level) {
        return SKINS.computeIfAbsent(level, key -> new NianSkinState<>());
    }

    private static void leave(ServerLevel level, ServerPlayer player) {
        var skins = SKINS.get(level);
        if (skins != null) skins.close(player);
        var round = currentRound(level);
        if (round != null) round.leave(player);
    }

    public SRENianShouGameMode(ResourceLocation identifier) {
        super(identifier, 5, 2);
    }

    private static SRENianShouGameMode running(Level level) {
        var game = SREGameWorldComponent.KEY.get(level);
        return game.isRunning() && game.getGameMode() instanceof SRENianShouGameMode mode ? mode : null;
    }

    static NianShouRound currentRound(ServerLevel level) {
        var mode = running(level);
        return mode == null ? null : mode.rounds.get(level);
    }

    public static void registerEvents() {
        // 地图重置期间可能有人离开，正式初始化前再检查一次就绪名单。
        AllowGameInitialize.EVENT.register((level, mode, players) -> {
            // 发车前就关闭旧窗口，包括其他模式，以及随后可能取消的开局。
            var skins = SKINS.get(level);
            if (skins != null) skins.resetRound();
            if (!(mode instanceof SRENianShouGameMode) || players.size() >= mode.minPlayerCount) return true;
            level.players().forEach(p -> p.displayClientMessage(Component.translatable(
                    "game.start_error.sre.not_enough_players", mode.minPlayerCount), true));
            return false;
        });
        var phase = SRE.id("nianshou_interaction");
        UseItemCallback.EVENT.addPhaseOrdering(phase, Event.DEFAULT_PHASE);
        UseBlockCallback.EVENT.addPhaseOrdering(phase, Event.DEFAULT_PHASE);
        UseEntityCallback.EVENT.addPhaseOrdering(phase, Event.DEFAULT_PHASE);
        UseItemCallback.EVENT.register(phase, (player, level, hand) ->
                new InteractionResultHolder<>(use(player, hand), player.getItemInHand(hand)));
        UseBlockCallback.EVENT.register(phase, (player, level, hand, hit) -> use(player, hand));
        UseEntityCallback.EVENT.register(phase, (player, level, hand, entity, hit) -> use(player, hand));
        ItemGameplayEvents.BEFORE_ROLE_DROP.register((player, stack) ->
                running(player.level()) != null && NianShouKit.marked(stack) ? InteractionResult.FAIL : InteractionResult.PASS);
        ItemGameplayEvents.ALLOW_GUN_FIRE.register((player, target) -> running(player.level()) == null);
        ItemGameplayEvents.ALLOW_KNIFE_ATTACK.register((player, target) -> running(player.level()) == null);
        AttackEntityCallback.EVENT.register((player, level, hand, target, hit) ->
                target instanceof Player && running(level) != null ? InteractionResult.FAIL : InteractionResult.PASS);
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((target, source, amount) ->
                !(target instanceof ServerPlayer) || running(target.level()) == null);
        GameUtilityEvents.ALLOW_REVIVE.register((player, destination) -> running(player.level()) == null);
        ServerWorldEvents.UNLOAD.register((server, level) -> {
            if (SREGameWorldComponent.KEY.get(level).getGameMode() instanceof SRENianShouGameMode mode)
                mode.stopGame(level);
            SKINS.remove(level);
        });
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, from, to) -> leave(from, player));
        ServerPlayerEvents.AFTER_RESPAWN.register((old, player, alive) -> leave(old.serverLevel(), old));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                leave(handler.getPlayer().serverLevel(), handler.getPlayer()));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            for (ServerLevel level : server.getAllLevels()) {
                if (SREGameWorldComponent.KEY.get(level).getGameMode() instanceof SRENianShouGameMode mode)
                    mode.stopGame(level);
                SKINS.remove(level);
            }
        });
    }

    private static InteractionResult use(Player player, InteractionHand hand) {
        var mode = running(player.level());
        if (mode == null) return InteractionResult.PASS;
        ItemStack stack = player.getItemInHand(hand);
        if (!NianShouKit.marked(stack)) {
            return stack.is(TMMItems.FIRECRACKER) || stack.is(TMMItems.KNIFE) || stack.is(TMMItemTags.GUNS)
                    ? InteractionResult.FAIL : InteractionResult.PASS;
        }
        if (hand != InteractionHand.MAIN_HAND || player.isSpectator() || player.isCreative()) return InteractionResult.FAIL;
        // 客户端仅要求原版发送交互包，不信任其命中实体、落点和冷却。
        if (player instanceof ServerPlayer actor) {
            var round = mode.rounds.get(actor.serverLevel());
            if (round != null) round.use(actor, stack);
        }
        return InteractionResult.SUCCESS;
    }

    /** 直觉快照仍由上游发送；仅本局存活的双方可以获得对应目标。 */
    public boolean canTrack(ServerPlayer viewer, ServerPlayer target) {
        var round = rounds.get(viewer.serverLevel());
        return round != null && round.canTrack(viewer, target);
    }

    /** 先锁定本局名单与设置，基础重置之后才正式赋职，不在开局检查或地图重置时预抽。 */
    public void prepareRound(ServerLevel level, SREGameWorldComponent game, List<ServerPlayer> players) {
        stopGame(level);
        SREGameRoundEndComponent.KEY.get(level).setWinStatus(GameUtils.WinStatus.NONE);
        rounds.put(level, new NianShouRound(level, game, players, skins(level)));
    }

    public boolean startsAsSpectator(ServerLevel level, ServerPlayer player) {
        var round = rounds.get(level);
        return round != null && round.startsAsSpectator(player);
    }

    @Override
    public void initializeGame(ServerLevel level, SREGameWorldComponent game, List<ServerPlayer> players) {
        var round = rounds.get(level);
        if (round == null) throw new IllegalStateException("年兽围猎缺少开局抽签名单");
        round.initialize(players);
    }

    // 通用无人判定看不到待出战的旁观年兽；双方退赛、淘汰与全员离场均由本局名单结算。
    @Override public boolean shouldStopWhenNoPlayers() { return false; }

    @Override
    public void tickServerGameLoop(ServerLevel level, SREGameWorldComponent game) {
        if (game.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE) return;
        var round = rounds.get(level);
        if (round == null) {
            GameUtils.stopGame(level);
            return;
        }
        round.tick();
        // 只有成功完成首次部署，才让通用安全期结束事件看到出战后的双方。
        if (round.fighting()) super.tickServerGameLoop(level, game);
    }

    @Override
    public void killPlayer(Player victim, boolean spawnBody, Player killer, ResourceLocation reason, boolean forced) {
        if (!(victim instanceof ServerPlayer player)) return;
        var round = rounds.get(player.serverLevel());
        if (round == null) return;
        // 即使其它物品请求强杀，也只有本局虚拟生命归零发起的那次结算可以进入官方死亡链。
        if (forced && round.takeElimination(player, killer, reason)) {
            super.killPlayer(player, false, killer, reason, true);
        } else if (round.alive(player) && (DeathReasons.FELL_OUT_OF_TRAIN.equals(reason)
                || DeathReasons.CANNOT_SWIM.equals(reason) || DeathReasons.LAVA.equals(reason)
                || DeathReasons.TOUCH_INCORRECT.equals(reason))) {
            round.rescue(player);
        }
    }

    @Override
    public void stopGame(ServerLevel level) {
        var round = rounds.remove(level);
        if (round != null) {
            skins(level).resetRound();
            round.close();
        }
    }

    @Override
    public void finalizeGame(ServerLevel level, SREGameWorldComponent game) {
        stopGame(level);
    }

    @Override
    public boolean isPlayerWinning(ServerLevel level, ServerPlayer player, SRERole role,
                                   SREGameRoundEndComponent result, SREGameWorldComponent game) {
        return player != null && identifier.getPath().equals(result.CustomWinnerID) && result.didWin(player.getUUID());
    }

    @Override public boolean shouldRewardKillerTime(SREGameWorldComponent game, Player victim, Player killer,
                                                     ResourceLocation reason, boolean forced, boolean body) { return false; }
    @Override public boolean hasMood() { return false; }
    @Override public boolean suppressMoodTasks() { return true; }
    @Override public boolean canHaveMeeting() { return false; }
    @Override public boolean canAllPeopleSeeTime() { return true; }
}
