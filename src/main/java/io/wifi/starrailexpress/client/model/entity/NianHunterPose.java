package io.wifi.starrailexpress.client.model.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import org.joml.Quaternionf;

/** 每帧在原版算好的持物姿势上叠加一次；年龄单位为刻，-1 表示未触发。 */
public final class NianHunterPose {
    private NianHunterPose() {}

    public static void apply(PlayerModel<?> model, float hurtAge, float bashAge) {
        apply(model, hurtAge, bashAge, false);
    }

    public static void apply(PlayerModel<?> model, float hurtAge, float bashAge, boolean leftHand) {
        float hit = pulse(hurtAge, 1.5f, 10);
        float jab = thrust(bashAge);
        if (hit == 0 && jab == 0) return;
        hit *= hit;
        float side = leftHand ? -1 : 1;
        var main = leftHand ? model.leftArm : model.rightArm;
        var off = leftHand ? model.rightArm : model.leftArm;

        // 只改人形模型每帧重算的字段；不移动根、腰部支点或双腿。
        model.body.xRot += .09f * jab - .16f * hit;
        model.body.yRot -= side * .19f * jab;
        main.y -= .5f * hit;
        off.y -= .5f * hit;
        main.z += .85f * hit - 2f * jab;
        off.z += .85f * hit + .95f * jab;
        main.xRot -= .16f * hit + .19f * jab;
        off.xRot += .14f * jab - .16f * hit;
        main.yRot -= side * .17f * jab;
        main.zRot += side * (.09f * hit + .24f * jab);
        off.zRot -= side * .09f * hit;
        model.jacket.copyFrom(model.body);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
    }

    public static void firstPerson(PoseStack stack, boolean leftHand, float bashAge) {
        float jab = thrust(bashAge);
        if (jab == 0) return;
        float side = leftHand ? -1 : 1;
        stack.translate(-side * .18f * jab, .1f * jab, -.24f * jab);
        // 绕原版持物锚点翻腕，不绕相机画大弧。
        stack.rotateAround(new Quaternionf().rotationYXZ(side * .38f * jab, .12f * jab, side * .32f * jab),
                side * .56f, -.52f, -.72f);
    }

    private static float thrust(float age) {
        // 先收肩一刻，第二刻顶出，余下四刻回到持枪姿势。
        return pulse(age - 1, 1, 5) - .25f * pulse(age, 1, 2);
    }

    private static float pulse(float age, float peak, float end) {
        if (!(age > 0 && age < end)) return 0;
        float t = age < peak ? age / peak : (end - age) / (end - peak);
        return t * t * (3 - 2 * t);
    }
}
