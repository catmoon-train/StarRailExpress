package org.agmas.noellesroles.game.modes.biohazard.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardGunSpec;
import org.agmas.noellesroles.game.modes.biohazard.content.BioGunItem;

/** 同一次实体渲染中，手臂、袖子和手持层使用相同的角度，不累加资源包动画。 */
public final class BioGunThirdPersonPose {
    static final float INWARD_YAW = 0.19F;
    private static final ThreadLocal<BioGunThirdPersonPose> CURRENT = new ThreadLocal<>();

    private final HumanoidModel<?> model;
    private final LivingEntity owner;
    private final boolean smallHead;
    private Rotation right;
    private Rotation left;

    private BioGunThirdPersonPose(HumanoidModel<?> model, LivingEntity owner) {
        this.model = model;
        this.owner = owner;
        this.smallHead = model instanceof PlayerModel<?> &&
                org.agmas.noellesroles.game.modes.breach.client.TeamSight.participant(owner);
    }

    // 嵌套绘制其它实体（包括空手实体）时不能复用外层的玩家模型姿态。
    public static BioGunThirdPersonPose begin(EntityModel<?> model, LivingEntity entity) {
        BioGunThirdPersonPose previous = CURRENT.get();
        if (model instanceof HumanoidModel<?> humanoid && (entity.getMainHandItem().getItem() instanceof BioGunItem
                || entity.getOffhandItem().getItem() instanceof BioGunItem
                || model instanceof PlayerModel<?> && org.agmas.noellesroles.game.modes.breach.client.TeamSight.participant(entity))) {
            CURRENT.set(new BioGunThirdPersonPose(humanoid, entity));
        } else if (previous != null) {
            CURRENT.remove();
        }
        return previous;
    }

    public static void restore(BioGunThirdPersonPose previous) {
        if (previous != null) CURRENT.set(previous);
        else if (CURRENT.get() != null) CURRENT.remove();
    }

    public static void setup(HumanoidModel<?> model, LivingEntity entity, float yaw, float pitch) {
        var main = entity.getMainHandItem();
        var off = entity.getOffhandItem();
        if (!(main.getItem() instanceof BioGunItem) && !(off.getItem() instanceof BioGunItem)) return;

        // 取 setupAnim 的相对视角，不读 EMF 可能重写的头部旋转。
        float lookYaw = Mth.clamp(Mth.wrapDegrees(yaw), -60F, 60F) * Mth.DEG_TO_RAD;
        float lookPitch = Mth.clamp(pitch, -60F, 60F) * Mth.DEG_TO_RAD;
        var anim = BioGunClientAnimState.sample(entity.getUUID());
        float drop = anim.reloading ? 0.25F * Mth.sin(anim.reloadProgress * Mth.PI) : 0F;
        int sign = entity.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        Rotation primary = null;
        Rotation secondary = null;
        if (main.getItem() instanceof BioGunItem gun) {
            var spec = gun.spec();
            primary = hold(spec, sign, lookYaw, lookPitch, anim.recoil, drop);
            if (off.isEmpty() && spec.isTwoHandedGrip()) {
                float reach = (spec.isSidearm() ? 0.83F : 0.74F) + drop * 0.32F;
                secondary = new Rotation(primary.pitch + 0.06F + drop * 0.28F, lookYaw + reach * sign, -0.06F * sign);
            }
        }
        if (off.getItem() instanceof BioGunItem gun) {
            secondary = hold(gun.spec(), -sign, lookYaw, lookPitch, anim.recoil, drop);
        }

        Rotation right = sign > 0 ? primary : secondary;
        Rotation left = sign > 0 ? secondary : primary;
        if (right != null) right.apply(model.rightArm);
        if (left != null) left.apply(model.leftArm);
        BioGunThirdPersonPose current = CURRENT.get();
        if (current != null && current.model == model && current.owner == entity) {
            current.right = right;
            current.left = left;
        }
    }

    private static Rotation hold(BiohazardGunSpec spec, int sign, float yaw, float pitch, float recoil, float drop) {
        float kick = recoil * (spec.hasScopeOverlay() ? 0.24F : spec.isSidearm() ? 0.19F : 0.13F);
        return new Rotation(-Mth.HALF_PI + pitch - kick + drop, yaw - INWARD_YAW * sign,
                -drop * (spec.hasRevolvingCylinder() ? 1.1F : 0.55F) * sign);
    }

    // EMF 可以在 setupAnim 后再写部件，只在实际使用该部件时恢复目标旋转。
    public static boolean scaleHead(ModelPart part) {
        var pose = CURRENT.get();
        return pose != null && pose.smallHead && (part == pose.model.head || part == pose.model.hat);
    }

    public static void align(ModelPart part) {
        BioGunThirdPersonPose pose = CURRENT.get();
        if (pose == null) return;
        HumanoidModel<?> model = pose.model;
        if (part == model.rightArm && pose.right != null) pose.right.apply(part);
        else if (part == model.leftArm && pose.left != null) pose.left.apply(part);
        else if (model instanceof PlayerModel<?> player) {
            if (part == player.rightSleeve && pose.right != null) {
                part.copyFrom(model.rightArm);
                pose.right.apply(part);
            } else if (part == player.leftSleeve && pose.left != null) {
                part.copyFrom(model.leftArm);
                pose.left.apply(part);
            }
        }
    }

    private record Rotation(float pitch, float yaw, float roll) {
        void apply(ModelPart part) {
            part.setRotation(pitch, yaw, roll);
        }
    }
}
