package org.agmas.noellesroles.wheelchair;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** 将底盘和车体局部盒的八个角投影到世界轴，保持实体原点居中。 */
final class ChairCollisionBounds {
    private final ChairBodyPose pose;
    private final float yaw;
    private double halfX, halfZ, maxY;
    double minY = Double.POSITIVE_INFINITY;

    ChairCollisionBounds(ChairBodyPose pose, float yaw) {
        this.pose = pose;
        this.yaw = yaw;
    }

    void add(Vec3 origin, float heading, double x, double z, double height) {
        float radians = (float)Math.toRadians(-heading);
        for (int i = 0; i < 8; i++) {
            Vec3 corner = new Vec3((i & 1) == 0 ? -x : x, (i & 2) == 0 ? 0 : height, (i & 4) == 0 ? -z : z);
            Vec3 p = pose.world(Vec3.ZERO, yaw, origin.add(corner.yRot(radians)));
            halfX = Math.max(halfX, Math.abs(p.x));
            halfZ = Math.max(halfZ, Math.abs(p.z));
            minY = Math.min(minY, p.y);
            maxY = Math.max(maxY, p.y);
        }
    }

    Vector3f size() {
        return new Vector3f((float)(2 * halfX), (float)Math.max(.56, maxY - minY), (float)(2 * halfZ));
    }
}
