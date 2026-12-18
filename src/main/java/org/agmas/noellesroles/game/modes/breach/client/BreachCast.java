package org.agmas.noellesroles.game.modes.breach.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.modes.breach.BreachNet.Agent;
import org.agmas.noellesroles.game.modes.breach.SkillStock;
import org.agmas.noellesroles.game.modes.breach.SkillStock.Skill;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 技能释放的抬手、推掌、收腕过程。纯客户端表现，命中、治疗与装置仍由服务端判定。 */
public final class BreachCast {
    private record Anim(UUID actor, int skill, int ticks, long start) {
        float age() { return (System.nanoTime() - start) / 50_000_000f; }
        float progress() { return Mth.clamp(age() / Math.max(1, ticks), 0f, 1f); }
        boolean expired() { return age() >= ticks + 5; }
    }
    private static final Map<UUID, Anim> ACTIVE = new ConcurrentHashMap<>();
    private static Anim local;
    private static int localSkill = -1;

    private BreachCast() {}

    static void clear() { ACTIVE.clear(); local = null; localSkill = -1; }
    public static void start(UUID actor, int skillOrdinal, int ticks) {
        if (actor == null || skillOrdinal < 0 || skillOrdinal >= Skill.values().length) return;
        Anim a = new Anim(actor, skillOrdinal, Math.clamp(ticks, 2, 16), System.nanoTime());
        ACTIVE.put(actor, a);
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.player != null && actor.equals(mc.player.getUUID())) { local = a; localSkill = skillOrdinal; }
    }
    public static boolean isCasting(Player player) {
        if (player == null || !BreachClient.active()) return false;
        Anim a = ACTIVE.get(player.getUUID());
        if (a == null) return false;
        if (a.expired()) { ACTIVE.remove(player.getUUID(), a); return false; }
        return true;
    }
    static int localSkill() { return local == null || local.expired() ? -1 : localSkill; }

    /** 第三人称：施法时右臂上举前推、左臂轻托，头略仰随动作收势。只改当帧模型姿态。 */
    public static void pose(HumanoidModel<?> model, LivingEntity entity) {
        if (!(entity instanceof Player p) || !isCasting(p)) return;
        Anim a = ACTIVE.get(p.getUUID());
        if (a == null) return;
        float t = a.progress(), lift = Mth.sin(Mth.clamp(t / .6f, 0f, 1f) * Mth.PI), back = Mth.sin(Mth.clamp((t - .55f) / .45f, 0f, 1f) * Mth.PI);
        model.rightArm.xRot = -model.rightArm.xRot * .25f - 1.68f * lift + .52f * back;
        model.rightArm.yRot = -.45f * lift + .25f * back;
        model.rightArm.zRot = .22f * lift;
        model.leftArm.xRot = -model.leftArm.xRot * .35f - .45f * lift + .15f * back;
        model.leftArm.yRot = .32f * lift;
        model.head.xRot -= .16f * lift;
    }

    private static int accent(int skill) {
        Skill s = Skill.values()[Math.clamp(skill, 0, Skill.values().length - 1)];
        for (Agent agent : Agent.values()) if (agent.skills.contains(s)) return agent.color;
        return 0xff65ffdc;
    }

    /** HUD 第一人称施法手势：从画面右下抬起、掌心聚光，再向准星推出，随后回位。 */
    static void render(GuiGraphics g) {
        if (!BreachFeedback.local() || local == null || (localSkill < 0)) return;
        if (local.expired()) { local = null; return; }
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.options.hideGui || mc.screen instanceof SmokeMapScreen || mc.screen instanceof BuyScreen || mc.screen instanceof TacticalMapScreen) return;
        int w = g.guiWidth(), h = g.guiHeight();
        float t = local.progress();
        float rampH = 1 - (1 - Mth.clamp(t / .36f, 0f, 1f)) * (1 - Mth.clamp(t / .36f, 0f, 1f));
        float strike = Mth.sin(Mth.clamp((t - .36f) / .42f, 0f, 1f) * Mth.PI);
        float ret = Mth.clamp((t - .68f) / .32f, 0f, 1f);
        float rise = rampH * (1 - ret), push = strike * (1 - ret);
        int color = accent(localSkill);
        float scale = Math.min(w, h) / 290f;
        var pose = g.pose();
        pose.pushPose();
        pose.translate(w * .66f - w * .04f * push, h * .90f + h * .29f * (1 - rampH) - h * .035f * push, 0);
        pose.scale(scale, scale * 1.08f, 1);
        pose.mulPose(Axis.ZP.rotationDegrees(-(8 + 8 * rise) + 20 * push));
        pose.mulPose(Axis.YP.rotationDegrees(10 - 19 * rise + 16 * push));
        // 前臂袖管与护甲层面板。
        g.fill(-19, 10, 22, 105, 0xff142a3d);
        g.fill(-19, 10, -15, 105, 0xff27475d);
        g.fill(18, 10, 22, 105, 0xff09131e);
        g.fill(-17, 24, 20, 30, (color & 0x00ffffff) | 0xaa000000);
        g.fill(-13, 38, 16, 42, 0xff4a6c80);
        for (int y = 12; y < 100; y += 12) g.fill(-14, y, 15, y + 1, 0x55a9d4e0);
        // 手套、四指并拢与拇指：一个即可读清的掌心施法轮廓。
        g.fill(-16, -22, 19, 21, 0xff1d3548);
        g.fill(-13, -29, 16, -20, 0xff2e5266);
        for (int i = 0; i < 4; i++) {
            int x = -16 + i * 9;
            g.fill(x, -57 - (i == 1 || i == 2 ? 9 : 0), x + 7, -25, 0xff244354);
            g.fill(x + 2, -51 - (i == 1 || i == 2 ? 9 : 0), x + 5, -31, 0xff476f83);
            g.fill(x, -58 - (i == 1 || i == 2 ? 9 : 0), x + 7, -54 - (i == 1 || i == 2 ? 9 : 0), 0xff8cc7d3);
        }
        g.fill(-30, -14, -15, 4, 0xff28485c);
        g.fill(-30, -10, -25, -3, 0xff6b9fb1);
        g.fill(-9, -32, 12, -17, (color & 0x00ffffff) | 0xaa000000);
        // 掌心能量、进度环与技能符号。
        float glow = .35f + .65f * Math.max(push, .35f * rise);
        int soft = (color & 0x00ffffff) | (int)(glow * 75) << 24;
        g.fill(-22, -45, 23, -5, soft);
        g.fill(-15, -39, 17, -11, (color & 0x00ffffff) | (int)(glow * 110) << 24);
        g.renderOutline(-16, -40, 32, 32, (color & 0x00ffffff) | 0xdd000000);
        g.renderOutline(-12, -36, 24, 24, color);
        BreachIcons.icon(g, Skill.values()[Math.clamp(localSkill, 0, Skill.values().length - 1)], 0, -24, 23, 0xfff4ffff);
        // 能量束向准星推出，在出手峰值最亮。
        if (push > .03f) {
            int beam = (color & 0x00ffffff) | (int)(push * 130) << 24;
            BreachIcons.line(g, 2, -33, -110, -64, beam);
            BreachIcons.line(g, 6, -28, -92, -55, (color & 0x00ffffff) | (int)(push * 80) << 24);
        }
        pose.popPose();
    }
}
