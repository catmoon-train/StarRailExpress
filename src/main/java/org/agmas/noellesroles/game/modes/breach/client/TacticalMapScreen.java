package org.agmas.noellesroles.game.modes.breach.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.game.modes.breach.BreachNet.Action;
import org.agmas.noellesroles.game.modes.breach.TacticalPing;
import org.lwjgl.glfw.GLFW;

import static org.agmas.noellesroles.game.modes.breach.client.BreachClient.*;

/** 与雷达使用同一北向、原点和每格比例。对局继续进行，观战者只读。 */
final class TacticalMapScreen extends Screen {
    private static final int W=476, H=342, SIZE=288, X=14, Y=30, SIDE=318;
    private static final TacticalPing[] TYPES = TacticalPing.values();
    private TacticalPing selected = TacticalPing.LOOK;

    TacticalMapScreen() { super(Component.translatable("breach.map.title")); }
    @Override public boolean isPauseScreen() { return false; }
    private float scale() { return Math.min((width-8f)/W,(height-8f)/H); }
    private double local(double coord, int dimension, int design) { return (coord-dimension*.5)/scale()+design*.5; }
    private boolean readOnly() { return minecraft.player == null || minecraft.player.isSpectator() || state.contains("watch") || state.getInt("hp")<=0; }
    private int columns() { return radar[3]-radar[1]+1; }
    private int rows() { return radar[4]-radar[2]+1; }
    private double unit() { return (double)SIZE/Math.max(columns(),rows()); }
    private int left() { return X+(int)((SIZE-columns()*unit())/2); }
    private int top() { return Y+(int)((SIZE-rows()*unit())/2); }
    private boolean inside(double x,double y) {
        return x>=left() && y>=top() && x<left()+columns()*unit() && y<top()+rows()*unit();
    }
    private int option(double x, double y) {
        if (x<SIDE || x>=W-10 || y<30 || y>=240 || (y-30)%30>=26) return -1;
        return (int)((y-30)/30);
    }
    @Override public boolean keyPressed(int key,int scan,int mods) {
        if (MAP.matches(key,scan)) { onClose(); return true; }
        if (active() && !readOnly()) {
            if (key>=GLFW.GLFW_KEY_1 && key<=GLFW.GLFW_KEY_6) { selected=TYPES[key-GLFW.GLFW_KEY_1]; return true; }
            if (key==GLFW.GLFW_KEY_DELETE) { send(Action.PING,TacticalPing.CLEAR); return true; }
        }
        return super.keyPressed(key,scan,mods);
    }
    @Override public boolean mouseClicked(double mx,double my,int button) {
        if (MAP.matchesMouse(button)) { onClose(); return true; }
        if (!active() || readOnly() || radar.length<5 || (button!=0 && button!=1)) return false;
        double x=local(mx,width,W), y=local(my,height,H);
        int i=option(x,y);
        if (i>=0 && button==0) {
            if (i==TYPES.length) send(Action.PING,TacticalPing.CLEAR);
            else selected=TYPES[i];
            return true;
        }
        if (!inside(x,y)) return false;
        var type=button==1 ? TacticalPing.DANGER : selected;
        send(Action.PING,type.pack((int)((x-left())/unit()),(int)((y-top())/unit())));
        return true;
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        if (!active() || radar.length<5) return;
        double x=local(mx,width,W), y=local(my,height,H);
        boolean locked=readOnly();
        int hover=option(x,y);
        g.fill(0,0,width,height,0xb506101b);
        var pose=g.pose();
        pose.pushPose();
        pose.translate(width/2f,height/2f,0);
        pose.scale(scale(),scale(),1);
        pose.translate(-W/2f,-H/2f,0);
        g.fillGradient(0,0,W,H,0xfc132d40,0xfc071420);
        g.fill(0,0,W,2,0xff5ef1d2);
        g.drawString(font,title,12,10,0xff6ff5d2);
        int sec=(state.getInt("time")+19)/20;
        g.drawString(font,"R"+state.getInt("round")+"   /   "+sec/60+":"+(sec%60<10?"0":"")+sec%60,SIDE,10,-1);
        pose.pushPose();
        pose.translate(left()-6,top()-6,0);
        BreachHud.drawMap(g,SIZE,true);
        pose.popPose();
        if (!locked && inside(x,y)) {
            int cx=(int)x, cy=(int)y;
            g.fill(cx,top(),cx+1,top()+(int)(rows()*unit()),0x70ffffff);
            g.fill(left(),cy,left()+(int)(columns()*unit()),cy+1,0x70ffffff);
            g.renderOutline(cx-5,cy-5,11,11,selected.color);
        }
        for (int i=0;i<=TYPES.length;i++) {
            int row=30+i*30;
            var type=i<TYPES.length?TYPES[i]:null;
            boolean chosen=!locked && type==selected;
            int tint=locked ? 0xff708294 : type==null ? 0xffaec1d2 : type.color;
            g.fill(SIDE,row,W-10,row+26,chosen?0xff295760:hover==i&&!locked?0xff294358:0xff172c40);
            g.fill(SIDE,row,SIDE+2,row+26,tint);
            if (chosen) g.renderOutline(SIDE,row,W-10-SIDE,26,tint);
            String key=type==null?"DEL":"["+(i+1)+"]  "+type.symbol;
            g.drawString(font,key,SIDE+7,row+9,tint);
            g.drawString(font,Component.translatable(type==null?"breach.map.clear":type.key),SIDE+44,row+9,locked?tint:-1);
        }
        var hint=locked?Component.translatable("breach.map.readonly"):
                Component.translatable("breach.map.hint",PING.getTranslatedKeyMessage());
        g.drawWordWrap(font,hint,SIDE+2,248,W-SIDE-14,0xffc0d6e7);
        g.drawString(font,Component.translatable("breach.map.close",MAP.getTranslatedKeyMessage()),12,H-14,0xff90b6c9);
        pose.popPose();
    }
}
