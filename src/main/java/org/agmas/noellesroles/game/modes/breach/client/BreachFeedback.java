package org.agmas.noellesroles.game.modes.breach.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.SREClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** 仅属于本人的瞬时反馈，与可供观众看见的场景投影分开管理。 */
public final class BreachFeedback {
    private static final int GOLD = 0xffffce72, MINT = 0xff65ffdc;
    private static final int HURT_TICKS = 9;
    private static float force = .6f;
    private static boolean high, shattered, precision;
    private static int streak;
    private static long awardStart;

    private BreachFeedback() {}

    static boolean local() {
        var mc = Minecraft.getInstance();
        return BreachClient.active() && !BreachClient.state.contains("watch") && BreachClient.state.getInt("hp") > 0
                && mc.player != null && !mc.player.isSpectator() && mc.getCameraEntity() == mc.player;
    }

    static void reset() {
        force = .6f;
        high = shattered = precision = false;
        streak = BreachHud.hurt = 0;
    }

    static void hurt(CompoundTag tag) {
        if (!local()) return;
        high = tag.getBoolean("head");
        shattered = tag.getBoolean("broken");
        float impulse = .37f + Mth.clamp(tag.getInt("damage")/160f, 0, .42f)
                + (high ? .22f : 0) + (shattered ? .13f : 0);
        // 连续命中保留前一次的少量余震，不无限累积。
        force = Math.min(1, impulse + .19f*force*BreachHud.hurt/HURT_TICKS);
        BreachHud.hurt = HURT_TICKS;
    }

    public static void shake(PoseStack pose, float partial) {
        if (BreachHud.hurt <= 0 || !local() || SREClientConfig.screenShakeDisabled()) return;
        float age = HURT_TICKS - BreachHud.hurt + partial;
        float remaining = Math.max(0, 1-age/5.6f);
        float strength = force*remaining*remaining;
        pose.mulPose(Axis.XP.rotationDegrees(-strength*(high ? .82f : .52f)*Mth.sin(age*2.5f)));
        pose.mulPose(Axis.ZP.rotationDegrees(strength*(shattered ? .72f : .43f)*Mth.sin(age*3.2f)));
    }

    static void vignette(GuiGraphics g) {
        if (BreachHud.hurt <= 0 || !local()) return;
        float left = (BreachHud.hurt-Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false))/HURT_TICKS;
        float power = force*left*left*(2-left);
        if (power < .006f) return;
        int w = g.guiWidth(), h = g.guiHeight();
        float depth = h*(.15f+.09f*power);
        edges(g, w, h, depth, power);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(w, 0, 0);
        pose.mulPose(Axis.ZP.rotationDegrees(90));
        edges(g, h, w, Math.min(w*.28f, depth*1.24f), power);
        pose.popPose();
    }

    private static void edges(GuiGraphics g, int width, int height, float depth, float power) {
        var pose = g.pose();
        for (int i=0; i<2; i++) {
            pose.pushPose();
            if (i==1) {
                pose.translate(width, height, 0);
                pose.mulPose(Axis.ZP.rotationDegrees(180));
            }
            pose.scale(1, depth/100, 1);
            int red = high ? 0xffff303d : 0xffee172b;
            g.fillGradient(0, 0, width, 100, fade(red, .44f*power), fade(red, 0));
            g.fillGradient(0, 0, width, 38, fade(red, .55f*power), fade(red, 0));
            if (shattered) g.fillGradient(0, 0, width, 12, fade(0xffffcabe, .7f*power), 0x00ffcabe);
            pose.popPose();
        }
    }

    static void award(CompoundTag tag) {
        if (!local()) return;
        streak = Math.max(1, tag.getInt("streak"));
        precision = tag.getBoolean("head");
        awardStart = System.nanoTime();
    }

    private static int fade(int rgb, float alpha) {
        return (rgb & 0xffffff) | (int)(255*Mth.clamp(alpha, 0, 1))<<24;
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return t*t*(3-2*t);
    }

    static void medal(GuiGraphics g, int x, int y) {
        if (streak == 0 || !local()) return;
        float age = (System.nanoTime()-awardStart)*1e-9f;
        if (age >= 1.9f) {
            streak = 0;
            return;
        }
        float enter = ease(age/.2f), exit = ease((age-1.51f)/.39f);
        float alpha = ease(age/.07f)*(1-exit);
        if (alpha < .02f) return;
        float pulse = Mth.sin(Math.min(1, age/.26f)*Mth.PI);
        float scale = (.74f+.26f*enter+.17f*pulse-.09f*exit)*Math.min(1, g.guiHeight()/260f);
        int rank = Math.min(5, streak), accent = precision ? GOLD : MINT;
        int rim = fade(accent, alpha), white = fade(-1, alpha);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x, y + 38 + 7*(1-enter) - 5*exit, 0);
        pose.scale(scale, scale, 1);
        // 双翼按连击数逐片展开，尾端掠过一道光。
        for (int s=-1; s<=1; s+=2) {
            float reach = 15 + (12+5*rank)*enter + 9*pulse;
            BreachIcons.line(g, s*12, 0, s*reach, 0, fade(accent, .35f*alpha));
            for (int i=0; i<rank; i++) {
                float open = ease((age-.04f*i)/.18f);
                float dx = s*(13+open*(4+i*5));
                int color = fade(i==rank-1 ? -1 : accent, alpha*open);
                BreachIcons.line(g, dx, 3, dx+s*3, -3, color);
            }
            if (precision) {
                BreachIcons.line(g, 0, -17, s*5, -12, rim);
                BreachIcons.line(g, s*5, -12, s*10, -14, rim);
            }
        }
        pose.pushPose();
        pose.mulPose(Axis.ZP.rotationDegrees(45 + 45*(1-enter)));
        g.fill(-9,-9,9,9,fade(0xff071a28,.94f*alpha));
        g.renderOutline(-9,-9,18,18,rim);
        g.renderOutline(-7,-7,14,14,fade(accent,.38f*alpha));
        float wave = ease(age/.48f);
        float expand = 1+wave*(.66f+.12f*rank);
        pose.scale(expand, expand, 1);
        g.renderOutline(-10,-10,20,20,fade(accent, alpha*(1-wave)*.75f));
        pose.popPose();
        var font = Minecraft.getInstance().font;
        g.drawCenteredString(font, Integer.toString(streak), 0, -4, white);
        var text = Component.translatable("breach.kill."+rank);
        int width = font.width(text)/2+6;
        g.fillGradient(-width,13,width,26,fade(0xff071a28,.85f*alpha),fade(0xff071a28,.44f*alpha));
        g.drawCenteredString(font, text, 0, 16, rim);
        pose.popPose();
    }
}
