package io.wifi.starrailexpress.game.modes.funny.nianshou;

import com.mojang.authlib.GameProfile;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.entity.FirecrackerEntity;
import io.wifi.starrailexpress.content.entity.NianBeastEntity;
import io.wifi.starrailexpress.disguise.EntityDisguise;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import io.wifi.starrailexpress.index.TMMEntities;
import io.wifi.starrailexpress.network.original.AnnounceWelcomePayload;
import io.wifi.starrailexpress.util.ItemSkinManager;
import io.wifi.starrailexpress.util.ParticleFx;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.events.ModdedRoleAssigned;
import org.agmas.noellesroles.content.item.SpecialWeaponHitFeedback;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;
import org.agmas.noellesroles.init.ModEffects;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import static io.wifi.starrailexpress.game.modes.funny.nianshou.NianShouKit.text;
import static io.wifi.starrailexpress.game.modes.funny.nianshou.NianShouRules.*;

/** 持有一局的参赛快照、世界交互和显示资源。 */
final class NianShouRound {
    private final NianBeastDamage beastDamage = NianBeastDamage.snapshot(SREConfig.instance());
    final UUID roundId = UUID.randomUUID();
    private final ServerLevel level;
    private final SREGameWorldComponent game;
    final SREGameTimeComponent time;
    private final int safeTicks = Math.max(0, SREConfig.instance().safeTimeCooldown * 20);
    private final Map<UUID, GameProfile> roster = new LinkedHashMap<>();
    private final Map<FirecrackerEntity, Long> fuses = new HashMap<>();
    private final Map<UUID, Beast> beasts = new LinkedHashMap<>();
    private final Map<UUID, NianGun> guns = new HashMap<>();
    private final Map<UUID, NianKnockdown> knockdowns = new HashMap<>();
    private final NianShouKit kit;
    private final NianLineup<ServerPlayer> lineup;
    private final NianShouRules rules;
    private final NianSpawns spawns;
    private final NianSupplies supplies;
    private final NianSkinState<ServerPlayer> skins;
    private boolean ended, revealed;
    private Elimination pending;

    private static final class Beast {
        final NianCombatFx fx = new NianCombatFx();
        final ServerBossEvent bar;
        final Component name;
        Phase phase = Phase.IDLE;
        NianMovement movement = NianMovement.NORMAL;
        String strikeAction;
        Vec3 heading = Vec3.ZERO;

        Beast(ServerPlayer player, int maximum) {
            name = player.getName();
            bar = new ServerBossEvent(text("boss", name, maximum, maximum),
                    BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
            bar.setVisible(false);
        }
    }

    NianShouRound(ServerLevel level, SREGameWorldComponent game, List<ServerPlayer> players,
                  NianSkinState<ServerPlayer> skins) {
        this.level = level;
        this.game = game;
        this.skins = skins;
        time = SREGameTimeComponent.KEY.get(level);
        var settings = NianConfigData.get(level.getServer()).settings();
        lineup = new NianLineup<>(players, Player::getUUID, settings, new Random(level.getRandom().nextLong()));
        rules = lineup.rules;
        kit = new NianShouKit(roundId, settings.damage());
        spawns = new NianSpawns(level, roundId);
        supplies = new NianSupplies(level, players.size() - rules.beasts.size());
        for (ServerPlayer player : players) {
            UUID id = player.getUUID();
            roster.put(id, player.getGameProfile());
            if (rules.isBeast(id)) beasts.put(id, new Beast(player, rules.maxBeastHealth));
            else guns.put(id, new NianGun(settings.damage()));
        }
    }

    boolean startsAsSpectator(ServerPlayer player) {
        return lineup.stage(player) == NianLineup.Stage.WAITING;
    }

    void initialize(List<ServerPlayer> players) {
        // 基础分房会打乱顺序，不重抽；若中途替换了玩家则不能再沿用原来的参赛资格。
        if (players.size() != roster.size() || players.stream().anyMatch(p -> lineup.stage(p) == NianLineup.Stage.OUT))
            throw new IllegalStateException("年兽围猎开局名单发生变化");
        skins.prepare(roundId);
        // reset() 在清零累计刻之前同步剩余时长，额外同步一次给伪装动画对时。
        time.sync();
        game.clearRoleMap(false);
        for (ServerPlayer player : players) game.addRole(player, role(player.getUUID()), false);
        game.syncRolesNow();
        for (ServerPlayer player : players) {
            UUID id = player.getUUID();
            SRERole role = role(id);
            ModdedRoleAssigned.EVENT.invoker().assignModdedRole(player, role);
            ServerPlayNetworking.send(player, new AnnounceWelcomePayload(role.identifier().toString(), 1, -1));
            boolean beast = rules.isBeast(id);
            if (!beast) {
                kit.give(player, false, safeTicks);
                DreamHealthComponent.KEY.get(player).beginRoundHealth(rules.hunterHealth, rules.onZero(id));
            }
            player.sendSystemMessage(text(beast ? "beast_tip" : "hunter_tip"));
            if (safeTicks > 0) player.displayClientMessage(text("safe"), true);
            for (Beast state : beasts.values()) state.bar.addPlayer(player);
        }
    }

    private SRERole role(UUID id) {
        return rules.isBeast(id) ? SpecialGameModeRoles.NIAN_BEAST : SpecialGameModeRoles.NIAN_HUNTER;
    }

    long elapsed() { return time.getTicksFromGameStart() - safeTicks; }

    private ServerPlayer online(UUID id) { return level.getServer().getPlayerList().getPlayer(id); }

    private boolean present(ServerPlayer p) {
        return p.serverLevel() == level && p.isAlive() && !p.hasDisconnected() && !p.isCreative()
                && online(p.getUUID()) == p && game.getRole(p) == role(p.getUUID());
    }

    // 待部署资格不能混入战斗存活判定，也不能靠旁观模式或职业单独取得。
    private boolean waiting(ServerPlayer p) {
        return startsAsSpectator(p) && p.isSpectator() && present(p);
    }

    boolean alive(ServerPlayer p) {
        return lineup.stage(p) == NianLineup.Stage.PLAYING && !p.isSpectator() && present(p)
                && GameUtils.isPlayerAliveAndSurvival(p);
    }

    private List<ServerPlayer> waitingBeasts() {
        return rules.beasts.stream().map(lineup::original).filter(this::waiting).toList();
    }

    private List<ServerPlayer> liveBeasts() {
        return rules.beasts.stream().map(this::online).filter(this::alive).toList();
    }

    /** 安全期只更新本局待用外观，出战后才针对存活年兽更新伪装。 */
    List<ServerPlayer> skinTargets() {
        if (!running() || rules.outcome(!time.hasTime()) != Outcome.PLAYING) return List.of();
        if (!lineup.deployed()) return waitingBeasts();
        return liveBeasts().stream().filter(p -> EntityDisguise.get(p).type() == TMMEntities.NIAN_BEAST).toList();
    }

    private boolean running() {
        return !ended && game.getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE;
    }

    boolean fighting() {
        return running() && lineup.deployed() && !time.isTimeFrozen() && time.hasTime() && elapsed() >= 0;
    }

    NianSpawns openSpawns(ServerPlayer sender) {
        return running() && elapsed() < 0 && !time.isTimeFrozen() && time.hasTime() && waiting(sender) ? spawns : null;
    }

    NianGun openGun(ServerPlayer sender, UUID submittedRound) {
        if (!roundId.equals(submittedRound) || !canUse(sender)
                || kit.identify(sender, sender.getMainHandItem()) != Skill.SHOT) return null;
        return guns.get(sender.getUUID());
    }

    void rescue(ServerPlayer player) {
        if (!rules.isBeast(player.getUUID())) GameUtils.teleportBackToRoom(player);
        else if (!spawns.rescue(player)) noSpawn();
    }

    private void noSpawn() {
        level.players().forEach(p -> p.sendSystemMessage(text("no_safe_spawn")));
        finish(Outcome.EMPTY);
    }

    /** 先让整组以旁观身份落位、准备伪装，再统一开启战斗。没有安全期也走相同的落点复核。 */
    private boolean placeBeasts(List<ServerPlayer> group) {
        if (!group.stream().allMatch(this::waiting)) throw new IllegalStateException("年兽出战名单已失效");
        if (!spawns.deploy(group)) return false;
        var skin = skins.prepared(roundId);
        for (ServerPlayer player : group) {
            if (!waiting(player) || skin == null || !NianBeastEntity.disguise(player, skin))
                throw new IllegalStateException("年兽伪装失败：" + player.getUUID());
        }
        for (ServerPlayer player : group) {
            if (!waiting(player)) throw new IllegalStateException("年兽出战资格已失效：" + player.getUUID());
            player.setGameMode(GameType.ADVENTURE);
            if (player.gameMode.getGameModeForPlayer() != GameType.ADVENTURE)
                throw new IllegalStateException("年兽无法退出旁观：" + player.getUUID());
            GameUtils.resetPlayerAbilities(player);
            kit.give(player, true, 0);
            DreamHealthComponent.KEY.get(player).beginRoundHealth(rules.maxBeastHealth, rules.onZero(player.getUUID()));
        }
        beasts.forEach((id, state) -> state.bar.setVisible(rules.active(id)));
        return true;
    }

    void tick() {
        if (!running()) return;
        long now = elapsed();
        for (UUID id : roster.keySet()) {
            ServerPlayer p = online(id);
            if (rules.active(id) && !waiting(p) && !alive(p)) leave(lineup.original(id));
            if (!rules.active(id) && p != null && p.serverLevel() == level && !p.isSpectator() && !p.isCreative()) {
                // 断线重连不恢复参赛资格。
                p.setGameMode(GameType.SPECTATOR);
                GameUtils.normalizeSpectatorFlightAbilities(p);
            }
        }
        if (!knockdowns.isEmpty()) {
            knockdowns.entrySet().removeIf(entry -> {
                var hunter = online(entry.getKey());
                return hunter == null || !entry.getValue().tick(hunter, now);
            });
        }
        Outcome result = rules.outcome(!time.hasTime());
        if (time.isTimeFrozen() && result != Outcome.EMPTY) return;
        if (result != Outcome.PLAYING) {
            finish(result);
            return;
        }
        // 使用包括安全期在内的局内时钟：允许先搜弹，暂停时不刷新或消耗寿命。
        supplies.tick(time.getTicksFromGameStart(), guns, this::alive);
        if (!lineup.deployed()) {
            try {
                if (now < 0) {
                    spawns.tick(waitingBeasts(), (int) -now);
                    return;
                }
                if (!lineup.tryDeploy(this::placeBeasts)) {
                    noSpawn();
                    return;
                }
                NianSpawnDoors.open(level, liveBeasts());
                skins.deployed(roundId);
            } catch (RuntimeException failure) {
                SRE.LOGGER.error("年兽选点或部署失败，取消本局", failure);
                level.players().forEach(p -> p.sendSystemMessage(text("deploy_failed")));
                finish(Outcome.EMPTY);
                return;
            }
        }
        if (!fighting()) return;
        boolean show = revealBeasts(now, rules.lastHunters());
        if (show != revealed) {
            revealed = show;
            for (ServerPlayer beast : liveBeasts()) NianBeastEntity.setRevealed(beast, show);
            if (show) announce("glow");
            // 同步更新原版跟踪范围外的轮廓，不让上一个显形窗口的快照残留。
            org.agmas.noellesroles.game.instinct.DistantInstinctSync.invalidate(level);
        }
        for (var entry : beasts.entrySet()) {
            ServerPlayer beast = online(entry.getKey());
            if (!alive(beast)) continue;
            Beast state = entry.getValue();
            updatePhase(beast, state, now);
            Skill strike = rules.takeStrike(entry.getKey(), now);
            if (strike != null && canUse(beast)) {
                // 收到最终判定后才播刃光或冲击波，已被打断的前摇不残留伤害特效。
                NianCombatFx.play(beast, state.strikeAction, Vec3.directionFromRotation(0, beast.getYRot()));
                level.playSound(null, beast.blockPosition(), strike == Skill.CLAW ? SoundEvents.PLAYER_ATTACK_SWEEP
                        : SoundEvents.RAVAGER_ROAR, SoundSource.PLAYERS, 1.2f, 1f);
                attackNearby(beast, state, strike);
                // 先按原门位结算所有人的伤害；即使没有命中玩家，震吼也能震开门。
                if (strike == Skill.ROAR) {
                    rules.finishRoar(entry.getKey(), now);
                    updatePhase(beast, state, now);
                    var doors = rules.roarDoors(entry.getKey(), now, () -> NianRoarDoors.open(beast));
                    if (doors.opened() > 0) beast.displayClientMessage(text("door.opened", doors.opened()), true);
                    else if (doors.remainingSeconds() > 0)
                        beast.displayClientMessage(text("door.cooldown", doors.remainingSeconds()), true);
                }
            }
            if (state.phase == Phase.CHARGE) preview(beast, state, now);
            if (state.phase == Phase.DASH) dash(beast, state, now);
        }
    }

    boolean canTrack(ServerPlayer viewer, ServerPlayer target) {
        if (!lineup.deployed() || !running() || viewer == target || !alive(viewer) || !alive(target)) return false;
        return rules.isBeast(viewer.getUUID()) || rules.isBeast(target.getUUID())
                && NianSight.visible(viewer.distanceToSqr(target), revealed);
    }

    private boolean canUse(ServerPlayer actor) {
        return fighting() && alive(actor) && game.isSkillAvailable && !actor.hasEffect(ModEffects.SAFE_TIME)
                && !actor.hasEffect(ModEffects.SKILL_BANED) && !actor.hasEffect(ModEffects.USED_BANED);
    }

    void use(ServerPlayer actor, ItemStack stack) {
        if (!canUse(actor)) return;
        Skill skill = kit.identify(actor, stack);
        UUID id = actor.getUUID();
        if (skill == null || skill.beast != rules.isBeast(id)) return;
        long now = elapsed();
        if (skill == Skill.SHOT && actor.isShiftKeyDown()) {
            guns.get(id).open(actor, roundId);
            return;
        }
        if (skill == Skill.SHOT && guns.get(id).ammo() == 0) {
            actor.displayClientMessage(text("gun.empty"), true);
            return;
        }
        int cooldown = skill == Skill.SHOT ? guns.get(id).cooldown() : skill.cooldown;
        int remaining = rules.use(id, skill, now, cooldown);
        if (remaining > 0) actor.displayClientMessage(text("cooldown", stack.getHoverName(), (remaining + 19) / 20), true);
        if (remaining != 0) return;
        actor.getCooldowns().addCooldown(stack.getItem(), cooldown);
        Beast state = beasts.get(id);
        switch (skill) {
            case SHOT -> {
                NianGun gun = guns.get(id);
                if (gun.fire(actor)) attackWithGun(actor, Skill.SHOT, gun.range(), gun.damage());
            }
            case FIRECRACKER -> plant(actor, stack);
            case CHARGE -> {
                state.heading = Vec3.directionFromRotation(0, actor.getYRot());
                updatePhase(actor, state, now);
                announce("warning");
                level.playSound(null, actor.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.PLAYERS, 1.6f, .8f);
                state.fx.beginCharge(now);
                preview(actor, state, now);
            }
            case CLAW, ROAR -> {
                state.strikeAction = skill == Skill.CLAW ? state.fx.nextClaw() : "roar";
                NianBeastEntity.animate(actor, state.strikeAction);
                level.playSound(null, actor.blockPosition(), SoundEvents.RAVAGER_AMBIENT, SoundSource.PLAYERS,
                        skill == Skill.CLAW ? .45f : .8f, skill == Skill.CLAW ? 1.55f : .85f);
            }
        }
    }

    private void updatePhase(ServerPlayer beast, Beast state, long now) {
        Phase next = rules.phase(beast.getUUID(), now);
        if (next != state.phase) {
            state.phase = next;
            NianBeastEntity.animate(beast, next.name().toLowerCase(Locale.ROOT));
        }
        // 震吼加速的起止都可能发生在 IDLE，不能只在动画阶段变化时更新移速。
        NianMovement movement = rules.movement(beast.getUUID(), now);
        if (movement != state.movement) {
            state.movement = movement;
            movement.apply(beast);
        }
    }

    // 预警和实际冲撞共用整步碰撞检测，冲刺期间重新检查刚关上的门。
    private boolean blocked(ServerPlayer beast, Vec3 heading, int step) {
        var swept = beast.getBoundingBox().move(heading.scale(step)).deflate(.001).expandTowards(heading);
        return level.getBlockCollisions(beast, swept).iterator().hasNext();
    }

    private void preview(ServerPlayer beast, Beast state, long now) {
        int steps = 0;
        while (steps < DASH && !blocked(beast, state.heading, steps)) steps++;
        state.fx.preview(beast, state.heading, now, steps);
    }

    private void dash(ServerPlayer beast, Beast state, long now) {
        boolean wall = blocked(beast, state.heading, 0);
        if (wall || beast.hasEffect(ModEffects.SAFE_TIME)) {
            rules.cancelDash(beast.getUUID());
            updatePhase(beast, state, now);
            if (wall) NianCombatFx.play(beast, "wall", state.heading);
            else NianCombatFx.stop(beast);
            return;
        }
        Vec3 next = beast.position().add(state.heading);
        beast.teleportTo(next.x, next.y, next.z);
        state.fx.moved(beast, state.heading);
        attackNearby(beast, state, Skill.CHARGE);
    }

    private void attackNearby(ServerPlayer beast, Beast state, Skill skill) {
        Vec3 facing = Vec3.directionFromRotation(0, beast.getYRot());
        Vec3 contact = null;
        for (ServerPlayer hunter : level.players()) {
            if (rules.isBeast(hunter.getUUID()) || !alive(hunter)) continue;
            Vec3 offset = hunter.position().subtract(beast.position());
            boolean inRange = switch (skill) {
                case CLAW -> inClaw(facing, offset);
                case CHARGE -> offset.lengthSqr() <= 1.5 * 1.5;
                case ROAR -> offset.lengthSqr() <= ROAR_RADIUS * ROAR_RADIUS;
                default -> false;
            };
            if (!inRange || !beast.hasLineOfSight(hunter)) continue;
            Vec3 point = hunter.getBoundingBox().getCenter();
            if (!damage(beast, hunter, skill, beastDamage.forSkill(skill))) continue;
            if (contact == null || beast.distanceToSqr(point) < beast.distanceToSqr(contact)) contact = point;
            if (!alive(hunter)) continue;
            if (skill == Skill.ROAR) {
                hunter.knockback(1, -offset.x, -offset.z);
                hunter.hurtMarked = true;
            } else if (skill == Skill.CHARGE) {
                knockdowns.computeIfAbsent(hunter.getUUID(), id -> new NianKnockdown()).hit(hunter, elapsed());
            }
        }
        if (state.fx.claimFeedback(skill, contact != null)) NianCombatFx.confirm(beast, contact, skill);
    }

    private BlockHitResult clip(ServerPlayer source, Vec3 start, Vec3 end) {
        return level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, source));
    }

    /** 仅接受本人主手空枪的攻击键意图。先出手再查目标，打空同样冷却。 */
    void bash(ServerPlayer hunter, UUID submittedRound) {
        NianGun gun = openGun(hunter, submittedRound);
        if (gun == null || gun.ammo() != 0) return;
        if (rules.use(hunter.getUUID(), Skill.BASH, elapsed(), Skill.BASH.cooldown) != 0) return;
        hunter.getCooldowns().addCooldown(hunter.getMainHandItem().getItem(), Skill.BASH.cooldown);
        NianCombatFx.bash(hunter);
        hunter.swing(InteractionHand.MAIN_HAND, true);
        attackWithGun(hunter, Skill.BASH, BASH_RANGE, Skill.BASH.damage);
    }

    private void attackWithGun(ServerPlayer hunter, Skill skill, double reach, int amount) {
        Vec3 start = hunter.getEyePosition();
        Vec3 end = clip(hunter, start, start.add(hunter.getLookAngle().scale(reach))).getLocation();
        ServerPlayer target = null;
        for (UUID id : rules.beasts) {
            ServerPlayer beast = online(id);
            if (!alive(beast)) continue;
            // 每次缩短射线，最终只认第一只无遮挡的年兽；外观碰撞箱不能隔着薄门命中。
            Vec3 hit = shotHit(start, end, beast.position()).orElse(null);
            if (hit == null || clip(hunter, hit, new Vec3(beast.getX(), hit.y, beast.getZ())).getType() != HitResult.Type.MISS) continue;
            end = hit;
            target = beast;
        }
        if (skill == Skill.SHOT) {
            NianCombatFx.fired(hunter);
            level.playSound(null, hunter.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, .45f, 1.55f);
            ParticleFx.segment(level, ParticleTypes.FIREWORK, start, end, 10, .02, 0);
        } else {
            level.playSound(null, hunter.blockPosition(), SoundEvents.PLAYER_ATTACK_WEAK, SoundSource.PLAYERS, .55f, .9f);
        }
        if (target != null && damage(hunter, target, skill, amount)) {
            NianCombatFx.confirm(hunter, end, skill);
            if (skill == Skill.SHOT) NianCombatFx.firework(level, end);
        }
    }

    private void plant(ServerPlayer hunter, ItemStack stack) {
        Vec3 eye = hunter.getEyePosition();
        var hit = clip(hunter, eye, eye.add(hunter.getLookAngle().scale(4.5)));
        Vec3 at = hit.getType() == HitResult.Type.BLOCK && hit.getDirection() == Direction.UP
                ? hit.getLocation() : hunter.position();
        // 引信只属于本局，区块卸载后不能作为普通鞭炮重新读回。
        FirecrackerEntity firecracker = new FirecrackerEntity(TMMEntities.FIRECRACKER, level) {
            @Override public boolean shouldBeSaved() { return false; }
            @Override protected boolean shouldDetonate() { return NianShouRound.this.detonate(this); }
        };
        firecracker.setPos(at.x, at.y, at.z);
        firecracker.setYRot(hunter.getYHeadRot());
        firecracker.setSkin(ItemSkinManager.getEquippedSkin(hunter, stack));
        if (level.addFreshEntity(firecracker)) {
            fuses.put(firecracker, elapsed() + FUSE);
            stack.shrink(1);
        }
    }

    private boolean detonate(FirecrackerEntity firecracker) {
        Long due = fuses.get(firecracker);
        if (due == null || !fighting() || elapsed() < due) return false;
        fuses.remove(firecracker);
        boolean startled = false;
        for (ServerPlayer beast : liveBeasts()) {
            UUID id = beast.getUUID();
            if (beast.hasEffect(ModEffects.SAFE_TIME) || firecracker.distanceToSqr(beast) > FIRECRACKER_RADIUS * FIRECRACKER_RADIUS
                    || clip(beast, firecracker.position().add(0, .1, 0), beast.getEyePosition()).getType() != HitResult.Type.MISS
                    || !rules.startle(id, elapsed())) continue;
            Beast state = beasts.get(id);
            updatePhase(beast, state, elapsed());
            NianCombatFx.play(beast, "stun", state.heading);
            startled = true;
        }
        if (startled) announce("stun");
        return true;
    }

    private boolean damage(ServerPlayer source, ServerPlayer victim, Skill skill, int amount) {
        UUID id = victim.getUUID();
        if (!fighting() || !alive(source) || !alive(victim) || source.hasEffect(ModEffects.SAFE_TIME)
                || victim.hasEffect(ModEffects.SAFE_TIME) || !rules.allowHit(source.getUUID(), id, skill, elapsed())) return false;
        ResourceLocation reason = SRE.id("nian_" + NianShouKit.key(skill));
        var health = DreamHealthComponent.KEY.get(victim);
        int before = health.currentHealth();
        if (!health.hurtDeferred(source, amount, reason, rules.onZero(id))) return false;
        int hp = health.currentHealth();
        // 车辆、格挡或护盾完全吸收时，不能误报击中躯干，也不触发命中烟花。
        if (hp >= before) return false;
        Beast state = beasts.get(id);
        if (state != null) {
            state.bar.setName(text("boss", state.name, hp, rules.maxBeastHealth));
            state.bar.setProgress(hp / (float) rules.maxBeastHealth);
            NianCombatFx.reaction(victim, skill);
            if (rules.interrupt(id, skill, elapsed())) {
                // 挥爪和震吼的前摇不锁移动；冲撞中断还需解除定身及客户端预警。
                if (state.phase == Phase.IDLE) NianBeastEntity.animate(victim, "idle");
                else updatePhase(victim, state, elapsed());
                NianCombatFx.stop(victim);
                victim.displayClientMessage(text("interrupted"), true);
                source.displayClientMessage(text("interrupt", state.name), true);
            }
        }
        SpecialWeaponHitFeedback.hit(source, victim);
        NianCombatFx.hurt(source, victim, skill);
        if (!rules.active(id)) {
            release(victim);
            pending = new Elimination(victim, source, reason);
            try {
                GameUtils.forceKillPlayer(victim, false, source, reason);
            } finally {
                pending = null;
            }
        }
        return true;
    }

    private record Elimination(ServerPlayer victim, Player killer, ResourceLocation reason) {}

    boolean takeElimination(ServerPlayer victim, Player killer, ResourceLocation reason) {
        if (pending == null || !pending.equals(new Elimination(victim, killer, reason))) return false;
        pending = null;
        return true;
    }

    private void announce(String key) {
        for (ServerPlayer player : level.players()) if (alive(player)) player.displayClientMessage(text(key), true);
    }

    private void finish(Outcome outcome) {
        ended = true;
        var result = SREGameRoundEndComponent.KEY.get(level);
        result.resetCustomWinnerData();
        if (outcome == Outcome.EMPTY) {
            result.setWinStatus(GameUtils.WinStatus.NO_PLAYER);
        } else {
            boolean huntersWin = outcome == Outcome.DEFEATED;
            result.CustomWinnerID = "nianshou";
            result.CustomWinnerTitle = Component.translatable("game.win.star.nianshou." + (huntersWin ? "hunters" : "beast"));
            result.CustomWinnerSubtitle = Component.translatable("game.win.star.nianshou." + outcome.name().toLowerCase(Locale.ROOT));
            result.CustomWinnerColor = (huntersWin ? SpecialGameModeRoles.NIAN_HUNTER : SpecialGameModeRoles.NIAN_BEAST).color();
            roster.forEach((id, profile) -> {
                boolean won = rules.won(id, outcome);
                if (won) result.CustomWinnerPlayers.add(id);
                result.players.add(result.new RoundEndData(profile, !rules.active(id), won));
            });
            result.setWinStatus(GameUtils.WinStatus.CUSTOM_COMPONENT);
        }
        GameUtils.stopGame(level);
    }

    void leave(ServerPlayer player) {
        UUID id = player.getUUID();
        if (lineup.original(id) != player) return;
        spawns.leave(player);
        if (rules.active(id)) release(player);
        lineup.retire(id);
    }

    private void release(ServerPlayer player) {
        Beast state = beasts.get(player.getUUID());
        for (Beast other : beasts.values()) other.bar.removePlayer(player);
        NianShouKit.clear(player, state != null);
        DreamHealthComponent.KEY.get(player).endRoundHealth();
        var knockdown = knockdowns.remove(player.getUUID());
        if (knockdown != null) knockdown.clear(player);
        if (state != null) {
            state.bar.removeAllPlayers();
            if (state.phase == Phase.CHARGE || state.phase == Phase.DASH) NianCombatFx.stop(player);
            NianMovement.NORMAL.apply(player);
            NianBeastEntity.animate(player, "idle");
            EntityDisguise.clear(player);
        }
    }

    void close() {
        ended = true;
        spawns.close();
        supplies.clear();
        for (UUID id : roster.keySet()) {
            ServerPlayer player = lineup.original(id);
            if (!rules.active(id) || player == null) continue;
            // 若在整组切换冒险时中断，立即撤回已经切换的成员，不等结算淡出。
            if (!lineup.deployed() && rules.isBeast(id) && present(player)) {
                player.setCamera(player);
                player.setGameMode(GameType.SPECTATOR);
                GameUtils.normalizeSpectatorFlightAbilities(player);
            }
            release(player);
        }
        for (Beast state : beasts.values()) state.bar.removeAllPlayers();
        fuses.keySet().forEach(FirecrackerEntity::discard);
        fuses.clear();
    }
}
