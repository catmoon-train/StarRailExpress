package io.wifi.starrailexpress.client.model.entity;

import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.content.entity.NianBeastEntity;
import net.minecraft.client.animation.AnimationChannel;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class NianBeastModel extends HierarchicalModel<NianBeastEntity> {
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath("starrailexpress", "nian_beast"), "main");
    private static final AnimationDefinition HIND_STRIDE = hindTracks(NianBeastAnimations.RUN, true);
    private static final AnimationDefinition ROAR_TOP = hindTracks(NianBeastAnimations.ROAR, false);
    private static final AnimationDefinition ROAR_BRACE = hindTracks(NianBeastAnimations.ROAR, true);
    private final ModelPart root;
    private final ModelPart beast;
    private final ModelPart head;
    private final ModelPart crownTrim, ruffTrim, tailTrim;
    private final Map<String, Optional<ModelPart>> joints = new HashMap<>();
    private final Vector3f scratch = new Vector3f();

    public NianBeastModel(ModelPart root) {
        this.root = root;
        beast = root.getChild("beast");
        var body = beast.getChild("body");
        head = body.getChild("head");
        crownTrim = head.getChild("backvoice_crown");
        ruffTrim = body.getChild("backvoice_ruff");
        tailTrim = body.getChild("tail").getChild("tuft").getChild("backvoice_aurora");
        setBackvoice(false);
    }

    /** 渲染器复用同一模型，每次绘制都要按当前玩家重置三组局部饰件。 */
    public void setBackvoice(boolean enabled) {
        crownTrim.visible = ruffTrim.visible = tailTrim.visible = enabled;
    }

    /** 后腿的落点由奔跑或站定蓄力二选一，不能把两套关节角度直接相加。 */
    private static AnimationDefinition hindTracks(AnimationDefinition clip, boolean hind) {
        Map<String, List<AnimationChannel>> tracks = new HashMap<>();
        clip.boneAnimations().forEach((name, channels) -> {
            if (name.startsWith("hind") == hind) tracks.put(name, channels);
        });
        return new AnimationDefinition(clip.lengthInSeconds(), clip.looping(), tracks);
    }

    public static LayerDefinition createBodyLayer() {
        return NianBeastMesh.createBodyLayer();
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public Optional<ModelPart> getAnyDescendantWithName(String name) {
        return joints.computeIfAbsent(name, super::getAnyDescendantWithName);
    }

    @Override
    public void setupAnim(NianBeastEntity entity, float limbSwing, float amount, float age, float yaw, float pitch) {
        setBackvoice(entity.isBackvoice());
        var clock = SREGameTimeComponent.KEY.get(entity.level());
        float partial = clock.isTimeFrozen() ? 0 : Mth.frac(age);
        long now = clock.getTicksFromGameStart();
        float elapsed = Math.max(0, now - entity.startedAt() + partial);
        transition(entity.action(), elapsed, entity.previousAction(), entity.previousTick(),
                limbSwing, amount, now % 60 + partial, yaw, pitch);
        applyHurt(10 - entity.hurtTime + partial, entity.hurtStrength());
    }

    /** 在当帧基础姿势和视线之后叠加一次；头部枢轴位于颈根，四肢与躯干同级。 */
    public void applyHurt(float ageTicks, float strength) {
        if (ageTicks >= 0 && ageTicks < NianBeastAnimations.HURT.lengthInSeconds() * 20) {
            animateLayer(NianBeastAnimations.HURT, (long) (ageTicks * 50), Mth.clamp(strength, 0, 1));
        }
    }

    public void pose(String action, float elapsed, float limbSwing, float amount, float age, float yaw, float pitch) {
        transition(action, elapsed, "idle", 0, limbSwing, amount, age, yaw, pitch);
    }

    private static AnimationDefinition clip(String action) {
        return switch (action) {
            case "claw" -> NianBeastAnimations.CLAW;
            case "claw_left" -> NianBeastAnimations.CLAW_LEFT;
            case "charge" -> NianBeastAnimations.CHARGE;
            case "dash" -> NianBeastAnimations.DASH;
            case "roar" -> NianBeastAnimations.ROAR;
            case "stun" -> NianBeastAnimations.STUN;
            default -> null;
        };
    }

    void transition(String action, float elapsed, String previous, int previousTick,
                    float limbSwing, float amount, float age, float yaw, float pitch) {
        joints.values().forEach(part -> part.ifPresent(ModelPart::resetPose));
        head.resetPose();
        beast.xScale = beast.yScale = beast.zScale = 0.40f;
        // 仅被中途打断时淡出旧姿势。正常蓄力与突进的首尾关键帧已对齐。
        AnimationDefinition old = elapsed < 2 ? clip(previous) : null;
        float carry = skillWeight(old, previousTick) * (1 - elapsed / 2);
        AnimationDefinition skill = clip(action);
        float weight = skillWeight(skill, elapsed) * (1 - carry);
        float base = 1 - carry - weight;
        float stride = Mth.clamp(amount * 1.65f, 0, 1);
        long step = (long) (limbSwing * 105);
        animateLayer(NianBeastAnimations.IDLE, (long) (age * 50), base * (1 - stride));
        animateLayer(NianBeastAnimations.RUN, step, base * stride);
        // 被打断时也用同一采样帧和当前步态，避免先跳回原片时间或重新锁住后腿。
        float mobile = animateSkill(old, previousTick, carry, stride) + animateSkill(skill, elapsed, weight, stride);
        animateLayer(HIND_STRIDE, step, mobile * stride);
        float look = base + mobile * .36f;
        head.yRot += Mth.clamp(yaw, -35, 35) * Mth.DEG_TO_RAD * look;
        head.xRot += Mth.clamp(pitch, -18, 12) * Mth.DEG_TO_RAD * look;
    }

    private static boolean isClaw(AnimationDefinition skill) {
        return skill == NianBeastAnimations.CLAW || skill == NianBeastAnimations.CLAW_LEFT;
    }

    private static float skillWeight(AnimationDefinition skill, float elapsed) {
        if (skill == null) return 0;
        float remaining = skill.lengthInSeconds() * 20 - elapsed;
        if (remaining <= 0) return 0;
        if (!isClaw(skill) && skill != NianBeastAnimations.ROAR) return 1;
        float fade = Mth.clamp(remaining / 3, 0, 1);
        return Mth.clamp(elapsed, 0, 1) * fade * fade * (3 - 2 * fade);
    }

    /** 仅重映射片内采样时间，不改变技能时钟、淡出窗口和片尾。 */
    private static float sampleTick(AnimationDefinition skill, float tick) {
        if (isClaw(skill)) {
            // 先抬爪、短暂蓄势，最后一刻横扫；第 5 刻对齐原片第 3 刻的最远伸爪。
            if (tick < 2) return tick * .75f;
            if (tick < 4) return Mth.map(tick, 2, 4, 1.5f, 2);
            if (tick < 5) return tick - 2;
            return Mth.map(tick, 5, 10, 3, 10);
        }
        // 第 8 刻对齐原片第 4 刻的最大张口和仰头。
        if (skill == NianBeastAnimations.ROAR) return tick < 8 ? tick * .5f : Mth.map(tick, 8, 18, 4, 18);
        return tick;
    }

    /** 返回仍应参与后腿步态和视线混合的权重。 */
    private float animateSkill(AnimationDefinition skill, float elapsed, float weight, float stride) {
        if (weight <= 0) return 0;
        long millis = (long) (sampleTick(skill, elapsed) * 50);
        if (skill == NianBeastAnimations.ROAR) {
            animateLayer(ROAR_TOP, millis, weight);
            animateLayer(ROAR_BRACE, millis, weight * (1 - stride));
            return weight;
        }
        animateLayer(skill, millis, weight);
        return isClaw(skill) ? weight : 0;
    }

    private void animateLayer(AnimationDefinition clip, long millis, float weight) {
        if (weight > 0) KeyframeAnimations.animate(this, clip, millis, weight, scratch);
    }
}
