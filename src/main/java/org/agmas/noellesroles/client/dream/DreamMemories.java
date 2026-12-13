package org.agmas.noellesroles.client.dream;

import com.mojang.authlib.GameProfile;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 梦者本人清醒时的短时记忆。只保存可见人物与镜头关键帧，不持有实体或区块。 */
@Environment(EnvType.CLIENT)
final class DreamMemories {
    private static final int STEP = 4;
    private static final int CLIP = 80 / STEP;
    private static final int CAPACITY = 90 * 20 / STEP;
    private record Witness(UUID id, PlayerSkin skin, Vec3 pos, float yaw, float pitch) {}
    private record Frame(int tick, Vec3 pos, float yaw, float pitch, List<Witness> people) {}
    private final ArrayDeque<Frame> history = new ArrayDeque<>(CAPACITY);
    private final Map<UUID, DreamActor> cast = new HashMap<>();
    private List<Frame> clip = List.of();
    private int age;
    private int lastStart = -1;

    void record(ClientLevel level, LocalPlayer self) {
        if (self.tickCount % STEP != 0 || self.isSleeping() || self.isPassenger() || !self.onGround()) return;
        List<Witness> people = new ArrayList<>(3);
        Vec3 eye = self.getEyePosition();
        Vec3 look = self.getLookAngle();
        for (var player : level.players()) {
            if (player == self || player.isSpectator() || !player.isAlive() || player.isInvisibleTo(self)
                    || player.distanceToSqr(self) > 196 || !player.onGround()
                    || player.getEyePosition().subtract(eye).normalize().dot(look) < 0.55
                    || !self.hasLineOfSight(player)) continue;
            people.add(new Witness(player.getUUID(), player.getSkin(), player.position(), player.getYRot(), player.getXRot()));
            if (people.size() == 3) break;
        }
        if (history.size() == CAPACITY) history.removeFirst();
        history.addLast(new Frame(self.tickCount, self.position(), self.getYRot(), self.getXRot(), people));
    }

    boolean ready() {
        return history.size() > CLIP;
    }

    boolean start(ClientLevel level, DreamWalker walker, RandomSource rng) {
        if (history.size() <= CLIP) return false;
        List<Frame> frames = List.copyOf(history);
        int count = frames.size() - CLIP;
        int offset = rng.nextInt(count);
        int best = -1;
        int bestScore = -1;
        for (int i = 0; i < count; i++) {
            int start = (offset + i) % count;
            Frame first = frames.get(start);
            Frame last = frames.get(start + CLIP);
            if ((lastStart >= 0 && Math.abs(first.tick() - lastStart) < CLIP * STEP)
                    || last.tick() - first.tick() != CLIP * STEP
                    || first.pos().distanceToSqr(last.pos()) < 4 || first.pos().distanceToSqr(walker.position()) < 9) continue;
            int score = 0;
            for (int j = start; j < start + CLIP; j++) {
                Frame frame = frames.get(j);
                Frame next = frames.get(j + 1);
                if (frame.pos().distanceToSqr(next.pos()) > 4
                        || Math.abs(Mth.wrapDegrees(next.yaw() - frame.yaw())) > 70F) {
                    score = -1;
                    break;
                }
                if (!frame.people().isEmpty()) score++;
            }
            if (score > bestScore && DreamGround.safeLanding(walker, first.pos())) {
                best = start;
                bestScore = score;
                if (score == CLIP) break;
            }
        }
        if (best < 0) return false;
        Frame first = frames.get(best);
        // 先检查整个镜头的扫掠空间。录制后关上的门不能在回放中穿过。
        for (int i = best; i < best + CLIP; i++) {
            Vec3 from = frames.get(i).pos(), to = frames.get(i + 1).pos();
            var sweep = walker.getBoundingBox().move(from.subtract(walker.position())).expandTowards(to.subtract(from));
            if (!DreamGround.safeLanding(walker, to) || !level.noBlockCollision(walker, sweep)) return false;
        }
        if (!walker.teleportDreamPos(first.pos(), Mth.wrapDegrees(first.yaw() - walker.getInterpolatedYaw(1)))) return false;
        clip = List.copyOf(frames.subList(best, best + CLIP + 1));
        lastStart = first.tick();
        age = 0;
        walker.replayStep(first.pos(), first.yaw(), first.pitch(), true);
        TrueDreamClient.playDreamSound(SoundEvents.AMETHYST_BLOCK_CHIME, first.pos(), 0.32F, 0.65F);
        return true;
    }

    boolean playing() {
        return !clip.isEmpty();
    }

    void stop() {
        clip = List.of();
        cast.clear();
    }

    boolean advance(ClientLevel level, DreamWalker walker, List<DreamActor> actors) {
        actors.clear();
        if (age >= CLIP * STEP) return false;
        int index = age / STEP;
        float t = (age % STEP + 1) / (float) STEP;
        Frame a = clip.get(index), b = clip.get(index + 1);
        Vec3 pos = a.pos().lerp(b.pos(), t);
        if (!DreamGround.safeLanding(walker, pos) || !level.noBlockCollision(walker,
                walker.getBoundingBox().expandTowards(pos.subtract(walker.position())))) {
            walker.ensureClear();
            return false;
        }
        float yawTarget = Mth.rotLerp(t, a.yaw(), b.yaw());
        float pitchTarget = Mth.lerp(t, a.pitch(), b.pitch());
        walker.replayStep(pos, Mth.rotLerp(0.58F, walker.getInterpolatedYaw(1), yawTarget),
                Mth.lerp(0.58F, walker.getInterpolatedPitch(1), pitchTarget), false);
        for (Witness person : a.people()) {
            for (Witness next : b.people()) {
                if (!person.id().equals(next.id()) || person.pos().distanceToSqr(next.pos()) > 4) continue;
                Vec3 spot = person.pos().lerp(next.pos(), t);
                if (!DreamGround.canStand(level, spot)) break;
                float yaw = Mth.rotLerp(t, person.yaw(), next.yaw());
                DreamActor actor = cast.computeIfAbsent(person.id(), id -> new DreamActor(level,
                        new GameProfile(UUID.randomUUID(), "Memory"), null, person.skin(), Component.empty(),
                        DreamActor.RoleBehavior.WANDER, DreamActor.FlawKind.NONE, spot, yaw, ItemStack.EMPTY, 0));
                if (!level.noBlockCollision(actor, actor.getBoundingBox().expandTowards(spot.subtract(actor.position())))) break;
                actor.replayStep(spot, yaw, Mth.lerp(t, person.pitch(), next.pitch()), CLIP * STEP - age);
                actors.add(actor);
                break;
            }
        }
        cast.values().retainAll(actors);
        age++;
        return true;
    }
}
