package org.agmas.noellesroles.vehicle;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * 凌霄和磐岳共用的刚体骨架。资源保存直立装配坐标，+X 左、+Y 上、+Z 前。
 * 这里返回的都是包含枢轴的完整矩阵，碰撞、枪线和绘制不再额外转轴或补偿后坐。
 */
public final class MechRig {
    private MechRig() {}

    public record Pose(boolean aerial, float fold, float phase, float walk, float flight, float dash,
                       float wheels, float steer, MechWeapon left, MechWeapon right,
                       float yaw0, float pitch0, float yaw1, float pitch1,
                       float fire0, float fire1, float charge0, float charge1) {}

    private static final float DEG = (float) (Math.PI / 180);
    private static final float BEND = (float) Math.atan2(.19, 1.1);
    private static final float LEG = (float) Math.hypot(.19, 1.1);

    private static float mix(float a, float b, float t) { return a + (b - a) * t; }
    private static float sin(float a) { return (float) Math.sin(a); }
    private static float cos(float a) { return (float) Math.cos(a); }
    private static float step(float a, float b, float x) {
        float t = Math.clamp((x - a) / (b - a), 0f, 1f);
        return t * t * (3 - 2 * t);
    }
    private static float arc(float t) { return 4 * t * (1 - t); }
    private static int side(int slot) { return slot == 0 ? 1 : -1; }
    private static MechWeapon weapon(int slot, Pose p) { return slot == 0 ? p.left : p.right; }
    private static float fire(int slot, Pose p) { return slot == 0 ? p.fire0 : p.fire1; }
    private static float fly(Pose p) { return p.aerial ? p.flight : 0; }
    private static float walk(Pose p) { return p.walk * (1 - fly(p)); }
    private static float tuck(Pose p) { return step(.12f, .86f, p.fold); }

    public static boolean visible(String group, Pose p) {
        if (!group.startsWith("w0_") && !group.startsWith("w1_")) return true;
        MechWeapon w = weapon(group.charAt(1) - '0', p);
        if (w == null || !group.startsWith(w.id, 3)) return false;
        // 熄灭的只有能量刃，实体握柄和护手随转台入鞘。
        return !group.endsWith("_edge") || p.fold < .12f;
    }

    /** 矩阵先把骨骼原点放在当前枢轴，最后才从资源的静止坐标退回枢轴。 */
    public static Matrix4f transform(String group, Pose p) {
        if (group.isEmpty()) return new Matrix4f();
        if (group.startsWith("w0_") || group.startsWith("w1_")) {
            int slot = group.charAt(1) - '0';
            MechWeapon w = weapon(slot, p);
            if (w == null) return new Matrix4f();
            Matrix4f gun = barrel(slot, p);
            float charge = slot == 0 ? p.charge0 : p.charge1;
            if (w == MechWeapon.CANNON && group.endsWith("_rotor")) {
                // 五管转子：预旋后每个射击周期继续转动，轴线保持不变。
                gun.rotateZ(side(slot) * DEG * (288 * charge * charge - 180 * fire(slot, p)));
            } else if (w == MechWeapon.BEAM) {
                int rail = group.endsWith("_top") ? 1 : group.endsWith("_bottom") ? -1 : 0;
                if (rail != 0) gun.translate(0, rail * .078f * charge, -.15f * charge);
            }
            boolean sword = w == MechWeapon.SABER;
            return gun.translate(-side(slot) * 1.36f, sword ? -2.55f : -2.825f, sword ? -.43f : -.555f);
        }
        int index = group.charAt(group.length() - 1) - '0';
        int slot = index & 1;
        int s = side(slot);
        return switch (group) {
            case "hip", "waist", "body", "head", "skirt0", "skirt1" -> core(group, s, p);
            case "canopy" -> canopy(p);
            case "frame" -> slide(upper(p).translate(0, 3.38f, -.356f), 0, .286f, 0, tuck(p))
                    .rotateX(-90 * DEG * tuck(p)).translate(0, -3.38f, .356f);
            case "wheel0", "wheel1", "wheel2", "wheel3", "fender0", "fender1", "fender2", "fender3" ->
                    wheel(index, group.startsWith("wheel"), p);
            case "thigh0", "thigh1", "shin0", "shin1", "foot0", "foot1" -> leg(group, s, p);
            case "upper0", "upper1", "lower0", "lower1", "hand0", "hand1", "pylon0", "pylon1" ->
                    arm(group, slot, p);
            case "wing0", "wing1", "quill0", "quill1" -> wing(group.startsWith("wing"), s, p);
            case "jet0", "jet1", "nozzle0", "nozzle1" -> {
                boolean end = group.startsWith("nozzle");
                yield jet(slot, p, end).rotateX(52 * DEG).translate(-s * .46f, -3.75f, 1.08f);
            }
            default -> new Matrix4f();
        };
    }

    // 髋轴垂直缓冲，脚的世界高度由下面的双连杆求解，不把躯干起伏传给着地脚。
    private static float hipHeight(Pose p) {
        float bob = walk(p) * ((p.aerial ? .056f : .039f) * sin(p.phase) * sin(p.phase) - .133f);
        return mix(2.62f + bob - .13f * p.dash * (1 - fly(p)), .64f, tuck(p));
    }

    /** 上身的随动坐标；各总成在各自的锁止时刻独立脱离它。 */
    private static Matrix4f upper(Pose p) {
        float a = 1 - tuck(p), w = walk(p), sway = w * sin(p.phase);
        float lean = 4 * w + (12 + 8 * p.dash) * fly(p) + 10 * p.dash * (1 - fly(p));
        return new Matrix4f().translation(.051f * sway * a, hipHeight(p), 0)
                .rotateZ(.046f * sway * a).rotateY(.1f * w * cos(p.phase) * a).rotateX(lean * DEG * a)
                .translate(0, -2.62f, 0);
    }

    // 使用同一坐标链取出部件的随动位置，再沿导轨滑向车架锁点。角度在关节自身插值。
    private static Matrix4f slide(Matrix4f m, float x, float y, float z, float t) {
        return m.setTranslation(mix(m.m30(), x, t), mix(m.m31(), y, t), mix(m.m32(), z, t));
    }

    private static Matrix4f core(String group, int s, Pose p) {
        float t = tuck(p);
        if (group.equals("hip")) {
            return new Matrix4f().translation(0, hipHeight(p), 0).rotateX(-90 * DEG * t).translate(0, -2.62f, 0);
        }
        if (group.startsWith("skirt")) {
            float open = step(.03f, .45f, p.fold), lock = step(.52f, .94f, p.fold);
            float kick = Math.max(0, s * cos(p.phase)) * walk(p);
            return new Matrix4f().translation(s * (.48f + .18f * (open - lock)),
                    mix(hipHeight(p) + .08f, 1.135f, lock), mix(.405f, .26f, lock))
                    .rotateX(DEG * mix(-23 * kick - 59 * open, -90, lock))
                    .rotateZ(s * DEG * 22 * (open - lock)).translate(-s * .48f, -2.7f, -.405f);
        }
        if (group.equals("waist")) {
            return slide(upper(p).translate(0, 3.2f, 0), 0, .635f, -.545f, t)
                    .rotateX(-90 * DEG * t).translate(0, -3.2f, 0);
        }
        // 头盔先向下翻入领甲，胸部连同收纳后的头盔再向后卧倒。
        Matrix4f body = slide(upper(p).translate(0, 4, 0), 0, .615f, -1.71f, t)
                .rotateX(-90 * DEG * t);
        if (group.equals("head")) {
            float h = step(0, .335f, p.fold);
            return body.translate(0, 1 - 1.26f * h, .11f * h)
                    .rotateX(DEG * (97 * h - (9 * fly(p) + 4 * p.dash) * (1 - h)))
                    .rotateY(-.5f * (p.yaw0 + p.yaw1) * DEG * .54f * (1 - h))
                    .translate(0, -5, 0);
        }
        return body.translate(0, -4, 0);
    }

    private static Matrix4f canopy(Pose p) {
        float t = step(.21f, .93f, p.fold);
        Matrix4f m = slide(upper(p).translate(0, 3.46f, -.425f), 0, 1.10f, .02f, t);
        // 桥舱从背部越过已收起的领口，最后一段垂直落入腰部两侧的轨道。
        return m.translate(0, .81f * arc(t), -.26f * arc(t)).rotateX(90 * DEG * t)
                .translate(0, -3.46f, .425f);
    }

    /** 矢状面双连杆逆解。支撑半周鞋底平放，摆动半周先屈膝再送脚；折叠时踝沿车底前移。 */
    private static Matrix4f leg(String group, int s, Pose p) {
        float t = tuck(p), w = walk(p), f = fly(p), swing = Math.max(0, -s * sin(p.phase)) * w;
        float hip = hipHeight(p);
        float stride = (p.aerial ? .695f : .595f) * cos(p.phase) * w * s;
        float ankle = mix(.42f + .335f * swing + (.78f + .19f * s) * f, .64f, t);
        float reach = mix(stride - (.98f + .16f * s) * f, 2.2f, t);
        float drop = hip - ankle;
        float half = .5f * (float) Math.hypot(reach, drop);
        float bend = (float) Math.acos(Math.min(1, half / mix(LEG, 1.10f, t)));
        float angle = (float) Math.atan2(reach, drop);
        float thigh = BEND * (1 - t) - angle - bend;
        float shin = -BEND * (1 - t) - angle + bend;
        float x = .5f * s;
        if (group.startsWith("thigh")) {
            return new Matrix4f().translation(x, hip, 0).rotateX(thigh).translate(-x, -2.62f, 0);
        }
        if (group.startsWith("foot")) {
            // 后轮压地后才收起脚底。滑动踝座在脚掌上方留出 22 厘米行程。
            float heel = ankle - .22f * t * (1 - step(.74f, .86f, p.fold));
            return new Matrix4f().translation(x, heel, reach)
                    .rotateX((.22f * s * cos(p.phase) * swing + .86f * f) * (1 - t))
                    .translate(-x, -.42f, 0);
        }
        float length = mix(LEG, 1.10f, t);
        float y = hip - length * cos(angle + bend), z = length * sin(angle + bend);
        if (group.startsWith("shin")) {
            return new Matrix4f().translation(x, y, z).rotateX(shin).translate(-x, -1.52f, -.19f);
        }
        // 小腿外的轮舱沿胫骨滑槽向脚尖方向伸长，展开期间让过踝甲和地面。
        float lift = .23f * arc(t) + .067f * w * (1 - t);
        return new Matrix4f().translation(s * mix(.976f, 1.17f, t), y + lift, z)
                .rotateX(shin).translate(0, mix(-.53f, -.84f, t), mix(-.29f, -.13f, t));
    }

    private static Matrix4f wheel(int index, boolean tire, Pose p) {
        int s = side(index & 1);
        boolean front = index < 2;
        float x = front ? .976f : p.aerial ? 1.48f : 1.605f;
        float y = front ? .99f : 4.105f;
        float z = front ? -.10f : -.27f;
        Matrix4f m;
        if (front) {
            m = leg("axle", s, p);
        } else {
            float t = tuck(p);
            float load = step(.55f, .74f, p.fold);
            m = slide(upper(p).translate(s * x, y, z), s * 1.17f, .51f, -1.94f, t)
                    .translate(s * .33f * arc(t), .15f * arc(t), 0).rotateZ(-s * DEG * 17 * arc(t) * (1 - load));
            m.m31(mix(m.m31(), .51f, load));
        }
        if (tire) {
            float drive = step(.69f, .99f, p.fold);
            if (front) m.rotateY(-p.steer * 26 * DEG * drive);
            // 轮轴角是累计弧度，不能用折叠进度乘累计角，否则长途行驶后收轮会倒转多圈。
            m.rotateX(p.wheels);
        }
        return m.translate(-s * x, -y, -z);
    }

    // 挥剑从外侧蓄势，斜劈越过准线，再收回。手臂和刃尖共用三个时间窗。
    private static float cut(float time, float start, float wind, float end) {
        return start + (wind - start) * step(0, .19f, time) + (end - wind) * step(.19f, .58f, time)
                + (start - end) * step(.61f, 1, time);
    }

    /** 从肩关节沿上臂到肘、腕；枪托回转座或剑柄共用这里的手掌位置。 */
    private static Matrix4f limb(int slot, Pose p, int joint) {
        int s = side(slot);
        boolean saber = weapon(slot, p) == MechWeapon.SABER;
        float time = 1 - fire(slot, p), recoil = saber ? 0 : fire(slot, p);
        float swing = s * walk(p) * cos(p.phase);
        float lift = saber ? cut(time, 0, 18, 37) : 0;
        float flare = saber ? cut(time, 0, 28, -12) : 0;
        float spread = step(.025f, .36f, p.fold) - step(.54f, .89f, p.fold);
        float t = step(.17f, .855f, p.fold);
        Matrix4f m = slide(upper(p).translate(s * 1.36f, 4.10f, 0), s * 1.115f, .67f, -1.18f, t)
                .translate(s * .39f * spread, 0, 0)
                .rotateZ(DEG * s * ((1 - t) * flare + 16 * spread))
                .rotateX(DEG * mix(12 * swing - lift + 7 * recoil - 13 * fly(p), -90, t));
        if (joint == 0) return m;
        // 前臂单独转到水平（资源中的前臂已向前屈曲 34 度）。
        m.translate(0, -.83f, -.05f)
                .rotateX(DEG * mix(-.65f * lift - 8 * fly(p) + 4 * recoil, 33.69f, t));
        if (joint == 1) return m;
        return m.translate(0, -.72f, .48f);
    }

    private static Matrix4f arm(String group, int slot, Pose p) {
        int s = side(slot);
        if (group.startsWith("upper")) return limb(slot, p, 0).translate(-s * 1.36f, -4.1f, 0);
        if (group.startsWith("lower")) return limb(slot, p, 1).translate(-s * 1.36f, -3.27f, .05f);
        if (group.startsWith("pylon")) return cradle(slot, p).translate(-s * 1.57f, -2.99f, -.22f);
        float t = step(.18f, .86f, p.fold);
        return limb(slot, p, 2).rotateY(-s * t * DEG * 75).translate(0, 0, .286f * t)
                .translate(-s * 1.36f, -2.55f, -.43f);
    }

    private static Matrix4f cradle(int slot, Pose p) {
        int s = side(slot);
        float t = step(.28f, .91f, p.fold);
        return slide(limb(slot, p, 1).translate(s * .21f, -.28f, .27f), s * 1.072f, 1.455f, -.335f, t)
                .translate(0, .127f * arc(t), .094f * arc(t)).rotateX(DEG * t * 56.31f);
    }

    private static Matrix4f wing(boolean main, int s, Pose p) {
        float t = step(.16f, .98f, p.fold), a = arc(t);
        if (!p.aerial) {
            return slide(upper(p).translate(s * .965f, 3.575f, -.838f), s * 1.327f, .725f, 0, t)
                    .translate(s * (.94f * a), .15f * a, -.18f * a).rotateX(90 * DEG * t)
                    .translate(-s * .965f, -3.575f, .838f);
        }
        float f = fly(p);
        if (main) {
            return slide(upper(p).translate(s * .625f, 3.83f, -1.12f), s * 1.327f, .865f, -1.232f, t)
                    .translate(s * .64f * a, .47f * a, -.41f * a)
                    .rotateY(s * DEG * mix((6 + 7 * p.dash) * f, -90, t))
                    .rotateZ(s * DEG * mix(47 - 40 * f, 0, t))
                    .rotateX(DEG * mix(-54 + 48 * f, -90, t))
                    .rotateX(54 * DEG).rotateZ(-s * 47 * DEG).translate(-s * .625f, -3.83f, 1.12f);
        }
        return slide(upper(p).translate(s * .545f, 3.57f, -1.08f), s * .024f, 1.445f, -2.52f, t)
                .translate(s * .51f * a, -.13f * a, -.46f * a)
                .rotateY(s * DEG * 24 * f * (1 - t)).rotateZ(s * DEG * mix(-45 + 36 * f, 0, t))
                .rotateX(DEG * mix(-64 + 43 * f, -4, t))
                .rotateX(64 * DEG).rotateZ(s * 45 * DEG).translate(-s * .545f, -3.57f, 1.08f);
    }

    private static Matrix4f jet(int slot, Pose p, boolean end) {
        float t = tuck(p);
        int s = side(slot);
        Matrix4f m = slide(upper(p).translate(s * .46f, 3.75f, -1.08f), s * .46f, .59f, -2.32f, t)
                .translate(0, 0, -.38f * arc(t))
                .rotateX(DEG * mix(-52 + 25 * fly(p) + 22 * p.dash, 0, t));
        if (end) m.translate(0, 0, -.125f * p.dash * (1 - t));
        return m;
    }

    /** 两侧推进器的喷口中心，含冲刺时打开的尾段。 */
    public static Vector3f exhaust(int slot, Pose p) {
        return jet(slot, p, true).transformPosition(new Vector3f(0, 0, -.58f));
    }

    /** 左右腕部/车顶回转座，后坐只改变炮口到回转座的距离。 */
    public static Vector3f mount(int slot, Pose p) {
        // 腕盾先承接武器，再连同武器一同滑上车顶，避免枪身单独在空中插值。
        float t = step(.235f, .43f, p.fold);
        if (t >= 1) return cradle(slot, p).transformPosition(new Vector3f(0, .365f, 0));
        boolean saber = weapon(slot, p) == MechWeapon.SABER;
        Vector3f v = limb(slot, p, 2).getTranslation(new Vector3f());
        if (!saber) v.add(0, .275f, .125f);
        if (t > 0) v.lerp(cradle(slot, p).transformPosition(new Vector3f(0, .365f, 0)), t);
        return v;
    }

    private static Matrix4f barrel(int slot, Pose p) {
        MechWeapon w = weapon(slot, p);
        float yaw = -(slot == 0 ? p.yaw0 : p.yaw1), pitch = slot == 0 ? p.pitch0 : p.pitch1;
        float recoil = fire(slot, p);
        if (w == MechWeapon.SABER) {
            float time = 1 - recoil, hold = 1 - step(0, .36f, p.fold);
            yaw = (yaw + side(slot) * cut(time, 26, 56, -41)) * hold;
            pitch = (pitch + cut(time, -54, -67, 24)) * hold;
            recoil = 0;
        }
        float kick = w == MechWeapon.CANNON ? .24f : w == MechWeapon.BEAM ? .135f : .105f;
        return new Matrix4f().translation(mount(slot, p)).rotateY(DEG * yaw).rotateX(DEG * pitch)
                .translate(0, 0, -kick * recoil * recoil);
    }

    /** 弹口、光束出口或光剑尖。非近战武器的 (弹口 - 回转座) 就是精确的枪线方向。 */
    public static Vector3f muzzle(int slot, Pose p) {
        float length = switch (weapon(slot, p)) {
            case SABER -> p.fold < .12f ? 2.92f : .415f;
            case PULSE -> 1.47f;
            case CANNON -> 2.10f;
            case ROCKET -> 1.11f;
            case BEAM -> 1.865f;
        };
        return barrel(slot, p).transformPosition(new Vector3f(0, 0, length));
    }
}
