package org.agmas.noellesroles.vehicle;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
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
                gun.rotateZ(side(slot) * DEG * (288 * charge * charge - 144 * fire(slot, p)));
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
            case "mantle0", "mantle1" -> mantle(slot, p);
            case "upper0", "upper1", "lower0", "lower1", "hand0", "hand1", "index0", "index1",
                    "pylon0", "pylon1" -> arm(group, slot, p);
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
        // 脊柱先蓄势再送肩。双侧同时开火时反扭相消，不把一侧瞄准角传给另一把武器。
        float left = torque(0, p), right = torque(1, p);
        float twist = (left - right) * (p.aerial ? 1 : .78f) * (1 - step(0, .24f, p.fold));
        return new Matrix4f().translation(.051f * sway * a, hipHeight(p), 0)
                .rotateZ((.046f * sway + .005f * twist) * a)
                .rotateY((.1f * w * cos(p.phase) + twist * DEG) * a).rotateX(lean * DEG * a)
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
        float x = .5f * s;
        float stance = s * (p.aerial ? .065f : .092f) * (1 - step(0, .31f, p.fold)) * (1 - .65f * w) * (1 - f);
        float drop = hip - ankle;
        float half = .5f * (float) Math.hypot(reach, drop);
        float bend = (float) Math.acos(Math.min(1, half / mix(LEG, 1.10f, t)));
        float angle = (float) Math.atan2(reach, drop);
        float thigh = BEND * (1 - t) - angle - bend;
        float shin = -BEND * (1 - t) - angle + bend;
        if (group.startsWith("thigh")) {
            return new Matrix4f().translation(x + stance, hip, 0).rotateX(thigh).translate(-x, -2.62f, 0);
        }
        if (group.startsWith("foot")) {
            // 后轮压地后才收起脚底。滑动踝座在脚掌上方留出 22 厘米行程。
            float heel = ankle - .22f * t * (1 - step(.74f, .86f, p.fold));
            return new Matrix4f().translation(x + stance, heel, reach).rotateY(stance * 1.47f)
                    .rotateX((.22f * s * cos(p.phase) * swing + .86f * f) * (1 - t))
                    .translate(-x, -.42f, 0);
        }
        float length = mix(LEG, 1.10f, t);
        float y = hip - length * cos(angle + bend), z = length * sin(angle + bend);
        if (group.startsWith("shin")) {
            return new Matrix4f().translation(x + stance, y, z).rotateX(shin).translate(-x, -1.52f, -.19f);
        }
        // 小腿外的轮舱沿胫骨滑槽向脚尖方向伸长，展开期间让过踝甲和地面。
        float lift = .23f * arc(t) + .067f * w * (1 - t);
        return new Matrix4f().translation(s * mix(.976f, 1.17f, t) + stance, y + lift, z)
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

    private static float charge(int slot, Pose p) { return slot == 0 ? p.charge0 : p.charge1; }
    private static float aimYaw(int slot, Pose p) { return slot == 0 ? p.yaw0 : p.yaw1; }
    private static float aimPitch(int slot, Pose p) { return slot == 0 ? p.pitch0 : p.pitch1; }

    // 动作按当次击发归一化。剑从外侧上挑蓄势，快速越过中心，留出停顿再收回。
    private static float cut(float time, float start, float wind, float end) {
        return start + (wind - start) * step(0, .21f, time) + (end - wind) * step(.21f, .56f, time)
                + (start - end) * step(.62f, 1, time);
    }

    private static float kick(int slot, Pose p) {
        float f = fire(slot, p);
        if (f <= 0 || weapon(slot, p) == MechWeapon.SABER) return 0;
        float strength = switch (weapon(slot, p)) {
            case CANNON -> .48f;
            case ROCKET -> 1.32f;
            case BEAM -> 1.16f;
            default -> .69f;
        };
        // 快速压缩，带一次小幅回弹。第一帧仍在真正击发的位置。
        float t = 1 - f;
        float shock = step(0, .165f, t) - step(.165f, .75f, t);
        float settle = step(.58f, .79f, t) - step(.79f, 1, t);
        return strength * (shock - .09f * settle);
    }

    private static float torque(int slot, Pose p) {
        return weapon(slot, p) == MechWeapon.SABER ? cut(1 - fire(slot, p), 0, 10, -14) : 3 * kick(slot, p);
    }

    // 肩盾独立悬挂：抬手时让开肩关节，进入车形后滑落到后轮拱之上。
    private static Matrix4f mantle(int slot, Pose p) {
        int s = side(slot);
        float t = step(.095f, .86f, p.fold);
        float raise = (Math.max(0, -aimPitch(slot, p)) * .12f + 5 * charge(slot, p)
                + 5 * kick(slot, p) + Math.abs(torque(slot, p)) * .45f) * (1 - step(0, .25f, p.fold));
        return slide(upper(p).translate(s * 1.57f, 4.35f, .44f), s * .834f, 1.24f, -1.836f, t)
                .translate(s * .3f * arc(t), .23f * arc(t) + .009f * raise, .12f * arc(t))
                .rotateZ(s * DEG * (raise + 8 * arc(t))).rotateX(-90 * DEG * t)
                .translate(-s * 1.57f, -4.35f, -.44f);
    }

    /** 从肩到肘、手腕的连续骨链。俯仰分给大臂和前臂，持枪后坐由肘窝吸收。 */
    private static Matrix4f limb(int slot, Pose p, int joint) {
        int s = side(slot);
        boolean saber = weapon(slot, p) == MechWeapon.SABER;
        float time = 1 - fire(slot, p), recoil = kick(slot, p);
        float brace = charge(slot, p);
        if (weapon(slot, p) == MechWeapon.BEAM) brace = Math.max(brace, step(.43f, .87f, fire(slot, p)));
        float swing = s * walk(p) * cos(p.phase);
        float ready = 1 - step(0, .225f, p.fold);
        float yaw = aimYaw(slot, p), pitch = aimPitch(slot, p);
        float inward = Math.max(0, s * yaw) / 78;
        float spread = step(.025f, .36f, p.fold) - step(.54f, .89f, p.fold);
        float t = step(.17f, .855f, p.fold);
        float shoulder = saber ? cut(time, -7, -35, -54) : -18 - 8 * brace + 14 * recoil;
        float elbow = saber ? cut(time, -13, -40, 8) : -40 - 4 * brace - 19 * recoil;
        // 靠内侧斩击时手肘给另一只手留出空间，仍由刀尖越过中线。
        float flare = saber ? cut(time, 6, 32, -9 + 12 * inward) : 5 + 7 * brace + 4 * recoil;
        float sweep = saber ? s * cut(time, 0, 14, -18 + 15 * inward) : 0;
        float turn = -yaw * (.61f - .22f * inward);
        Matrix4f m = slide(upper(p).translate(s * 1.36f, 4.10f, 0), s * 1.06f, .67f, -1.18f, t)
                .translate(s * .39f * spread, 0, 0)
                .rotateY(DEG * ready * (turn * .63f + sweep))
                .rotateZ(DEG * s * (ready * (flare + 9 * inward) + 16 * spread))
                .rotateX(DEG * mix(ready * (shoulder + (pitch > 0 ? .16f : .39f) * pitch + 7 * swing - 11 * fly(p)), -90, t));
        if (joint == 0) return m;
        m.translate(0, -.83f, -.05f)
                .rotateY(DEG * ready * turn * .37f)
                .rotateX(DEG * mix(ready * (elbow + .36f * pitch - 4 * swing), 33.69f, t));
        if (joint == 1) return m;
        return m.translate(0, -.72f, .48f);
    }

    /** 手和武器共用世界朝向。腕关节补足肩肘的剩余角度，远程武器不会因为后坐丢失枪线。 */
    private static Matrix4f gripRotation(int slot, Pose p) {
        float yaw = -aimYaw(slot, p), pitch = aimPitch(slot, p);
        float roll = side(slot) * (4 * kick(slot, p) - 3 * charge(slot, p));
        if (weapon(slot, p) == MechWeapon.SABER) {
            float time = 1 - fire(slot, p), hold = 1 - step(0, .36f, p.fold);
            yaw = (yaw * .72f + side(slot) * cut(time, 23, 54, -42)) * hold;
            pitch = Math.clamp(pitch * .72f + cut(time, -48, -68, 23), -81f, 44f) * hold;
            roll = side(slot) * cut(time, -8, -42, 36) * hold;
        }
        return new Matrix4f().rotationY(DEG * yaw).rotateX(DEG * pitch).rotateZ(DEG * roll);
    }

    private static Matrix4f arm(String group, int slot, Pose p) {
        int s = side(slot);
        if (group.startsWith("upper")) return limb(slot, p, 0).translate(-s * 1.36f, -4.1f, 0);
        if (group.startsWith("lower")) return limb(slot, p, 1).translate(-s * 1.36f, -3.27f, .05f);
        if (group.startsWith("pylon")) return cradle(slot, p).translate(-s * 1.57f, -2.99f, -.22f);
        Matrix4f wrist = limb(slot, p, 2);
        Matrix4f hand = gripRotation(slot, p);
        // 枪柄沿 Y，剑柄沿 Z；食指在两种握法中都扣在柄上。
        if (weapon(slot, p) == MechWeapon.SABER) hand.rotateX(90 * DEG);
        float stow = step(.235f, .86f, p.fold);
        if (stow > 0) {
            wrist.rotateY(-s * stow * DEG * 75).translate(0, 0, .286f * stow);
            // 先解除握姿，再绕收纳轴扣入车体。分段经过中性腕姿，避免大偏航时最短弧跳向另一侧。
            Quaternionf neutral = new Quaternionf();
            if (p.fold < .52f) hand.rotation(hand.getNormalizedRotation(new Quaternionf())
                    .slerp(neutral, step(.235f, .52f, p.fold)));
            else hand.rotation(neutral.slerp(wrist.getNormalizedRotation(new Quaternionf()), step(.52f, .86f, p.fold)));
        }
        hand.setTranslation(wrist.m30(), wrist.m31(), wrist.m32());
        if (group.startsWith("index")) {
            float pull = Math.max(charge(slot, p), fire(slot, p)) * (1 - stow);
            hand.translate(s * .132f, .115f, .03f).rotateY(-s * DEG * 13 * pull).translate(-s * .132f, -.115f, -.03f);
        }
        return hand.translate(-s * 1.36f, -2.55f, -.43f);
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

    /** 人形先定位掌心，再沿握持坐标系偏移到枪轴；变车时由腕盾承接。 */
    private static Matrix4f carrier(int slot, Pose p) {
        Matrix4f axis = gripRotation(slot, p);
        float transfer = step(.235f, .43f, p.fold);
        if (transfer < 1) {
            Matrix4f wrist = limb(slot, p, 2);
            axis.setTranslation(wrist.m30(), wrist.m31(), wrist.m32());
            if (weapon(slot, p) != MechWeapon.SABER) axis.translate(0, .275f, .125f);
        }
        if (transfer > 0) {
            Vector3f dock = cradle(slot, p).transformPosition(new Vector3f(0, .365f, 0));
            slide(axis, dock.x, dock.y, dock.z, transfer);
        }
        return axis;
    }

    public static Vector3f mount(int slot, Pose p) {
        return carrier(slot, p).getTranslation(new Vector3f());
    }

    private static Matrix4f barrel(int slot, Pose p) {
        Matrix4f axis = carrier(slot, p);
        // 人形的后坐已传给肩肘，不允许再把枪从掌心向后抽走。
        if (p.fold > .43f) axis.translate(0, 0, -.18f * kick(slot, p) * step(.43f, .86f, p.fold));
        return axis;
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
