package org.agmas.noellesroles.client.emote;

import com.mojang.math.Axis;
import io.wifi.starrailexpress.client.ui.SRETheme;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import org.agmas.noellesroles.client.motion.PoseClip;
import org.agmas.noellesroles.emote.EmoteCatalog.Entry;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import static org.agmas.noellesroles.client.motion.PoseClip.Bone.*;

/** 用动作本身画小人缩略图，悬停时循环取样；不改玩家状态，不触发世界动作。 */
public final class EmoteIcon {
    private EmoteIcon() {}

    public static void draw(GuiGraphics g, Entry entry, int x, int y, int size, boolean animate) {
        if (entry.texture() != null) {
            g.blit(entry.texture(), x - size / 2, y - size / 2, 0, 0, size, size, size, size);
            return;
        }
        PoseClip clip = EmoteClient.clip(entry.id());
        float age = animate ? (Util.getMillis() % (long) ((clip.duration() + 4) * 50)) / 50f : clip.duration() * .33f;
        var p = clip.sample(age);
        var stack = g.pose();
        stack.pushPose();
        stack.translate(x, y, 0);
        stack.scale(size / 36f, size / 36f, 1);
        limb(g, p, OFF_LEG, 2.5f, 5, SRETheme.GOLD_DIM);
        limb(g, p, MAIN_LEG, -2.5f, 5, SRETheme.GOLD);
        stack.translate(0, 5, 0);
        stack.mulPose(Axis.ZP.rotationDegrees(p.roll(TORSO) + .4f * p.pitch(TORSO)));
        stack.translate(0, -11, 0);
        limb(g, p, OFF_ARM, 5, 1, SRETheme.GOLD);
        stack.pushPose();
        g.fill(-4, 0, 4, 11, SRETheme.BRASS_BRIGHT);
        stack.mulPose(Axis.ZP.rotationDegrees(p.roll(HEAD)));
        g.fill(-5, -10, 5, -1, SRETheme.TITLE);
        int dx = Math.round(p.yaw(HEAD) / 18), dy = Math.round(p.pitch(HEAD) / 18);
        g.fill(dx - 2, dy - 7, dx, dy - 5, SRETheme.INK);
        g.fill(dx + 1, dy - 7, dx + 3, dy - 5, SRETheme.INK);
        stack.popPose();
        limb(g, p, MAIN_ARM, -5, 1, SRETheme.TITLE);
        stack.popPose();
    }

    private static void limb(GuiGraphics g, PoseClip.Pose p, PoseClip.Bone bone, float x, float y, int color) {
        float rad = (float) Math.PI / 180;
        var axis = new Quaternionf().rotationZYX(rad * p.roll(bone), rad * p.yaw(bone), rad * p.pitch(bone))
                .transform(new Vector3f(0, 11, 0)).rotateY(-.52f);
        var stack = g.pose();
        stack.pushPose();
        stack.translate(x, y, 0);
        stack.mulPose(Axis.ZP.rotation((float) Math.atan2(-axis.x, axis.y)));
        g.fill(-2, -1, 2, Math.max(3, Math.round((float) Math.hypot(axis.x, axis.y))), color);
        stack.popPose();
    }
}
