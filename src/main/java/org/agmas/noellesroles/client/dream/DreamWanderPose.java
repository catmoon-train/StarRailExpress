package org.agmas.noellesroles.client.dream;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** 只在一次绘制中叠加动作。内外层分别保存，不能假定其他渲染器给它们设置了相同的姿势。 */
@Environment(EnvType.CLIENT)
public final class DreamWanderPose {
    private DreamWanderPose() {}

    private record Saved(ModelPart part, float y, float z, float pitch, float yaw, float roll, boolean visible) {
        Saved(ModelPart part) {
            this(part, part.y, part.z, part.xRot, part.yRot, part.zRot, part.visible);
        }

        void restore() {
            part.y = y;
            part.z = z;
            part.xRot = pitch;
            part.yRot = yaw;
            part.zRot = roll;
            part.visible = visible;
        }
    }

    public static void draw(PlayerModel<?> model, DreamActor actor, float partialTick, Runnable render) {
        DreamActor.WanderAction action = actor.getWanderAction();
        if (action == DreamActor.WanderAction.WALK) {
            render.run();
            return;
        }
        Saved[] saved = {new Saved(model.head), new Saved(model.hat), new Saved(model.body), new Saved(model.jacket),
                new Saved(model.rightArm), new Saved(model.rightSleeve), new Saved(model.leftArm), new Saved(model.leftSleeve)};
        try {
            pose(model, action, actor.actionTime(partialTick));
            render.run();
        } finally {
            for (Saved part : saved) part.restore();
        }
    }

    private static void pose(PlayerModel<?> model, DreamActor.WanderAction action, float t) {
        float amount = Mth.clamp((action.duration == 0 ? t : Math.min(t, action.duration - t)) / 7F, 0F, 1F);
        float weight = amount * amount * (3F - 2F * amount);
        ModelPart right = model.rightArm;
        ModelPart left = model.leftArm;
        float bend = 0F;
        switch (action) {
            case HEADLESS -> {
                model.head.visible = model.hat.visible = false;
                return;
            }
            case RUN_THROUGH -> {
                bend = 0.23F;
                right.zRot += 0.13F * weight;
                left.zRot -= 0.13F * weight;
            }
            case WAIT -> model.head.zRot += weight * 0.11F * Mth.sin(t * 0.1F);
            case LOOK_BACK -> model.head.zRot -= 0.14F * weight;
            case CHECK_WRIST -> {
                arm(left, weight, -1.24F, 0.53F, 0.22F);
                arm(right, weight, -1.04F + 0.1F * Mth.sin(t * 0.55F), -0.68F, -0.24F);
            }
            case STRETCH -> {
                float lift = Math.min(weight, t / 15F);
                float sway = 0.13F * Mth.sin(t * 0.15F);
                arm(right, lift, -2.96F, 0F, -0.36F + sway);
                arm(left, lift, -2.96F, 0F, 0.36F + sway);
                bend = -0.1F;
            }
            case SHIVER -> {
                float tremble = 0.075F * Mth.sin(t * 1.5F);
                arm(right, weight, -0.88F + tremble, -1.22F, -0.49F);
                arm(left, weight, -0.72F + tremble, 1.18F, 0.48F);
                model.head.zRot += tremble * weight;
                bend = 0.14F;
            }
            case RUB_EYES -> {
                arm(right, weight, -2.37F + 0.09F * Mth.sin(t * 0.62F), -0.5F, 0.12F);
                model.head.zRot -= 0.2F * weight;
            }
            case INSPECT_FLOOR -> {
                bend = 0.56F;
                arm(right, weight, -0.42F + 0.22F * Mth.sin(t * 0.16F), 0F, 0F);
                arm(left, weight, 0.38F, 0F, -0.28F);
            }
            case WAVE -> arm(right, weight, -2.73F, 0F, -0.52F + 0.41F * Mth.sin(t * 0.54F));
            case BOW -> {
                bend = 0.55F * Mth.sin(t * Mth.PI / action.duration);
                arm(right, weight, -0.92F, -1.3F, -0.55F);
            }
            case BECKON -> arm(left, weight, -1.75F + 0.56F * Mth.sin(t * 0.48F), 0.16F, -0.24F);
            case SHAKE_HEAD -> model.head.zRot += weight * 0.08F * Mth.sin(t * 0.48F);
            case POINT -> arm(right, weight, -1.52F, 0.45F, 0F);
            case YIELD -> arm(left, weight, -0.95F, -0.77F, -0.5F);
            case SMOKE_TOSS -> {
                float reach = Mth.clamp((t - 9F) / 6F, 0F, 1F);
                arm(right, weight * Mth.clamp((28F - t) / 10F, 0F, 1F), Mth.lerp(reach, 0.45F, -1.63F), 0F, 0F);
            }
        }
        // 躯干绕髋部前倾；只动模型，不改玩家碰撞箱或实体 Pose。
        float angle = weight * bend;
        model.body.xRot += angle;
        float dy = 12F * (1F - Mth.cos(angle));
        float dz = -12F * Mth.sin(angle);
        model.body.y += dy;
        model.body.z += dz;
        model.head.y += dy;
        model.head.z += dz;
        right.y += dy;
        right.z += dz;
        left.y += dy;
        left.z += dz;
        follow(model.hat, model.head);
        follow(model.jacket, model.body);
        follow(model.rightSleeve, right);
        follow(model.leftSleeve, left);
    }

    private static void arm(ModelPart arm, float weight, float pitch, float yaw, float roll) {
        arm.xRot = Mth.lerp(weight, arm.xRot, pitch);
        arm.yRot = Mth.lerp(weight, arm.yRot, yaw);
        arm.zRot = Mth.lerp(weight, arm.zRot, roll);
    }

    private static void follow(ModelPart layer, ModelPart base) {
        layer.y = base.y;
        layer.z = base.z;
        layer.xRot = base.xRot;
        layer.yRot = base.yRot;
        layer.zRot = base.zRot;
    }
}
