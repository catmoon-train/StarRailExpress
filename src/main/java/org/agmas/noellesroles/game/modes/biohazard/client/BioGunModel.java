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
            DARK = 6, GOLD = 7, PANEL = 8, CARBON = 9, LIGHT = 10, WHITE = 11, HOT = 12;
    private static final EnumMap<BiohazardGunSpec, BioGunModel> MODELS = new EnumMap<>(BiohazardGunSpec.class);
    private static final int[] SIDES = {-1, 1};

    static BioGunModel of(BiohazardGunSpec spec) {
        return MODELS.computeIfAbsent(spec, BioGunModel::new);
    }

    private enum Group { BODY, SLIDE, CELL, ROTOR, PUMP, FIN_LEFT, FIN_RIGHT }
    private record Part(int mat, float x, float y, float z, float w, float h, float d, float tilt, float roll) {}
    private final EnumMap<Group, List<Part>> groups = new EnumMap<>(Group.class);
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
    }

    private void part(int material, float x, float y, float forward, float w, float h, float d, float tilt, float roll) {
        groups.computeIfAbsent(group, key -> new ArrayList<>()).add(new Part(material, x, y, -forward, w, h, d, tilt, roll));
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

    // 错开端面避免两个切角方体在端盖上闪烁。
    private void prism(int mat, int y, int a, int b, int width) {
        block(mat, y, a, b, width, width);
        part(mat, 0, y, (a + b) * 0.5F, width, width, b - a - 1, 0, 45);
    }

    private void chassis() {
        boolean small = spec.isSidearm();
        int nose = small ? 151 : 214;
        int back = small ? -rear : -110;
        part(GRIP, 0, -60, -26, 67, 185, 82, -14, 0);
        pair(PANEL, 34, -64, -25, 5, 106, 58, -14);
        for (int i = 0; i < 4; i++) pair(DARK, 37, -98 + i * 15, -36 + i * 4, 3, 4, 33, -14);
        block(FRAME, -46, -14, 73, 29, 12);
        slope(METAL, 66, -47, 86, 26, 28, 13);
        slope(TRIM, 33, -22, 43, 20, 17, 11);
        block(FRAME, 49, back, nose, small ? 75 : 89, small ? 68 : 99);
        block(METAL, 22, back + 24, nose - 19, small ? 80 : 95, 17);
        block(CARBON, 92, back + 9, nose + 18, small ? 65 : 73, small ? 28 : 45);
        pair(PANEL, small ? 38 : 46, 56, -26, 9, 48, 103, 0);
        pair(SILVER, small ? 44 : 52, 52, -61, 4, 12, 12, 45);
        group = Group.SLIDE;
        block(SHELL, small ? 84 : 92, back + 6, nose + 32, small ? 79 : 96, small ? 41 : 52);
        int x = small ? 41 : 50;
        pair(DARK, x, 85, 64, 5, 21, 104, 0);
        pair(LIGHT, x + 3, 86, 52, 3, 6, 64, 0);
        for (int i = 0; i < 4; i++) pair(TRIM, x, 86, -66 + i * 14, 6, 30, 7, -23);
        group = Group.BODY;
    }

    private void tail() {
        int back = -rear;
        block(GRIP, 23, back, back + 31, 91, 153);
        block(TRIM, 25, back + 30, back + 41, 83, 134);
        switch (spec) {
            case SMG, ZIP, KITE, RIFT, M4A1, AIRFORCE_SMG -> {
                block(METAL, 67, back + 32, -80, 46, 23);
                slope(SHELL, back + 32, -29, -85, 47, 39, 23);
                block(GRIP, 87, back + 52, -112, 65, 28);
            }
            case AK47, SHOTGUN, HOUND, BEACON, HEAVY_RIFLE, AIRFORCE_AMR -> {
                slope(SHELL, back + 42, 15, -63, 65, 76, 82);
                block(CARBON, 75, back + 46, -85, 68, 38);
                slope(TRIM, back + 42, -35, -98, 20, 55, 18);
            }
            default -> {
                block(PANEL, 44, back + 38, -80, 88, 118);
                block(GRIP, 105, back + 52, -97, 80, 26);
                pair(TRIM, 45, 42, back + 80, 9, 96, 23, -18);
                pair(LIGHT, 46, 72, back + 133, 6, 6, 82, 0);
            }
        }
    }

    private void energyCell() {
        if (spec.hasRevolvingCylinder()) {
            group = Group.ROTOR;
            prism(METAL, 60, 29, 139, 94);
            for (int i = 0; i < 6; i++) {
                float a = i * Mth.PI / 3;
                float x = Mth.sin(a) * 59, y = 60 + Mth.cos(a) * 59;
                part(TRIM, x, y, 84, 39, 18, 94, 0, -i * 60);
                part(LIGHT, x * 1.15F, 60 + (y - 60) * 1.15F, 84, 18, 5, 53, 0, -i * 60);
            }
        } else {
            group = Group.CELL;
            if (spec.isDrumFed() || spec == BiohazardGunSpec.FORGE) {
                block(GRIP, -27, cell - 55, cell + 55, 110, 108);
                for (int i = 0; i < 4; i++) {
                    part(i % 2 == 0 ? FRAME : METAL, 0, -112, cell, 170 + i, 176, 178, 45 * i, 0);
                }
                pair(SHELL, 92, -112, cell, 18, 141, 141, 45);
                pair(DARK, 103, -112, cell, 8, 90, 90, 45);
                pair(LIGHT, 108, -112, cell, 5, 44, 44, 45);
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
                part(CARBON, 0, -h / 2F, cell, 68, h + 38, 89, tilt, 0);
                pair(PANEL, 35, -h / 2, cell, 6, h - 21, 73, tilt);
                part(TRIM, 0, -h, cell + h * Mth.sin(tilt * Mth.DEG_TO_RAD) / 2, 77, 23, 97, tilt, 0);
            }
        }
        group = Group.BODY;
    }

    private void shroud(int end, int width, int height, int ribs) {
        block(SHELL, 68, 169, end, width, height);
        block(GRIP, 68 - height / 2, 180, end - 8, width - 12, 21);
        pair(TRIM, width / 2, 45, (end + 177) / 2, 7, 12, end - 183, 0);
        for (int i = 0; i < ribs; i++) {
            int f = 202 + (end - 216) * i / ribs;
            pair(DARK, width / 2, 81, f, 6, 34, 14, 25);
            pair(LIGHT, width / 2 + 4, 81, f, 3, 20, 5, 25);
        }
    }

    private void tip(int length, int width) {
        int f = front - length;
        prism(METAL, 81, 137, f + 8, 31);
        prism(CARBON, 81, f, front, width);
        prism(TRIM, 81, f + 8, f + 20, width + 5);
        prism(SILVER, 81, front - 19, front - 9, width + 3);
        block(DARK, 81, front, front + 1, width * 0.62F, width * 0.62F);
    }

    private void split(int start, int separation, boolean vertical) {
        for (int side : SIDES) {
            int x = vertical ? 0 : side * separation;
            int y = vertical ? 74 + side * separation : 74;
            part(METAL, x, y, (front + start) / 2F, 46, 46, front - start, 0, 0);
            part(TRIM, x, y, front - 34, 53, 53, 20, 0, 0);
            part(LIGHT, x, y, front, 24, 24, 3, 0, 45);
        }
    }

    private void fins(int start, int end, int height, int tilt) {
        for (int side : SIDES) {
            group = side < 0 ? Group.FIN_LEFT : Group.FIN_RIGHT;
            part(PANEL, side * 55, 60, (start + end) / 2F, 19, height, end - start, tilt, 0);
            part(LIGHT, side * 66, 59, (start + end) / 2F, 5, 8, end - start - 22, tilt, 0);
        }
        group = Group.BODY;
    }

    private void pump(int width) {
        group = Group.PUMP;
        block(GRIP, 12, support - 88, support + 88, width, 58);
        for (int i = -3; i <= 3; i++) block(i == 0 ? TRIM : METAL, 10, support + i * 23, support + i * 23 + 10, width + 6, 63);
        group = Group.BODY;
    }

    private void silhouette() {
        switch (spec) {
            case PISTOL -> {
                tip(144, 48);
                block(TRIM, 42, 98, 211, 62, 34);
                for (int i = 0; i < 4; i++) prism(METAL, 81, 253 + i * 19, 260 + i * 19, 51);
            }
            case SPARK -> {
                tip(57, 55);
                slope(TRIM, 83, 13, 225, 55, 74, 34);
                pair(LIGHT, 38, 32, 155, 5, 9, 74, 16);
            }
            case DUET -> {
                split(120, 34, false);
                block(SHELL, 111, 112, 273, 112, 24);
                pair(PANEL, 60, 61, 202, 14, 83, 125, 0);
            }
            case FLUX -> {
                tip(67, 39);
                shroud(233, 86, 86, 2);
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
                block(TRIM, 8, 227, 300, 74, 41);
                block(DARK, 123, 136, 288, 39, 15);
            }
            case MAGNUM -> {
                tip(58, 64);
                block(SHELL, 94, 143, 385, 76, 63);
                slope(METAL, 151, 14, 393, 55, 62, 39);
                pair(TRIM, 39, 93, 265, 6, 11, 170, 0);
            }
            case CROWN -> {
                split(129, 31, true);
                for (int i = 0; i < 3; i++) pair(GOLD, 34, 66, 186 + i * 55, 17, 126 - i * 14, 34, -14);
                slope(TRIM, -74, -136, 30, -141, 88, 38);
            }
            case SMG -> {
                tip(122, 52);
                shroud(297, 89, 86, 3);
                slope(TRIM, 172, -92, 237, 36, 52, 32);
            }
            case AIRFORCE_SMG -> {
                tip(122, 52);
                shroud(297, 89, 86, 3);
                slope(TRIM, 172, -92, 237, 36, 52, 32);
            }
            case ZIP -> {
                tip(59, 53);
                shroud(305, 87, 89, 4);
                slope(SHELL, -54, -155, 156, -117, 47, 25);
                slope(GRIP, 148, -118, 231, 37, 63, 46);
            }
            case WHISPER -> {
                tip(189, 64);
                shroud(337, 96, 96, 3);
                slope(SHELL, 57, -37, 302, 14, 68, 32);
                fins(68, 302, 35, 10);
            }
            case SHOTGUN -> {
                tip(78, 54);
                prism(TRIM, 17, 149, 614, 42);
                block(SHELL, 119, 162, 620, 38, 17);
                pump(94);
                for (int i = 0; i < 4; i++) pair(GOLD, 52, 50, 47 + i * 32, 19, 79, 21, -9);
            }
            case DRIFT -> {
                split(180, 34, false);
                slope(SHELL, 114, 83, 481, 112, 125, 31);
                pump(111);
                fins(374, 548, 71, 17);
            }
            case FORGE -> {
                split(196, 34, true);
                shroud(480, 118, 131, 6);
                for (int i = 0; i < 3; i++) block(TRIM, 72, 499 + i * 48, 518 + i * 48, 81, 143);
            }
            case AK47 -> {
                tip(64, 52);
                shroud(437, 92, 82, 5);
                slope(TRIM, 215, 7, 478, 42, 70, 35);
                block(METAL, 113, 410, 574, 33, 19);
                block(SHELL, 86, 556, 591, 53, 85);
            }
            case M4A1 -> {
                tip(162, 56);
                shroud(511, 87, 89, 8);
                slope(GRIP, 279, -93, 347, 36, 55, 53);
                pair(PANEL, 53, 66, 410, 24, 62, 120, 0);
            }
            case HOUND -> {
                tip(91, 62);
                shroud(385, 94, 94, 4);
                slope(SHELL, 353, 68, 529, -8, 72, 37);
                fins(189, 367, 73, 14);
            }
            case BEACON -> {
                tip(54, 44);
                shroud(479, 96, 102, 5);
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
                block(TRIM, 100, 469, 624, 58, 47);
                pair(SHELL, 48, 79, 840, 33, 81, 114, 0);
                pair(DARK, 66, 79, 845, 6, 42, 60, 0);
            }
            case AIRFORCE_AMR -> {
                tip(113, 74);
                shroud(483, 102, 111, 6);
                block(TRIM, 100, 469, 624, 58, 47);
                pair(SHELL, 48, 79, 840, 33, 81, 114, 0);
                pair(DARK, 66, 79, 845, 6, 42, 60, 0);
            }
            case KITE -> {
                tip(61, 38);
                slope(SHELL, 173, 21, 610, 76, 72, 43);
                slope(TRIM, 184, 125, 595, 99, 45, 16);
                fins(217, 486, 42, 18);
            }
            case TWIN -> {
                split(148, 35, true);
                shroud(427, 99, 122, 4);
                for (int i = 0; i < 3; i++) block(SHELL, 76, 487 + i * 96, 514 + i * 96, 80, 145);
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
                shroud(439, 126, 103, 6);
                slope(SHELL, 187, -36, 541, 44, 78, 37);
                fins(408, 644, 76, 13);
            }
            case TITAN -> {
                tip(99, 82);
                shroud(558, 135, 146, 8);
                pair(PANEL, 68, 80, 594, 49, 107, 192, 0);
                pair(TRIM, 78, 74, 676, 46, 139, 32, 0);
                block(GRIP, -25, 284, 488, 99, 45);
                for (int i = 0; i < 4; i++) prism(SILVER, 81, 581 + i * 32, 593 + i * 32, 66);
            }
            case PLASMA_RIFLE -> {
                split(150, 34, true);
                block(LIGHT, 74, 183, 592, 37, 16);
                fins(177, 539, 92, 0);
                for (int i = 0; i < 3; i++) pair(TRIM, 37, 72, 211 + i * 105, 14, 137, 26, 17);
            }
        }
    }

    private void optics() {
        if (spec.hasScopeOverlay()) {
            block(FRAME, 143, -65, 196, 55, 59);
            prism(GRIP, sight, -125, 244, 70);
            prism(SHELL, sight, 169, 262, 97);
            prism(METAL, sight, -144, -51, 88);
            prism(TRIM, sight, -153, -139, 91);
            block(DARK, sight, -155, -153, 68, 68);
            block(LIGHT, sight, -156, -155, 44, 44);
            block(METAL, sight + 48, -3, 48, 50, 33);
        } else {
            boolean dot = !spec.isSidearm();
            int f = dot ? 54 : -33;
            int gap = dot ? 34 : 20;
            block(FRAME, (sight + 76) / 2F, f - 28, f + 39, 65, sight - 111);
            pair(METAL, gap, sight - 4, f, 9, dot ? 62 : 36, 25, 0);
            pair(LIGHT, gap, sight, f - 14, 7, 6, 4, 0);
            if (dot) block(TRIM, sight + 27, f - 13, f + 12, 77, 9);
            int post = spec.isSidearm() ? 139 : 189;
            block(DARK, (sight + 91) / 2F, post, post + 11, 9, sight - 102);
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
            for (Part part : entry.getValue()) {
                boolean rotate = part.tilt != 0 || part.roll != 0;
                if (rotate) {
                    ps.pushPose();
                    ps.translate(part.x, part.y, part.z);
                    if (part.tilt != 0) ps.mulPose(Axis.XP.rotationDegrees(part.tilt));
                    if (part.roll != 0) ps.mulPose(Axis.ZP.rotationDegrees(part.roll));
                }
                int mat = part.mat == LIGHT && anim.barrelHeat > 0.73F ? HOT : part.mat;
                BioGun3DRenderer.box(ps, vc, mat >= LIGHT ? 0xF000F0 : light, overlay, mat,
                        (rotate ? 0 : part.x) - part.w / 2, (rotate ? 0 : part.y) - part.h / 2,
                        (rotate ? 0 : part.z) - part.d / 2, part.w, part.h, part.d);
                if (rotate) ps.popPose();
            }
            ps.popPose();
        }
        // 尾部电量灯只读生化弹量，爆破由自己的 HUD 显示。
        if (charge >= 0) {
            for (int i = 0; i < 4; i++) {
                int mat = charge <= i * 25 ? DARK : charge <= 25 ? HOT : LIGHT;
                BioGun3DRenderer.box(ps, vc, 0xF000F0, overlay, mat, -26 + i * 14, 69, rear - 2, 10, 7, 4);
            }
        }
        ps.popPose();
    }
}
