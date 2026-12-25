package org.agmas.noellesroles.client.motion;

import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.event.client.OnGameFinishedClient;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import org.agmas.noellesroles.game.motion.Gesture;
import org.agmas.noellesroles.game.motion.SkillMotion;
import org.agmas.noellesroles.client.motion.PoseClip.Bone;
import org.agmas.noellesroles.client.motion.PoseClip.Pose;
import org.joml.Vector3f;

import java.util.IdentityHashMap;
import java.util.Map;

/** 客户端线程调用。绑定真实实体对象而不是可复用的网络编号；只有播放期间才持有引用。 */
public final class PlayerMotion {
    private static final Map<AbstractClientPlayer, PoseMixer> ACTIVE = new IdentityHashMap<>();
    private static final ThreadLocal<Frame> CURRENT = new ThreadLocal<>();
    private static long clock;

    private PlayerMotion() {}

    public static void register() {
        PunchyHands.register();
        ClientPlayNetworking.registerGlobalReceiver(SkillMotion.ID, (event, context) -> {
            Gesture gesture = Gesture.decode(event.gesture());
            if (gesture != null) play(event.actor(), SkillClips.of(gesture), .65f);
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (!mc.isPaused()) clock++;
            if (!ACTIVE.isEmpty()) ACTIVE.entrySet().removeIf(e -> e.getKey().level() != mc.level
                    || e.getKey().isRemoved() || e.getValue().finished(clock));
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> ACTIVE.clear());
        OnGameFinishedClient.EVENT.register(ACTIVE::clear);
    }

    public static void play(int actor, PoseClip clip, float blendTicks) {
        var level = Minecraft.getInstance().level;
        if (level != null && level.getEntity(actor) instanceof AbstractClientPlayer player) {
            ACTIVE.computeIfAbsent(player, ignored -> new PoseMixer()).play(clip, clock, blendTicks);
        }
    }

    private static Pose sample(AbstractClientPlayer player, float partial) {
        var mixer = ACTIVE.get(player);
        if (mixer == null || player.isSpectator() || !player.isAlive() || player.isRemoved()) return null;
        Minecraft mc = Minecraft.getInstance();
        if (player.level() != mc.level || mc.player == null || player != mc.player && player.isInvisibleTo(mc.player)) return null;
        return mixer.sample(clock + (double) partial, player.getMainArm() == HumanoidArm.LEFT);
    }

    /** 每次实体递归绘制都要隔离外层，包括装备渲染器中嵌套的非玩家。 */
    public static Frame begin(EntityModel<?> model, LivingEntity entity, float partial) {
        Frame previous = CURRENT.get();
        if (!ACTIVE.isEmpty() && entity instanceof AbstractClientPlayer player && model instanceof PlayerModel<?> rig) {
            Pose pose = sample(player, partial);
            if (pose != null) {
                CURRENT.set(new Frame(rig, pose, player.getMainArm() == HumanoidArm.LEFT));
                return previous;
            }
        }
        if (previous != null) CURRENT.remove();
        return previous;
    }

    /** 只取消指定片段；若玩家已经切招，不打断新的动作。 */
    public static void stop(PoseClip clip) {
        ACTIVE.values().removeIf(mixer -> mixer.playing(clip));
    }

    public static void restore(Frame previous) {
        if (previous != null) CURRENT.set(previous);
        else if (CURRENT.get() != null) CURRENT.remove();
    }

    public record Frame(PlayerModel<?> rig, Pose pose, boolean left) {
        public void anchor(ModelPart part, PoseStack stack) {
            Bone bone = bone(part);
            if (bone != Bone.TORSO && bone != Bone.HEAD && bone != Bone.MAIN_ARM && bone != Bone.OFF_ARM) return;
            var turn = pose.rotation(Bone.TORSO);
            if (turn == null) return;

            float x = (rig.rightLeg.x + rig.leftLeg.x) * .5f;
            float y = (rig.rightLeg.y + rig.leftLeg.y) * .5f;
            float z = (rig.rightLeg.z + rig.leftLeg.z) * .5f;
            if (bone == Bone.TORSO) {
                stack.rotateAround(turn, x / 16, y / 16, z / 16);
            } else {
                // 头和手臂的轨道已给出独立朝向，只让颈肩锚点随腰转动。
                float dx = part.x - x, dy = part.y - y, dz = part.z - z;
                var shift = turn.transform(new Vector3f(dx, dy, dz)).sub(dx, dy, dz);
                stack.translate(shift.x / 16, shift.y / 16, shift.z / 16);
            }
        }

        public void apply(ModelPart part, PoseStack stack) {
            Bone bone = bone(part);
            if (bone != null && bone != Bone.TORSO) pose.applyPart(stack, bone, part);
        }

        private Bone bone(ModelPart p) {
            if (p == rig.rightArm || p == rig.rightSleeve) return left ? Bone.OFF_ARM : Bone.MAIN_ARM;
            if (p == rig.leftArm || p == rig.leftSleeve) return left ? Bone.MAIN_ARM : Bone.OFF_ARM;
            if (p == rig.rightLeg || p == rig.rightPants) return left ? Bone.OFF_LEG : Bone.MAIN_LEG;
            if (p == rig.leftLeg || p == rig.leftPants) return left ? Bone.MAIN_LEG : Bone.OFF_LEG;
            if (p == rig.head || p == rig.hat) return Bone.HEAD;
            if (p == rig.body || p == rig.jacket) return Bone.TORSO;
            return null;
        }
    }

    public static void anchor(ModelPart part, PoseStack stack) {
        if (ACTIVE.isEmpty()) return;
        Frame frame = CURRENT.get();
        if (frame != null) frame.anchor(part, stack);
    }

    public static void part(ModelPart part, PoseStack stack) {
        if (ACTIVE.isEmpty()) return;
        Frame frame = CURRENT.get();
        if (frame != null) frame.apply(part, stack);
    }

    public static float lift() {
        Frame frame = CURRENT.get();
        return frame == null ? 0 : frame.pose.lift();
    }

    static boolean localArmsActive() {
        if (ACTIVE.isEmpty()) return false;
        Minecraft mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null || player.isInvisible() || player.isUsingItem()) return false;
        var pose = sample(player, mc.getTimer().getGameTimeDeltaPartialTick(true));
        return pose != null && (pose.armWeight(Bone.MAIN_ARM) > 0 || pose.armWeight(Bone.OFF_ARM) > 0);
    }

    public static Pose hand(AbstractClientPlayer player, float partial) {
        return ACTIVE.isEmpty() ? null : sample(player, partial);
    }
}
