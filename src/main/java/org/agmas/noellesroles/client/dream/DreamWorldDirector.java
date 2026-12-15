package org.agmas.noellesroles.client.dream;

import com.mojang.authlib.GameProfile;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMSounds;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.effects.DreamHallucinationAudio;
import org.agmas.noellesroles.content.effects.TrueDreamPolicy;
import org.agmas.noellesroles.packet.TrueDreamActionC2SPacket;
import org.agmas.noellesroles.voice.client.DreamerVoiceClientManager;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 客户端梦境剧场导演：编排打乱的 AI 乘客、破绽演员识破、刺激反馈、凶案与动摇切镜/深渊。
 */
@Environment(EnvType.CLIENT)
public final class DreamWorldDirector {
    private static final int TARGET_WANDERERS = 4;
    private static final int LINE_COUNT = 12;

    private record IdentityTemplate(
            GameProfile profile,
            UUID skinSourceUuid,
            PlayerSkin fallbackSkin,
            Component disguisedName
    ) {
    }

    private int echoCooldown = 115;
    private GameProfile pursuerProfile;
    private PlayerSkin pursuerSkin;
    private boolean echoOnly;
    private final List<DreamActor> actors = new ArrayList<>();
    private final List<IdentityTemplate> identityPool = new ArrayList<>();
    private final RandomSource rng;
    final DreamDoors doors;
    private int nextUseTick;

    private int elapsedTicks;
    private int identityCursor;

    private int vanishCooldown;
    private int messengerCooldown;
    private int murderCooldown;
    private int murderCount;
    private int sceneShiftCooldown;
    private int abyssCooldown;
    private int voiceHallucinationCooldown;
    private int apparitionCooldown;

    private int shiftWindupTicks;
    private int tremorPulseTicks;
    private int murderFlashTicks;
    private int abyssActiveTicks;
    private Vec3 preAbyssAnchor = Vec3.ZERO;

    public DreamWorldDirector(Minecraft mc, long seed) {
        this.rng = RandomSource.create(seed);
        this.doors = new DreamDoors(mc.level);
        buildIdentityPool(mc);

        this.vanishCooldown = 240 + rng.nextInt(101);
        this.messengerCooldown = 110 + rng.nextInt(61);
        this.murderCooldown = 360 + rng.nextInt(121);
        this.sceneShiftCooldown = 620 + rng.nextInt(161);
        this.abyssCooldown = 960 + rng.nextInt(201);
        this.voiceHallucinationCooldown = 180 + rng.nextInt(81);
        this.apparitionCooldown = 290 + rng.nextInt(91);
    }

    boolean beginUse() {
        if (elapsedTicks < nextUseTick) {
            return false;
        }
        nextUseTick = elapsedTicks + 5;
        return true;
    }

    void close() {
        stopPlayback();
        actors.clear();
        doors.restore();
    }

    boolean playingMemory() {
        DreamMemories memory = TrueDreamClient.memories();
        return memory != null && memory.playing();
    }

    void stopPlayback() {
        if (playingMemory()) {
            TrueDreamClient.memories().stop();
            actors.clear();
        }
    }

    void interruptScene(DreamWalker walker) {
        stopPlayback();
        if (walker.isAbyssPlunging()) walker.recoverFromAbyss(preAbyssAnchor);
        shiftWindupTicks = abyssActiveTicks = tremorPulseTicks = murderFlashTicks = 0;
        actors.clear();
        doors.restore();
        DreamerVoiceClientManager.stopPlayback();
    }

    void rememberPursuer(Minecraft mc, UUID id, @Nullable DreamWorldDirector previous) {
        PlayerInfo info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(id);
        boolean same = previous != null && previous.pursuerProfile != null && id.equals(previous.pursuerProfile.getId());
        pursuerProfile = info != null ? info.getProfile() : same ? previous.pursuerProfile : new GameProfile(id, "Pursuer");
        pursuerSkin = info != null ? info.getSkin() : same ? previous.pursuerSkin : DefaultPlayerSkin.get(id);
    }

    void beginHunt(Minecraft mc, DreamWalker walker) {
        interruptScene(walker);
        placePursuer(mc, walker);
    }

    private void placePursuer(Minecraft mc, DreamWalker walker) {
        Vec3 forward = Vec3.directionFromRotation(0, walker.getInterpolatedYaw(1));
        Vec3 spot = findWalkableSpot(mc.level, walker.position(), 3, 7, true, forward);
        if (spot == null) spot = findWalkableSpot(mc.level, walker.position(), 1.7, 4, true, forward);
        if (spot == null) return;
        float yaw = (float) Math.toDegrees(Math.atan2(walker.getZ() - spot.z, walker.getX() - spot.x)) - 90F;
        actors.add(spawnActor(mc, mc.level, DreamActor.RoleBehavior.PURSUER, DreamActor.FlawKind.NONE,
                spot, yaw, ItemStack.EMPTY, TrueDreamPolicy.HUNT_TICKS + 20));
    }

    void tickHunt(DreamWalker walker) {
        if (actors.isEmpty() && walker.tickCount % 10 == 0) placePursuer(Minecraft.getInstance(), walker);
        for (DreamActor actor : actors) actor.tickActor(walker.getInterpolatedEyePos(1), rng);
        actors.removeIf(DreamActor::isPendingRemoval);
    }

    public List<DreamActor> getActors() {
        return this.actors;
    }

    public void tick(Minecraft mc, DreamWalker walker, boolean shattering) {
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        this.elapsedTicks++;
        doors.tick();
        if (playingMemory()) {
            if (shiftWindupTicks > 0) shiftWindupTicks--;
            if (shattering || !TrueDreamClient.memories().advance(level, walker, actors)) {
                stopPlayback();
                shiftWindupTicks = 0;
            }
            return;
        }
        if (this.tremorPulseTicks > 0) {
            this.tremorPulseTicks--;
        }
        if (this.murderFlashTicks > 0) {
            this.murderFlashTicks--;
        }

        Vec3 camPos = walker.getInterpolatedEyePos(1.0F);
        Vec3 viewDir = Vec3.directionFromRotation(0.0F, walker.getInterpolatedYaw(1.0F));
        Vec3 lookDir = Vec3.directionFromRotation(walker.getInterpolatedPitch(1.0F), walker.getInterpolatedYaw(1.0F));

        tickActors(mc, level, walker, camPos, lookDir, viewDir);
        if (shattering) {
            this.shiftWindupTicks = 0;
            if (walker.isAbyssPlunging()) {
                walker.recoverFromAbyss(this.preAbyssAnchor);
            }
            return;
        }

        if (walker.isAbyssPlunging() || this.abyssActiveTicks > 0) {
            tickAbyssEvent(level, walker);
            return;
        }

        maintainWanderers(mc, level, walker, viewDir);
        if (walker.seated()) {
            shiftWindupTicks = 0;
            echoOnly = false;
            return;
        }
        if (this.shiftWindupTicks > 0) {
            tickSceneShiftEvent(level, walker, camPos, viewDir);
            return;
        }
        tickVanishEvent(level, camPos, viewDir);
        tickMessengerEvent(mc, level, walker, camPos, viewDir);
        tickVoiceHallucinationEvent(walker, camPos, viewDir);
        tickApparitionEvent(mc, level, walker, camPos, viewDir);
        if (this.actors.stream().anyMatch(actor -> actor.getBehavior() == DreamActor.RoleBehavior.MURDER_KILLER)) {
            return;
        }
        DreamMemories memory = TrueDreamClient.memories();
        if (!TrueDreamClient.showingReality() && memory != null && --echoCooldown <= 0) {
            if (memory.ready(level)) {
                echoCooldown = 120;
                echoOnly = true;
                shiftWindupTicks = 14;
                return;
            }
            echoCooldown = 20;
        }
        tickSceneShiftEvent(level, walker, camPos, viewDir);
        if (this.shiftWindupTicks == 0) {
            tickAbyssTrigger(level, walker);
            if (this.abyssActiveTicks == 0) {
                tickMurderEvent(level, walker, viewDir);
            }
        }
    }

    /**
     * 玩家尝试点击/右键识破眼前的「梦中破绽」，成功命中可击碎幻象并大幅缩短梦境时间。
     */
    public boolean trySpotFlaw(Minecraft mc, DreamWalker walker, Vec3 eyePos, Vec3 lookDir) {
        if (mc.level == null) {
            return false;
        }
        Vec3 end = mc.level.clip(new ClipContext(eyePos, eyePos.add(lookDir.scale(5.2D)),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, walker)).getLocation();
        DreamActor best = null;
        double bestDistSqr = Double.MAX_VALUE;
        for (DreamActor actor : this.actors) {
            AABB box = actor.getBoundingBox().inflate(0.38D);
            Optional<Vec3> hit = box.clip(eyePos, end);
            if (hit.isPresent()) {
                double d2 = hit.get().distanceToSqr(eyePos);
                if (d2 < bestDistSqr) {
                    bestDistSqr = d2;
                    best = actor;
                }
            }
        }
        if (best == null || !best.isDreamFlaw()) {
            return false;
        }

        Vec3 center = best.position().add(0.0D, 1.05D, 0.0D);
        this.actors.remove(best);
        for (int i = 0; i < 24; i++) {
            DreamParticles.add(mc.level, i % 2 == 0 ? ParticleTypes.END_ROD : ParticleTypes.ENCHANT,
                    center.x + (rng.nextDouble() - 0.5D) * 0.9D,
                    center.y + (rng.nextDouble() - 0.5D) * 1.1D,
                    center.z + (rng.nextDouble() - 0.5D) * 0.9D,
                    (rng.nextDouble() - 0.5D) * 0.12D,
                    rng.nextDouble() * 0.14D,
                    (rng.nextDouble() - 0.5D) * 0.12D);
        }
        TrueDreamClient.playDreamSound(SoundEvents.GLASS_BREAK, center, 0.55F, 0.65F);
        TrueDreamClient.playDreamSound(SoundEvents.AMETHYST_BLOCK_CHIME, center, 0.65F, 1.35F);
        this.tremorPulseTicks = Math.max(this.tremorPulseTicks, 12);
        ClientPlayNetworking.send(new TrueDreamActionC2SPacket(
                TrueDreamActionC2SPacket.ACTION_FLAW_FOUND, 0, 0));
        return true;
    }

    private void tickActors(Minecraft mc, ClientLevel level, DreamWalker walker, Vec3 camPos, Vec3 lookDir, Vec3 viewDir) {
        Iterator<DreamActor> it = this.actors.iterator();
        while (it.hasNext()) {
            DreamActor actor = it.next();
            actor.tickActor(camPos, lookDir, this.rng);

            if (actor.consumeJustStartedDissolving()) {
                DreamerVoiceClientManager.fadeOutActivePlayback();
                spawnPoof(level, actor.position().add(0.0D, 1.0D, 0.0D), 12);
                this.tremorPulseTicks = Math.max(this.tremorPulseTicks, 8);
            }

            if (actor.getBehavior() == DreamActor.RoleBehavior.MURDER_KILLER && !actor.hasExecutedMurder()) {
                if (actor.tryExecuteMurderStep()) {
                    onMurderExecuted(level, actor, camPos, viewDir);
                }
            }

            if (actor.position().distanceToSqr(walker.position()) > 34.0D * 34.0D) {
                actor.markRemovedFromDream();
            }
            if (actor.isPendingRemoval()) {
                it.remove();
            }
        }
    }

    private void onMurderExecuted(ClientLevel level, DreamActor killer, Vec3 camPos, Vec3 viewDir) {
        Vec3 pos = killer.position();
        boolean revolver = killer.getMainHandItem().is(TMMItems.REVOLVER);
        if (revolver) {
            TrueDreamClient.playDreamSound(TMMSounds.ITEM_REVOLVER_SHOOT, pos, 0.72F, 0.95F);
            for (int i = 0; i < 12; i++) {
                DreamParticles.add(level, ParticleTypes.SMOKE,
                        pos.x + (rng.nextDouble() - 0.5D) * 0.4D,
                        pos.y + 1.35D,
                        pos.z + (rng.nextDouble() - 0.5D) * 0.4D,
                        0.0D, 0.02D, 0.0D);
            }
        } else {
            TrueDreamClient.playDreamSound(TMMSounds.ITEM_KNIFE_STAB, pos, 0.75F, 0.9F);
        }
        TrueDreamClient.playDreamSound(TMMSounds.UI_PIANO_STINGER, pos, 0.45F, 0.85F);
        TrueDreamClient.playDreamSound(SoundEvents.PLAYER_HURT, pos, 0.7F, 0.85F);

        for (int i = 0; i < 28; i++) {
            DreamParticles.add(level, DustParticleOptions.REDSTONE,
                    pos.x + (rng.nextDouble() - 0.5D) * 1.1D,
                    pos.y + 0.4D + rng.nextDouble() * 1.1D,
                    pos.z + (rng.nextDouble() - 0.5D) * 1.1D,
                    (rng.nextDouble() - 0.5D) * 0.14D,
                    rng.nextDouble() * 0.1D,
                    (rng.nextDouble() - 0.5D) * 0.14D);
        }
        this.murderFlashTicks = 20;
        this.tremorPulseTicks = Math.max(this.tremorPulseTicks, 14);

        Vec3 toKiller = pos.add(0.0D, 1.2D, 0.0D).subtract(camPos);
        if (toKiller.lengthSqr() <= 14.0D * 14.0D && toKiller.normalize().dot(viewDir) > 0.45D
                && level.clip(new ClipContext(camPos, camPos.add(toKiller), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, killer)).getType() == HitResult.Type.MISS) {
            if (TrueDreamClient.isWalking() && toKiller.lengthSqr() <= 36.0D) {
                ClientPlayNetworking.send(new TrueDreamActionC2SPacket(
                        TrueDreamActionC2SPacket.ACTION_STIMULUS_SEVERE, 0, 0));
            }
            if (rng.nextFloat() < 0.45F) {
                killer.triggerPlayerLunge();
            }
        }
    }

    private void maintainWanderers(Minecraft mc, ClientLevel level, DreamWalker walker, Vec3 viewDir) {
        int wanderCount = 0;
        int flawCount = 0;
        for (DreamActor actor : this.actors) {
            if (actor.getBehavior() == DreamActor.RoleBehavior.WANDER) {
                wanderCount++;
            }
            if (actor.isDreamFlaw()) {
                flawCount++;
            }
        }
        if (this.elapsedTicks < 60 || wanderCount >= TARGET_WANDERERS || this.elapsedTicks % 24 != 1) {
            return;
        }
        Vec3 side = new Vec3(-viewDir.z, 0, viewDir.x).scale(rng.nextBoolean() ? 1 : -1);
        Vec3 spot = findWalkableSpot(level, walker.position(), 4.5D, 12.0D, false,
                rng.nextBoolean() ? side : viewDir.reverse());
        if (spot != null && spot.subtract(walker.position()).normalize().dot(viewDir) > 0.58D) return;
        if (spot == null || this.actors.stream().anyMatch(actor -> actor.distanceToSqr(spot) < 2.25D)) {
            return;
        }
        ItemStack prop = switch (rng.nextInt(6)) {
            case 0 -> new ItemStack(TMMItems.KEY);
            case 1 -> new ItemStack(TMMItems.NOTE);
            default -> ItemStack.EMPTY;
        };
        DreamActor.FlawKind flaw = DreamActor.FlawKind.NONE;
        if (flawCount == 0 || (flawCount == 1 && rng.nextFloat() < 0.15F)) {
            flaw = switch (rng.nextInt(4)) {
                case 0 -> DreamActor.FlawKind.DOPPELGANGER;
                case 1 -> DreamActor.FlawKind.TWISTED_NECK;
                case 2 -> DreamActor.FlawKind.STARING;
                default -> DreamActor.FlawKind.TIME_GLITCH;
            };
        }

        int scene = flaw == DreamActor.FlawKind.NONE ? rng.nextInt(100) : 99;
        float yaw = rng.nextFloat() * 360F;
        if (scene < 24) {
            // 从过道另一端走向镜头附近，而不是正对墙冲刺。
            Vec3 toWalker = walker.position().subtract(spot);
            yaw = Math.round((Math.toDegrees(Math.atan2(toWalker.z, toWalker.x)) - 90D) / 90D) * 90F;
        }
        DreamActor actor = spawnActor(mc, level, DreamActor.RoleBehavior.WANDER, flaw, spot, yaw, prop,
                300 + rng.nextInt(181));
        actor.setMoveSpeed(0.079F + rng.nextFloat() * 0.036F);
        if (scene < 7) {
            actor.setWanderAction(DreamActor.WanderAction.HEADLESS);
        } else if (scene < 24) {
            actor.setWanderAction(DreamActor.WanderAction.RUN_THROUGH);
        } else if (scene < 33) {
            actor.setWanderAction(DreamActor.WanderAction.SMOKE_TOSS);
        } else if (scene < 58) {
            for (DreamActor other : actors) {
                if (other.getBehavior() == DreamActor.RoleBehavior.WANDER && !other.isDreamFlaw()
                        && other.getWanderAction() == DreamActor.WanderAction.WALK
                        && actor.distanceToSqr(other) < 25 && actor.hasLineOfSight(other)) {
                    actor.setWanderAction(DreamActor.WanderAction.WAVE, other);
                    other.setWanderAction(DreamActor.WanderAction.BOW, actor);
                    break;
                }
            }
        }
        actor.setPauseTicks(4 + rng.nextInt(20));
        this.actors.add(actor);
    }

    private void tickVanishEvent(ClientLevel level, Vec3 camPos, Vec3 viewDir) {
        if (--this.vanishCooldown > 0) {
            return;
        }
        this.vanishCooldown = 260 + rng.nextInt(141);

        DreamActor target = null;
        for (DreamActor candidate : this.actors) {
            if (candidate.getBehavior() != DreamActor.RoleBehavior.WANDER) {
                continue;
            }
            Vec3 to = candidate.position().add(0.0D, 1.2D, 0.0D).subtract(camPos);
            if (to.lengthSqr() > 25.0D && to.normalize().dot(viewDir) < 0.10D) {
                target = candidate;
                break;
            }
        }
        if (target == null) {
            return;
        }

        target.fadeAway();
    }

    private void tickMessengerEvent(Minecraft mc, ClientLevel level, DreamWalker walker, Vec3 camPos, Vec3 viewDir) {
        if (--this.messengerCooldown > 0) {
            return;
        }
        this.messengerCooldown = 320 + rng.nextInt(121);

        Vec3 sideDir = new Vec3(-viewDir.z, 0.0D, viewDir.x);
        Vec3 spawn = findWalkableSpot(level, walker.position(), 4.0D, 8.5D, true,
                rng.nextBoolean() ? sideDir : viewDir.scale(-1.0D));
        if (spawn == null || spawn.subtract(walker.position()).normalize().dot(viewDir) > 0.58D) {
            return;
        }
        float yawToPlayer = (float) (Math.toDegrees(Math.atan2(camPos.z - spawn.z, camPos.x - spawn.x)) - 90.0D);
        DreamActor messenger = spawnActor(mc, level, DreamActor.RoleBehavior.MESSENGER, DreamActor.FlawKind.NONE,
                spawn, yawToPlayer, ItemStack.EMPTY, 190);
        boolean usedRecordedVoice = false;
        if (DreamerVoiceClientManager.hasSavedClips() && rng.nextFloat() < 0.65F) {
            DreamHallucinationAudio.SavedVoiceClip clip = DreamerVoiceClientManager.pickClip(false, rng.nextInt());
            usedRecordedVoice = DreamerVoiceClientManager.playHallucination(
                    clip,
                    DreamHallucinationAudio.Style.DECEPTIVE,
                    spawn.add(0.0D, 1.5D, 0.0D),
                    () -> messenger.position().add(0.0D, 1.5D, 0.0D),
                    18.0F,
                    rng.nextLong()
            );
        }
        if (!usedRecordedVoice) {
            int lineIdx = 1 + rng.nextInt(LINE_COUNT);
            Component line = Component.translatable("message.noellesroles.true_dream.line." + lineIdx);
            messenger.say(line, 95);
        }
        this.actors.add(messenger);
    }

    private void tickVoiceHallucinationEvent(DreamWalker walker, Vec3 camPos, Vec3 viewDir) {
        if (--this.voiceHallucinationCooldown > 0) {
            return;
        }
        this.voiceHallucinationCooldown = 250 + rng.nextInt(111);
        if (!DreamerVoiceClientManager.hasSavedClips()) {
            return;
        }

        DreamActor doppelganger = null;
        DreamActor nearbyWanderer = null;
        for (DreamActor candidate : this.actors) {
            if (candidate.getFlawKind() == DreamActor.FlawKind.DOPPELGANGER) {
                doppelganger = candidate;
                break;
            }
            if (candidate.getBehavior() == DreamActor.RoleBehavior.WANDER
                    && candidate.position().distanceToSqr(camPos) <= 16.0D * 16.0D) {
                nearbyWanderer = candidate;
            }
        }

        if (doppelganger != null) {
            DreamActor target = doppelganger;
            DreamHallucinationAudio.SavedVoiceClip clip = DreamerVoiceClientManager.pickClip(true, rng.nextInt());
            DreamerVoiceClientManager.playHallucination(
                    clip,
                    DreamHallucinationAudio.Style.EERIE_WHISPER,
                    target.position().add(0.0D, 1.5D, 0.0D),
                    () -> target.position().add(0.0D, 1.5D, 0.0D),
                    16.0F,
                    rng.nextLong()
            );
            return;
        }

        if (nearbyWanderer != null) {
            DreamActor target = nearbyWanderer;
            DreamHallucinationAudio.SavedVoiceClip clip = DreamerVoiceClientManager.pickClip(false, rng.nextInt());
            DreamerVoiceClientManager.playHallucination(
                    clip,
                    DreamHallucinationAudio.Style.DECEPTIVE,
                    target.position().add(0.0D, 1.5D, 0.0D),
                    () -> target.position().add(0.0D, 1.5D, 0.0D),
                    18.0F,
                    rng.nextLong()
            );
            return;
        }

        Vec3 side = new Vec3(-viewDir.z, 0.0D, viewDir.x).scale(rng.nextBoolean() ? 1.4D : -1.4D);
        Vec3 offset = viewDir.scale(-1.5D - rng.nextDouble() * 0.7D).add(side);
        DreamHallucinationAudio.SavedVoiceClip clip = DreamerVoiceClientManager.pickClip(false, rng.nextInt());
        DreamerVoiceClientManager.playHallucination(
                clip,
                DreamHallucinationAudio.Style.EERIE_WHISPER,
                camPos.add(offset),
                () -> walker.getInterpolatedEyePos(1.0F).add(offset),
                14.0F,
                rng.nextLong()
        );
    }

    private void tickApparitionEvent(Minecraft mc, ClientLevel level, DreamWalker walker, Vec3 camPos, Vec3 viewDir) {
        if (--this.apparitionCooldown > 0) {
            return;
        }
        this.apparitionCooldown = 340 + rng.nextInt(131);

        for (DreamActor existing : this.actors) {
            if (existing.isPhantomApparition()) {
                return;
            }
        }

        double baseYawRad = Math.atan2(viewDir.z, viewDir.x);
        double sideSign = rng.nextBoolean() ? 1.0D : -1.0D;
        double angleOffset = Math.toRadians(40.0D + rng.nextDouble() * 42.0D) * sideSign;
        Vec3 periphDir = new Vec3(Math.cos(baseYawRad + angleOffset), 0.0D, Math.sin(baseYawRad + angleOffset));
        Vec3 spot = findWalkableSpot(level, walker.position(), 4.5D, 11.5D, true, periphDir, this.rng);
        if (spot == null) {
            return;
        }

        DreamHallucinationAudio.SavedVoiceClip clip = DreamerVoiceClientManager.hasSavedClips()
                ? DreamerVoiceClientManager.pickClip(false, rng.nextInt())
                : null;
        float yaw = (float) (Math.toDegrees(Math.atan2(camPos.z - spot.z, camPos.x - spot.x)) - 90.0D);
        DreamActor phantom = createApparitionActor(mc, level,
                clip != null ? clip.speakerUuid() : null, spot, yaw, 75 + rng.nextInt(35));
        this.actors.add(phantom);

        if (clip != null) {
            DreamerVoiceClientManager.playHallucination(
                    clip,
                    DreamHallucinationAudio.Style.EERIE_WHISPER,
                    spot.add(0.0D, 1.5D, 0.0D),
                    () -> phantom.position().add(0.0D, 1.5D, 0.0D),
                    18.0F,
                    rng.nextLong()
            );
        }
    }

    private void tickMurderEvent(ClientLevel level, DreamWalker walker, Vec3 viewDir) {
        if (this.murderCount >= 2) {
            return;
        }
        if (--this.murderCooldown > 0) {
            return;
        }
        this.murderCooldown = 510 + rng.nextInt(161);

        Vec3 victimSpot = findWalkableSpot(level, walker.position(), 4.2D, 10.5D, true, viewDir);
        if (victimSpot == null) {
            this.murderCooldown = 25;
            return;
        }
        Vec3 killerSpot = findWalkableSpot(level, victimSpot, 2.2D, 5.2D, true, viewDir);
        if (killerSpot == null) {
            this.murderCooldown = 60;
            return;
        }

        boolean useRevolver = rng.nextBoolean();
        float yaw = (float) (Math.toDegrees(Math.atan2(
                victimSpot.z - killerSpot.z, victimSpot.x - killerSpot.x)) - 90.0D);

        Minecraft mc = Minecraft.getInstance();
        DreamActor victim = spawnActor(mc, level, DreamActor.RoleBehavior.MURDER_VICTIM,
                DreamActor.FlawKind.NONE, victimSpot, yaw, ItemStack.EMPTY, 210);
        DreamActor killer = spawnActor(mc, level, DreamActor.RoleBehavior.MURDER_KILLER,
                DreamActor.FlawKind.NONE, killerSpot, yaw,
                new ItemStack(useRevolver ? TMMItems.REVOLVER : TMMItems.KNIFE), 150);

        victim.configureMurderPair(killer, useRevolver);
        killer.configureMurderPair(victim, useRevolver);
        victim.say(Component.translatable("message.noellesroles.true_dream.murder.help"), 55);
        if (rng.nextBoolean()) {
            killer.say(Component.translatable("message.noellesroles.true_dream.murder.killer"), 45);
        }

        this.actors.add(victim);
        this.actors.add(killer);
        this.murderCount++;
        TrueDreamClient.playDreamSound(
                useRevolver ? TMMSounds.ITEM_REVOLVER_CLICK : TMMSounds.ITEM_KNIFE_PREPARE,
                killerSpot, 0.55F, 0.9F);
    }

    boolean blocksGlimpse() {
        return playingMemory() || shiftWindupTicks > 0 || abyssActiveTicks > 0;
    }

    private void tickSceneShiftEvent(ClientLevel level, DreamWalker walker, Vec3 camPos, Vec3 viewDir) {
        if (this.shiftWindupTicks > 0) {
            this.shiftWindupTicks--;
            if (this.shiftWindupTicks == 8) {
                DreamMemories memory = TrueDreamClient.memories();
                boolean onlyReplay = echoOnly;
                echoOnly = false;
                boolean flash = onlyReplay && TrueDreamClient.isPermanentDream();
                if (memory != null && (flash ? memory.startFlashback(level, walker, rng) : memory.start(level, walker, rng))) {
                    echoCooldown = flash ? 175 + rng.nextInt(106) : 165 + rng.nextInt(86);
                    sceneShiftCooldown = Math.max(sceneShiftCooldown, 300);
                    tremorPulseTicks = 0;
                    murderFlashTicks = 0;
                    actors.clear();
                    return;
                }
                if (onlyReplay) return;
                Vec3 dest = findWalkableSpot(level, walker.position(), 6.0D, 20.0D, false, viewDir);
                if (dest != null) {
                    float yawDelta = (rng.nextFloat() - 0.5F) * 140.0F;
                    walker.teleportDreamPos(dest, yawDelta);
                    TrueDreamClient.playDreamSound(SoundEvents.ENDERMAN_TELEPORT, dest, 0.35F, 0.52F);
                    this.actors.removeIf(actor -> actor.getBehavior() == DreamActor.RoleBehavior.WANDER);
                    reshufflePoolOrder();
                }
            }
            return;
        }
        if (TrueDreamClient.showingReality() || --this.sceneShiftCooldown > 0) {
            return;
        }
        this.sceneShiftCooldown = 600 + rng.nextInt(181);
        this.shiftWindupTicks = 26;
        TrueDreamClient.playDreamSound(TMMSounds.UI_RISER, camPos, 0.38F, 0.72F);
    }

    private void tickAbyssTrigger(ClientLevel level, DreamWalker walker) {
        if (--this.abyssCooldown > 0) {
            return;
        }
        this.abyssCooldown = 960 + rng.nextInt(201);
        this.preAbyssAnchor = walker.position();
        this.abyssActiveTicks = 68;
        this.tremorPulseTicks = 18;
        TrueDreamClient.playDreamSound(TMMSounds.AMBIENT_BLACKOUT, this.preAbyssAnchor, 0.65F, 0.72F);
        TrueDreamClient.playDreamSound(TMMSounds.EVENT_PLANE_CRASH_COLLAPSE, this.preAbyssAnchor, 0.55F, 0.65F);
        for (int i = 0; i < 24; i++) {
            double a = (Math.PI * 2.0D * i) / 24.0D;
            DreamParticles.add(level, ParticleTypes.PORTAL,
                    this.preAbyssAnchor.x + Math.cos(a) * 1.4D,
                    this.preAbyssAnchor.y + 0.1D,
                    this.preAbyssAnchor.z + Math.sin(a) * 1.4D,
                    0.0D, 0.12D, 0.0D);
        }
    }

    private void tickAbyssEvent(ClientLevel level, DreamWalker walker) {
        this.abyssActiveTicks--;
        if (!walker.isAbyssPlunging() && this.abyssActiveTicks <= 54) {
            walker.startAbyssPlunge();
            this.actors.clear();
        }
        if (walker.isAbyssPlunging()) {
            Vec3 pos = walker.position();
            for (int i = 0; i < 6; i++) {
                double ox = (rng.nextDouble() - 0.5D) * 4.5D;
                double oz = (rng.nextDouble() - 0.5D) * 4.5D;
                DreamParticles.add(level, i % 2 == 0 ? ParticleTypes.END_ROD : ParticleTypes.SQUID_INK,
                        pos.x + ox, pos.y - 1.5D, pos.z + oz,
                        0.0D, 0.55D, 0.0D);
            }
        }
        if (this.abyssActiveTicks <= 0) {
            walker.recoverFromAbyss(this.preAbyssAnchor);
            this.tremorPulseTicks = 8;
        }
    }

    private DreamActor spawnActor(Minecraft mc, ClientLevel level, DreamActor.RoleBehavior behavior,
                                 DreamActor.FlawKind flaw, Vec3 pos, float yaw, ItemStack heldItem, int lifeTicks) {
        // 死后循环的追逐和突袭都使用死亡结算的凶手，不参与路人身份错配。
        if (pursuerProfile != null && (behavior == DreamActor.RoleBehavior.PURSUER
                || behavior == DreamActor.RoleBehavior.MURDER_KILLER)) {
            return new DreamActor(level, pursuerProfile, pursuerProfile.getId(), pursuerSkin,
                    Component.empty(), behavior, flaw, pos, yaw, heldItem, lifeTicks);
        }
        if (flaw == DreamActor.FlawKind.DOPPELGANGER && mc.player != null) {
            GameProfile self = mc.player.getGameProfile();
            return new DreamActor(
                    level,
                    new GameProfile(UUID.randomUUID(), self.getName()),
                    self.getId(),
                    mc.player.getSkin(),
                    mc.player.getName(),
                    behavior,
                    flaw,
                    pos,
                    yaw,
                    heldItem,
                    lifeTicks
            );
        }
        // 旁观者不参与常规错配，偶尔让已离场者以自己的名字和完整皮肤重现。
        if (behavior == DreamActor.RoleBehavior.WANDER && flaw == DreamActor.FlawKind.NONE
                && mc.getConnection() != null && rng.nextFloat() < 0.20F) {
            var departed = mc.getConnection().getOnlinePlayers().stream()
                    .filter(info -> info.getGameMode() == GameType.SPECTATOR).toList();
            if (!departed.isEmpty()) {
                PlayerInfo source = departed.get(rng.nextInt(departed.size()));
                GameProfile profile = source.getProfile();
                return new DreamActor(level, new GameProfile(UUID.randomUUID(), profile.getName()), profile.getId(),
                        source.getSkin(), Component.literal(profile.getName()), behavior, flaw, pos, yaw, heldItem, lifeTicks);
            }
        }
        IdentityTemplate template = nextIdentity();
        return new DreamActor(
                level,
                template.profile(),
                template.skinSourceUuid(),
                template.fallbackSkin(),
                template.disguisedName(),
                behavior,
                flaw,
                pos,
                yaw,
                heldItem,
                lifeTicks
        );
    }

    private IdentityTemplate nextIdentity() {
        if (this.identityPool.isEmpty()) {
            UUID id = UUID.randomUUID();
            return new IdentityTemplate(new GameProfile(id, "Dreamer"), null,
                    DefaultPlayerSkin.get(id), Component.literal("???"));
        }
        IdentityTemplate chosen = this.identityPool.get(this.identityCursor % this.identityPool.size());
        this.identityCursor++;
        return chosen;
    }

    private void buildIdentityPool(Minecraft mc) {
        this.identityPool.clear();
        List<GameProfile> profiles = new ArrayList<>();
        List<UUID> skinIds = new ArrayList<>();
        List<PlayerSkin> skins = new ArrayList<>();
        List<Component> names = new ArrayList<>();

        ClientPacketListener conn = mc.getConnection();
        if (conn != null) {
            for (PlayerInfo info : conn.getOnlinePlayers()) {
                if (info.getGameMode() == GameType.SPECTATOR) {
                    continue;
                }
                GameProfile gp = info.getProfile();
                profiles.add(gp);
                skinIds.add(gp.getId());
                skins.add(info.getSkin());
                names.add(Component.literal(gp.getName()));
            }
        }
        if (profiles.isEmpty() && mc.player != null) {
            GameProfile self = mc.player.getGameProfile();
            profiles.add(self);
            skinIds.add(self.getId());
            skins.add(mc.player.getSkin());
            names.add(mc.player.getName());
        }
        int strangerIdx = 1;
        while (profiles.size() < 5) {
            UUID fakeId = UUID.randomUUID();
            Component strangerName = Component.translatable("entity.noellesroles.true_dream.stranger." + strangerIdx);
            profiles.add(new GameProfile(fakeId, "Dreamer_" + strangerIdx));
            skinIds.add(null);
            skins.add(DefaultPlayerSkin.get(fakeId));
            names.add(strangerName);
            strangerIdx = strangerIdx >= 4 ? 1 : strangerIdx + 1;
        }

        int n = profiles.size();
        int[] skinMap = TrueDreamPolicy.shuffledIdentityIndices(n, this.rng.nextLong());
        int[] nameMap = TrueDreamPolicy.shuffledIdentityIndices(n, this.rng.nextLong() ^ 0x517CC1B727220A95L);
        for (int i = 0; i < n; i++) {
            int sIdx = skinMap[i];
            int nIdx = nameMap[i];
            this.identityPool.add(new IdentityTemplate(
                    new GameProfile(UUID.randomUUID(), profiles.get(nIdx).getName()),
                    skinIds.get(sIdx),
                    skins.get(sIdx),
                    names.get(nIdx)
            ));
        }
    }

    private void reshufflePoolOrder() {
        int n = this.identityPool.size();
        if (n <= 1) {
            return;
        }
        int[] perm = TrueDreamPolicy.shuffledIdentityIndices(n, this.rng.nextLong());
        List<IdentityTemplate> copy = new ArrayList<>(n);
        for (int idx : perm) {
            copy.add(this.identityPool.get(idx));
        }
        this.identityPool.clear();
        this.identityPool.addAll(copy);
        this.identityCursor = 0;
    }

    static @Nullable DreamActor createApparitionActor(
            Minecraft mc,
            ClientLevel level,
            @Nullable UUID preferredSkinUuid,
            Vec3 pos,
            float yaw,
            int lifeTicks
    ) {
        ClientPacketListener conn = mc.getConnection();
        PlayerInfo chosen = null;
        if (conn != null) {
            if (preferredSkinUuid != null) {
                chosen = conn.getPlayerInfo(preferredSkinUuid);
            }
            if (chosen == null) {
                List<PlayerInfo> others = new ArrayList<>();
                for (PlayerInfo info : conn.getOnlinePlayers()) {
                    if (mc.player == null || !info.getProfile().getId().equals(mc.player.getUUID())) {
                        others.add(info);
                    }
                }
                if (!others.isEmpty()) {
                    chosen = others.get(level.random.nextInt(others.size()));
                }
            }
        }
        if (chosen != null) {
            GameProfile gp = chosen.getProfile();
            return new DreamActor(
                    level,
                    new GameProfile(UUID.randomUUID(), gp.getName()),
                    gp.getId(),
                    chosen.getSkin(),
                    Component.literal(gp.getName()),
                    DreamActor.RoleBehavior.PHANTOM_APPARITION,
                    DreamActor.FlawKind.NONE,
                    pos,
                    yaw,
                    ItemStack.EMPTY,
                    lifeTicks
            );
        }
        if (mc.player != null) {
            GameProfile self = mc.player.getGameProfile();
            return new DreamActor(
                    level,
                    new GameProfile(UUID.randomUUID(), self.getName()),
                    self.getId(),
                    mc.player.getSkin(),
                    mc.player.getName(),
                    DreamActor.RoleBehavior.PHANTOM_APPARITION,
                    DreamActor.FlawKind.NONE,
                    pos,
                    yaw,
                    ItemStack.EMPTY,
                    lifeTicks
            );
        }
        UUID fakeId = UUID.randomUUID();
        return new DreamActor(
                level,
                new GameProfile(fakeId, "Shadow"),
                null,
                DefaultPlayerSkin.get(fakeId),
                Component.literal("???"),
                DreamActor.RoleBehavior.PHANTOM_APPARITION,
                DreamActor.FlawKind.NONE,
                pos,
                yaw,
                ItemStack.EMPTY,
                lifeTicks
        );
    }

    private Vec3 findWalkableSpot(ClientLevel level, Vec3 center, double minDist, double maxDist,
                                  boolean requireLineOfSight, Vec3 preferDir) {
        return findWalkableSpot(level, center, minDist, maxDist, requireLineOfSight, preferDir, this.rng);
    }

    static @Nullable Vec3 findWalkableSpot(ClientLevel level, Vec3 center, double minDist, double maxDist,
                                           boolean requireLineOfSight, Vec3 preferDir, RandomSource rng) {
        Vec3 flatPrefer = new Vec3(preferDir.x, 0.0D, preferDir.z);
        if (flatPrefer.lengthSqr() > 1.0E-4D) {
            flatPrefer = flatPrefer.normalize();
        }
        for (int attempt = 0; attempt < 28; attempt++) {
            double dist = minDist + rng.nextDouble() * Math.max(0.5D, maxDist - minDist);
            double angle = rng.nextDouble() * Math.PI * 2.0D;
            if (flatPrefer.lengthSqr() > 1.0E-4D && attempt < 18) {
                double baseAngle = Math.atan2(flatPrefer.z, flatPrefer.x);
                angle = baseAngle + (rng.nextDouble() - 0.5D) * Math.PI * 0.72D;
            }
            int x = Mth.floor(center.x + Math.cos(angle) * dist);
            int z = Mth.floor(center.z + Math.sin(angle) * dist);
            int baseY = Mth.floor(center.y);
            for (int dy : new int[]{0, -1, 1}) {
                int y = baseY + dy;
                BlockPos feetPos = new BlockPos(x, y, z);
                Vec3 candidate = Vec3.atBottomCenterOf(feetPos);
                if (!DreamGround.canStand(level, candidate)) {
                    continue;
                }
                if (requireLineOfSight) {
                    HitResult hit = level.clip(new ClipContext(
                            center.add(0.0D, 1.5D, 0.0D),
                            candidate.add(0.0D, 1.5D, 0.0D),
                            ClipContext.Block.COLLIDER,
                            ClipContext.Fluid.NONE,
                            Minecraft.getInstance().player));
                    if (hit.getType() != HitResult.Type.MISS) {
                        continue;
                    }
                }
                return candidate;
            }
        }
        return null;
    }

    private void spawnPoof(ClientLevel level, Vec3 center, int count) {
        for (int i = 0; i < count; i++) {
            DreamParticles.add(level, i % 3 == 0 ? ParticleTypes.PORTAL : ParticleTypes.LARGE_SMOKE,
                    center.x + (rng.nextDouble() - 0.5D) * 0.7D,
                    center.y + (rng.nextDouble() - 0.5D) * 0.9D,
                    center.z + (rng.nextDouble() - 0.5D) * 0.7D,
                    (rng.nextDouble() - 0.5D) * 0.06D,
                    rng.nextDouble() * 0.05D,
                    (rng.nextDouble() - 0.5D) * 0.06D);
        }
    }

    public float getTremorProgress() {
        if (this.shiftWindupTicks > 0) {
            return 1.0F - (this.shiftWindupTicks / 26.0F);
        }
        if (this.tremorPulseTicks > 0) {
            return this.tremorPulseTicks / 18.0F;
        }
        return 0.0F;
    }

    public float getShiftFlashAlpha() {
        if (this.shiftWindupTicks <= 0) {
            return 0.0F;
        }
        if (this.shiftWindupTicks >= 6 && this.shiftWindupTicks <= 12) {
            float d = Math.abs(this.shiftWindupTicks - 9) / 3.0F;
            return (1.0F - d) * 0.44F;
        }
        return 0.0F;
    }

    public float getMurderFlashAlpha() {
        return this.murderFlashTicks > 0 ? (this.murderFlashTicks / 20.0F) * 0.42F : 0.0F;
    }

    public float getAbyssProgress(DreamWalker walker) {
        if (!walker.isAbyssPlunging()) {
            return 0.0F;
        }
        return Mth.clamp(walker.getAbyssTicks() / 50.0F, 0.0F, 1.0F);
    }

    public float getFovOffset(DreamWalker walker) {
        float offset = 0.0F;
        if (this.shiftWindupTicks > 0) {
            float p = 1.0F - (this.shiftWindupTicks / 26.0F);
            offset += (float) Math.sin(p * Math.PI) * 8.0F;
        }
        if (walker.isAbyssPlunging()) {
            offset += getAbyssProgress(walker) * 15.0F;
        }
        return offset;
    }
}
