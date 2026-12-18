package org.agmas.noellesroles.wheelchair;

import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 底盘局部坐标系的升高量与两个倾斜分量。先倾斜，后绕世界竖轴转向。 */
public record ChairBodyPose(float height, float side, float forward) {
    public static final ChairBodyPose LEVEL = new ChairBodyPose(0, 0, 0);

    public ChairBodyPose(Vector3f data) { this(data.x, data.y, data.z); }
    Vector3f packed() { return new Vector3f(height, side, forward); }

    public Quaternionf rotation() {
        float up = (float) Math.sqrt(Math.max(0, 1 - side * side - forward * forward));
        return new Quaternionf().rotationTo(0, 1, 0, -side, up, -forward);
    }

    public Vec3 transform(Vec3 point) {
        if (side == 0 && forward == 0) return point.add(0, height, 0);
        return new Vec3(point.toVector3f().rotate(rotation())).add(0, height, 0);
    }

    public Vec3 world(Vec3 origin, float yaw, Vec3 point) {
        return WheelchairModuleEntity.worldAnchor(origin, yaw, transform(point));
    }

    ChairBodyPose lerp(ChairBodyPose next, float t) {
        return new ChairBodyPose(height + (next.height - height) * t,
            side + (next.side - side) * t, forward + (next.forward - forward) * t);
    }
}
