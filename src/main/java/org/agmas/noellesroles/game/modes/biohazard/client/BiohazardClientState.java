package org.agmas.noellesroles.game.modes.biohazard.client;

import io.wifi.starrailexpress.index.TMMParticles;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardGunSpec;
import org.agmas.noellesroles.game.modes.biohazard.content.BioGunClientBridge;
import org.agmas.noellesroles.game.modes.biohazard.content.BioGunItem;
import org.agmas.noellesroles.game.modes.biohazard.network.BiohazardPayloads;
import org.agmas.noellesroles.game.modes.biohazard.roguelike.BiohazardCardId;
import org.agmas.noellesroles.game.modes.biohazard.session.BioClientStateBridge;
import org.agmas.noellesroles.game.modes.biohazard.BioStrain;
import org.agmas.noellesroles.game.modes.biohazard.role.BioHumanSkill;
import org.agmas.noellesroles.game.modes.breach.client.BreachClient;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

@Environment(EnvType.CLIENT)
public final class BiohazardClientState {
    public static final class TracerFx {
        public final Vec3 start;
        public final Vec3 end;
        public final byte hitKind;
        public final long spawnMs;
        public final long lifeMs;

        TracerFx(Vec3 start, Vec3 end, byte hitKind, long spawnMs, long lifeMs) {
            this.start = start;
            this.end = end;
            this.hitKind = hitKind;
            this.spawnMs = spawnMs;
            this.lifeMs = lifeMs;
        }
    }

    public static final class ShellFx {
        public final Vec3 origin;
        public final Vec3 vel;
        public final double floorY;
        public final float spinPhase;
        public final long spawnMs;

        ShellFx(Vec3 origin, Vec3 vel, double floorY, float spinPhase, long spawnMs) {
            this.origin = origin;
            this.vel = vel;
            this.floorY = floorY;
            this.spinPhase = spinPhase;
            this.spawnMs = spawnMs;
        }
    }

    public static final class DamagePopup {
        public final Vec3 pos;
        public final int targetId;
        public final int damage;
        public final byte flags;
        public final double vx;
        public final double vz;
        public final long spawnMs;

        DamagePopup(int targetId, Vec3 pos, int damage, byte flags, double vx, double vz, long spawnMs) {
            this.targetId = targetId;
            this.pos = pos;
            this.damage = damage;
            this.flags = flags;
            this.vx = vx;
            this.vz = vz;
            this.spawnMs = spawnMs;
        }
    }

    public record EventFeedEntry(byte kind, int value, String actor, String target, long spawnMs) {}

    public record HurtIndicator(float worldX, float worldZ, boolean shieldHit, long spawnMs) {}

    private static boolean active = false;
    private static byte phase = 0;
    private static int aliveHumans = 0;
    private static int aliveHunters = 0;
    private static int aliveInfected = 0;
    private static int rage = 0;
    private static int draftCharge = 0;
    private static int pendingOffers = 0;
    private static final List<BiohazardCardId> ownedCards = new ArrayList<>();
    private static byte crisisType = 0;
    private static int crisisSeconds = 0;
    private static boolean canAwakenHunter = false;
    private static int personalTimerSeconds = 0;
    private static int respawnDurationSeconds;
    private static boolean blackoutPulse = false;
    private static int moralePct = 100;
    private static byte scaleTier = 0;
    private static int draftSlots;
    private static BioStrain strain;
    private static boolean mother;
    private static int strainSeconds;
    private static int growthXp;
    private static final BioHumanSkill[] HUMAN_SKILLS = BioHumanSkill.values();
    private static BioHumanSkill humanSkill;
    private static BiohazardPayloads.HumanContact nearestHuman;

    public static BiohazardPayloads.HumanContact nearestHuman() { return nearestHuman; }
    private static long transformationEnd;

    private static @Nullable BiohazardPayloads.BioDraftOfferS2CPayload currentOffer = null;
    private static final List<BiohazardPayloads.ZoneEntry> zoneMarkers = new CopyOnWriteArrayList<>();
    private static final List<TracerFx> tracers = new CopyOnWriteArrayList<>();
    private static final List<ShellFx> shells = new CopyOnWriteArrayList<>();
    private static final List<DamagePopup> popups = new CopyOnWriteArrayList<>();
    private static final List<EventFeedEntry> eventFeed = new CopyOnWriteArrayList<>();
    private static final List<HurtIndicator> hurtIndicators = new CopyOnWriteArrayList<>();

    private static byte lastHitFlags = 0;
    private static int lastHitDamage;
    private static long lastHitMarkerMs = 0L;
    private static int targetEntityId = -1;
    private static String targetName = "";
    private static int targetHp = 0;
    private static int targetMaxHp = 20;
    private static int targetShields = 0;
    private static long targetBarExpireMs = 0L;

    private static long localLastFireClientMs = 0L;

    private BiohazardClientState() {}

    public static void installBridges() {
        BioClientStateBridge.setClientReader(new BioClientStateBridge.Reader() {
            @Override public boolean canAwakenHunter() { return active && canAwakenHunter; }
            @Override public boolean hasCard(BiohazardCardId card) { return ownedCards.contains(card); }
            @Override public boolean isEvolved() { return rage >= 100; }
            @Override public BioStrain strain() { return strain; }
            @Override public BioHumanSkill humanSkill() { return humanSkill; }
            @Override public boolean isBioModeActive() { return active; }
        });

        BioGunClientBridge.setDryFireHandler((player, spec) -> BioGunAudioClient.playDryFire());

        BioGunClientBridge.setHandler((player, spec, isReload) -> {
            if (BreachClient.active()) return;
            if (isReload) {
                ClientPlayNetworking.send(new BiohazardPayloads.BioGunActionC2SPayload(
                        BiohazardPayloads.BioGunActionC2SPayload.ACTION_RELOAD,
                        player.getYRot(), player.getXRot()));
                return;
            }
            BioGunClientBridge.requestFire(player, spec, BioGunClientAnimState.localAdsProgress() >= 0.55F);
        });

        BioGunClientBridge.setFireHandler((player, spec, ads) -> {
            if (BreachClient.active()) return;
            long now = System.currentTimeMillis();
            long minMs = Math.max(45L, (spec.fireIntervalTicks * 50L) - 18L);
            if (now - localLastFireClientMs < minMs) {
                return;
            }
            localLastFireClientMs = now;
            if (player.isSprinting()) {
                player.setSprinting(false);
            }
            ClientPlayNetworking.send(new BiohazardPayloads.BioGunActionC2SPayload(
                    ads ? BiohazardPayloads.BioGunActionC2SPayload.ACTION_FIRE_ADS : BiohazardPayloads.BioGunActionC2SPayload.ACTION_FIRE,
                    player.getYRot(), player.getXRot()));
            // 本地即时预测动画与开火声效，消除网络往返迟滞
            BioGunClientAnimState.onShot(player.getUUID(), spec, true);
            BioGunAudioClient.playGunshot(spec, player.getEyePosition(1.0F), true);
            ItemStack main = player.getMainHandItem();
            if (!spec.hasInfiniteClip() && main.getItem() instanceof BioGunItem bg && bg.spec() == spec) {
                int ammoAfter = BioGunItem.getAmmo(main, spec) - 1;
                if (ammoAfter == Math.max(2, spec.magSize / 4) || ammoAfter == 1) {
                    BioGunAudioClient.playLowAmmoTick();
                }
            }
        });
    }

    public static void handleLeftClickFire(Player player, ItemStack stack, BioGunItem gunItem, boolean initialClick) {
        if (BreachClient.active()) {
            BreachClient.fire(initialClick);
            return;
        }
        BiohazardGunSpec spec = gunItem.spec();
        if (player.getCooldowns().isOnCooldown(gunItem)) {
            if (initialClick) {
                BioGunAudioClient.playDryFire();
            }
            return;
        }
        if (!spec.hasInfiniteClip() && BioGunItem.getAmmo(stack, spec) <= 0) {
            if (initialClick) {
                BioGunAudioClient.playDryFire();
            }
            BioGunClientBridge.requestReload(player, spec);
            return;
        }
        BioGunClientBridge.requestFire(player, spec, BioGunClientAnimState.localAdsProgress() >= 0.55F);
    }

    public static void onStateSync(BiohazardPayloads.BioStateSyncS2CPayload pkt) {
        active = pkt.active();
        phase = pkt.phase();
        aliveHumans = pkt.aliveHumans();
        aliveHunters = pkt.aliveHunters();
        aliveInfected = pkt.aliveInfected();
        rage = pkt.rage();
        draftCharge = pkt.draftCharge();
        pendingOffers = pkt.pendingOffers();
        ownedCards.clear();
        BiohazardCardId[] all = BiohazardCardId.values();
        if (pkt.ownedCards() != null) {
            for (byte idx : pkt.ownedCards()) {
                int i = idx & 0xFF;
                if (i < all.length) {
                    ownedCards.add(all[i]);
                }
            }
        }
        crisisType = pkt.crisisType();
        crisisSeconds = pkt.crisisSeconds();
        canAwakenHunter = pkt.canAwakenHunter();
        personalTimerSeconds = pkt.personalTimerSeconds();
        // 个人计时也用于潜伏期，仅对战阶段的正数表示服务端安排了复活。
        if (active && (phase == 2 || phase == 3) && personalTimerSeconds > 0) {
            respawnDurationSeconds = Math.max(respawnDurationSeconds, personalTimerSeconds);
        } else {
            respawnDurationSeconds = 0;
        }
        blackoutPulse = pkt.blackoutPulse();
        moralePct = Math.max(100, pkt.moralePct());
        scaleTier = pkt.scaleTier();
        draftSlots = pkt.draftSlots();
        strain = active ? BioStrain.byId(pkt.strainId()) : null;
        mother = pkt.mother();
        strainSeconds = active ? pkt.strainSeconds() : 0;
        growthXp = active ? pkt.growthXp() : 0;
        nearestHuman = active ? pkt.nearestHuman() : null;
        int skill = pkt.humanSkillId();
        humanSkill = active && skill >= 0 && skill < HUMAN_SKILLS.length ? HUMAN_SKILLS[skill] : null;
        var world = Minecraft.getInstance().level;
        transformationEnd = active && world != null && pkt.transformationTicks() > 0
                ? world.getGameTime() + pkt.transformationTicks() : 0;
        if (!active) {
            currentOffer = null;
            zoneMarkers.clear();
        }
    }

    public static void onDraftOffer(BiohazardPayloads.BioDraftOfferS2CPayload pkt) {
        currentOffer = pkt;
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof BiohazardDraftScreen ds) {
            ds.updateOffer(pkt);
        }
    }

    public static void clearDraftOffer() {
        currentOffer = null;
    }

    public static void onZoneMarkers(BiohazardPayloads.BioZoneMarkerS2CPayload pkt) {
        zoneMarkers.clear();
        if (pkt.zones() != null) {
            zoneMarkers.addAll(pkt.zones());
        }
    }

    public static void onGunShotFx(BiohazardPayloads.BioGunShotFxS2CPayload pkt) {
        if (BreachClient.active()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        BiohazardGunSpec[] specs = BiohazardGunSpec.values();
        BiohazardGunSpec spec = specs[Math.max(0, Math.min(specs.length - 1, pkt.gunOrdinal() & 0xFF))];
        Vec3 origin = new Vec3(pkt.sx(), pkt.sy(), pkt.sz());

        Entity shooter = mc.level.getEntity(pkt.shooterId());
        boolean isSelf = mc.player != null && shooter != null && shooter.getUUID().equals(mc.player.getUUID());
        if (shooter != null && !isSelf) {
            BioGunClientAnimState.onShot(shooter.getUUID(), spec, false);
        }
        boolean alreadyPlayedLocal = isSelf && (System.currentTimeMillis() - localLastFireClientMs) < 450L;
        if (!alreadyPlayedLocal) {
            BioGunAudioClient.playGunshot(spec, origin, isSelf);
        }

        if (shooter != null) {
            Vec3 right = Vec3.directionFromRotation(0.0F, shooter.getYRot() + 90.0F).scale(0.18D);
            Vec3 ejectOrigin = origin.add(right).add(0.0D, -0.05D, 0.0D);
            Vec3 ejectVel = right.scale(0.85D).add(0.0D, 0.16D, 0.0D);
            float spin = (System.nanoTime() % 628L) * 0.01F;
            shells.add(new ShellFx(ejectOrigin, ejectVel, shooter.getY() + 0.04D, spin, System.currentTimeMillis()));
            mc.level.addParticle(ParticleTypes.SMOKE, origin.x, origin.y + 0.02D, origin.z, 0.0D, 0.015D, 0.0D);
            if (!isSelf || !mc.options.getCameraType().isFirstPerson()) {
                Vec3 fwd = shooter.getViewVector(1.0F).normalize().scale(0.55D);
                mc.level.addParticle(TMMParticles.GUNSHOT,
                        origin.x + fwd.x, origin.y + fwd.y, origin.z + fwd.z,
                        0.0D, 0.0D, 0.0D);
            }
        }

        long now = System.currentTimeMillis();
        for (BiohazardPayloads.TraceSegment seg : pkt.traces()) {
            Vec3 end = new Vec3(seg.ex(), seg.ey(), seg.ez());
            tracers.add(new TracerFx(origin, end, seg.hitKind(), now, 110L));
            if (seg.hitKind() == BiohazardPayloads.BioGunShotFxS2CPayload.HIT_WALL) {
                mc.level.addParticle(ParticleTypes.SMOKE, end.x, end.y, end.z, 0.0D, 0.02D, 0.0D);
                mc.level.addParticle(ParticleTypes.ELECTRIC_SPARK, end.x, end.y, end.z, 0.0D, 0.03D, 0.0D);
            } else if (seg.hitKind() == BiohazardPayloads.BioGunShotFxS2CPayload.HIT_PLASMA
                    || seg.hitKind() == BiohazardPayloads.BioGunShotFxS2CPayload.HIT_RAIL) {
                for (int i = 0; i < 4; i++) {
                    mc.level.addParticle(ParticleTypes.ELECTRIC_SPARK, end.x, end.y, end.z,
                            (mc.level.random.nextDouble() - 0.5D) * 0.22D,
                            0.10D,
                            (mc.level.random.nextDouble() - 0.5D) * 0.22D);
                }
            } else if (seg.hitKind() == BiohazardPayloads.BioGunShotFxS2CPayload.HIT_HEADSHOT) {
                for (int i = 0; i < 4; i++) {
                    mc.level.addParticle(ParticleTypes.CRIT, end.x, end.y, end.z,
                            (mc.level.random.nextDouble() - 0.5D) * 0.25D,
                            0.12D,
                            (mc.level.random.nextDouble() - 0.5D) * 0.25D);
                }
            }
        }
    }

    public static void onReloadState(BiohazardPayloads.BioReloadStateS2CPayload pkt) {
        if (BreachClient.active()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        BiohazardGunSpec[] specs = BiohazardGunSpec.values();
        BiohazardGunSpec spec = specs[Math.max(0, Math.min(specs.length - 1, pkt.gunOrdinal() & 0xFF))];
        Entity e = mc.level.getEntity(pkt.playerId());
        if (e != null) {
            BioGunClientAnimState.onReload(e.getUUID(), spec, pkt.reloadTicks());
            BioGunAudioClient.playReload(spec, e.position(), false, e == mc.player);
        }
    }

    public static void onHitFeedback(BiohazardPayloads.BioHitFeedbackS2CPayload pkt) {
        if (!active || pkt.damage() <= 0) return;
        long now = System.currentTimeMillis();
        // 同一目标短时间多段命中合并，保留爆头、破盾等高优先级反馈。
        int total = pkt.damage();
        byte flags = pkt.flags();
        long start = now;
        for (int i = popups.size() - 1; i >= 0; i--) {
            DamagePopup old = popups.get(i);
            if (old.targetId != pkt.targetId() || now - old.spawnMs >= 90L) continue;
            total += old.damage;
            flags |= old.flags;
            start = old.spawnMs;
            popups.remove(i);
            break;
        }
        lastHitFlags = flags;
        lastHitDamage = total;
        lastHitMarkerMs = now;
        boolean headshot = (pkt.flags() & BiohazardPayloads.BioHitFeedbackS2CPayload.FLAG_HEADSHOT) != 0;
        boolean shieldBreak = (pkt.flags() & BiohazardPayloads.BioHitFeedbackS2CPayload.FLAG_SHIELD_BREAK) != 0;
        boolean kill = (pkt.flags() & BiohazardPayloads.BioHitFeedbackS2CPayload.FLAG_KILL) != 0;
        boolean permKill = (pkt.flags() & BiohazardPayloads.BioHitFeedbackS2CPayload.FLAG_PERM_KILL) != 0;
        if (total == pkt.damage() || headshot || shieldBreak) {
            BioGunAudioClient.playHit(headshot, shieldBreak, pkt.flags());
        }
        if (kill) {
            BioGunAudioClient.playKillConfirm(permKill);
        }

        if (kill || pkt.remainingHp() <= 0) {
            clearTargetBar();
        } else {
            Minecraft mc = Minecraft.getInstance();
            String name = "Target";
            if (mc.level != null) {
                Entity e = mc.level.getEntity(pkt.targetId());
                if (e instanceof Player p) {
                    name = p.getScoreboardName();
                }
            }
            targetEntityId = pkt.targetId();
            targetName = name;
            targetHp = pkt.remainingHp();
            targetMaxHp = Math.max(1, pkt.maxHp());
            targetShields = pkt.remainingShields();
            targetBarExpireMs = now + 2600L;
        }

        double angle = ((popups.size() * 2.39996D) + (now % 100L) * 0.031D);
        double spd = 0.28D;
        if (popups.size() >= 24) popups.removeFirst();
        popups.add(new DamagePopup(pkt.targetId(), new Vec3(pkt.x(), pkt.y(), pkt.z()), total, flags,
                Math.cos(angle) * spd, Math.sin(angle) * spd, start));
    }

    public static void onTacticalCue(BiohazardPayloads.BioTacticalCueS2CPayload pkt) {
        long now = System.currentTimeMillis();
        if (pkt.cueKind() == BiohazardPayloads.BioTacticalCueS2CPayload.KIND_HURT_DIR) {
            hurtIndicators.add(new HurtIndicator(pkt.x(), pkt.z(), "S".equals(pkt.target()), now));
            while (hurtIndicators.size() > 8) {
                hurtIndicators.removeFirst();
            }
            return;
        }
        eventFeed.add(new EventFeedEntry(pkt.cueKind(), pkt.value(), pkt.actor(), pkt.target(), now));
        while (eventFeed.size() > 5) {
            eventFeed.removeFirst();
        }
    }

    public static void requestWeaponInspect() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (mc.player.getMainHandItem().getItem() instanceof BioGunItem) {
            BioGunClientAnimState.triggerInspect(mc.player.getUUID());
        }
    }

    public static void requestManualReload() {
        if (BreachClient.active()) {
            BreachClient.reload();
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        ItemStack stack = mc.player.getMainHandItem();
        if (stack.getItem() instanceof BioGunItem gunItem && !gunItem.spec().hasInfiniteClip()) {
            BioGunClientBridge.requestReload(mc.player, gunItem.spec());
        }
    }

    public static void tickPrune() {
        long now = System.currentTimeMillis();
        pruneList(tracers, t -> now - t.spawnMs > t.lifeMs);
        pruneList(shells, s -> now - s.spawnMs > 800L);
        pruneList(popups, p -> now - p.spawnMs > 900L);
        pruneList(eventFeed, e -> now - e.spawnMs() > 5500L);
        pruneList(hurtIndicators, h -> now - h.spawnMs() > 950L);
    }

    private static <T> void pruneList(List<T> list, java.util.function.Predicate<T> expired) {
        if (list.isEmpty()) return;
        List<T> dead = new ArrayList<>();
        for (T item : list) {
            if (expired.test(item)) dead.add(item);
        }
        if (!dead.isEmpty()) list.removeAll(dead);
    }

    public static void reset() {
        active = false;
        phase = 0;
        aliveHumans = 0;
        aliveHunters = 0;
        aliveInfected = 0;
        rage = 0;
        draftCharge = 0;
        pendingOffers = 0;
        ownedCards.clear();
        crisisType = 0;
        crisisSeconds = 0;
        canAwakenHunter = false;
        personalTimerSeconds = 0;
        respawnDurationSeconds = 0;
        blackoutPulse = false;
        moralePct = 100;
        scaleTier = 0;
        draftSlots = 0;
        strain = null;
        mother = false;
        strainSeconds = 0;
        growthXp = 0;
        humanSkill = null;
        nearestHuman = null;
        transformationEnd = 0;
        currentOffer = null;
        zoneMarkers.clear();
        tracers.clear();
        shells.clear();
        popups.clear();
        eventFeed.clear();
        hurtIndicators.clear();
        targetEntityId = -1;
        targetBarExpireMs = 0L;
        lastHitMarkerMs = 0L;
        lastHitDamage = 0;
        lastHitFlags = 0;
        BioGunClientAnimState.clear();
    }

    public static void clearTargetBar() {
        targetEntityId = -1;
        targetBarExpireMs = 0L;
    }

    public static boolean isActive() { return active && !BreachClient.active(); }
    public static byte phase() { return phase; }
    public static int aliveHumans() { return aliveHumans; }
    public static int aliveHunters() { return aliveHunters; }
    public static int aliveInfected() { return aliveInfected; }
    public static int rage() { return rage; }
    public static int draftCharge() { return draftCharge; }
    public static int pendingOffers() { return pendingOffers; }
    public static List<BiohazardCardId> ownedCards() { return ownedCards; }
    public static byte crisisType() { return crisisType; }
    public static int crisisSeconds() { return crisisSeconds; }
    public static boolean canAwakenHunter() { return canAwakenHunter; }
    public static int personalTimerSeconds() { return personalTimerSeconds; }
    public static int respawnDurationSeconds() { return respawnDurationSeconds; }
    public static boolean isBlackoutPulse() { return blackoutPulse; }
    public static int moralePct() { return moralePct; }
    public static byte scaleTier() { return scaleTier; }
    public static int draftSlots() { return draftSlots; }
    public static BioStrain strain() { return strain; }
    public static boolean mother() { return mother; }
    public static int strainSeconds() { return strainSeconds; }
    public static int growthXp() { return growthXp; }
    public static BioHumanSkill humanSkill() { return humanSkill; }
    public static int transformationTicks() {
        var world = Minecraft.getInstance().level;
        return !active || world == null ? 0 : (int) Math.max(0, transformationEnd - world.getGameTime());
    }
    public static boolean isTransforming() { return transformationTicks() > 0; }
    public static long lastLocalFireClientMs() { return localLastFireClientMs; }
    public static @Nullable BiohazardPayloads.BioDraftOfferS2CPayload currentOffer() { return currentOffer; }
    public static List<BiohazardPayloads.ZoneEntry> zoneMarkers() { return zoneMarkers; }
    public static List<TracerFx> tracers() { return tracers; }
    public static List<ShellFx> shells() { return shells; }
    public static List<DamagePopup> popups() { return popups; }
    public static List<EventFeedEntry> eventFeed() { return eventFeed; }
    public static List<HurtIndicator> hurtIndicators() { return hurtIndicators; }
    public static byte lastHitFlags() { return lastHitFlags; }
    public static int lastHitDamage() { return lastHitDamage; }
    public static long lastHitMarkerMs() { return lastHitMarkerMs; }
    public static int targetEntityId() { return targetEntityId; }
    public static String targetName() { return targetName; }
    public static int targetHp() { return targetHp; }
    public static int targetMaxHp() { return targetMaxHp; }
    public static int targetShields() { return targetShields; }
    public static long targetBarExpireMs() { return targetBarExpireMs; }
}
