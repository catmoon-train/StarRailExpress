package org.agmas.noellesroles.game.roles.shinjuku.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import org.agmas.noellesroles.game.roles.shinjuku.client.ShinjukuActorMesh.Section;
import org.agmas.noellesroles.game.roles.shinjuku.client.ShinjukuActorMesh.Tile;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** 五条的立体五官与分束白发。图集的白色高光点用作纯色材质，细线不随脸部贴图像素化。 */
final class GojoHead {
    private static final Tile WHITE = new Tile(99, 11, 1, 1);
    private static final int INK = 0x222037, SKIN = 0xffe2d2, SHADOW = 0xeab9ac;
    private static final ShinjukuActorMesh JAW = new ShinjukuActorMesh(WHITE,
            new Section(-.24f, 1.28f, 2.76f, -1.47f), new Section(.16f, 2.69f, 4.42f, -.79f),
            new Section(.92f, 4.36f, 5.29f, -.355f), new Section(1.97f, 5.62f, 5.92f, -.04f),
            new Section(2.94f, 5.97f, 6), new Section(4.96f, 6.08f, 6), new Section(6, 5.7f, 5.42f));
    private static final ShinjukuActorMesh EAR = new ShinjukuActorMesh(WHITE,
            new Section(-.8f, .32f, .36f), new Section(.03f, .76f, .99f), new Section(.75f, .54f, .85f));
    private static final ShinjukuActorMesh CAP = new ShinjukuActorMesh(WHITE,
            new Section(2.16f, 5.36f, 2.85f, 1.59f), new Section(4.32f, 6.54f, 4.28f, 1.05f),
            new Section(5.12f, 6.55f, 6.47f), new Section(6.45f, 5.87f, 5.81f), new Section(7.19f, 3.3f, 3.1f));
    private static final Mesh FEATURES = features(), OPEN = eyes(false), CLOSED = eyes(true),
            SCAR = stitches(), HAIR = hair();

    private GojoHead() {}

    static void draw(PoseStack stack, VertexConsumer out, int light, int overlay, boolean shut,
                     boolean inherited, ShinjukuActorPose pose) {
        JAW.draw(stack.last(), out, light, overlay, 0xff000000 | SKIN);
        for (int side = -1; side <= 1; side += 2) {
            stack.pushPose();
            stack.translate(2.91f * side, 2.37f, -.02f);
            EAR.draw(stack.last(), out, light, overlay, 0xff000000 | SHADOW);
            stack.popPose();
        }
        FEATURES.draw(stack.last(), out, light, overlay);
        (shut ? CLOSED : OPEN).draw(stack.last(), out, light, overlay);
        if (inherited) SCAR.draw(stack.last(), out, light, overlay);
        CAP.draw(stack.last(), out, light, overlay, 0xffaec3db);
        stack.pushPose();
        stack.translate(0, 5.1f, 0);
        stack.mulPose(Axis.XP.rotationDegrees(.85f * pose.breath + 5 * pose.dash + 2.5f * pose.flinch));
        stack.translate(0, -5.1f, 0);
        HAIR.draw(stack.last(), out, light, overlay);
        stack.popPose();
    }

    private static Mesh features() {
        Mesh m = new Mesh();
        // 窄下颌、鼻尖和微微抬起的嘴角。
        m.face(0xf9d8c8, v(-.03, 2.41, 3.01), v(.19, 1.72, 3.02), v(-.08, 1.8, 3.19));
        m.face(0xffebdb, v(-.03, 2.41, 3.01), v(-.08, 1.8, 3.19), v(-.19, 1.83, 3.01));
        m.face(0xe6ac98, v(-.08, 1.8, 3.19), v(.19, 1.72, 3.02), v(.06, 1.69, 3.02));
        m.line(0x91545a, 3.04, .035, -.25, 1.78, -.14, 1.74);
        m.line(0xc98986, 3.04, .052, -.25, .61, .22, .6);
        for (int s : new int[]{-1, 1}) {
            m.fill(0xe8aea0, 3.013, s * 2.19, 3.95, s * .26, 4.52, s * 2.26, 4.87);
            m.fill(0xf5c4b6, 3.012, s * 2.05, 2.41, s * 1.38, 2.26, s * 2.03, 2.33);
            m.fill(0xab6266, 3.023, 0, .93, s * .84, 1.015 + s * .025, s * .42, .84);
            m.fill(INK, 3.036, 0, .94, s * .92, 1.06 + s * .025, s * .51, .91, 0, .855);
            m.fill(0xfff8ee, 3.049, 0, .909, s * .54, .96, s * .32, .89, 0, .865);
        }
        return m;
    }

    private static Mesh eyes(boolean shut) {
        Mesh m = new Mesh();
        for (int s : new int[]{-1, 1}) {
            m.line(0x9e867e, 3.028, .072, .48*s, 3.52, 1.72*s, 3.93, 2.12*s, 3.86);
            m.fill(0xfffffa, 3.044, .36*s, 3.53, 1.71*s, 4.02, 2.24*s, 3.89, 1.64*s, 3.87);
            if (shut) {
                m.line(INK, 3.08, .1, .37*s, 2.79, 1.23*s, 2.63, 2.12*s, 2.9);
                continue;
            }
            m.fill(0xfffcf8, 3.035, .34*s, 2.76, .89*s, 3.1, 1.55*s, 3.19, 2.11*s, 3.1,
                    1.89*s, 2.79, 1.49*s, 2.55, .87*s, 2.53);
            m.oval(0x133853, 1.2*s, 2.846, 3.05, .365, .36);
            m.oval(0x059be8, 1.2*s, 2.83, 3.059, .3, .316);
            m.oval(0x52f4ff, 1.2*s, 2.75, 3.068, .278, .215);
            m.oval(0x09467c, 1.2*s, 2.87, 3.077, .162, .204);
            m.oval(0x081731, 1.2*s, 2.86, 3.086, .086, .122);
            m.oval(0xffffff, 1.2*s-.14, 2.99, 3.096, .109, .079);
            m.oval(0xffffff, 1.2*s+.16, 2.69, 3.097, .045, .046);
            m.line(0x796375, 3.082, .044, .42*s, 3.13, 1.1*s, 3.39, 1.84*s, 3.38);
            m.line(INK, 3.109, .076, .33*s, 2.74, .78*s, 3.065, 1.15*s, 3.155, 1.52*s, 3.18, 2.11*s, 3.09);
            m.fill(INK, 3.115, 1.29*s, 3.16, 2.23*s, 3.23, 1.85*s, 2.81, 2*s, 3.06);
            m.line(0x584559, 3.066, .042, .77*s, 2.55, 1.39*s, 2.5, 1.82*s, 2.72);
            for (int i=0;i<3;i++) {
                double x = 1.63 + i*.17;
                m.line(0x4b425b, 3.121, .047, x*s, 3.14, (x+.132)*s, 3.35-i*.025);
                m.line(0x965f64, 3.035, .026, x*s, 2.51+i*.08, (x+.05)*s, 2.38+i*.08);
            }
        }
        return m;
    }

    private static Mesh stitches() {
        Mesh m = new Mesh();
        m.line(0x643440, 3.038, .066, -2.27,4.27, 0,4.48, 2.27,4.27);
        for (int i=-5;i<=5;i++) {
            double y = 4.48 - Math.abs(i)*.04;
            m.line(INK,3.05,.033, i*.39-.05,y+.1, i*.39+.06,y-.11);
        }
        return m;
    }

    private static Mesh hair() {
        Mesh m = new Mesh();
        // 从偏右发旋向两侧散开，后枕外翘，内层用较冷的色块压出层次。
        for (int i=-4;i<=4;i++) {
            double x = i*.64, outside = Math.abs(i)/4.0, split = i%2==0 ? .29 : -.26;
            m.lock(v(x*.62,5.32,-.75), v(x*1.43-.4,7.54,-1.9),
                    v(x*1.78-.25,8.98-2.56*outside+split,-2.54),1.06);
            m.lock(v(x*.59,5.12,.94), v(x*1.29-.59,7.75,1.76),
                    v(x*1.7+.48,9.72-3.48*outside-split,1.13),.96);
            m.lock(v(x*.96,5.33,-2.01), v(x*1.33,4.16,-3.6),
                    v(x*1.55,1.16+1.6*outside-split,-2.8),.96);
        }
        for (int s : new int[]{-1, 1}) {
            for (int i=0;i<6;i++) {
                double z = 2.32-i*.87, tilt = .39*Math.cos(2.36*i+s*.83);
                m.lock(v(2.36*s,5.3,z*.73), v(3.5*s,5.97+tilt,z),v((4.25+tilt)*s,5.24+tilt*2,z-.65),.8);
                m.lock(v(2.64*s,4.75,z*.81), v(3.81*s,4.57,z),v((3.9+tilt)*s,3.35+tilt,z-.7),.72);
                m.lock(v(2.69*s,4.26,z*.82), v(3.14*s,3.1,z),v((3.4+tilt)*s,1.84+tilt,z-.52),.54);
            }
            m.lock(v(2.4*s,5.6,2), v(3.24*s,4.7,2.26), v(2.75*s,1.54,2.08),.56);
        }
        // 额发分成向上翻的冠层、向下掠的刘海和几绺越过眉线的细发。
        for (int i=-3;i<=3;i++) {
            double x=i*.78;
            m.lock(v(.45+x*.49,5.3,2.12),v(x-.26,6.56,3.59),
                    v(x*1.49-.57,8.54-.58*Math.abs(i)-.43*(i%2),2.48),.89);
        }
        double[][] fringe = {{-3.29,3.38,-3.65}, {-2.47,2.23,-3.16}, {-2.28,3.57,-1.14},
                {-1.39,3.14,-1.64}, {-.34,2.89,-1.35}, {-.12,3.63,.82}, {.55,3.21,1.71},
                {1.92,3.37,1.11}, {2.29,2.51,2.86}, {3.12,2.97,3.37}};
        for (int i=0;i<fringe.length;i++) {
            double[] f=fringe[i]; double x=f[0], y=f[1], mid=f[2];
            double sway=.49*Math.sin(2.24*i);
            m.lock(v(.61+x*.54,6.61+sway,2.68),v(mid,5.23+sway,4.27),v(x,y,3.43-.037*x*x),.63);
            m.lock(v(.88+x*.42,6.6-sway,2.94),v(mid+.57,4.73,4.01),v(x+.21,y+.43,3.56-.04*x*x),.27);
            if (i%2==0) m.lock(v(.51,6.1,2.96),v(mid,6+sway,3.74),v(x-.86,4.55+sway,3.83-.06*x*x),.44);
        }
        return m;
    }

    // 建模时 X 向画面右侧、Z 向镜头，提交时转回人物面向 -Z 的坐标系。
    private static Vector3f v(double x, double y, double z) { return new Vector3f((float)x,(float)y,(float)z); }
    private record Point(Vector3f p, Vector3f n, int color) {}

    private static final class Mesh {
        private final List<Point> vertices = new ArrayList<>();

        void draw(PoseStack.Pose pose, VertexConsumer out, int light, int overlay) {
            for (Point q : vertices) {
                Vector3f p = q.p, n = q.n;
                out.addVertex(pose, -p.x, p.y, -p.z).setColor(q.color).setUv(99.5f/256, 11.5f/256)
                        .setOverlay(overlay).setLight(light).setNormal(pose, -n.x, n.y, -n.z);
            }
        }

        private void quad(int rgb, Vector3f a, Vector3f b, Vector3f c, Vector3f d) {
            Vector3f n = new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a));
            if (n.lengthSquared() < 1e-12f) return;
            n.normalize();
            for (Vector3f p : new Vector3f[]{a,b,c,d}) vertices.add(new Point(p, n, 0xff000000 | rgb));
        }

        void face(int rgb, Vector3f a, Vector3f b, Vector3f c) {
            if ((b.x-a.x)*(c.y-a.y) < (b.y-a.y)*(c.x-a.x)) quad(rgb, a,c,b,b);
            else quad(rgb, a,b,c,c);
        }

        void fill(int color, double z, double... xy) {
            for (int i=4; i<xy.length; i+=2) face(color, v(xy[0],xy[1],z),
                    v(xy[i-2],xy[i-1],z), v(xy[i],xy[i+1],z));
        }

        void line(int color, double z, double w, double... xy) {
            for (int i=2; i<xy.length; i+=2) {
                double x=xy[i-2], y=xy[i-1], a=xy[i], b=xy[i+1], k=w*.5/Math.hypot(a-x,b-y);
                double dx=(b-y)*k, dy=(x-a)*k;
                fill(color,z,x+dx,y+dy,a+dx,b+dy,a-dx,b-dy,x-dx,y-dy);
            }
        }

        void oval(int color, double x, double y, double z, double w, double h) {
            for (int i=0;i<14;i++) {
                double a = i*Math.PI/7, b = (i+1)*Math.PI/7;
                face(color, v(x,y,z), v(x+w*Math.cos(a),y+h*Math.sin(a),z), v(x+w*Math.cos(b),y+h*Math.sin(b),z));
            }
        }

        /** 沿二次曲线扫掠菱形截面，发梢向外折；亮面、转折、背光面分色，不做透明发片。 */
        void lock(Vector3f root, Vector3f bend, Vector3f tip, double radius) {
            Vector3f path = new Vector3f(tip).sub(root).normalize();
            Vector3f front = v(root.x*.32, .18, root.z);
            Vector3f across = new Vector3f(path).cross(front).normalize();
            Vector3f ridge = new Vector3f(across).cross(path);
            Vector3f[] prev = null;
            for (int i=0;i<=4;i++) {
                float t=i*.25f, q=1-t;
                Vector3f center = new Vector3f(root).mul(q*q).fma(2*t*q,bend).fma(t*t,tip);
                float width = (float)radius * switch (i) { case 0 -> .77f; case 1 -> 1; case 2 -> .8f; case 3 -> .42f; default -> .006f; };
                Vector3f[] ring = {new Vector3f(center).fma(width,across), new Vector3f(center).fma(width*.66f,ridge),
                        new Vector3f(center).fma(-width,across), new Vector3f(center).fma(-width*.6f,ridge)};
                if (prev != null) for (int j=0;j<4;j++) {
                    int k=(j+1)%4;
                    int color = switch (j) {
                        case 0 -> i == 1 ? 0xc0d1e6 : 0xffffff;
                        case 1 -> i < 3 ? 0xafc5e1 : 0xe4f2ff;
                        case 2 -> i < 3 ? 0x748ba9 : 0xb0c7e7;
                        default -> i < 3 ? 0x9ab1ce : 0xe1ecff;
                    };
                    quad(color,prev[j],ring[j],ring[k],prev[k]);
                }
                prev=ring;
            }
        }
    }
}
