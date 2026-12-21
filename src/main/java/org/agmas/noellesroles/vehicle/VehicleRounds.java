package org.agmas.noellesroles.vehicle;

import com.mojang.serialization.Codec;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.EarlyKillPlayer;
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
import net.minecraft.world.phys.AABB;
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
        final Map<AABB, Long> clearedAreas = new HashMap<>();
        final ArrayDeque<VehicleEntity> pending = new ArrayDeque<>();
    }

    private VehicleRounds() {}

    public static void register() {
        TankBlast.register();
        OnGameInitialized.EVENT.register(VehicleRounds::reset);
        OnGameEnd.EVENT.register((level, game) -> reset(level));
        ServerWorldEvents.UNLOAD.register((server, level) -> STATES.remove(level));
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity instanceof VehicleEntity car) loaded(level, car);
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
            if (entity instanceof ServerPlayer player) forget(level, player.getUUID());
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

    private static void reset(ServerLevel level) {
        State state = STATES.computeIfAbsent(level, ignored -> new State());
        state.pushes.clear();
        long next = level.getAttachedOrElse(GENERATION, 0L) + 1;
        level.setAttached(GENERATION, next);
        for (TankShell shell : level.getEntities(Vehicles.SHELL, entity -> true)) shell.discard();
        for (MechRocket rocket : level.getEntities(Vehicles.ROCKET, entity -> true)) rocket.discard();
        var areas = AreasWorldComponent.KEY.get(level);
        AABB play = areas.getPlayArea();
        AABB paste = areas.getResetPasteArea();
        boolean hasPlay = play != null && play.getSize() > 0;
        boolean hasPaste = paste != null && paste.getSize() > 0;
        if (hasPlay) state.clearedAreas.put(play, next);
        if (hasPaste) state.clearedAreas.put(paste, next);
        for (VehicleEntity car : level.getEntities(Vehicles.CAR, entity -> true)) {
            AABB box = car.getBoundingBox();
            if ((hasPlay && play.intersects(box)) || (hasPaste && paste.intersects(box))) discard(car);
        }
    }

    // 车辆随区块或离线乘客存档。只清所在区域在它生成后被重置过的旧车，同局卸载重载仍保留。
    static void stampNew(ServerLevel level, VehicleEntity car) {
        car.setAttached(GENERATION, level.getAttachedOrElse(GENERATION, 0L));
    }

    private static void loaded(ServerLevel level, VehicleEntity car) {
        // 生成卡和指令会在加入世界前打标。未标记的存档车按最初代次处理。
        long stamp = car.getAttachedOrElse(GENERATION, 0L);
        if (car.getAttached(GENERATION) == null) stampNew(level, car);
        State state = STATES.get(level);
        if (state == null) return;
        for (var reset : state.clearedAreas.entrySet()) {
            if (reset.getValue() > stamp && reset.getKey().intersects(car.getBoundingBox())) {
                // 不重入正在挂接实体/乘客的管理器。区块载入后刻末清，登录恢复的坐骑在刻初清。
                state.pending.add(car);
                return;
            }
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
