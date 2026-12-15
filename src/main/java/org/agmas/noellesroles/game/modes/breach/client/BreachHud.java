package org.agmas.noellesroles.game.modes.breach.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.game.modes.breach.Arsenal;
import org.agmas.noellesroles.game.modes.breach.BreachNet.Phase;
import java.util.ArrayDeque;
import static org.agmas.noellesroles.game.modes.breach.client.BreachClient.*;

final class BreachHud {
    private static final int MINT = 0xff65ffdc, RED = 0xffff697c, GOLD = 0xffffce72, DARK = 0xda0c1826;
    private record Entry(String label, int color, int expires) {}
    private static final ArrayDeque<Entry> feed = new ArrayDeque<>();
    private static int ticks, medal, streak;
    static int kick, hit, hurt, damage;
    static boolean head, broken;
    static void reset() { feed.clear(); ticks = medal = kick = hit = hurt = 0; }
    static void tick() {
        ticks++;
        if (medal > 0) medal--;
        if (kick > 0) kick--;
        if (hit > 0) hit--;
        if (hurt > 0) hurt--;
        while (!feed.isEmpty() && ticks >= feed.getLast().expires) feed.removeLast();
    }
    static void kill(CompoundTag tag, boolean self) {
        int weapon = tag.getInt("gun");
        String name = Component.translatable("item.noellesroles." + (weapon < 0 ? "breach_blade" : Arsenal.values()[weapon].model().itemId)).getString();
        String text = tag.getString("killer") + "  / " + name + (tag.getBoolean("head") ? " * " : " / ") + tag.getString("target");
        feed.addFirst(new Entry(text, self ? MINT : -1, ticks+85));
        if (feed.size() > 4) feed.removeLast();
        if (self) { streak = tag.getInt("streak"); medal = 38; }
    }
    private static String tr(String key) { return Component.translatable("breach." + key).getString(); }
    static void draw(GuiGraphics g) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.screen instanceof BuyScreen) return;
        if (phase() == Phase.DRAFT) return;
        int w = g.guiWidth(), h = g.guiHeight(), x = w/2, y = h/2;
        var f = mc.font;
        int gunId = state.getInt("gun");
        if (gunId >= 0 && state.getInt("hp") > 0 && state.getInt("reload") == 0
                && Arsenal.values()[gunId].kind == Arsenal.Kind.SCOPE
                && org.agmas.noellesroles.game.modes.biohazard.client.BioGunClientAnimState.localAdsProgress() > .72f) {
            org.agmas.noellesroles.game.modes.biohazard.client.BiohazardHudRenderer.drawScope(
                    g, f, w, h, state.getInt("ammo"), Arsenal.values()[gunId].capacity);
        }
        if (hurt > 0) {
            g.fillGradient(0,0,w,32,(hurt*21 << 24) | 0xff3030,0);
            g.fillGradient(0,h-32,w,h,0,(hurt*21 << 24) | 0xff3030);
        }
        int sec = (state.getInt("time") + 19)/20;
        boolean attack = state.getBoolean("attack"), armed = phase() == Phase.ARMED;
        int color = armed || sec <= 10 ? RED : -1;
        g.fill(x-64,3,x+64,30,DARK);
        g.fill(x-64,3,x-36,5,MINT);
        g.fill(x+36,3,x+64,5,RED);
        g.drawCenteredString(f, ""+state.getInt("us"), x-49, 9, MINT);
        g.drawCenteredString(f, ""+state.getInt("them"), x+49, 9, RED);
        g.drawCenteredString(f, sec/60 + ":" + (sec%60 < 10 ? "0" : "") + sec%60,x,7,color);
        String round = state.getBoolean("overtime") ? tr("overtime") : "R"+state.getInt("round")+" / "+state.getInt("target");
        g.drawCenteredString(f,round+"  "+tr(attack ? "attack" : "defend")+"  "+tr("phase."+phase().ordinal()), x,19,-1);
        if (phase() == Phase.END) {
            boolean won = state.getBoolean("won");
            g.fill(x-73,35,x+73,54,DARK);
            g.drawCenteredString(f, tr(won ? "win" : "loss")+"  /  "+tr(state.getString("result")),x,41,won ? MINT : RED);
        }
        drawMap(g, Math.min(104, Math.min(w/4, h/3)));
        int row = 34;
        for (var e : feed) {
            String line = f.plainSubstrByWidth(e.label, w/3);
            g.fill(w-f.width(line)-12,row,w-3,row+13,DARK);
            g.drawString(f,line,w-f.width(line)-7,row+3,e.color);
            row += 15;
        }
        if (state.getInt("hp") == 0) { g.drawCenteredString(f,tr("out"),x,h-48,RED); return; }
        g.fill(5,h-43,92,h-11,DARK);
        int hp = state.getInt("hp");
        g.drawString(f,"+ "+hp+"   /   "+state.getInt("armor"),10,h-39,-1);
        g.fill(10,h-28,10+hp*77/org.agmas.noellesroles.game.modes.breach.BreachNet.MAX_HP,h-26,hp < 30 ? RED : MINT);
        g.drawString(f,"$ "+state.getInt("cash"),10,h-22,GOLD);
        g.fill(w-98,h-43,w-5,h-11,DARK);
        if (state.getInt("gun") >= 0) {
            g.drawString(f,state.getInt("ammo")+" / "+state.getInt("reserve")+"   ["+key(6)+"]",w-92,h-38,state.getInt("ammo") < 4 ? RED : -1);
            int gap = 2 + kick + Math.min(7, state.getInt("bloom")) + (state.getBoolean("moving") ? 6 : 0);
            for (int i : new int[]{-1,1}) {
                g.fill(x+i*gap,y,x+i*(gap+4),y+1,MINT);
                g.fill(x,y+i*gap,x+1,y+i*(gap+4),MINT);
            }
        }
        int silence = (state.getInt("silenced")+19)/20, field = (state.getInt("field")+19)/20;
        int guard = (state.getInt("guard")+19)/20, hidden = (state.getInt("concealed")+19)/20;
        int agent = state.getInt("agent");
        var role = org.agmas.noellesroles.game.modes.breach.BreachNet.Agent.values()[agent].role;
        String label = tr("agent."+agent)+" / "+Component.translatable(role.key).getString();
        if (silence > 0) label = tr("silence") + " " + silence + "s";
        else if (guard > 0) label = tr("guard") + " " + guard + "s";
        else if (hidden > 0) label = tr("concealed") + " " + hidden + "s";
        else if (field > 0) label = tr("field") + " " + field + "s";
        g.drawString(f,label,w-92,h-23,silence > 0 ? RED : MINT);
        int[] charges = state.getIntArray("charges");
        int refill = state.getInt("smokeRefill");
        if (refill > 0 && (phase() == Phase.LIVE || phase() == Phase.ARMED)) {
            int duration = org.agmas.noellesroles.game.modes.breach.SkillStock.REFILL_TICKS;
            g.fill(x-60,h-48,x-60+38*(duration-refill)/duration,h-46,MINT);
            g.drawCenteredString(f, "+1  "+((refill+19)/20)+"s",x-41,h-72,MINT);
        }
        for (int i=0; i<charges.length; i++) {
            int sx = x-60 + i*41;
            int tint = silence > 0 ? RED : charges[i] == 0 ? 0xff8091a0 : i == 0 ? MINT : GOLD;
            g.fill(sx,h-61,sx+38,h-47,DARK);
            g.fill(sx,h-49,sx+38,h-47,tint);
            g.drawCenteredString(f,f.plainSubstrByWidth(key(i),17)+"  "+charges[i],sx+19,h-59,tint);
        }
        if (hit > 0) {
            int col = head ? GOLD : broken ? 0xff76ddff : -1;
            int ring = 4 + Math.max(0, hit-6);
            for (int i = ring; i < ring+(head?7:5); i++) for (int a : new int[]{-1,1}) for (int b : new int[]{-1,1})
                g.fill(x+a*i,y+b*i,x+a*i+2,y+b*i+2,col);
            if (broken) g.renderOutline(x-11,y-11,23,23,0xb070dfff);
            g.drawString(f,""+damage,x+14,y-20+hit,col);
        }
        if (medal > 0) {
            int cy = y+38, radius = 10+Math.max(0,medal-32);
            for (int i=-radius;i<=radius;i++) {
                int dx = radius-Math.abs(i);
                g.fill(x-dx,cy+i,x+dx+1,cy+i+1,GOLD);
                if (dx>1) g.fill(x-dx+1,cy+i,x+dx,cy+i+1,DARK);
            }
            for (int i=0; i<Math.min(streak,5); i++) {
                g.fill(x-18-i*5,cy-2,x-15-i*5,cy+3,MINT);
                g.fill(x+16+i*5,cy-2,x+19+i*5,cy+3,MINT);
            }
            g.drawCenteredString(f,""+streak,x,cy-4,GOLD);
            g.drawCenteredString(f,tr("kill."+Math.min(5,streak)),x,cy+13,MINT);
        }
        String hint = "";
        if (phase() == Phase.BUY) hint = "["+key(3)+"] " + tr("shop") + (state.getBoolean("carrier") ? "  /  "+tr("has_core") : "");
        else if (state.getBoolean("carrier")) hint = state.getInt("site") > 0
                ? Component.translatable("breach.plant", key(5)).getString() : Component.translatable("breach.carry",key(4)).getString();
        else if (phase() == Phase.LIVE && attack && state.contains("x")) hint = tr("pickup_core");
        else if (armed && !attack && state.getBoolean("near")) hint = Component.translatable("breach.disarm",key(5)).getString();
        if (state.getInt("reload") > 0) hint = tr("reload") + " " + (state.getInt("reload")+19)/20;
        if (SmokeAim.active()) SmokeAim.hud(g,x,y);
        else if (phase() != Phase.END) g.drawCenteredString(f,hint,x,y+18,GOLD);
        if (state.getInt("progress") > 0) {
            g.fill(x-40,y+30,x+40,y+34,DARK);
            g.fill(x-40,y+30,x-40+state.getInt("progress")*80/(armed?140:80),y+34,MINT);
        }
    }
    private static void drawMap(GuiGraphics g, int size) {
        if (radar.length < 5) return;
        double scale = (double)size / Math.max(1, Math.max(radar[3]-radar[1]+1, radar[4]-radar[2]+1));
        int left = radar[1], top = radar[2];
        int[] colors = {DARK, 0xff5e7487, 0xff96723c, 0xff96723c, 0xff584352, 0xff28555c, 0xff9aeaff};
        for (int i=0; i+4<radar.length; i+=5) {
            int type = radar[i];
            if (type == 6 && phase() != Phase.BUY) continue;
            int x=6+(int)((radar[i+1]-left)*scale), z=6+(int)((radar[i+2]-top)*scale);
            int x2=6+(int)Math.ceil((radar[i+3]+1-left)*scale), z2=6+(int)Math.ceil((radar[i+4]+1-top)*scale);
            g.fill(x,z,x2,z2,colors[type]);
            if (type == 2 || type == 3) g.drawCenteredString(Minecraft.getInstance().font,type==2?"A":"B",(x+x2)/2,(z+z2)/2-4,GOLD);
        }
        SmokeRenderer.radar(g, left, top, scale);
        var local = Minecraft.getInstance().player;
        String where = state.getInt("site") == 1 ? "A" : state.getInt("site") == 2 ? "B" : "";
        for (int i=0; i+4<lanes.length; i+=5) {
            String name = tr("lane."+lanes[i]);
            int mx = 6+(int)(((lanes[i+1]+lanes[i+3]+1)*.5-left)*scale);
            int mz = 6+(int)(((lanes[i+2]+lanes[i+4]+1)*.5-top)*scale);
            g.pose().pushPose();
            g.pose().translate(mx,mz,0);
            float shrink = Math.min(.74f, (float)size/145f);
            g.pose().scale(shrink,shrink,1);
            g.drawCenteredString(Minecraft.getInstance().font,name,0,-4,0xffe1efff);
            g.pose().popPose();
            if (where.isEmpty() && local.getBlockX() >= lanes[i+1] && local.getBlockX() <= lanes[i+3]
                    && local.getBlockZ() >= lanes[i+2] && local.getBlockZ() <= lanes[i+4]) where = name;
        }
        if (!where.isEmpty()) g.drawCenteredString(Minecraft.getInstance().font,where,6+size/2,size+9,-1);
        int[] dots = state.getIntArray("dots");
        for (int i=0; i+2<dots.length; i+=3) {
            int x=6+(int)((dots[i]-left)*scale), z=6+(int)((dots[i+1]-top)*scale);
            g.fill(x-1,z-1,x+2,z+2,dots[i+2]==2?RED:dots[i+2]==1?GOLD:TeamSight.BLUE);
        }
        if (state.contains("x")) {
            int x=6+(int)((state.getDouble("x")-left)*scale), z=6+(int)((state.getDouble("z")-top)*scale);
            g.renderOutline(x-3,z-3,7,7,ticks%12<6?GOLD:RED);
        }
        if (SmokeAim.active()) SmokeAim.radar(g,left,top,scale);
        var p = Minecraft.getInstance().player;
        int x=6+(int)((p.getX()-left)*scale), z=6+(int)((p.getZ()-top)*scale);
        g.fill(x-1,z-1,x+2,z+2,-1);
        int dx=(int)Math.round(-Math.sin(Math.toRadians(p.getYRot()))*4), dz=(int)Math.round(Math.cos(Math.toRadians(p.getYRot()))*4);
        g.fill(x+dx,z+dz,x+dx+1,z+dz+1,-1);
    }
}
