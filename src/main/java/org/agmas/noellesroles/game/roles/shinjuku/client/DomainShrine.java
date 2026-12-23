package org.agmas.noellesroles.game.roles.shinjuku.client;

import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.shinjuku.client.ShinjukuDomainRenderer.Frame;

import java.util.ArrayList;
import java.util.List;

import static org.agmas.noellesroles.game.roles.shinjuku.client.DomainMesh.*;

/** 御厨子：攒尖双檐、骨制斗栱、门内的獠牙和食龛。模型只构建一次，镜像使用同一批面。 */
final class DomainShrine {
    private static final int IVORY = 0xffe6c2, BONE = 0xdcb899, OCHRE = 0x9a574a,
            BLOOD = 0xb51b21, INK = 0x180811, SLATE = 0x31101b;
    private static final List<Face> FACES = new ArrayList<>();
    private record Face(Vec3 a, Vec3 b, Vec3 c, int color) {}
    private static final Vec3[] POINTS, REFLECTION;
    private static final int[] INDICES;

    static {
        // 由背板向正面铺设，内景不写深度，玩家永远可见。
        box(-.826, .018, 0, .079, .228, .166, SLATE);
        box(-.736, .061, 0, .023, .16, .13, INK);
        for (int i = 0; i < 4; i++) {
            box(-.831 + i * .013, .001 + .012 * i, 0, .152 - .027 * i, .012, .225 - i * .016, i % 2 == 0 ? OCHRE : BONE);
        }
        for (int sign : new int[]{-1, 1}) {
            for (int i = 0; i < 3; i++) {
                double x = -.868 + i * .069, z = sign * .154;
                box(x, .042, z, .022, .207, .021, IVORY);
                for (int j = 0; j < 3; j++) box(x, .194 + j * .014, z, .03 + j * .01, .012, .032 + j * .013, j == 1 ? BLOOD : BONE);
                box(x, .046, z, .027, .031, .026, OCHRE);
                box(x, .079, z, .025, .007, .023, BLOOD);
            }
            // 两侧颌骨外翻，靠内的小牙更密。
            for (int j = 0; j < 8; j++) {
                double z = sign * (.008 + j * .0155), drop = j == 6 ? .068 : .018 + hash(j + 22) * .023;
                spike(new Vec3(-.69, .205 - j * .002, z), new Vec3(-.676, .198 - j * .002 - drop, z * .86), .009);
                spike(new Vec3(-.689, .047, z), new Vec3(-.673, .06 + drop * .64, z * .91), .008);
            }
            for (int j = 0; j < 4; j++) {
                double z = sign * (.159 + .028 * j);
                spike(new Vec3(-.719, .05, z), new Vec3(-.676, .174 - .024 * j, z * 1.24), .023);
            }
            // 眼窝中保留朱红月牙和一线金瞳。
            Vec3 l = new Vec3(-.702, .153, sign * .018), r = new Vec3(-.702, .175, sign * .1);
            panel(l, new Vec3(-.702, .168, sign * .052), r, new Vec3(-.702, .138, sign * .067), BLOOD);
            panel(l, new Vec3(-.692, .159, sign * .055), r, new Vec3(-.692, .15, sign * .055), 0xff9f61);
        }
        box(-.805, .199, 0, .128, .023, .199, BONE);
        box(-.805, .217, 0, .131, .007, .21, BLOOD);
        roof(.225, .295, .166, .302);
        box(-.8, .294, 0, .067, .055, .112, OCHRE);
        for (int i = -4; i <= 4; i++) box(-.727, .295, .024 * i, .006, .044, .005, IVORY);
        roof(.327, .405, .119, .206);
        box(-.8, .402, 0, .029, .015, .125, IVORY);
        for (int sign : new int[]{-1, 1}) {
            spike(new Vec3(-.8, .404, sign * .099), new Vec3(-.796, .471, sign * .18), .019);
            spike(new Vec3(-.8, .405, sign * .081), new Vec3(-.77, .45, sign * .133), .011);
        }
        spike(new Vec3(-.666, .268, 0), new Vec3(-.666, .197, 0), .024);
        // 同一屋脊上的端点被多组瓦片共享，倒影每帧只投影一次。
        var index = new java.util.LinkedHashMap<Vec3, Integer>();
        INDICES = new int[FACES.size() * 3];
        int cursor = 0;
        for (Face face : FACES) {
            for (Vec3 point : new Vec3[]{face.a, face.b, face.c}) {
                INDICES[cursor++] = index.computeIfAbsent(point, ignored -> index.size());
            }
        }
        POINTS = index.keySet().toArray(Vec3[]::new);
        REFLECTION = new Vec3[POINTS.length];
    }

    private static void panel(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color) {
        FACES.add(new Face(a, b, c, color));
        FACES.add(new Face(c, d, a, color));
    }

    private static void box(double x, double y, double z, double dx, double dy, double dz, int rgb) {
        Vec3 a = new Vec3(x - dx, y, z - dz), b = a.add(2 * dx, 0, 0), c = b.add(0, 0, 2 * dz), d = a.add(0, 0, 2 * dz);
        Vec3 e = a.add(0, dy, 0), f = b.add(0, dy, 0), g = c.add(0, dy, 0), h = d.add(0, dy, 0);
        panel(a, b, f, e, (rgb & 0xfefefe) >> 1);
        panel(c, d, h, g, (rgb & 0xfefefe) >> 1);
        panel(b, c, g, f, rgb);
        panel(e, f, g, h, rgb == INK || rgb == SLATE ? OCHRE : IVORY);
    }

    private static void spike(Vec3 base, Vec3 tip, double w) {
        Vec3 a = base.add(-w, 0, -w), b = base.add(w, 0, -w), c = base.add(w, 0, w), d = base.add(-w, 0, w);
        FACES.add(new Face(a, b, tip, OCHRE));
        FACES.add(new Face(c, d, tip, BONE));
        FACES.add(new Face(b, c, tip, IVORY));
    }

    private static Vec3 tile(double y, double peak, double depth, double width, int side, double k, double t) {
        double lift = k * k * k * k;
        return new Vec3(-.8 + side * depth * (1 - t), y + (peak - y) * t * t + lift * (1 - t) * .032,
                k * width * (1 - .57 * t));
    }

    private static void roof(double y, double peak, double depth, double width) {
        for (int side : new int[]{-1, 1}) for (int i = -14; i < 14; i++) {
            double k = i / 14.0, l = (i + 1) / 14.0;
            Vec3 a = tile(y, peak, depth, width, side, k, 0), b = tile(y, peak, depth, width, side, l, 0);
            panel(a.add(0, -.015, 0), b.add(0, -.015, 0), b, a, (i & 1) == 0 ? IVORY : OCHRE);
            for (int j = 1; j <= 3; j++) {
                Vec3 c = tile(y, peak, depth, width, side, l, j / 3.0), d = tile(y, peak, depth, width, side, k, j / 3.0);
                panel(a, b, c, d, (i & 1) == 0 ? SLATE : 0x51202b);
                panel(a, a.lerp(b, .09), d.lerp(c, .09), d, j == 3 ? BONE : OCHRE);
                a = d;
                b = c;
            }
        }
    }

    static void draw(DomainMesh mesh, Frame f) {
        double alpha = f.alpha() * smooth((f.eye().x + .63) * 4) * smooth((f.cut() + .68) * 8);
        if (alpha <= 0) return;
        // 真实的水下模型会被地图方块挡住，故把倒影沿视线投回水面。
        if (f.eye().y > .002 && !f.low()) {
            for (int i = 0; i < POINTS.length; i++) REFLECTION[i] = reflect(POINTS[i], f);
            int cursor = 0;
            for (Face face : FACES) {
                Vec3 a = REFLECTION[INDICES[cursor++]], b = REFLECTION[INDICES[cursor++]], c = REFLECTION[INDICES[cursor++]];
                if (Math.max(a.x, Math.max(b.x, c.x)) > f.cut()) continue;
                int rgb = face.color == IVORY || face.color == BONE ? 0xf79d75 : 0x23020a;
                double fade = .36 - .24 * face.a.y;
                mesh.tri(a, b, c, tint(rgb, fade * alpha));
            }
        }
        for (Face face : FACES) {
            if (Math.max(face.a.x, Math.max(face.b.x, face.c.x)) > f.cut()) continue;
            mesh.tri(face.a, face.b, face.c, tint(face.color, alpha));
        }
    }

    private static Vec3 reflect(Vec3 point, Frame f) {
        double t = f.eye().y / (f.eye().y + point.y);
        double x = f.eye().x + (point.x - f.eye().x) * t;
        double z = f.eye().z + (point.z - f.eye().z) * t;
        double wave = Math.sin(x * 138 + z * 15 + f.time() * .11);
        return new Vec3(x + wave * .003, .0003, z + wave * .0016);
    }
}
