package org.agmas.noellesroles.client.dream;

import com.mojang.authlib.GameProfile;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.voice.client.DreamerVoiceClientManager;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 只在离散的短窗口内留下快照；镜头、人物和声音共用一个片段编号和 tick 原点。 */
@Environment(EnvType.CLIENT)
final class DreamMemories {
    private static final int TICKS = DreamerVoiceClientManager.MEMORY_TICKS;
    private static final int MAX_PEOPLE = 8;
    private record Motion(boolean crouching, boolean sprinting, boolean grounded, InteractionHand hand,
                          float swing) {
        static Motion of(Player p) {
            return new Motion(p.isCrouching(), p.isSprinting(), p.onGround(), p.swingingArm, p.getAttackAnim(1F));
        }
    }
    private record Witness(UUID id, PlayerSkin skin, Vec3 pos, float yaw, float bodyYaw, float pitch, Motion motion) {}
    private record Frame(Vec3 pos, float yaw, float pitch, Motion motion, List<Witness> people) {}
    private record Clip(UUID id, List<Frame> frames, int score) {}

    private final ArrayDeque<Clip> history = new ArrayDeque<>();
    private final List<Frame> pending = new ArrayList<>(TICKS + 1);
    private final Map<UUID, DreamActor> cast = new HashMap<>();
    private final RandomSource timing = RandomSource.create();
    private int wait = 60 + timing.nextInt(101);
    private int previousTick;
    private UUID recording;
    private Clip clip;
    private UUID lastPlayed;
    private int age;
    private boolean handAnimated;
    private DreamWalker activeWalker;
    private InteractionHand previousHand;

    void record(ClientLevel level, LocalPlayer self) {
        if (playing()) stop();
        prune();
        if (recording == null && wait-- > 0) return;
        if (self.isSleeping() || self.isPassenger() || !self.isAlive() || self.isSpectator()
                || TrueDreamClient.isImmersed() || TrueDreamClient.isDrowsy()
                || (recording == null && !self.onGround())) {
            discard();
            return;
        }
        if (recording == null) {
            recording = UUID.randomUUID();
            // 不论是否成功，都要在窗口之间留出 15～30 秒的空白。
            wait = 300 + timing.nextInt(301);
        } else if (self.tickCount != previousTick + 1 || pending.getLast().pos().distanceToSqr(self.position()) > 4) {
            discard();
            return;
        }
        previousTick = self.tickCount;
        List<Witness> people = new ArrayList<>(MAX_PEOPLE);
        Map<UUID, Double> distances = new HashMap<>();
        var nearby = level.players().stream()
                .filter(p -> p != self && !p.isSpectator() && p.isAlive() && !p.isInvisibleTo(self)
                        && p.distanceToSqr(self) <= 16 * 16 && !p.isSleeping())
                .sorted(Comparator.comparingDouble(p -> p.distanceToSqr(self)))
                .filter(self::hasLineOfSight).limit(MAX_PEOPLE).toList();
        for (var p : nearby) {
            people.add(new Witness(p.getUUID(), p.getSkin(), p.position(), p.yHeadRot, p.yBodyRot,
                    p.getXRot(), Motion.of(p)));
            distances.put(p.getUUID(), p.getEyePosition().distanceToSqr(self.getEyePosition()));
        }
        int tick = pending.size();
        if ((tick == TICKS && !self.onGround()) || !DreamerVoiceClientManager.captureFrame(
                recording, self.getUUID(), self.tickCount, tick, distances)) {
            discard();
            return;
        }
        pending.add(new Frame(self.position(), self.getYRot(), self.getXRot(), Motion.of(self), people));
        if (tick == TICKS) {
            int score = pending.stream().mapToInt(f -> f.people().size()).sum();
            history.addLast(new Clip(recording, List.copyOf(pending), score));
            pending.clear();
            recording = null;
            prune();
        }
    }

    private void discard() {
        if (recording != null) DreamerVoiceClientManager.discardCapture(recording);
        recording = null;
        pending.clear();
    }

    private void prune() {
        history.removeIf(c -> !DreamerVoiceClientManager.hasMemory(c.id()));
    }

    boolean ready() {
        prune();
        return !history.isEmpty();
    }

    boolean start(ClientLevel level, DreamWalker walker, RandomSource rng) {
        discard();
        if (playing() || !ready()) return false;
        // 优先有说话声、同伴的片段；站着交谈也算。候选不安全时继续尝试其他片段。
        List<Clip> choices = new ArrayList<>(history);
        java.util.Collections.rotate(choices, rng.nextInt(choices.size()));
        choices.sort(Comparator.comparingInt((Clip c) -> c.score()
                + (DreamerVoiceClientManager.hasMemoryAudio(c.id()) ? 1000 : 0)
                - (c.id().equals(lastPlayed) ? 2000 : 0)).reversed());
        for (Clip choice : choices) {
            Frame first = choice.frames().getFirst();
            if (!safePath(level, walker, choice.frames()) || !walker.teleportDreamPos(first.pos(),
                    Mth.wrapDegrees(first.yaw() - walker.getInterpolatedYaw(1)))) continue;
            clip = choice;
            lastPlayed = clip.id();
            activeWalker = walker;
            LocalPlayer self = Minecraft.getInstance().player;
            previousHand = self == null ? null : self.swingingArm;
            age = 0;
            replaySelf(walker, first, true);
            DreamerVoiceClientManager.startMemory(clip.id(), positions(first));
            TrueDreamClient.playDreamSound(SoundEvents.AMETHYST_BLOCK_CHIME, first.pos(), 0.32F, 0.65F);
            return true;
        }
        return false;
    }

    private static Map<UUID, Vec3> positions(Frame frame) {
        Map<UUID, Vec3> positions = new HashMap<>();
        for (Witness person : frame.people()) positions.put(person.id(), person.pos().add(0, 1.5, 0));
        return positions;
    }

    private static boolean safePath(ClientLevel level, DreamWalker walker, List<Frame> frames) {
        Vec3 from = frames.getFirst().pos();
        for (Frame frame : frames) {
            var sweep = walker.getBoundingBox().move(from.subtract(walker.position())).expandTowards(frame.pos().subtract(from));
            if (!clear(walker, frame) || !level.noBlockCollision(walker, sweep)) return false;
            from = frame.pos();
        }
        return true;
    }

    private static boolean clear(DreamWalker walker, Frame frame) {
        return frame.motion().grounded() ? DreamGround.safeLanding(walker, frame.pos()) : DreamGround.clear(walker, frame.pos());
    }

    boolean playing() {
        return clip != null;
    }

    void stop() {
        if (playing()) DreamerVoiceClientManager.stopPlayback();
        clip = null;
        cast.clear();
        if (activeWalker != null) {
            activeWalker.setPose(Pose.STANDING);
            activeWalker.setShiftKeyDown(false);
            activeWalker.setSprinting(false);
            activeWalker = null;
        }
        LocalPlayer self = Minecraft.getInstance().player;
        if (handAnimated && self != null) {
            self.oAttackAnim = self.attackAnim = 0;
            self.swingingArm = previousHand;
        }
        handAnimated = false;
    }

    void clear() {
        stop();
        discard();
        history.clear();
        lastPlayed = null;
        wait = 60 + timing.nextInt(101);
        DreamerVoiceClientManager.clearAll();
    }

    private void replaySelf(DreamWalker walker, Frame frame, boolean first) {
        walker.setOnGround(frame.motion().grounded());
        walker.setPose(frame.motion().crouching() ? Pose.CROUCHING : Pose.STANDING);
        walker.setShiftKeyDown(frame.motion().crouching());
        walker.setSprinting(frame.motion().sprinting());
        walker.replayStep(frame.pos(), Mth.rotLerp(1F, walker.getInterpolatedYaw(1), frame.yaw()), frame.pitch(), first);
        // 手部渲染读的是本地玩家；只驱动插值字段，不调用会发包的 swing/攻击/交互。
        LocalPlayer self = Minecraft.getInstance().player;
        if (self != null && (handAnimated || frame.motion().swing() > 0)) {
            self.oAttackAnim = first ? frame.motion().swing() : clip.frames().get(age - 1).motion().swing();
            self.attackAnim = frame.motion().swing();
            handAnimated = self.attackAnim > 0;
            self.swingingArm = handAnimated ? frame.motion().hand() : previousHand;
        }
    }

    boolean advance(ClientLevel level, DreamWalker walker, List<DreamActor> actors) {
        actors.clear();
        if (!playing() || age >= TICKS) return false;
        Frame frame = clip.frames().get(++age);
        if (!clear(walker, frame) || !level.noBlockCollision(walker,
                walker.getBoundingBox().expandTowards(frame.pos().subtract(walker.position())))) {
            walker.ensureClear();
            return false;
        }
        replaySelf(walker, frame, false);
        Map<UUID, Vec3> positions = new HashMap<>();
        for (Witness person : frame.people()) {
            Vec3 spot = person.pos();
            Motion motion = person.motion();
            if ((motion.grounded() && !DreamGround.canStand(level, spot)) || spot.distanceToSqr(frame.pos()) < 0.36D) continue;
            DreamActor actor = cast.computeIfAbsent(person.id(), id -> new DreamActor(level,
                    new GameProfile(UUID.randomUUID(), "Memory"), null, person.skin(), Component.empty(),
                    DreamActor.RoleBehavior.WANDER, DreamActor.FlawKind.NONE, spot, person.yaw(), ItemStack.EMPTY, 0));
            if (spot.distanceToSqr(actor.position()) > 4 || !DreamGround.clear(actor, spot) || !level.noBlockCollision(actor,
                    actor.getBoundingBox().expandTowards(spot.subtract(actor.position())))) continue;
            actor.setOnGround(motion.grounded());
            actor.setSprinting(motion.sprinting());
            actor.oAttackAnim = actor.attackAnim;
            actor.attackAnim = motion.swing();
            actor.swingingArm = motion.hand();
            actor.replayStep(spot, person.yaw(), person.bodyYaw(), person.pitch(), motion.crouching(), TICKS - age + 1);
            actors.add(actor);
            positions.put(person.id(), actor.getEyePosition());
        }
        cast.values().retainAll(actors);
        DreamerVoiceClientManager.advanceMemory(clip.id(), age, positions);
        return true;
    }
}
