package org.agmas.noellesroles.game.modes.breach.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.modes.breach.SkillStock.Skill;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 只接收准备快照与服务端确认的释放；不替换物品栈，不自行推断命中或消耗。 */
public final class BreachCast {
    private static final Skill[] SKILLS = Skill.values();
    private static final Map<UUID, Motion> ACTIVE = new HashMap<>();
    private static long lastSweep;

    private BreachCast() {}

    // 束腕、上挑、横扫、读表、抛投、拍击、展开、回拉、拧转。位移以第一人称空间计，角度两种视角共用。
    private enum Grip {
        DRIVE(.04f, -.06f, .19f, -23, -14, .18f),
        RISE(.03f, .12f, .08f, 31, 18, .25f),
        SWEEP(-.22f, .01f, .09f, -12, 36, .34f),
        PANEL(-.08f, .035f, .03f, -16, 11, .93f),
        THROW(-.09f, .055f, .24f, -34, 20, .42f),
        PUNCH(-.05f, .02f, .21f, 13, -8, .35f),
        OPEN(.09f, .04f, .06f, -5, -26, .8f),
        DRAW(.08f, .025f, -.07f, 24, -18, .6f),
        TWIST(-.09f, .04f, .08f, 9, 53, .72f);

        final float x, y, reach, pitch, roll, support;
        Grip(float x, float y, float reach, float pitch, float roll, float support) {
            this.x = x;
            this.y = y;
            this.reach = reach;
            this.pitch = pitch;
            this.roll = roll;
            this.support = support;
        }

        static Grip of(Skill skill) {
            return switch (skill) {
                case DASH, SPRINT -> DRIVE;
                case UPDRAFT, SEED, ECLIPSE -> RISE;
                case TAILWIND, SLIDE, CHILL, CURTAIN -> SWEEP;
                case SCAN, PING, HEAL, DOME -> PANEL;
                case SONAR, FREEZE, SILENCE, TRAP, SNARE -> THROW;
                case REPEL, ARC, FORTIFY -> PUNCH;
                case SHELL, PLATE, THREAD, CLEANSE -> OPEN;
                case PULL, FADE -> DRAW;
                case JAM, RESET, ORBIT -> TWIST;
            };
        }
    }

    private record Motion(Skill skill, long start, int duration, float initialLift) {
        boolean casting() { return duration > 0; }
        float age(long now) { return (now - start) / 50_000_000f; }
        float lift(long now) { return ease(age(now) / Math.max(1, skill.prepareTicks())); }

        Frame sample(long now) {
            float t = casting() ? Math.min(1, age(now) / duration) : 0;
            float up = casting() ? Mth.lerp(ease(t / .3f), initialLift, 1) : lift(now);
            float down = ease((t - .70f) / .30f);
            float prime = ease(t / .34f) - ease((t - .34f) / .23f);
            float fire = ease((t - .30f) / .28f) - ease((t - .62f) / .35f);
            float recoil = ease((t - .57f) / .14f) - ease((t - .71f) / .24f);
            float time = (now % 100_000_000_000L) / 50_000_000f;
            Grip grip = Grip.of(skill);
            float release = grip == Grip.THROW ? ease((t - .45f) / .23f) : 0;
            return new Frame(skill, grip, up * (1 - down), prime, fire, recoil, time, release);
        }
    }

    private record Frame(Skill skill, Grip grip, float up, float prime, float fire, float recoil, float time, float release) {
        float breath() { return Mth.sin(time * .126f); }
        float pitch() { return (grip == Grip.THROW ? 40 : 13) * prime + grip.pitch * fire + 11 * recoil; }
        float roll() { return grip.roll * (fire - .32f * prime) - 9 * recoil; }
        float power() { return .68f * prime + fire; }
    }

    private static float ease(float value) {
        float t = Mth.clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }

    static void clear() {
        ACTIVE.clear();
        SkillEffects.clear();
    }

    public static void start(UUID actor, int skillOrdinal, int ticks) {
        if (actor == null || skillOrdinal < 0 || skillOrdinal >= SKILLS.length) return;
        Skill skill = SKILLS[skillOrdinal];
        long now = System.nanoTime();
        Motion previous = ACTIVE.get(actor);
        float lift = previous != null && previous.skill == skill && !previous.casting() ? previous.lift(now) : 0;
        ACTIVE.put(actor, new Motion(skill, now, ticks > 0 ? ticks : Math.max(1, skill.castTicks()), lift));
    }

    private static Motion motion(Player player, long now) {
        if (!BreachClient.active() || player == null || player.isSpectator() || !player.isAlive()) return null;
        UUID id = player.getUUID();
        Motion current = ACTIVE.get(id);
        if (current != null && current.casting() && current.age(now) < current.duration) return current;
        Skill ready = BreachClient.prepared(id);
        if (ready == null) {
            if (current != null) ACTIVE.remove(id);
            return null;
        }
        if (current == null || current.casting() || current.skill != ready) {
            current = new Motion(ready, now, 0, 0);
            ACTIVE.put(id, current);
        }
        return current;
    }

    public static boolean isCasting(Player player) { return motion(player, System.nanoTime()) != null; }

    static int localSkill() {
        Motion current = motion(Minecraft.getInstance().player, System.nanoTime());
        return current == null ? -1 : current.skill.ordinal();
    }

    // 保留旧回调，只清理离开视野的动作。手臂与装备全部在实体渲染通道绘制。
    static void render(GuiGraphics g) {
        long now = System.nanoTime();
        if (ACTIVE.isEmpty() || now - lastSweep < 250_000_000L) return;
        lastSweep = now;
        ACTIVE.entrySet().removeIf(entry -> {
            Motion m = entry.getValue();
            return m.casting() ? m.age(now) >= m.duration : BreachClient.prepared(entry.getKey()) != m.skill;
        });
    }

    public static boolean firstPerson(Player player, InteractionHand hand, PoseStack ps, MultiBufferSource out,
                                      int light, float partial) {
        if (!BreachFeedback.local()) return false;
        long now = System.nanoTime();
        Motion current = motion(player, now);
        if (current == null) return false;
        if (hand != InteractionHand.MAIN_HAND) return true;
        Frame f = current.sample(now);
        Grip grip = f.grip;
        int side = player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        float step = Mth.sin(player.walkAnimation.position(partial)) * player.walkAnimation.speed(partial);
        float x = .264f + .09f * (1 - f.up) + .009f * step + grip.x * (f.fire - .26f * f.prime);
        float y = -.247f - .47f * (1 - f.up) + .007f * f.breath() + .009f * step * step
                + grip.y * f.fire + (grip == Grip.THROW ? .095f : -.022f) * f.prime;
        float z = -.62f + .06f * f.prime - grip.reach * f.fire + .055f * f.recoil;
        TacticalGear gear = TacticalGear.held(ps, out, light, f.skill, f.time, f.power());
        ps.pushPose();
        try {
            ps.scale(side, 1, 1);
            // 副手从左下方伸入，读表时点按面板，展开时向反方向拉开锁扣。
            float assist = grip.support * f.up;
            ps.pushPose();
            ps.translate(-.30f + assist * (.25f + .085f * f.prime) - .085f * f.fire,
                    y - .22f + .22f * assist + .055f * f.prime, z - .034f);
            ps.scale(-.033f, .033f, .033f);
            gear.sleeve();
            ps.mulPose(Axis.ZP.rotationDegrees(28 - 22 * f.prime));
            ps.mulPose(Axis.YP.rotationDegrees(32 + 10 * assist));
            gear.hand(.45f + .45f * f.fire, true);
            ps.popPose();
            ps.translate(x, y, z);
            ps.scale(.033f, .033f, .033f);
            gear.sleeve();
            ps.mulPose(Axis.YP.rotationDegrees(17 + 12 * f.prime - 8 * f.fire));
            ps.mulPose(Axis.ZP.rotationDegrees(7 + f.roll() + f.breath() - 28 * (1 - f.up)));
            ps.mulPose(Axis.XP.rotationDegrees(-8 + f.pitch() - 38 * (1 - f.up)));
            gear.hand(grip == Grip.THROW ? f.fire : .12f * (1 - f.prime), false);
            gear.equipment(f.skill, f.release);
        } finally { ps.popPose(); }
        return true;
    }

    public static void pose(HumanoidModel<?> model, LivingEntity entity) {
        if (!(entity instanceof Player player)) return;
        long now = System.nanoTime();
        Motion current = motion(player, now);
        if (current == null) return;
        Frame f = current.sample(now);
        boolean right = player.getMainArm() == HumanoidArm.RIGHT;
        int side = right ? 1 : -1;
        float yaw = Mth.clamp(model.head.yRot, -.95f, .95f);
        float pitch = Mth.clamp(model.head.xRot, -.9f, .9f);
        float lift = f.up;
        float support = f.grip.support;
        float reach = f.grip == Grip.THROW ? .85f : .25f;
        (right ? model.rightArm : model.leftArm).setRotation(
                lift * (-1.24f + pitch - .025f * f.breath() - reach * f.prime - .34f * f.fire
                        - f.grip.y * 2 * f.fire + .12f * f.recoil),
                lift * (yaw + side * (-.21f + f.grip.x * 1.8f * f.fire + .13f * f.prime)),
                side * lift * (.09f - f.roll() * .006f));
        (right ? model.leftArm : model.rightArm).setRotation(
                lift * (-.32f - support * .88f + pitch * support - .22f * f.prime + .18f * f.fire),
                lift * (yaw * support + side * (.24f + .59f * support - .24f * f.fire)),
                -side * lift * (.12f + .21f * f.fire));
    }

    public static boolean thirdPerson(ArmedModel model, LivingEntity entity, PoseStack ps, MultiBufferSource out, int light) {
        if (!(entity instanceof Player player)) return false;
        long now = System.nanoTime();
        Motion current = motion(player, now);
        if (current == null) return false;
        if (player.isInvisible()) return true;
        Frame f = current.sample(now);
        int side = player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        ps.pushPose();
        try {
            // 原版手持层的腕部坐标系，translateToHand 同时兼容细臂皮肤。
            model.translateToHand(player.getMainArm(), ps);
            ps.mulPose(Axis.XP.rotationDegrees(-90));
            ps.mulPose(Axis.YP.rotationDegrees(180));
            ps.translate(side / 16f, .06f, -.62f);
            ps.mulPose(Axis.XP.rotationDegrees(9 + .55f * f.pitch()));
            ps.mulPose(Axis.ZP.rotationDegrees(side * f.roll()));
            float scale = .052f * (.35f + .65f * f.up);
            ps.scale(side * scale, scale, scale);
            TacticalGear.held(ps, out, light, f.skill, f.time, f.power())
                    .equipment(f.skill, f.release);
        } finally { ps.popPose(); }
        return true;
    }
}
