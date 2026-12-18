package org.agmas.noellesroles.game.modes.breach.client;

import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;
import org.agmas.noellesroles.game.modes.breach.BreachNet.Agent;
import org.agmas.noellesroles.game.modes.breach.SkillStock.Skill;

/** 用同一套 16 格线稿绘制队徽和技能。主技能沿用角色徽记，副技能按用途区分。 */
final class BreachIcons {
    private static final Agent[] AGENTS = Agent.values();
    static void agent(GuiGraphics g, int id, int x, int y, int size, int color) {
        icon(g, AGENTS[id].skills.getFirst(), x, y, size, color);
    }

    static void icon(GuiGraphics g, Skill skill, int x, int y, int size, int color) {
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x, y, 0);
        pose.scale(size/16f, size/16f, 1);
        switch (skill) {
            case DASH -> { chevron(g,-4,color); chevron(g,2,color); }
            case SCAN -> { diamond(g,7,color); g.fill(-2,-2,2,2,color); }
            case FREEZE -> {
                for (int i=0;i<6;i++) {
                    g.fill(-1,-7,1,0,color); g.fill(1,-5,3,-3,color);
                    pose.mulPose(Axis.ZP.rotationDegrees(60));
                }
            }
            case HEAL -> { g.fill(-2,-7,2,7,color); g.fill(-7,-2,7,2,color); }
            case SPRINT -> { line(g,4,-7,-4,1,color); g.fill(-5,-1,5,1,color); line(g,4,-1,-4,7,color); }
            case DOME -> { arch(g,color); g.fill(-7,3,7,5,color); g.fill(-2,-1,2,1,color); }
            case SILENCE -> { g.renderOutline(-6,-6,12,12,color); line(g,-6,6,6,-6,color); g.fill(-2,-2,2,2,color); }
            case TRAP -> { diamond(g,7,color); g.fill(-1,-7,1,7,color); g.fill(-7,-1,7,1,color); }
            case CURTAIN -> { for (int i=-1;i<=1;i++) line(g,i*5-1,5,i*5+1,-5,color); }
            case UPDRAFT -> { pose.mulPose(Axis.ZP.rotationDegrees(-90)); chevron(g,1,color); g.fill(-7,-1,5,1,color); }
            case TAILWIND -> { g.fill(-7,-4,3,-2,color); g.fill(-4,2,6,4,color); chevron(g,2,color); }
            case SONAR -> { arch(g,color); pose.mulPose(Axis.ZP.rotationDegrees(180)); arch(g,color); g.fill(-1,-1,1,1,color); }
            case JAM -> { arch(g,color); line(g,-6,6,6,-6,color); }
            case SHELL -> { shield(g,color); diamond(g,3,color); }
            case CHILL -> { diamond(g,6,color); g.fill(-7,-1,7,1,color); }
            case SEED -> { diamond(g,5,color); g.fill(-1,1,1,8,color); line(g,0,5,6,0,color); }
            case CLEANSE -> { g.fill(-1,-6,1,2,color); g.fill(-4,-3,4,-1,color); line(g,-6,2,0,7,color); line(g,0,7,6,2,color); }
            case SLIDE -> { chevron(g,1,color); g.fill(-7,5,6,7,color); }
            case PLATE -> { shield(g,color); g.fill(-3,-2,3,0,color); g.fill(-1,-4,1,2,color); }
            case ARC -> { line(g,-7,4,-2,-4,color); line(g,-2,-4,2,4,color); line(g,2,4,7,-4,color); }
            case FADE -> { for (int i=-1;i<=1;i++) g.fill(-6+i*2,i*4-1,6-i*2,i*4+1,color); }
            case ECLIPSE -> { diamond(g,6,color); line(g,-6,6,6,-6,color); }
            case FORTIFY -> { shield(g,color); line(g,-4,-2,4,-2,color); line(g,0,-4,0,4,color); }
            case REPEL, PULL -> {
                int offset = skill == Skill.PULL ? -5 : 3;
                chevron(g,offset,color); pose.mulPose(Axis.ZP.rotationDegrees(180)); chevron(g,offset,color);
            }
            case PING -> { arch(g,color); g.fill(-1,-2,1,4,color); g.fill(-1,5,1,7,color); }
            case RESET -> { line(g,-5,-5,5,5,color); line(g,-5,5,5,-5,color); }
            case SNARE -> { diamond(g,4,color); line(g,-7,-4,-4,-4,color); line(g,4,-4,7,-4,color); line(g,-7,4,-4,4,color); line(g,4,4,7,4,color); }
            case THREAD -> { for (int i=-1;i<=1;i++) line(g,i*4,-6,i*4,6,color); g.fill(-6,-7,6,-5,color); g.fill(-6,5,6,7,color); }
            case ORBIT -> { diamond(g,5,color); line(g,-7,3,7,-3,color); }
        }
        pose.popPose();
    }

    private static void arch(GuiGraphics g, int c) {
        line(g,-7,2,-3,-5,c); g.fill(-3,-6,3,-4,c); line(g,3,-5,7,2,c);
    }
    private static void shield(GuiGraphics g, int c) {
        g.fill(-6,-7,6,-5,c); g.fill(-6,-5,-4,3,c); g.fill(4,-5,6,3,c);
        line(g,-5,2,0,7,c); line(g,5,2,0,7,c);
    }
    private static void diamond(GuiGraphics g, int r, int c) {
        line(g,-r,0,0,-r,c); line(g,0,-r,r,0,c); line(g,r,0,0,r,c); line(g,0,r,-r,0,c);
    }
    private static void chevron(GuiGraphics g, int x, int c) {
        line(g,x-2,-6,x+3,0,c); line(g,x-2,6,x+3,0,c);
    }
    static void line(GuiGraphics g, float x, float y, float endX, float endY, int color) {
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x,y,0);
        pose.mulPose(Axis.ZP.rotation((float)Math.atan2(endY-y,endX-x)));
        pose.scale((float)Math.hypot(endX-x,endY-y)/16,1,1);
        g.fill(-1,-1,17,1,color);
        pose.popPose();
    }
}
