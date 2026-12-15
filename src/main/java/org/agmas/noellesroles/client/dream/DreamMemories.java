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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.voice.client.DreamerVoiceClientManager;
import org.jetbrains.annotations.Nullable;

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
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private static ItemStack snapshot(ItemStack current, ItemStack previous) {
        return ItemStack.matches(current, previous) ? previous : current.copy();
    }

    private record Motion(boolean crouching, boolean sprinting, boolean grounded, InteractionHand hand,
                          float swing, ItemStack main, ItemStack off, @Nullable InteractionHand using, int remaining,
                          int hurtTime, int hurtDuration) {
        static Motion of(Player p, Motion previous) {
            return new Motion(p.isCrouching(), p.isSprinting(), p.onGround(), p.swingingArm, p.attackAnim,
                    snapshot(p.getMainHandItem(), previous == null ? ItemStack.EMPTY : previous.main()),
                    snapshot(p.getOffhandItem(), previous == null ? ItemStack.EMPTY : previous.off()),
                    p.isUsingItem() ? p.getUsedItemHand() : null, p.isUsingItem() ? p.getUseItemRemainingTicks() : 0,
                    p.hurtTime, p.hurtDuration);
        }

        ItemStack item(InteractionHand hand) {
            return hand == InteractionHand.MAIN_HAND ? main : off;
        }
    }
    private record Witness(UUID id, PlayerSkin skin, Vec3 pos, float yaw, float bodyYaw, float pitch,
                           Motion motion, ItemStack[] armor) {}
    private record Frame(Vec3 pos, float yaw, float pitch, Motion motion, List<Witness> people) {}
    private record Clip(UUID id, List<Frame> frames, int[] actions) {}
    private final int[] pendingActions = new int[TICKS + 1];
    private final ArrayDeque<UUID> recent = new ArrayDeque<>();
    private long repeatAfter;
    private record Window(Clip clip, int from, int until, int score, int speech) {}

    private final ArrayDeque<Clip> history = new ArrayDeque<>();
    private final List<Frame> pending = new ArrayList<>(TICKS + 1);
    private final Map<UUID, DreamActor> cast = new HashMap<>();
    private final RandomSource timing = RandomSource.create();
    private int wait = 20 + timing.nextInt(41);
    private int previousTick;
    private UUID recording;
    private Clip clip;
    private int age, until;
    private DreamWalker activeWalker;
    private LocalPlayer animatedPlayer;
    private InteractionHand previousHand;

    void record(ClientLevel level, LocalPlayer self) {
        if (playing()) stop();
        if (recording == null && wait-- > 0) return;
        if (self.isSleeping() || self.isPassenger() || !self.isAlive() || self.isSpectator()
                || TrueDreamClient.isAudioIsolated() || TrueDreamClient.isDrowsy() || TrueDreamClient.isPermanentDream()
                || (recording == null && !self.onGround())) {
            discard();
            return;
        }
        if (recording == null) {
            recording = UUID.randomUUID();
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
        Frame previous = pending.isEmpty() ? null : pending.getLast();
        for (var p : nearby) {
            Witness last = null;
            if (previous != null) {
                for (Witness witness : previous.people()) {
                    if (witness.id().equals(p.getUUID())) {
                        last = witness;
                        break;
                    }
                }
            }
            ItemStack[] armor = last == null ? new ItemStack[ARMOR.length] : last.armor();
            for (int i = 0; i < ARMOR.length; i++) {
                ItemStack item = p.getItemBySlot(ARMOR[i]);
                if (last != null && ItemStack.matches(item, armor[i])) continue;
                if (last != null && armor == last.armor()) armor = armor.clone();
                armor[i] = item.copy();
            }
            people.add(new Witness(p.getUUID(), p.getSkin(), p.position(), p.yHeadRot, p.yBodyRot,
                    p.getXRot(), Motion.of(p, last == null ? null : last.motion()), armor));
            distances.put(p.getUUID(), p.getEyePosition().distanceToSqr(self.getEyePosition()));
        }
        int tick = pending.size();
        if (!DreamerVoiceClientManager.captureFrame(recording, self.getUUID(), self.tickCount, tick, distances)) {
            discard();
            return;
        }
        pending.add(new Frame(self.position(), self.getYRot(), self.getXRot(),
                Motion.of(self, previous == null ? null : previous.motion()), people));
        if (previous != null) {
            Frame frame = pending.getLast();
            Motion prev = previous.motion();
            int action = prev.swing() > 0 || prev.using() != null ? 4 : 0;
            if (frame.pos().distanceToSqr(previous.pos()) > 0.001) action++;
            if (prev.grounded() != frame.motion().grounded()) action += 3;
            if (frame.motion().hurtTime() > prev.hurtTime()) action += 8;
            if (prev.main() != frame.motion().main()) action += 3;
            pendingActions[tick] = action + Math.min(3, previous.people().size());
        }
        if (tick == TICKS) {
            history.addLast(new Clip(recording, List.copyOf(pending), pendingActions.clone()));
            pending.clear();
            recording = null;
            prune();
            wait = 140 + timing.nextInt(161); // 离散采集，片段间隔 7～15 秒。
        }
    }

    private void discard() {
        if (recording == null) return;
        DreamerVoiceClientManager.discardCapture(recording);
        recording = null;
        pending.clear();
        wait = 40 + timing.nextInt(61); // 中断后短暂退避，不拼接前后两段。
    }

    private void prune() {
        history.removeIf(c -> !DreamerVoiceClientManager.hasMemory(c.id()));
    }

    boolean ready(ClientLevel level) {
        prune();
        if (history.isEmpty()) return false;
        return history.size() > 1 || !history.getFirst().id().equals(recent.peekLast())
                || level.getGameTime() >= repeatAfter;
    }

    boolean start(ClientLevel level, DreamWalker walker, RandomSource rng) {
        return begin(level, walker, rng, false);
    }

    boolean startFlashback(ClientLevel level, DreamWalker walker, RandomSource rng) {
        return begin(level, walker, rng, true);
    }

    private boolean begin(ClientLevel level, DreamWalker walker, RandomSource rng, boolean flashback) {
        discard();
        if (playing() || !ready(level) || walker.level() != level) return false;
        List<Window> choices = new ArrayList<>(history.size());
        for (Clip saved : history) {
            if (saved.id().equals(recent.peekLast()) && level.getGameTime() < repeatAfter) continue;
            Window window = select(level, walker, saved, rng, flashback, false);
            if (window != null) choices.add(window);
        }
        // 按可听人声加权，不放回抽取；地形不安全再试下一段。
        while (!choices.isEmpty()) {
            int weight = 0, index = 0;
            for (int i = 0; i < choices.size(); i++) {
                Window candidate = choices.get(i);
                int tickets = candidate.speech() > 0 ? 6 + Math.min(6, candidate.speech() / 20) : 1;
                if (!recent.contains(candidate.clip().id())) tickets *= 4;
                weight += tickets;
                if (rng.nextInt(weight) < tickets) index = i;
            }
            Window choice = choices.remove(index);
            if (!safeWindow(level, walker, choice)) {
                choice = select(level, walker, choice.clip(), rng, flashback, true);
                if (choice == null) continue;
            }
            Frame first = choice.clip().frames().get(choice.from());
            if (!walker.teleportDreamPos(first.pos(), Mth.wrapDegrees(first.yaw() - walker.getInterpolatedYaw(1)))) continue;
            clip = choice.clip();
            recent.remove(clip.id());
            recent.addLast(clip.id());
            while (recent.size() > 3) recent.removeFirst();
            repeatAfter = level.getGameTime() + 900;
            activeWalker = walker;
            animatedPlayer = Minecraft.getInstance().player;
            previousHand = animatedPlayer == null ? null : animatedPlayer.swingingArm;
            age = choice.from();
            until = choice.until();
            replaySelf(walker, first, true);
            Map<UUID, Vec3> positions = replayPeople(level, first);
            DreamerVoiceClientManager.startMemory(clip.id(), age, until, positions);
            TrueDreamClient.playDreamSound(SoundEvents.AMETHYST_BLOCK_CHIME, first.pos(), 0.32F, 0.65F);
            return true;
        }
        return false;
    }

    private static boolean safeWindow(ClientLevel level, DreamWalker walker, Window window) {
        Frame prev = null;
        for (int i = window.from(); i <= window.until(); i++) {
            Frame frame = window.clip().frames().get(i);
            if (prev != null) {
                if (prev.pos().equals(frame.pos()) && prev.motion().grounded() == frame.motion().grounded()) continue;
                if (!sweep(level, walker, prev.pos(), frame.pos())) return false;
            }
            if (!clear(walker, frame)) return false;
            prev = frame;
        }
        return true;
    }

    /** 优先完整片段，路线已变化时只回放仍可安全通过的连续部分。 */
    private Window select(ClientLevel level, DreamWalker walker, Clip saved, RandomSource rng, boolean flashback, boolean checkTerrain) {
        List<Frame> frames = saved.frames();
        int[] activity = DreamerVoiceClientManager.voiceActivity(saved.id());
        int[] scores = new int[TICKS + 1];
        int[] speech = new int[TICKS + 1];
        int target = flashback ? 60 + rng.nextInt(21) : TICKS - rng.nextInt(31);
        int preferredStart = rng.nextInt(TICKS - target + 1);
        int min = flashback ? 60 : 100;
        int max = flashback ? 80 : TICKS;
        int run = 0;
        int ties = 0;
        Window best = null;
        for (int end = 0; end <= TICKS; end++) {
            Frame frame = frames.get(end);
            if (end > 0) {
                Frame prev = frames.get(end - 1);
                scores[end] = scores[end - 1] + activity[end - 1] * 12 + saved.actions()[end];
                speech[end] = speech[end - 1] + activity[end - 1];
                if (checkTerrain && run < end && !sweep(level, walker, prev.pos(), frame.pos())) run = end;
            }
            if (checkTerrain && !clear(walker, frame)) {
                run = end + 1;
                continue;
            }
            if (!frame.motion().grounded()) continue;
            for (int start = Math.max(run, end - max); start <= end - min; start++) {
                if (!frames.get(start).motion().grounded()) continue;
                int voiced = speech[end] - speech[start];
                int score = scores[end] - scores[start] - Math.abs(end - start - target) * 32
                        - Math.abs(start - preferredStart) * 5 + (voiced > 0 ? 600 : 0);
                if (best != null && score < best.score()) continue;
                ties = best != null && score == best.score() ? ties + 1 : 1;
                if (ties == 1 || rng.nextInt(ties) == 0) {
                    best = new Window(saved, start, end, score, voiced);
                }
            }
        }
        return best;
    }

    private static boolean sweep(ClientLevel level, Entity entity, Vec3 from, Vec3 to) {
        if (from.equals(to)) return true;
        var box = entity.getBoundingBox().move(from.subtract(entity.position())).deflate(1.0E-6D);
        Vec3 delta = to.subtract(from);
        if (level.noBlockCollision(entity, box.expandTowards(delta))) return true;
        // 上台阶先抬脚、下台阶先前移；整段包围盒会误撞台阶本身。
        if (delta.y == 0 || Math.abs(delta.y) > 0.61) return false;
        Vec3 first = delta.y > 0 ? new Vec3(0, delta.y, 0) : new Vec3(delta.x, 0, delta.z);
        return level.noBlockCollision(entity, box.expandTowards(first))
                && level.noBlockCollision(entity, box.move(first).expandTowards(delta.subtract(first)));
    }

    private static boolean clear(DreamWalker walker, Frame frame) {
        return frame.motion().grounded() ? DreamGround.safeLanding(walker, frame.pos()) : DreamGround.clear(walker, frame.pos());
    }

    boolean playing() {
        return clip != null;
    }

    /** 供第一人称手部渲染读取；不替换真实背包，不执行物品使用逻辑。 */
    ItemStack heldItem(InteractionHand hand) {
        return playing() ? clip.frames().get(age).motion().item(hand).copy() : ItemStack.EMPTY;
    }

    @Nullable InteractionHand usingHand() {
        return playing() ? clip.frames().get(age).motion().using() : null;
    }

    int useTicksRemaining() {
        return playing() ? clip.frames().get(age).motion().remaining() : 0;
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
        if (animatedPlayer != null) {
            animatedPlayer.oAttackAnim = animatedPlayer.attackAnim = 0;
            animatedPlayer.swingingArm = previousHand;
            animatedPlayer = null;
        }
    }

    void clear() {
        stop();
        discard();
        history.clear();
        recent.clear();
        repeatAfter = 0;
        wait = 20 + timing.nextInt(41);
        DreamerVoiceClientManager.clearAll();
    }

    private static void replayCues(ClientLevel level, Motion motion, Vec3 pos, boolean landed, boolean hurt, float gain) {
        if (landed && !motion.crouching()) {
            var floor = level.getBlockState(net.minecraft.core.BlockPos.containing(pos.x, pos.y - 0.04, pos.z));
            if (!floor.isAir()) TrueDreamClient.playDreamSound(floor.getSoundType().getStepSound(), pos, gain, 0.86F);
        }
        if (hurt) TrueDreamClient.playDreamSound(SoundEvents.PLAYER_HURT, pos, gain, 1F);
    }

    private void replaySelf(DreamWalker walker, Frame frame, boolean first) {
        Motion motion = frame.motion();
        walker.setOnGround(motion.grounded());
        walker.setPose(motion.crouching() ? Pose.CROUCHING : Pose.STANDING);
        walker.setShiftKeyDown(motion.crouching());
        walker.setSprinting(motion.sprinting());
        walker.replayStep(frame.pos(), Mth.rotLerp(1F, walker.getInterpolatedYaw(1), frame.yaw()), frame.pitch(), first);
        if (!first) {
            Motion previous = clip.frames().get(age - 1).motion();
            replayCues(walker.clientLevel, motion, frame.pos(), motion.grounded() && !previous.grounded(),
                    motion.hurtTime() > previous.hurtTime(), 0.27F);
        }
        // 手部渲染读的是本地玩家；只驱动插值字段，不调用会发包的 swing/攻击/交互。
        if (animatedPlayer != null) {
            animatedPlayer.oAttackAnim = first ? motion.swing() : clip.frames().get(age - 1).motion().swing();
            animatedPlayer.attackAnim = motion.swing();
            animatedPlayer.swingingArm = motion.hand();
        }
    }

    boolean advance(ClientLevel level, DreamWalker walker, List<DreamActor> actors) {
        actors.clear();
        if (!playing() || age >= until || walker != activeWalker || walker.level() != level
                || !DreamerVoiceClientManager.hasMemory(clip.id())) return false;
        Frame frame = clip.frames().get(age + 1);
        if (!clear(walker, frame) || !sweep(level, walker, walker.position(), frame.pos())) {
            walker.ensureClear();
            return false;
        }
        age++;
        replaySelf(walker, frame, false);
        Map<UUID, Vec3> positions = replayPeople(level, frame);
        actors.addAll(cast.values());
        DreamerVoiceClientManager.advanceMemory(clip.id(), age, positions);
        return true;
    }

    private Map<UUID, Vec3> replayPeople(ClientLevel level, Frame frame) {
        Map<UUID, Vec3> positions = new HashMap<>();
        for (Witness person : frame.people()) {
            Vec3 spot = person.pos();
            Motion motion = person.motion();
            if ((motion.grounded() && !DreamGround.canStand(level, spot)) || spot.distanceToSqr(frame.pos()) < 0.36D) continue;
            DreamActor actor = cast.computeIfAbsent(person.id(), id -> new DreamActor(level,
                    new GameProfile(UUID.randomUUID(), "Memory"), null, person.skin(), Component.empty(),
                    DreamActor.RoleBehavior.WANDER, DreamActor.FlawKind.NONE, spot, person.yaw(), motion.main(), 0));
            if (spot.distanceToSqr(actor.position()) > 4 || !DreamGround.clear(actor, spot)
                    || !sweep(level, actor, actor.position(), spot)) continue;
            if (actor.tickCount > 0) {
                replayCues(level, motion, spot, motion.grounded() && !actor.onGround(), motion.hurtTime() > actor.hurtTime, 0.15F);
            }
            actor.hurtTime = motion.hurtTime();
            actor.hurtDuration = motion.hurtDuration();
            for (int i = 0; i < ARMOR.length; i++) {
                ItemStack item = person.armor()[i];
                if (!ItemStack.matches(actor.getItemBySlot(ARMOR[i]), item)) actor.setItemSlot(ARMOR[i], item.copy());
            }
            actor.setOnGround(motion.grounded());
            actor.setSprinting(motion.sprinting());
            actor.oAttackAnim = actor.tickCount == 0 ? motion.swing() : actor.attackAnim;
            actor.attackAnim = motion.swing();
            actor.swingingArm = motion.hand();
            for (InteractionHand hand : InteractionHand.values()) {
                ItemStack item = motion.item(hand);
                if (!ItemStack.matches(actor.getItemInHand(hand), item)) actor.setItemInHand(hand, item.copy());
            }
            actor.replayStep(spot, person.yaw(), person.bodyYaw(), person.pitch(), motion.crouching(), until - age + 1);
            positions.put(person.id(), actor.getEyePosition());
        }
        cast.keySet().retainAll(positions.keySet());
        return positions;
    }
}
