package org.agmas.noellesroles.game.modes.biohazard.client;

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
        public final long spawnMs;

        ShellFx(Vec3 origin, Vec3 vel, long spawnMs) {
            this.origin = origin;
            this.vel = vel;
            this.spawnMs = spawnMs;
        }
    }

    public static final class DamagePopup {
        public final Vec3 pos;
        public final int damage;
        public final byte flags;
        public final long spawnMs;

        DamagePopup(Vec3 pos, int damage, byte flags, long spawnMs) {
            this.pos = pos;
            this.damage = damage;
            this.flags = flags;
            this.spawnMs = spawnMs;
        }
    }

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
    private static boolean blackoutPulse = false;
    private static int moralePct = 100;
    private static byte scaleTier = 0;

    private static @Nullable BiohazardPayloads.BioDraftOfferS2CPayload currentOffer = null;
    private static final List<BiohazardPayloads.ZoneEntry> zoneMarkers = new CopyOnWriteArrayList<>();
    private static final List<TracerFx> tracers = new CopyOnWriteArrayList<>();
    private static final List<ShellFx> shells = new CopyOnWriteArrayList<>();
    private static final List<DamagePopup> popups = new CopyOnWriteArrayList<>();

    private static byte lastHitFlags = 0;
    private static long lastHitMarkerMs = 0L;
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
            @Override public boolean isBioModeActive() { return active; }
        });

        BioGunClientBridge.setHandler((player, spec, isReload) -> {
            if (isReload) {
                ClientPlayNetworking.send(new BiohazardPayloads.BioGunActionC2SPayload(
                        BiohazardPayloads.BioGunActionC2SPayload.ACTION_RELOAD,
                        player.getYRot(), player.getXRot()));
                return;
            }
            long now = System.currentTimeMillis();
            long minMs = Math.max(45L, (spec.fireIntervalTicks * 50L) - 18L);
            if (now - localLastFireClientMs < minMs) {
                return;
            }
            localLastFireClientMs = now;
            ClientPlayNetworking.send(new BiohazardPayloads.BioGunActionC2SPayload(
                    BiohazardPayloads.BioGunActionC2SPayload.ACTION_FIRE,
                    player.getYRot(), player.getXRot()));
            // 本地即时预测动画与空弹壳，消除网络往返迟滞感
            BioGunClientAnimState.onShot(player.getUUID(), spec, true);
        });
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
        blackoutPulse = pkt.blackoutPulse();
        moralePct = Math.max(100, pkt.moralePct());
        scaleTier = pkt.scaleTier();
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
        BioGunAudioClient.playGunshot(spec, origin, isSelf);

        if (shooter != null) {
            Vec3 right = Vec3.directionFromRotation(0.0F, shooter.getYRot() + 90.0F).scale(0.18D);
            Vec3 ejectOrigin = origin.add(right).add(0.0D, -0.05D, 0.0D);
            Vec3 ejectVel = right.scale(0.8D).add(0.0D, 0.14D, 0.0D);
            shells.add(new ShellFx(ejectOrigin, ejectVel, System.currentTimeMillis()));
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
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        BiohazardGunSpec[] specs = BiohazardGunSpec.values();
        BiohazardGunSpec spec = specs[Math.max(0, Math.min(specs.length - 1, pkt.gunOrdinal() & 0xFF))];
        Entity e = mc.level.getEntity(pkt.playerId());
        if (e != null) {
            BioGunClientAnimState.onReload(e.getUUID(), spec, pkt.reloadTicks());
            BioGunAudioClient.playReload(spec, e.position(), false);
        }
    }

    public static void onHitFeedback(BiohazardPayloads.BioHitFeedbackS2CPayload pkt) {
        long now = System.currentTimeMillis();
        lastHitFlags = pkt.flags();
        lastHitMarkerMs = now;
        boolean headshot = (pkt.flags() & BiohazardPayloads.BioHitFeedbackS2CPayload.FLAG_HEADSHOT) != 0;
        boolean shieldBreak = (pkt.flags() & BiohazardPayloads.BioHitFeedbackS2CPayload.FLAG_SHIELD_BREAK) != 0;
        BioGunAudioClient.playHit(headshot, shieldBreak);

        Minecraft mc = Minecraft.getInstance();
        String name = "Target";
        if (mc.level != null) {
            Entity e = mc.level.getEntity(pkt.targetId());
            if (e instanceof Player p) {
                name = p.getScoreboardName();
            }
        }
        targetName = name;
        targetHp = pkt.remainingHp();
        targetMaxHp = Math.max(1, pkt.maxHp());
        targetShields = pkt.remainingShields();
        targetBarExpireMs = now + 2600L;

        popups.add(new DamagePopup(new Vec3(pkt.x(), pkt.y(), pkt.z()), pkt.damage(), pkt.flags(), now));
    }

    public static void requestManualReload() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !active) return;
        ItemStack stack = mc.player.getMainHandItem();
        if (stack.getItem() instanceof BioGunItem gunItem && !gunItem.spec().hasInfiniteClip()) {
            BioGunClientBridge.requestReload(mc.player, gunItem.spec());
        }
    }

    public static void tickPrune() {
        long now = System.currentTimeMillis();
        pruneList(tracers, t -> now - t.spawnMs > t.lifeMs);
        pruneList(shells, s -> now - s.spawnMs > 550L);
        pruneList(popups, p -> now - p.spawnMs > 900L);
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
        blackoutPulse = false;
        moralePct = 100;
        scaleTier = 0;
        currentOffer = null;
        zoneMarkers.clear();
        tracers.clear();
        shells.clear();
        popups.clear();
        targetBarExpireMs = 0L;
        lastHitMarkerMs = 0L;
        BioGunClientAnimState.clear();
    }

    public static boolean isActive() { return active; }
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
    public static boolean isBlackoutPulse() { return blackoutPulse; }
    public static int moralePct() { return moralePct; }
    public static byte scaleTier() { return scaleTier; }
    public static long lastLocalFireClientMs() { return localLastFireClientMs; }
    public static @Nullable BiohazardPayloads.BioDraftOfferS2CPayload currentOffer() { return currentOffer; }
    public static List<BiohazardPayloads.ZoneEntry> zoneMarkers() { return zoneMarkers; }
    public static List<TracerFx> tracers() { return tracers; }
    public static List<ShellFx> shells() { return shells; }
    public static List<DamagePopup> popups() { return popups; }
    public static byte lastHitFlags() { return lastHitFlags; }
    public static long lastHitMarkerMs() { return lastHitMarkerMs; }
    public static String targetName() { return targetName; }
    public static int targetHp() { return targetHp; }
    public static int targetMaxHp() { return targetMaxHp; }
    public static int targetShields() { return targetShields; }
    public static long targetBarExpireMs() { return targetBarExpireMs; }
}
