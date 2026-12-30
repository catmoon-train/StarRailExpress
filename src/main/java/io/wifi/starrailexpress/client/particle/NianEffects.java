package io.wifi.starrailexpress.client.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.Vec3;

/** 单帧年兽特效。只用原版的普通粒子入口，由客户端按距离和粒子设置裁剪。 */
public final class NianEffects {
    private NianEffects() {}

    public enum Kind {
        CLAW(5), CLAW_LEFT(5), CHARGE(20), DASH(1), WALL(2), ROAR(7), STUN(10);

        public final int ticks;
        Kind(int ticks) { this.ticks = ticks; }
    }

    /** 原点为脚底，朝向为水平单位向量；蓄力距离取服务端可走的整步数，帧号从零开始。 */
    public static void draw(ClientLevel level, Kind kind, Vec3 origin, Vec3 heading, double reach, int age) {
        sample(kind, heading, reach, age, (ink, p, v) -> level.addParticle(Palette.get(ink), false,
                origin.x + p.x, origin.y + p.y, origin.z + p.z, v.x, v.y, v.z));
    }

    /** 仅收到服务端的攻击者确认时触发，落在实际接触点，第三人称也能看清。 */
    public static void impact(ClientLevel level, Vec3 at) {
        for (int i = 0; i < 10; i++) {
            double angle = Math.TAU * i / 10;
            double x = Math.cos(angle), z = Math.sin(angle), y = i % 2 == 0 ? .7 : -.5;
            level.addParticle(ParticleTypes.ELECTRIC_SPARK, false, at.x + x * .12, at.y + y * .2, at.z + z * .12,
                    x * .18, y * .21, z * .18);
        }
        level.addParticle(Palette.EDGE, false, at.x, at.y, at.z, 0, 0, 0);
    }

    static final int BLOOM_TICKS = 8;

    /** 击中处先闪亮，十六枚彩星沿球面散开，留下一截下垂的金色焰尾。 */
    public static void firework(ClientLevel level, Vec3 at, int age) {
        sampleFirework(age, (ink, p, v) -> level.addParticle(Palette.get(ink), false,
                at.x + p.x, at.y + p.y, at.z + p.z, v.x, v.y, v.z));
    }

    static void sampleFirework(int age, Emitter out) {
        if (age < 0 || age >= BLOOM_TICKS) return;
        double t = (age + 1.0) / BLOOM_TICKS;
        double radius = 1.28 * t * (2 - t);
        for (int i = 0; i < 16; i++) {
            double y = (i + .5) / 8 - 1;
            double angle = i * 2.39996323, horizontal = Math.sqrt(1 - y * y);
            Vec3 ray = new Vec3(horizontal * Math.cos(angle), y, horizontal * Math.sin(angle));
            Vec3 tip = ray.scale(radius).add(0, .28 * t - .42 * t * t, 0);
            Ink color = switch (i % 4) {
                case 0 -> Ink.ROSE;
                case 1 -> Ink.JADE;
                case 2 -> Ink.EDGE;
                default -> Ink.GOLD;
            };
            if (age <= 4 || (i + age) % 2 == 0) out.add(age < 4 ? color : Ink.GOLD, tip, Vec3.ZERO);
            if (age == 0 || (age == 5 && i % 2 == 0)) {
                out.add(Ink.STAR, tip, ray.scale(age == 0 ? .12 : .035));
            }
        }
    }

    enum Ink { RED, GOLD, EDGE, COAL, EMBER, FLAME, SPARK, PUFF, ROSE, JADE, STAR }

    // 几何采样不触碰原版粒子注册表；实际绘制时才创建调色板。
    private static final class Palette {
        static final ParticleOptions ROSE = dust(0xff296b, 1.15f), JADE = dust(0x43ffeb, 1.1f);
        static final ParticleOptions RED = dust(0xff2914, .85f), GOLD = dust(0xffda49, .85f);
        static final ParticleOptions COAL = dust(0xe12918, .52f), EMBER = dust(0xff8024, .64f);
        static final ParticleOptions EDGE = new DustColorTransitionOptions(
                Vec3.fromRGB24(0xffea70).toVector3f(), Vec3.fromRGB24(0xff2710).toVector3f(), .95f);

        private static DustParticleOptions dust(int rgb, float scale) {
            return new DustParticleOptions(Vec3.fromRGB24(rgb).toVector3f(), scale);
        }

        static ParticleOptions get(Ink ink) {
            return switch (ink) {
                case RED -> RED;
                case GOLD -> GOLD;
                case EDGE -> EDGE;
                case COAL -> COAL;
                case EMBER -> EMBER;
                case FLAME -> ParticleTypes.SMALL_FLAME;
                case SPARK -> ParticleTypes.ELECTRIC_SPARK;
                case PUFF -> ParticleTypes.POOF;
                case ROSE -> ROSE;
                case JADE -> JADE;
                case STAR -> ParticleTypes.FIREWORK;
            };
        }
    }

    @FunctionalInterface
    interface Emitter {
        void add(Ink ink, Vec3 offset, Vec3 velocity);
    }

    // 面向 +Z 时玩家右手在 -X；所有偏移都以释放时的朝向为准。
    private static Vec3 local(Vec3 f, double forward, double right, double up) {
        return new Vec3(f.x * forward - f.z * right, up, f.z * forward + f.x * right);
    }

    private static final int[] SWEEP = {0, 2, 7, 14, 18, 20};

    static void sample(Kind kind, Vec3 f, double reach, int age, Emitter out) {
        if (age < 0 || age >= kind.ticks) return;
        switch (kind) {
            case CLAW, CLAW_LEFT -> {
                // 外侧起爪，中段加速越过正前方，落点停在视线下方。三道刃尖由金转朱。
                for (int i = SWEEP[age]; i < SWEEP[age + 1]; i++) {
                    double t = i / 19.0, arc = Math.sin(t * Math.PI);
                    double angle = (.88 - 1.42 * t) * (kind == Kind.CLAW ? 1 : -1);
                    double r = 2.22 + .48 * arc;
                    for (int lane = -1; lane <= 1; lane++) {
                        Vec3 p = local(f, r * Math.cos(angle), r * Math.sin(angle),
                                1.48 - 1.02 * t + .1 * arc + .26 * lane);
                        out.add(i % 4 == 0 ? Ink.RED : Ink.EDGE, p, Vec3.ZERO);
                    }
                }
            }
            case CHARGE -> {
                int steps = Math.clamp((int) reach, 0, 8);
                Ink heat = age < 7 ? Ink.COAL : age < 14 ? Ink.EMBER : Ink.GOLD;
                if (age % 4 == 0) {
                    for (int i = 1; i <= 2 * steps; i++) {
                        out.add(heat, local(f, i * .5, 0, .08), Vec3.ZERO);
                    }
                    for (int side = -1; side <= 1; side += 2) {
                        out.add(Ink.EDGE, local(f, steps, side * .2, .09), Vec3.ZERO);
                    }
                }
                double d = steps * (age % 10 + 1) / 10.0;
                out.add(age < 10 ? Ink.EMBER : Ink.FLAME, local(f, d, 0, .13), new Vec3(0, .018, 0));
                out.add(heat, local(f, 0, .23 * Math.cos(age), .2 + age * .023), Vec3.ZERO);
            }
            case DASH -> {
                for (int side = -1; side <= 1; side += 2) {
                    Vec3 back = local(f, -.07, side * .018, .025);
                    out.add(Ink.FLAME, local(f, -.2, side * .28, .22), back);
                    out.add(Ink.GOLD, local(f, -.52, side * .3, .15), back);
                    out.add(Ink.RED, local(f, -.85, side * .3, .1), back);
                }
            }
            case WALL -> {
                for (int i = -4; i <= 4; i++) {
                    Vec3 p = local(f, .21, i * .05, .37 + .32 * age);
                    Vec3 v = local(f, -.09, i * .038, .17 - .024 * Math.abs(i));
                    out.add(i % 2 == 0 ? Ink.FLAME : Ink.EDGE, p, v);
                }
            }
            case ROAR -> {
                double radius = 6.0 * (age + 1) / kind.ticks;
                int count = 8 + age * 4;
                for (int i = 0; i < count; i++) {
                    double a = (i + age * .5) * Math.TAU / count;
                    Vec3 p = new Vec3(radius * Math.cos(a), .15 + .09 * (i % 2), radius * Math.sin(a));
                    out.add(i % 4 == 0 ? Ink.FLAME : i % 2 == 0 ? Ink.RED : Ink.EDGE, p, Vec3.ZERO);
                }
            }
            case STUN -> {
                // 冷白碎星和烟团打断暖色蓄力，头顶余星不遮玩家视线。
                if (age == 0) {
                    for (int i = 0; i < 16; i++) {
                        double a = i * Math.TAU / 16;
                        Vec3 ray = new Vec3(Math.cos(a), 0, Math.sin(a));
                        out.add(i % 4 == 0 ? Ink.PUFF : Ink.SPARK, ray.scale(.52).add(0, .72, 0),
                                ray.scale(.16).add(0, .06 + .05 * (i % 3), 0));
                    }
                }
                for (int i = 0; i < 3; i++) {
                    double a = i * Math.TAU / 3 + age * .31;
                    out.add(Ink.SPARK, new Vec3(.64 * Math.cos(a), 2.03, .64 * Math.sin(a)), Vec3.ZERO);
                }
            }
        }
    }
}
