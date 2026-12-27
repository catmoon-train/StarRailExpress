package org.agmas.noellesroles.wheelchair;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import java.util.function.Predicate;

/** 将底盘和车体局部盒的八个角投影到世界轴，保持实体原点居中。 */
final class ChairCollisionBounds {
    private final ChairBodyPose pose;
    private final float yaw;
    private double halfX, halfZ, maxY;
    private double minY = Double.POSITIVE_INFINITY;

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

    Vector3f size(boolean supported) {
        // 将原来的离地间隙填入主盒，保留原防钻缝高度，并覆盖倾斜后的最高点。
        double clearance = supported ? Math.clamp(.125 + minY, 0.0, .3) : 0;
        double top = Math.max(maxY, clearance + Math.max(.56, maxY - minY));
        return new Vector3f((float)(2 * halfX), (float)top, (float)(2 * halfZ));
    }

    static AABB box(Vec3 base, Vector3f size) {
        return new AABB(base.x - size.x * .5, base.y, base.z - size.z * .5,
                base.x + size.x * .5, base.y + size.y, base.z + size.z * .5);
    }

    // 水平转向与顶部升高分别尝试，避免贴墙时连车顶也无法更新。受阻部分下一刻重试。
    static Vector3f fit(Vector3f previous, Vector3f target, Predicate<Vector3f> free) {
        boolean wider = target.x > previous.x || target.z > previous.z;
        boolean taller = target.y > previous.y;
        if ((!wider && !taller) || free.test(target)) return target;
        if (!wider) return new Vector3f(target.x, previous.y, target.z);
        if (!taller) return new Vector3f(previous.x, target.y, previous.z);
        var raised = new Vector3f(previous.x, target.y, previous.z);
        if (free.test(raised)) return raised;
        var turned = new Vector3f(target.x, previous.y, target.z);
        return free.test(turned) ? turned : previous;
    }
}
