package org.agmas.noellesroles.client.dragon;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.Vec3;

/** 图集左半为鳞甲，右半为翼膜。所有部件共用同一批顶点，发光部分单独指定满亮度。 */
abstract class DragonMesh {
    private final PoseStack poses;
    private final VertexConsumer out;
    private final int light;

    DragonMesh(PoseStack poses, VertexConsumer out, int light) {
        this.poses = poses;
        this.out = out;
        this.light = light;
    }

    void push(double x, double y, double z) {
        poses.pushPose();
        move(x, y, z);
    }

    void pop() { poses.popPose(); }
    void move(double x, double y, double z) { poses.translate(x, y, z); }
    void pitch(float degrees) { poses.mulPose(Axis.XP.rotationDegrees(degrees)); }
    void yaw(float degrees) { poses.mulPose(Axis.YP.rotationDegrees(degrees)); }
    void roll(float degrees) { poses.mulPose(Axis.ZP.rotationDegrees(degrees)); }

    void box(int tint, float x, float y, float z, float w, float h, float d) {
        cube(tint, light, x, y, z, w, h, d);
    }

    void glow(int tint, float x, float y, float z, float w, float h, float d) {
        cube(tint, LightTexture.FULL_BRIGHT, x, y, z, w, h, d);
    }

    private void cube(int tint, int uv2, float x, float y, float z, float w, float h, float d) {
        float l = x - w / 2, r = x + w / 2, b = y - h / 2, t = y + h / 2, f = z - d / 2, a = z + d / 2;
        face(tint, uv2, l,t,f,  w,0,0,  0,-h,0);
        face(tint, uv2, r,t,a, -w,0,0,  0,-h,0);
        face(tint, uv2, r,t,f,  0,0,d,  0,-h,0);
        face(tint, uv2, l,t,a,  0,0,-d, 0,-h,0);
        face(tint, uv2, l,t,a,  w,0,0,  0,0,-d);
        face(tint, uv2, l,b,f,  w,0,0,  0,0,d);
    }

    /** 轴对齐的两条边，叉积只有一个非零分量。 */
    private void face(int tint, int uv2, float x, float y, float z,
                      float ax, float ay, float az, float bx, float by, float bz) {
        float nx = Math.signum(ay * bz - az * by);
        float ny = Math.signum(az * bx - ax * bz);
        float nz = Math.signum(ax * by - ay * bx);
        float u = Math.min(31.9f, Math.abs(ax + ay + az));
        float v = Math.min(31.9f, Math.abs(bx + by + bz));
        vertex(x, y, z, 0, 0, tint, uv2, nx, ny, nz);
        vertex(x+ax, y+ay, z+az, u, 0, tint, uv2, nx, ny, nz);
        vertex(x+ax+bx, y+ay+by, z+az+bz, u, v, tint, uv2, nx, ny, nz);
        vertex(x+bx, y+by, z+bz, 0, v, tint, uv2, nx, ny, nz);
    }

    /** 翼骨和翼膜共用关节点，收翼和弯折时不会分离。 */
    void bone(int tint, Vec3 start, Vec3 end, float thickness) {
        Vec3 delta = end.subtract(start);
        float length = (float) delta.length();
        push(start.x, start.y, start.z);
        poses.mulPose(Axis.YP.rotation((float) Math.atan2(delta.x, delta.z)));
        poses.mulPose(Axis.XP.rotation((float) Math.atan2(-delta.y, delta.horizontalDistance())));
        box(tint, 0, 0, length / 2, thickness, thickness, length + 0.3f);
        pop();
    }

    /** 以一对反向三角面分别计算上下翼的光照，避免从下方仰视时翼膜消失。 */
    void web(Vec3 root, Vec3 a, Vec3 b, int tint, float ua, float ub) {
        Vec3 n = a.subtract(root).cross(b.subtract(root)).normalize();
        triangle(root, a, b, tint, ua, ub, n);
        triangle(root, b, a, tint, ub, ua, n.scale(-1));
    }

    private void triangle(Vec3 root, Vec3 a, Vec3 b, int tint, float ua, float ub, Vec3 n) {
        float nx = (float) n.x, ny = (float) n.y, nz = (float) n.z;
        vertex((float) root.x, (float) root.y, (float) root.z, 48, 0, 0xff3425, light, nx, ny, nz);
        vertex((float) a.x, (float) a.y, (float) a.z, ua, 31.9f, tint, light, nx, ny, nz);
        vertex((float) b.x, (float) b.y, (float) b.z, ub, 31.9f, tint, light, nx, ny, nz);
        vertex((float) root.x, (float) root.y, (float) root.z, 48, 0, 0xff3425, light, nx, ny, nz);
    }

    private void vertex(float x, float y, float z, float u, float v, int rgb, int uv2, float nx, float ny, float nz) {
        PoseStack.Pose pose = poses.last();
        out.addVertex(pose, x, y, z).setColor(0xff000000 | rgb).setUv(u / 64, v / 32)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(uv2).setNormal(pose, nx, ny, nz);
    }
}
