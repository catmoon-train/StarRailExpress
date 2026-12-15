package org.agmas.noellesroles.game.modes.breach;

import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.modes.breach.BreachNet.*;
import org.agmas.noellesroles.game.modes.breach.map.BreachMap;

import java.util.*;
import java.util.function.BiConsumer;

import static org.agmas.noellesroles.game.modes.breach.BreachNet.Phase.*;

final class Match {
    private final ServerLevel level;
    private final BreachMap map;
    private final Map<UUID, Operator> roster = new LinkedHashMap<>();
    private final int[] score = new int[2], losses = new int[2];
    private final CompoundTag radar = new CompoundTag();
    private final SmokeFields smoke = new SmokeFields();
    private Phase phase;
    private int round, attack, time, clock, checkpoint, winner, pickupAfter;
    private Operator carrier, defuser;
    private Vec3 core;
    private String result = "";

    Match(ServerLevel level, BreachMap map, List<ServerPlayer> players) {
        this.level = level;
        this.map = map;
        var shuffled = new ArrayList<>(players);
        Collections.shuffle(shuffled);
        for (var p : shuffled) roster.put(p.getUUID(), new Operator(p, roster.size()));
        radar.putIntArray("rects", map.radar().stream().flatMapToInt(Arrays::stream).toArray());
    }
    private void each(BiConsumer<ServerPlayer, Operator> action) {
        for (var p : level.players()) {
            var o = roster.get(p.getUUID());
            if (o != null && o.online) action.accept(p, o);
        }
    }
    private void broadcast(String event, CompoundTag data) {
        each((p, o) -> BreachNet.send(p, event, data));
    }
    private void relocate(ServerPlayer p, Operator o) {
        boolean attacking = o.team == attack;
        Vec3 pos = map.spawn(attacking, o.slot);
        p.teleportTo(level, pos.x, pos.y, pos.z, attacking ? 180 : 0, 0);
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance = 0;
    }
    private void prepare(ServerPlayer p, Operator o) {
        p.setGameMode(GameType.ADVENTURE);
        relocate(p, o);
        Operator.scale(p, true);
        p.getInventory().clearContent();
        o.hp = BreachNet.MAX_HP;
    }

    private boolean taken(Operator player, Agent agent) {
        return roster.values().stream().anyMatch(other -> other != player && other.team == player.team
                && other.locked && other.agent == agent);
    }

    // 同队优先不重复；大于十人的队伍在所有角色均已锁定后允许重复。
    private void lock(Operator o) {
        if (o.locked) return;
        if (taken(o, o.agent)) {
            for (Agent candidate : Agent.DRAFT) {
                if (!taken(o, candidate) && roster.values().stream().noneMatch(a ->
                        a.team == o.team && a.locked && a.agent.role == candidate.role)) {
                    o.agent = candidate;
                    o.locked = true;
                    return;
                }
            }
            for (Agent candidate : Agent.DRAFT) {
                if (!taken(o, candidate)) { o.agent = candidate; break; }
            }
        }
        o.locked = true;
    }

    private CompoundTag lineup(int team) {
        CompoundTag data = new CompoundTag();
        roster.forEach((id, o) -> {
            if (team >= 0 && team != o.team) return;
            CompoundTag entry = new CompoundTag();
            entry.putInt("agent", o.agent.ordinal());
            entry.putBoolean("locked", o.locked);
            entry.putBoolean("online", o.online);
            entry.putString("name", o.profile.getName());
            entry.putInt("team", o.team);
            data.put(id.toString(), entry);
        });
        return data;
    }

    private void draftUpdate() {
        CompoundTag[] teams = {lineup(0), lineup(1)};
        each((p, o) -> BreachNet.send(p, "lineup", teams[o.team]));
    }

    private void draftTick() {
        if (phase == null) {
            phase = DRAFT;
            time = 30 * 20;
            map.curtains(level, true);
            each(this::prepare);
            draftUpdate();
            sync();
            return;
        }
        each((p, o) -> {
            if (!map.inBuy(o.team == attack, p.position())) relocate(p, o);
        });
        if (--time <= 0 || roster.values().stream().allMatch(o -> !o.online || o.locked)) {
            roster.values().stream().filter(o -> o.online).forEach(this::lock);
            roster.values().forEach(this::lock);
            broadcast("lineup", lineup(-1));
            begin();
        } else if (clock % 4 == 0) sync();
    }

    private void begin() {
        round++;
        attack = round <= 4 ? 0 : 1;
        phase = BUY;
        time = 25 * 20;
        boolean reset = round == 1 || round == 5;
        // 包括离线玩家，避免跨半场重连后保留旧库存。
        roster.values().forEach(o -> o.skills.beginRound(o.agent.skills, reset));
        if (reset) {
            Arrays.fill(losses, 0);
            roster.values().forEach(o -> o.cash = 800);
        }
        result = "";
        checkpoint = pickupAfter = 0;
        defuser = carrier = null;
        core = null;
        map.curtains(level, true);
        each((p, o) -> {
            p.setCamera(p);
            p.setGameMode(GameType.ADVENTURE);
            relocate(p, o);
            o.spawn(p, reset);
            if (o.team == attack && carrier == null) carrier = o;
            BreachNet.send(p, "map", radar);
        });
        sync();
        broadcast("buy", new CompoundTag());
    }
    void leave(ServerPlayer p) {
        var o = roster.get(p.getUUID());
        if (o == null) return;
        drop(p, o);
        o.online = false;
        o.hp = 0;
        if (phase == DRAFT) draftUpdate();
        Operator.scale(p, false);
        p.getInventory().clearContent();
    }
    void rejoin(ServerPlayer p) {
        var o = roster.get(p.getUUID());
        if (o == null) return;
        o.online = true;
        if (phase == DRAFT) {
            prepare(p, o);
            draftUpdate();
            sync();
            return;
        }
        BreachNet.send(p, "lineup", lineup(-1));
        o.hp = 0;
        p.setGameMode(GameType.SPECTATOR);
        BreachNet.send(p, "map", radar);
    }
    void close() {
        if (phase == null) return;
        map.curtains(level, false);
        each((p, o) -> {
            Operator.scale(p, false);
            p.setCamera(p);
            p.getInventory().clearContent();
            BreachNet.send(p, "clear", new CompoundTag());
        });
    }
    private void drop(ServerPlayer p, Operator o) {
        if (o == carrier) {
            carrier = null;
            core = map.contains(p.position()) ? p.position() : map.spawn(true, 0);
            pickupAfter = clock + 10;
        }
        if (defuser == o) defuser = null;
        o.progress = o.useUntil = 0;
    }
    private boolean near(ServerPlayer p) {
        if (core == null || core.distanceToSqr(p.position()) > 4) return false;
        return level.clip(new ClipContext(p.getEyePosition(), core.add(0, .2, 0), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS;
    }
    private void objective(ServerPlayer p, Operator o) {
        if (phase == LIVE && carrier == null && o.team == attack && clock >= pickupAfter && near(p)) {
            carrier = o;
            core = null;
        }
        boolean planting = phase == LIVE && o == carrier && map.site(p.position()) != 0;
        boolean disarming = phase == ARMED && o.team != attack && near(p) && (defuser == null || defuser == o);
        if (clock > o.useUntil || !p.onGround() || o.speed > .035 || o.reload > 0 || (!planting && !disarming)) {
            if (defuser == o) defuser = null;
            o.progress = 0;
            return;
        }
        if (planting) {
            if (++o.progress < 80) return;
            phase = ARMED;
            time = 45 * 20;
            core = p.position();
            carrier = null;
            o.progress = 0;
            roster.values().forEach(a -> { if (a.team == attack) a.earn(300); });
            broadcast("plant", new CompoundTag());
        } else {
            defuser = o;
            o.progress = Math.max(checkpoint, o.progress) + 1;
            if (o.progress >= 70) checkpoint = 70;
            if (o.progress >= 140) {
                broadcast("defuse", new CompoundTag());
                end(1 - attack, "defuse");
            }
        }
    }
    void handle(ServerPlayer p, Input input) {
        Operator o = roster.get(p.getUUID());
        if (phase == null || phase == END || o == null || !o.online || o.hp <= 0 || p.isSpectator()
                || SREGameTimeComponent.KEY.get(level).isTimeFrozen()) return;
        int value = input.value();
        if (phase == DRAFT) {
            if (o.locked || (input.action() != Action.SELECT && input.action() != Action.LOCK)
                    || value < 0 || value >= Agent.values().length) return;
            Agent choice = Agent.values()[value];
            if (taken(o, choice) && Arrays.stream(Agent.values()).anyMatch(a -> !taken(o, a))) return;
            if (choice == o.agent && input.action() == Action.SELECT) return;
            o.agent = choice;
            if (input.action() == Action.LOCK) lock(o);
            draftUpdate();
            return;
        }
        if (phase == BUY) {
            if (!map.inBuy(o.team == attack, p.position())) return;
            if (input.action() == Action.BUY) o.buy(p, value);
            if (input.action() == Action.BUY_SKILL) o.cash = o.skills.purchase(value, o.cash);
            return;
        }
        switch (input.action()) {
            case INTERACT -> o.useUntil = value == 1 ? clock + 4 : 0;
            case AIM -> o.aim = value == 1 ? clock + 5 : 0;
            case DROP -> drop(p, o);
            case SKILL -> {
                if (o.progress != 0 || o.silenced > 0) return;
                o.skills.use(value, clock, skill -> Abilities.cast(p, o, roster, skill, smoke));
            }
            case RELOAD, FIRE -> {
                var gun = o.selected(p);
                if (gun == null || gun != o.held || o.reload > 0 || o.progress > 0) return;
                int slot = gun.slot();
                CompoundTag fx = new CompoundTag();
                fx.putUUID("actor", p.getUUID());
                fx.putInt("gun", gun.ordinal());
                if (input.action() == Action.RELOAD || o.ammo[slot] == 0) {
                    if (o.ammo[slot] < gun.capacity && o.reserve[slot] > 0) {
                        o.reload = gun.reloadTicks();
                        broadcast("reload", fx);
                    }
                } else if (clock >= o.nextShot && o.lastShot != clock) {
                    if (clock - o.lastShot > 5) o.chain = 0;
                    // 仅连续开火保留不足一 tick 的余数，停火期间不积攒额外射速。
                    o.nextShot = (clock - o.nextShot < 1 ? o.nextShot : clock) + gun.period(o.chain);
                    o.lastShot = clock;
                    o.ammo[slot]--;
                    broadcast("shot", fx);
                    Combat.fire(p, o, clock, roster, (hit, damage) -> hit(p, o, hit, damage));
                    o.chain++;
                }
            }
            default -> { }
        }
    }
    private void hit(ServerPlayer p, Operator o, HitRig.Hit hit, int damage) {
        ServerPlayer target = hit.target();
        Operator victim = roster.get(target.getUUID());
        victim.damage(damage);
        CompoundTag fx = new CompoundTag();
        fx.putBoolean("head", hit.bone() == Arsenal.Bone.HEAD);
        fx.putInt("damage", damage);
        BreachNet.send(p, "hit", fx);
        BreachNet.send(target, "hurt", fx);
        if (victim.hp > 0) return;
        drop(target, victim);
        target.getInventory().clearContent();
        target.setGameMode(GameType.SPECTATOR);
        o.earn(200);
        fx.putUUID("actor", p.getUUID());
        fx.putString("killer", p.getScoreboardName());
        fx.putString("target", target.getScoreboardName());
        fx.putInt("gun", o.held.ordinal());
        fx.putInt("streak", ++o.kills);
        broadcast("kill", fx);
    }
    void tick() {
        clock++;
        if (phase == null || phase == DRAFT) { draftTick(); return; }
        if (phase == END) {
            if (--time <= 0) {
                if (score[winner] >= 5 || roster.values().stream().noneMatch(a -> a.online && a.team != winner)) finish();
                else begin();
            } else if (time % 5 == 0) sync();
            return;
        }
        smoke.tick();
        int[] live = new int[2];
        each((p, o) -> {
            if (o.hp <= 0) {
                if (p.isSpectator()) {
                    var watching = roster.get(p.getCamera().getUUID());
                    if (watching == null || watching.team != o.team || watching.hp <= 0) {
                        var ally = level.players().stream().filter(candidate -> {
                            var a = roster.get(candidate.getUUID());
                            return a != null && a.online && a.team == o.team && a.hp > 0;
                        }).findFirst().orElse(p);
                        if (ally != p.getCamera()) p.setCamera(ally);
                    }
                }
                return;
            }
            if (p.isSpectator() || !p.isAlive()) { drop(p, o); o.hp = 0; return; }
            live[o.team]++;
            if (!map.contains(p.position()) || (phase == BUY && !map.inBuy(o.team == attack, p.position()))) relocate(p, o);
            o.tick(p);
            if (o.field != null) Abilities.tick(p, o, roster);
            if (phase == LIVE || phase == ARMED) objective(p, o);
        });
        if (phase == END) return;
        if (live[1 - attack] == 0) end(attack, "wipe");
        else if (phase != ARMED && live[attack] == 0) end(1 - attack, "wipe");
        else if (--time <= 0) {
            if (phase == BUY) {
                map.curtains(level, false);
                phase = LIVE;
                time = 100 * 20;
                broadcast("live", new CompoundTag());
            } else if (phase == ARMED) {
                level.sendParticles(ParticleTypes.SONIC_BOOM, core.x, core.y + .5, core.z, 1, 0, 0, 0, 0);
                each((p, o) -> { if (p.position().distanceToSqr(core) < 144) o.hp = 0; });
                end(attack, "burst");
            } else end(1 - attack, "time");
        }
        if (phase == ARMED && time % (time <= 200 ? 5 : 20) == 0) broadcast("pulse", new CompoundTag());
        if (clock % 2 == 0) sync();
    }
    private void end(int team, String reason) {
        phase = END;
        smoke.clear();
        winner = team;
        result = reason;
        time = 100;
        score[team]++;
        losses[team] = 0;
        losses[1-team]++;
        each((p, o) -> {
            o.progress = 0;
            o.earn(o.team == team ? 3000 : Math.min(2900, 1400 + losses[o.team] * 500));
            BreachNet.send(p, o.team == team ? "win" : "loss", new CompoundTag());
        });
        sync();
    }
    private void finish() {
        var summary = SREGameRoundEndComponent.KEY.get(level);
        summary.CustomWinnerID = "breach";
        summary.CustomWinnerPlayers.clear();
        summary.players.clear();
        roster.forEach((id, o) -> {
            if (o.team == winner) summary.CustomWinnerPlayers.add(id);
            summary.players.add(summary.new RoundEndData(o.profile, o.hp == 0, o.team == winner));
        });
        summary.CustomWinnerTitle = Component.translatable("game.win.star.breach");
        summary.CustomWinnerSubtitle = Component.literal(score[winner] + "  :  " + score[1-winner]);
        summary.setWinStatus(GameUtils.WinStatus.CUSTOM_COMPONENT);
        summary.sync();
        GameUtils.stopGame(level);
    }
    private void sync() {
        int[] clouds = smoke.encode();
        each((p, o) -> {
            CompoundTag tag = new CompoundTag();
            tag.putInt("phase", phase.ordinal());
            if (clouds.length != 0) tag.putIntArray("smoke", clouds);
            tag.putInt("time", time);
            tag.putInt("round", round);
            tag.putInt("us", score[o.team]);
            tag.putInt("them", score[1-o.team]);
            tag.putBoolean("attack", o.team == attack);
            tag.putString("result", result);
            tag.putBoolean("won", o.team == winner);
            tag.putInt("hp", o.hp);
            tag.putInt("silenced", o.silenced);
            tag.putInt("field", o.fieldTicks);
            tag.putInt("guard", o.guard);
            tag.putInt("concealed", o.concealed);
            tag.putBoolean("locked", o.locked);
            tag.putInt("armor", o.armor);
            tag.putInt("cash", o.cash);
            tag.putInt("agent", o.agent.ordinal());
            tag.putIntArray("charges", o.skills.snapshot());
            tag.putInt("reload", o.reload);
            tag.putBoolean("moving", o.speed > .033 || !p.onGround());
            tag.putInt("gun", o.held == null ? -1 : o.held.ordinal());
            if (o.held != null) {
                tag.putInt("ammo", o.ammo[o.held.slot()]);
                tag.putInt("reserve", o.reserve[o.held.slot()]);
            }
            tag.putInt("primary", o.guns[0] == null ? -1 : o.guns[0].ordinal());
            tag.putInt("secondary", o.guns[1].ordinal());
            tag.putIntArray("paid", o.paid.clone());
            tag.putBoolean("carrier", carrier == o);
            tag.putInt("site", map.site(p.position()));
            tag.putInt("progress", o.progress);
            if (core != null && (phase == ARMED || o.team == attack)) {
                tag.putDouble("x", core.x);
                tag.putDouble("y", core.y);
                tag.putDouble("z", core.z);
                tag.putBoolean("near", near(p));
            }
            List<Integer> dots = new ArrayList<>();
            each((other, a) -> {
                if (p == other || a.hp == 0 || (a.team != o.team && (a.revealed <= 0 || a.concealed > 0))) return;
                dots.add(other.getBlockX());
                dots.add(other.getBlockZ());
                dots.add(a.team != o.team ? 2 : a == carrier ? 1 : 0);
            });
            tag.putIntArray("dots", dots);
            BreachNet.send(p, "state", tag);
        });
    }
}
