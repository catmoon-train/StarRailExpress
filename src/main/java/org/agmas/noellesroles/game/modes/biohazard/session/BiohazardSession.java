package org.agmas.noellesroles.game.modes.biohazard.session;

import com.mojang.authlib.GameProfile;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.event.OnShieldBroken;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.morph.MorphApi;
import io.wifi.starrailexpress.network.BreakArmorPayload;
import io.wifi.starrailexpress.util.ParticleFx;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.events.ModdedRoleAssigned;
import org.agmas.harpymodloader.modifiers.HMLModifiers;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.game.modes.biohazard.BioFaction;
import org.agmas.noellesroles.game.modes.biohazard.BiohazardRules;
import org.agmas.noellesroles.game.modes.biohazard.BiohazardVehicles;
import org.agmas.noellesroles.game.modes.biohazard.BioStrain;
import org.agmas.noellesroles.game.modes.biohazard.InfectedGrowth;
import org.agmas.noellesroles.game.modes.biohazard.cinematic.BiohazardIntroService;
import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardGunSpec;
import org.agmas.noellesroles.game.modes.biohazard.combat.ClawTiming;
import org.agmas.noellesroles.game.modes.biohazard.content.BioGunItem;
import org.agmas.noellesroles.game.modes.biohazard.content.BiohazardItems;
import org.agmas.noellesroles.game.modes.biohazard.crisis.BiohazardCrisisDirector;
import org.agmas.noellesroles.game.modes.biohazard.crisis.BiohazardDoorManager;
import org.agmas.noellesroles.game.modes.biohazard.network.BiohazardPayloads;
import org.agmas.noellesroles.game.modes.biohazard.roguelike.BiohazardCardId;
import org.agmas.noellesroles.game.modes.biohazard.roguelike.BiohazardDraftService;
import org.agmas.noellesroles.game.modes.biohazard.roguelike.BiohazardSynergy;
import org.agmas.noellesroles.game.modes.biohazard.role.BioInfectedRole;
import org.agmas.noellesroles.game.modes.biohazard.role.BioTerminatorRole;
import org.agmas.noellesroles.game.modes.biohazard.role.BiohazardRoles;
import org.agmas.noellesroles.game.modes.biohazard.role.BioHumanSkill;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.vehicle.VehicleEntity;
import org.agmas.noellesroles.vehicle.VehicleModel;
import org.agmas.noellesroles.vehicle.Vehicles;
import org.jetbrains.annotations.Nullable;

import java.util.*;

public final class BiohazardSession {
    public enum Phase {
        INTRO(0),
        INCUBATION(1),
        ACTIVE(2),
        CLIMAX(3),
        ENDED(4);

        public final byte id;

        Phase(int id) {
            this.id = (byte) id;
        }
    }

    public static final class PlayerState {
        public BioFaction faction = BioFaction.HUMAN;
        public boolean terminator = false;
        public BioStrain strain;
        private long strainDeadline;
        public long strainEffectUntil;

        private final InfectedGrowth growth = new InfectedGrowth();

        private int strainBaseHp(int players) {
            int base = strain == null ? BioStrain.unscaledHp(players, terminator, evolved) : strain.baseHp(players, evolved);
            return growth.maxHp(base);
        }
        public boolean evolved = false;
        public int rage = 0;
        public int draftCharge = 0;
        public BioHumanSkill humanSkill;
        public ClawTiming clawTiming = new ClawTiming();
        public long nextClawTick;
        public int clawHits;
        public long breakthroughUntil;
        Vec3 cocoonAnchor;
        BioCardState cards = new BioCardState();
        private long rangedChargeTick;
        private long lastClawChargeTick = -1;
        private int rangedChargeThisTick;
        public int draftSlots = BiohazardRules.INITIAL_DRAFT_SLOTS;
        public int shopDraftCount = 0;
        public final List<BiohazardCardId> ownedCards = new ArrayList<>();
        public final Deque<List<BiohazardCardId>> pendingOffers = new ArrayDeque<>();
        public long respawnAtTick = 0L;
        public long cocoonUntilTick = 0L;
        public boolean permanentlyDead = false;
        public boolean antiserumConsumed = false;
        public boolean meleeDeathUsed;
        public boolean slowRespawn;
        public int shotCounter = 0;
        public long lastHurtTick = 0L;
        public long lastRegenShieldTick = 0L;
        public long lastTrapGrantTick = 0L;
        public int maxShields = 0;
        public int maxVirtualHp = BiohazardRules.CIVILIAN_HP;
        public long lastMonsterHurtSfxTick = 0L;
        public int damageMilestoneCarry = 0;
        public int roundKills = 0;
        public int roundInfections = 0;
        public boolean freeRerollUsed = false;
        public boolean midEvolved = false;
        public boolean mutationSynergyGranted = false;
        public long lastFortressRegenTick = 0L;
        public long lastSwarmRageTick = 0L;
        public long lastScreechTick = 0L;
        public int recentDmgWindow = 0;
        public long recentDmgStartTick = 0L;
        public boolean commandoHero = false;
        public boolean armorHero = false;
        public long lastRpgResupplyTick = 0L;
        public long spawnProtectUntilTick = 0L;
        public long crowdArmorUntilTick = 0L;
        public int gunHitsWindowCount = 0;
        public long gunHitsWindowStartTick = 0L;
        public final Map<UUID, Integer> damageByAttacker = new HashMap<>();
        public final Map<UUID, Long> damageTickByAttacker = new HashMap<>();
        public final Map<UUID, Long> recentShooterTick = new HashMap<>();
        public String playerName = "";
        public int totalDamageDealt = 0;
        public int totalShieldsBroken = 0;
        public int permExecutions = 0;
        public int objectivesClaimed = 0;
    }

    private static final List<String> SAFE_MODIFIER_PATHS = List.of(
            "tiny", "tall", "feather", "magnate", "taskmaster", "vigorous"
    );

    private final Map<UUID, PlayerState> states = new HashMap<>();
    private final BioCardEffects cardEffects = new BioCardEffects(this);
    private final BiohazardDoorManager doorManager = new BiohazardDoorManager();
    private final BiohazardCrisisDirector crisisDirector = new BiohazardCrisisDirector();
    private final Set<UUID> winners = new HashSet<>();

    private Phase phase = Phase.INTRO;
    private int totalPlayers = 0;
    private long phaseStartedTick = 0L;
    private long lastIncomeTick = 0L;
    private long lastSpeedRefreshTick = 0L;
    private long lastHeartbeatTick = 0L;
    private long lastSyncTick = 0L;
    private long lastZoneSyncTick = 0L;
    private long lastInfectionOrOutbreakTick = 0L;
    private int mutationWavesTriggered = 0;
    private long nextAutoVehicleTick = 0L;
    private int autoVehicleIndex = 0;
    private boolean blackoutPulseState = false;
    private boolean resultFrozen = false;
    private boolean humansWon = false;

    public Phase phase() {
        return phase;
    }

    public BiohazardDoorManager doors() {
        return doorManager;
    }

    public BiohazardCrisisDirector crisis() {
        return crisisDirector;
    }

    public int totalPlayers() {
        return totalPlayers;
    }

    public int doorFatigueTicks() {
        return BiohazardRules.doorFatigueTicks(totalPlayers);
    }

    public int crowbarCooldownTicks() {
        return BiohazardRules.crowbarCooldownTicks(totalPlayers);
    }

    public boolean isCommandoHero(UUID uuid) {
        PlayerState st = states.get(uuid);
        return st != null && st.commandoHero;
    }

    public boolean isArmorHero(UUID uuid) {
        PlayerState st = states.get(uuid);
        return st != null && st.armorHero;
    }

    public boolean canUseBioRpg(UUID uuid) {
        PlayerState st = states.get(uuid);
        return st != null && st.faction.isHumanAligned() && !st.permanentlyDead
                && st.respawnAtTick <= 0 && st.cocoonUntilTick <= 0L
                && (st.armorHero || st.ownedCards.contains(BiohazardCardId.H_RPG_ORDNANCE));
    }

    public boolean canOperateBioVehicle(UUID uuid, VehicleModel model) {
        PlayerState st = states.get(uuid);
        return st != null && st.faction.isHumanAligned() && !st.permanentlyDead
                && st.respawnAtTick <= 0 && st.cocoonUntilTick <= 0L
                && (st.armorHero
                || st.ownedCards.contains(BiohazardCardId.H_VEHICLE_LICENSE)
                || st.ownedCards.contains(BiohazardCardId.H_HEAVY_ARMOR_DROP)
                || st.ownedCards.contains(BiohazardCardId.H_TACTICAL_AIRLIFT));
    }

    public boolean hasCrowdArmor(UUID uuid, long now) {
        PlayerState st = states.get(uuid);
        return st != null && now < st.crowdArmorUntilTick;
    }

    public float recordHitAndGetKnockbackMult(ServerPlayer victim, @Nullable ServerPlayer attacker, long now, boolean isGun) {
        PlayerState vst = states.get(victim.getUUID());
        if (vst == null || !isGun) {
            return 1.0F;
        }
        if (now - vst.gunHitsWindowStartTick > 30L) {
            vst.gunHitsWindowStartTick = now;
            vst.gunHitsWindowCount = 1;
        } else {
            vst.gunHitsWindowCount++;
        }
        if (attacker != null) {
            vst.recentShooterTick.put(attacker.getUUID(), now);
        }
        vst.recentShooterTick.entrySet().removeIf(e -> now - e.getValue() > BiohazardRules.CROWD_ARMOR_WINDOW_TICKS);
        return BiohazardRules.computeKnockbackDiminishingMultiplier(
                vst.gunHitsWindowCount,
                vst.recentShooterTick.size(),
                now < vst.crowdArmorUntilTick);
    }

    public boolean isResultFrozen() {
        return resultFrozen;
    }

    public boolean didHumansWin() {
        return humansWon;
    }

    public Set<UUID> winners() {
        return winners;
    }

    public boolean isTransforming(UUID uuid) {
        PlayerState st = states.get(uuid);
        return st != null && st.cocoonUntilTick > 0;
    }

    public @Nullable PlayerState state(UUID uuid) {
        return states.get(uuid);
    }

    public BioFaction factionOf(UUID uuid) {
        PlayerState st = states.get(uuid);
        return st == null ? BioFaction.HUMAN : st.faction;
    }

    public boolean hasCard(UUID uuid, BiohazardCardId card) {
        PlayerState st = states.get(uuid);
        return st != null && st.ownedCards.contains(card);
    }

    public boolean hasSynergy(UUID uuid, BiohazardSynergy synergy) {
        PlayerState st = states.get(uuid);
        return st != null && BiohazardSynergy.countTag(st.ownedCards, synergy) >= synergy.threshold;
    }

    public int currentHumanMoralePct(ServerLevel level) {
        int aliveInfected = 0;
        int aliveHumans = 0;
        for (ServerPlayer p : level.players()) {
            PlayerState ps = states.get(p.getUUID());
            if (ps == null || ps.permanentlyDead || !GameUtils.isPlayerAliveAndSurvival(p)) continue;
            if (ps.faction.isInfected()) {
                aliveInfected++;
            } else if (ps.faction.isHumanAligned()) {
                aliveHumans++;
            }
        }
        return BiohazardRules.computeRatioMoralePct(aliveInfected, aliveHumans, totalPlayers);
    }

    public boolean isEvolved(UUID uuid) {
        PlayerState st = states.get(uuid);
        return st != null && st.evolved;
    }

    public boolean isTerminator(UUID uuid) {
        PlayerState st = states.get(uuid);
        return st != null && st.terminator;
    }

    public void initialize(ServerLevel level, SREGameWorldComponent gameComp, List<ServerPlayer> players) {
        states.clear();
        winners.clear();
        doorManager.clear();
        temporaryShields.clear();
        resultFrozen = false;
        humansWon = false;
        totalPlayers = players.size();

        long now = level.getGameTime();
        phase = Phase.INTRO;
        phaseStartedTick = now;
        lastIncomeTick = now;
        lastSpeedRefreshTick = now;
        lastHeartbeatTick = now;
        lastSyncTick = 0L;
        lastZoneSyncTick = 0L;
        lastInfectionOrOutbreakTick = now;
        mutationWavesTriggered = 0;
        nextAutoVehicleTick = 0L;
        autoVehicleIndex = 0;
        crisisDirector.reset(now + BiohazardRules.INTRO_TICKS + BiohazardRules.INCUBATION_TICKS, totalPlayers);

        gameComp.clearRoleMap();
        List<BioHumanSkill> identities = new ArrayList<>();
        Random identityRandom = new Random(level.random.nextLong());
        for (ServerPlayer sp : players) {
            if (identities.isEmpty()) {
                Collections.addAll(identities, BioHumanSkill.values());
                Collections.shuffle(identities, identityRandom);
            }
            PlayerState st = new PlayerState();
            st.faction = BioFaction.HUMAN;
            st.maxShields = 0;
            st.humanSkill = identities.removeLast();
            st.playerName = sp.getScoreboardName();
            states.put(sp.getUUID(), st);
            gameComp.addRole(sp, BiohazardRoles.BIO_HUMAN, false);
        }
        gameComp.syncRolesNow();

        for (ServerPlayer sp : players) {
            ModdedRoleAssigned.EVENT.invoker().assignModdedRole(sp, BiohazardRoles.BIO_HUMAN);
            equipHumanDefault(sp);
            syncVirtualHealthAndShields(sp, 0, true);
            lockPlayerForIntro(sp, BiohazardRules.INTRO_TICKS);
        }

        // 开场 5s 检疫运镜冻结对局时间，避免侵占 45s 潜伏期
        SREGameTimeComponent.KEY.get(level).setTimeFrozen(true);
        BiohazardIntroService.sendOpeningIntro(level, players);
        syncAllPlayers(level);
    }

    public void tick(ServerLevel level, SREGameWorldComponent gameComp) {
        if (phase == Phase.ENDED || resultFrozen) {
            return;
        }
        long now = level.getGameTime();
        tickTemporaryShields(level);
        for (ServerPlayer player : level.players()) {
            if (states.containsKey(player.getUUID()) && GameUtils.isPlayerAliveAndSurvival(player)) {
                returnDuplicateGuns(player);
            }
        }
        if (phase == Phase.INTRO) {
            if (now - phaseStartedTick >= BiohazardRules.INTRO_TICKS) {
                finishIntroBeginIncubation(level);
            }
            return;
        }

        if (phase == Phase.INCUBATION) {
            long elapsed = now - phaseStartedTick;
            long remaining = BiohazardRules.INCUBATION_TICKS - elapsed;
            // 只在潜伏期真正尚未结束的窗口内播放心跳：补下界 remaining > 0，
            // 避免 phaseStartedTick 为上一局残留值时 remaining 变成大负数而无限循环播放。
            if (remaining > 0L && remaining <= BiohazardRules.HEARTBEAT_WARN_TICKS
                    && now - lastHeartbeatTick >= 20L) {
                lastHeartbeatTick = now;
                float pitch = 0.85F + (1.0F - (remaining / (float) BiohazardRules.HEARTBEAT_WARN_TICKS)) * 0.45F;
                for (ServerPlayer p : level.players()) {
                    p.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.MASTER, 0.9F, pitch);
                }
            }
            if (elapsed >= BiohazardRules.INCUBATION_TICKS) {
                triggerOutbreak(level, gameComp);
            }
        } else {
            tickActiveMatch(level, gameComp, now);
        }

        if (now - lastSyncTick >= 10L) {
            lastSyncTick = now;
            syncAllPlayers(level);
        }
        if (now - lastZoneSyncTick >= 15L) {
            lastZoneSyncTick = now;
            syncZoneMarkers(level);
        }
    }

    private void finishIntroBeginIncubation(ServerLevel level) {
        SREGameTimeComponent.KEY.get(level).setTimeFrozen(false);
        phase = Phase.INCUBATION;
        phaseStartedTick = level.getGameTime();
        for (ServerPlayer sp : level.players()) {
            sp.removeEffect(ModEffects.MOVE_BANED);
            sp.removeEffect(ModEffects.USED_BANED);
            sp.removeEffect(ModEffects.SKILL_BANED);
            var state = states.get(sp.getUUID());
            if (state != null && state.humanSkill != null) {
                sp.displayClientMessage(Component.translatable("biohazard.identity.assigned",
                        Component.translatable(state.humanSkill.nameKey())).withStyle(ChatFormatting.AQUA), false);
            }
            sp.displayClientMessage(Component.translatable("message.noellesroles.biohazard.incubation_started")
                    .withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD), true);
        }
        syncAllPlayers(level);
    }

    private void triggerOutbreak(ServerLevel level, SREGameWorldComponent gameComp) {
        phase = Phase.ACTIVE;
        long now = level.getGameTime();
        phaseStartedTick = now;
        lastIncomeTick = now;
        lastInfectionOrOutbreakTick = now;
        mutationWavesTriggered = 0;

        List<ServerPlayer> candidates = new ArrayList<>();
        for (ServerPlayer sp : level.players()) {
            if (GameUtils.isPlayerAliveAndSurvival(sp) && states.containsKey(sp.getUUID())) {
                candidates.add(sp);
            }
        }
        if (candidates.isEmpty()) {
            finishRound(level, gameComp, false);
            return;
        }
        crisisDirector.reset(now, candidates.size());
        Collections.shuffle(candidates, new Random(level.random.nextLong()));
        int termCount = Math.min(candidates.size(), BiohazardRules.initialTerminatorCount(candidates.size()));
        int helperCount = Math.min(Math.max(0, candidates.size() - termCount),
                BiohazardRules.initialHelperInfectedCount(candidates.size()));

        ServerPlayer mainTerminator = null;
        for (int i = 0; i < termCount; i++) {
            ServerPlayer sp = candidates.get(i);
            promoteToInfected(level, gameComp, sp, true);
            if (mainTerminator == null) mainTerminator = sp;
        }
        for (int i = termCount; i < termCount + helperCount; i++) {
            promoteToInfected(level, gameComp, candidates.get(i), false);
        }

        assignCompatibleModifiers(level, candidates);

        for (ServerPlayer sp : candidates) {
            if (states.get(sp.getUUID()).faction == BioFaction.HUMAN) {
                SREPlayerShopComponent.KEY.get(sp).addToBalance(BiohazardRules.HUMAN_OUTBREAK_BONUS_GOLD);
            }
            queueOffer(sp, BiohazardCardId.Rarity.COMMON);
        }
        if (mainTerminator != null) {
            BiohazardIntroService.sendTerminatorAwakening(level, mainTerminator, level.players());
        }
        level.playSound(null, level.getSharedSpawnPos(), SoundEvents.WITHER_SPAWN, SoundSource.MASTER, 1.1F, 0.85F);
        syncAllPlayers(level);
    }

    private void assignCompatibleModifiers(ServerLevel level, List<ServerPlayer> players) {
        WorldModifierComponent wmc = WorldModifierComponent.KEY.get(level);
        wmc.clearAll();
        List<SREModifier> pool = new ArrayList<>();
        for (String path : SAFE_MODIFIER_PATHS) {
            SREModifier m = HMLModifiers.getModifierByPath(path);
            if (m != null) pool.add(m);
        }
        if (pool.isEmpty()) {
            return;
        }
        for (ServerPlayer sp : players) {
            SREModifier chosen = pool.get(level.random.nextInt(pool.size()));
            wmc.addModifier(sp.getUUID(), chosen, false);
        }
        wmc.syncNow();
    }

    private void tickActiveMatch(ServerLevel level, SREGameWorldComponent gameComp, long now) {
        doorManager.tick(level);
        crisisDirector.tick(level, this);
        tickRpgResupplyAndArmorDrops(level, now);

        if (now - lastIncomeTick >= BiohazardRules.PASSIVE_INCOME_INTERVAL_TICKS) {
            lastIncomeTick = now;
            for (ServerPlayer sp : level.players()) {
                if (!GameUtils.isPlayerAliveAndSurvival(sp)) continue;
                PlayerState pst = states.get(sp.getUUID());
                if (pst == null) continue;
                int base = pst.faction.isInfected()
                        ? BiohazardRules.INFECTED_PASSIVE_INCOME_GOLD
                        : BiohazardRules.HUMAN_PASSIVE_INCOME_GOLD;
                int bonus = (!pst.faction.isInfected() && hasCard(sp.getUUID(), BiohazardCardId.H_ACCOUNTANT_DIVIDEND)) ? 16 : 0;
                SREPlayerShopComponent.KEY.get(sp).addToBalance(base + bonus);
                if (pst.ownedCards.contains(BiohazardCardId.Z_METABOLISM)) healInfectedHp(sp, 18);
            }
        }

        if (now - lastSpeedRefreshTick >= BiohazardRules.SPEED_REFRESH_INTERVAL_TICKS) {
            lastSpeedRefreshTick = now;
            for (ServerPlayer sp : level.players()) {
                if (!GameUtils.isPlayerAliveAndSurvival(sp)) continue;
                PlayerState st = states.get(sp.getUUID());
                if (st == null) continue;
                if (st.faction.isInfected()) {
                    if (!sp.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)) {
                        boolean swarmSpeed = hasSynergy(sp.getUUID(), BiohazardSynergy.SWARM)
                                || hasNearbyInfectedWithSynergy(level, sp, BiohazardSynergy.SWARM, 6.0D);
                        sp.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED,
                                BiohazardRules.SPEED_REFRESH_DURATION_TICKS, swarmSpeed ? 1 : 0, true, false, true));
                    }
                } else if (st.faction == BioFaction.GHOST_HUNTER) {
                    sp.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED,
                            BiohazardRules.SPEED_REFRESH_DURATION_TICKS, 1, true, false, true));
                } else if (hasSynergy(sp.getUUID(), BiohazardSynergy.EXECUTION)
                        && sp.getMainHandItem().is(BiohazardItems.BIO_KNIFE)) {
                    sp.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED,
                            BiohazardRules.SPEED_REFRESH_DURATION_TICKS, 0, true, false, true));
                }
            }
        }

        boolean nextPulse = crisisDirector.isBlackoutActive(now) && ((now / 20L) % 4L == 0L);
        blackoutPulseState = nextPulse;

        for (ServerPlayer sp : level.players()) {
            PlayerState st = states.get(sp.getUUID());
            if (st == null) continue;

            // 转化开始就开放选择，提早确认也必须等满三秒。
            if (st.cocoonUntilTick > 0L) {
                if (now < st.cocoonUntilTick) {
                    BioTransformation.hold(sp, st);
                    continue;
                }
                BioTransformation.finish(sp, st);
                syncSinglePlayer(sp);
            }

            // 远程阵亡 10s 复活
            if (st.respawnAtTick > 0L && !st.permanentlyDead) {
                if (now >= st.respawnAtTick) {
                    st.respawnAtTick = 0L;
                    respawnInfected(level, sp, st);
                    syncSinglePlayer(sp);
                }
                continue;
            }

            if (!GameUtils.isPlayerAliveAndSurvival(sp)) continue;

            if (st.strainDeadline > 0 && now >= st.strainDeadline) pickStrain(sp, -1);
            if (st.cards.resistsSlow(now)) sp.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
            if (st.faction.isInfected() && !st.permanentlyDead) {
                int previousLevel = st.growth.level();
                int regen = st.growth.tickAlive();
                applyLevelUp(sp, st, previousLevel);
                if (regen > 0 && DreamHealthComponent.KEY.get(sp).currentHealth() < st.maxVirtualHp) {
                    healInfectedHp(sp, regen);
                }
            }
            int unlocked = BiohazardRules.draftSlotsAfterOutbreak(now - phaseStartedTick);
            while (st.draftSlots < unlocked && !st.permanentlyDead) {
                st.draftSlots++;
                queueOffer(sp, BiohazardCardId.Rarity.COMMON);
                sp.displayClientMessage(Component.translatable("biohazard.draft.unlocked", st.draftSlots)
                        .withStyle(ChatFormatting.GREEN), true);
            }

            // 厚皮再生角质：脱战 6s 后每 3s 回复 20 点虚拟生命值
            if (st.faction.isInfected() && hasCard(sp.getUUID(), BiohazardCardId.Z_THICK_CARAPACE)
                    && now - st.lastHurtTick >= 120L && now - st.lastRegenShieldTick >= 60L) {
                st.lastRegenShieldTick = now;
                healInfectedHp(sp, 20);
            }

            // 设陷者电磁绊雷：每 35s 获 1 枚震撼弹
            if (st.faction.isHumanAligned() && hasCard(sp.getUUID(), BiohazardCardId.H_TRAPPER_TRIPWIRE)
                    && now - st.lastTrapGrantTick >= 35 * 20L) {
                st.lastTrapGrantTick = now;
                if (sp.getInventory().countItem(BiohazardItems.BIO_SHOCK_GRENADE) < 2) {
                    sp.addItem(BiohazardItems.BIO_SHOCK_GRENADE.getDefaultInstance());
                }
            }

            // 铁壁共鸣 (2+)：脱战 12s 后每 18s 获得 1 层持续 18s 的临时护盾
            if (st.faction.isHumanAligned() && hasSynergy(sp.getUUID(), BiohazardSynergy.FORTRESS)
                    && now - st.lastHurtTick >= 12 * 20L && now - st.lastFortressRegenTick >= 18 * 20L) {
                st.lastFortressRegenTick = now;
                grantTemporaryShield(sp, 1, 18 * 20);
            }

            // 尸潮共鸣 (2+)：每 2s 被动 +4 怒气
            if (st.faction.isInfected() && hasSynergy(sp.getUUID(), BiohazardSynergy.SWARM)
                    && now - st.lastSwarmRageTick >= 40L) {
                st.lastSwarmRageTick = now;
                addRage(sp, 4);
            }

            // 潜影共鸣 (2+)：潜行脱战 1.5s 获得生物拟态隐身
            if (st.faction.isInfected() && hasSynergy(sp.getUUID(), BiohazardSynergy.STALKER)
                    && sp.isShiftKeyDown() && now - st.lastHurtTick >= 30L) {
                sp.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 15, 0, true, false, false));
            }
        }

        // 防守僵局破冰：长时间无人类被转化时，触发病原狂潮助推僵局破点（最多 2 波）
        if (mutationWavesTriggered < BiohazardRules.MAX_MUTATION_WAVES
                && now - lastInfectionOrOutbreakTick >= BiohazardRules.stalemateMutationTicks(totalPlayers)) {
            mutationWavesTriggered++;
            lastInfectionOrOutbreakTick = now;
            for (ServerPlayer sp : level.players()) {
                PlayerState pst = states.get(sp.getUUID());
                if (pst != null && !pst.permanentlyDead && pst.faction.isInfected() && GameUtils.isPlayerAliveAndSurvival(sp)) {
                    boostInfectedMaxAndHealHp(sp, 40, 80, 120);
                    addRage(sp, 30);
                }
            }
            for (ServerPlayer sp : level.players()) {
                sp.displayClientMessage(Component.translatable("message.noellesroles.biohazard.mutation_wave",
                        mutationWavesTriggered).withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD), false);
            }
            level.playSound(null, level.getSharedSpawnPos(), SoundEvents.WARDEN_ROAR, SoundSource.MASTER, 0.9F, 0.8F);
        }

        checkClimaxAndVictory(level, gameComp);
    }

    private void checkClimaxAndVictory(ServerLevel level, SREGameWorldComponent gameComp) {
        int aliveHumans = 0;
        int aliveHunters = 0;
        int aliveInfected = 0;
        int transforming = 0, waiting = 0, slowRespawns = 0;

        for (ServerPlayer sp : level.players()) {
            PlayerState st = states.get(sp.getUUID());
            if (st == null || st.permanentlyDead) continue;
            if (st.cocoonUntilTick > 0L) {
                transforming++;
                continue;
            }
            if (st.respawnAtTick > 0L) {
                waiting++;
                if (st.slowRespawn) slowRespawns++;
                continue;
            }
            if (!GameUtils.isPlayerAliveAndSurvival(sp)) continue;
            if (st.faction == BioFaction.HUMAN) aliveHumans++;
            else if (st.faction == BioFaction.GHOST_HUNTER) aliveHunters++;
            else aliveInfected++;
        }

        if (aliveHumans + aliveHunters <= 0 && transforming == 0) {
            finishRound(level, gameComp, false);
            return;
        }
        if (BiohazardRules.infectedWipedOut(aliveInfected, transforming, waiting, slowRespawns)) {
            finishRound(level, gameComp, true);
            return;
        }
        if (!SREGameTimeComponent.KEY.get(level).hasTime()) {
            finishRound(level, gameComp, true);
            return;
        }

        int remainingTicks = SREGameTimeComponent.KEY.get(level).getTime();
        if (phase == Phase.ACTIVE
                && BiohazardRules.canAwakenGhostHunter(aliveHumans, totalPlayers, remainingTicks, aliveHunters)) {
            phase = Phase.CLIMAX;
            for (ServerPlayer sp : level.players()) {
                PlayerState pst = states.get(sp.getUUID());
                if (pst != null && pst.faction == BioFaction.HUMAN && GameUtils.isPlayerAliveAndSurvival(sp)) {
                    grantHumanShield(sp, 1);
                    for (int slot = 0; slot < sp.getInventory().getContainerSize(); slot++) {
                        ItemStack stack = sp.getInventory().getItem(slot);
                        if (stack.getItem() instanceof BioGunItem bg && !bg.spec().hasInfiniteClip()) {
                            BioGunItem.setAmmo(stack, bg.spec(), bg.spec().magSize);
                        }
                    }
                    sp.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 120, 0, true, false, true));
                }
                sp.displayClientMessage(Component.translatable("message.noellesroles.biohazard.climax_hunter_unlocked")
                        .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), false);
            }
        }
    }

    public boolean canAwakenGhostHunter(ServerPlayer player) {
        if (phase != Phase.CLIMAX || resultFrozen || !GameUtils.isPlayerAliveAndSurvival(player)) return false;
        PlayerState st = states.get(player.getUUID());
        if (st == null || st.faction != BioFaction.HUMAN || st.permanentlyDead || st.cocoonUntilTick > 0L) return false;

        ServerLevel level = player.serverLevel();
        int aliveHumans = 0;
        int currentHunters = 0;
        for (ServerPlayer p : level.players()) {
            PlayerState ps = states.get(p.getUUID());
            if (ps == null || ps.permanentlyDead || !GameUtils.isPlayerAliveAndSurvival(p)) continue;
            if (ps.faction == BioFaction.HUMAN) aliveHumans++;
            else if (ps.faction == BioFaction.GHOST_HUNTER) currentHunters++;
        }
        int remaining = SREGameTimeComponent.KEY.get(level).getTime();
        return BiohazardRules.canAwakenGhostHunter(aliveHumans, totalPlayers, remaining, currentHunters);
    }

    public boolean tryAwakenGhostHunter(ServerPlayer player) {
        if (!canAwakenGhostHunter(player)) return false;
        ItemStack held = player.getMainHandItem();
        if (held.is(ModItems.RPG) || held.is(Vehicles.CARD)) {
            return applyArmorHeroAwakening(player);
        }
        boolean awakenCommando = held.getItem() instanceof BioGunItem heldGun
                && heldGun.spec().profile != BiohazardGunSpec.PISTOL;
        return applyHunterAwakening(player, awakenCommando);
    }

    public boolean tryAwakenArmorHero(ServerPlayer player) {
        if (!canAwakenGhostHunter(player)) return false;
        return applyArmorHeroAwakening(player);
    }

    public boolean forceAwakenArmorHero(ServerPlayer player) {
        if (resultFrozen || !states.containsKey(player.getUUID())) return false;
        return applyArmorHeroAwakening(player);
    }

    public boolean forceAwakenHunter(ServerPlayer player, boolean commando) {
        if (resultFrozen || !states.containsKey(player.getUUID())) return false;
        return applyHunterAwakening(player, commando);
    }

    private boolean applyHunterAwakening(ServerPlayer player, boolean awakenCommando) {
        PlayerState st = states.get(player.getUUID());
        if (st == null) return false;
        ServerLevel level = player.serverLevel();
        st.faction = BioFaction.GHOST_HUNTER;
        st.commandoHero = awakenCommando;
        st.armorHero = false;
        int shields = awakenCommando
                ? BiohazardRules.commandoHeroShields(totalPlayers)
                : BiohazardRules.ghostHunterShields(totalPlayers);
        st.maxShields = shields;
        SREGameWorldComponent gameComp = SREGameWorldComponent.KEY.get(level);
        gameComp.addRole(player, BiohazardRoles.BIO_GHOST_HUNTER, true);
        ModdedRoleAssigned.EVENT.invoker().assignModdedRole(player, BiohazardRoles.BIO_GHOST_HUNTER);
        if (awakenCommando) {
            if (player.getInventory().countItem(BiohazardItems.BIO_KNIFE) == 0) {
                player.addItem(BiohazardItems.BIO_KNIFE.getDefaultInstance());
            }
            for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                ItemStack stItem = player.getInventory().getItem(slot);
                if (stItem.getItem() instanceof BioGunItem bg && !bg.spec().hasInfiniteClip()) {
                    BioGunItem.setAmmo(stItem, bg.spec(), bg.spec().magSize);
                }
            }
            while (player.getInventory().countItem(BiohazardItems.BIO_SHOCK_GRENADE) < 2) {
                if (!player.addItem(BiohazardItems.BIO_SHOCK_GRENADE.getDefaultInstance())) break;
            }
            for (ServerPlayer p : level.players()) {
                p.displayClientMessage(Component.translatable("message.noellesroles.biohazard.commando_awakened",
                        player.getDisplayName()).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
            }
        } else {
            player.getInventory().clearContent();
            for (ItemStack item : BiohazardRoles.BIO_GHOST_HUNTER.getDefaultItems()) {
                player.addItem(item.copy());
            }
        }
        syncVirtualHealthAndShields(player, shields, true);
        BiohazardIntroService.sendHunterAwakening(level, player, level.players(), awakenCommando);
        broadcastTacticalCue(level, BiohazardPayloads.BioTacticalCueS2CPayload.KIND_FEED_AWAKEN,
                awakenCommando ? 1 : 0, player.getScoreboardName(), "");
        level.playSound(null, player.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1.0F, 1.15F);
        syncAllPlayers(level);
        return true;
    }

    private boolean applyArmorHeroAwakening(ServerPlayer player) {
        PlayerState st = states.get(player.getUUID());
        if (st == null) return false;
        ServerLevel level = player.serverLevel();
        st.faction = BioFaction.GHOST_HUNTER;
        st.commandoHero = false;
        st.armorHero = true;
        st.terminator = false;
        st.respawnAtTick = 0L;
        st.cocoonUntilTick = 0L;
        st.permanentlyDead = false;
        int shields = BiohazardRules.armorHeroShields(totalPlayers);
        st.maxShields = shields;
        SREGameWorldComponent gameComp = SREGameWorldComponent.KEY.get(level);
        gameComp.addRole(player, BiohazardRoles.BIO_ARMOR_HERO, true);
        ModdedRoleAssigned.EVENT.invoker().assignModdedRole(player, BiohazardRoles.BIO_ARMOR_HERO);
        player.getInventory().clearContent();
        for (ItemStack item : BiohazardRoles.BIO_ARMOR_HERO.getDefaultItems()) {
            player.addItem(item.copy());
        }
        syncVirtualHealthAndShields(player, shields, true);
        for (ServerPlayer p : level.players()) {
            p.displayClientMessage(Component.translatable("message.noellesroles.biohazard.armor_hero_awakened",
                    player.getDisplayName()).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
        }
        BiohazardIntroService.sendArmorHeroAwakening(level, player, level.players());
        broadcastTacticalCue(level, BiohazardPayloads.BioTacticalCueS2CPayload.KIND_FEED_AWAKEN,
                1, player.getScoreboardName(), "");
        level.playSound(null, player.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1.1F, 0.9F);
        deployVehicleForHero(level, player, BiohazardVehicles.Preset.TANK);
        deployVehicleForHero(level, player, BiohazardVehicles.Preset.BASTION);
        deployVehicleForHero(level, player, BiohazardVehicles.Preset.GUNSHIP);
        nextAutoVehicleTick = level.getGameTime() + BiohazardVehicles.AUTO_DEPLOY_INTERVAL_TICKS;
        syncAllPlayers(level);
        return true;
    }

    public boolean castArmorHeroAirdrop(ServerPlayer player) {
        PlayerState st = states.get(player.getUUID());
        if (st == null || !st.armorHero || st.permanentlyDead || st.respawnAtTick > 0L
                || !GameUtils.isPlayerAliveAndSurvival(player)) return false;
        BiohazardVehicles.Preset preset = BiohazardVehicles.AUTO_DEPLOY_CYCLE[
                autoVehicleIndex++ % BiohazardVehicles.AUTO_DEPLOY_CYCLE.length];
        deployVehicleForHero(player.serverLevel(), player, preset);
        return true;
    }

    private void deployVehicleForHero(ServerLevel level, ServerPlayer hero, BiohazardVehicles.Preset preset) {
        Vec3 spawned = BiohazardVehicles.spawnNearPlayer(level, hero, preset);
        Component name = Component.translatable("vehicle.biohazard." + preset.id);
        if (spawned != null) {
            int bx = (int) Math.floor(spawned.x);
            int by = (int) Math.floor(spawned.y);
            int bz = (int) Math.floor(spawned.z);
            ParticleFx.sendCustom(level, BiohazardIntroService.FX_HUNTER_WAVE, spawned, 25, 2.5F, 1.0F);
            level.playSound(null, bx, by, bz, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.2F, 1.05F);
            for (ServerPlayer p : level.players()) {
                p.displayClientMessage(Component.translatable("message.noellesroles.biohazard.auto_vehicle_deployed",
                        name, bx, by, bz).withStyle(ChatFormatting.GOLD), false);
            }
        } else {
            hero.getInventory().placeItemBackInInventory(preset.card());
            hero.displayClientMessage(Component.translatable("message.noellesroles.biohazard.auto_vehicle_card_fallback",
                    name).withStyle(ChatFormatting.YELLOW), true);
        }
    }

    private void tickRpgResupplyAndArmorDrops(ServerLevel level, long now) {
        List<ServerPlayer> aliveArmorHeroes = null;
        for (ServerPlayer sp : level.players()) {
            PlayerState st = states.get(sp.getUUID());
            if (st == null || st.permanentlyDead || st.respawnAtTick > 0L || st.cocoonUntilTick > 0L
                    || !st.faction.isHumanAligned() || !GameUtils.isPlayerAliveAndSurvival(sp)) continue;
            if ((st.armorHero || st.ownedCards.contains(BiohazardCardId.H_RPG_ORDNANCE))
                    && now - st.lastRpgResupplyTick >= 900L) {
                st.lastRpgResupplyTick = now;
                if (sp.getInventory().countItem(Vehicles.AMMO) < 4) {
                    sp.getInventory().placeItemBackInInventory(new ItemStack(Vehicles.AMMO, 1));
                }
            }
            if (st.armorHero) {
                if (aliveArmorHeroes == null) aliveArmorHeroes = new ArrayList<>();
                aliveArmorHeroes.add(sp);
            }
        }
        if (aliveArmorHeroes != null && !aliveArmorHeroes.isEmpty()
                && (phase == Phase.ACTIVE || phase == Phase.CLIMAX)
                && now >= nextAutoVehicleTick) {
            if (BiohazardVehicles.countActiveVehicles(level) < BiohazardVehicles.MAX_ACTIVE_BIO_VEHICLES) {
                ServerPlayer hero = aliveArmorHeroes.get(autoVehicleIndex % aliveArmorHeroes.size());
                BiohazardVehicles.Preset preset = BiohazardVehicles.AUTO_DEPLOY_CYCLE[
                        autoVehicleIndex++ % BiohazardVehicles.AUTO_DEPLOY_CYCLE.length];
                deployVehicleForHero(level, hero, preset);
            }
            nextAutoVehicleTick = now + BiohazardVehicles.AUTO_DEPLOY_INTERVAL_TICKS;
        }
    }

    public void promoteToInfected(ServerLevel level, SREGameWorldComponent gameComp, ServerPlayer player, boolean terminator) {
        PlayerState st = states.computeIfAbsent(player.getUUID(), k -> new PlayerState());
        st.faction = BioFaction.INFECTED;
        st.commandoHero = false;
        st.armorHero = false;
        st.terminator = terminator;
        st.humanSkill = null;
        st.cards = new BioCardState();
        st.clawHits = 0;
        st.nextClawTick = 0;
        st.clawTiming = new ClawTiming();
        st.breakthroughUntil = 0;
        st.strain = null;
        st.strainDeadline = level.getGameTime() + 20L * BioStrain.CHOICE_SECONDS;
        st.strainEffectUntil = 0;
        st.evolved = terminator;
        st.rage = terminator ? 100 : 0;
        st.respawnAtTick = 0L;
        st.cocoonUntilTick = 0L;
        st.permanentlyDead = false;

        SRERole role = terminator ? BiohazardRoles.BIO_TERMINATOR : BiohazardRoles.BIO_INFECTED;
        int baseHp = st.strainBaseHp(totalPlayers);
        if (st.ownedCards.contains(BiohazardCardId.Z_THICK_CARAPACE)) baseHp += 80;
        if (st.ownedCards.contains(BiohazardCardId.Z_CRIMSON_AURA)) baseHp += 100;
        if (hasSynergy(player.getUUID(), BiohazardSynergy.MUTATION)) {
            st.mutationSynergyGranted = true;
            baseHp += 60;
        }
        st.maxShields = 0;
        st.maxVirtualHp = baseHp;

        gameComp.addRole(player, role, true);
        ModdedRoleAssigned.EVENT.invoker().assignModdedRole(player, role);
        player.getInventory().clearContent();
        for (ItemStack def : role.getDefaultItems()) {
            player.addItem(def.copy());
        }
        if (role instanceof org.agmas.noellesroles.game.modes.biohazard.role.BiohazardBaseRole br) {
            br.applyAppearance(player);
        }
        syncInfectedVirtualHealth(player, baseHp, true);
        BioTransformation.begin(player, st);
        syncSinglePlayer(player);
    }

    public void pickStrain(ServerPlayer player, int id) {
        PlayerState st = states.get(player.getUUID());
        if ((phase != Phase.ACTIVE && phase != Phase.CLIMAX) || st == null || st.strain != null
                || !st.faction.isInfected() || st.permanentlyDead || st.respawnAtTick > 0
                || !GameUtils.isPlayerAliveAndSurvival(player)) return;
        BioStrain selected = BioStrain.resolve(st.terminator, id, player.level().getGameTime(), st.strainDeadline);
        if (selected == null) return;
        DreamHealthComponent hp = DreamHealthComponent.KEY.get(player);
        int before = st.maxVirtualHp;
        int after = before - st.strainBaseHp(totalPlayers) + st.growth.maxHp(selected.baseHp(totalPlayers, st.evolved));
        int current = BioStrain.adjustedHp(hp.currentHealth(), before, after);
        if (current <= 0) return;
        st.strain = selected;
        st.strainDeadline = 0;
        syncInfectedVirtualHealth(player, after, false);
        hp.setHealth(current);
        syncSinglePlayer(player);
        player.displayClientMessage(Component.translatable("biohazard.strain.chosen",
                Component.translatable(selected.key() + ".name")), true);
    }

    public void beginCocoonInfection(ServerLevel level, ServerPlayer victim, @Nullable ServerPlayer attacker) {
        PlayerState st = states.get(victim.getUUID());
        if (st == null || st.cocoonUntilTick > 0L || st.faction != BioFaction.HUMAN) return;

        // 疫使抗毒血清免疫一次感染
        if (!st.antiserumConsumed && hasCard(victim.getUUID(), BiohazardCardId.H_PLAGUE_ANTISERUM)) {
            st.antiserumConsumed = true;
            DreamHealthComponent.KEY.get(victim).setHealth(BiohazardRules.CIVILIAN_HP);
            victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 35, 1, false, true, true));
            victim.displayClientMessage(Component.translatable("message.noellesroles.biohazard.antiserum_triggered")
                    .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), true);
            if (attacker != null) {
                Vec3 push = attacker.position().subtract(victim.position());
                if (push.lengthSqr() > 1e-4) {
                    push = push.normalize().scale(0.85D);
                    attacker.setDeltaMovement(push.x, 0.3D, push.z);
                    attacker.hurtMarked = true;
                }
            }
            return;
        }

        lastInfectionOrOutbreakTick = level.getGameTime();
        level.playSound(null, victim.blockPosition(), SoundEvents.ZOMBIE_INFECT, SoundSource.PLAYERS, 1.0F, 0.9F);

        if (attacker != null) {
            SREPlayerShopComponent.KEY.get(attacker).addToBalance(BiohazardRules.INFECTED_KILL_HUMAN_GOLD);
            PlayerState ast = states.get(attacker.getUUID());
            if (ast != null) {
                ast.roundInfections++;
                if (canEarnGrowth(attacker, ast)) {
                    int previousLevel = ast.growth.level();
                    ast.growth.gain(InfectedGrowth.INFECTION_XP);
                    applyLevelUp(attacker, ast, previousLevel);
                }
                if (ast.strain == BioStrain.MATRON) healInfectedHp(attacker, 35);
                if (ast.strain == BioStrain.LEECH) addDraftCharge(attacker, 20);
                if (ast.ownedCards.contains(BiohazardCardId.Z_INCUBATOR)) addDraftCharge(attacker, 35);
                if (ast.ownedCards.contains(BiohazardCardId.Z_SYMBIOSIS)) {
                    for (ServerPlayer ally : level.players()) {
                        if (ally != attacker && attacker.distanceToSqr(ally) <= 36.0D
                                && GameUtils.isPlayerAliveAndSurvival(ally) && factionOf(ally.getUUID()).isInfected()) {
                            healInfectedHp(ally, 25);
                        }
                    }
                }
                addRage(attacker, 35);
            }
            broadcastTacticalCue(level, BiohazardPayloads.BioTacticalCueS2CPayload.KIND_FEED_INFECT,
                    0, attacker.getScoreboardName(), victim.getScoreboardName());
            if (hasCard(attacker.getUUID(), BiohazardCardId.Z_CRIMSON_AURA)) {
                for (ServerPlayer ally : level.players()) {
                    if (GameUtils.isPlayerAliveAndSurvival(ally) && factionOf(ally.getUUID()).isInfected()
                            && ally.distanceToSqr(attacker) <= 6.0D * 6.0D) {
                        boostInfectedMaxAndHealHp(ally, 30, 50, 120);
                    }
                }
            }
        }
        SREGameWorldComponent gameComp = SREGameWorldComponent.KEY.get(level);
        List<BiohazardCardId.Rarity> inherited = BiohazardDraftService.corruptToInfectedGuarantees(st.ownedCards);
        int unclaimed = st.pendingOffers.size();
        cardEffects.converted(victim, st);
        st.ownedCards.clear();
        st.pendingOffers.clear();
        promoteToInfected(level, gameComp, victim, false);
        if (attacker != null && hasCard(attacker.getUUID(), BiohazardCardId.Z_LEGACY)) addRage(victim, 30);
        for (BiohazardCardId.Rarity r : inherited) {
            queueOffer(victim, r);
        }
        for (int i = 0; i < unclaimed; i++) {
            queueOffer(victim, BiohazardCardId.Rarity.COMMON);
        }
        victim.displayClientMessage(Component.translatable("message.noellesroles.biohazard.infected_converted")
                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD), true);
        syncAllPlayers(level);
    }

    public void scheduleInfectedRespawn(ServerLevel level, ServerPlayer victim, @Nullable ServerPlayer killer) {
        PlayerState st = states.get(victim.getUUID());
        if (st == null) return;
        int respawnTicks = hasCard(victim.getUUID(), BiohazardCardId.Z_SPLIT_MITOSIS)
                ? 5 * 20 : BiohazardRules.RESPAWN_TICKS;
        if (crisisDirector.isOverdriveActive(level.getGameTime())) {
            respawnTicks = Math.max(40, respawnTicks / 2);
        }
        st.respawnAtTick = level.getGameTime() + respawnTicks;
        st.strainEffectUntil = 0;
        ParticleFx.sendCustom(level, BiohazardIntroService.FX_EXECUTION_FINISHER,
                victim.position().add(0.0D, 0.85D, 0.0D), 18, 0.0F);
        level.playSound(null, victim.blockPosition(), SoundEvents.HUSK_DEATH, SoundSource.PLAYERS, 0.85F, 0.76F);
        victim.setGameMode(GameType.SPECTATOR);
        GameUtils.normalizeSpectatorFlightAbilities(victim);
        victim.displayClientMessage(Component.translatable("message.noellesroles.biohazard.respawn_wait",
                        Math.max(1, (int) Math.ceil(respawnTicks / 20.0D)))
                .withStyle(ChatFormatting.YELLOW), true);

        if (hasCard(victim.getUUID(), BiohazardCardId.Z_UNDEAD_SPORE)) {
            ParticleFx.sendCustom(level, BiohazardIntroService.FX_ACID_SPLASH, victim.position(), 25, 3.0F);
            for (ServerPlayer h : level.players()) {
                if (GameUtils.isPlayerAliveAndSurvival(h) && factionOf(h.getUUID()).isHumanAligned()
                        && h.distanceToSqr(victim) <= 4.0D * 4.0D) {
                    h.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1, false, true, true));
                }
            }
        }
        if (killer != null) {
            SREPlayerShopComponent.KEY.get(killer).addToBalance(BiohazardRules.HUMAN_GUN_KILL_GOLD);
            PlayerState kst = states.get(killer.getUUID());
            if (kst != null) kst.roundKills++;
            broadcastTacticalCue(level, BiohazardPayloads.BioTacticalCueS2CPayload.KIND_FEED_GUN_KO,
                    0, killer.getScoreboardName(), victim.getScoreboardName());
        }
        rewardKillContributors(level, victim, st, killer);
        syncAllPlayers(level);
    }

    private void handleInfectedMeleeDeath(ServerLevel level, ServerPlayer victim, @Nullable ServerPlayer killer, ResourceLocation reason) {
        PlayerState st = states.get(victim.getUUID());
        if (st == null) return;
        if (!st.meleeDeathUsed) {
            st.meleeDeathUsed = true;
            st.slowRespawn = true;
            st.respawnAtTick = level.getGameTime() + BiohazardRules.MELEE_RESPAWN_TICKS;
            st.strainEffectUntil = 0;
            victim.setGameMode(GameType.SPECTATOR);
            GameUtils.normalizeSpectatorFlightAbilities(victim);
            victim.displayClientMessage(Component.translatable("biohazard.melee.down").withStyle(ChatFormatting.RED), false);
            if (killer != null) {
                SREPlayerShopComponent.KEY.get(killer).addToBalance(BiohazardRules.HUMAN_GUN_KILL_GOLD);
                PlayerState kst = states.get(killer.getUUID());
                if (kst != null) kst.roundKills++;
                broadcastTacticalCue(level, BiohazardPayloads.BioTacticalCueS2CPayload.KIND_FEED_EXEC,
                        1, killer.getScoreboardName(), victim.getScoreboardName());
            }
            rewardKillContributors(level, victim, st, killer);
            syncAllPlayers(level);
            return;
        }
        st.permanentlyDead = true;
        st.respawnAtTick = 0L;
        ParticleFx.sendCustom(level, BiohazardIntroService.FX_EXECUTION_FINISHER,
                victim.position().add(0.0D, 0.90D, 0.0D), 30, 1.0F);
        level.playSound(null, victim.blockPosition(), SoundEvents.WITHER_BREAK_BLOCK, SoundSource.PLAYERS, 0.78F, 1.18F);
        level.playSound(null, victim.blockPosition(), TMMSounds.ITEM_KNIFE_STAB, SoundSource.PLAYERS, 1.15F, 0.82F);
        level.playSound(null, victim.blockPosition(), SoundEvents.WARDEN_DEATH, SoundSource.PLAYERS, 0.62F, 1.28F);
        GameUtils.forceKillPlayer(victim, true, killer, reason);
        if (killer != null) {
            SREPlayerShopComponent.KEY.get(killer).addToBalance(BiohazardRules.HUMAN_MELEE_KILL_GOLD);
            if (hasCard(killer.getUUID(), BiohazardCardId.H_MOMENTUM)) {
                killer.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60, 2, false, false, true));
            }
            PlayerState kst = states.get(killer.getUUID());
            if (kst != null) {
                kst.roundKills++;
                kst.permExecutions++;
            }
            if (hasCard(killer.getUUID(), BiohazardCardId.H_BLADE_MASTER)) {
                grantTemporaryShield(killer, 2, 10 * 20);
            }
            broadcastTacticalCue(level, BiohazardPayloads.BioTacticalCueS2CPayload.KIND_FEED_EXEC,
                    0, killer.getScoreboardName(), victim.getScoreboardName());
        }
        rewardKillContributors(level, victim, st, killer);
        syncAllPlayers(level);
    }

    private void rewardKillContributors(ServerLevel level, ServerPlayer victim, PlayerState vst, @Nullable ServerPlayer killer) {
        long now = level.getGameTime();
        if (killer != null && (vst.terminator || vst.roundInfections >= 3)) {
            SREPlayerShopComponent.KEY.get(killer).addToBalance(BiohazardRules.SHUTDOWN_BOUNTY_GOLD);
            killer.displayClientMessage(Component.translatable("message.noellesroles.biohazard.shutdown_bounty",
                    BiohazardRules.SHUTDOWN_BOUNTY_GOLD).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), true);
        }
        for (var entry : vst.damageByAttacker.entrySet()) {
            UUID aid = entry.getKey();
            if (killer != null && aid.equals(killer.getUUID())) continue;
            if (entry.getValue() < 30) continue;
            if (now - vst.damageTickByAttacker.getOrDefault(aid, 0L) > 200L) continue;
            ServerPlayer ally = level.getServer().getPlayerList().getPlayer(aid);
            if (ally == null || !GameUtils.isPlayerAliveAndSurvival(ally) || !factionOf(aid).isHumanAligned()) continue;
            int extra = hasCard(aid, BiohazardCardId.H_BUDDY) ? 10 : 0;
            SREPlayerShopComponent.KEY.get(ally).addToBalance(BiohazardRules.ASSIST_REWARD_GOLD + extra);
            addDraftCharge(ally, BiohazardRules.ASSIST_REWARD_CHARGE);
        }
        vst.damageByAttacker.clear();
        vst.damageTickByAttacker.clear();
        vst.recentShooterTick.clear();
    }

    public void killHunterPermanently(ServerLevel level, ServerPlayer victim, @Nullable ServerPlayer killer, ResourceLocation reason) {
        PlayerState st = states.get(victim.getUUID());
        if (st != null) {
            st.permanentlyDead = true;
            st.respawnAtTick = 0L;
        }
        GameUtils.forceKillPlayer(victim, true, killer, reason);
        if (killer != null) {
            SREPlayerShopComponent.KEY.get(killer).addToBalance(BiohazardRules.INFECTED_KILL_HUNTER_GOLD);
            PlayerState kst = states.get(killer.getUUID());
            if (kst != null) kst.roundKills++;
            broadcastTacticalCue(level, BiohazardPayloads.BioTacticalCueS2CPayload.KIND_FEED_INFECT,
                    1, killer.getScoreboardName(), victim.getScoreboardName());
        }
        syncAllPlayers(level);
    }

    private void respawnInfected(ServerLevel level, ServerPlayer player, PlayerState st) {
        Vec3 spawn = resolveTacticalInfectedSpawn(level);
        GameUtils.revivePlayer(player, spawn.x, spawn.y, spawn.z);
        st.clawHits = 0;
        st.nextClawTick = 0;
        st.clawTiming = new ClawTiming();
        st.cards.respawn(level.getGameTime(), st.ownedCards.contains(BiohazardCardId.Z_UNBOUND));
        st.breakthroughUntil = 0;
        BioTransformation.grantSpeed(player);
        syncInfectedVirtualHealth(player, st.maxVirtualHp, true);
        st.spawnProtectUntilTick = level.getGameTime() + BiohazardRules.INFECTED_SPAWN_PROTECT_TICKS;
        if (st.slowRespawn && st.ownedCards.contains(BiohazardCardId.Z_IMMORTAL_COCOON)) {
            st.spawnProtectUntilTick += 60;
            player.displayClientMessage(Component.translatable("message.noellesroles.biohazard.immortal_cocoon_saved"), true);
        }
        st.slowRespawn = false;
        if (st.ownedCards.contains(BiohazardCardId.Z_REENTRY)) st.spawnProtectUntilTick += 20L;
        if (hasCard(player.getUUID(), BiohazardCardId.Z_SPLIT_MITOSIS)) {
            boostInfectedMaxAndHealHp(player, 40, 60, 120);
            addRage(player, 35);
        }
        int sprintTicks = hasCard(player.getUUID(), BiohazardCardId.Z_PHANTOM_STALK)
                ? 5 * 20 : BiohazardRules.GHOST_SPRINT_TICKS;
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, sprintTicks, 1, false, true, true));
        int stealthTicks = sprintTicks + (st.strain == BioStrain.SHADE ? 20 : 0);
        player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, stealthTicks, 0, false, false, true));
        level.playSound(null, player.blockPosition(), SoundEvents.ZOMBIE_AMBIENT, SoundSource.PLAYERS, 0.9F, 0.85F);
    }

    private Vec3 resolveTacticalInfectedSpawn(ServerLevel level) {
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        List<Vec3> rooms = new ArrayList<>(areas.getRoomPositions().values());
        if (rooms.isEmpty()) {
            return resolveFirstRoomSpawn(level);
        }
        List<Vec3> humanPositions = new ArrayList<>();
        for (ServerPlayer p : level.players()) {
            if (GameUtils.isPlayerAliveAndSurvival(p) && factionOf(p.getUUID()).isHumanAligned()) {
                humanPositions.add(p.position());
            }
        }
        if (humanPositions.isEmpty()) {
            return rooms.get(level.random.nextInt(rooms.size())).add(0.0D, 0.5D, 0.0D);
        }
        List<Vec3> safeRooms = new ArrayList<>();
        Vec3 farthest = rooms.getFirst();
        double farthestMinDistSq = -1.0D;
        for (Vec3 room : rooms) {
            double minDistSq = Double.MAX_VALUE;
            for (Vec3 hp : humanPositions) {
                double dSq = room.distanceToSqr(hp);
                if (dSq < minDistSq) minDistSq = dSq;
            }
            if (minDistSq >= 196.0D) {
                safeRooms.add(room);
            }
            if (minDistSq > farthestMinDistSq) {
                farthestMinDistSq = minDistSq;
                farthest = room;
            }
        }
        Vec3 chosen = safeRooms.isEmpty()
                ? farthest
                : safeRooms.get(level.random.nextInt(safeRooms.size()));
        return chosen.add(0.0D, 0.5D, 0.0D);
    }

    private static Vec3 resolveFirstRoomSpawn(ServerLevel level) {
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        if (!areas.getRoomPositions().isEmpty()) {
            Vec3 first = areas.getRoomPositions().values().iterator().next();
            if (first != null) return first.add(0.0D, 0.5D, 0.0D);
        }
        return areas.getSpawnPos().pos;
    }

    private final Map<UUID, BioTemporaryShields> temporaryShields = new HashMap<>();

    /** 每个服务端对局 tick 调用一次；组件只移除到期层，不会同步生化虚拟血量。 */
    private void tickTemporaryShields(ServerLevel level) {
        if (temporaryShields.isEmpty()) return;
        for (ServerPlayer player : level.players()) {
            if (!temporaryShields.containsKey(player.getUUID())) continue;
            PlayerState st = states.get(player.getUUID());
            if (st == null || !st.faction.isHumanAligned() || st.permanentlyDead) {
                temporaryShields.remove(player.getUUID());
            } else if (GameUtils.isPlayerAliveAndSurvival(player)) {
                reconcileTemporaryShields(player, SREArmorPlayerComponent.KEY.get(player));
            }
        }
    }

    private int humanBaseHp(ServerPlayer player) {
        return BiohazardRules.humanBaseHp(factionOf(player.getUUID()), DreamHealthComponent.maxHealth());
    }

    private void syncHumanMax(ServerPlayer player, DreamHealthComponent hp, int layers) {
        int max = humanBaseHp(player) + layers * BiohazardRules.VIRTUAL_HP_PER_SHIELD;
        hp.setBonusMaxHealth(max - DreamHealthComponent.maxHealth());
        PlayerState state = states.get(player.getUUID());
        if (state != null) state.maxVirtualHp = max;
    }

    private void reconcileTemporaryShields(ServerPlayer player, SREArmorPlayerComponent armor) {
        BioTemporaryShields shields = temporaryShields.get(player.getUUID());
        if (shields == null) return;
        // 授盾或受伤可能早于同 tick 的组件清理，使用与组件一致的计时基准和到期边界。
        long now = GameUtils.getTicksFromGameStart(player.level());
        if (!armor.timedArmor.isEmpty() && armor.timedArmor.firstKey() <= now) {
            armor.timedArmor.headMap(now, true).clear();
            armor.bartenderVisibleTimedArmor.headMap(now, true).clear();
        }
        DreamHealthComponent hp = DreamHealthComponent.KEY.get(player);
        int current = hp.currentHealth();
        int permanentMax = humanBaseHp(player) + armor.getNormalArmor() * BiohazardRules.VIRTUAL_HP_PER_SHIELD;
        int expiredHp = shields.reconcile(armor.timedArmor, current, permanentMax);
        if (shields.isEmpty()) temporaryShields.remove(player.getUUID());
        if (expiredHp > 0) {
            armor.sync();
            syncHumanMax(player, hp, armor.getAllArmorCount());
            hp.setHealth(Math.max(current > 0 ? 1 : 0, current - expiredHp));
        }
    }

    /** 人类及英雄的临时盾，按到期时间叠加，不占商店额度或提升修复上限。 */
    public boolean grantTemporaryShield(ServerPlayer player, int layers, int ticks) {
        if (player == null || layers <= 0 || ticks <= 0 || phase == Phase.ENDED || resultFrozen) return false;
        PlayerState st = states.get(player.getUUID());
        if (st == null || !st.faction.isHumanAligned() || st.permanentlyDead || st.cocoonUntilTick > 0
                || st.respawnAtTick > 0 || !GameUtils.isPlayerAliveAndSurvival(player)) return false;
        SREArmorPlayerComponent armor = SREArmorPlayerComponent.KEY.get(player);
        reconcileTemporaryShields(player, armor);
        DreamHealthComponent hp = DreamHealthComponent.KEY.get(player);
        int current = hp.currentHealth();
        if (current <= 0 || layers > (Integer.MAX_VALUE - hp.effectiveMaxHealth()) / BiohazardRules.VIRTUAL_HP_PER_SHIELD) return false;
        long expiry = GameUtils.getTicksFromGameStart(player.level()) + ticks;
        armor.addTimedArmor(layers, ticks);
        temporaryShields.computeIfAbsent(player.getUUID(), id -> new BioTemporaryShields()).add(expiry, layers);
        syncHumanMax(player, hp, armor.getAllArmorCount());
        hp.setHealth(current + layers * BiohazardRules.VIRTUAL_HP_PER_SHIELD);
        return true;
    }

    private void addPermanentShields(ServerPlayer player, SREArmorPlayerComponent armor, int layers, boolean refill) {
        reconcileTemporaryShields(player, armor);
        DreamHealthComponent hp = DreamHealthComponent.KEY.get(player);
        int current = hp.currentHealth();
        armor.setArmor(armor.getNormalArmor() + layers, false);
        syncHumanMax(player, hp, armor.getAllArmorCount());
        hp.setHealth(refill ? hp.effectiveMaxHealth() : current + layers * BiohazardRules.VIRTUAL_HP_PER_SHIELD);
    }

    public boolean grantHumanShield(ServerPlayer player, int layers) {
        PlayerState st = states.get(player.getUUID());
        if (st == null || !st.faction.isHumanAligned()) return false;
        SREArmorPlayerComponent armor = SREArmorPlayerComponent.KEY.get(player);
        int cur = armor.getNormalArmor();
        int cap = hasSynergy(player.getUUID(), BiohazardSynergy.FORTRESS)
                ? BiohazardRules.HUMAN_FORTRESS_STORE_SHIELDS
                : BiohazardRules.HUMAN_MAX_STORE_SHIELDS;
        if (st.faction == BioFaction.HUMAN) layers = Math.min(layers, cap - cur);
        if (layers <= 0) return false;
        st.maxShields = Math.max(st.maxShields, cur + layers);
        addPermanentShields(player, armor, layers, true);
        return true;
    }

    public boolean canBuyHumanShield(ServerPlayer player) {
        PlayerState st = states.get(player.getUUID());
        int cap = hasSynergy(player.getUUID(), BiohazardSynergy.FORTRESS)
                ? BiohazardRules.HUMAN_FORTRESS_STORE_SHIELDS
                : BiohazardRules.HUMAN_MAX_STORE_SHIELDS;
        return st != null && st.faction == BioFaction.HUMAN
                && SREArmorPlayerComponent.KEY.get(player).getNormalArmor() < cap;
    }

    public boolean canRestoreHeroShields(ServerPlayer player) {
        PlayerState st = states.get(player.getUUID());
        return st != null && st.faction == BioFaction.GHOST_HUNTER
                && SREArmorPlayerComponent.KEY.get(player).getNormalArmor() < st.maxShields;
    }

    public boolean restoreHeroShields(ServerPlayer player, int layers) {
        PlayerState st = states.get(player.getUUID());
        if (st == null || st.faction != BioFaction.GHOST_HUNTER) return false;
        SREArmorPlayerComponent armor = SREArmorPlayerComponent.KEY.get(player);
        int added = Math.min(layers, st.maxShields - armor.getNormalArmor());
        if (added <= 0) return false;
        addPermanentShields(player, armor, added, false);
        return true;
    }

    public void syncInfectedVirtualHealth(ServerPlayer player, int maxHp, boolean refill) {
        temporaryShields.remove(player.getUUID());
        PlayerState st = states.get(player.getUUID());
        int clampedMax = Math.max(BiohazardRules.BASE_VIRTUAL_HP, maxHp);
        if (st != null) {
            st.maxShields = 0;
            st.maxVirtualHp = clampedMax;
        }
        SREArmorPlayerComponent armor = SREArmorPlayerComponent.KEY.get(player);
        if (armor.getAllArmorCount() > 0) {
            armor.clear();
        }
        DreamHealthComponent hp = DreamHealthComponent.KEY.get(player);
        hp.setBonusMaxHealth(clampedMax - BiohazardRules.BASE_VIRTUAL_HP);
        if (refill) {
            hp.setHealth(hp.effectiveMaxHealth());
        } else if (hp.currentHealth() > hp.effectiveMaxHealth()) {
            hp.setHealth(hp.effectiveMaxHealth());
        } else {
            hp.sync();
        }
    }

    private static boolean canEarnGrowth(ServerPlayer player, PlayerState st) {
        return st != null && st.faction.isInfected() && !st.permanentlyDead && st.respawnAtTick == 0
                && st.cocoonUntilTick == 0 && GameUtils.isPlayerAliveAndSurvival(player);
    }

    private void applyLevelUp(ServerPlayer player, PlayerState st, int previousLevel) {
        if (st.growth.level() == previousLevel) return;
        int base = st.strain == null ? BioStrain.unscaledHp(totalPlayers, st.terminator, st.evolved)
                : st.strain.baseHp(totalPlayers, st.evolved);
        int extra = st.growth.maxHp(base) - InfectedGrowth.maxHpAtLevel(base, previousLevel);
        syncInfectedVirtualHealth(player, st.maxVirtualHp + extra, false);
        healInfectedHp(player, extra);
        player.displayClientMessage(Component.translatable("biohazard.growth.up", st.growth.level(), extra,
                st.growth.regeneration()).withStyle(ChatFormatting.GREEN), true);
        player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.65F, 1.15F);
        syncSinglePlayer(player);
    }

    public void healInfectedHp(ServerPlayer player, int amount) {
        PlayerState st = states.get(player.getUUID());
        if (st == null || !st.faction.isInfected() || amount <= 0) return;
        SREArmorPlayerComponent armor = SREArmorPlayerComponent.KEY.get(player);
        if (armor.getAllArmorCount() > 0) {
            armor.clear();
        }
        DreamHealthComponent hp = DreamHealthComponent.KEY.get(player);
        int targetMax = Math.max(BiohazardRules.BASE_VIRTUAL_HP, st.maxVirtualHp);
        if (hp.effectiveMaxHealth() != targetMax) {
            hp.setBonusMaxHealth(targetMax - BiohazardRules.BASE_VIRTUAL_HP);
        }
        if (!hp.restore(amount)) {
            hp.sync();
        }
    }

    public boolean buyCarapace(ServerPlayer player) {
        PlayerState st = states.get(player.getUUID());
        if (!canEarnGrowth(player, st)) return false;
        DreamHealthComponent hp = DreamHealthComponent.KEY.get(player);
        int before = hp.currentHealth();
        if (before <= 0) return false;
        boostInfectedMaxAndHealHp(player, 40, 0, 120);
        hp.setHealth(BiohazardRules.carapaceHealth(before, hp.effectiveMaxHealth()));
        return true;
    }

    public void boostInfectedMaxAndHealHp(ServerPlayer player, int bonusMaxHp, int healAmount, int maxExtraOverBase) {
        PlayerState st = states.get(player.getUUID());
        if (st == null || !st.faction.isInfected()) return;
        int baseRoleHp = st.strainBaseHp(totalPlayers);
        if (hasCard(player.getUUID(), BiohazardCardId.Z_THICK_CARAPACE)) baseRoleHp += 80;
        if (hasCard(player.getUUID(), BiohazardCardId.Z_CRIMSON_AURA)) baseRoleHp += 100;
        if (st.mutationSynergyGranted) baseRoleHp += 60;
        int cap = baseRoleHp + Math.max(0, maxExtraOverBase);
        int nextMax = Math.max(st.maxVirtualHp, Math.min(cap, Math.max(st.maxVirtualHp, baseRoleHp) + Math.max(0, bonusMaxHp)));
        syncInfectedVirtualHealth(player, nextMax, false);
        healInfectedHp(player, healAmount);
    }

    public void restoreInfectedShields(ServerPlayer player, int layers) {
        if (layers <= 0) return;
        healInfectedHp(player, layers * BiohazardRules.VIRTUAL_HP_PER_SHIELD);
    }

    public void grantCarapaceShields(ServerPlayer player, int layers, int durationTicks) {
        PlayerState st = states.get(player.getUUID());
        if (st == null) return;
        if (st.faction.isInfected()) {
            boostInfectedMaxAndHealHp(player, layers * 10, layers * BiohazardRules.VIRTUAL_HP_PER_SHIELD, 120);
            return;
        }
        grantTemporaryShield(player, layers, durationTicks);
    }

    public void addRage(ServerPlayer player, int amount) {
        PlayerState st = states.get(player.getUUID());
        if (st == null || !st.faction.isInfected() || st.terminator || st.evolved) return;
        st.rage = Math.min(100, st.rage + Math.max(0, amount));
        if (st.rage >= 50 && !st.midEvolved) {
            st.midEvolved = true;
            syncInfectedVirtualHealth(player, st.maxVirtualHp + 40, false);
            healInfectedHp(player, 40);
            player.displayClientMessage(Component.translatable("message.noellesroles.biohazard.rage_stage_two")
                    .withStyle(ChatFormatting.RED, ChatFormatting.BOLD), true);
            player.playNotifySound(SoundEvents.ZOMBIE_INFECT, SoundSource.PLAYERS, 0.9F, 0.8F);
        }
        if (st.rage >= 100) {
            st.evolved = true;
            int bruteHp = st.strainBaseHp(totalPlayers);
            if (hasCard(player.getUUID(), BiohazardCardId.Z_THICK_CARAPACE)) bruteHp += 80;
            if (hasCard(player.getUUID(), BiohazardCardId.Z_CRIMSON_AURA)) bruteHp += 100;
            if (st.mutationSynergyGranted) bruteHp += 60;
            syncInfectedVirtualHealth(player, Math.max(st.maxVirtualHp, bruteHp), false);
            MorphApi.morphToTexture(player, BioInfectedRole.BRUTE_TEXTURE, false);
            healInfectedHp(player, 80);
            player.displayClientMessage(Component.translatable("message.noellesroles.biohazard.evolved_brute")
                    .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD), false);
            player.playNotifySound(SoundEvents.WARDEN_ROAR, SoundSource.PLAYERS, 1.0F, 1.1F);
            broadcastTacticalCue(player.serverLevel(), BiohazardPayloads.BioTacticalCueS2CPayload.KIND_FEED_EVOLVE,
                    0, player.getScoreboardName(), "");
        }
    }

    public void addDraftCharge(ServerPlayer player, int amount) {
        PlayerState st = states.get(player.getUUID());
        if (st == null || st.ownedCards.size() + st.pendingOffers.size() >= st.draftSlots) return;
        st.draftCharge += Math.max(0, amount);
        if (st.draftCharge >= 100) {
            st.draftCharge -= 100;
            queueOffer(player, BiohazardCardId.Rarity.COMMON);
        }
    }

    public boolean canBuyShopDraft(UUID uuid) {
        PlayerState st = states.get(uuid);
        return st != null && st.shopDraftCount < 2
                && st.ownedCards.size() + st.pendingOffers.size() < st.draftSlots;
    }

    public boolean buyShopDraft(ServerPlayer player) {
        PlayerState st = states.get(player.getUUID());
        if (st == null || !canBuyShopDraft(player.getUUID())) return false;
        st.shopDraftCount++;
        queueGuaranteedOffer(player, BiohazardCardId.Rarity.RARE);
        return true;
    }

    public void queueOffer(ServerPlayer player, BiohazardCardId.Rarity min) {
        PlayerState st = states.get(player.getUUID());
        if (st == null || st.ownedCards.size() + st.pendingOffers.size() >= st.draftSlots) return;
        List<BiohazardCardId> offer = BiohazardDraftService.drawOffer(
                st.faction, st.ownedCards, min, new Random(player.getRandom().nextLong()));
        st.pendingOffers.addLast(offer);
        sendTopOffer(player, st);
    }

    public void queueGuaranteedOffer(ServerPlayer player, BiohazardCardId.Rarity min) {
        queueOffer(player, min);
    }

    private void sendTopOffer(ServerPlayer player, PlayerState st) {
        List<BiohazardCardId> top = st.pendingOffers.peekFirst();
        // 队列中的后续选项可能包含刚拿到的卡，展示前重抽，避免吞掉选卡机会。
        if (top != null && !Collections.disjoint(st.ownedCards, top)) {
            var rarity = top.stream().map(c -> c.rarity).max(java.util.Comparator.naturalOrder()).orElse(BiohazardCardId.Rarity.COMMON);
            top = BiohazardDraftService.drawOffer(st.faction, st.ownedCards, rarity, new Random(player.getRandom().nextLong()));
            st.pendingOffers.removeFirst();
            st.pendingOffers.addFirst(top);
        }
        if (top != null && top.size() == 3) {
            ServerPlayNetworking.send(player, new BiohazardPayloads.BioDraftOfferS2CPayload(
                    (byte) top.get(0).ordinal(),
                    (byte) top.get(1).ordinal(),
                    (byte) top.get(2).ordinal(),
                    !st.freeRerollUsed || st.cards.rerolls > 0));
        }
    }

    public void pickDraft(ServerPlayer player, int slotIndex) {
        PlayerState st = states.get(player.getUUID());
        if (st == null || st.pendingOffers.isEmpty()) return;
        if (slotIndex == BiohazardPayloads.BioDraftPickC2SPayload.SLOT_REROLL) {
            if (st.cards.rerolls > 0) {
                st.cards.rerolls--;
            } else if (!st.freeRerollUsed) {
                st.freeRerollUsed = true;
            } else {
                SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
                if (shop.balance < BiohazardRules.DRAFT_REROLL_GOLD) {
                    player.displayClientMessage(Component.translatable("message.noellesroles.biohazard.reroll_no_gold",
                            BiohazardRules.DRAFT_REROLL_GOLD).withStyle(ChatFormatting.RED), true);
                    return;
                }
                shop.addToBalance(-BiohazardRules.DRAFT_REROLL_GOLD);
            }
            List<BiohazardCardId> oldOffer = st.pendingOffers.pollFirst();
            List<BiohazardCardId> rerolled = BiohazardDraftService.drawOfferExcluding(
                    st.faction, st.ownedCards, oldOffer, BiohazardCardId.Rarity.COMMON, new Random(player.getRandom().nextLong()));
            st.pendingOffers.addFirst(rerolled);
            player.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.8F, 1.25F);
            sendTopOffer(player, st);
            syncSinglePlayer(player);
            return;
        }
        if (slotIndex < 0 || slotIndex >= 3) return;
        List<BiohazardCardId> offer = st.pendingOffers.pollFirst();
        BiohazardCardId chosen = offer.get(slotIndex);
        if (!st.ownedCards.contains(chosen)) {
            st.ownedCards.add(chosen);
            applyCardOnAcquire(player, st, chosen);
        }
        sendTopOffer(player, st);
        syncSinglePlayer(player);
    }

    private void applyCardOnAcquire(ServerPlayer player, PlayerState st, BiohazardCardId card) {
        switch (card) {
            case H_WILDCARD -> st.cards.rerolls += 2;
            case H_RESERVE -> player.getInventory().placeItemBackInInventory(new ItemStack(BiohazardItems.BIO_SHOCK_GRENADE, 2));
            case H_ENGINEER_PROTOCOL -> {
                player.addItem(ModItems.REINFORCEMENT.getDefaultInstance());
                player.addItem(ModItems.ALARM_TRAP.getDefaultInstance());
            }
            case H_BARTENDER_MIXOLOGY -> grantHumanShield(player, 2);
            case H_RPG_ORDNANCE -> {
                if (player.getInventory().countItem(ModItems.RPG) == 0) {
                    player.getInventory().placeItemBackInInventory(ModItems.RPG.getDefaultInstance());
                }
                player.getInventory().placeItemBackInInventory(new ItemStack(Vehicles.AMMO, 4));
                st.lastRpgResupplyTick = player.level().getGameTime();
            }
            case H_VEHICLE_LICENSE -> player.getInventory().placeItemBackInInventory(BiohazardVehicles.Preset.JEEP.card());
            case H_TACTICAL_AIRLIFT -> {
                player.getInventory().placeItemBackInInventory(BiohazardVehicles.Preset.HELICOPTER.card());
                player.getInventory().placeItemBackInInventory(new ItemStack(Vehicles.AMMO, 2));
            }
            case H_HEAVY_ARMOR_DROP -> {
                BiohazardVehicles.Preset preset = BiohazardVehicles.AUTO_DEPLOY_CYCLE[
                        player.getRandom().nextInt(BiohazardVehicles.AUTO_DEPLOY_CYCLE.length)];
                player.getInventory().placeItemBackInInventory(preset.card());
            }
            case Z_THICK_CARAPACE -> {
                syncInfectedVirtualHealth(player, st.maxVirtualHp + 80, false);
                healInfectedHp(player, 80);
            }
            case Z_CRIMSON_AURA -> {
                syncInfectedVirtualHealth(player, st.maxVirtualHp + 100, false);
                healInfectedHp(player, 100);
            }
            default -> {}
        }
        if (!st.mutationSynergyGranted && st.faction.isInfected()
                && hasSynergy(player.getUUID(), BiohazardSynergy.MUTATION)) {
            st.mutationSynergyGranted = true;
            syncInfectedVirtualHealth(player, st.maxVirtualHp + 60, false);
            healInfectedHp(player, 60);
        }
        player.displayClientMessage(Component.translatable("message.noellesroles.biohazard.card_equipped",
                Component.translatable(card.nameKey())).withStyle(ChatFormatting.GOLD), true);
        player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.9F, 1.3F);
    }

    public int primaryClawEffects(ServerPlayer attacker, ServerPlayer target, boolean combo, boolean sweep) {
        return cardEffects.claw(attacker, target, combo, sweep);
    }

    public void applyToxicHazardDamage(ServerPlayer human) {
        applyVirtualDamage(human, null, 20, GameConstants.DeathReasons.POISON, false, false);
    }

    public void applyVirtualDamage(
            ServerPlayer victim,
            @Nullable ServerPlayer attacker,
            int damage,
            ResourceLocation reason,
            boolean isMelee,
            boolean isHeadshot) {
        PlayerState vst = states.get(victim.getUUID());
        if (vst == null || vst.permanentlyDead || vst.respawnAtTick > 0 || vst.cocoonUntilTick > 0L
                || (attacker != null && isTransforming(attacker.getUUID()))) return;

        // 生化武器和技能同样由乘员所在载具优先承担伤害，命中后再进入玩家护盾与血量结算。
        if (org.agmas.noellesroles.vehicle.VehicleCombat.interceptRiderDamage(victim, attacker, damage)) return;
        long now = victim.level().getGameTime();
        if (attacker != null) {
            PlayerState attackerState = states.get(attacker.getUUID());
            if (attackerState != null) {
                attackerState.spawnProtectUntilTick = 0L;
            }
        }
        if (attacker != null && vst.faction.isInfected() && damage > 0) {
            damage += cardEffects.hitInfected(attacker, victim, vst, reason, isHeadshot, now);
            if (isCommandoHero(attacker.getUUID())) {
                damage = Math.round(damage * BiohazardRules.COMMANDO_ALL_DAMAGE_SCALE);
            }
            if (attacker.getRootVehicle() instanceof VehicleEntity
                    && hasCard(attacker.getUUID(), BiohazardCardId.H_TACTICAL_AIRLIFT)) {
                damage = Math.round(damage * 1.15F);
            }
        }
        if (vst.strain == BioStrain.WARDEN && isMelee) damage = Math.round(damage * 0.90F);
        if (vst.strain == BioStrain.HUSK && isHeadshot) damage = Math.round(damage * 0.88F);
        if (vst.strain == BioStrain.BASTION && !isMelee && now < vst.strainEffectUntil) {
            damage = Math.round(damage * 0.70F);
        }
        if (vst.faction.isInfected() && damage > 0) vst.growth.onCombat();
        if (vst.faction.isInfected() && now < vst.spawnProtectUntilTick) {
            damage = Math.max(1, Math.round(damage * 0.50F));
        }
        if (vst.faction.isInfected() && !isMelee) {
            var tier = BiohazardRules.tierForPlayers(totalPlayers);
            if (isHeadshot && vst.ownedCards.contains(BiohazardCardId.Z_CHITIN)) damage = Math.round(damage * 0.85F);
            if (attacker != null) {
                vst.recentShooterTick.put(attacker.getUUID(), now);
            }
            vst.recentShooterTick.entrySet().removeIf(e -> now - e.getValue() > BiohazardRules.CROWD_ARMOR_WINDOW_TICKS);
            if (vst.recentShooterTick.size() >= tier.armorShooters
                    && now >= vst.crowdArmorUntilTick) {
                vst.crowdArmorUntilTick = now + BiohazardRules.CROWD_ARMOR_DURATION_TICKS;
                victim.displayClientMessage(Component.translatable("message.noellesroles.biohazard.crowd_armor_triggered", tier.armorReductionPct)
                        .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD), true);
                victim.playNotifySound(SoundEvents.IRON_GOLEM_HURT, SoundSource.PLAYERS, 0.9F, 0.75F);
            }
            if (now < vst.crowdArmorUntilTick) {
                damage = Math.max(1, Math.round(damage * (100 - tier.armorReductionPct) / 100.0F));
            }
        }
        if (vst.faction.isInfected() && !isMelee && vst.ownedCards.contains(BiohazardCardId.Z_DEFIANCE)) {
            damage = vst.cards.surviveRanged(DreamHealthComponent.KEY.get(victim).currentHealth(), damage, now);
        }
        if (attacker != null && vst.faction.isInfected() && damage > 0) {
            vst.damageByAttacker.merge(attacker.getUUID(), damage, Integer::sum);
            vst.damageTickByAttacker.put(attacker.getUUID(), now);
        }

        DreamHealthComponent hpComp = DreamHealthComponent.KEY.get(victim);
        SREArmorPlayerComponent armorComp = SREArmorPlayerComponent.KEY.get(victim);
        boolean victimInfected = vst.faction.isInfected();
        if (!victimInfected) reconcileTemporaryShields(victim, armorComp);
        int shieldsBefore = victimInfected ? 0 : armorComp.getAllArmorCount();
        int currentHp = hpComp.currentHealth();
        if (!victimInfected && isMelee && shieldsBefore == 0 && damage > 1
                && vst.ownedCards.contains(BiohazardCardId.H_PADDING) && vst.cards.trigger(BiohazardCardId.H_PADDING, now, 8)) {
            damage = Math.max(1, damage - 8);
        }

        BiohazardRules.DamageResolution res;
        if (victimInfected) {
            if (armorComp.getAllArmorCount() > 0) {
                armorComp.clear();
            }
            int newHp = Math.max(0, currentHp - Math.max(0, damage));
            res = new BiohazardRules.DamageResolution(newHp, 0, 0, newHp <= 0);
        } else {
            BioTemporaryShields shields = temporaryShields.get(victim.getUUID());
            int baseHp = humanBaseHp(victim);
            if (shields == null) {
                res = BiohazardRules.resolveVirtualDamage(currentHp, baseHp, shieldsBefore, damage);
            } else {
                res = shields.damage(currentHp, baseHp, shieldsBefore, damage);
                if (shields.isEmpty()) temporaryShields.remove(victim.getUUID());
            }
        }

        // 处决共鸣 (2+)：人类近战命中后若残血 <= 35 直接斩杀处决
        if (!res.died() && isMelee && attacker != null && victimInfected
                && hasSynergy(attacker.getUUID(), BiohazardSynergy.EXECUTION)
                && res.newHp() <= 35) {
            res = new BiohazardRules.DamageResolution(0, 0, 0, true);
        }

        vst.lastHurtTick = now;
        if (victimInfected) {
            int expectedBonus = Math.max(0, vst.maxVirtualHp - BiohazardRules.BASE_VIRTUAL_HP);
            if (hpComp.bonusMaxHealth != expectedBonus) {
                hpComp.setBonusMaxHealth(expectedBonus);
            }
            hpComp.setHealth(res.newHp());
        } else {
            syncHumanMax(victim, hpComp, res.shieldsAfter());
            hpComp.setHealth(res.newHp());
            if (res.shieldsBroken() > 0) {
                armorComp.triggerAndRemoveArmor(res.shieldsBroken());
            }
        }

        if (victimInfected && damage > 0 && !res.died() && now - vst.lastMonsterHurtSfxTick >= 3L) {
            vst.lastMonsterHurtSfxTick = now;
            if (vst.terminator || vst.evolved) {
                victim.serverLevel().playSound(null, victim.blockPosition(),
                        SoundEvents.WARDEN_HURT, SoundSource.PLAYERS, 0.72F, 1.15F);
                victim.serverLevel().playSound(null, victim.blockPosition(),
                        SoundEvents.ZOMBIE_HURT, SoundSource.PLAYERS, 0.50F, 0.68F);
            } else {
                float pitch = 0.78F + victim.getRandom().nextFloat() * 0.14F;
                victim.serverLevel().playSound(null, victim.blockPosition(),
                        SoundEvents.HUSK_HURT, SoundSource.PLAYERS, 0.85F, pitch);
                victim.serverLevel().playSound(null, victim.blockPosition(),
                        SoundEvents.SLIME_ATTACK, SoundSource.PLAYERS, 0.38F, 0.88F);
            }
        }

        byte flags = 0;
        if (isMelee) flags |= victimInfected ? BiohazardPayloads.BioHitFeedbackS2CPayload.FLAG_MELEE
                : BiohazardPayloads.BioHitFeedbackS2CPayload.FLAG_CLAW;
        if (isHeadshot) flags |= BiohazardPayloads.BioHitFeedbackS2CPayload.FLAG_HEADSHOT;
        if (!victimInfected && res.shieldsBroken() > 0) flags |= BiohazardPayloads.BioHitFeedbackS2CPayload.FLAG_SHIELD_BREAK;
        if (res.died()) {
            flags |= BiohazardPayloads.BioHitFeedbackS2CPayload.FLAG_KILL;
            if (isMelee && victimInfected && vst.meleeDeathUsed) flags |= BiohazardPayloads.BioHitFeedbackS2CPayload.FLAG_PERM_KILL;
        }

        if (attacker != null) {
            ServerPlayNetworking.send(attacker, new BiohazardPayloads.BioHitFeedbackS2CPayload(
                    victim.getId(),
                    (float) victim.getX(),
                    (float) (victim.getY() + victim.getBbHeight() + 0.35D),
                    (float) victim.getZ(),
                    Math.max(0, currentHp - res.newHp()),
                    res.newHp(),
                    hpComp.effectiveMaxHealth(),
                    res.shieldsAfter(),
                    flags));
            PlayerState ast = states.get(attacker.getUUID());
            if (isMelee) {
                if (ast != null && (victimInfected || ast.lastClawChargeTick != now)) {
                    addDraftCharge(attacker, 45);
                    if (!victimInfected) ast.lastClawChargeTick = now;
                }
            } else if (ast != null) {
                if (ast.rangedChargeTick != now) {
                    ast.rangedChargeTick = now;
                    ast.rangedChargeThisTick = 0;
                }
                int gain = BiohazardRules.tierForPlayers(totalPlayers).rangedChargeGain(ast.rangedChargeThisTick);
                ast.rangedChargeThisTick += gain;
                if (gain > 0) addDraftCharge(attacker, gain);
            }
            int effectiveDealt = Math.min(currentHp, Math.max(0, damage));
            if (vst.faction.isHumanAligned() && effectiveDealt > 0 && canEarnGrowth(attacker, ast)) {
                int previousLevel = ast.growth.level();
                ast.growth.onHit(now);
                applyLevelUp(attacker, ast, previousLevel);
            }
            if (ast != null && victimInfected) {
                ast.totalDamageDealt += effectiveDealt;
                ast.totalShieldsBroken += res.shieldsBroken();
                ast.damageMilestoneCarry += effectiveDealt;
                if (ast.damageMilestoneCarry >= BiohazardRules.HUMAN_DAMAGE_MILESTONE) {
                    int chunks = ast.damageMilestoneCarry / BiohazardRules.HUMAN_DAMAGE_MILESTONE;
                    ast.damageMilestoneCarry %= BiohazardRules.HUMAN_DAMAGE_MILESTONE;
                    SREPlayerShopComponent.KEY.get(attacker).addToBalance(chunks * BiohazardRules.HUMAN_DAMAGE_MILESTONE_GOLD);
                }
            }
            if (damage > 0) {
                ServerPlayNetworking.send(victim, new BiohazardPayloads.BioTacticalCueS2CPayload(
                        BiohazardPayloads.BioTacticalCueS2CPayload.KIND_HURT_DIR,
                        (float) attacker.getX(),
                        (float) attacker.getZ(),
                        damage,
                        "",
                        shieldsBefore > 0 ? "S" : "F"));
            }
        }

        if (!res.died() && damage > 0) {
            cardEffects.survived(victim, vst, attacker, reason, currentHp, res, isMelee, now);
        }
        if (victimInfected && !res.died()) {
            addRage(victim, Math.max(4, damage / 4));
            if (damage >= 18 && hasCard(victim.getUUID(), BiohazardCardId.Z_NON_NEWTONIAN)) {
                victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 20, 1, false, true, true));
            }
            if (hasCard(victim.getUUID(), BiohazardCardId.Z_EMP_SCREECH)) {
                if (now - vst.recentDmgStartTick > 40L) {
                    vst.recentDmgStartTick = now;
                    vst.recentDmgWindow = damage;
                } else {
                    vst.recentDmgWindow += damage;
                }
                if (vst.recentDmgWindow >= 45 && now - vst.lastScreechTick >= 240L) {
                    vst.lastScreechTick = now;
                    vst.recentDmgWindow = 0;
                    triggerBioSonicScreech(victim.serverLevel(), victim);
                }
            }
        }

        if (!victimInfected && !res.died() && res.shieldsBroken() > 0) {
            if (vst.ownedCards.contains(BiohazardCardId.H_SMOKE_ESCAPE)) {
                victim.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 30, 0, false, false, true));
            }
            // 仅在人类未死亡时触发破盾反馈，避免 DreamHealthComponent 静态监听器复活归零玩家
            victim.playNotifySound(TMMSounds.ITEM_PSYCHO_ARMOUR, SoundSource.MASTER, 3.0F, 1.0F);
            if (attacker != null) {
                ServerPlayNetworking.send(attacker, new BreakArmorPayload(victim.getX(), victim.getY(), victim.getZ()));
                OnShieldBroken.EVENT.invoker().onShieldBroken(victim, attacker);
            }
            if (vst.faction.isHumanAligned() && hasCard(victim.getUUID(), BiohazardCardId.H_CLOCK_STASIS)) {
                triggerStasisField(victim.serverLevel(), victim.position(), victim);
            }
            if (vst.faction.isHumanAligned() && res.shieldsAfter() == 0
                    && hasCard(victim.getUUID(), BiohazardCardId.H_ADRENALINE_STIM)) {
                victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60, 1, false, true, true));
                ItemStack held = victim.getMainHandItem();
                if (held.getItem() instanceof BioGunItem bg && !bg.spec().hasInfiniteClip()) {
                    BioGunItem.setAmmo(held, bg.spec(), bg.spec().magSize);
                }
            }
        }

        if (res.died()) {
            if (vst.faction.isInfected()) {
                cardEffects.onDeath(victim, vst, attacker, isMelee);
                if (isMelee) {
                    handleInfectedMeleeDeath(victim.serverLevel(), victim, attacker, reason);
                } else {
                    scheduleInfectedRespawn(victim.serverLevel(), victim, attacker);
                }
            } else if (vst.faction == BioFaction.GHOST_HUNTER) {
                killHunterPermanently(victim.serverLevel(), victim, attacker, reason);
            } else {
                beginCocoonInfection(victim.serverLevel(), victim, attacker);
            }
        }
    }

    public boolean castHumanStasisSkill(ServerPlayer player) {
        if (!hasCard(player.getUUID(), BiohazardCardId.H_CLOCK_STASIS)) return false;
        triggerStasisField(player.serverLevel(), player.position(), player);
        return true;
    }

    public void triggerStasisField(ServerLevel level, Vec3 center, ServerPlayer caster) {
        ParticleFx.sendCustom(level, BiohazardIntroService.FX_STASIS_RING, center, 30, 5.0F);
        level.playSound(null, BlockPos.containing(center), SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 1.0F, 0.7F);
        for (ServerPlayer p : level.players()) {
            if (GameUtils.isPlayerAliveAndSurvival(p) && factionOf(p.getUUID()).isInfected()
                    && !isTransforming(p.getUUID())
                    && p.position().distanceToSqr(center) <= 25.0D) {
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 3, false, true, true));
                p.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, 15, 0, false, false, false));
            }
        }
    }

    public boolean castTerminatorOverload(ServerPlayer player) {
        if (isTransforming(player.getUUID())) return false;
        PlayerState st = states.get(player.getUUID());
        if (st == null || !st.terminator) return false;
        player.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        boostInfectedMaxAndHealHp(player, 30, 90, 90);
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0F, 1.3F);
        return true;
    }

    public boolean castTyrantSurge(ServerPlayer player) {
        if (isTransforming(player.getUUID())) return false;
        PlayerState st = states.get(player.getUUID());
        if (st == null || !st.evolved) return false;
        Vec3 look = player.getViewVector(1.0F);
        Vec3 horiz = new Vec3(look.x, 0.0D, look.z);
        if (horiz.lengthSqr() > 1e-4) {
            Vec3 dash = horiz.normalize().scale(1.15D);
            player.setDeltaMovement(dash.x, 0.18D, dash.z);
            player.hurtMarked = true;
        }
        player.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 35, 1, false, true, true));
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.PLAYERS, 1.0F, 1.1F);
        return true;
    }

    public boolean castAcidSkill(ServerPlayer player) {
        if (isTransforming(player.getUUID())) return false;
        if (!hasCard(player.getUUID(), BiohazardCardId.Z_CORROSIVE_ACID)) return false;
        return org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardCombatService
                .useAcidBreachOrb(player.serverLevel(), player);
    }

    public boolean castPredatorLeap(ServerPlayer player) {
        if (isTransforming(player.getUUID())) return false;
        PlayerState st = states.get(player.getUUID());
        if (st == null || !st.faction.isInfected() || !GameUtils.isPlayerAliveAndSurvival(player)) return false;
        boolean enhanced = st.ownedCards.contains(BiohazardCardId.Z_LEAPING_PREDATOR);
        if (!enhanced && !player.onGround()) return false;
        cardEffects.leap(player, st, player.level().getGameTime());
        Vec3 look = player.getViewVector(1.0F).normalize();
        double speed = enhanced ? 1.30D : 0.70D;
        if (st.strain == BioStrain.TEMPEST) speed *= 1.20D;
        double lift = enhanced ? Math.max(0.65D, look.y * 0.7D + 0.42D) : 0.60D + Math.max(0.0D, look.y) * 0.20D;
        if (st.ownedCards.contains(BiohazardCardId.Z_SPRING_TENDON)) lift += 0.12D;
        if (st.strain == BioStrain.SKITTER) lift += 0.10D;
        if (st.ownedCards.contains(BiohazardCardId.Z_BREAKTHROUGH)) {
            st.breakthroughUntil = player.level().getGameTime() + 30;
            player.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        }
        player.setDeltaMovement(look.x * speed, lift, look.z * speed);
        if (st.ownedCards.contains(BiohazardCardId.Z_RUSH)) {
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 40, 1, false, false, true));
        }
        player.hurtMarked = true;
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.PHANTOM_FLAP, SoundSource.PLAYERS, 1.0F, 0.8F);
        return true;
    }

    private void triggerBioSonicScreech(ServerLevel level, ServerPlayer caster) {
        Vec3 origin = caster.position();
        ParticleFx.sendCustom(level, BiohazardIntroService.FX_SONIC_SCREECH, origin, 24, 5.0F);
        level.playSound(null, caster.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 0.7F, 1.45F);
        for (ServerPlayer h : level.players()) {
            if (GameUtils.isPlayerAliveAndSurvival(h) && factionOf(h.getUUID()).isHumanAligned()
                    && h.distanceToSqr(caster) <= 5.0D * 5.0D) {
                h.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 1, false, true, true));
                ItemStack held = h.getMainHandItem();
                if (held.getItem() instanceof BioGunItem bg) {
                    h.getCooldowns().addCooldown(bg, 22);
                }
            }
        }
    }

    private boolean hasNearbyInfectedWithSynergy(ServerLevel level, ServerPlayer self, BiohazardSynergy synergy, double radius) {
        double rSq = radius * radius;
        for (ServerPlayer p : level.players()) {
            if (p != self && GameUtils.isPlayerAliveAndSurvival(p)
                    && factionOf(p.getUUID()).isInfected()
                    && hasSynergy(p.getUUID(), synergy)
                    && p.distanceToSqr(self) <= rSq) {
                return true;
            }
        }
        return false;
    }

    public void onMinigameCompleted(ServerPlayer player) {
        PlayerState st = states.get(player.getUUID());
        if (st == null || !st.faction.isHumanAligned()) return;
        st.objectivesClaimed++;
        SREPlayerShopComponent.KEY.get(player).addToBalance(BiohazardRules.MINIGAME_QUEST_GOLD);
        addDraftCharge(player, BiohazardRules.MINIGAME_QUEST_CHARGE);
        player.displayClientMessage(Component.translatable("message.noellesroles.biohazard.task_reward",
                BiohazardRules.MINIGAME_QUEST_GOLD, BiohazardRules.MINIGAME_QUEST_CHARGE).withStyle(ChatFormatting.GOLD), true);
        syncSinglePlayer(player);
    }

    public void onDisconnect(ServerLevel level, SREGameWorldComponent gameComp, ServerPlayer player) {
        BioTransformation.clear(player);
        temporaryShields.remove(player.getUUID());
        PlayerState st = states.get(player.getUUID());
        if (st == null) return;
        st.permanentlyDead = true;
        st.respawnAtTick = 0L;
        st.cocoonUntilTick = 0L;

        if (phase == Phase.ACTIVE || phase == Phase.CLIMAX) {
            boolean anyInfected = level.players().stream().anyMatch(p -> !p.getUUID().equals(player.getUUID())
                    && states.containsKey(p.getUUID())
                    && !states.get(p.getUUID()).permanentlyDead
                    && states.get(p.getUUID()).faction.isInfected());
            if (!anyInfected && st.terminator) {
                for (ServerPlayer candidate : level.players()) {
                    if (!candidate.getUUID().equals(player.getUUID()) && GameUtils.isPlayerAliveAndSurvival(candidate)) {
                        promoteToInfected(level, gameComp, candidate, true);
                        break;
                    }
                }
            }
            checkClimaxAndVictory(level, gameComp);
        }
    }

    private void finishRound(ServerLevel level, SREGameWorldComponent gameComp, boolean humansWin) {
        if (resultFrozen) return;
        resultFrozen = true;
        humansWon = humansWin;
        phase = Phase.ENDED;
        winners.clear();

        for (Map.Entry<UUID, PlayerState> e : states.entrySet()) {
            boolean win = humansWin ? e.getValue().faction.isHumanAligned() : e.getValue().faction.isInfected();
            if (win) winners.add(e.getKey());
        }

        SREGameRoundEndComponent roundEnd = SREGameRoundEndComponent.KEY.get(level);
        roundEnd.CustomWinnerID = "biohazard";
        roundEnd.CustomWinnerPlayers.clear();
        roundEnd.CustomWinnerPlayers.addAll(winners);
        roundEnd.CustomWinnerTitle = Component.translatable(humansWin
                ? "game.win.star.biohazard.humans" : "game.win.star.biohazard.infected");
        roundEnd.CustomWinnerSubtitle = Component.translatable(humansWin
                ? "game.win.star.biohazard.humans_sub" : "game.win.star.biohazard.infected_sub", winners.size());
        // 生化不写默认职业统计，玩家名单必须在这里按本局 states 重建。
        // 既保留断线但仍在 states 中的参赛者，也把本局真实胜负写进 hasWin，
        // 否则结算舞台拿到的会是空名单或上一局残留的头像/职业/胜负。
        roundEnd.players.clear();
        for (Map.Entry<UUID, PlayerState> e : states.entrySet()) {
            UUID id = e.getKey();
            PlayerState st = e.getValue();
            ServerPlayer online = level.getServer().getPlayerList().getPlayer(id);
            boolean dead = st.permanentlyDead
                    || (online != null && !GameUtils.isPlayerAliveAndSurvival(online));
            roundEnd.players.add(roundEnd.new RoundEndData(
                    new GameProfile(id, st.playerName), dead, winners.contains(id)));
        }
        roundEnd.setWinStatus(GameUtils.WinStatus.CUSTOM_COMPONENT);
        roundEnd.sync();
        broadcastMatchReport(level);
        syncAllPlayers(level);
        GameUtils.stopGame(level);
    }

    public void broadcastTacticalCue(ServerLevel level, byte kind, int value, String actor, String target) {
        var pkt = new BiohazardPayloads.BioTacticalCueS2CPayload(kind, 0.0F, 0.0F, value, actor, target);
        for (ServerPlayer p : level.players()) {
            ServerPlayNetworking.send(p, pkt);
        }
    }

    private void broadcastMatchReport(ServerLevel level) {
        PlayerState bestDmg = null;
        PlayerState bestExec = null;
        PlayerState bestInf = null;
        for (PlayerState ps : states.values()) {
            if (ps.totalDamageDealt > 0 && (bestDmg == null || ps.totalDamageDealt > bestDmg.totalDamageDealt)) {
                bestDmg = ps;
            }
            if (ps.permExecutions > 0 && (bestExec == null || ps.permExecutions > bestExec.permExecutions)) {
                bestExec = ps;
            }
            if (ps.roundInfections > 0 && (bestInf == null || ps.roundInfections > bestInf.roundInfections)) {
                bestInf = ps;
            }
        }
        Component header = Component.translatable("message.noellesroles.biohazard.report.header")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        for (ServerPlayer p : level.players()) {
            p.displayClientMessage(header, false);
            if (bestDmg != null) {
                p.displayClientMessage(Component.translatable("message.noellesroles.biohazard.report.mvp_firepower",
                        bestDmg.playerName, bestDmg.totalDamageDealt, bestDmg.totalShieldsBroken)
                        .withStyle(ChatFormatting.AQUA), false);
            }
            if (bestExec != null) {
                p.displayClientMessage(Component.translatable("message.noellesroles.biohazard.report.mvp_executioner",
                        bestExec.playerName, bestExec.permExecutions)
                        .withStyle(ChatFormatting.YELLOW), false);
            }
            if (bestInf != null) {
                p.displayClientMessage(Component.translatable("message.noellesroles.biohazard.report.mvp_pathogen",
                        bestInf.playerName, bestInf.roundInfections)
                        .withStyle(ChatFormatting.RED), false);
            }
            PlayerState self = states.get(p.getUUID());
            if (self != null) {
                p.displayClientMessage(Component.translatable("message.noellesroles.biohazard.report.personal",
                        self.totalDamageDealt, self.totalShieldsBroken, self.roundKills,
                        self.permExecutions, self.roundInfections)
                        .withStyle(ChatFormatting.GRAY), false);
            }
        }
    }

    public void finalizeCleanup(ServerLevel level) {
        // 收尾即封口：非 finishRound 结束的局（全员退出、外部 stopGame 等）此前会把 phase 留在
        // INCUBATION/ACTIVE 且 resultFrozen=false，残留会话仍可被 tick，潜伏期倒计时心跳就会
        // 用旧的 phaseStartedTick 一直每 20 tick 播一次。这里与 finishRound 对齐，统一停在 ENDED。
        resultFrozen = true;
        phase = Phase.ENDED;
        nextAutoVehicleTick = 0L;
        autoVehicleIndex = 0;
        SREGameTimeComponent.KEY.get(level).setTimeFrozen(false);
        if (level.getServer() != null) {
            MorphApi.clearAllMorphs(level.getServer());
        }
        for (ServerPlayer p : level.players()) {
            BioTransformation.clear(p);
            BioTerminatorRole.clearScale(p);
            DreamHealthComponent.KEY.get(p).init();
            SREArmorPlayerComponent.KEY.get(p).clear();
            ServerPlayNetworking.send(p, new BiohazardPayloads.BioStateSyncS2CPayload(
                    false, Phase.ENDED.id, 0, 0, 0, 0, 0, 0, new byte[0], (byte) 0, 0, false, 0, false, 100, (byte) 0, 0,
                    (byte) -1, false, 0, 0, 0, (byte) -1, null));
            ServerPlayNetworking.send(p, new BiohazardPayloads.BioZoneMarkerS2CPayload(List.of()));
        }
        doorManager.clear();
        temporaryShields.clear();
    }

    public void syncAllPlayers(ServerLevel level) {
        for (ServerPlayer p : level.players()) {
            syncSinglePlayer(p);
        }
    }

    public void syncSinglePlayer(ServerPlayer sp) {
        ServerLevel level = sp.serverLevel();
        PlayerState self = states.get(sp.getUUID());
        boolean tracking = (phase == Phase.ACTIVE || phase == Phase.CLIMAX)
                && self != null && self.faction.isInfected() && !self.permanentlyDead
                && self.respawnAtTick == 0 && self.cocoonUntilTick == 0 && GameUtils.isPlayerAliveAndSurvival(sp);
        ServerPlayer nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        int humans = 0;
        int hunters = 0;
        int infected = 0;
        for (ServerPlayer p : level.players()) {
            PlayerState ps = states.get(p.getUUID());
            if (ps == null || ps.permanentlyDead) continue;
            // 复用人数统计遍历。先选最近的可见人类，再由客户端判断是否超出渲染距离。
            if (tracking && ps.faction.isHumanAligned() && ps.cocoonUntilTick == 0 && ps.respawnAtTick == 0
                    && !p.isInvisible() && !p.hasEffect(MobEffects.INVISIBILITY) && GameUtils.isPlayerAliveAndSurvival(p)) {
                double distance = sp.distanceToSqr(p);
                if (distance < nearestDistance) {
                    nearestDistance = distance;
                    nearest = p;
                }
            }
            if (ps.faction == BioFaction.HUMAN) humans++;
            else if (ps.faction == BioFaction.GHOST_HUNTER) hunters++;
            else infected++;
        }
        var contact = nearest == null ? null : new BiohazardPayloads.HumanContact(nearest.getId(),
                nearest.blockPosition(), factionOf(nearest.getUUID()) == BioFaction.GHOST_HUNTER);
        long now = level.getGameTime();
        int rage = self != null ? self.rage : 0;
        int charge = self != null ? self.draftCharge : 0;
        int pending = self != null ? self.pendingOffers.size() : 0;
        byte[] cards = new byte[self != null ? self.ownedCards.size() : 0];
        if (self != null) {
            for (int i = 0; i < self.ownedCards.size(); i++) {
                cards[i] = (byte) self.ownedCards.get(i).ordinal();
            }
        }
        boolean canAwaken = canAwakenGhostHunter(sp);
        int personalTimer = 0;
        if (phase == Phase.INCUBATION) {
            personalTimer = (int) Math.max(0L, Math.ceil((BiohazardRules.INCUBATION_TICKS - (now - phaseStartedTick)) / 20.0D));
        } else if (self != null && self.respawnAtTick > now) {
            personalTimer = (int) Math.ceil((self.respawnAtTick - now) / 20.0D);
        }

        ServerPlayNetworking.send(sp, new BiohazardPayloads.BioStateSyncS2CPayload(
                phase != Phase.ENDED,
                phase.id,
                humans,
                hunters,
                infected,
                rage,
                charge,
                pending,
                cards,
                crisisDirector.activeTypeId(),
                crisisDirector.remainingSeconds(now),
                canAwaken,
                personalTimer,
                blackoutPulseState,
                currentHumanMoralePct(level),
                (byte) BiohazardRules.tierForPlayers(totalPlayers).ordinal(), self == null ? 0 : self.draftSlots,
                (byte) (self == null || self.strain == null ? -1 : self.strain.ordinal()), self != null && self.terminator,
                self == null || self.permanentlyDead || self.respawnAtTick > 0 || self.strainDeadline <= now
                        ? 0 : (int) Math.ceilDiv(self.strainDeadline - now, 20L),
                self == null || !self.faction.isInfected() ? 0 : self.growth.xp(),
                self == null ? 0 : (int) Math.max(0L, self.cocoonUntilTick - now),
                (byte) (self == null || self.humanSkill == null ? -1 : self.humanSkill.ordinal()), contact));
    }

    private void syncZoneMarkers(ServerLevel level) {
        List<BiohazardPayloads.ZoneEntry> list = new ArrayList<>(crisisDirector.collectZoneMarkers(level));
        for (BlockPos fp : doorManager.activeFatiguePositions(level.getGameTime())) {
            list.add(new BiohazardPayloads.ZoneEntry(BiohazardPayloads.ZoneEntry.KIND_DOOR_FATIGUE,
                    fp.getX() + 0.5F, fp.getY() + 1.0F, fp.getZ() + 0.5F, 1.0F));
        }
        var pkt = new BiohazardPayloads.BioZoneMarkerS2CPayload(list);
        // 每轮空投每人只能领取一次；保留其他玩家可见的剩余名额。
        BiohazardPayloads.BioZoneMarkerS2CPayload withoutAirdrops = null;
        for (ServerPlayer p : level.players()) {
            if (crisisDirector.hasClaimedAirdrop(p.getUUID())) {
                if (withoutAirdrops == null) {
                    withoutAirdrops = new BiohazardPayloads.BioZoneMarkerS2CPayload(list.stream()
                            .filter(z -> z.kind() != BiohazardPayloads.ZoneEntry.KIND_AIRDROP).toList());
                }
                ServerPlayNetworking.send(p, withoutAirdrops);
            } else {
                ServerPlayNetworking.send(p, pkt);
            }
        }
    }

    /** 仅开局或觉醒重置整套护盾。日常购买、修复不得清空限时层。 */
    public void syncVirtualHealthAndShields(ServerPlayer player, int shields, boolean refill) {
        temporaryShields.remove(player.getUUID());
        int clamped = Math.max(0, shields);
        SREArmorPlayerComponent armor = SREArmorPlayerComponent.KEY.get(player);
        armor.setArmor(clamped, true);
        DreamHealthComponent hp = DreamHealthComponent.KEY.get(player);
        syncHumanMax(player, hp, clamped);
        if (refill) {
            hp.setHealth(hp.effectiveMaxHealth());
        } else if (hp.currentHealth() > hp.effectiveMaxHealth()) {
            hp.setHealth(hp.effectiveMaxHealth());
        }
    }

    /** 容器移入或外部直接写入背包时兜底，优先保留主手，重复枪原样退回地面。 */
    private static void returnDuplicateGuns(ServerPlayer player) {
        var inventory = player.getInventory();
        long seen = 0L;
        for (int i = -1; i < inventory.getContainerSize(); i++) {
            if (i == inventory.selected) continue;
            int slot = i < 0 ? inventory.selected : i;
            ItemStack stack = inventory.getItem(slot);
            if (!(stack.getItem() instanceof BioGunItem gun)) continue;
            long bit = 1L << gun.spec().ordinal();
            if ((seen & bit) != 0 && player.drop(stack.copy(), false) != null) {
                inventory.setItem(slot, ItemStack.EMPTY);
                inventory.setChanged();
            }
            seen |= bit;
        }
    }

    private static void equipHumanDefault(ServerPlayer sp) {
        sp.getInventory().clearContent();
        for (ItemStack def : BiohazardRoles.BIO_HUMAN.getDefaultItems()) {
            ItemStack copy = def.copy();
            if (copy.getItem() instanceof BioGunItem bg) {
                BioGunItem.initStack(copy, bg.spec());
            }
            sp.addItem(copy);
        }
    }

    private static void lockPlayerForIntro(ServerPlayer sp, int ticks) {
        sp.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, ticks + 5, 0, false, false, false));
        sp.addEffect(new MobEffectInstance(ModEffects.USED_BANED, ticks + 5, 0, false, false, false));
        sp.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, ticks + 5, 0, false, false, false));
    }
}
