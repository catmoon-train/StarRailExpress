package org.agmas.noellesroles.vehicle;

import com.mojang.serialization.Codec;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.EarlyKillPlayer;
import io.wifi.starrailexpress.event.GameUtilityEvents;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnGameInitialized;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.Noellesroles;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.UUID;

/** 服务端对局联动：只有谋杀模式参与撞人归因，所有模式都要清场。 */
public final class VehicleRounds {
    private static final int PUSH_TICKS = 60;
    private static final net.minecraft.server.level.TicketType<UUID> OCCUPIED = net.minecraft.server.level.TicketType.create(
            "sre_occupied_vehicle", java.util.Comparator.<UUID>naturalOrder(), 24);
    private static final Map<ServerLevel, State> STATES = new IdentityHashMap<>();
    private static final AttachmentType<Long> GENERATION = AttachmentRegistry.createPersistent(
            Noellesroles.id("vehicle_generation"), Codec.LONG);

    private record Push(UUID driver, long tick, int hurtTick, @Nullable UUID attacker) {}

    private static final class State {
        final Map<UUID, Push> pushes = new HashMap<>();
        long startPrepared = Long.MIN_VALUE;
        final ArrayDeque<VehicleEntity> pending = new ArrayDeque<>();
    }

    private VehicleRounds() {}

    public static void register() {
        TankBlast.register();
        GameUtilityEvents.BEFORE_START_FUNCTIONS.register(VehicleRounds::resetForStart);
        OnGameInitialized.EVENT.register(VehicleRounds::onGameInitialized);
        OnGameEnd.EVENT.register((level, game) -> reset(level));
        ServerWorldEvents.UNLOAD.register((server, level) -> STATES.remove(level));
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity instanceof VehicleEntity car) loaded(level, car);
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
            if (entity instanceof ServerPlayer player) forget(level, player.getUUID());
            if (entity instanceof VehicleEntity car && car.train != null) car.train.clear(level);
        });
        ServerTickEvents.START_WORLD_TICK.register(VehicleRounds::discardPending);
        ServerTickEvents.END_WORLD_TICK.register(VehicleRounds::tick);

        // 让原有技能的明确归因先行；只补充击杀者，由原死亡管线处理护盾、阵营、小脑及豁免。
        var phase = Noellesroles.id("vehicle_push");
        EarlyKillPlayer.FIND_KILLER_EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, phase);
        EarlyKillPlayer.FIND_KILLER_EVENT.register(phase, (victim, killer, reason, forced) -> {
            if (victim instanceof ServerPlayer target && GameConstants.DeathReasons.FELL_OUT_OF_TRAIN.equals(reason)) {
                return driver(target, killer);
            }
            return null;
        });
        // 越界可能先普杀再强杀，实际死亡才清记录，不在查找击杀者时消耗。
        OnPlayerDeath.EVENT.register((victim, reason) -> {
            if (victim instanceof ServerPlayer player) forget(player.serverLevel(), player.getUUID());
        });
        // SpawnMixin 会把原版死亡也写作列车碾压，不能把这类伤害算到司机身上。
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
            if (entity instanceof ServerPlayer player) {
                State state = STATES.get(player.serverLevel());
                if (state != null) state.pushes.remove(player.getUUID());
            }
            return true;
        });
    }

    /** 仅在车头实际推开目标后记录，不修改会影响摔落、溺水等死因的原版攻击者。 */
    public static void pushed(ServerPlayer driver, ServerPlayer victim) {
        ServerLevel level = victim.serverLevel();
        if (driver == victim || driver.serverLevel() != level || !inMurderRound(driver, victim)) return;
        var attacker = victim.getLastHurtByMob();
        STATES.computeIfAbsent(level, ignored -> new State()).pushes.put(victim.getUUID(),
                new Push(driver.getUUID(), level.getGameTime(), victim.getLastHurtByMobTimestamp(),
                        attacker == null ? null : attacker.getUUID()));
    }

    private static boolean inMurderRound(ServerPlayer driver, ServerPlayer victim) {
        var game = SREGameWorldComponent.KEY.get(victim.level());
        return game.getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE
                && game.getGameMode() instanceof SREMurderGameMode
                && driver.isAlive() && victim.isAlive()
                && GameUtils.isPlayerAliveAndSurvival(driver) && GameUtils.isPlayerAliveAndSurvival(victim)
                && game.getRole(driver) != null && game.getRole(victim) != null;
    }

    @Nullable
    private static ServerPlayer driver(ServerPlayer victim, @Nullable Player killer) {
        ServerLevel level = victim.serverLevel();
        State state = STATES.get(level);
        Push push = state == null ? null : state.pushes.get(victim.getUUID());
        if (push == null) return null;
        long age = level.getGameTime() - push.tick();
        if (age < 0 || age > PUSH_TICKS) return null;
        // 越界检测传入的是最近攻击者，运行中的列车则传 null。只覆盖撞击前残留的旧攻击。
        var attacker = victim.getLastHurtByMob();
        if ((killer != null && killer != attacker) || victim.getLastHurtByMobTimestamp() != push.hurtTick()
                || (attacker != null && !attacker.getUUID().equals(push.attacker()))) return null;
        if (!(level.getPlayerByUUID(push.driver()) instanceof ServerPlayer driver)) return null;
        return inMurderRound(driver, victim) ? driver : null;
    }

    private static void forget(ServerLevel level, UUID player) {
        State state = STATES.get(level);
        if (state == null || state.pushes.isEmpty()) return;
        state.pushes.remove(player);
        state.pushes.values().removeIf(push -> push.driver().equals(player));
    }

    /** 开局清场：在 {@code trueStartGame} 执行地图开局函数之前调用，先清掉上一局残车，再放行地图生成比赛用车。 */
    public static void resetForStart(ServerLevel level) {
        if (level == null || io.wifi.starrailexpress.SRE.isLobby) return;
        reset(level, true);
    }

    /** 兜底：若某条开局路径没经过 trueStartGame，仍需在开局时清一次（已提前清过则跳过，避免误删地图新生成的车）。 */
    private static void onGameInitialized(ServerLevel level) {
        State state = STATES.computeIfAbsent(level, ignored -> new State());
        if (state.startPrepared == level.getAttachedOrElse(GENERATION, 0L)) return;
        reset(level);
    }

    private static void reset(ServerLevel level) {
        reset(level, false);
    }

    private static void reset(ServerLevel level, boolean preparingStart) {
        State state = STATES.computeIfAbsent(level, ignored -> new State());
        state.pushes.clear();
        long next = level.getAttachedOrElse(GENERATION, 0L) + 1;
        level.setAttached(GENERATION, next);
        if (preparingStart) state.startPrepared = next;
        for (TankShell shell : level.getEntities(Vehicles.SHELL, entity -> true)) shell.discard();
        for (MechRocket rocket : level.getEntities(Vehicles.ROCKET, entity -> true)) rocket.discard();
        // 清掉世界里所有已加载的载具，不再限定游玩区 / 粘贴区；未加载区块里的旧车由代次戳在加载时清掉。
        for (VehicleEntity car : level.getEntities(Vehicles.CAR, entity -> true)) discard(car);
    }

    // 车辆随区块或离线乘客存档：开局/结算时代次 +1，凡带旧代次的存档车加载时都会被清，同局新生成的车保留。
    static void stampNew(ServerLevel level, VehicleEntity car) {
        car.setAttached(GENERATION, level.getAttachedOrElse(GENERATION, 0L));
    }

    private static void loaded(ServerLevel level, VehicleEntity car) {
        // 生成卡和指令会在加入世界前打标；未标记的存档车无法追溯，按当前代次承接（下次重置时清除）。
        Long raw = car.getAttached(GENERATION);
        if (raw == null) {
            stampNew(level, car);
            return;
        }
        long generation = level.getAttachedOrElse(GENERATION, 0L);
        if (raw < generation) {
            // 旧代次残车：不重入正在挂接实体/乘客的管理器，延迟到刻首 / 刻末清。
            STATES.computeIfAbsent(level, ignored -> new State()).pending.add(car);
        }
    }

    private static void discardPending(ServerLevel level) {
        State state = STATES.get(level);
        if (state == null) return;
        while (!state.pending.isEmpty()) discard(state.pending.remove());
    }

    private static void tick(ServerLevel level) {
        // 由世界而非载具续期。飞入区块边界时即使本车已停止 tick，仍能恢复；离车后票自动过期。
        if (level.getGameTime() % 8 == 0) {
            for (ServerPlayer player : level.players()) {
                if (player.getVehicle() instanceof VehicleEntity car && car.isAlive() && car.getFirstPassenger() == player) {
                    level.getChunkSource().addRegionTicket(OCCUPIED, car.chunkPosition(), 3, car.getUUID());
                }
            }
        }
        State state = STATES.get(level);
        if (state == null) return;
        discardPending(level);
        if (!state.pushes.isEmpty()) {
            long now = level.getGameTime();
            state.pushes.values().removeIf(push -> now - push.tick() > PUSH_TICKS);
        }
    }

    private static void discard(VehicleEntity car) {
        if (car.isRemoved()) return;
        car.ejectPassengers();
        car.discard();
    }
}
