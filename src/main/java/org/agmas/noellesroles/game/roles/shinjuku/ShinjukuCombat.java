package org.agmas.noellesroles.game.roles.shinjuku;

import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladesArenaViewer;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuNet.*;

import java.util.ArrayList;
import java.util.List;

/** 一场新宿战斗。延迟命中、咏唱及飞行物随本对象销毁，绝不会带回列车。 */
final class ShinjukuCombat implements RivalBladesArenaViewer.Broadcast {
    static final int HEALTH = ShinjukuNet.HEALTH;
    private int execution = -1;
    final Fighter red, blue;
    final ShinjukuRoundRules rules;
    final ShinjukuArena arena;
    final DomainClashRules domain = new DomainClashRules();
    final int round;
    int time;
    private Vec3 axis = new Vec3(1, 0, 0);
    private final List<Shot> shots = new ArrayList<>();
    private final ShinjukuTechniques techniques = new ShinjukuTechniques();
    private final List<Aftershock> aftershocks = new ArrayList<>();
    private ShinjukuBlue well;
    private Vec3 lastBlueTarget;
    private boolean dirty;

    static final class Fighter {
        ServerPlayer p;
        final int side;
        final boolean evolved;
        final int[] ready = new int[6];
        final ShinjukuMotion.Steps steps;
        int aftershockTick = Integer.MIN_VALUE;
        int energy = 120, hp = HEALTH, pose, since, until;
        int held = -1, began, need, combo, chainUntil, lock, stunned, protectedUntil, streak, lastHit = -100;
        boolean punching;
        int bufferedUntil = -1;
        int guard, guardReady, counter, adapted, fire, lastGain = -100, lastPress = -10, lastBlock = -10;
        boolean amplify, extraPunch;
        Vec3 anchor, stride = Vec3.ZERO, strikeAim;
        int strideTicks, strikeTick, strikeKind;
        int dashDirection, queuedDirection, queuedUntil = -1;
        int pursueUntil = -1, closeUntil = -1;
        boolean chasing;
        double strideLeft;

        void interruptMovement() {
            dashDirection = 0; queuedUntil = -1;
            pursueUntil = closeUntil = -1;
            chasing = false;
            bufferedUntil = -1;
            strideTicks = 0;
            strikeAim = null;
        }

        Fighter(ServerPlayer p, int side, boolean evolved, int adapted) {
            this.p = p; this.side = side; this.evolved = evolved; this.adapted = adapted;
            steps = new ShinjukuMotion.Steps(side == 1);
            anchor = p.position();
        }
        boolean red() { return side == 1; }
        boolean infinity() { return !red() && held == 4; }
        void gain(int value) { energy = Math.min(300, energy + value); }
        void stop() {
            if (held >= 0 || guard > 0) until = 0;
            held = -1; guard = 0; amplify = extraPunch = false; need = 0;
        }
        Actor packet(int t) {
            int[] cd = new int[6];
            for (int i = 0; i < 6; i++) cd[i] = Math.max(0, ready[i] - Math.max(t, 0));
            int current = until > t ? pose : guard > 0 ? (amplify ? 11 : 6) : infinity() ? 15 : held == 5 ? 8 : held >= 0 ? 19 : 0;
            return new Actor(p.getId(), red(), evolved, Integer.bitCount(adapted), current, Math.max(0, t - since),
                    hp, energy, held, held < 0 ? 0 : t - began, need, Math.max(0, counter - Math.max(0, t)), steps.charges(),
                    fire | (stunned > t && t >= 0 ? 4 : 0) | (amplify ? 8 : 0)
                            | (aftershockTick == t ? ShinjukuNet.AFTERSHOCK_FLAG : 0), cd);
        }
    }

    ShinjukuCombat(ServerPlayer a, ServerPlayer b, ShinjukuRoundRules rules, ShinjukuArena arena,
                   boolean incarnate, int adapted, int round) {
        this.rules = rules; this.arena = arena; this.round = round;
        red = new Fighter(a, 1, incarnate, adapted);
        blue = new Fighter(b, 2, rules.inherited(), 0);
        // 给原版欢迎、全局漫画和双方开场运镜各自留出完整播放时间，重赛只做短倒数。
        time = rules.count() == 1 ? -390 : -26;
    }
    Fighter fighter(ServerPlayer player) { return red.p == player ? red : blue.p == player ? blue : null; }
    Fighter rival(Fighter f) { return f == red ? blue : red; }
    boolean over() { return rules.loser() != 0; }
    void send(CustomPacketPayload payload) {
        if (!red.p.hasDisconnected()) ServerPlayNetworking.send(red.p, payload);
        if (!blue.p.hasDisconnected()) ServerPlayNetworking.send(blue.p, payload);
        RivalBladesArenaViewer.broadcast(this, payload);
    }
    void fx(Fighter f, int kind, Vec3 from, Vec3 to, int ticks) {
        send(new Fx(kind, f.p.getId(), from, to, ticks));
    }
    void pose(Fighter f, int kind, int ticks) {
        f.pose = kind; f.since = time; f.until = time + ticks; dirty = true;
    }
    double safe() { return Math.max(4, ShinjukuLayout.RADIUS - Math.max(0, time - 1400) * .1215); }
    @Override public boolean canWatch(ServerPlayer p) {
        return !p.getUUID().equals(red.p.getUUID()) && !p.getUUID().equals(blue.p.getUUID());
    }

    @Override public void prepareViewer(ItemStack stack) {
        stack.set(DataComponents.ITEM_NAME, Component.translatable("shinjuku.viewer"));
        stack.set(DataComponents.LORE, new ItemLore(List.of(Component.translatable("shinjuku.viewer.tip", Component.keybind("key.use")))));
    }

    @Override public CustomPacketPayload forAngle(CustomPacketPayload payload, int angle) {
        if (payload instanceof State frame) return new View(angle, red.p.getUUID(), blue.p.getUUID(), frame);
        return payload;
    }

    @Override public void startWatching(ServerPlayer p, int angle, boolean entering) {
        ServerPlayNetworking.send(p, forAngle(snapshot(), angle));
        if (!entering) return;
        // 补齐正在飞行的术式、残留的苍和蓄力。只在首次进入补发，不因切镜重播。
        for (Shot shot : shots) {
            int age = Math.max(0, time - shot.start);
            if (age >= shot.duration) continue;
            int kind = shot.charged && shot.kind >= 16 && shot.kind <= 18
                    ? ShinjukuNet.CHARGED_BLUE + shot.kind - 16 : shot.kind;
            Vec3 from = shot.kind == 13 || shot.kind >= 16 && shot.kind <= 18
                    ? shot.from.lerp(shot.to, (double)age / shot.duration) : shot.from;
            ServerPlayNetworking.send(p, new Fx(kind, shot.f.p.getId(), from, shot.to, shot.duration - age));
        }
        if (well != null && well.expires() > time)
            ServerPlayNetworking.send(p, new Fx(ShinjukuNet.GATHER, blue.p.getId(), well.center(), well.center(), well.expires() - time));
        for (Fighter f : List.of(red, blue)) {
            if (f.held < 0) continue;
            int kind = f.infinity() ? 15 : f.held == 5 ? 8 : 19;
            ServerPlayNetworking.send(p, new Fx(kind, f.p.getId(), f.p.getEyePosition(), f.p.position(),
                    Math.max(1, f.began + f.need - time)));
        }
    }

    @Override public void stopWatching(ServerPlayer p) {
        ServerPlayNetworking.send(p, new Fx(ShinjukuNet.STOP_WATCH, round, Vec3.ZERO, Vec3.ZERO, 0));
    }

    private State snapshot() {
        return new State(round, time, domain.phase, domain.owner, domain.remaining, domain.pressure,
                domain.share, arena.center(), axis, domain.radius, safe(), red.packet(time), blue.packet(time));
    }

    void sync() {
        domain.measure(red.hp, blue.hp);
        send(snapshot());
        dirty = false;
    }
    boolean home(Fighter f) { return domain.home(f.side, f.p.position().subtract(arena.center()).dot(axis)); }
    boolean canAct(Fighter f) {
        return f != null && !over() && time >= 0 && time >= f.stunned && GameUtils.isPlayerAliveAndSurvival(f.p);
    }

    boolean expand(ServerPlayer player) {
        Fighter f = fighter(player);
        if (!canAct(f) || !domain.open(f.side, f.p.distanceTo(rival(f).p), f.energy)) return false;
        f.energy -= 200;
        f.stop();
        f.punching = false;
        f.interruptMovement();
        pose(f, 20, 20);
        fx(f, 20, f.p.getEyePosition(), rival(f).p.position(), 25);
        if (domain.inside()) enterDomain();
        sync();
        return true;
    }
    private void enterDomain() {
        shots.clear(); well = null;
        red.interruptMovement(); blue.interruptMovement();
        Vec3 dir = blue.p.position().subtract(red.p.position()).multiply(1, 0, 1);
        axis = dir.lengthSqr() < .001 ? new Vec3(1, 0, 0) : dir.normalize();
        double span = Math.clamp(dir.length() * .5, 1.5, domain.radius - 3);
        move(red.p, arena.center().subtract(axis.scale(span)));
        move(blue.p, arena.center().add(axis.scale(span)));
        domain.measure(red.hp, blue.hp);
        fx(domain.owner == 2 ? blue : red, ShinjukuNet.CLASH, arena.center(), axis, 18);
        if (domain.phase == DomainClashRules.SURE) sure();
    }
    private void sure() {
        if (domain.owner == 2) {
            red.stop();
            red.interruptMovement();
            red.anchor = red.p.position();
            immobilize(red, DomainClashRules.VOID_BIND_TICKS);
            adapt(8);
        }
    }
    private void domainTick() {
        int old = domain.phase;
        if (old == DomainClashRules.SURE && domain.owner == 1 && domain.remaining % 10 == 0) {
            hit(red, 2, 23, Vec3.ZERO, true, true);
            fx(red, 10, blue.p.position().add(-1, .2, -1), blue.p.position().add(1, 2, 1), 5);
        }
        domain.tick(red.hp, blue.hp);
        if (old == domain.phase) return;
        dirty = true;
        if (old == DomainClashRules.SIGN) enterDomain();
        else if (domain.phase == DomainClashRules.SURE) {
            sure();
            fx(domain.owner == 1 ? red : blue, ShinjukuNet.BREAK, arena.center(), axis, 18);
        } else if (domain.phase == DomainClashRules.BURN) {
            red.stop(); blue.stop(); shots.clear(); well = null;
            red.interruptMovement(); blue.interruptMovement();
            fx(red, ShinjukuNet.COLLAPSE, arena.center(), axis, 16);
        }
    }

    void input(ServerPlayer player, Input msg) {
        Fighter f = fighter(player);
        int slot = msg.slot();
        if (f == null || msg.round() != round || time < 0 || over() || slot < 0) return;
        if (msg.action() == ShinjukuNet.DASH ? slot < 8 || slot > 16 : slot >= 6) return;
        if (msg.action() == ShinjukuNet.CANCEL) {
            f.queuedUntil = -1;
            if (f.infinity()) f.ready[4] = time + 80;
            f.punching = false;
            f.bufferedUntil = -1;
            if (f.strikeAim != null || f.chasing) f.interruptMovement();
            f.pursueUntil = f.closeUntil = -1;
            f.stop(); return;
        }
        if (msg.action() == ShinjukuNet.UNBLOCK) { f.guard = 0; f.amplify = false; return; }
        if (slot == 0 && msg.action() == ShinjukuNet.RELEASE) {
            f.punching = false; f.closeUntil = -1;
            if (f.chasing) { f.strideTicks = 0; f.chasing = false; }
            return;
        }
        // 客户端只传按下、松开；攻击间隔和一次提前输入由服务端掌握。
        if (slot == 0 && msg.action() == ShinjukuNet.PRESS) {
            if (f.held >= 0 || time == f.lastPress) return;
            f.lastPress = time;
            f.punching = true;
            f.bufferedUntil = time + 3;
            return;
        }
        // 硬直禁止起手，但已通过打断判定的咏唱仍可松键释放。
        if (msg.action() == ShinjukuNet.RELEASE) {
            if (f.held != slot) return;
            boolean charged = time - f.began >= f.need;
            if (f.infinity()) f.ready[4] = time + 80;
            f.stop();
            if (!f.red() && slot >= 1 && slot <= 3 && domain.phase != DomainClashRules.BURN
                    && GameUtils.isPlayerAliveAndSurvival(player)) cast(f, slot, charged);
            return;
        }
        if (!canAct(f)) return;
        boolean burn = domain.phase == DomainClashRules.BURN;
        if (msg.action() == ShinjukuNet.DASH) {
            if (burn || domain.voidLocked(f.side) || domain.phase == DomainClashRules.SIGN && domain.owner == f.side) return;
            f.queuedDirection = slot;
            f.queuedUntil = time + 3;
            tryDash(f);
            return;
        }
        if (msg.action() == ShinjukuNet.BLOCK) {
            if (f.red() && f.evolved && f.held >= 3 && f.held <= 4 && !f.extraPunch && time >= f.ready[0]) {
                f.extraPunch = true; punch(f); return;
            }
            if (slot != 0 || f.held >= 0 || time < f.guardReady || f.guard != 0 || f.lastBlock == time) return;
            f.lastBlock = time;
            f.punching = false;
            f.bufferedUntil = -1;
            if (f.strikeAim != null || f.chasing) f.interruptMovement();
            f.pursueUntil = f.closeUntil = -1;
            f.guard = time + 1; f.guardReady = time + 12;
            f.amplify = f.red() && player.isShiftKeyDown() && !burn;
            pose(f, f.amplify ? 11 : 6, 4); return;
        }
        if (msg.action() != ShinjukuNet.PRESS || time == f.lastPress || time < f.ready[slot] || f.held >= 0) return;
        f.lastPress = time;
        f.punching = false;
        f.bufferedUntil = -1;
        if (burn || f.amplify || time < f.lock || (domain.phase == DomainClashRules.SIGN && domain.owner == f.side)) return;
        f.guard = 0;
        if (slot == 5 && (f.energy < 60 || f.hp >= HEALTH)) return;
        if (f.red() && slot <= 2) { cast(f, slot, false); return; }
        if (f.red() && (slot == 3 && f.fire != 3 || slot == 4 && Integer.bitCount(f.adapted) < 3)) return;
        if (!f.red() && slot == 4 && f.energy < 4) return;
        f.held = slot; f.began = time; f.extraPunch = false;
        f.need = ShinjukuTechniques.chant(f.red(), slot, f.evolved, home(f));
        if (slot == 5) { f.energy -= 60; f.ready[5] = time + 300; }
        pose(f, slot == 5 ? 8 : f.infinity() ? 15 : 19, f.need);
        fx(f, f.infinity() ? 15 : slot == 5 ? 8 : 19, player.getEyePosition(), player.position(), f.need);
    }

    private void tryDash(Fighter f) {
        if (time > f.queuedUntil || !f.steps.ready(time) || !canAct(f)) return;
        f.queuedUntil = -1;
        if (domain.phase == DomainClashRules.BURN || domain.voidLocked(f.side)
                || domain.phase == DomainClashRules.SIGN && domain.owner == f.side) return;
        Vec3 dir = ShinjukuMotion.direction(f.p.getYRot(), f.queuedDirection);
        double reach = ShinjukuMotion.dashRange(f.red(), dir, rival(f).p.position().subtract(f.p.position()));
        if (!stride(f, dir, reach, 6)) return;
        f.steps.spend(time);
        f.dashDirection = f.queuedDirection;
        if (f.infinity()) f.ready[4] = time + 80;
        // 短冲保留已开启展延的起始刻，不刷新持续时间或精防窗口。
        if (!f.amplify) f.stop();
        f.strikeAim = null;
        f.pursueUntil = f.closeUntil = f.bufferedUntil = -1;
        f.chasing = false;
        f.lock = time; f.ready[0] = time + f.strideTicks - 1;
        pose(f, 7, 8);
    }

    /** 由短脉冲驱动普通碰撞移动，决斗中不以传送代替冲刺。 */
    private boolean stride(Fighter f, Vec3 dir, double distance, int ticks) {
        if (domain.voidLocked(f.side)) return false;
        ServerPlayer p = f.p;
        Vec3 offset = p.position().subtract(arena.center());
        double cap = domain.inside() ? Math.sqrt(Math.max(0, domain.radius * domain.radius
                - Math.pow(offset.y + 1.8, 2))) - .65 : ShinjukuLayout.RADIUS - .45;
        if (cap <= 0) return false;
        double reach = Math.min(distance, ShinjukuMotion.room(offset, dir, cap));
        double open = 0;
        for (double n = .15; n < reach + .15; n += .15) {
            double step = Math.min(n, reach);
            if (!p.level().noCollision(p, p.getBoundingBox().move(dir.scale(step)))) break;
            open = step;
        }
        if (open < .35) return false;
        f.stride = dir; f.strideLeft = open; f.strideTicks = ticks;
        f.dashDirection = 0;
        if (ticks >= 5) fx(f, 7, p.position(), p.position().add(dir.scale(open)), ticks + 4);
        return true;
    }

    /** 敌人已经被推开后才追，避免贴身时冲过头。只消耗本次命中的短窗口，不占用主动冲刺。 */
    private void closeGap(Fighter f) {
        if (!f.punching || f.closeUntil < time || f.strideTicks != 0 || f.held >= 0 || !canAct(f)) return;
        Vec3 forward = ShinjukuMotion.forward(f.p.getYRot());
        Vec3 target = rival(f).p.position().subtract(f.p.position());
        if (!ShinjukuMotion.inFront(forward, target) || !f.p.hasLineOfSight(rival(f).p)) {
            f.closeUntil = f.pursueUntil = -1;
            return;
        }
        double gap = target.horizontalDistance();
        if (gap < 2.05) return;
        Vec3 dir = ShinjukuMotion.pursuit(forward, target);
        if (stride(f, dir, Math.min(gap - 1.48, f.strikeKind >= 4 ? 3.4 : 2.1), 3)) {
            f.chasing = true;
            fx(f, ShinjukuNet.PURSUIT, f.p.position(), f.p.position().add(dir.scale(f.strideLeft)), 5);
        }
        f.closeUntil = -1;
    }

    private void advanceStride(Fighter f) {
        if (f.strideTicks <= 0) return;
        ServerPlayer p = f.p;
        if (f.chasing) {
            Vec3 target = rival(f).p.position().subtract(p.position());
            Vec3 forward = ShinjukuMotion.forward(p.getYRot());
            if (!ShinjukuMotion.inFront(forward, target) || target.horizontalDistance() < 1.48 || !p.hasLineOfSight(rival(f).p)) {
                f.strideTicks = 0; f.chasing = false;
                return;
            }
            f.strideLeft = Math.min(f.strideLeft, target.horizontalDistance() - 1.33);
        }
        boolean dash = f.dashDirection != 0;
        double speed = f.strideLeft / f.strideTicks;
        if (dash) {
            f.stride = ShinjukuMotion.steer(f.stride, ShinjukuMotion.direction(p.getYRot(), f.dashDirection), f.red());
            speed = ShinjukuMotion.dashSpeed(f.strideLeft, f.strideTicks, f.red());
            if (domain.inside()) {
                Vec3 offset = p.position().subtract(arena.center());
                double cap = Math.sqrt(Math.max(0, domain.radius*domain.radius - Math.pow(offset.y + 1.8, 2))) - .65;
                speed = Math.min(speed, ShinjukuMotion.room(offset, f.stride, Math.max(0, cap)));
            }
        } else if (f.strideTicks == 1) speed *= .45;
        else if (f.strideTicks == 2) speed *= .82;
        Vec3 push = f.stride.scale(speed);
        if (!arena.contains(p.position().add(push)) || !p.level().noCollision(p, p.getBoundingBox().expandTowards(push))) {
            f.strideTicks = 0;
            push = Vec3.ZERO;
        } else {
            f.strideTicks--;
            f.strideLeft -= speed;
        }
        if (f.strideTicks == 0) {
            f.chasing = false;
            if (dash) fx(f, ShinjukuNet.BRAKE, p.position(), p.position().add(f.stride), 7);
            f.dashDirection = 0;
        }
        p.setDeltaMovement(push.x, Math.min(0, p.getDeltaMovement().y), push.z);
        p.hurtMarked = true;
    }

    /** 按整步采样，避免浮点累加使整格终点短一截；完全贴墙时不消耗技能。 */
    static boolean dash(ServerPlayer p, int distance) {
        Vec3 dir = ShinjukuMotion.forward(p.getYRot());
        Vec3 target = p.position();
        for (int i = 1; i <= distance * 5; i++) {
            Vec3 delta = dir.scale(i / 5.0);
            if (!p.level().noCollision(p, p.getBoundingBox().expandTowards(delta))) break;
            target = p.position().add(delta);
        }
        if (target.equals(p.position())) return false;
        move(p, target);
        return true;
    }
    private static void move(ServerPlayer p, Vec3 pos) {
        p.teleportTo(pos.x, pos.y, pos.z); p.setDeltaMovement(Vec3.ZERO); p.fallDistance = 0; p.hurtMarked = true;
    }
    private void punch(Fighter f) {
        boolean black = time < f.counter;
        if (time > f.chainUntil || black) f.combo = 0;
        int step = f.combo++ % 4;
        if (!f.amplify) f.guard = 0;
        f.chainUntil = time + 22; f.counter = 0;
        f.bufferedUntil = -1;
        int kind = black ? 5 : step + 1;
        f.ready[0] = time + ShinjukuTechniques.meleeInterval(f.red(), kind);
        f.lock = time + (step == 2 ? 1 : step == 3 ? 8 : 4);
        pose(f, kind, 6);
        Vec3 forward = ShinjukuMotion.forward(f.p.getYRot());
        Vec3 target = rival(f).p.position().subtract(f.p.position());
        boolean chase = time <= f.pursueUntil && ShinjukuMotion.inFront(forward, target) && f.p.hasLineOfSight(rival(f).p);
        f.pursueUntil = f.closeUntil = -1;
        Vec3 dir = chase ? ShinjukuMotion.pursuit(forward, target) : forward;
        double distance = ShinjukuMotion.followThrough(kind, forward, target, chase);
        if (f.strideTicks == 0) stride(f, dir, distance, 3);
        f.strikeAim = f.p.getLookAngle();
        if (chase) f.strikeAim = dir.scale(f.strikeAim.horizontalDistance()).add(0, f.strikeAim.y, 0);
        double trail = f.strideTicks > 0 ? Math.clamp(f.strideLeft, .6, 3.2) : .6;
        fx(f, ShinjukuNet.SWING, chest(f), chest(f).add(dir.scale(trail)), 5);
        f.strikeKind = kind;
        f.strikeTick = time + (kind >= 4 ? 2 : 1);
    }

    /** 随拳向前逐刻扫过一次，接触即消耗这次判定，精防与无下限不会被同一拳再次命中。 */
    private void strike(Fighter f) {
        if (time < f.strikeTick) return;
        if (time > f.strikeTick + 3 || !canAct(f)) { f.strikeAim = null; return; }
        // 第四击后的保护可能与下一拳首个接触刻重叠，保护期不扣血，也不提前吃掉整拳。
        if (time < rival(f).protectedUntil) return;
        Vec3 look = f.strikeAim;
        int kind = f.strikeKind;
        boolean black = kind == 5;
        int step = kind - 1;
        Vec3 start = f.p.getEyePosition(), end = clip(f.p, start, start.add(look.scale(3.5)));
        if (!intersects(rival(f), start, end, .38)) return;
        f.strikeAim = null;
        int damage = black ? 10 : step == 3 ? 5 : step == 2 ? 3 : 2;
        if (hit(f, damage, kind, Vec3.ZERO, f.amplify, false)) {
            fx(f, kind, start, chest(rival(f)), black ? 9 : 5);
            if (black) f.gain(18);
        }
    }
    private void cast(Fighter f, int slot, boolean charged) {
        int kind = f.red() ? slot + 8 : slot + 15;
        if (f.red() && slot >= 3) kind = slot == 3 ? 13 : 14;
        int cd = ShinjukuTechniques.cooldown(kind);
        if (f.red() && slot <= 2 && home(f)) cd = Math.round(cd * .85f);
        f.ready[slot] = time + cd;
        f.lock = time + (slot <= 2 ? f.red() && home(f) ? 3 : 4 : 9);
        if (kind == 13) f.fire = 0;
        int range = ShinjukuTechniques.range(kind, charged);
        Vec3 from = f.p.getEyePosition(), dir = f.p.getLookAngle();
        Vec3 to = from.add(dir.scale(range));
        if (!f.red() && dir.y < 0) {
            // 抬起同层低瞄，不把从天台向下层的射线改成平射。校正后重新检测墙壁。
            double floor = arena.center().y;
            var aimed = f.p.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, f.p));
            if (aimed.getType() == HitResult.Type.BLOCK && aimed.getDirection() == Direction.UP
                    && aimed.getLocation().y <= f.p.getY() + .55) floor = Math.max(floor, aimed.getLocation().y);
            to = ShinjukuMotion.orbEnd(from, dir, f.p.getYRot(), range, floor, kind);
            dir = to.subtract(from).normalize();
        }
        if (!ShinjukuTechniques.throughCover(kind)) to = clip(f.p, from, to);
        // 穿透仅限当前战区，飞行物从不查询沿线其他玩家。
        double bound = domain.inside() ? domain.radius : ShinjukuLayout.RADIUS;
        Vec3 rel = from.subtract(arena.center());
        double dot = rel.dot(dir);
        double limit = Math.max(0, -dot + Math.sqrt(Math.max(0, dot * dot + bound * bound - rel.lengthSqr())));
        if (to.distanceTo(from) > limit) to = from.add(dir.scale(limit));
        int flight = switch (kind) {
            case 14 -> 12;
            case 9 -> 3;
            case 10 -> 8;
            default -> Math.max(3, (int)Math.ceil(from.distanceTo(to) / (kind == 16 ? ShinjukuBlue.SPEED : 2.2)));
        };
        pose(f, kind, 10);
        if (kind == 16) lastBlueTarget = red.p.position();
        int visual = charged && !f.red() ? ShinjukuNet.CHARGED_BLUE + slot - 1 : kind;
        fx(f, visual, from, to, flight);
        shots.add(new Shot(f, kind, from, to, time, flight, charged));
    }

    private static Vec3 clip(ServerPlayer p, Vec3 a, Vec3 b) {
        return p.level().clip(new ClipContext(a, b, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getLocation();
    }
    private static boolean clearLine(ServerPlayer p, Vec3 from, Vec3 to) {
        return clip(p, from, to).distanceToSqr(to) < 1.0E-6;
    }
    private static Vec3 chest(Fighter f) { return f.p.position().add(0, 1, 0); }
    private static boolean intersects(Fighter f, Vec3 a, Vec3 b, double size) {
        var box = f.p.getBoundingBox().inflate(size);
        return box.contains(a) || box.clip(a, b).isPresent();
    }
    private record Shot(Fighter f, int kind, Vec3 from, Vec3 to, int start, int duration, boolean charged) {}
    private boolean progress(Shot s) {
        int age = time - s.start;
        if (age <= 0) return false;
        Fighter f = s.f, enemy = rival(f);
        Vec3 direction = s.to.subtract(s.from).normalize();
        boolean end = age >= s.duration;
        if (s.kind == 12 || s.kind == ShinjukuNet.MERGE) {
            if (end) {
                boolean merge = s.kind == ShinjukuNet.MERGE;
                fx(f, merge ? ShinjukuNet.PURPLE_NOVA : ShinjukuNet.BURST, s.from, s.to, merge ? 18 : 10);
                if (chest(enemy).distanceTo(s.to) < (merge ? 6.5 : 2.8))
                    hit(f, merge ? ShinjukuTechniques.power(s.kind, true) : 12, s.kind, direction.scale(.9), !merge, false);
            }
            return end;
        }
        if (s.kind <= 10 || s.kind == 14) {
            if (end || s.kind == 10 && (age == 2 || age == 5)) {
                if (end) arena.scar(s.from, s.to);
                if (intersects(enemy, s.from, s.to, s.kind == 10 ? 1.1 : s.kind == 14 ? .62 : .28)) {
                    if (hit(f, ShinjukuTechniques.power(s.kind, false), s.kind, direction.scale(.12), s.kind == 14, false)) {
                        if (s.kind != 14) f.fire |= s.kind == 9 ? 1 : 2;
                    }
                }
            }
            return end;
        }
        Vec3 a = s.from.lerp(s.to, (age - 1.0) / s.duration), b = s.from.lerp(s.to, (double)age / s.duration);
        if (s.kind == 16) {
            Vec3 movement = enemy.p.position().subtract(lastBlueTarget);
            lastBlueTarget = enemy.p.position();
            // 救援、重连等远距离传送不是一次穿过弹道的冲刺。
            Vec3 contact = ShinjukuBlue.contact(a, b, enemy.p.getBoundingBox(), movement.lengthSqr() > 36 ? Vec3.ZERO : movement);
            if (contact != null && !clearLine(enemy.p, chest(enemy), contact)) contact = null;
            if (contact == null && !end) return false;
            Vec3 center = contact == null ? b : contact;
            well = new ShinjukuBlue(center, time + ShinjukuBlue.DURATION, s.charged);
            // 只在直击时截停原有位移。后续吸附不续硬直，也不再取消新冲刺。
            if (contact != null && time >= enemy.protectedUntil && !dampens(16)) enemy.interruptMovement();
            fx(f, ShinjukuNet.GATHER, center, center, ShinjukuBlue.DURATION);
            return true;
        }
        // 赫确实瞄准苍时，跳过沿途敌人，交汇爆炸只结算一次。
        if (s.kind == 17 && well != null && well.intersects(a, s.to) && clearLine(f.p, a, well.center())) {
            if (!well.intersects(a, b)) return false;
            fx(f, ShinjukuNet.MERGE, a, well.center(), 13);
            shots.add(new Shot(f, ShinjukuNet.MERGE, a, well.center(), time, 13, true));
            well = null;
            return true;
        }
        boolean contact = intersects(enemy, a, b, s.kind == 18 ? 1.05 : .43);
        if (!contact && !end) return false;
        boolean furnace = s.kind == 13 && domain.phase == DomainClashRules.SURE && domain.owner == 1;
        if (furnace || contact) {
            int amount = ShinjukuTechniques.power(s.kind, s.kind == 13 ? furnace : s.charged);
            hit(f, amount, s.kind, direction.scale(s.kind == 17 ? 1.6 : .5), furnace || s.kind == 18 && s.charged, furnace);
        }
        if (s.kind == 18 || s.kind == 13) arena.scar(s.from, b);
        int burst = furnace ? ShinjukuNet.ARROW : switch (s.kind) {
            case 13 -> ShinjukuNet.FIRE_END;
            case 17 -> ShinjukuNet.RED_END;
            default -> ShinjukuNet.PURPLE_END;
        };
        fx(f, burst, s.from, b, furnace ? 20 : s.kind == 18 ? 14 : 10);
        return true;
    }
    /** 苍的接触、逐刻吸附与内爆均以当刻面向施术者的姿态为准。 */
    private boolean dampens(int kind) {
        return red.amplify && ShinjukuTechniques.dampens(kind, red.amplify,
                red.p.getLookAngle().dot(blue.p.position().subtract(red.p.position())) >= 0,
                red.dashDirection != 0, red.strikeAim != null || time < red.ready[0]);
    }

    private void tickWell() {
        Vec3 target = chest(red);
        boolean reachable = well.inRange(target) && clearLine(red.p, target, well.center());
        if (time >= well.expires()) {
            if (reachable) hit(blue, ShinjukuTechniques.power(16, well.charged()), 16, Vec3.ZERO, false, false);
            fx(blue, ShinjukuNet.BLUE_END, well.center(), well.center(), 12);
            well = null;
        } else if (reachable) {
            if (domain.voidLocked(red.side) || dampens(16)) return;
            Vec3 pull = well.pull(target, time < red.protectedUntil || red.dashDirection != 0);
            if (pull == null) return;
            red.p.setDeltaMovement(pull);
            red.p.hurtMarked = true;
        }
    }
    private void adapt(int bit) {
        if (red.amplify || Integer.bitCount(red.adapted) >= 3 || (red.adapted & bit) != 0) return;
        red.adapted |= bit;
        if (Integer.bitCount(red.adapted) == 3) {
            Vec3 target = chest(blue);
            pose(red, 12, 14);
            fx(red, 12, chest(red), target, 18);
            shots.add(new Shot(red, 12, chest(red), target, time, 18, false));
        }
    }
    private void immobilize(Fighter f, int ticks) {
        if (time + ticks <= f.stunned) return;
        f.stunned = time + ticks;
        if (!domain.voidLocked(f.side)) f.anchor = f.p.position();
    }
    private boolean hit(Fighter source, int amount, int kind, Vec3 push, boolean pierce, boolean sure) {
        if (over()) return false;
        Fighter f = rival(source);
        if (!sure && time < f.protectedUntil) return false;
        if (!sure && !pierce && f.infinity()) {
            if (kind <= 5) source.interruptMovement();
            fx(f, ShinjukuNet.DEFLECT, chest(f), chest(source), 8);
            return false;
        }
        boolean blocked = !sure && !pierce && f.guard > 0 && !f.amplify
                && f.p.getLookAngle().dot(source.p.position().subtract(f.p.position())) >= 0;
        if (blocked) {
            if (time - (f.guard - 1) < 4) {
                if (kind <= 5) source.interruptMovement();
                f.counter = time + 12; f.lock = time; f.ready[0] = time;
                f.steps.parry();
                f.gain(12); f.guard = 0; pose(f, 22, 6);
                fx(f, 22, chest(f), chest(source), 6);
                return false;
            }
        }
        amount = techniques.total(kind, amount, !source.red() && source.evolved);
        if (!source.red()) {
            amount = Math.max(1, Math.round(amount * 0.675F));
        }
        boolean dampened = !sure && !pierce && f.red() && dampens(kind);
        amount = ShinjukuTechniques.defendedDamage(amount, blocked, dampened);
        if (blocked && time - f.lastGain >= 8) { f.gain(4); f.lastGain = time; }
        if (!dampened) f.interruptMovement();
        if (!source.red() && kind >= 16) adapt(kind == 16 ? 1 : kind == 17 ? 2 : 4);
        if (!blocked && f.held >= 0 && ShinjukuTechniques.interrupts(f.red(), f.held, amount, f.p.getRandom().nextInt(100))) {
            if (f.infinity()) f.ready[4] = time + 80;
            f.stop();
        }
        if (time - f.lastHit > 15) f.streak = 0;
        f.lastHit = time;
        if (!sure && ++f.streak >= 4) { f.protectedUntil = time + 9; f.streak = 0; }
        else if (!blocked && f.guard == 0) immobilize(f, ShinjukuTechniques.stun(kind, amount, f.streak));
        if (time - source.lastGain >= 8) { source.gain(kind <= 5 ? 9 : 7); source.lastGain = time; f.gain(5); }
        pose(f, 21, 4);
        int impact = blocked || dampened ? ShinjukuNet.BLOCKED : kind == 9 || kind == 10 || kind == 14 || kind == 23
                ? ShinjukuNet.CUT_HIT : amount >= 5 ? ShinjukuNet.HEAVY_HIT : ShinjukuNet.IMPACT;
        fx(f, impact, chest(source), chest(f), amount >= 10 ? 12 : amount >= 5 ? 9 : 6);
        if (kind <= 5) {
            Vec3 recoil = ShinjukuMotion.recoil(kind, f.p.position().subtract(source.p.position()),
                    ShinjukuMotion.forward(source.p.getYRot()), blocked);
            if (!domain.voidLocked(f.side)) {
                f.p.setDeltaMovement(recoil);
                f.p.hurtMarked = true;
            }
            if (!blocked) {
                source.pursueUntil = time + 12;
                source.closeUntil = Math.min(time + 5, source.ready[0] - 1);
            }
        } else if (ShinjukuTechniques.sustained(kind) && amount >= 4) {
            // 命中、格挡、打断、适应和回咒力只判一次。已经命中的余波不随换招消失。
            var wave = new Aftershock(time, amount, kind == 16 ? well.center() : null, push,
                    blocked || dampened ? time : f.stunned);
            aftershocks.add(wave);
            pulse(wave, 0);
            return true;
        } else if (!dampened && push.lengthSqr() > 0 && !domain.voidLocked(f.side)) {
            f.p.setDeltaMovement(push.add(0, .1, 0)); f.p.hurtMarked = true;
        }
        damage(f, amount);
        return true;
    }
    private record Aftershock(int start, int total, Vec3 attraction, Vec3 push, int controlUntil) {}

    private void pulse(Aftershock wave, int index) {
        if (time < wave.controlUntil && red.lastHit == wave.start && time >= red.protectedUntil && red.strideTicks == 0
                && !domain.voidLocked(red.side)
                && (wave.attraction == null || wave.attraction.distanceToSqr(chest(red)) < 36
                && clearLine(red.p, chest(red), wave.attraction))) {
            // 苍往内收，赫与茈沿原弹道推开；只在本次硬直内施力，不续锁、不覆盖脱身冲刺。
            Vec3 force = wave.attraction == null ? wave.push.add(0, .1, 0)
                    : wave.attraction.subtract(chest(red)).scale(.12);
            Vec3 impulse = force.scale(index == 0 ? .6 : .36 / index);
            red.p.setDeltaMovement(impulse);
            red.p.hurtMarked = true;
        }
        if (index > 0) red.aftershockTick = time;
        damage(red, ShinjukuTechniques.pulse(wave.total, index));
    }

    private void tickAftershocks() {
        for (int i = aftershocks.size() - 1; i >= 0 && !over(); i--) {
            Aftershock wave = aftershocks.get(i);
            int age = time - wave.start;
            if (age % 3 != 0) continue;
            pulse(wave, age / 3);
            if (age >= 9) aftershocks.remove(i);
        }
    }

    private void damage(Fighter f, int amount) {
        if (over()) return;
        ShinjukuDuel.damage(f.p, rival(f).p, amount, () -> rules.finish(f.side));
        f.hp = DreamHealthComponent.KEY.get(f.p).currentHealth();
        domain.measure(red.hp, blue.hp);
        dirty = true;
    }
    private void tickFighter(Fighter f) {
        ServerPlayer p = f.p;
        arena.rescue(p, f.red());
        f.steps.tick(time);
        tryDash(f);
        if ((f.punching || time <= f.bufferedUntil) && f.held < 0 && canAct(f)
                && time >= f.ready[0] && (time >= f.lock || f.counter > time)
                && !(domain.phase == DomainClashRules.SIGN && domain.owner == f.side)) punch(f);
        closeGap(f);
        advanceStride(f);
        if (f.strikeAim != null) {
            strike(f);
            if (over()) return;
        }
        if (domain.voidLocked(f.side)) {
            f.interruptMovement();
            if (p.distanceToSqr(f.anchor) > .01) move(p, f.anchor);
            else if (p.getDeltaMovement().lengthSqr() > 1.0E-6) {
                p.setDeltaMovement(Vec3.ZERO);
                p.hurtMarked = true;
            }
        }
        if (domain.inside()) {
            Vec3 delta = p.position().subtract(arena.center());
            double cap = Math.sqrt(Math.max(0, domain.radius * domain.radius - Math.pow(delta.y + 1.8, 2))) - .45;
            if (cap < 0 || delta.horizontalDistance() > cap) move(p, arena.center().add(delta.multiply(1, 0, 1).normalize().scale(Math.max(0, cap))));
        } else if (time >= 1400 && time % 20 == 0 && p.position().subtract(arena.center()).horizontalDistance() > safe()) {
            damage(f, 4);
        }
        if (over()) return;
        if (time % 20 == 0 && p.distanceTo(rival(f).p) <= 6 && domain.phase == 0) f.gain(2);
        if (f.guard > 0 && time - f.guard > 60) f.stop();
        if (f.held < 0) return;
        int age = time - f.began;
        if (f.infinity()) {
            f.energy = Math.max(0, f.energy - 2);
            if (f.energy == 0 || age >= f.need) { f.stop(); f.ready[4] = time + 80; }
        } else if (age >= f.need && f.held == 5) {
            f.stop();
            f.hp = DreamHealthComponent.KEY.get(p).setHealth(Math.min(HEALTH, f.hp + (time < 1400 ? 12 : 5)));
            fx(f, 8, p.position(), p.getEyePosition(), 12);
        } else if (age >= f.need && f.red()) {
            int slot = f.held; f.stop(); cast(f, slot, true);
        } else if (age > f.need + 60) f.stop();
    }
    /** 归零后不再推进战斗。首帧切到无掩体的街口，双方只同步动作，最后才允许真实死亡。 */
    boolean executionComplete() {
        if (execution < 0) {
            execution = 0;
            shots.clear(); aftershocks.clear(); well = null;
            domain.phase = DomainClashRules.IDLE;
            domain.owner = domain.pressure = domain.remaining = 0;
            for (Fighter f : List.of(red, blue)) {
                f.stop(); f.interruptMovement(); f.punching = false;
                f.anchor = arena.center().add(f.red() ? -ShinjukuNet.STAGE_X : ShinjukuNet.STAGE_X, 0, 0);
                move(f.p, f.anchor);
                pose(f, rules.loser() == f.side ? ShinjukuNet.FALL : ShinjukuNet.EXECUTE, ShinjukuNet.EXECUTION_TICKS);
            }
        } else {
            time++;
            if (++execution >= ShinjukuNet.EXECUTION_TICKS) return true;
            for (Fighter f : List.of(red, blue)) if (f.p.distanceToSqr(f.anchor) > .015) move(f.p, f.anchor);
        }
        if (execution % 2 == 0) sync();
        return false;
    }

    void tick() {
        if (over()) return;
        time++;
        if (time < 0) {
            if (time == -ShinjukuNet.OPENING_TICKS) {
                pose(red, ShinjukuNet.INTRO_POSE, ShinjukuNet.OPENING_TICKS);
                pose(blue, ShinjukuNet.INTRO_POSE, ShinjukuNet.OPENING_TICKS);
            }
            for (Fighter f : List.of(red, blue)) if (f.p.distanceToSqr(f.anchor) > .05) move(f.p, f.anchor);
        } else {
            tickAftershocks();
            if (over()) return;
            tickFighter(red);
            if (!over()) tickFighter(blue);
            if (over()) return;
            for (int i = shots.size() - 1; i >= 0 && !over(); i--) if (progress(shots.get(i))) shots.remove(i);
            if (well != null && !over()) tickWell();
            if (!over()) domainTick();
        }
        if (!over() && (dirty || time % 2 == 0)) sync();
    }
}
