package org.agmas.noellesroles.game.roles.shinjuku;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.PlayerBodyEntityComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.event.*;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.game.motion.Gesture;
import org.agmas.noellesroles.game.motion.SkillMotion;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.DeathPenaltyComponent;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladesArenaViewer;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuNet.Fx;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** 一局一对。生命归零只登记败方；死亡回调和清场不在投射物迭代中重入。 */
public final class ShinjukuDuel {
    private static final ResourceLocation REASON = Noellesroles.id("shinjuku");
    public static final int HEALTH = ShinjukuNet.HEALTH;
    private static final int MARK = 8;
    private static final TicketType<UUID> BODY_TICKET = TicketType.create("sre_gojo_body", Comparator.<UUID>naturalOrder());
    private static final Map<ServerLevel, ShinjukuDuel> MATCHES = new ConcurrentHashMap<>();
    private static final Fx END = new Fx(ShinjukuNet.END, 0, Vec3.ZERO, Vec3.ZERO, 0);
    private static boolean registered;
    private static int sequence;
    private final ServerLevel level;
    private final SREGameWorldComponent game;
    private final ShinjukuRoundRules rules = new ShinjukuRoundRules();
    private final Map<UUID, TrainLoadout> saved = new HashMap<>();
    private final UUID sukuna, originalGojo;
    private UUID gojo, bodyId, redBody;
    private PlayerBodyEntity litBody;
    private ChunkPos bodyChunk;
    private ShinjukuCombat fight;
    private ShinjukuArena arena;
    private boolean incarnate, reviving, suspended, intro, ended, waiting;
    private int adapted, reconnect, guide, retry;
    private ShinjukuCorridor.Landing dying;
    private Runnable damageTicket;

    private ShinjukuDuel(ServerLevel level, ServerPlayer a, ServerPlayer b) {
        this.level = level;
        game = SREGameWorldComponent.KEY.get(level);
        sukuna = a.getUUID(); originalGojo = gojo = b.getUUID();
    }

    public static boolean locked(Player p) {
        if (p == null) return false;
        if (p.level() instanceof ServerLevel level) {
            ShinjukuDuel d = MATCHES.get(level);
            return d != null && !d.suspended && (d.fight != null || d.waiting) && d.member(p);
        }
        return p.level().isClientSide && ModEffects.getDomainMarkLevel(p) == MARK;
    }

    /** 统一领域判定用（观战钳制与领域场地名单）：该位置是否正处于本局新宿决战场占位内。 */
    public static boolean containsActive(ServerLevel level, Vec3 pos) {
        var d = MATCHES.get(level);
        return d != null && !d.ended && d.arena != null && d.arena.covers(pos);
    }
    private boolean member(Player p) { return p != null && (sukuna.equals(p.getUUID()) || gojo.equals(p.getUUID())); }

    /**
     * 宿傩此刻是否处于（或即将进入）自身复活倒计时。
     *
     * <p>死亡事件里各监听器的先后顺序不同，所以除了 {@code remaining() > 0} 还认「败者已定、自身复活尚未排定」
     * 这一瞬间。死亡后倒计时触发的修饰符（难民 / 自定义修饰符）与其它复活入口都要让位给自身复活；
     * 自身复活已经用完或取消后的真正死亡，才走这些后续逻辑。</p>
     */
    public static boolean awaitingSelfRevival(ServerPlayer p) {
        if (p == null) return false;
        var d = MATCHES.get(p.serverLevel());
        return d != null && !d.ended && d.sukuna.equals(p.getUUID())
                && (d.rules.remaining() > 0 || d.rules.awaitingFall());
    }
    private static boolean external(Player p, Entity target) { return locked(p) || target instanceof Player other && locked(other); }
    private static boolean allowKill(Player victim, boolean body, Player killer, ResourceLocation reason, boolean force) {
        if (!locked(victim) && !locked(killer)) return true;
        if (!(victim instanceof ServerPlayer p)) return false;
        var d = MATCHES.get(p.serverLevel());
        return d != null && force && REASON.equals(reason) && d.dying != null && p.getUUID().equals(d.dying.owner())
                && killer != p && d.member(killer);
    }
    public static boolean allowDamage(Player victim, Player attacker, ResourceLocation reason, Runnable onZero) {
        if (!locked(victim) && !locked(attacker)) return true;
        if (!(victim instanceof ServerPlayer p)) return false;
        var d = MATCHES.get(p.serverLevel());
        return d != null && onZero != null && d.damageTicket == onZero && REASON.equals(reason)
                && attacker != victim && d.member(attacker) && d.member(victim);
    }
    static void damage(ServerPlayer victim, ServerPlayer attacker, int amount, Runnable onZero) {
        var d = MATCHES.get(victim.serverLevel());
        if (d == null || d.fight == null || d.fight.over() || !d.member(attacker) || !d.member(victim)) return;
        d.damageTicket = onZero;
        try { DreamHealthComponent.KEY.get(victim).hurtDeferred(attacker, amount, REASON, onZero); }
        finally { d.damageTicket = null; }
    }

    public static void register() {
        if (registered) return;
        registered = true;
        ShinjukuNet.register();
        skill(ModRoles.SUKUNA, "sukuna"); skill(ModRoles.GOJO, "gojo");
        OnGameStarted.EVENT.register(ShinjukuDuel::discover);
        OnGameTrueStarted.EVENT.register(ShinjukuDuel::discover);
        ServerTickEvents.END_WORLD_TICK.register(level -> {
            var d = MATCHES.get(level);
            if (d != null && d.game.getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE) d.tick();
        });
        OnGameEnd.EVENT.register((level, game) -> clear(level));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> server.getAllLevels().forEach(ShinjukuDuel::clear));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer p = handler.player;
            var d = MATCHES.get(p.serverLevel());
            if (d != null && d.ended && d.saved.containsKey(p.getUUID())) {
                var stash = d.saved.remove(p.getUUID());
                if (ModEffects.getDomainMarkLevel(p) == MARK) p.removeEffect(ModEffects.DOMAIN_MARK);
                var role = d.sukuna.equals(p.getUUID()) ? ModRoles.SUKUNA : ModRoles.GOJO;
                boolean sameRole = d.game.isRole(p, role);
                stash.restore(p, sameRole);
                if (sameRole) {
                    var data = RoleData.getNullable(ShinjukuData.class, p);
                    if (data != null) data.startStepCooldown();
                    ShinjukuWeapons.equip(p);
                }
                ShinjukuArena.returnToTrain(p, stash.origin, d.sukuna.equals(p.getUUID()), null);
                return;
            }
            if (!locked(p) && ModEffects.getDomainMarkLevel(p) == MARK) {
                p.removeEffect(ModEffects.DOMAIN_MARK);
                DreamHealthComponent.KEY.get(p).init();
                ShinjukuArena.returnToTrain(p, null, d != null && d.sukuna.equals(p.getUUID()), null);
            }
        });
        GameUtilityEvents.BEFORE_KILL.register(ShinjukuDuel::allowKill);
        GameplayExtensionEvents.ALLOW_KILL_ENTRY.register(ShinjukuDuel::allowKill);
        GameplayExtensionEvents.ALLOW_KILLER_RESOLUTION.register((v, b, k, r, f) -> !locked(v));
        GameplayExtensionEvents.ALLOW_KILL_AFTER_ATTRIBUTION.register(ShinjukuDuel::allowKill);
        GameplayExtensionEvents.ALLOW_BASE_KILL_COINS.register((v, k, r) -> !locked(v));
        GameplayExtensionEvents.ALLOW_EXTRA_KILL_COINS.register((v, k, r) -> !locked(v));
        TargetingEvents.ALLOW_GUN_TARGET.register((p, e) -> !external(p, e));
        TargetingEvents.ALLOW_SKILL_TARGET.register((p, e) -> !external(p, e));
        ShopEvents.ALLOW_BUY.register((p, entry) -> !locked(p));
        UseBlockCallback.EVENT.register((p, w, hand, hit) -> locked(p) ? InteractionResult.FAIL : InteractionResult.PASS);
        UseItemCallback.EVENT.register((p, w, hand) -> locked(p) ? InteractionResultHolder.fail(p.getItemInHand(hand))
                : InteractionResultHolder.pass(p.getItemInHand(hand)));
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((e, source, amount) -> !(e instanceof Player p && locked(p))
                && !(source.getEntity() instanceof Player attacker && locked(attacker)));
        AttackEntityCallback.EVENT.register((p, w, hand, e, hit) -> external(p, e) ? InteractionResult.FAIL : InteractionResult.PASS);
        AttackBlockCallback.EVENT.register((p, w, hand, pos, face) -> locked(p) ? InteractionResult.FAIL : InteractionResult.PASS);
        UseEntityCallback.EVENT.register((p, w, hand, e, hit) -> {
            if (external(p, e)) return InteractionResult.FAIL;
            if (hand != InteractionHand.MAIN_HAND || !(p instanceof ServerPlayer sp) || !(e instanceof PlayerBodyEntity body))
                return InteractionResult.PASS;
            var d = MATCHES.get(sp.serverLevel());
            return d != null && d.inherit(sp, body) ? InteractionResult.CONSUME : InteractionResult.PASS;
        });
        OnPlayerDeathWithBody.EVENT.register((p, k, reason, body) -> {
            if (p instanceof ServerPlayer sp && body != null) {
                var d = MATCHES.get(sp.serverLevel());
                if (d != null && !d.ended && d.member(sp)) d.body(sp, body);
            }
        });
        OnPlayerDeath.EVENT.register((p, reason) -> {
            if (!(p instanceof ServerPlayer sp)) return;
            var d = MATCHES.get(sp.serverLevel());
            if (d != null && !d.ended && d.sukuna.equals(p.getUUID()) && d.game.isRole(p, ModRoles.SUKUNA) && d.rules.fall()) {
                d.coverRevival(sp);
                send(sp, ShinjukuNet.REBIRTH, sp.position(), d.rules.remaining());
            }
        });
        GameUtilityEvents.ALLOW_REVIVE.register((p, pos) -> {
            var d = MATCHES.get(p.serverLevel());
            if (d == null || d.ended) return true;
            // 宿傩自身复活倒计时期间只放行本场自己的复活，其它复活入口一律让位（含亡命徒暂停期间）。
            if (p.getUUID().equals(d.sukuna) && d.rules.remaining() > 0) return d.reviving;
            if (d.suspended) return true;
            return !d.rules.inherited() || !p.getUUID().equals(d.originalGojo) && !p.getUUID().equals(d.gojo);
        });
        GameplayExtensionEvents.GAME_END_RESULT.register((w, proposed, result) -> {
            var d = MATCHES.get(w);
            boolean normal = proposed == WinStatus.PASSENGERS && (result == WinStatus.NOT_MODIFY || result == WinStatus.PASSENGERS);
            if (d != null && d.rules.delayAllKilled(normal, normal && d.canReturn())) return WinStatus.NONE;
            return result;
        });
    }

    private static void skill(SRERole role, String id) {
        RoleSkill.register(role, RoleSkill.skill(Noellesroles.id(id + "_domain"), "skill.noellesroles." + id + ".domain", ctx -> {
            var p = ctx.player();
            var d = MATCHES.get(p.serverLevel());
            if (d != null && d.paused()) return false;
            if (locked(p)) return d != null && d.fight != null && d.reconnect == 0 && d.fight.expand(p);
            var data = RoleData.getNullable(ShinjukuData.class, p);
            if (data == null || data.stepRemaining() > 0 || !GameUtils.isPlayerAliveAndSurvival(p)) return false;
            boolean red = role == ModRoles.SUKUNA;
            var from = p.position();
            if (!ShinjukuCombat.dash(p, red ? 4 : 5)) return false;
            data.startStepCooldown();
            SkillMotion.play(p, Gesture.DASH);
            ServerPlayNetworking.send(p, new Fx(7, p.getId(), from, p.position(), 7));
            return true;
        }).targetType(entity -> false).cooldownTicks(0).noAnnouncement().showOnHud(false).build());
    }
    private static void discover(ServerLevel level) {
        var game = SREGameWorldComponent.KEY.get(level);
        if (!(game.getGameMode() instanceof SREMurderGameMode) || MATCHES.containsKey(level)) return;
        ServerPlayer a = null, b = null;
        for (var p : level.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(p)) continue;
            if (game.isRole(p, ModRoles.RIVAL_BLADES)) return;
            if (game.isRole(p, ModRoles.SUKUNA)) a = p;
            if (game.isRole(p, ModRoles.GOJO)) b = p;
        }
        if (a == null || b == null) return;
        var d = new ShinjukuDuel(level, a, b);
        MATCHES.put(level, d);
        d.start(a, b);
    }
    private void start(ServerPlayer a, ServerPlayer b) {
        if (ended || rules.count() >= 3 || fight != null || retry > 0) return;
        // 规范：持有「领域庇护」的玩家无法被拉入除愚者会议以外的任何领域，等庇护解除后再开。
        if (ModEffects.hasDomainSanctuary(a) || ModEffects.hasDomainSanctuary(b)) return;
        // 入场前先确认列车有安全落点。地图尚未就绪时留在原处重试，不能先把人送到远端。
        if (ShinjukuCorridor.locate(level, a, a.position(), false, null) == null
                || ShinjukuCorridor.locate(level, b, b.position(), false, null) == null) {
            waiting = false;
            retry = 100;
            return;
        }
        if (arena == null) arena = ShinjukuArena.open(level);
        if (arena == null) {
            waiting = true;
            retry = 100;
            a.displayClientMessage(Component.translatable("shinjuku.wait"), true);
            b.displayClientMessage(Component.translatable("shinjuku.wait"), true);
            return;
        }
        waiting = false;
        if (!rules.start()) return;
        saved.put(sukuna, new TrainLoadout(a, rules.count() > 1));
        saved.put(gojo, new TrainLoadout(b, rules.count() > 1));
        arena.enter(a, true); arena.enter(b, false);
        fight = new ShinjukuCombat(a, b, rules, arena, incarnate, adapted, ++sequence);
        attach(fight.red); attach(fight.blue);
        if (rules.count() > 1) fight.send(new Fx(ShinjukuNet.REMATCH, 0, arena.center(), Vec3.ZERO, 26));
        fight.sync();
        RivalBladesArenaViewer.openBroadcast(level, arena.corner(), 2 * ShinjukuLayout.EXTENT + 1,
                ShinjukuLayout.HEIGHT, fight);
    }
    private static void attach(ShinjukuCombat.Fighter f) {
        var p = f.p;
        mark(p);
        var data = RoleData.getNullable(ShinjukuData.class, p);
        if (data != null) data.update(true, f.evolved, f.adapted);
        TrainLoadout.enter(p, f.hp);
    }
    private static void mark(ServerPlayer p) {
        if (ModEffects.getDomainMarkLevel(p) != MARK) p.addEffect(new MobEffectInstance(ModEffects.DOMAIN_MARK, -1, MARK, false, false, false));
    }
    private static void send(ServerPlayer p, int kind, Vec3 to, int duration) {
        if (!p.hasDisconnected()) ServerPlayNetworking.send(p, new Fx(kind, p.getId(), p.position(), to, duration));
    }
    static void input(ServerPlayer p, ShinjukuNet.Input msg) {
        var d = MATCHES.get(p.serverLevel());
        if (d == null || d.fight == null || d.game.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE) return;
        // 暂停中也接收松开和取消，恢复后不沿用已经松开的连打指令。
        if (d.reconnect != 0 || d.paused()) {
            if (msg.action() == ShinjukuNet.CANCEL || msg.action() == ShinjukuNet.RELEASE)
                d.fight.input(p, new ShinjukuNet.Input(msg.round(), ShinjukuNet.CANCEL, msg.slot()));
            return;
        }
        d.fight.input(p, msg);
    }
    private boolean paused() {
        return RefugeeComponent.KEY.get(level).isAnyRevivals || SREGameTimeComponent.KEY.get(level).isTimeFrozen();
    }
    public static void suspendForRefugee(ServerPlayer p) {
        var d = MATCHES.get(p.serverLevel());
        if (d == null || d.fight == null || !d.member(p)) return;
        d.suspended = true;
        ServerPlayNetworking.send(p, END);
        p.setGameMode(GameType.SPECTATOR);
    }
    private ServerPlayer player(UUID id) {
        var p = level.getServer().getPlayerList().getPlayer(id);
        return p != null && p.serverLevel() == level && !p.hasDisconnected() ? p : null;
    }
    private boolean canReturn() {
        ServerPlayer p = player(sukuna);
        return !ended && p != null && p.isSpectator() && game.isRole(p, ModRoles.SUKUNA) && SREGameTimeComponent.KEY.get(level).hasTime();
    }
    /** 使用现有死亡惩罚；重连、暂停或其他职业重判后补足剩余期限，不缩短更严格的惩罚。 */
    private void coverRevival(ServerPlayer p) {
        var penalty = DeathPenaltyComponent.KEY.get(p);
        long remaining = rules.remaining();
        if (penalty.penaltyExpiry >= 0 && penalty.penaltyExpiry < SRE.getTicksFromGameStart() + remaining) {
            // 复活由世界刻末结算，避免同一刻组件先发出解除提示。
            penalty.setPenalty(remaining + 1, true);
        }
    }

    private void tick() {
        if (ended) return;
        var a = player(sukuna); var b = player(gojo);
        if (rules.remaining() > 0 && a != null && a.isSpectator() && game.isRole(a, ModRoles.SUKUNA)) coverRevival(a);
        if (paused()) return;
        if (retry > 0) retry--;
        if (rules.remaining() > 0) {
            if (a != null && !canReturn()) {
                rules.cancelRevival();
                send(a, ShinjukuNet.REBIRTH, a.position(), 0);
            } else if (rules.advance() && a != null) revive(a);
            else if (a != null && rules.remaining() % 20 == 0) send(a, ShinjukuNet.REBIRTH, a.position(), rules.remaining());
        }
        if (litBody != null && (litBody.isRemoved() || b != null && GameUtils.isPlayerAliveAndSurvival(b))) clearGlow();
        if (bodyId != null && guide-- <= 0) updateGuide();
        if (fight == null) {
            if (a != null && b != null && game.isRole(a, ModRoles.SUKUNA) && game.isRole(b, ModRoles.GOJO)
                    && GameUtils.isPlayerAliveAndSurvival(a) && GameUtils.isPlayerAliveAndSurvival(b)) start(a, b);
            else waiting = false;
            return;
        }
        if (a == null || b == null) {
            if (++reconnect >= 200) { ended = true; leave(true); }
            return;
        }
        if (!game.isRole(a, ModRoles.SUKUNA) || !game.isRole(b, ModRoles.GOJO)) { ended = true; leave(true); return; }
        if (suspended || reconnect != 0 || fight.red.p != a || fight.blue.p != b) {
            suspended = false; reconnect = 0;
            resume(fight.red, a); resume(fight.blue, b);
            fight.sync();
        }
        if (!GameUtils.isPlayerAliveAndSurvival(a) || !GameUtils.isPlayerAliveAndSurvival(b)) { leave(false); return; }
        mark(a); mark(b);
        if (!intro && fight.time >= -180) {
            intro = true;
            for (ServerPlayer viewer : level.players()) send(viewer, ShinjukuNet.INTRO, Vec3.ZERO, 100);
        }
        if (fight.over() && retry > 0) return;
        fight.tick();
        if (!fight.over() || !fight.executionComplete()) return;
        var victim = rules.loser() == 1 ? a : b;
        var attacker = victim == a ? b : a;
        // 先关掉跟拍，再将败者送回列车。死亡镜头、死亡记录和真实遗体都从列车开始。
        RivalBladesArenaViewer.closeBroadcast(level, fight);
        dying = arena.returnForDeath(victim);
        if (dying == null) {
            // 对决期间地图被改动：胜负已锁定，但绝不能在会被清尸的新宿执行真实死亡。
            retry = 20;
            return;
        }
        try {
            // 唯一放行的死亡：双方虚拟生命已经结算完毕，不允许外部武器走此路径。
            GameUtils.forceKillPlayer(victim, true, attacker, REASON);
            // 只公布胜方职业，不广播参战者的昵称、实体编号或房间坐标。
            var win = new Fx(rules.loser() == 2 ? ShinjukuNet.WIN_RED : ShinjukuNet.WIN_BLUE,
                    0, Vec3.ZERO, Vec3.ZERO, 68);
            for (var viewer : level.players()) if (!viewer.hasDisconnected()) ServerPlayNetworking.send(viewer, win);
        } finally {
            try { leave(false); }
            finally { dying = null; }
        }
    }
    private void resume(ShinjukuCombat.Fighter f, ServerPlayer p) {
        f.p = p; f.stop(); f.interruptMovement(); f.punching = false;
        if (p.isSpectator()) p.setGameMode(GameType.ADVENTURE);
        if (!arena.contains(p.position())) arena.rescue(p, f.red());
        attach(f);
    }
    private void leave(boolean abort) {
        if (fight == null) return;
        var old = fight;
        adapted = old.red.adapted;
        RivalBladesArenaViewer.closeBroadcast(level, old);
        old.send(END);
        fight = null;
        for (var f : List.of(old.red, old.blue)) {
            ServerPlayer p = player(f.p.getUUID());
            if (p == null) continue;
            if (ModEffects.getDomainMarkLevel(p) == MARK) p.removeEffect(ModEffects.DOMAIN_MARK);
            var data = RoleData.getNullable(ShinjukuData.class, p);
            if (data != null) data.update(false, f.evolved, f.adapted);
            boolean sameRole = game.isRole(p, f.red() ? ModRoles.SUKUNA : ModRoles.GOJO);
            boolean alive = GameUtils.isPlayerAliveAndSurvival(p);
            var stash = saved.remove(p.getUUID());
            if (stash != null) stash.restore(p, sameRole && (alive || f.red()));
            arena.leave(p, f.red(), dying == null ? null : dying.feet());
            if (alive && sameRole && game.getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE) {
                if (data != null) data.startStepCooldown();
                ShinjukuWeapons.equip(p);
            }
        }
        if (abort || rules.count() == 3 || rules.inherited() && rules.remaining() == 0) { arena.close(); arena = null; }
    }
    /** 每秒续期，远端未追踪该实体时仍能依据服务端坐标定位，不依赖原版轮廓渲染距离。 */
    private void updateGuide() {
        guide = 19;
        PlayerBodyEntity body = litBody;
        if (body == null || body.isRemoved() || !bodyId.equals(body.getUUID())
                || body.getComponent().isFakeBody || !originalGojo.equals(body.getPlayerUuid()) || rules.inherited()) {
            clearGlow();
            return;
        }
        // 远离所有玩家的包厢可能先卸载；仅保留当前可继承遗体的一个区块。
        if (!body.chunkPosition().equals(bodyChunk)) {
            if (bodyChunk != null) level.getChunkSource().removeRegionTicket(BODY_TICKET, bodyChunk, 0, bodyId);
            bodyChunk = body.chunkPosition();
            level.getChunkSource().addRegionTicket(BODY_TICKET, bodyChunk, 0, bodyId);
        }
        if (!body.hasGlowingTag()) body.setGlowingTag(true);
        if (body.isNonInteractable()) return;
        var marker = new Fx(ShinjukuNet.GUIDE, body.getId(), Vec3.ZERO, body.position(), 45);
        for (var p : level.players()) if (civilian(p)) ServerPlayNetworking.send(p, marker);
    }

    private void clearGlow() {
        if (bodyId != null) {
            if (bodyChunk != null) level.getChunkSource().removeRegionTicket(BODY_TICKET, bodyChunk, 0, bodyId);
            bodyChunk = null;
            bodyId = null;
            guide = 0;
            var stop = new Fx(ShinjukuNet.STOP_GUIDE, 0, Vec3.ZERO, Vec3.ZERO, 0);
            for (var p : level.players()) if (!p.hasDisconnected()) ServerPlayNetworking.send(p, stop);
        }
        if (litBody != null && !litBody.isRemoved()) litBody.setGlowingTag(false);
        litBody = null;
    }

    private void body(ServerPlayer victim, PlayerBodyEntity body) {
        if (body.isRemoved() || body.getComponent().isFakeBody || !victim.getUUID().equals(body.getPlayerUuid())) return;
        boolean isGojo = victim.getUUID().equals(gojo) && (game.isRole(victim, ModRoles.GOJO)
                || ModRoles.GOJO.identifier().equals(body.getComponent().playerRole));
        var landing = dying != null && dying.owner().equals(victim.getUUID()) ? dying : null;
        if (landing == null && (arena != null && arena.covers(body.position())
                || ShinjukuArena.inCorpseCleanupZone(body.getX(), body.getZ()))) {
            var stash = saved.get(victim.getUUID());
            landing = ShinjukuCorridor.locate(level, victim, stash == null ? null : stash.origin, true, null);
        }
        // 引擎默认沿视线前移一格；列车内正常死亡不换房，仅在偏移出界或失去支撑时退回死亡脚点。
        Vec3 pos = landing == null ? null : landing.feet();
        if (pos == null && isGojo) {
            var play = AreasWorldComponent.KEY.get(level).getPlayArea();
            if (!ShinjukuCorridor.inTrain(play, body.position()) || !ShinjukuCorridor.canLand(level, body.position())) {
                pos = ShinjukuCorridor.atDeath(level, victim.position());
                if (pos == null && !ShinjukuCorridor.inTrain(play, body.position())) {
                    landing = ShinjukuCorridor.locate(level, victim, null, true, null);
                    if (landing != null) pos = landing.feet();
                }
            }
        }
        if (pos != null) {
            body.moveTo(pos.x, pos.y, pos.z, body.getYRot(), body.getXRot());
            body.setDeltaMovement(Vec3.ZERO);
            body.fallDistance = 0;
        }
        if (isGojo) {
            if (landing != null) landing.pryRoom(level, victim);
            else ShinjukuCorridor.pryAtBody(level, body.position(), victim.position());
            clearGlow();
            body.setGlowingTag(true);
            litBody = body;
        }
        // 只有自身复活真的在等（或即将排定）时才锁尸体：非决斗死亡与真正死亡都要能正常被交互。
        if (victim.getUUID().equals(sukuna) && (rules.remaining() > 0 || rules.awaitingFall())) {
            redBody = body.getUUID(); body.setNonInteractable(true);
        } else if (isGojo && victim.getUUID().equals(originalGojo) && !rules.inherited()) {
            bodyId = body.getUUID();
            updateGuide();
        }
    }
    private boolean civilian(ServerPlayer p) {
        return GameUtils.isPlayerAliveAndSurvival(p) && RoleTeam.CIVILIAN.matches(game.getRole(p)) && !ModEffects.isInAnyDomain(p);
    }
    private boolean inherit(ServerPlayer p, PlayerBodyEntity body) {
        if (ended || paused() || bodyId == null || !bodyId.equals(body.getUUID()) || body.isRemoved() || body.isNonInteractable()
                || p.distanceToSqr(body) > 16 || !p.hasLineOfSight(body) || !level.getServer().isSameThread()) return false;
        var dead = player(originalGojo);
        boolean valid = originalGojo.equals(body.getPlayerUuid()) && !PlayerBodyEntityComponent.KEY.get(body).isFakeBody;
        if (!rules.claim(civilian(p), valid, dead != null && GameUtils.isPlayerAliveAndSurvival(dead))) return false;
        body.setNonInteractable(true);
        try {
            RoleUtils.changeRole(p, ModRoles.GOJO, true, true, true, false, true);
            if (!game.isRole(p, ModRoles.GOJO)) return false;
            gojo = p.getUUID();
            clearGlow();
            body.discard();
        } finally {
            if (!gojo.equals(p.getUUID())) { body.setNonInteractable(false); rules.releaseFailedClaim(); }
        }
        var data = RoleData.getNullable(ShinjukuData.class, p);
        if (data != null) {
            data.update(false, true, 0);
            data.startStepCooldown();
        }
        send(p, ShinjukuNet.INHERIT, p.position(), 32);
        ShinjukuWeapons.equip(p);
        var a = player(sukuna);
        if (a != null && GameUtils.isPlayerAliveAndSurvival(a) && game.isRole(a, ModRoles.SUKUNA)) start(a, p);
        return true;
    }
    private void revive(ServerPlayer p) {
        if (!canReturn()) return;
        // 复活只传送一次，不能先传到未筛选的房间或使用旁观相机坐标。
        Vec3 death = redBody != null && level.getEntity(redBody) instanceof PlayerBodyEntity corpse ? corpse.position() : null;
        var landing = ShinjukuCorridor.locate(level, p, death, true, null);
        if (landing == null) return;
        Vec3 pos = landing.feet();
        reviving = true;
        try { GameUtils.revivePlayer(p, pos.x, pos.y, pos.z); }
        finally { reviving = false; }
        if (!GameUtils.isPlayerAliveAndSurvival(p)) return;
        incarnate = true;
        if (redBody != null && level.getEntity(redBody) instanceof PlayerBodyEntity body) body.discard();
        var data = RoleData.getNullable(ShinjukuData.class, p);
        if (data != null) {
            data.update(false, true, adapted);
            data.startStepCooldown();
        }
        var announcement = new Fx(ShinjukuNet.REBORN, 0, Vec3.ZERO, Vec3.ZERO, 60);
        for (var viewer : level.players()) if (!viewer.hasDisconnected()) ServerPlayNetworking.send(viewer, announcement);
        ShinjukuWeapons.equip(p);
    }
    private static void clear(ServerLevel level) {
        var d = MATCHES.remove(level);
        if (d == null) return;
        d.ended = true;
        d.clearGlow();
        d.leave(true);
        if (d.arena != null) d.arena.close();
        for (var p : level.players()) ServerPlayNetworking.send(p, END);
    }
}
