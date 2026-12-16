package org.agmas.noellesroles.game.modes.biohazard.crisis;

import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import io.wifi.starrailexpress.content.block_entity.DoorBlockEntity;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.modes.biohazard.BiohazardRules;
import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardGunSpec;
import org.agmas.noellesroles.game.modes.biohazard.content.BioGunItem;
import org.agmas.noellesroles.game.modes.biohazard.content.BiohazardItems;
import org.agmas.noellesroles.game.modes.biohazard.network.BiohazardPayloads;
import org.agmas.noellesroles.game.modes.biohazard.roguelike.BiohazardCardId;
import org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSession;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.*;

public final class BiohazardCrisisDirector {
    public enum CrisisType {
        NONE(0, "none"),
        BLOOD_BLACKOUT(1, "blackout"),
        DOOR_SHORT_CIRCUIT(2, "short_circuit"),
        SUPPLY_AND_SPORE(3, "airdrop"),
        TOXIC_LEAK(4, "toxic"),
        OVERDRIVE_SURGE(5, "overdrive");

        public final byte id;
        public final String cmdName;

        CrisisType(int id, String cmdName) {
            this.id = (byte) id;
            this.cmdName = cmdName;
        }
    }

    private final List<CrisisType> deck = new ArrayList<>();
    private CrisisType activeCrisis = CrisisType.NONE;
    private long activeUntilTick = 0L;
    private long nextCrisisTick = 0L;
    private boolean warnedNext = false;
    private CrisisType pendingNext = CrisisType.NONE;

    private int scaledTotalPlayers = 12;
    private final List<Vec3> airdropSpots = new ArrayList<>();
    private final List<Integer> airdropSpotClaimsLeft = new ArrayList<>();
    private final List<Vec3> sporeSpots = new ArrayList<>();
    private final List<Vec3> toxicCenters = new ArrayList<>();
    private long toxicActiveTick = 0L;
    private final Set<UUID> airdropClaimed = new HashSet<>();
    private final List<Vec3> fieldCaches = new ArrayList<>();
    private long nextFieldSupplyTick = 0L;

    public void reset(long gameTime) {
        reset(gameTime, 12);
    }

    public void reset(long gameTime, int totalPlayers) {
        this.scaledTotalPlayers = Math.max(2, totalPlayers);
        deck.clear();
        activeCrisis = CrisisType.NONE;
        activeUntilTick = 0L;
        nextCrisisTick = gameTime + BiohazardRules.crisisIntervalTicks(this.scaledTotalPlayers);
        warnedNext = false;
        pendingNext = CrisisType.NONE;
        airdropSpots.clear();
        airdropSpotClaimsLeft.clear();
        sporeSpots.clear();
        toxicCenters.clear();
        toxicActiveTick = 0L;
        airdropClaimed.clear();
        fieldCaches.clear();
        nextFieldSupplyTick = gameTime + BiohazardRules.fieldSupplyIntervalTicks(this.scaledTotalPlayers);
    }

    public byte activeTypeId() {
        return activeCrisis.id;
    }

    public int remainingSeconds(long gameTime) {
        if (activeCrisis != CrisisType.NONE && gameTime < activeUntilTick) {
            return (int) Math.ceil((activeUntilTick - gameTime) / 20.0D);
        }
        if (warnedNext && gameTime < nextCrisisTick) {
            return (int) Math.ceil((nextCrisisTick - gameTime) / 20.0D);
        }
        return 0;
    }

    public boolean isBlackoutActive(long gameTime) {
        return activeCrisis == CrisisType.BLOOD_BLACKOUT && gameTime < activeUntilTick;
    }

    public boolean isOverdriveActive(long gameTime) {
        return activeCrisis == CrisisType.OVERDRIVE_SURGE && gameTime < activeUntilTick;
    }

    public void tick(ServerLevel level, BiohazardSession session) {
        long now = level.getGameTime();
        tickFieldSupplyCaches(level, session, now);
        if (activeCrisis == CrisisType.NONE) {
            if (!warnedNext && nextCrisisTick - now <= BiohazardRules.CRISIS_WARN_TICKS) {
                warnedNext = true;
                pendingNext = drawNext(level);
                broadcast(level, Component.translatable("message.noellesroles.biohazard.crisis_warn." + pendingNext.cmdName)
                        .withStyle(ChatFormatting.YELLOW));
            }
            if (now >= nextCrisisTick) {
                CrisisType chosen = pendingNext != CrisisType.NONE ? pendingNext : drawNext(level);
                startCrisis(level, session, chosen);
            }
            return;
        }

        if (now >= activeUntilTick) {
            endCrisis(level, session);
            return;
        }

        switch (activeCrisis) {
            case SUPPLY_AND_SPORE -> tickSupplyAndSpore(level, session);
            case TOXIC_LEAK -> tickToxicLeak(level, session, now);
            case OVERDRIVE_SURGE -> tickOverdrive(level, now);
            default -> {}
        }
    }

    public void forceTrigger(ServerLevel level, BiohazardSession session, CrisisType type) {
        if (activeCrisis != CrisisType.NONE) {
            endCrisis(level, session);
        }
        startCrisis(level, session, type);
    }

    private CrisisType drawNext(ServerLevel level) {
        if (deck.isEmpty()) {
            deck.addAll(List.of(CrisisType.BLOOD_BLACKOUT, CrisisType.DOOR_SHORT_CIRCUIT,
                    CrisisType.SUPPLY_AND_SPORE, CrisisType.TOXIC_LEAK, CrisisType.OVERDRIVE_SURGE));
            Collections.shuffle(deck, new Random(level.random.nextLong()));
        }
        return deck.removeFirst();
    }

    private void startCrisis(ServerLevel level, BiohazardSession session, CrisisType type) {
        long now = level.getGameTime();
        activeCrisis = type;
        warnedNext = false;
        pendingNext = CrisisType.NONE;
        airdropSpots.clear();
        airdropSpotClaimsLeft.clear();
        sporeSpots.clear();
        toxicCenters.clear();
        airdropClaimed.clear();

        switch (type) {
            case BLOOD_BLACKOUT -> {
                activeUntilTick = now + 20 * 20;
                SREWorldBlackoutComponent.KEY.get(level).triggerBlackout(true, 20 * 20);
                broadcast(level, Component.translatable("message.noellesroles.biohazard.crisis_start.blackout")
                        .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
            }
            case DOOR_SHORT_CIRCUIT -> {
                activeUntilTick = now + 15 * 20;
                session.doors().triggerShortCircuit(now, 15 * 20);
                openAndShortCircuitDoors(level);
                broadcast(level, Component.translatable("message.noellesroles.biohazard.crisis_start.short_circuit")
                        .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
            }
            case SUPPLY_AND_SPORE -> {
                activeUntilTick = now + 30 * 20;
                pickSupplyAndSporeSpots(level);
                broadcast(level, Component.translatable("message.noellesroles.biohazard.crisis_start.airdrop")
                        .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
            }
            case TOXIC_LEAK -> {
                activeUntilTick = now + 28 * 20;
                toxicActiveTick = now + 10 * 20;
                pickToxicCenters(level, session, BiohazardRules.toxicZoneCount(scaledTotalPlayers));
                broadcast(level, Component.translatable("message.noellesroles.biohazard.crisis_start.toxic")
                        .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
            }
            case OVERDRIVE_SURGE -> {
                activeUntilTick = now + 20 * 20;
                broadcast(level, Component.translatable("message.noellesroles.biohazard.crisis_start.overdrive")
                        .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
            }
            default -> activeUntilTick = now;
        }
        level.playSound(null, level.getSharedSpawnPos(), SoundEvents.WITHER_SPAWN, SoundSource.MASTER, 0.5F, 1.35F);
    }

    private void endCrisis(ServerLevel level, BiohazardSession session) {
        if (activeCrisis == CrisisType.BLOOD_BLACKOUT) {
            for (ServerPlayer p : level.players()) {
                if (GameUtils.isPlayerAliveAndSurvival(p) && session.factionOf(p.getUUID()).isHumanAligned()) {
                    SREPlayerShopComponent.KEY.get(p).addToBalance(22);
                }
            }
            broadcast(level, Component.translatable("message.noellesroles.biohazard.blackout_survived")
                    .withStyle(ChatFormatting.GREEN));
        }
        activeCrisis = CrisisType.NONE;
        airdropSpots.clear();
        airdropSpotClaimsLeft.clear();
        sporeSpots.clear();
        toxicCenters.clear();
        nextCrisisTick = level.getGameTime() + BiohazardRules.crisisIntervalTicks(scaledTotalPlayers);
    }

    private void tickSupplyAndSpore(ServerLevel level, BiohazardSession session) {
        for (int i = airdropSpots.size() - 1; i >= 0; i--) {
            Vec3 spot = airdropSpots.get(i);
            for (ServerPlayer p : level.players()) {
                if (!GameUtils.isPlayerAliveAndSurvival(p) || airdropClaimed.contains(p.getUUID())) continue;
                if (session.factionOf(p.getUUID()).isHumanAligned() && p.position().distanceToSqr(spot) <= 2.3D * 2.3D) {
                    airdropClaimed.add(p.getUUID());
                    SREPlayerShopComponent.KEY.get(p).addToBalance(45);
                    session.grantHumanShield(p, 1);
                    session.queueGuaranteedOffer(p, BiohazardCardId.Rarity.RARE);
                    BiohazardGunSpec grantedGun = grantRandomAirdropWeapon(p);
                    var pst = session.state(p.getUUID());
                    if (pst != null) pst.objectivesClaimed++;
                    Component reward;
                    if (grantedGun != null) {
                        session.broadcastTacticalCue(level, BiohazardPayloads.BioTacticalCueS2CPayload.KIND_FEED_OBJECTIVE,
                                1, p.getScoreboardName(), grantedGun.itemId);
                        reward = Component.translatable("message.noellesroles.biohazard.airdrop_claimed",
                                Component.translatable("item.noellesroles." + grantedGun.itemId));
                    } else {
                        reward = Component.translatable("message.noellesroles.biohazard.airdrop_no_gun");
                    }
                    p.displayClientMessage(reward.copy().withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), true);
                    level.playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.9F, 1.25F);
                    int left = airdropSpotClaimsLeft.get(i) - 1;
                    if (left <= 0) {
                        airdropSpots.remove(i);
                        airdropSpotClaimsLeft.remove(i);
                        break;
                    }
                    airdropSpotClaimsLeft.set(i, left);
                }
            }
        }
        for (int i = sporeSpots.size() - 1; i >= 0; i--) {
            Vec3 spot = sporeSpots.get(i);
            for (ServerPlayer p : level.players()) {
                if (!GameUtils.isPlayerAliveAndSurvival(p)) continue;
                if (session.factionOf(p.getUUID()).isInfected() && p.position().distanceToSqr(spot) <= 2.3D * 2.3D) {
                    sporeSpots.remove(i);
                    var pst = session.state(p.getUUID());
                    if (pst != null) pst.objectivesClaimed++;
                    session.broadcastTacticalCue(level, BiohazardPayloads.BioTacticalCueS2CPayload.KIND_FEED_OBJECTIVE,
                            2, p.getScoreboardName(), "");
                    for (ServerPlayer ally : level.players()) {
                        if (GameUtils.isPlayerAliveAndSurvival(ally) && session.factionOf(ally.getUUID()).isInfected()) {
                            session.healInfectedHp(ally, 75);
                            session.addRage(ally, 35);
                        }
                    }
                    broadcast(level, Component.translatable("message.noellesroles.biohazard.spore_claimed")
                            .withStyle(ChatFormatting.DARK_PURPLE));
                    level.playSound(null, p.blockPosition(), SoundEvents.WARDEN_ROAR, SoundSource.PLAYERS, 0.8F, 1.15F);
                    break;
                }
            }
        }
    }

    private void tickToxicLeak(ServerLevel level, BiohazardSession session, long now) {
        if (toxicCenters.isEmpty() || now < toxicActiveTick || (now % 40L) != 0L) {
            return;
        }
        double radiusSq = 8.5D * 8.5D;
        for (ServerPlayer p : level.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(p)) {
                continue;
            }
            boolean inToxic = false;
            for (Vec3 center : toxicCenters) {
                if (p.position().distanceToSqr(center) <= radiusSq) {
                    inToxic = true;
                    break;
                }
            }
            if (!inToxic) {
                continue;
            }
            if (session.factionOf(p.getUUID()).isHumanAligned()) {
                if (session.hasCard(p.getUUID(), BiohazardCardId.H_PLAGUE_ANTISERUM)) {
                    continue;
                }
                p.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 60, 0, true, false, false));
                session.applyToxicHazardDamage(p);
            } else {
                session.healInfectedHp(p, 25);
            }
        }
    }

    public boolean hasClaimedAirdrop(UUID player) {
        return airdropClaimed.contains(player);
    }

    public List<BiohazardPayloads.ZoneEntry> collectZoneMarkers(ServerLevel level) {
        long now = level.getGameTime();
        List<BiohazardPayloads.ZoneEntry> zones = new ArrayList<>();
        for (Vec3 spot : airdropSpots) {
            zones.add(new BiohazardPayloads.ZoneEntry(BiohazardPayloads.ZoneEntry.KIND_AIRDROP,
                    (float) spot.x, (float) spot.y, (float) spot.z, 2.3F));
        }
        for (Vec3 spot : sporeSpots) {
            zones.add(new BiohazardPayloads.ZoneEntry(BiohazardPayloads.ZoneEntry.KIND_SPORE,
                    (float) spot.x, (float) spot.y, (float) spot.z, 2.3F));
        }
        byte toxicKind = now < toxicActiveTick ? BiohazardPayloads.ZoneEntry.KIND_TOXIC_WARN : BiohazardPayloads.ZoneEntry.KIND_TOXIC_ACTIVE;
        for (Vec3 center : toxicCenters) {
            zones.add(new BiohazardPayloads.ZoneEntry(toxicKind,
                    (float) center.x, (float) center.y, (float) center.z, 8.5F));
        }
        for (Vec3 cache : fieldCaches) {
            zones.add(new BiohazardPayloads.ZoneEntry(BiohazardPayloads.ZoneEntry.KIND_SUPPLY_CACHE,
                    (float) cache.x, (float) cache.y, (float) cache.z, 1.9F));
        }
        return zones;
    }

    private void tickOverdrive(ServerLevel level, long now) {
        if ((now % 15L) != 0L) {
            return;
        }
        for (ServerPlayer p : level.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(p)) continue;
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 30, 0, true, false, true));
            p.addEffect(new MobEffectInstance(MobEffects.JUMP, 30, 1, true, false, true));
        }
    }

    private void tickFieldSupplyCaches(ServerLevel level, BiohazardSession session, long now) {
        if (now >= nextFieldSupplyTick) {
            nextFieldSupplyTick = now + BiohazardRules.fieldSupplyIntervalTicks(scaledTotalPlayers);
            if (fieldCaches.size() < BiohazardRules.maxFieldSupplyCaches(scaledTotalPlayers)) {
                Vec3 spot = pickSingleRoomSpot(level);
                if (spot != null) {
                    fieldCaches.add(spot);
                }
            }
        }
        if (fieldCaches.isEmpty()) {
            return;
        }
        for (int i = fieldCaches.size() - 1; i >= 0; i--) {
            Vec3 pos = fieldCaches.get(i);
            for (ServerPlayer p : level.players()) {
                if (!GameUtils.isPlayerAliveAndSurvival(p) || !session.factionOf(p.getUUID()).isHumanAligned()) continue;
                if (p.position().distanceToSqr(pos) <= 1.9D * 1.9D) {
                    refillAllInventoryGuns(p);
                    SREPlayerShopComponent.KEY.get(p).addToBalance(18);
                    session.addDraftCharge(p, 25);
                    DreamHealthComponent.KEY.get(p).restore(20);
                    if (session.hasCard(p.getUUID(), BiohazardCardId.H_SCAVENGER_BOUNTY)
                            || SREArmorPlayerComponent.KEY.get(p).getAllArmorCount() < 1) {
                        session.grantTemporaryShield(p, 1, 20 * 20);
                    }
                    p.displayClientMessage(Component.translatable("message.noellesroles.biohazard.supply_cache_claimed")
                            .withStyle(ChatFormatting.GREEN), true);
                    level.playSound(null, p.blockPosition(), SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.PLAYERS, 0.9F, 1.35F);
                    fieldCaches.remove(i);
                    break;
                }
            }
        }
    }

    private static void refillAllInventoryGuns(ServerPlayer player) {
        for (int s = 0; s < player.getInventory().getContainerSize(); s++) {
            ItemStack st = player.getInventory().getItem(s);
            if (st.getItem() instanceof BioGunItem bg && !bg.spec().hasInfiniteClip()) {
                BioGunItem.setAmmo(st, bg.spec(), bg.spec().magSize);
            }
        }
    }

    private static @org.jetbrains.annotations.Nullable BiohazardGunSpec grantRandomAirdropWeapon(ServerPlayer player) {
        List<BiohazardGunSpec> pool = List.of(
                BiohazardGunSpec.M4A1,
                BiohazardGunSpec.AK47,
                BiohazardGunSpec.SHOTGUN,
                BiohazardGunSpec.SMG,
                BiohazardGunSpec.LMG,
                BiohazardGunSpec.PLASMA_RIFLE
        );
        List<BiohazardGunSpec> unowned = new ArrayList<>();
        for (BiohazardGunSpec g : pool) {
            if (!BiohazardItems.itemForGun(g).alreadyOwned(player)) {
                unowned.add(g);
            }
        }
        if (unowned.isEmpty()) return null;
        BiohazardGunSpec chosen = unowned.get(player.getRandom().nextInt(unowned.size()));
        ItemStack stack = BiohazardItems.itemForGun(chosen).getDefaultInstance();
        BioGunItem.initStack(stack, chosen);
        return RoleUtils.insertStackInFreeSlot(player, stack) ? chosen : null;
    }

    private static Vec3 pickSingleRoomSpot(ServerLevel level) {
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        List<Vec3> candidates = new ArrayList<>(areas.getRoomPositions().values());
        if (!candidates.isEmpty()) {
            return candidates.get(level.random.nextInt(candidates.size())).add(0.0D, 0.2D, 0.0D);
        }
        List<ServerPlayer> alive = level.players().stream().filter(GameUtils::isPlayerAliveAndSurvival).toList();
        if (!alive.isEmpty()) {
            return alive.get(level.random.nextInt(alive.size())).position();
        }
        return null;
    }

    private static void openAndShortCircuitDoors(ServerLevel level) {
        Set<ChunkPos> visited = new HashSet<>();
        for (ServerPlayer p : level.players()) {
            ChunkPos c = new ChunkPos(p.blockPosition());
            for (int dx = -4; dx <= 4; dx++) {
                for (int dz = -4; dz <= 4; dz++) {
                    ChunkPos cp = new ChunkPos(c.x + dx, c.z + dz);
                    if (!visited.add(cp)) continue;
                    LevelChunk chunk = level.getChunk(cp.x, cp.z);
                    for (var be : chunk.getBlockEntities().values()) {
                        if (be instanceof DoorBlockEntity door && !door.isOpen()) {
                            door.toggle(true);
                            door.setChanged();
                        }
                    }
                }
            }
        }
    }

    private void pickSupplyAndSporeSpots(ServerLevel level) {
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        List<Vec3> candidates = new ArrayList<>(areas.getRoomPositions().values());
        int airCount = BiohazardRules.airdropSpotCount(scaledTotalPlayers);
        int sporeCount = BiohazardRules.sporeSpotCount(scaledTotalPlayers);
        if (!candidates.isEmpty()) {
            Collections.shuffle(candidates, new Random(level.random.nextLong()));
            int idx = 0;
            for (int i = 0; i < airCount && idx < candidates.size(); i++, idx++) {
                airdropSpots.add(candidates.get(idx).add(0.0D, 0.2D, 0.0D));
                airdropSpotClaimsLeft.add(2);
            }
            for (int i = 0; i < sporeCount && idx < candidates.size(); i++, idx++) {
                sporeSpots.add(candidates.get(idx).add(0.0D, 0.2D, 0.0D));
            }
            if (!airdropSpots.isEmpty() || !sporeSpots.isEmpty()) {
                return;
            }
        }
        List<ServerPlayer> alive = level.players().stream().filter(GameUtils::isPlayerAliveAndSurvival).toList();
        if (!alive.isEmpty()) {
            for (int i = 0; i < airCount; i++) {
                airdropSpots.add(alive.get(level.random.nextInt(alive.size())).position());
                airdropSpotClaimsLeft.add(2);
            }
            for (int i = 0; i < sporeCount; i++) {
                sporeSpots.add(alive.get(level.random.nextInt(alive.size())).position().add(4.0D * (i + 1), 0.0D, 4.0D));
            }
        }
    }

    private void pickToxicCenters(ServerLevel level, BiohazardSession session, int targetCount) {
        List<ServerPlayer> humans = new ArrayList<>();
        for (ServerPlayer p : level.players()) {
            if (GameUtils.isPlayerAliveAndSurvival(p) && session.factionOf(p.getUUID()).isHumanAligned()) {
                humans.add(p);
            }
        }
        if (humans.isEmpty()) {
            return;
        }
        List<ServerPlayer> ranked = new ArrayList<>(humans);
        ranked.sort((a, b) -> {
            int ca = 0, cb = 0;
            for (ServerPlayer p : humans) {
                if (a.distanceToSqr(p) <= 8.5D * 8.5D) ca++;
                if (b.distanceToSqr(p) <= 8.5D * 8.5D) cb++;
            }
            return Integer.compare(cb, ca);
        });
        for (ServerPlayer candidate : ranked) {
            Vec3 pos = candidate.position();
            boolean farEnough = true;
            for (Vec3 existing : toxicCenters) {
                if (existing.distanceToSqr(pos) < 144.0D) {
                    farEnough = false;
                    break;
                }
            }
            if (farEnough) {
                toxicCenters.add(pos);
                if (toxicCenters.size() >= targetCount) {
                    break;
                }
            }
        }
        if (toxicCenters.isEmpty()) {
            toxicCenters.add(ranked.getFirst().position());
        }
    }

    private static void broadcast(ServerLevel level, Component msg) {
        for (ServerPlayer p : level.players()) {
            p.displayClientMessage(msg, false);
        }
    }
}
