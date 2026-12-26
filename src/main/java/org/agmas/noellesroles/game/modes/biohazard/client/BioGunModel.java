package org.agmas.noellesroles.game.modes.biohazard.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardGunSpec;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;

/** 以主手为原点，造型坐标为千分之一格，前方为 -Z。仅初始化时构建各运动组。 */
final class BioGunModel {
    private static final int FRAME = 0, METAL = 1, GRIP = 2, SILVER = 3, SHELL = 4, TRIM = 5,
            DARK = 6, GOLD = 7, PANEL = 8, CARBON = 9, LIGHT = 10, WHITE = 11, HOT = 12, BADGE = 13;
    private static final EnumMap<BiohazardGunSpec, BioGunModel> MODELS = new EnumMap<>(BiohazardGunSpec.class);
    private static final int[] SIDES = {-1, 1};

    static BioGunModel of(BiohazardGunSpec spec) {
        return MODELS.computeIfAbsent(spec, BioGunModel::new);
    }

    private enum Group { BODY, SLIDE, CELL, ROTOR, PUMP, FIN_LEFT, FIN_RIGHT }
    record Vertex(float x, float y, float z, float u, float v) {}
    record Face(int mat, int shade, float nx, float ny, float nz, Vertex a, Vertex b, Vertex c, Vertex d) {}
    private final EnumMap<Group, List<Face>> groups = new EnumMap<>(Group.class);
    private final List<List<Face>> indicators = new ArrayList<>();
    private Group group = Group.BODY;
    private final BiohazardGunSpec spec;
    final ResourceLocation texture;
    final int front, rear, support, cell;
    private final int sight;

    // 前端、尾端、副手锚点、能量匣锚点。负值表示后置。
    private record Layout(int front, int rear, int support, int cell) {}

    private BioGunModel(BiohazardGunSpec spec) {
        this.spec = spec;
        texture = Noellesroles.id("textures/item/" + spec.itemId + ".png");
        sight = Math.round(spec.sightHeightY() * 1000);
        Layout shape = switch (spec) {
            case PISTOL -> new Layout(367, 90, 0, -26);
            case AK47 -> new Layout(672, 374, 322, 137);
            case SMG, AIRFORCE_SMG -> new Layout(429, 279, 208, 112);
            case SHOTGUN -> new Layout(704, 339, 364, 113);
            case HEAVY_RIFLE, AIRFORCE_AMR -> new Layout(898, 402, 366, 145);
            case MAGNUM -> new Layout(438, 97, 0, 84);
            case M4A1 -> new Layout(699, 346, 317, 138);
            case LMG -> new Layout(748, 360, 344, 142);
            case PLASMA_RIFLE -> new Layout(624, 306, 272, 135);
            case SPARK -> new Layout(253, 82, 0, -26);
            case DUET -> new Layout(321, 112, 168, 103);
            case FLUX -> new Layout(295, 103, 157, -26);
            case VEIL -> new Layout(419, 74, 0, -26);
            case ROOK -> new Layout(380, 120, 0, -26);
            case CROWN -> new Layout(392, 118, 0, 84);
            case ZIP -> new Layout(361, 213, 192, -26);
            case WHISPER -> new Layout(508, 302, 224, -144);
            case DRIFT -> new Layout(611, 294, 310, -152);
            case FORGE -> new Layout(657, 359, 347, 154);
            case HOUND -> new Layout(622, 328, 281, 134);
            case BEACON -> new Layout(781, 377, 356, 139);
            case MIST -> new Layout(666, 329, 278, -158);
            case RIFT -> new Layout(583, 370, 276, 120);
            case CREST -> new Layout(737, 349, 334, -164);
            case KITE -> new Layout(846, 334, 346, 137);
            case TWIN -> new Layout(799, 380, 380, -175);
            case ECLIPSE -> new Layout(952, 417, 372, 153);
            case TIDE -> new Layout(683, 393, 333, -152);
            case TITAN -> new Layout(822, 394, 381, 159);
        };
        front = shape.front;
        rear = shape.rear;
        support = shape.support;
        cell = shape.cell;
        chassis();
        if (!spec.isSidearm()) tail();
        energyCell();
        silhouette();
        optics();
        for (int i = 0; i < 4; i++) {
            List<Face> lamp = new ArrayList<>();
            new Extrusion(lamp, LIGHT, -21 + i * 14, 72.5F, -rear, 0, 0, false).build(10, 7, 4, 0, 0);
            indicators.add(lamp);
        }
    }

    // 局部坐标：筒体沿 Z 挤出，侧甲沿 X 挤出。切面与端盖在构造时一次性烘焙。
    private static final class Extrusion {
        final List<Face> faces;
        final int mat, seed;
        final float x, y, z, sinX, cosX, sinZ, cosZ;
        final boolean side;

        Extrusion(List<Face> faces, int mat, float x, float y, float forward, float tilt, float roll, boolean side) {
            this.faces = faces;
            this.mat = mat;
            this.x = x;
            this.y = y;
            this.z = -forward;
            this.side = side;
            sinX = (float) Math.sin(Math.toRadians(tilt));
            cosX = (float) Math.cos(Math.toRadians(tilt));
            sinZ = (float) Math.sin(Math.toRadians(roll));
            cosZ = (float) Math.cos(Math.toRadians(roll));
            seed = Math.round(Math.abs(x) * 71 + y * 53 + forward * 29);
        }

        private record Point(float u, float y) {}

        private Vertex vertex(Point p, float depth, float u, float v) {
            float dx = side ? depth : p.u;
            float dz = side ? -p.u : depth;
            float dy = dx * sinZ + p.y * cosZ;
            return new Vertex(x + dx * cosZ - p.y * sinZ, y + dy * cosX - dz * sinX,
                    z + dy * sinX + dz * cosX, u / 256, v / 256);
        }

        private void quad(int material, Vertex a, Vertex b, Vertex c, Vertex d) {
            float ux = b.x - a.x, uy = b.y - a.y, uz = b.z - a.z;
            float vx = d.x - a.x, vy = d.y - a.y, vz = d.z - a.z;
            float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
            float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            int shade = material == LIGHT || material == WHITE ? 255 : Math.round(218 + ny / len * (ny > 0 ? 37 : 61));
            faces.add(new Face(material, shade, nx / len, ny / len, nz / len, a, b, c, d));
        }

        // 同一面两轴共用米/像素比；长条只降低整体密度，不重复图案。每格各留两像素隔离。
        private record Patch(float u, float v, float scale) {
            static Patch fit(float w, float h, int seed) {
                float scale = Math.min(0.25F, 59 / Math.max(w, h));
                float du = (59 - w * scale) * ((seed & 15) - 7.5F) / 16;
                float dv = (59 - h * scale) * (((seed >> 4) & 15) - 7.5F) / 16;
                return new Patch(32 + du, 32 + dv, scale);
            }
        }

        private Vertex cap(Point p, float depth, Patch patch) {
            return vertex(p, depth, patch.u + (depth > 0 ? p.u : -p.u) * patch.scale, patch.v - p.y * patch.scale);
        }

        void build(float w, float h, float d, float cutX, float cutY) {
            float r = w / 2, t = h / 2, s = d / 2;
            Point[] ring = cutX == 0 ? new Point[]{new Point(-r, -t), new Point(r, -t), new Point(r, t), new Point(-r, t)}
                    : new Point[]{new Point(-r + cutX, -t), new Point(r - cutX, -t), new Point(r, -t + cutY),
                    new Point(r, t - cutY), new Point(r - cutX, t), new Point(-r + cutX, t),
                    new Point(-r, t - cutY), new Point(-r, -t + cutY)};
            int n = ring.length;
            Patch patch = mat == BADGE ? new Patch(32, 32, 0.25F) : Patch.fit(w, h, seed);
            for (int i = 0; i < n / 2 - 1; i++) {
                Point a = ring[(n - i) % n], b = ring[i + 1], c = ring[i + 2], e = ring[n - i - 1];
                quad(mat, cap(a, s, patch), cap(b, s, patch), cap(c, s, patch), cap(e, s, patch));
                quad(mat, cap(b, -s, patch), cap(a, -s, patch), cap(e, -s, patch), cap(c, -s, patch));
            }
            for (int i = 0; i < n; i++) {
                Point a = ring[i], b = ring[(i + 1) % n];
                float length = (float) Math.hypot(b.u - a.u, b.y - a.y);
                Patch strip = Patch.fit(d, length, seed + i * 73);
                float du = s * strip.scale, dv = length * strip.scale * (a.y > b.y ? -0.5F : 0.5F);
                quad(mat == BADGE ? FRAME : mat,
                        vertex(a, -s, strip.u - du, strip.v + dv), vertex(b, -s, strip.u - du, strip.v - dv),
                        vertex(b, s, strip.u + du, strip.v - dv), vertex(a, s, strip.u + du, strip.v + dv));
            }
        }
    }

    private Extrusion mesh(int mat, float x, float y, float f, float tilt, float roll, boolean side) {
        return new Extrusion(groups.computeIfAbsent(group, key -> new ArrayList<>()), mat, x, y, f, tilt, roll, side);
    }

    private void plate(int mat, float x, float y, float f, float w, float h, float d, float tilt, float bevel) {
        float cut = Math.min(bevel, Math.min(h, d) * 0.38F);
        mesh(mat, x, y, f, tilt, 0, true).build(d, h, w, Math.min(cut * 1.6F, d * 0.37F), cut);
    }

    private void tube(int mat, float x, float y, float f, float w, float h, float d, float bevel) {
        mesh(mat, x, y, f, 0, 0, false).build(w, h, d, bevel, bevel);
    }

    private void part(int material, float x, float y, float forward, float w, float h, float d, float tilt, float roll) {
        mesh(material, x, y, forward, tilt, roll, false).build(w, h, d, 0, 0);
    }

    private void block(int material, float y, float from, float to, float w, float h) {
        part(material, 0, y, (from + to) / 2, w, h, to - from, 0, 0);
    }

    private void slope(int material, float a, float y0, float b, float y1, float w, float h) {
        part(material, 0, (y0 + y1) / 2, (a + b) / 2, w, h, (float) Math.hypot(b - a, y1 - y0),
                (float) Math.toDegrees(Math.atan2(y1 - y0, b - a)), 0);
    }

    private void pair(int material, int x, int y, int f, int w, int h, int d, int tilt) {
        for (int s : SIDES) part(material, s * x, y, f, w, h, d, tilt, 0);
    }

    private void prism(int mat, int y, int a, int b, int width) {
        tube(mat, 0, y, (a + b) * 0.5F, width, width, b - a, width * 0.293F);
    }

    private void chassis() {
        boolean small = spec.isSidearm();
        int nose = spec.hasRevolvingCylinder() ? 35 : small ? 151 : 214;
        int back = small ? -rear : -110;
        plate(GRIP, 0, -60, -26, 67, 185, 82, -14, 15);
        plate(small ? PANEL : CARBON, 0, -69, -28, 74, 132, 65, -14, 13);
        for (int i = 0; i < 3; i++) pair(DARK, 37, -103 + i * 19, -37 + i * 5, 4, 7, 43, -14);
        if (spec.hasRevolvingCylinder()) plate(TRIM, 0, -129, -48, 79, 45, 96, -16, 12);
        block(FRAME, -46, -14, 73, 29, 12);
        slope(METAL, 66, -47, 86, 26, 28, 13);
        slope(TRIM, 33, -22, 43, 20, 17, 11);
        int width = small ? 76 : spec.isDrumFed() ? 108 : 90;
        if (spec.hasRevolvingCylinder()) {
            plate(METAL, 0, 121, 91, 47, 11, 160, 0, 4);
        } else {
            plate(METAL, 0, 20, 51, width + 4, 22, small ? 142 : 263, 0, 8);
        }
        plate(FRAME, 0, 49, (back + nose) / 2F, width, small ? 76 : 99, nose - back, 0, 19);
        tube(CARBON, 0, small ? 86 : 96, (back + nose) / 2F, width - 12, small ? 41 : 49, nose - back - 10, 8);
        plate(BADGE, 0, 44, back + 60, width + 10, 48, 112, 0, 7);
        group = Group.SLIDE;
        int x = width / 2 + 3;
        int y = small ? 87 : 96;
        int end = spec.hasRevolvingCylinder() ? 33 : nose + 24;
        tube(SHELL, 0, y, (back + 6 + end) / 2F, 2 * x, small ? 45 : 54, end - back - 6, small ? 9 : 12);
        if (!spec.hasRevolvingCylinder()) {
            plate(DARK, 0, y, 71, x * 2 + 5, 20, small ? 87 : 134, 0, 6);
            pair(LIGHT, x + 3, y, 60, 3, 5, small ? 41 : 73, 0);
        }
        int count = small ? 3 : spec.hasScopeOverlay() ? 2 : 4;
        for (int i = 0; i < count; i++) pair(i == 0 ? TRIM : CARBON, x, y, back + 26 + i * 16,
                6, small ? 25 : 32, 8, spec.isSuppressed() ? -27 : 22);
        group = Group.BODY;
    }

    private void tail() {
        int back = -rear;
        plate(GRIP, 0, 23, back + 16, 91, 153, 32, 0, 11);
        plate(TRIM, 0, 25, back + 36, 83, 134, 14, 0, 5);
        block(FRAME, 72, back - 1, back + 2, 69, 21);
        switch (spec) {
            case SMG, ZIP, KITE, RIFT, M4A1, AIRFORCE_SMG -> {
                block(METAL, 67, back + 32, -80, 46, 23);
                slope(SHELL, back + 32, -29, -85, 47, 39, 23);
                plate(GRIP, 0, 89, back + 91, 65, 39, 116, 0, 13);
                pair(TRIM, 26, 66, -105, 8, 33, 37, 0);
            }
            case HEAVY_RIFLE, AIRFORCE_AMR, ECLIPSE -> {
                tube(METAL, 0, 51, (back - 47) / 2F, 59, 49, rear - 115, 12);
                plate(SHELL, 0, 83, back + 129, 85, 69, 198, 0, 18);
                plate(CARBON, 0, 113, back + 129, 74, 38, 165, 0, 10);
                slope(TRIM, back + 38, -25, -142, 42, 30, 21);
                plate(PANEL, 0, 41, -136, 81, 89, 94, 0, 22);
            }
            case AK47, SHOTGUN, HOUND, BEACON -> {
                slope(SHELL, back + 42, 15, -63, 65, 76, 82);
                plate(CARBON, 0, 83, (back - 45) / 2F, 68, 43, rear - 132, 0, 14);
                slope(TRIM, back + 42, -35, -98, 20, 55, 18);
            }
            case LMG, TITAN, FORGE, PLASMA_RIFLE -> {
                plate(CARBON, 0, 41, (back - 48) / 2F, 86, 126, rear - 90, 0, 32);
                plate(SHELL, 0, 61, back + 123, 97, 111, 182, 0, 32);
                pair(TRIM, 49, 52, back + 146, 8, 67, 18, 28);
                plate(METAL, 0, 8, -136, 95, 46, 130, 14, 13);
            }
            default -> {
                plate(PANEL, 0, 44, (back - 42) / 2F, 88, 118, rear - 118, 0, 23);
                plate(GRIP, 0, 105, (back - 45) / 2F, 80, 31, rear - 149, 0, 10);
                pair(TRIM, 45, 42, back + 80, 9, 96, 23, -18);
                pair(LIGHT, 46, 72, back + 133, 6, 6, 82, 0);
            }
        }
    }

    private void energyCell() {
        if (spec.hasRevolvingCylinder()) {
            group = Group.ROTOR;
            prism(METAL, 60, 29, 139, 111);
            for (int i = 0; i < 6; i++) {
                double a = Math.PI * i / 3;
                float x = (float) Math.sin(a) * 59, y = 60 + (float) Math.cos(a) * 59;
                part(TRIM, x, y, 84, 39, 18, 88, 0, -i * 60);
                part(LIGHT, x * 1.15F, 60 + (y - 60) * 1.15F, 84, 18, 5, 53, 0, -i * 60);
            }
        } else {
            group = Group.CELL;
            if (spec.isDrumFed() || spec == BiohazardGunSpec.FORGE) {
                block(GRIP, -27, cell - 55, cell + 55, 110, 108);
                mesh(FRAME, 0, -112, cell, 0, 0, true).build(213, 213, 170, 62, 62);
                mesh(SHELL, 0, -112, cell, 0, 0, true).build(183, 183, 198, 54, 54);
                plate(CARBON, 0, -112, cell, 210, 103, 136, 0, 34);
                pair(TRIM, 105, -112, cell, 9, 49, 49, 45);
                pair(LIGHT, 110, -112, cell, 4, 23, 23, 45);
            } else if (cell == -26) {
                int depth = spec.fullAuto ? 218 : 158;
                part(CARBON, 0, -depth / 2F, -28, 56, depth, 66, -14, 0);
                part(TRIM, 0, -depth, -52, 78, 23, 94, -14, 0);
            } else {
                int h = spec.hasScopeOverlay() || spec.isSidearm() ? 103
                        : spec == BiohazardGunSpec.SMG || spec == BiohazardGunSpec.AIRFORCE_SMG ? 221 : 163;
                int tilt = switch (spec) {
                    case AK47, HOUND -> 19;
                    case SMG, RIFT, MIST, AIRFORCE_SMG -> -12;
                    default -> 0;
                };
                float foot = cell + h * (float) Math.sin(Math.toRadians(tilt)) / 2;
                plate(CARBON, 0, -h / 2F, cell, 68, h + 30, 89, tilt, 14);
                plate(PANEL, 0, -h / 2F, cell, 76, h - 21, 73, tilt, 16);
                pair(GRIP, 38, -h / 2, cell, 5, h - 60, 12, tilt);
                plate(TRIM, 0, -h, foot, 81, 28, 105, tilt, 8);
            }
        }
        group = Group.BODY;
    }

    private void shroud(int end, int width, int height, int ribs) {
        int mid = (169 + end) / 2, len = end - 169;
        boolean heavy = spec.isDrumFed() || spec == BiohazardGunSpec.FORGE;
        boolean rail = spec.hasScopeOverlay() || spec == BiohazardGunSpec.M4A1;
        tube(CARBON, 0, 69, mid, width - 13, height - 5, len + 6, 14);
        plate(SHELL, 0, 68, mid, width, height, len, 0, heavy ? 34 : rail ? 17 : 24);
        plate(GRIP, 0, 68 - height / 2F, mid, width - 15, heavy ? 36 : 21, len - 37, 0, 7);
        if (rail) {
            block(METAL, 68 + height / 2F, 179, end - 9, 43, 13);
            plate(TRIM, 0, 40, mid + 9, width + 6, 16, len - 75, 0, 5);
        } else if (heavy) {
            plate(PANEL, 0, 38, mid - 8, width + 8, 57, len - 71, 0, 16);
            pair(TRIM, width / 2 + 5, 38, mid - 15, 5, 10, len - 131, 0);
        } else {
            pair(TRIM, width / 2, 49, mid, 6, 11, len - 56, 0);
        }
        for (int i = 0; i < ribs; i++) {
            int f = 196 + (len - 54) * (2 * i + 1) / (2 * ribs);
            int tilt = rail ? 0 : heavy ? -24 : 29;
            pair(DARK, width / 2 + 1, heavy ? 92 : 81, f, 5, heavy ? 38 : 25, rail ? 18 : 12, tilt);
            if (i == ribs - 1) pair(LIGHT, width / 2 + 4, heavy ? 92 : 81, f, 3, 18, 5, tilt);
        }
    }

    private void tip(int length, int width) {
        int f = front - length;
        prism(METAL, 81, 137, f + 8, spec.hasScopeOverlay() ? 37 : 31);
        prism(CARBON, 81, f, front, width);
        prism(TRIM, 81, f + 8, f + 20, width + 5);
        if (spec.isSuppressed()) {
            tube(GRIP, 0, 81, f + length * 0.5F, width + 4, width + 4, length - 52, width * 0.22F);
            pair(METAL, width / 2 + 2, 81, f + length / 2, 4, 7, length - 72, 0);
        } else if (spec.hasScopeOverlay() || spec.isDrumFed()) {
            plate(METAL, 0, 81, f + length * 0.56F, width + 11, width + 8, length - 26, 0, 12);
            for (int i = 0; i < 2; i++) pair(DARK, width / 2 + 6, 81, f + length / 2 + i * 19 - 7, 5, 30, 9, 21);
        }
        prism(SILVER, 81, front - 13, front - 6, width + 3);
        prism(DARK, 81, front - 2, front + 1, Math.round(width * 0.65F));
    }

    private void split(int start, int separation, boolean vertical) {
        for (int side : SIDES) {
            int x = vertical ? 0 : side * separation;
            int y = vertical ? 74 + side * separation : 74;
            tube(METAL, x, y, (front + start) / 2F, 46, 46, front - start, 11);
            tube(TRIM, x, y, front - 34, 53, 53, 20, 12);
            tube(DARK, x, y, front - 6, 51, 51, 14, 13);
            part(LIGHT, x, y, front, 19, 19, 4, 0, 45);
        }
    }

    private void fins(int start, int end, int height, int tilt) {
        for (int side : SIDES) {
            group = side < 0 ? Group.FIN_LEFT : Group.FIN_RIGHT;
            int mid = (start + end) / 2, len = end - start;
            int x = spec == BiohazardGunSpec.TIDE ? 69 : spec == BiohazardGunSpec.DRIFT ? 63 : 55;
            plate(PANEL, side * x, 60, mid, 19, height, len, tilt, height * 0.36F);
            plate(DARK, side * (x + 10), 60, mid, 6, height * 0.48F, len - 38, tilt, 13);
            part(LIGHT, side * (x + 14), 60, mid, 4, 7, len - 67, tilt, 0);
        }
        group = Group.BODY;
    }

    private void pump(int width) {
        group = Group.PUMP;
        plate(GRIP, 0, 12, support, width, 72, 184, 0, 24);
        plate(SHELL, 0, 11, support, width + 6, 53, 163, 0, 14);
        for (int i = -2; i <= 2; i++) pair(i == -2 ? TRIM : FRAME, width / 2 + 4, 9, support + i * 25, 7, 42, 12, -19);
        group = Group.BODY;
    }

    private void silhouette() {
        switch (spec) {
            case PISTOL -> {
                tip(144, 48);
                plate(TRIM, 0, 42, 151, 62, 34, 121, 0, 11);
                for (int i = 0; i < 3; i++) prism(METAL, 81, 253 + i * 19, 260 + i * 19, 57);
            }
            case SPARK -> {
                tip(57, 55);
                slope(TRIM, 83, 13, 225, 55, 74, 34);
                pair(LIGHT, 38, 32, 155, 5, 9, 74, 16);
            }
            case DUET -> {
                split(120, 34, false);
                plate(SHELL, 0, 111, 192, 112, 31, 161, 0, 10);
                for (int s : SIDES) plate(PANEL, s * 60, 61, 202, 14, 83, 125, 0, 20);
                pair(TRIM, 68, 60, 205, 5, 36, 13, 26);
            }
            case FLUX -> {
                tip(67, 39);
                shroud(253, 86, 91, 1);
                slope(TRIM, -39, -148, 210, 10, 33, 22);
                fins(109, 247, 47, -22);
            }
            case VEIL -> {
                tip(212, 52);
                slope(SHELL, 80, 24, 313, 59, 69, 37);
                pair(LIGHT, 35, 43, 214, 4, 6, 136, 9);
            }
            case ROOK -> {
                tip(74, 72);
                shroud(305, 103, 112, 3);
                plate(TRIM, 0, 8, 263, 74, 46, 85, 0, 12);
                block(DARK, 123, 136, 288, 39, 15);
            }
            case MAGNUM -> {
                tip(58, 64);
                plate(SHELL, 0, 94, 264, 76, 69, 257, 0, 17);
                slope(METAL, 151, 14, 393, 55, 62, 39);
                pair(TRIM, 39, 93, 265, 6, 11, 170, 0);
            }
            case CROWN -> {
                split(129, 31, true);
                plate(SHELL, 0, 80, 238, 59, 95, 190, 0, 26);
                for (int i = 0; i < 3; i++) pair(GOLD, 34, 66, 186 + i * 55, 17, 126 - i * 14, 34, -14);
                slope(TRIM, -74, -136, 30, -141, 88, 38);
            }
            case SMG -> {
                tip(122, 52);
                shroud(297, 89, 86, 3);
                slope(TRIM, 172, -92, 237, 36, 52, 32);
            }
            case AIRFORCE_SMG -> {
                tip(103, 55);
                shroud(332, 97, 92, 4);
                plate(GRIP, 0, -3, 234, 67, 83, 127, 14, 22);
                slope(TRIM, 151, -109, 278, 23, 40, 19);
                plate(SILVER, 0, 120, 246, 41, 23, 128, 0, 8);
            }
            case ZIP -> {
                tip(59, 53);
                shroud(305, 87, 89, 4);
                slope(SHELL, -54, -155, 156, -117, 47, 25);
                slope(GRIP, 148, -118, 231, 37, 63, 46);
            }
            case WHISPER -> {
                tip(189, 64);
                shroud(337, 99, 96, 3);
                slope(SHELL, 57, -37, 302, 14, 68, 32);
                fins(68, 302, 35, 10);
            }
            case SHOTGUN -> {
                tip(78, 54);
                prism(TRIM, 17, 149, 614, 42);
                plate(SHELL, 0, 118, 390, 38, 19, 458, 0, 7);
                for (int i = 0; i < 4; i++) block(FRAME, 101, 252 + i * 112, 278 + i * 112, 23, 29);
                plate(METAL, 0, 48, 578, 45, 86, 32, 0, 10);
                pump(94);
                for (int i = 0; i < 4; i++) pair(GOLD, 52, 50, 47 + i * 32, 19, 79, 21, -9);
            }
            case DRIFT -> {
                split(180, 34, false);
                slope(SHELL, 114, 83, 481, 112, 125, 31);
                block(CARBON, 50, 203, 490, 63, 29);
                pump(111);
                fins(374, 548, 71, 17);
            }
            case FORGE -> {
                split(196, 34, true);
                shroud(480, 118, 131, 6);
                for (int i = 0; i < 3; i++) tube(TRIM, 0, 72, 509 + i * 48, 81, 143, 20, 18);
            }
            case AK47 -> {
                tip(64, 52);
                shroud(437, 92, 82, 5);
                slope(TRIM, 215, 7, 478, 42, 70, 35);
                block(METAL, 113, 410, 574, 33, 19);
                plate(SHELL, 0, 86, 574, 53, 85, 38, 0, 10);
            }
            case M4A1 -> {
                tip(162, 56);
                shroud(511, 87, 89, 8);
                slope(GRIP, 279, -93, 347, 36, 55, 53);
                for (int s : SIDES) plate(PANEL, s * 53, 66, 410, 24, 62, 120, 0, 17);
            }
            case HOUND -> {
                tip(91, 62);
                shroud(385, 94, 94, 4);
                slope(SHELL, 353, 68, 529, -8, 72, 37);
                fins(189, 367, 73, 14);
            }
            case BEACON -> {
                tip(54, 44);
                shroud(479, 100, 102, 5);
                block(TRIM, 129, 119, 587, 45, 19);
                slope(SHELL, 575, 126, 642, 81, 48, 23);
                prism(SHELL, 81, 671, 693, 57);
            }
            case MIST -> {
                tip(241, 64);
                shroud(423, 95, 100, 4);
                slope(SHELL, -32, -118, 279, 9, 54, 24);
                fins(299, 527, 50, 8);
            }
            case RIFT -> {
                split(164, 41, false);
                block(LIGHT, 73, 217, 543, 12, 13);
                slope(GRIP, 156, -19, 393, 43, 93, 37);
                fins(181, 492, 69, -9);
            }
            case CREST -> {
                tip(78, 48);
                shroud(528, 88, 91, 5);
                slope(GOLD, 185, 125, 563, 104, 49, 22);
                slope(SHELL, 142, -67, 452, 18, 65, 31);
            }
            case HEAVY_RIFLE -> {
                tip(113, 74);
                shroud(483, 102, 111, 6);
                plate(TRIM, 0, 100, 547, 58, 47, 158, 0, 14);
                for (int s : SIDES) plate(SHELL, s * 48, 79, 840, 33, 81, 114, 0, 17);
                pair(DARK, 66, 79, 845, 6, 42, 60, 0);
            }
            case AIRFORCE_AMR -> {
                tip(135, 72);
                shroud(537, 107, 115, 4);
                plate(SHELL, 0, 91, 600, 65, 79, 198, -9, 21);
                pair(TRIM, 33, 91, 600, 7, 22, 111, -9);
                slope(METAL, 399, 16, 592, -41, 43, 24);
                plate(GRIP, 0, -41, 583, 62, 28, 64, 0, 9);
                for (int i = 0; i < 3; i++) prism(SHELL, 81, 780 + i * 35, 795 + i * 35, 92 - i * 4);
            }
            case KITE -> {
                tip(61, 38);
                plate(METAL, 0, 54, 323, 98, 65, 79, 17, 19);
                slope(SHELL, 173, 21, 610, 76, 72, 43);
                slope(TRIM, 184, 125, 595, 99, 45, 16);
                fins(217, 486, 42, 18);
            }
            case TWIN -> {
                split(148, 35, true);
                shroud(427, 99, 122, 4);
                for (int i = 0; i < 3; i++) tube(SHELL, 0, 76, 500 + i * 96, 80, 145, 27, 23);
            }
            case ECLIPSE -> {
                tip(175, 73);
                shroud(532, 108, 121, 5);
                for (int i = 0; i < 5; i++) prism(i == 2 ? LIGHT : TRIM, 81, 556 + i * 44, 574 + i * 44, 81 - 7 * i);
                fins(230, 521, 81, 7);
            }
            case LMG -> {
                tip(78, 59);
                shroud(468, 116, 121, 7);
                for (int i = 0; i < 7; i++) prism(METAL, 81, 475 + i * 25, 489 + i * 25, 75);
                for (int i = 0; i < 5; i++) pair(GOLD, 60, 24, 53 + i * 29, 33, 82, 19, -15);
            }
            case TIDE -> {
                split(196, 44, false);
                shroud(439, 130, 103, 6);
                slope(SHELL, 187, -36, 541, 44, 78, 37);
                fins(408, 644, 76, 13);
            }
            case TITAN -> {
                tip(99, 82);
                shroud(558, 135, 146, 8);
                for (int s : SIDES) plate(PANEL, s * 68, 80, 594, 49, 107, 192, 0, 29);
                pair(TRIM, 78, 74, 676, 46, 139, 32, 0);
                block(GRIP, -25, 284, 488, 99, 45);
                for (int i = 0; i < 4; i++) prism(SILVER, 81, 581 + i * 32, 593 + i * 32, 66);
            }
            case PLASMA_RIFLE -> {
                split(150, 34, true);
                block(LIGHT, 74, 183, 592, 37, 16);
                fins(177, 539, 92, 0);
                for (int i = 0; i < 3; i++) pair(TRIM, 35, 72, 211 + i * 105, 28, 137, 26, 17);
            }
        }
    }

    private void optics() {
        if (spec.hasScopeOverlay()) {
            plate(FRAME, 0, 131, 66, 55, 31, 261, 0, 10);
            for (int f : new int[]{-16, 131}) {
                plate(METAL, 0, 160, f, 45, 50, 44, 0, 9);
                prism(CARBON, sight, f - 12, f + 12, 83);
            }
            prism(GRIP, sight, -125, 244, 70);
            prism(SHELL, sight, 169, 262, 97);
            prism(METAL, sight, -144, -51, 88);
            prism(TRIM, sight, -153, -139, 91);
            prism(DARK, sight, -155, -153, 78);
            prism(LIGHT, sight, -156, -154, 51);
            prism(DARK, sight, 260, 264, 79);
            prism(TRIM, sight, 263, 265, 56);
            plate(METAL, 0, sight + 48, 24, 50, 33, 51, 0, 8);
        } else {
            boolean dot = !spec.isSidearm();
            int f = dot ? 54 : -33;
            int gap = dot ? 34 : 20;
            block(FRAME, (sight + 76) / 2F, f - 28, f + 39, 65, sight - 111);
            pair(METAL, gap, sight - 4, f, 9, dot ? 62 : 36, 25, 0);
            pair(LIGHT, gap, sight, f - 14, 7, 6, 4, 0);
            if (dot) block(TRIM, sight + 27, f - 14, f + 14, 81, 9);
            int post = spec.isSidearm() ? 139 : 189;
            block(DARK, (sight + 94) / 2F, post - 1, post + 12, 9, sight - 98);
            block(WHITE, sight, post, post + 11, 6, 6);
        }
    }

    void render(PoseStack ps, VertexConsumer vc, int light, int overlay, BioGunClientAnimState.SampledAnim anim,
                float bolt, float drop, float tilt, int charge, int side) {
        ps.pushPose();
        ps.scale(0.001F, 0.001F, 0.001F);
        for (var entry : groups.entrySet()) {
            ps.pushPose();
            switch (entry.getKey()) {
                case SLIDE -> ps.translate(0, 0, bolt * (spec.isSidearm() ? 54 : 34));
                case PUMP -> ps.translate(0, 0, bolt * 83);
                case CELL -> {
                    ps.translate(-side * drop * 130, -drop * 1000, -cell);
                    ps.mulPose(Axis.XP.rotationDegrees(tilt));
                    ps.translate(0, 0, cell);
                }
                case ROTOR -> {
                    ps.translate(-side * drop * 375, 60, 0);
                    float turn = Mth.wrapDegrees(360f * anim.reloadProgress) * anim.reloadWeight;
                    ps.mulPose(Axis.ZP.rotationDegrees(60 * (anim.shotSeq % 6 - anim.muzzleFlash) + turn));
                    ps.translate(0, -60, 0);
                }
                case FIN_LEFT, FIN_RIGHT -> {
                    int dir = entry.getKey() == Group.FIN_LEFT ? -1 : 1;
                    float pulse = bolt + anim.barrelHeat * 0.75F + Mth.sin(anim.inspectProgress * Mth.PI) * anim.inspectWeight;
                    ps.translate(dir * pulse * 16, pulse * 8, 0);
                    ps.mulPose(Axis.ZP.rotationDegrees(-dir * pulse * 9));
                }
                default -> { }
            }
            for (Face face : entry.getValue()) {
                int mat = face.mat == LIGHT && anim.barrelHeat > 0.73F ? HOT : face.mat;
                int lit = mat == LIGHT || mat == WHITE || mat == HOT ? 0xF000F0 : light;
                BioGun3DRenderer.drawGunFace(ps.last(), vc, lit, overlay, mat, face);
            }
            ps.popPose();
        }
        // 尾部电量灯只读生化弹量，爆破由自己的 HUD 显示。
        if (charge >= 0) {
            for (int i = 0; i < 4; i++) {
                int mat = charge <= i * 25 ? DARK : charge <= 25 ? HOT : LIGHT;
                for (Face face : indicators.get(i)) BioGun3DRenderer.drawGunFace(ps.last(), vc, 0xF000F0, overlay, mat, face);
            }
        }
        ps.popPose();
    }
}
