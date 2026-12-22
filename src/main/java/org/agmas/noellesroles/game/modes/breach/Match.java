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
    private final BreachRules rules;
    private final GearDrops gear;
    private final Set<UUID> queue = new LinkedHashSet<>();
    private final BreachVoice voice = new BreachVoice();
    private final Set<UUID> allChat = new HashSet<>();
    private final BreachMap map;
    private final Map<UUID, Operator> roster = new LinkedHashMap<>();
    private final int[] score = new int[2], losses = new int[2];
    private final CompoundTag radar = new CompoundTag();
    private final SmokeFields smoke = new SmokeFields();
    private final BreachDevices devices = new BreachDevices();
    private record Resume(int round, int hp, Vec3 position) {}
    private final Map<UUID, Resume> disconnected = new HashMap<>();
    private record Aim(int token, int expires, Vec3 origin, boolean mapped) {}
    private final Map<UUID, Aim> smokeAims = new HashMap<>();
    private int nextToken;
    private final Map<UUID, Integer> lastPing = new HashMap<>();
    private Phase phase;
    private int round, attack, time, clock, checkpoint, winner, pickupAfter;
    private Operator carrier, defuser;
    private Vec3 core;
    private String result = "";

    Match(ServerLevel level, BreachMap map, List<ServerPlayer> players) {
        this.level = level;
        this.rules = BreachRules.load(level);
        this.gear = new GearDrops(level);
        this.map = map;
        var shuffled = new ArrayList<>(players);
        Collections.shuffle(shuffled);
        for (var p : shuffled) roster.put(p.getUUID(), new Operator(p, roster.size()));
        roster.forEach((id, o) -> voice.join(id, o.team));
        radar.putIntArray("rects", map.radar().stream().flatMapToInt(Arrays::stream).toArray());
        radar.putIntArray("lanes", map.callouts().stream().flatMapToInt(Arrays::stream).toArray());
        radar.putIntArray("heights", map.heightRange());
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

    private int online(int team) {
        return (int) roster.values().stream().filter(o -> o.online && o.team == team).count();
    }

    private void admitQueued() {
        var waiting = new ArrayDeque<ServerPlayer>();
        var participation = io.wifi.starrailexpress.cca.ParticipationComponent.KEY.get(level);
        for (var id : queue) {
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(id);
            if (p != null && p.serverLevel() == level && participation.isParticipating(p)) waiting.add(p);
        }
        queue.clear();
        int[] count = {online(0), online(1)};
        var game = io.wifi.starrailexpress.cca.SREGameWorldComponent.KEY.get(level);
        boolean changed = false;
        while (!waiting.isEmpty()) {
            int team = Reinforcements.team(count[0], count[1], waiting.size());
            if (team < 0) break;
            var p = waiting.removeFirst();
            var members = roster.values().stream().filter(o -> o.team == team).toList();
            var op = new Operator(p, members.size()*2 + team);
            op.cash = (int)members.stream().filter(o -> o.online).mapToInt(o -> o.cash).average().orElse(800);
            roster.put(p.getUUID(), op);
            voice.join(p.getUUID(), team);
            lock(op);
            game.addRole(p, io.wifi.starrailexpress.api.TMMRoles.DISCOVERY_CIVILIAN, false);
            p.sendSystemMessage(Component.translatable("breach.admitted", Component.translatable("breach.agent."+op.agent.ordinal())));
            count[team]++;
            changed = true;
        }
        for (var p : waiting) queue.add(p.getUUID());
        if (changed) {
            game.syncRolesNow();
            broadcast("lineup", lineup(-1));
        }
    }

    private void begin() {
        lastPing.clear();
        round++;
        attack = rules.attack(round);
        gear.clear();
        SREGameTimeComponent.KEY.get(level).reset();
        phase = BUY;
        time = rules.buy() * 20;
        boolean reset = rules.reset(round);
        // 包括离线玩家，避免跨半场重连后保留旧库存。
        roster.values().forEach(o -> o.skills.beginRound(o.agent.skills, reset));
        if (reset) {
            Arrays.fill(losses, 0);
            roster.values().forEach(o -> o.cash = 800);
        }
        result = "";
        checkpoint = pickupAfter = 0;
        defuser = carrier = null;
        core = map.coreSpawn();
        pickupAfter = clock + 10;
        devices.clear();
        map.curtains(level, true);
        each((p, o) -> {
            p.setCamera(p);
            p.setGameMode(GameType.ADVENTURE);
            relocate(p, o);
            int missing = Math.max(0, online(1-o.team)-online(o.team));
            if (missing > 0 && rules.bonus() > 0 && round > 1) {
                int before = o.cash;
                o.earn(Math.min(9000, missing * rules.bonus()));
                if (o.cash > before) p.sendSystemMessage(Component.translatable("breach.bonus", o.cash-before));
            }
            o.spawn(p, reset);
            BreachMovement.of(p).reset();
            BreachNet.send(p, "map", radar);
        });
        sync();
        broadcast("buy", new CompoundTag());
    }
    boolean awaitingNextRound(ServerPlayer player) {
        return phase != END && roster.containsKey(player.getUUID()) && player.isSpectator();
    }

    void leave(ServerPlayer p) {
        smokeAims.remove(p.getUUID());
        queue.remove(p.getUUID());
        voice.leave(p.getUUID());
        allChat.remove(p.getUUID());
        var o = roster.get(p.getUUID());
        if (o == null) return;
        drop(p, o);
        devices.removeOwner(p.getUUID());
        disconnected.put(p.getUUID(), new Resume(round, p.isAlive() && !p.isSpectator() ? o.hp : 0, p.position()));
        o.buffered = null;
        o.skills.cancel();
        o.strikeAt = 0;
        o.fire.lower();
        o.online = false;
        o.hp = 0;
        if (phase == DRAFT) draftUpdate();
        Operator.scale(p, false);
        p.getInventory().clearContent();
    }
    void rejoin(ServerPlayer p) {
        var o = roster.get(p.getUUID());
        if (o == null) {
            if (!p.isSpectator()) p.setGameMode(GameType.SPECTATOR);
            bringObserver(p);
            if (io.wifi.starrailexpress.cca.ParticipationComponent.KEY.get(level).isParticipating(p)) {
                queue.add(p.getUUID());
                p.sendSystemMessage(Component.translatable("breach.queued"));
            }
            return;
        }
        o.online = true;
        voice.join(p.getUUID(), o.team);
        if (phase == DRAFT) {
            prepare(p, o);
            draftUpdate();
            sync();
            return;
        }
        BreachNet.send(p, "lineup", lineup(-1));
        Resume saved = disconnected.remove(p.getUUID());
        o.hp = 0;
        if (saved != null && saved.round == round && saved.hp > 0 && p.isAlive()
                && (phase == BUY || phase == LIVE || phase == ARMED) && map.contains(saved.position)) {
            p.setCamera(p);
            p.setGameMode(GameType.ADVENTURE);
            Vec3 pos = saved.position;
            p.teleportTo(level, pos.x, pos.y, pos.z, p.getYRot(), p.getXRot());
            o.hp = saved.hp;
            o.lastPos = pos;
            o.poses.reset();
            Operator.scale(p, true);
            o.enforceGear(p);
            o.draw.reset(p.getMainHandItem());
        } else if (phase == BUY && saved != null && saved.round != round && p.isAlive()) {
            p.setCamera(p);
            prepare(p, o);
            o.spawn(p, true);
        } else {
            p.setGameMode(GameType.SPECTATOR);
        }
        BreachMovement.of(p).reset();
        BreachNet.send(p, "map", radar);
        sync();
    }
    void close() {
        smokeAims.clear();
        devices.clear();
        voice.close(roster.keySet());
        if (phase == null) return;
        gear.clear();
        queue.clear();
        map.curtains(level, false);
        each((p, o) -> {
            Operator.scale(p, false);
            p.setCamera(p);
            p.getInventory().clearContent();
            BreachNet.send(p, "clear", new CompoundTag());
        });
        for (var observer : level.players()) if (!roster.containsKey(observer.getUUID()))
            BreachNet.send(observer, "observer_core", new CompoundTag());
    }
    private void bringObserver(ServerPlayer p) {
        if (map.contains(p.position())) return;
        Vec3 pos = map.spawn(false, 0);
        p.setCamera(p);
        p.teleportTo(level, pos.x, pos.y + 1, pos.z, 0, 0);
    }

    private void coreSound(String event) {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("x", core.x);
        tag.putDouble("y", core.y);
        tag.putDouble("z", core.z);
        for (var player : level.players()) {
            if (player.position().distanceToSqr(core) <= 64 * 64)
                BreachNet.send(player, event, tag);
        }
    }

    private void localEvent(ServerPlayer actor, String event) {
        localEvent(actor, event, true);
    }
    /** 挥刀由出手者在本地预测播放，服务端只广播给其余玩家，避免第一视角动画被回执重置。 */
    private void localEvent(ServerPlayer actor, String event, boolean includeActor) {
        var data = new CompoundTag();
        data.putUUID("actor", actor.getUUID());
        data.putDouble("x", actor.getX());
        data.putDouble("y", actor.getY());
        data.putDouble("z", actor.getZ());
        for (var listener : level.players()) {
            if (listener == actor && !includeActor) continue;
            int range = event.endsWith("work") ? 56 : 48;
            if (listener.distanceToSqr(actor) <= range * range) BreachNet.send(listener, event, data);
        }
    }
    private void drop(ServerPlayer p, Operator o) {
        if (o == carrier) {
            carrier = null;
            var floor = level.clip(new ClipContext(p.getEyePosition(), p.position().add(0,-12,0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            core = floor.getType() == HitResult.Type.BLOCK && map.contains(floor.getLocation())
                    ? floor.getLocation() : map.coreSpawn();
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
        if ((phase == BUY || phase == LIVE) && carrier == null && o.team == attack && clock >= pickupAfter
                && near(p) && core.distanceToSqr(p.position()) <= 1.44) {
            carrier = o;
            core = null;
            p.displayClientMessage(Component.translatable("breach.has_core"), true);
        }
        boolean planting = phase == LIVE && o.team == attack && o == carrier && core == null && map.site(p.position()) != 0;
        boolean disarming = phase == ARMED && o.team != attack && near(p) && (defuser == null || defuser == o);
        if (clock > o.useUntil || o.interactionSlot != p.getInventory().selected || o.strikeAt > 0
                || !p.onGround() || o.speed > .035 || o.reload > 0 || (!planting && !disarming)) {
            if (defuser == o) defuser = null;
            o.progress = 0;
            return;
        }
        if (o.progress % 13 == 0) localEvent(p, planting ? "plant_work" : "defuse_work");
        if (planting) {
            if (++o.progress < BreachNet.PLANT_TICKS) return;
            phase = ARMED;
            time = rules.fuse() * 20;
            core = p.position();
            carrier = null;
            o.useUntil = o.progress = 0;
            roster.values().forEach(a -> { if (a.team == attack) a.earn(300); });
            String site = map.site(core) == 1 ? "A" : "B";
            for (var player : level.players()) player.sendSystemMessage(Component.translatable("breach.planted", site, rules.fuse()));
            coreSound("plant");
        } else {
            defuser = o;
            o.progress = Math.max(checkpoint, o.progress) + 1;
            if (o.progress >= BreachNet.DEFUSE_CHECKPOINT) checkpoint = BreachNet.DEFUSE_CHECKPOINT;
            if (o.progress >= BreachNet.DEFUSE_TICKS) {
                coreSound("defuse");
                end(1 - attack, "defuse");
            }
        }
    }
    void chat(ServerPlayer sender, net.minecraft.network.chat.PlayerChatMessage message) {
        Operator author = roster.get(sender.getUUID());
        boolean global = author == null || allChat.contains(sender.getUUID());
        for (ServerPlayer recipient : level.players()) {
            Operator reader = roster.get(recipient.getUUID());
            boolean ally = author != null && reader != null && author.team == reader.team;
            if (!global && !ally) continue;
            String body = sender.shouldFilterMessageTo(recipient) ? message.filterMask().apply(message.signedContent()) : message.signedContent();
            if (body == null) continue;
            boolean neutral = author == null || reader == null;
            String relation = neutral ? "observer" : ally ? "team" : "enemy";
            var color = neutral ? net.minecraft.ChatFormatting.GRAY : ally ? net.minecraft.ChatFormatting.BLUE : net.minecraft.ChatFormatting.RED;
            var line = Component.empty();
            if (global) line.append(Component.translatable("breach.chat.all"));
            line.append(Component.translatable("breach.chat." + relation)).append(" " + sender.getScoreboardName() + ": " + body);
            recipient.sendSystemMessage(line.withStyle(color));
        }
    }

    private void stopAiming(ServerPlayer player) {
        if (smokeAims.remove(player.getUUID()) != null) BreachNet.send(player, "smoke_stop", new CompoundTag());
    }

    void targetSmoke(ServerPlayer p, SmokeTarget target) {
        Aim aim = smokeAims.get(p.getUUID());
        if (aim == null || aim.token != target.token()) return;
        stopAiming(p);
        var o = roster.get(p.getUUID());
        if (target.cancel() || (phase != LIVE && phase != ARMED) || clock >= aim.expires
                || o == null || !o.online || o.hp <= 0 || !p.isAlive() || p.isSpectator() || o.controls.silenced()
                || o.controls.stunned()
                || o.progress != 0 || !o.skills.canAim(clock) || SREGameTimeComponent.KEY.get(level).isTimeFrozen()) return;
        int[] heights = map.heightRange();
        Vec3 center = new Vec3(target.x(), aim.mapped ? heights[0] + 1 : target.y(), target.z());
        // 地图点选只带水平坐标，实际高度由 placeMapped 逐层扫描；自由视角选点仍校验完整三维。
        if (aim.mapped ? !map.containsColumn(target.x(), target.z()) : !map.contains(center)) {
            p.displayClientMessage(Component.translatable("breach.smoke.invalid"), true);
            return;
        }
        SkillStock.Skill used = o.skills.use(0, clock, skill -> {
            boolean curtain = skill == SkillStock.Skill.CURTAIN;
            return aim.mapped ? smoke.placeMapped(p, center, target.yaw(), curtain, heights[1], heights[0])
                    : smoke.place(p, center, target.yaw(), curtain);
        });
        if (used == null) {
            p.displayClientMessage(Component.translatable("breach.smoke.invalid"), true);
            return;
        }
        int ticks = used.castTicks();
        o.castUntil = Math.max(o.castUntil, ticks);
        castCue(p, o, used, ticks, center);
    }

    private void castCue(ServerPlayer actor, Operator op, SkillStock.Skill skill, int ticks, Vec3 at) {
        var tag = new CompoundTag();
        tag.putUUID("actor", actor.getUUID());
        tag.putInt("skill", skill.ordinal());
        tag.putInt("ticks", ticks);
        tag.putDouble("x", at.x);
        tag.putDouble("y", at.y);
        tag.putDouble("z", at.z);
        for (var viewer : level.players()) {
            var member = roster.get(viewer.getUUID());
            if (viewer.distanceToSqr(at) > 48 * 48 && member != null && member.team != op.team) continue;
            if (member != null && member.online || viewer.isSpectator()) BreachNet.send(viewer, "cast", tag);
        }
    }

    private void ping(ServerPlayer p, Operator o, int value) {
        UUID id = p.getUUID();
        var data = new CompoundTag();
        data.putUUID("owner", id);
        if (value == TacticalPing.CLEAR) {
            Integer last = lastPing.get(id);
            if (last == null || last < 0 || clock-last >= TacticalPing.LIFE) return;
            lastPing.put(id, ~last);
        } else {
            TacticalPing type = TacticalPing.type(value);
            if (type == null) return;
            Integer last = lastPing.get(id);
            if (last != null && clock-(last < 0 ? ~last : last) < TacticalPing.INTERVAL) return;
            Vec3 pos;
            if (value < 0) {
                Vec3 from = p.getEyePosition(), far = from.add(p.getLookAngle().scale(128));
                var hit = level.clip(new ClipContext(from, far, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
                pos = hit.getType() == HitResult.Type.MISS ? p.position() : hit.getLocation().lerp(from,.001);
                if (!map.contains(pos)) pos = p.position();
            } else {
                int[] rect = radar.getIntArray("rects");
                pos = new Vec3(rect[1]+TacticalPing.x(value)+.5, p.getY(), rect[2]+TacticalPing.z(value)+.5);
            }
            if (!map.contains(pos)) return;
            lastPing.put(id, clock);
            data.putInt("type", type.ordinal());
            data.putString("name", p.getScoreboardName());
            data.putDouble("x", pos.x);
            data.putDouble("y", pos.y);
            data.putDouble("z", pos.z);
        }
        each((member, ally) -> {
            if (ally.team == o.team) BreachNet.send(member, "ping", data);
        });
    }

    void selected(ServerPlayer p) {
        var o = roster.get(p.getUUID());
        if (o != null && o.online && o.hp > 0 && !p.isSpectator()) o.checkHand(p, clock);
    }

    void handle(ServerPlayer p, Input input) {
        if (input.action() == Action.FIRE) {
            var shooter = roster.get(p.getUUID());
            if (shooter == null || input.serial() <= shooter.processed) return;
            shooter.processed = input.serial();
            if (shooter.buffered != null) return;
        }
        applyInput(p, input);
    }

    private void applyInput(ServerPlayer p, Input input) {
        if (input.action() == Action.CHANNEL) {
            if (roster.containsKey(p.getUUID()) && input.value() == 1) allChat.add(p.getUUID());
            else allChat.remove(p.getUUID());
            return;
        }
        Operator o = roster.get(p.getUUID());
        if (phase == null || phase == END || phase == WAVE || o == null || !o.online || o.hp <= 0 || p.isSpectator()
                || SREGameTimeComponent.KEY.get(level).isTimeFrozen()) return;
        if (smokeAims.containsKey(p.getUUID())) return;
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
        if (input.action() == Action.PING) {
            if (p.isAlive()) ping(p, o, value);
            return;
        }
        o.checkHand(p, clock);
        int hand = p.getInventory().selected;
        o.skills.validateHand(hand, clock, o.controls.stunned() || o.controls.silenced());
        var heldSkill = o.skills.equipped();
        if (input.action() == Action.HOLSTER) {
            if (heldSkill != null && heldSkill.token() == value) o.skills.cancel();
            return;
        }
        if (heldSkill != null && input.action() != Action.SKILL && input.action() != Action.DEPLOY) return;
        if ((o.castUntil > 0 || o.controls.stunned()) && switch (input.action()) {
            case FIRE, SWING, SKILL, DEPLOY, RELOAD, AIM, INTERACT -> true;
            default -> false;
        }) return;
        if (o.draw.remaining(clock) > 0 && switch (input.action()) {
            case SWING, FIRE, RELOAD, AIM -> true;
            default -> false;
        }) return;
        if (input.action() == Action.SWAP) {
            if (o.progress == 0 && o.strikeAt == 0 && gear.swap(p, o, value))
                BreachNet.send(p, "purchase", new CompoundTag());
            return;
        }
        if (input.action() == Action.DROP_GEAR) {
            if (o.progress == 0 && o.strikeAt == 0) gear.drop(p, o, false);
            return;
        }
        if (input.action() == Action.DROP) {
            if (carrier == o) drop(p, o);
            return;
        }
        if (input.action() == Action.AIM) {
            o.fire.aim(value == 1 && !o.controls.blinded() && o.held != null && o.reload == 0 && o.progress == 0, clock);
            return;
        }
        if (phase == BUY) {
            if (!map.inDeployment(o.team == attack, p.position())) return;
            int before = o.cash;
            if (o.trade(p, input.action(), value))
                BreachNet.send(p, o.cash > before ? "refund" : "purchase", new CompoundTag());
            return;
        }
        switch (input.action()) {
            case INTERACT -> {
                if (value == 1 && o.strikeAt == 0 && (phase == LIVE && carrier == o && o.team == attack
                        || phase == ARMED && o.team != attack)) {
                    if (o.progress == 0) o.interactionSlot = p.getInventory().selected;
                    o.buffered = null;
                    o.fire.aim(false, clock);
                    o.useUntil = clock + 4;
                } else {
                    if (defuser == o) defuser = null;
                    o.useUntil = o.progress = 0;
                }
            }
            case SWING -> {
                if (!o.blade(p) || o.progress > 0 || o.strikeAt != 0 || clock < o.nextSwing || (value != 0 && value != 1)) return;
                o.heavy = value == 1;
                o.strikeAt = clock + (o.heavy ? 8 : 4);
                o.nextSwing = clock + (o.heavy ? 18 : 10);
                localEvent(p, o.heavy ? "heavy_swipe" : "swipe", false);
            }
            case SKILL, DEPLOY -> {
                if (o.progress != 0 || o.controls.silenced() || o.strikeAt != 0 || o.reload > 0 || !p.isAlive()) return;
                boolean confirming = input.action() == Action.DEPLOY;
                if (!confirming) {
                    if (heldSkill != null && heldSkill.slot() == value) {
                        o.skills.cancel();
                        return;
                    }
                    if (!o.skills.available(value, clock)) return;
                    o.skills.cancel();
                    o.fire.aim(false, clock);
                    o.buffered = null;
                    o.useUntil = 0;
                    if (o.skills.prepare(value, hand, clock, ++nextToken)) return;
                } else if (heldSkill == null || heldSkill.token() != value || clock < heldSkill.ready()) return;
                if (!confirming && value == 0 && o.agent.role == Role.SMOKE) {
                    var aim = new Aim(++nextToken, clock + SmokeFields.AIM_TICKS, p.position(), true);
                    smokeAims.put(p.getUUID(), aim);
                    var tag = new CompoundTag();
                    tag.putInt("token", aim.token);
                    tag.putBoolean("curtain", o.agent.skills.getFirst() == SkillStock.Skill.CURTAIN);
                    BreachNet.send(p, "smoke_map", tag);
                    return;
                }
                java.util.function.Predicate<SkillStock.Skill> cast = skill -> Abilities.cast(p, o, roster, skill, devices);
                SkillStock.Skill used = confirming ? o.skills.deploy(value, hand, clock, cast) : o.skills.use(value, clock, cast);
                if (used == null && confirming) BreachNet.send(p, "invalid_target", new CompoundTag());
                if (used != null) {
                    int ticks = used.castTicks();
                    o.castUntil = Math.max(o.castUntil, ticks);
                    castCue(p, o, used, ticks, p.position().add(0, 1, 0));
                }
            }
            case RELOAD, FIRE -> {
                var gun = o.selected(p);
                if (gun == null || gun != o.held || o.reload > 0 || o.progress > 0) return;
                if (input.action() == Action.FIRE && input.weapon() != gun.ordinal()) return;
                int slot = gun.slot();
                CompoundTag fx = new CompoundTag();
                fx.putUUID("actor", p.getUUID());
                fx.putInt("gun", gun.ordinal());
                if (input.action() == Action.RELOAD || o.ammo[slot] == 0) {
                    if (o.ammo[slot] == 0 && o.reserve[slot] == 0 && clock >= o.nextDry) {
                        o.nextDry = clock + 10;
                        BreachNet.send(p, "dry", fx);
                    }
                    if (o.ammo[slot] < gun.capacity && o.reserve[slot] > 0) {
                        o.reload = gun.reloadTicks();
                        o.fire.lower();
                        o.buffered = null;
                        broadcast("reload", fx);
                    }
                } else {
                    var shot = o.fire.trigger(gun, clock, p.isShiftKeyDown() && p.onGround());
                    if (shot == null) {
                        // 只缓存早到一刻的请求，到期重新校验玩家、武器、阶段、弹药与交互。
                        if (o.fire.delay(gun, clock) == 1) o.buffered = input;
                        return;
                    }
                    o.ammo[slot]--;
                    o.lastFireTick = clock;
                    Combat.fire(p, o, shot, roster, devices,
                            (from, ends) -> {
                                ShotTrails.write(fx, from, ends);
                                // 公共弹道不透露余弹与预测序号，射手单独收到带校正数据的同一发。
                                var receipt = fx.copy();
                                receipt.putInt("serial", input.serial());
                                receipt.putInt("ammo", o.ammo[slot]);
                                receipt.putInt("chain", shot.chain());
                                receipt.putFloat("pitch", shot.kick().pitch());
                                receipt.putFloat("yaw", shot.kick().yaw());
                                each((viewer, member) -> BreachNet.send(viewer, "shot", viewer == p ? receipt : fx));
                                for (var viewer : level.players()) {
                                    if (viewer.isSpectator() && !roster.containsKey(viewer.getUUID()) && map.contains(viewer.position()))
                                        BreachNet.send(viewer, "shot", fx);
                                }
                            },
                            (hit, damage) -> hit(p, o, hit, damage, gun.ordinal()));
                    o.lastFireTick = clock;
                }
            }
            default -> { }
        }
    }
    private void hit(ServerPlayer p, Operator o, HitRig.Hit hit, int damage, int weapon) {
        ServerPlayer target = hit.target();
        Operator victim = roster.get(target.getUUID());
        if (victim == null || !victim.online || victim.hp <= 0 || victim.team == o.team
                || !target.isAlive() || target.isSpectator() || target.serverLevel() != level) return;
        int oldArmor = victim.armor, oldHp = victim.hp;
        if (weapon < 0) victim.hp = Math.max(0, victim.hp - damage);
        else victim.damage(damage);
        CompoundTag fx = new CompoundTag();
        fx.putBoolean("head", hit.bone() == Arsenal.Bone.HEAD);
        if (weapon >= 0 && victim.hp > 0) {
            float slow = Math.clamp(.42f + damage / 160f, .48f, .72f);
            fx.putFloat("tag", slow);
            BreachMovement.of(target).tag(slow);
        }
        fx.putInt("damage", oldHp + oldArmor - victim.hp - victim.armor);
        fx.putBoolean("broken", oldArmor > 0 && victim.armor == 0);
        fx.putDouble("x", hit.point().x);
        fx.putDouble("y", hit.point().y);
        fx.putDouble("z", hit.point().z);
        BreachNet.send(p, "hit", fx);
        BreachNet.send(target, "hurt", fx);
        if (victim.hp > 0) return;
        // setCamera 会将旁观者移到队友处，提前保留出局位置与身高。
        CompoundTag kill = deathEvent(target, victim);
        stopAiming(target);
        victim.skills.cancel();
        devices.removeOwner(target.getUUID());
        drop(target, victim);
        gear.drop(target, victim, true);
        target.getInventory().clearContent();
        target.setGameMode(GameType.SPECTATOR);
        follow(target, victim);
        o.earn(200);
        o.totalKills++;
        victim.totalDeaths++;
        // 命中包可能还在网络线程编码，不能再向它写入击败数据。
        kill.putBoolean("head", fx.getBoolean("head"));
        kill.putUUID("actor", p.getUUID());
        kill.putString("killer", p.getScoreboardName());
        kill.putString("target", target.getScoreboardName());
        kill.putInt("gun", weapon);
        kill.putInt("streak", ++o.kills);
        broadcast("kill", kill);
    }

    private static CompoundTag deathEvent(ServerPlayer target, Operator victim) {
        CompoundTag data = new CompoundTag();
        data.putUUID("victim", target.getUUID());
        data.putInt("agent", victim.agent.ordinal());
        data.putDouble("px", target.getX());
        data.putDouble("py", target.getY());
        data.putDouble("pz", target.getZ());
        data.putFloat("yaw", target.yBodyRot);
        data.putFloat("height", target.getBbHeight());
        return data;
    }
    private int[] teamIcons(int team) {
        return roster.values().stream().filter(o -> o.team == team)
                .mapToInt(o -> o.online && o.hp > 0 ? o.agent.ordinal() : ~o.agent.ordinal()).toArray();
    }

    // 相机和 HUD 使用同一名存活队友，重连、队友离线和过载波出局时也重新校验。
    private ServerPlayer follow(ServerPlayer viewer, Operator member) {
        if (!viewer.isSpectator()) return viewer;
        if (!phase.allowsFollow()) {
            if (viewer.getCamera() != viewer) viewer.setCamera(viewer);
            return viewer;
        }
        ServerPlayer next = viewer;
        for (var candidate : level.players()) {
            Operator ally = roster.get(candidate.getUUID());
            if (ally == null || ally.team != member.team || !ally.online || ally.hp <= 0
                    || candidate.isSpectator() || !candidate.isAlive()) continue;
            if (candidate == viewer.getCamera()) return candidate;
            if (next == viewer) next = candidate;
        }
        if (viewer.getCamera() != next) viewer.setCamera(next);
        if (next == viewer) bringObserver(viewer);
        return next;
    }

    void tick() {
        if (clock % 10 == 0) each((p, o) -> voice.join(p.getUUID(), o.team));
        if (clock % 20 == 0) for (var observer : level.players()) {
            if (observer.isSpectator() && !roster.containsKey(observer.getUUID())) bringObserver(observer);
        }
        clock++;
        if (roster.values().stream().noneMatch(o -> o.online) && queue.isEmpty()) { GameUtils.stopGame(level); return; }
        if (phase == WAVE) {
            double radius = BreachNet.waveRadius(--time);
            each((p,o) -> {
                if (o.hp <= 0 || p.position().distanceToSqr(core) > radius*radius) return;
                o.hp = 0;
                o.totalDeaths++;
                broadcast("death", deathEvent(p, o));
                gear.drop(p,o,true);
                p.getInventory().clearContent();
                p.setGameMode(GameType.SPECTATOR);
                follow(p, o);
            });
            sync();
            if (time == 0) end(attack, "burst");
            return;
        }
        if (phase == null || phase == DRAFT) { draftTick(); return; }
        if (phase == END) {
            if (--time <= 0) {
                if (rules.won(score[winner], score[1-winner])) finish();
                else {
                    admitQueued();
                    if (online(0) == 0 || online(1) == 0) GameUtils.stopGame(level);
                    else begin();
                }
            } else if (time % 5 == 0) sync();
            return;
        }
        smoke.tick();
        // 先收集再执行，命中结算可能切换旁观相机、掉落装备。
        for (var player : List.copyOf(level.players())) {
            var shooter = roster.get(player.getUUID());
            if (shooter == null || shooter.buffered == null) continue;
            Input pending = shooter.buffered;
            shooter.buffered = null;
            if (player.isAlive()) applyInput(player, pending);
        }
        int[] live = new int[2];
        // 近战结算会切换玩家模式和相机，先收集到期的挥击，再在遍历之外结算。
        List<ServerPlayer> strikes = new ArrayList<>();
        each((p, o) -> {
            if (o.strikeAt > 0 && o.hp > 0 && !p.isSpectator()) {
                if (!o.blade(p)) o.strikeAt = 0;
                else if (clock >= o.strikeAt) {
                    o.strikeAt = 0;
                    strikes.add(p);
                }
            }
        });
        for (ServerPlayer p : strikes) {
            Operator o = roster.get(p.getUUID());
            if (o == null || !o.online || o.hp <= 0 || !p.isAlive() || p.isSpectator() || !o.blade(p)) continue;
            var strike = BladeStrike.resolve(p, o, roster);
            if (strike != null) hit(p, o, strike.hit(), strike.damage(), -1);
        }
        each((p, o) -> {
            if (o.hp <= 0) {
                follow(p, o);
                return;
            }
            if (p.isSpectator() || !p.isAlive()) {
                stopAiming(p);
                devices.removeOwner(p.getUUID());
                drop(p, o);
                gear.drop(p, o, true);
                o.hp = 0;
                return;
            }
            live[o.team]++;
            if (!map.contains(p.position()) || (phase == BUY && !map.inDeployment(o.team == attack, p.position()))) relocate(p, o);
            o.tick(p);
            BreachMovement.of(p).surface(p.onGround());
            BreachMovement.of(p).controls(o.controls.movementFactor(), o.controls.stunned());
            if (phase == LIVE || phase == ARMED) o.acoustics.tick(p, o.speed, roster);
            if (phase == LIVE || phase == ARMED) o.skills.tickSmoke();
            Aim aim = smokeAims.get(p.getUUID());
            o.skills.validateHand(p.getInventory().selected, clock, o.controls.stunned() || o.controls.silenced());
            if (aim != null && (clock >= aim.expires || o.controls.silenced() || o.controls.stunned()
                    || (!aim.mapped && p.position().distanceToSqr(aim.origin) > 2.25)))
                stopAiming(p);
            gear.tick(p, o);
            o.checkHand(p, clock);
            if (o.field != null) Abilities.tick(p, o, roster, smoke);
            if (phase == BUY || phase == LIVE || phase == ARMED) objective(p, o);
        });
        devices.tick();
        if (phase == LIVE || phase == ARMED) Abilities.tickDevices(level, roster, devices, clock);
        if (phase == END) return;
        if (live[1 - attack] == 0) end(attack, "wipe");
        else if (phase != ARMED && live[attack] == 0) end(1 - attack, "wipe");
        else if (--time <= 0) {
            if (phase == BUY) {
                map.curtains(level, false);
                phase = LIVE;
                time = rules.live() * 20;
                broadcast("live", new CompoundTag());
            } else if (phase == ARMED) {
                level.sendParticles(ParticleTypes.SONIC_BOOM, core.x, core.y + .5, core.z, 1, 0, 0, 0, 0);
                phase = WAVE;
                each((p,o) -> stopAiming(p));
                time = BreachNet.WAVE_TICKS;
                smoke.clear();
                coreSound("burst");
                each((p,o) -> { o.progress = o.strikeAt = o.useUntil = 0; });
                sync();
                return;
            } else end(1 - attack, "time");
        }
        if (phase == ARMED && time % (time <= 200 ? 5 : 20) == 0) coreSound("pulse");
        if (clock % 2 == 0) sync();
    }
    private void end(int team, String reason) {
        phase = END;
        each((p,o) -> stopAiming(p));
        smoke.clear();
        devices.clear();
        gear.clear();
        winner = team;
        result = reason;
        time = 100;
        score[team]++;
        losses[team] = 0;
        losses[1-team]++;
        each((p, o) -> {
            if (p.getCamera() != p) p.setCamera(p);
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
        recordScoreboard();
        GameUtils.stopGame(level);
    }

    /** 终局把每个人的 K/D 写进回放时间线，聊天回放、屏幕回放与结算读同一份记录。 */
    private void recordScoreboard() {
        var manager = io.wifi.starrailexpress.SRE.REPLAY_MANAGER;
        if (manager == null) return;
        for (var o : roster.values()) {
            manager.recordCustomEvent(Component.translatable("breach.kd.line",
                    Component.translatable(o.team == attack ? "breach.side.attack" : "breach.side.defense"),
                    o.profile.getName(), Component.translatable("breach.agent." + o.agent.ordinal()),
                    o.totalKills, o.totalDeaths, ratio(o.totalKills, o.totalDeaths)), false);
        }
    }
    /** 阵亡为零时直接显示击败数，避免除零给出无穷值。 */
    static String ratio(int kills, int deaths) {
        return String.format(Locale.ROOT, "%.2f", deaths == 0 ? kills : (double) kills / deaths);
    }
    private void sync() {
        CompoundTag view = new CompoundTag();
        if (core != null && phase != END) {
            view.putInt("phase", phase.ordinal());
            view.putInt("time", time);
            view.putDouble("x", core.x);
            view.putDouble("y", core.y);
            view.putDouble("z", core.z);
        }
        for (var observer : level.players()) if (observer.isSpectator() && !roster.containsKey(observer.getUUID()))
            BreachNet.send(observer, "observer_core", view);
        // 只向对方共享当下看得见的位置，技能暴露另行计算，不把全员坐标下发给客户端筛选。
        Set<Operator> spotted = new HashSet<>();
        if (phase == LIVE || phase == ARMED) each((viewer, source) -> {
            if (source.hp <= 0 || viewer.isSpectator() || smokeAims.containsKey(viewer.getUUID())
                    || viewer.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS) || source.controls.blinded()) return;
            Vec3 eye = viewer.getEyePosition(), look = viewer.getLookAngle();
            each((target, other) -> {
                if (other.team == source.team || other.hp <= 0 || other.concealed > 0 || other.revealed > 0
                        || spotted.contains(other) || target.isSpectator() || target.isInvisibleTo(viewer)) return;
                Vec3 end = target.getEyePosition();
                if (eye.distanceToSqr(end) > 128*128 || look.dot(end.subtract(eye).normalize()) < .64) return;
                if (!smoke.blocksView(eye, end) && viewer.hasLineOfSight(target)) spotted.add(other);
            });
        });
        int[][] sides = {teamIcons(0),teamIcons(1)};
        int[] clouds = smoke.encode();
        // 只同步手持技能外观，令牌和准备时间仅供操作者本人使用。
        CompoundTag hands = new CompoundTag();
        if (phase == LIVE || phase == ARMED) each((actor, op) -> {
            var equipped = op.skills.equipped();
            if (op.hp > 0 && equipped != null) hands.putInt(actor.getStringUUID(), equipped.skill().ordinal());
            if (op.hp > 0 && smokeAims.containsKey(actor.getUUID()))
                hands.putInt(actor.getStringUUID(), op.agent.skills.getFirst().ordinal());
        });
        // 整场 K/D 与存活状态公开给双方，仅用于战况页与终局回放展示。
        CompoundTag kd = new CompoundTag();
        roster.forEach((id, m) -> kd.putIntArray(id.toString(),
                new int[]{m.totalKills, m.totalDeaths, m.online && m.hp > 0 ? 1 : 0}));
        each((recipient, member) -> {
            ServerPlayer p = member.hp <= 0 && phase.allowsFollow() ? follow(recipient, member) : recipient;
            Operator o = p == recipient ? member : roster.get(p.getUUID());
            CompoundTag tag = new CompoundTag();
            tag.putInt("phase", phase.ordinal());
            if (clouds.length != 0) tag.putIntArray("smoke", clouds);
            tag.put("devices", devices.write());
            tag.putInt("time", time);
            tag.putInt("round", round);
            tag.putInt("target", rules.target());
            tag.putBoolean("overtime", rules.overtime(score[0], score[1]));
            tag.putInt("us", score[o.team]);
            tag.putInt("them", score[1-o.team]);
            tag.putBoolean("attack", o.team == attack);
            tag.putString("result", result);
            tag.putBoolean("won", o.team == winner);
            if (phase != DRAFT) {
                tag.putIntArray("friends", sides[o.team]);
                tag.putIntArray("enemies", sides[1-o.team]);
                tag.put("kd", kd);
            }
            tag.putInt("slot", p.getInventory().selected);
            if (p != recipient) {
                tag.putUUID("watch", p.getUUID());
                tag.putString("watchName", p.getScoreboardName());
                tag.putBoolean("watchAds", o.fire.aimed(o.held, clock));
            } else if (o.hp > 0 && o.progress == 0 && o.strikeAt == 0 && !smokeAims.containsKey(p.getUUID())
                    && (phase == BUY || phase == LIVE || phase == ARMED)) gear.hint(p, tag);
            tag.putInt("hp", o.hp);
            tag.putInt("silenced", o.controls.silenceTicks());
            tag.putInt("slowTicks", o.controls.slowTicks());
            tag.putFloat("slow", (float)o.controls.movementFactor());
            tag.putInt("stun", o.controls.stunTicks());
            tag.putInt("blind", o.controls.blindTicks());
            tag.putInt("field", o.fieldTicks);
            tag.putInt("guard", o.guard);
            tag.putInt("concealed", o.concealed);
            tag.putBoolean("locked", o.locked);
            tag.putInt("armor", o.armor);
            tag.putInt("armorPaid", o.armorPaid);
            tag.putInt("oldArmor", o.oldArmor);
            tag.putInt("cash", o.cash);
            tag.putInt("agent", o.agent.ordinal());
            tag.putIntArray("charges", o.skills.snapshot());
            if (!hands.isEmpty()) tag.put("hands", hands);
            tag.putIntArray("cooldowns", o.skills.cooldowns(clock));
            tag.putInt("casting", o.castUntil);
            var equipped = o.skills.equipped();
            if (equipped != null && o == member && o.hp > 0 && (phase == LIVE || phase == ARMED)) {
                tag.putInt("prepareToken", equipped.token());
                tag.putInt("prepareSlot", equipped.slot());
                tag.putInt("prepareHand", equipped.hand());
                tag.putInt("prepareLeft", Math.max(0, equipped.ready() - clock));
            }
            if (phase == BUY) tag.putIntArray("skillPaid", o.skills.refundable());
            tag.putInt("smokeRefill", o.skills.refillTicks());
            tag.putInt("reload", o.reload);
            tag.putInt("draw", o.draw.remaining(clock));
            tag.putInt("ack", member.buffered == null ? member.processed : member.buffered.serial()-1);
            if (o.held != null) {
                tag.putFloat("spread", (float)o.held.spread(o.speed, p.onGround(), o.fire.bloom(clock),
                        o.fire.aimed(o.held, clock), p.isShiftKeyDown(), BreachMovement.of(p).landing()));
            }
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
            if (core != null && (phase == WAVE || phase == ARMED || o.team == attack)) {
                tag.putDouble("x", core.x);
                tag.putDouble("y", core.y);
                tag.putDouble("z", core.z);
                tag.putBoolean("near", near(p));
            }
            List<Integer> dots = new ArrayList<>();
            List<Integer> allies = new ArrayList<>();
            each((other, a) -> {
                if (p == other || a.hp == 0 || (a.team != o.team && (a.concealed > 0 || a.revealed <= 0 && !spotted.contains(a)))) return;
                if (a.team == o.team) {
                    allies.add(other.getId());
                    allies.add((int)Math.round(other.getX()*32));
                    allies.add((int)Math.round(other.getY()*32));
                    allies.add((int)Math.round(other.getZ()*32));
                    allies.add(Math.round(other.getBbHeight()*100));
                }
                dots.add(other.getBlockX());
                dots.add(other.getBlockZ());
                dots.add(a.team != o.team ? 2 : a == carrier ? 1 : 0);
            });
            tag.putIntArray("dots", dots);
            tag.putIntArray("allies", allies);
            BreachNet.send(recipient, "state", tag);
        });
    }
}
